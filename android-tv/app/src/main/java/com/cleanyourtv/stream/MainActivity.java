package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private LinearLayout sourceRows;
    private TextView statusText;
    private int loadGeneration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        sourceRows = findViewById(R.id.sourceRows);
        statusText = findViewById(R.id.statusText);
        findViewById(R.id.btnConfig).setOnClickListener(v -> showSettings());
        reloadSources();
    }

    private void showSettings() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_config)
                .setItems(new CharSequence[] {
                        getString(R.string.btn_refresh),
                        getString(R.string.sources_url_title),
                        getString(R.string.check_app_update)
                }, (dialog, choice) -> {
                    switch (choice) {
                        case 0: reloadSources(); break;
                        case 1: showSourcesUrlDialog(); break;
                        case 2: AppUpdate.check(this); break;
                    }
                })
                .show();
    }

    private void reloadSources() {
        int generation = ++loadGeneration;
        sourceRows.removeAllViews();
        statusText.setText(R.string.loading);
        statusText.setVisibility(View.VISIBLE);
        IO.execute(() -> {
            List<SourceConfig.Source> sources = SourceConfig.loadSources(this);
            for (SourceConfig.Source source : sources) {
                List<SourceConfig.MediaItem> items;
                try {
                    items = SourceConfig.fetchItems(source);
                } catch (Exception e) {
                    continue;
                }
                if (items.isEmpty()) continue;
                List<SourceConfig.MediaItem> rowItems = items;
                main.post(() -> {
                    if (canRender(generation)) addRow(source, rowItems);
                });
            }
            main.post(() -> {
                if (!canRender(generation)) return;
                if (sourceRows.getChildCount() == 0) {
                    statusText.setText(R.string.empty_list);
                } else {
                    statusText.setVisibility(View.GONE);
                }
            });
        });
    }

    private boolean canRender(int generation) {
        return generation == loadGeneration && !isFinishing() && !isDestroyed();
    }

    private void addRow(SourceConfig.Source source, List<SourceConfig.MediaItem> items) {
        boolean live = "m3u".equals(source.type);
        TextView heading = new TextView(this);
        heading.setText("public-m3u-example".equals(source.id) ? getString(R.string.live_tv)
                : "kkphim".equals(source.id) ? getString(R.string.kkphim_movies) : source.name);
        heading.setTextColor(0xFFFFFFFF);
        heading.setTextSize(19);
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        sourceRows.addView(heading, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(28)));

        RecyclerView row = new RecyclerView(this);
        row.setId(View.generateViewId());
        row.setClipToPadding(false);
        row.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        row.setAdapter(new MediaAdapter(source, items, live));
        sourceRows.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(live ? 126 : 221)));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showSourcesUrlDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(SourceConfig.getSourcesUrl(this));
        new AlertDialog.Builder(this)
                .setTitle(R.string.sources_url_title)
                .setMessage(R.string.sources_url_hint)
                .setView(input)
                .setPositiveButton(R.string.save, (d, w) -> {
                    SourceConfig.setSourcesUrl(this, input.getText().toString());
                    Toast.makeText(this, R.string.saved_reloading, Toast.LENGTH_SHORT).show();
                    reloadSources();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private final class MediaAdapter extends RecyclerView.Adapter<MediaAdapter.Holder> {
        private final SourceConfig.Source source;
        private final List<SourceConfig.MediaItem> items;
        private final boolean live;

        MediaAdapter(SourceConfig.Source source, List<SourceConfig.MediaItem> items, boolean live) {
            this.source = source;
            this.items = items;
            this.live = live;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_media, parent, false);
            v.getLayoutParams().width = dp(live ? 174 : 132);
            Holder holder = new Holder(v);
            holder.poster.getLayoutParams().height = dp(live ? 74 : 168);
            holder.poster.setScaleType(live ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            if (live) holder.poster.setPadding(dp(9), dp(5), dp(9), dp(5));
            return holder;
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            SourceConfig.MediaItem item = items.get(position);
            holder.title.setText(item.title);
            ImageLoader.load(holder.poster, item.poster);
            holder.itemView.setOnClickListener(v -> DetailActivity.launch(MainActivity.this, source, item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final ImageView poster;
            final TextView title;

            Holder(View v) {
                super(v);
                poster = v.findViewById(R.id.poster);
                title = v.findViewById(R.id.title);
            }
        }
    }
}
