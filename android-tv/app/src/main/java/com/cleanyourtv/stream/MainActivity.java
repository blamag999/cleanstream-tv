package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.os.Handler;
import android.os.Looper;
import android.content.Context;
import android.text.Editable;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {

    private static final String HIDDEN_MOVIE_SOURCES = "hidden_movie_sources";
    private static final ExecutorService IO = Executors.newFixedThreadPool(3);
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private final Runnable submitGlobalSearch = this::searchAllSources;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final List<SourceConfig.MediaItem> loadedItems = new ArrayList<>();
    private final Set<String> loadedIds = new HashSet<>();
    private List<SourceConfig.Source> sources = new ArrayList<>();
    private List<SourceConfig.Source> sidebarSources = new ArrayList<>();
    private Set<String> hiddenMovieSources;
    private SourceConfig.Source selected;
    private String query = "";
    private boolean globalSearch;
    private boolean historyMode;
    private boolean pageFailed;
    private boolean updatingSearchField;
    private volatile int loadGeneration;
    private int nextPage = 1;
    private boolean loading;
    private boolean hasMore;
    private RecyclerView grid;
    private MediaAdapter adapter;
    private TextView statusText;
    private View watchUndoBar;
    private View watchUndoAction;
    private WatchHistory.Entry removedEntry;
    private int removedPosition;
    private final Runnable dismissWatchUndo = () -> closeWatchUndo(true);
    private TextView focusedTitle;
    private final ViewTreeObserver.OnGlobalFocusChangeListener gridFocusListener =
            (oldFocus, newFocus) -> updateFocusedTitle(newFocus);
    private LinearLayout sidebar;
    private EditText searchField;
    private TextView moreButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        grid = findViewById(R.id.grid);
        statusText = findViewById(R.id.statusText);
        watchUndoBar = findViewById(R.id.watchUndoBar);
        watchUndoAction = findViewById(R.id.watchUndoAction);
        watchUndoAction.setOnClickListener(v -> undoWatchRemoval());
        focusedTitle = findViewById(R.id.focusedTitle);
        grid.getViewTreeObserver().addOnGlobalFocusChangeListener(gridFocusListener);
        sidebar = findViewById(R.id.categorySidebar);
        hiddenMovieSources = new HashSet<>(getSharedPreferences(SourceConfig.PREFS, MODE_PRIVATE)
                .getStringSet(HIDDEN_MOVIE_SOURCES, java.util.Collections.emptySet()));
        searchField = findViewById(R.id.searchField);
        moreButton = findViewById(R.id.btnLoadMore);
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (!updatingSearchField) onQueryChanged(text.toString().trim());
            }
            @Override public void afterTextChanged(Editable text) {}
        });
        searchField.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(view.getWindowToken(), 0);
            if (globalSearch && !query.isEmpty()) {
                main.removeCallbacks(submitGlobalSearch);
                searchAllSources();
            }
            return true;
        });
        moreButton.setOnClickListener(v -> loadPage());
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recycler, int dx, int dy) {
                if (dy > 0) grid.post(MainActivity.this::maybeLoadNextPage);
            }
        });
        findViewById(R.id.btnConfig).setOnClickListener(v -> showSettings());
        reloadSources();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (historyMode) renderHistory();
    }

    private void rebuildSidebar() {
        sidebar.removeAllViews();
        sidebarSources = visibleSidebarSources();
        addSidebarRow(getString(R.string.continue_watching), this::selectHistory);
        addSidebarRow(getString(R.string.global_search), () -> {
            if (!globalSearch) selectGlobalSearch();
            searchField.requestFocus();
        });
        for (SourceConfig.Source source : sidebarSources) {
            addSidebarRow(categoryName(source), () -> {
                if (globalSearch || historyMode || selected != source) selectCategory(source);
            });
        }
        updateSidebarSelection();
    }

    private void addSidebarRow(String label, Runnable action) {
        TextView row = new TextView(this, null, 0, R.style.TvMenuRow);
        row.setText(label);
        row.setTextSize(13);
        row.setPadding(dp(10), 0, dp(8), 0);
        row.setSingleLine(false);
        row.setId(View.generateViewId());
        row.setMaxLines(2);
        row.setEllipsize(TextUtils.TruncateAt.END);
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
        layout.bottomMargin = dp(2);
        sidebar.addView(row, layout);
    }

    private void updateSidebarSelection() {
        int selectedIndex = sidebarSources.indexOf(selected);
        int selectedRow = historyMode ? 0 : globalSearch ? 1 : selectedIndex < 0 ? -1 : selectedIndex + 2;
        for (int i = 0; i < sidebar.getChildCount(); i++) {
            View row = sidebar.getChildAt(i);
            row.setSelected(i == selectedRow);
            if (i == selectedRow && globalSearch) searchField.setNextFocusLeftId(row.getId());
        }
    }

    private String categoryName(SourceConfig.Source source) {
        if ("public-m3u-example".equals(source.id)) return getString(R.string.live_tv);
        if ("kkphim".equals(source.id)) return getString(R.string.kkphim_movies);
        return source.name;
    }

    private void onQueryChanged(String text) {
        if (query.equals(text)) return;
        query = text;
        if (globalSearch) refreshGlobalSearch();
    }

    private void refreshGlobalSearch() {
        ++loadGeneration;
        main.removeCallbacks(submitGlobalSearch);
        adapter.setItems(new ArrayList<>());
        statusText.setText(query.isEmpty() ? R.string.global_search_hint : R.string.loading);
        statusText.setVisibility(View.VISIBLE);
        if (!query.isEmpty()) main.postDelayed(submitGlobalSearch, 350);
    }

    private void clearSearchField() {
        main.removeCallbacks(submitGlobalSearch);
        query = "";
        updatingSearchField = true;
        searchField.setText("");
        updatingSearchField = false;
        searchField.setHint(R.string.global_search_hint);
    }

    private void selectGlobalSearch() {
        closeWatchUndo(false);
        ++loadGeneration;
        globalSearch = true;
        historyMode = false;
        clearSearchField();
        updateSidebarSelection();
        moreButton.setVisibility(View.GONE);
        grid.setLayoutManager(new GridLayoutManager(this, columnCount(false)));
        adapter = new MediaAdapter(null, false, false);
        grid.setAdapter(adapter);
        updateFocusedTitle(grid.findFocus());
        statusText.setText(R.string.global_search_hint);
        statusText.setVisibility(View.VISIBLE);
        searchField.setVisibility(View.VISIBLE);
        searchField.setEnabled(true);
    }

    private void selectHistory() {
        if (historyMode) return;
        ++loadGeneration;
        historyMode = true;
        globalSearch = false;
        clearSearchField();
        updateSidebarSelection();
        moreButton.setVisibility(View.GONE);
        grid.setLayoutManager(new GridLayoutManager(this, gridWidthDp() >= 520 ? 2 : 1));
        adapter = new MediaAdapter(null, false, true);
        grid.setAdapter(adapter);
        updateFocusedTitle(grid.findFocus());
        searchField.setVisibility(View.GONE);
        renderHistory();
    }

    private void renderHistory() {
        if (adapter == null) return;
        Set<String> enabledSources = new HashSet<>();
        for (SourceConfig.Source source : sources) enabledSources.add(source.id);
        List<SourceConfig.MediaItem> items = new ArrayList<>();
        for (WatchHistory.Entry entry : WatchHistory.list(this)) {
            if (enabledSources.contains(entry.item.sourceId)) items.add(entry.item);
        }
        adapter.setItems(items);
        statusText.setText(R.string.continue_watching_empty);
        statusText.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean showWatchItemMenu(MediaAdapter.Holder holder, SourceConfig.Source source,
                                      SourceConfig.MediaItem item) {
        int position = holder.getBindingAdapterPosition();
        if (!historyMode || position == RecyclerView.NO_POSITION) return false;
        TvMenu.show(this, R.string.watch_item_menu, new CharSequence[] {
                getString(R.string.watch_resume), getString(R.string.watch_remove)
        }, -1, choice -> {
            if (choice == 0) {
                PlayerActivity.launch(this, source, item);
            } else {
                removeWatchItem(item, position);
            }
        });
        return true;
    }

    private void removeWatchItem(SourceConfig.MediaItem item, int position) {
        WatchHistory.Entry removed = WatchHistory.remove(this, item);
        if (removed == null) return;
        removedEntry = removed;
        removedPosition = Math.max(0, position);
        renderHistory();
        watchUndoBar.setVisibility(View.VISIBLE);
        watchUndoAction.requestFocus();
        main.removeCallbacks(dismissWatchUndo);
        main.postDelayed(dismissWatchUndo, 7_000);
    }

    private void undoWatchRemoval() {
        if (removedEntry == null) return;
        WatchHistory.restore(this, removedEntry);
        renderHistory();
        closeWatchUndo(true);
    }

    private void closeWatchUndo(boolean restoreFocus) {
        main.removeCallbacks(dismissWatchUndo);
        removedEntry = null;
        boolean hadFocus = watchUndoBar.hasFocus();
        watchUndoBar.setVisibility(View.GONE);
        if (!restoreFocus || !hadFocus || !historyMode) return;
        View historyRow = sidebar.getChildAt(0);
        if (historyRow != null) historyRow.requestFocus();
        if (adapter == null || adapter.getItemCount() == 0) return;
        int position = Math.min(removedPosition, adapter.getItemCount() - 1);
        grid.post(() -> {
            if (!historyMode || (historyRow != null && !historyRow.hasFocus())) return;
            RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(position);
            if (holder != null) holder.itemView.requestFocus();
        });
    }

    private void searchAllSources() {
        if (!globalSearch || query.isEmpty()) return;
        int generation = ++loadGeneration;
        String text = query;
        List<SourceConfig.Source> candidates = visibleSidebarSources();
        Set<String> partiallyHiddenProviders = new HashSet<>();
        Set<String> partiallyHiddenDetails = new HashSet<>();
        for (SourceConfig.Source source : sources) {
            if ("json_api".equals(source.type) && hiddenMovieSources.contains(source.id)) {
                partiallyHiddenProviders.add(source.providerId);
                if (!source.detailUrl.isEmpty()) partiallyHiddenDetails.add(source.detailUrl);
            }
        }
        candidates.sort((left, right) -> Boolean.compare(left.searchUrl.isEmpty(), right.searchUrl.isEmpty()));
        IO.execute(() -> {
            Set<String> visitedApis = new HashSet<>();
            Set<String> searchableCatalogs = new HashSet<>();
            for (SourceConfig.Source source : candidates) {
                if (canUseSearchApi(source, partiallyHiddenProviders, partiallyHiddenDetails)) {
                    searchableCatalogs.add(source.detailUrl);
                }
            }
            List<SourceConfig.MediaItem> matches = new ArrayList<>();
            boolean succeeded = false;
            for (SourceConfig.Source source : candidates) {
                if (generation != loadGeneration) return;
                try {
                    List<SourceConfig.MediaItem> found;
                    if (canUseSearchApi(source, partiallyHiddenProviders, partiallyHiddenDetails)) {
                        if (!visitedApis.add(source.searchUrl)) continue;
                        found = SourceConfig.searchItems(source, text);
                    } else if ("m3u".equals(source.type) || !searchableCatalogs.contains(source.detailUrl)) {
                        found = filterByName(SourceConfig.fetchItems(source, 1), text);
                    } else {
                        continue;
                    }
                    matches.addAll(found);
                    succeeded = true;
                    if (!found.isEmpty()) {
                        List<SourceConfig.MediaItem> partial = new ArrayList<>(matches);
                        main.post(() -> {
                            if (!canRender(generation)) return;
                            adapter.setItems(partial);
                            statusText.setText(getString(R.string.search_active, text));
                        });
                    }
                } catch (Exception ignored) {
                    // A provider outage does not prevent results from other providers.
                }
            }
            boolean searchSucceeded = succeeded;
            main.post(() -> {
                if (!canRender(generation)) return;
                adapter.setItems(matches);
                if (matches.isEmpty()) {
                    statusText.setText(searchSucceeded ? R.string.no_search_matches : R.string.load_failed);
                } else {
                    statusText.setText(getString(R.string.search_active, text));
                }
            });
        });
    }

    private static boolean canUseSearchApi(SourceConfig.Source source, Set<String> hiddenProviders,
                                           Set<String> hiddenDetails) {
        // Provider-wide search APIs can return titles from a hidden sibling catalog.
        return !source.searchUrl.isEmpty()
                && !hiddenProviders.contains(source.providerId)
                && !hiddenDetails.contains(source.detailUrl);
    }

    private static String searchable(String value) {
        return ACCENTS.matcher(Normalizer.normalize(value.toLowerCase(Locale.ROOT),
                Normalizer.Form.NFD)).replaceAll("").replace('đ', 'd');
    }

    private static List<SourceConfig.MediaItem> filterByName(List<SourceConfig.MediaItem> items, String text) {
        String match = searchable(text);
        List<SourceConfig.MediaItem> filtered = new ArrayList<>();
        for (SourceConfig.MediaItem item : items) {
            if (match.isEmpty() || searchable(item.title).contains(match)) filtered.add(item);
        }
        return filtered;
    }

    private void renderCategory() {
        if (adapter == null || globalSearch || historyMode) return;
        List<SourceConfig.MediaItem> results = new ArrayList<>(loadedItems);
        adapter.setItems(results);
        updateMoreButton();
        if (!results.isEmpty()) {
            statusText.setVisibility(View.GONE);
        } else {
            statusText.setVisibility(View.VISIBLE);
            statusText.setText(loading ? R.string.loading : R.string.empty_list);
        }
    }

    private void showSettings() {
        TvMenu.show(this, R.string.btn_config, new CharSequence[] {
                getString(R.string.movie_sources_settings),
                getString(R.string.btn_refresh),
                getString(R.string.sources_url_title),
                getString(R.string.check_app_update)
        }, -1, choice -> {
            switch (choice) {
                case 0: showMovieSourceVisibility(); break;
                case 1: reloadSources(); break;
                case 2: showSourcesUrlDialog(); break;
                case 3: AppUpdate.check(this); break;
            }
        });
    }

    private List<SourceConfig.Source> visibleSidebarSources() {
        List<SourceConfig.Source> visible = new ArrayList<>();
        for (SourceConfig.Source source : sources) {
            if (!"json_api".equals(source.type) || !hiddenMovieSources.contains(source.id)) visible.add(source);
        }
        return visible;
    }

    private void showMovieSourceVisibility() {
        List<SourceConfig.Source> movieSources = new ArrayList<>();
        for (SourceConfig.Source source : sources) {
            if ("json_api".equals(source.type)) movieSources.add(source);
        }
        if (movieSources.isEmpty()) {
            Toast.makeText(this, R.string.no_movie_sources, Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] labels = new CharSequence[movieSources.size()];
        boolean[] checked = new boolean[movieSources.size()];
        for (int i = 0; i < movieSources.size(); i++) {
            SourceConfig.Source source = movieSources.get(i);
            labels[i] = categoryName(source);
            checked[i] = !hiddenMovieSources.contains(source.id);
        }
        Set<String> changes = new HashSet<>(hiddenMovieSources);
        new AlertDialog.Builder(this)
                .setTitle(R.string.movie_sources_settings)
                .setMultiChoiceItems(labels, checked, (dialog, which, visible) -> {
                    String id = movieSources.get(which).id;
                    if (visible) changes.remove(id);
                    else changes.add(id);
                })
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    if (changes.equals(hiddenMovieSources)) return;
                    hiddenMovieSources = changes;
                    getSharedPreferences(SourceConfig.PREFS, MODE_PRIVATE).edit()
                            .putStringSet(HIDDEN_MOVIE_SOURCES, new HashSet<>(changes)).apply();
                    rebuildSidebar();
                    if (globalSearch) {
                        refreshGlobalSearch();
                    } else if (!historyMode && !sidebarSources.contains(selected)) {
                        openVisibleCategory(null);
                    }
                })
                .show();
    }

    private void openVisibleCategory(String preferredId) {
        for (SourceConfig.Source source : sidebarSources) {
            if (source.id.equals(preferredId)) {
                selectCategory(source);
                return;
            }
        }
        if (sidebarSources.isEmpty()) {
            selected = null;
            selectGlobalSearch();
        } else {
            selectCategory(sidebarSources.get(0));
        }
    }

    private void reloadSources() {
        closeWatchUndo(false);
        int generation = ++loadGeneration;
        String categoryId = selected == null ? null : selected.id;
        boolean restoreGlobal = globalSearch;
        boolean restoreHistory = historyMode;
        historyMode = false;
        String previousQuery = query;
        main.removeCallbacks(submitGlobalSearch);
        sidebar.removeAllViews();
        focusedTitle.setText(null);
        searchField.setEnabled(false);
        searchField.setVisibility(View.GONE);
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
                    statusText.setText(R.string.empty_list);
                    return;
                }
                selected = null;
                rebuildSidebar();
                if (restoreHistory) {
                    selectHistory();
                } else if (restoreGlobal) {
                    selectGlobalSearch();
                    searchField.setText(previousQuery);
                } else {
                    openVisibleCategory(categoryId);
                }
            });
        });
    }

    private void selectCategory(SourceConfig.Source source) {
        closeWatchUndo(false);
        ++loadGeneration;
        selected = source;
        globalSearch = false;
        historyMode = false;
        pageFailed = false;
        clearSearchField();
        updateSidebarSelection();
        loadedItems.clear();
        loadedIds.clear();
        nextPage = 1;
        loading = false;
        hasMore = "json_api".equals(source.type) && source.catalogUrl.contains("{page}");
        boolean live = "m3u".equals(source.type);
        grid.setLayoutManager(new GridLayoutManager(this, columnCount(live)));
        adapter = new MediaAdapter(source, live, false);
        grid.setAdapter(adapter);
        updateFocusedTitle(grid.findFocus());
        searchField.setVisibility(View.GONE);
        loadPage();
    }

    private void loadPage() {
        if (selected == null || globalSearch || historyMode || loading || (nextPage > 1 && !hasMore)) return;
        pageFailed = false;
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
                    renderCategory();
                    if (canRender(generation) && query.isEmpty()) {
                        grid.post(() -> {
                            if (canRender(generation) && !grid.canScrollVertically(1)) maybeLoadNextPage();
                        });
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (!canRender(generation)) return;
                    loading = false;
                    pageFailed = true;
                    updateMoreButton();
                    statusText.setText(R.string.load_failed);
                    statusText.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void maybeLoadNextPage() {
        if (globalSearch || historyMode || !hasMore || loading || pageFailed || adapter == null) return;
        GridLayoutManager layout = (GridLayoutManager) grid.getLayoutManager();
        int lastVisible = layout.findLastVisibleItemPosition();
        if (lastVisible != RecyclerView.NO_POSITION
                && lastVisible >= adapter.getItemCount() - layout.getSpanCount() - 1) {
            loadPage();
        }
    }

    private void updateMoreButton() {
        boolean show = !loading && pageFailed;
        if (!show && moreButton.hasFocus()) {
            View row = sidebar.getChildAt(sidebarSources.indexOf(selected) + 2);
            if (row != null) row.requestFocus();
        }
        moreButton.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            View focused = getCurrentFocus();
            if (historyMode && event.getKeyCode() == KeyEvent.KEYCODE_MENU && focused != null) {
                RecyclerView.ViewHolder holder = grid.findContainingViewHolder(focused);
                if (holder != null && holder.itemView.isLongClickable()) {
                    if (event.getRepeatCount() == 0) holder.itemView.performLongClick();
                    return true;
                }
            }
            if (focused != null && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT
                    && focused.getParent() == sidebar && focusClosest(grid, focused, true)) {
                return true;
            }
            if (focused != null && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT) {
                RecyclerView.ViewHolder holder = grid.findContainingViewHolder(focused);
                if (holder != null && isFirstColumn(holder.itemView)
                        && focusClosest(sidebar, holder.itemView, false)) return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean focusClosest(ViewGroup target, View from, boolean firstColumn) {
        Rect current = new Rect();
        if (!from.getGlobalVisibleRect(current)) return false;
        Rect bounds = new Rect();
        View nearest = null;
        int distance = Integer.MAX_VALUE;
        for (int i = 0; i < target.getChildCount(); i++) {
            View candidate = target.getChildAt(i);
            if (!candidate.isFocusable() || !candidate.getGlobalVisibleRect(bounds)
                    || (firstColumn && !isFirstColumn(candidate))) continue;
            int delta = Math.abs(current.centerY() - bounds.centerY());
            if (delta < distance) {
                distance = delta;
                nearest = candidate;
            }
        }
        return nearest != null && nearest.requestFocus();
    }

    private boolean isFirstColumn(View card) {
        return card.getLayoutParams() instanceof GridLayoutManager.LayoutParams
                && ((GridLayoutManager.LayoutParams) card.getLayoutParams()).getSpanIndex() == 0;
    }

    private void updateFocusedTitle(View focus) {
        focusedTitle.setVisibility(historyMode ? View.GONE : View.VISIBLE);
        RecyclerView.ViewHolder holder = focus == null ? null : grid.findContainingViewHolder(focus);
        if (!historyMode && holder instanceof MediaAdapter.Holder
                && holder.getBindingAdapter() == adapter) {
            showFocusedTitle(((MediaAdapter.Holder) holder).title.getText());
        } else {
            focusedTitle.setText(null);
        }
    }

    private void showFocusedTitle(CharSequence title) {
        int width = focusedTitle.getWidth() - focusedTitle.getTotalPaddingLeft()
                - focusedTitle.getTotalPaddingRight();
        TextPaint paint = new TextPaint(focusedTitle.getPaint());
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12,
                getResources().getDisplayMetrics()));
        boolean needsMarquee = width > 0 && StaticLayout.Builder
                .obtain(title, 0, title.length(), paint, width)
                .setMaxLines(3)
                .build().getLineCount() > 2;
        focusedTitle.setSingleLine(needsMarquee);
        focusedTitle.setMaxLines(needsMarquee ? 1 : 2);
        focusedTitle.setEllipsize(needsMarquee ? TextUtils.TruncateAt.MARQUEE : null);
        focusedTitle.setSelected(needsMarquee);
        if (needsMarquee) {
            focusedTitle.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
            focusedTitle.setTextSize(18);
        } else {
            focusedTitle.setAutoSizeTextTypeUniformWithConfiguration(12, 20, 1, TypedValue.COMPLEX_UNIT_SP);
        }
        focusedTitle.setText(title);
    }

    @Override
    protected void onDestroy() {
        ++loadGeneration;
        main.removeCallbacksAndMessages(null);
        grid.getViewTreeObserver().removeOnGlobalFocusChangeListener(gridFocusListener);
        super.onDestroy();
    }

    private boolean canRender(int generation) {
        return generation == loadGeneration && !isFinishing() && !isDestroyed();
    }

    private int columnCount(boolean live) {
        return Math.max(2, Math.min(5, gridWidthDp() / (live ? 155 : 130)));
    }

    private int gridWidthDp() {
        return getResources().getConfiguration().screenWidthDp - 220;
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
        private final boolean horizontal;

        MediaAdapter(SourceConfig.Source source, boolean live, boolean horizontal) {
            this.source = source;
            this.live = live;
            this.horizontal = horizontal;
        }

        void setItems(List<SourceConfig.MediaItem> items) {
            List<SourceConfig.MediaItem> previous = this.items;
            this.items = items;
            if (items.size() > previous.size() && items.subList(0, previous.size()).equals(previous)) {
                notifyItemRangeInserted(previous.size(), items.size() - previous.size());
            } else if (!items.equals(previous)) {
                notifyDataSetChanged();
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int layout = horizontal ? R.layout.item_watching : R.layout.item_media;
            View v = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
            Holder holder = new Holder(v);
            if (!horizontal) {
                int imageWidth = Math.max(60, gridWidthDp() / columnCount(live) - 20);
                holder.poster.getLayoutParams().height = dp(live ? imageWidth * 9 / 16 : imageWidth * 3 / 2);
                holder.poster.setScaleType(live ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
                if (live) holder.poster.setPadding(dp(9), dp(5), dp(9), dp(5));
            }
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
            if (!horizontal && holder.itemView.hasFocus() && this == adapter) {
                showFocusedTitle(item.title);
            }
            holder.itemView.setContentDescription(source == null && destination != null
                    ? item.title + " · " + destination.name : item.title);
            WatchHistory.Entry history = horizontal ? WatchHistory.find(MainActivity.this, item) : null;
            if (horizontal) holder.progress.setVisibility(history == null ? View.GONE : View.VISIBLE);
            if (history != null) {
                holder.progress.setText(getString(R.string.resume_at, history.episode,
                        SkipRanges.formatClock(history.position)));
                holder.itemView.setContentDescription(item.title + " · " + holder.progress.getText());
            }
            ImageLoader.load(holder.poster, item.poster);
            holder.itemView.setOnClickListener(destination == null ? null
                    : v -> PlayerActivity.launch(MainActivity.this, destination, item));
            holder.itemView.setOnLongClickListener(horizontal && destination != null
                    ? v -> showWatchItemMenu(holder, destination, item) : null);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final ImageView poster;
            final TextView title;
            final TextView progress;

            Holder(View v) {
                super(v);
                poster = v.findViewById(R.id.poster);
                title = v.findViewById(R.id.title);
                progress = v.findViewById(R.id.watchProgress);
            }
        }
    }
}
