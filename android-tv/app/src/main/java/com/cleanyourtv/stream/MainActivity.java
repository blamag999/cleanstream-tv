package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private LinearLayout sourceTabs;
    private TextView statusText;
    private RecyclerView grid;
    private MediaAdapter adapter;
    private List<SourceConfig.Source> sources = new ArrayList<>();
    private int activeSourceIndex = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        sourceTabs = findViewById(R.id.sourceTabs);
        statusText = findViewById(R.id.statusText);
        grid = findViewById(R.id.grid);
        grid.setLayoutManager(new GridLayoutManager(this, 5));
        adapter = new MediaAdapter();
        grid.setAdapter(adapter);

        findViewById(R.id.btnRefresh).setOnClickListener(v -> reloadSources());
        findViewById(R.id.btnConfig).setOnClickListener(v -> showSourcesUrlDialog());

        reloadSources();
    }

    private void reloadSources() {
        statusText.setText(R.string.loading);
        statusText.setVisibility(View.VISIBLE);
        IO.execute(() -> {
            List<SourceConfig.Source> loaded = SourceConfig.loadSources(this);
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                sources = loaded;
                renderTabs();
                if (!sources.isEmpty()) {
                    selectSource(Math.min(activeSourceIndex, sources.size() - 1));
                } else {
                    adapter.setItems(new ArrayList<>());
                    statusText.setText(R.string.empty_list);
                    statusText.setVisibility(View.VISIBLE);
                }
            });
        });
    }

    private void renderTabs() {
        sourceTabs.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int margin = Math.round(8 * density);
        for (int i = 0; i < sources.size(); i++) {
            final int idx = i;
            TextView tab = new TextView(this, null, 0, R.style.PillButton);
            tab.setText(sources.get(i).name);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(40 * density));
            lp.setMarginEnd(margin);
            tab.setLayoutParams(lp);
            tab.setSelected(i == activeSourceIndex);
            tab.setOnClickListener(v -> selectSource(idx));
            sourceTabs.addView(tab);
        }
    }

    private void selectSource(int index) {
        activeSourceIndex = index;
        for (int i = 0; i < sourceTabs.getChildCount(); i++) {
            sourceTabs.getChildAt(i).setSelected(i == index);
        }
        SourceConfig.Source source = sources.get(index);
        statusText.setText(R.string.loading);
        statusText.setVisibility(View.VISIBLE);
        adapter.setItems(new ArrayList<>());

        IO.execute(() -> {
            List<SourceConfig.MediaItem> items;
            try {
                items = SourceConfig.fetchItems(source);
            } catch (Exception e) {
                items = new ArrayList<>();
            }
            final List<SourceConfig.MediaItem> finalItems = items;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                adapter.setItems(finalItems);
                if (finalItems.isEmpty()) {
                    statusText.setText(R.string.empty_list);
                    statusText.setVisibility(View.VISIBLE);
                } else {
                    statusText.setVisibility(View.GONE);
                    grid.post(() -> {
                        RecyclerView.ViewHolder vh = grid.findViewHolderForAdapterPosition(0);
                        if (vh != null) vh.itemView.requestFocus();
                    });
                }
            });
        });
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

    private void openItem(SourceConfig.MediaItem item) {
        if (activeSourceIndex < 0 || activeSourceIndex >= sources.size()) return;
        SourceConfig.Source src = sources.get(activeSourceIndex);
        DetailActivity.launch(this, src, item);
    }

    private final class MediaAdapter extends RecyclerView.Adapter<MediaAdapter.Holder> {
        private List<SourceConfig.MediaItem> items = new ArrayList<>();

        void setItems(List<SourceConfig.MediaItem> next) {
            items = next;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_media, parent, false);
            return new Holder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            SourceConfig.MediaItem item = items.get(position);
            holder.title.setText(item.title);
            ImageLoader.load(holder.poster, item.poster);
            holder.itemView.setOnClickListener(v -> openItem(item));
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
