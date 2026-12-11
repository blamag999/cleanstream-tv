package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {

    private static final ExecutorService IO = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());

    private final List<SourceConfig.MediaItem> loadedItems = new ArrayList<>();
    private final Set<String> loadedIds = new HashSet<>();
    private List<SourceConfig.Source> sources = new ArrayList<>();
    private SourceConfig.Source selected;
    private String query = "";
    private volatile int loadGeneration;
    private int nextPage = 1;
    private boolean loading;
    private boolean hasMore;
    private RecyclerView grid;
    private MediaAdapter adapter;
    private TextView statusText;
    private TextView categoryButton;
    private TextView searchButton;
    private TextView moreButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        grid = findViewById(R.id.grid);
        statusText = findViewById(R.id.statusText);
        categoryButton = findViewById(R.id.btnCategory);
        searchButton = findViewById(R.id.btnSearch);
        moreButton = findViewById(R.id.btnLoadMore);
        categoryButton.setOnClickListener(v -> showCategories());
        searchButton.setOnClickListener(v -> showSearch());
        moreButton.setOnClickListener(v -> loadPage());
        findViewById(R.id.btnConfig).setOnClickListener(v -> showSettings());
        reloadSources();
    }

    private void showCategories() {
        CharSequence[] names = new CharSequence[sources.size()];
        for (int i = 0; i < sources.size(); i++) names[i] = categoryName(sources.get(i));
        TvMenu.show(this, R.string.categories, names, sources.indexOf(selected), choice -> {
            if (sources.get(choice) != selected || !query.isEmpty()) selectCategory(sources.get(choice));
        });
    }

    private String categoryName(SourceConfig.Source source) {
        if ("public-m3u-example".equals(source.id)) return getString(R.string.live_tv);
        if ("kkphim".equals(source.id)) return getString(R.string.kkphim_movies);
        return source.name;
    }

    private void showSearch() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(R.string.search_hint);
        input.setText(query);
        input.setSelection(input.length());
        new AlertDialog.Builder(this)
                .setTitle(R.string.search_title)
                .setView(TvMenu.insetInput(this, input))
                .setPositiveButton(R.string.search_title, (dialog, which) -> applySearch(input.getText().toString().trim()))
                .setNeutralButton(R.string.search_clear, (dialog, which) -> applySearch(""))
                .setNegativeButton(R.string.cancel, null)
                .show();
        input.requestFocus();
    }

    private void applySearch(String text) {
        if (text.isEmpty()) {
            selectCategory(selected);
            return;
        }
        int generation = ++loadGeneration;
        query = text;
        searchButton.setSelected(true);
        categoryButton.setText(R.string.categories);
        moreButton.setVisibility(View.GONE);
        grid.setLayoutManager(new GridLayoutManager(this, columnCount(false)));
        adapter = new MediaAdapter(null, false);
        grid.setAdapter(adapter);
        statusText.setText(R.string.loading);
        statusText.setVisibility(View.VISIBLE);
        List<SourceConfig.Source> candidates = new ArrayList<>(sources);
        IO.execute(() -> {
            Set<String> usedEndpoints = new HashSet<>();
            List<SourceConfig.MediaItem> matches = new ArrayList<>();
            int succeeded = 0;
            for (SourceConfig.Source source : candidates) {
                if (generation != loadGeneration) return;
                if (source.searchUrl.isEmpty() || !usedEndpoints.add(source.searchUrl)) continue;
                try {
                    List<SourceConfig.MediaItem> found = SourceConfig.searchItems(source, text);
                    matches.addAll(found);
                    if (!found.isEmpty()) {
                        List<SourceConfig.MediaItem> partial = new ArrayList<>(matches);
                        main.post(() -> {
                            if (!canRender(generation)) return;
                            adapter.setItems(partial);
                            statusText.setText(getString(R.string.search_active, text));
                        });
                    }
                    succeeded++;
                } catch (Exception ignored) {
                    // A provider outage does not prevent results from other providers.
                }
            }
            boolean searchSucceeded = succeeded > 0;
            main.post(() -> {
                if (!canRender(generation)) return;
                adapter.setItems(matches);
                if (matches.isEmpty()) {
                    statusText.setText(searchSucceeded ? R.string.no_search_matches : R.string.load_failed);
                } else {
                    statusText.setText(getString(R.string.search_active, text));
                }
                statusText.setVisibility(View.VISIBLE);
            });
        });
    }

    private void showSettings() {
        TvMenu.show(this, R.string.btn_config, new CharSequence[] {
                getString(R.string.btn_refresh),
                getString(R.string.sources_url_title),
                getString(R.string.check_app_update)
        }, -1, choice -> {
            switch (choice) {
                case 0: reloadSources(); break;
                case 1: showSourcesUrlDialog(); break;
                case 2: AppUpdate.check(this); break;
            }
        });
    }

    private void reloadSources() {
        int generation = ++loadGeneration;
        String categoryId = selected == null ? null : selected.id;
        categoryButton.setEnabled(false);
        searchButton.setEnabled(false);
        moreButton.setVisibility(View.GONE);
        statusText.setText(R.string.loading);
        statusText.setVisibility(View.VISIBLE);
        IO.execute(() -> {
            List<SourceConfig.Source> loaded = SourceConfig.loadSources(this);
            main.post(() -> {
                if (!canRender(generation)) return;
                sources = loaded;
                if (sources.isEmpty()) {
                    selected = null;
                    adapter = null;
                    grid.setAdapter(null);
                    categoryButton.setText(R.string.categories);
                    statusText.setText(R.string.empty_list);
                    return;
                }
                SourceConfig.Source restored = sources.get(0);
                for (SourceConfig.Source source : sources) {
                    if (source.id.equals(categoryId)) {
                        restored = source;
                        break;
                    }
                }
                selectCategory(restored);
            });
        });
    }

    private void selectCategory(SourceConfig.Source source) {
        ++loadGeneration;
        selected = source;
        query = "";
        searchButton.setSelected(false);
        loadedItems.clear();
        loadedIds.clear();
        nextPage = 1;
        loading = false;
        hasMore = "json_api".equals(source.type) && source.catalogUrl.contains("{page}");
        boolean live = "m3u".equals(source.type);
        grid.setLayoutManager(new GridLayoutManager(this, columnCount(live)));
        adapter = new MediaAdapter(source, live);
        grid.setAdapter(adapter);
        categoryButton.setText(getString(R.string.category_selected, categoryName(source)));
        categoryButton.setEnabled(true);
        searchButton.setEnabled(true);
        loadPage();
    }

    private void loadPage() {
        if (loading) return;
        int page = nextPage;
        int generation = loadGeneration;
        SourceConfig.Source source = selected;
        loading = true;
        updateMoreButton();
        if (loadedItems.isEmpty()) {
            statusText.setText(R.string.loading);
            statusText.setVisibility(View.VISIBLE);
        }
        IO.execute(() -> {
            try {
                List<SourceConfig.MediaItem> result = SourceConfig.fetchItems(source, page);
                main.post(() -> {
                    if (!canRender(generation)) return;
                    int previousCount = loadedItems.size();
                    for (SourceConfig.MediaItem item : result) {
                        if (loadedIds.add(item.id)) loadedItems.add(item);
                    }
                    if (previousCount == loadedItems.size()) hasMore = false;
                    nextPage++;
                    loading = false;
                    adapter.setItems(new ArrayList<>(loadedItems));
                    statusText.setText(R.string.empty_list);
                    statusText.setVisibility(loadedItems.isEmpty() ? View.VISIBLE : View.GONE);
                    updateMoreButton();
                    if (moreButton.hasFocus() && !hasMore) categoryButton.requestFocus();
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (!canRender(generation)) return;
                    loading = false;
                    updateMoreButton();
                    statusText.setText(R.string.load_failed);
                    statusText.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void updateMoreButton() {
        moreButton.setVisibility(hasMore ? View.VISIBLE : View.GONE);
        moreButton.setEnabled(!loading);
        moreButton.setText(loading ? R.string.loading : R.string.load_more);
    }

    private boolean canRender(int generation) {
        return generation == loadGeneration && !isFinishing() && !isDestroyed();
    }

    private int columnCount(boolean live) {
        int availableWidth = getResources().getConfiguration().screenWidthDp - 64;
        return Math.max(2, Math.min(live ? 5 : 6, availableWidth / (live ? 155 : 115)));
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
                .setView(TvMenu.insetInput(this, input))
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
        private List<SourceConfig.MediaItem> items = new ArrayList<>();
        private final boolean live;

        MediaAdapter(SourceConfig.Source source, boolean live) {
            this.source = source;
            this.live = live;
        }

        void setItems(List<SourceConfig.MediaItem> items) {
            List<SourceConfig.MediaItem> previous = this.items;
            this.items = items;
            if (items.size() >= previous.size() && items.subList(0, previous.size()).equals(previous)) {
                notifyItemRangeInserted(previous.size(), items.size() - previous.size());
            } else {
                notifyDataSetChanged();
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_media, parent, false);
            Holder holder = new Holder(v);
            holder.poster.getLayoutParams().height = dp(live ? 74 : 168);
            holder.poster.setScaleType(live ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            if (live) holder.poster.setPadding(dp(9), dp(5), dp(9), dp(5));
            return holder;
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            SourceConfig.MediaItem item = items.get(position);
            SourceConfig.Source itemSource = source;
            if (itemSource == null) {
                for (SourceConfig.Source candidate : sources) {
                    if (candidate.id.equals(item.sourceId)) {
                        itemSource = candidate;
                        break;
                    }
                }
            }
            SourceConfig.Source destination = itemSource;
            holder.title.setText(item.title);
            holder.itemView.setContentDescription(source == null && destination != null
                    ? item.title + " · " + destination.name : item.title);
            ImageLoader.load(holder.poster, item.poster);
            holder.itemView.setOnClickListener(destination == null ? null
                    : v -> DetailActivity.launch(MainActivity.this, destination, item));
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
