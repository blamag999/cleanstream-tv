package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

public final class MainActivity extends Activity {

    private static final String HIDDEN_MOVIE_SOURCES = "hidden_movie_sources";
    private static final ExecutorService IO = Executors.newFixedThreadPool(3);
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Interpolator FOCUS_INTERPOLATOR = new DecelerateInterpolator();
    private final Runnable submitGlobalSearch = this::searchAllSources;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final List<SourceConfig.MediaItem> loadedItems = new ArrayList<>();
    private final Set<String> loadedIds = new HashSet<>();
    private List<SourceConfig.Source> sources = new ArrayList<>();
    private List<SourceConfig.Source> sidebarSources = new ArrayList<>();
    private Set<String> hiddenMovieSources;
    private SourceConfig.Source selected;
    private SourceConfig.Source previousCategory;
    private boolean previousWasHistory;
    private String query = "";
    private String activeSearchQuery = "";
    private boolean globalSearch;
    private boolean historyMode;
    private boolean sourcesLoading;
    private boolean pageFailed;
    private boolean searchInProgress;
    private boolean searchFailed;
    private boolean focusResultsAfterSearch;
    private boolean updatingSearchField;
    private boolean initialFocusApplied;
    private volatile int loadGeneration;
    private int nextPage = 1;
    private boolean loading;
    private boolean hasMore;
    private TvLayoutMetrics metrics;

    private View mainRoot;
    private View sidebarScroll;
    private View contentColumn;
    private View btnConfig;
    private TextView homeVersion;
    private RecyclerView grid;
    private MediaAdapter adapter;
    private LinearLayout sidebar;

    private View searchBar;
    private EditText searchField;
    private TextView btnClearSearch;
    private View searchSummaryBar;
    private ProgressBar searchProgress;
    private TextView searchSummaryText;

    private View focusedBar;
    private TextView focusedBadge;
    private TextView focusedTitle;
    private final ViewTreeObserver.OnGlobalFocusChangeListener gridFocusListener =
            (oldFocus, newFocus) -> updateFocusedTitle(newFocus);

    private View watchUndoBar;
    private View watchUndoAction;
    private WatchHistory.Entry removedEntry;
    private int removedPosition;
    private final Runnable dismissWatchUndo = () -> closeWatchUndo(true);

    private View statePanel;
    private ProgressBar stateProgress;
    private ImageView stateIcon;
    private TextView stateTitle;
    private TextView stateMessage;
    private TextView btnStateAction;

    private View inlineStatusBar;
    private ProgressBar inlineProgress;
    private ImageView inlineErrorIcon;
    private TextView inlineStatusText;
    private TextView btnInlineRetry;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Configuration cfg = getResources().getConfiguration();
        metrics = TvLayoutMetrics.from(cfg.screenWidthDp, cfg.screenHeightDp);

        mainRoot = findViewById(R.id.mainRoot);
        sidebarScroll = findViewById(R.id.sidebarScroll);
        contentColumn = findViewById(R.id.contentColumn);
        btnConfig = findViewById(R.id.btnConfig);
        homeVersion = findViewById(R.id.homeVersion);
        updateHomeVersion();
        sidebar = findViewById(R.id.categorySidebar);
        grid = findViewById(R.id.grid);

        applyResponsiveLayout();

        searchBar = findViewById(R.id.searchBar);
        searchField = findViewById(R.id.searchField);
        btnClearSearch = findViewById(R.id.btnClearSearch);
        searchSummaryBar = findViewById(R.id.searchSummaryBar);
        searchProgress = findViewById(R.id.searchProgress);
        searchSummaryText = findViewById(R.id.searchSummaryText);

        focusedBar = findViewById(R.id.focusedBar);
        focusedBadge = findViewById(R.id.focusedBadge);
        focusedTitle = findViewById(R.id.focusedTitle);
        grid.getViewTreeObserver().addOnGlobalFocusChangeListener(gridFocusListener);

        watchUndoBar = findViewById(R.id.watchUndoBar);
        watchUndoAction = findViewById(R.id.watchUndoAction);
        watchUndoAction.setOnClickListener(v -> undoWatchRemoval());

        statePanel = findViewById(R.id.statePanel);
        stateProgress = findViewById(R.id.stateProgress);
        stateIcon = findViewById(R.id.stateIcon);
        stateTitle = findViewById(R.id.stateTitle);
        stateMessage = findViewById(R.id.stateMessage);
        btnStateAction = findViewById(R.id.btnStateAction);

        inlineStatusBar = findViewById(R.id.inlineStatusBar);
        inlineProgress = findViewById(R.id.inlineProgress);
        inlineErrorIcon = findViewById(R.id.inlineErrorIcon);
        inlineStatusText = findViewById(R.id.inlineStatusText);
        btnInlineRetry = findViewById(R.id.btnInlineRetry);

        hiddenMovieSources = new HashSet<>(getSharedPreferences(SourceConfig.PREFS, MODE_PRIVATE)
                .getStringSet(HIDDEN_MOVIE_SOURCES, java.util.Collections.emptySet()));

        searchField.setOnClickListener(v -> focusSearchInput(true));
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (!updatingSearchField) onQueryChanged(text.toString().trim());
            }
            @Override public void afterTextChanged(Editable text) {}
        });
        searchField.setOnEditorActionListener((view, action, event) -> {
            boolean isSubmit = action == EditorInfo.IME_ACTION_SEARCH
                    || action == EditorInfo.IME_ACTION_DONE
                    || action == EditorInfo.IME_ACTION_GO
                    || (action == EditorInfo.IME_NULL
                    && event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER);
            if (!isSubmit) return false;
            submitSearchFromIme();
            return true;
        });
        btnClearSearch.setOnClickListener(v -> clearSearchAndFocusInput());
        btnStateAction.setOnClickListener(v -> handleStateAction());
        btnInlineRetry.setOnClickListener(v -> loadPage());

        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recycler, int dx, int dy) {
                if (dy > 0) grid.post(MainActivity.this::maybeLoadNextPage);
            }
        });
        btnConfig.setOnClickListener(v -> showSettings());
        reloadSources();
    }

    private void applyResponsiveLayout() {
        mainRoot.setPadding(dp(metrics.outerHorizontalDp), dp(metrics.outerTopDp),
                dp(metrics.outerHorizontalDp), 0);
        ViewGroup.LayoutParams sidebarLp = sidebarScroll.getLayoutParams();
        sidebarLp.width = dp(metrics.sidebarWidthDp);
        sidebarScroll.setLayoutParams(sidebarLp);
        if (contentColumn.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams contentLp = (LinearLayout.LayoutParams) contentColumn.getLayoutParams();
            contentLp.setMarginStart(dp(metrics.contentGapDp));
            contentColumn.setLayoutParams(contentLp);
        }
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
            if (!globalSearch) selectGlobalSearch(true);
            else focusSearchInput(true);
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
        int minHeightPx = dp(46);
        row.setText(label);
        row.setTextSize(16);
        row.setPadding(dp(12), dp(8), dp(12), dp(8));
        row.setMinHeight(minHeightPx);
        row.setSingleLine(false);
        row.setMaxLines(2);
        row.setEllipsize(TextUtils.TruncateAt.END);
        row.setId(View.generateViewId());
        row.setOnClickListener(v -> action.run());
        row.setOnFocusChangeListener((v, hasFocus) -> {
            updateSidebarRowStyle(row, hasFocus || isSelectedSidebarRow(row));
            applyOverflowMarquee(row, hasFocus, 2, 0, minHeightPx);
            if (!hasFocus) {
                boolean selectedRow = isSelectedSidebarRow(row);
                row.setSelected(selectedRow);
                updateSidebarRowStyle(row, selectedRow);
            } else {
                Rect rect = new Rect(0, -dp(16), v.getWidth(), v.getHeight() + dp(16));
                v.requestRectangleOnScreen(rect, false);
            }
        });
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        layout.bottomMargin = dp(4);
        sidebar.addView(row, layout);
    }

    private void updateSidebarRowStyle(TextView row, boolean active) {
        row.setTypeface(Typeface.DEFAULT, active ? Typeface.BOLD : Typeface.NORMAL);
    }

    private boolean isSelectedSidebarRow(View row) {
        int selectedIndex = sidebarSources.indexOf(selected);
        int selectedRow = historyMode ? 0 : globalSearch ? 1 : selectedIndex < 0 ? -1 : selectedIndex + 2;
        return selectedRow >= 0 && sidebar.indexOfChild(row) == selectedRow;
    }

    private void updateSidebarSelection() {
        int selectedIndex = sidebarSources.indexOf(selected);
        int selectedRow = historyMode ? 0 : globalSearch ? 1 : selectedIndex < 0 ? -1 : selectedIndex + 2;
        for (int i = 0; i < sidebar.getChildCount(); i++) {
            View child = sidebar.getChildAt(i);
            boolean isSelected = i == selectedRow;
            child.setSelected(isSelected);
            if (child instanceof TextView) {
                updateSidebarRowStyle((TextView) child, isSelected || child.hasFocus());
            }
            if (isSelected && globalSearch) searchField.setNextFocusLeftId(child.getId());
        }
    }

    private View activeSidebarRow() {
        int selectedIndex = sidebarSources.indexOf(selected);
        int row = historyMode ? 0 : globalSearch ? 1 : selectedIndex < 0 ? 0 : selectedIndex + 2;
        if (row >= 0 && row < sidebar.getChildCount()) return sidebar.getChildAt(row);
        return sidebar.getChildCount() > 0 ? sidebar.getChildAt(0) : null;
    }

    private boolean focusActiveSidebarRow() {
        View row = activeSidebarRow();
        return row != null && row.requestFocus();
    }

    private String categoryName(SourceConfig.Source source) {
        if ("public-m3u-example".equals(source.id)) return getString(R.string.live_tv);
        if ("kkphim".equals(source.id)) return getString(R.string.kkphim_movies);
        return source.name;
    }

    private void onQueryChanged(String text) {
        if (query.equals(text)) return;
        query = text;
        if (!globalSearch) return;
        btnClearSearch.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        refreshGlobalSearch();
    }

    private void refreshGlobalSearch() {
        ++loadGeneration;
        main.removeCallbacks(submitGlobalSearch);
        searchFailed = false;
        activeSearchQuery = "";
        focusResultsAfterSearch = false;
        if (adapter != null) adapter.setItems(new ArrayList<>());
        if (query.isEmpty()) {
            searchInProgress = false;
        } else {
            searchInProgress = true;
            main.postDelayed(submitGlobalSearch, 350);
        }
        updateSearchSummary();
        renderUiState(false);
    }

    private void clearSearchField() {
        main.removeCallbacks(submitGlobalSearch);
        query = "";
        activeSearchQuery = "";
        searchInProgress = false;
        searchFailed = false;
        focusResultsAfterSearch = false;
        updatingSearchField = true;
        searchField.setText("");
        updatingSearchField = false;
        searchField.setHint(R.string.global_search_hint);
        btnClearSearch.setVisibility(View.GONE);
    }

    private void clearSearchAndFocusInput() {
        if (!globalSearch) return;
        clearSearchField();
        refreshGlobalSearch();
        focusSearchInput(true);
    }

    private void focusSearchInput(boolean openIme) {
        searchField.post(() -> {
            if (isFinishing() || isDestroyed() || !globalSearch || searchBar.getVisibility() != View.VISIBLE) return;
            searchField.requestFocus();
            int len = searchField.getText() == null ? 0 : searchField.getText().length();
            searchField.setSelection(len);
            if (openIme) {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchField, InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }

    private void hideSoftKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchField.getWindowToken(), 0);
    }

    private void submitSearchFromIme() {
        hideSoftKeyboard();
        if (!globalSearch || query.isEmpty()) return;
        if (query.equals(activeSearchQuery) && !searchInProgress && !searchFailed
                && adapter != null && adapter.getItemCount() > 0) {
            focusFirstVisibleGridItem();
            return;
        }
        focusResultsAfterSearch = true;
        if (query.equals(activeSearchQuery) && searchInProgress) return;
        main.removeCallbacks(submitGlobalSearch);
        searchAllSources();
    }

    private void selectGlobalSearch(boolean requestInputFocus) {
        if (!globalSearch) {
            previousWasHistory = historyMode;
            previousCategory = historyMode ? null : selected;
        }
        closeWatchUndo(false);
        ++loadGeneration;
        globalSearch = true;
        historyMode = false;
        pageFailed = false;
        clearSearchField();
        updateSidebarSelection();
        grid.setLayoutManager(new TvGridLayoutManager(this, metrics.columnCount(false), dp(22), dp(8)));
        adapter = new MediaAdapter(null, false, false);
        grid.setAdapter(adapter);
        searchBar.setVisibility(View.VISIBLE);
        searchField.setEnabled(true);
        updateSearchSummary();
        renderUiState(false);
        if (requestInputFocus) {
            initialFocusApplied = true;
            focusSearchInput(true);
        }
    }

    private void selectHistory() {
        if (historyMode) return;
        ++loadGeneration;
        historyMode = true;
        globalSearch = false;
        pageFailed = false;
        clearSearchField();
        updateSidebarSelection();
        grid.setLayoutManager(new TvGridLayoutManager(this, metrics.watchingColumnCount(), dp(22), dp(8)));
        adapter = new MediaAdapter(null, false, true);
        grid.setAdapter(adapter);
        hideSearchChrome();
        renderHistory();
    }

    private void hideSearchChrome() {
        hideSoftKeyboard();
        searchBar.setVisibility(View.GONE);
        searchField.setEnabled(false);
        searchSummaryBar.setVisibility(View.GONE);
        searchProgress.setVisibility(View.GONE);
        btnClearSearch.setVisibility(View.GONE);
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
        renderUiState(false);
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
        if (adapter == null || adapter.getItemCount() == 0) {
            focusActiveSidebarRow();
            return;
        }
        int position = Math.min(removedPosition, adapter.getItemCount() - 1);
        grid.post(() -> {
            if (!historyMode) return;
            RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(position);
            if (holder != null) holder.itemView.requestFocus();
            else if (!focusFirstVisibleGridItem()) focusActiveSidebarRow();
        });
    }

    private void searchAllSources() {
        if (!globalSearch || query.isEmpty()) return;
        int generation = ++loadGeneration;
        String text = query;
        activeSearchQuery = text;
        searchInProgress = true;
        searchFailed = false;
        updateSearchSummary();
        renderUiState(false);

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
            Set<String> seenKeys = new HashSet<>();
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
                    boolean added = false;
                    for (SourceConfig.MediaItem item : found) {
                        if (seenKeys.add(item.sourceId + "\0" + item.id)) {
                            matches.add(item);
                            added = true;
                        }
                    }
                    succeeded = true;
                    if (added) {
                        List<SourceConfig.MediaItem> partial = new ArrayList<>(matches);
                        main.post(() -> {
                            if (!canRender(generation)) return;
                            adapter.setItems(partial);
                            updateSearchSummary();
                            renderUiState(false);
                        });
                    }
                } catch (Exception ignored) {
                    // A provider outage does not prevent results from other providers.
                }
            }
            boolean searchSucceeded = succeeded;
            main.post(() -> {
                if (!canRender(generation)) return;
                searchInProgress = false;
                searchFailed = !searchSucceeded && matches.isEmpty();
                adapter.setItems(matches);
                updateSearchSummary();
                boolean shouldFocusAction = focusResultsAfterSearch && searchFailed;
                renderUiState(shouldFocusAction);
                if (focusResultsAfterSearch) {
                    focusResultsAfterSearch = false;
                    if (!matches.isEmpty() && (searchField.hasFocus() || getCurrentFocus() == null)) {
                        focusFirstVisibleGridItem();
                    }
                }
            });
        });
    }

    private void updateSearchSummary() {
        if (!globalSearch || query.isEmpty()) {
            searchSummaryBar.setVisibility(View.GONE);
            searchProgress.setVisibility(View.GONE);
            return;
        }
        searchSummaryBar.setVisibility(View.VISIBLE);
        int count = adapter == null ? 0 : adapter.getItemCount();
        if (searchInProgress) {
            searchProgress.setVisibility(View.VISIBLE);
            searchSummaryText.setText(count == 0
                    ? getString(R.string.search_searching, query)
                    : getString(R.string.search_summary_searching, query, count));
        } else if (searchFailed && count == 0) {
            searchProgress.setVisibility(View.GONE);
            searchSummaryText.setText(getString(R.string.search_summary_error, query));
        } else if (count == 0) {
            searchProgress.setVisibility(View.GONE);
            searchSummaryText.setText(getString(R.string.search_summary_empty, query));
        } else {
            searchProgress.setVisibility(View.GONE);
            searchSummaryText.setText(getString(R.string.search_summary_count, query, count));
        }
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
        renderUiState(false);
    }

    private void renderUiState(boolean focusActionOnError) {
        if (sourcesLoading) {
            showFullPanelLoading(getString(R.string.loading));
            return;
        }
        if (sources.isEmpty() || adapter == null) {
            hideInlineStatus();
            moveFocusOutOfHiddenViews(grid, null);
            grid.setVisibility(View.GONE);
            updateFocusedTitle(null);
            statePanel.setVisibility(View.VISIBLE);
            stateProgress.setVisibility(View.GONE);
            boolean online = isNetworkAvailable();
            stateIcon.setImageResource(online ? R.drawable.ic_state_empty : R.drawable.ic_state_error);
            stateIcon.setVisibility(View.VISIBLE);
            stateTitle.setText(online ? R.string.empty_list_title : R.string.error_no_network_title);
            stateMessage.setText(online ? R.string.empty_list_hint : R.string.error_no_network_hint);
            btnStateAction.setText(R.string.retry_load);
            btnStateAction.setVisibility(View.VISIBLE);
            if (focusActionOnError) requestStateActionFocus();
            return;
        }

        int itemCount = adapter.getItemCount();
        boolean hasQuery = !query.isEmpty();
        boolean isLoading = globalSearch ? searchInProgress : (!historyMode && loading);
        boolean isFailed = globalSearch ? searchFailed : (!historyMode && pageFailed);
        TvUiPolicy.ContentState state = TvUiPolicy.resolveContentState(
                itemCount, globalSearch, hasQuery, isLoading, isFailed);

        switch (state) {
            case CONTENT:
                if (btnStateAction.hasFocus()) {
                    grid.post(() -> {
                        if (!focusFirstVisibleGridItem()) focusActiveSidebarRow();
                    });
                }
                statePanel.setVisibility(View.GONE);
                grid.setVisibility(View.VISIBLE);
                updateInlinePaginationStatus();
                updateFocusedTitle(getCurrentFocus());
                break;

            case LOADING:
                showFullPanelLoading(globalSearch && hasQuery
                        ? getString(R.string.search_searching, query)
                        : getString(R.string.loading));
                break;

            case SEARCH_IDLE:
                showCenteredInfoPanel(R.drawable.ic_search,
                        getString(R.string.search_idle_title),
                        getString(R.string.search_idle_hint),
                        null);
                break;

            case EMPTY:
                if (historyMode) {
                    showCenteredInfoPanel(R.drawable.ic_state_empty,
                            getString(R.string.continue_watching_empty_title),
                            getString(R.string.continue_watching_empty),
                            null);
                } else if (globalSearch) {
                    showCenteredInfoPanel(R.drawable.ic_state_empty,
                            getString(R.string.search_empty_title, query),
                            getString(R.string.search_empty_hint),
                            getString(R.string.search_clear_action));
                } else {
                    showCenteredInfoPanel(R.drawable.ic_state_empty,
                            getString(R.string.empty_list_title),
                            getString(R.string.empty_list_hint),
                            getString(R.string.retry_load));
                }
                break;

            case NETWORK_ERROR:
                boolean online = isNetworkAvailable();
                boolean focusNeeded = focusActionOnError || grid.hasFocus() || btnInlineRetry.hasFocus();
                showCenteredInfoPanel(R.drawable.ic_state_error,
                        getString(online ? R.string.error_load_title : R.string.error_no_network_title),
                        getString(online ? R.string.error_load_hint : R.string.error_no_network_hint),
                        getString(R.string.retry_load));
                if (focusNeeded) requestStateActionFocus();
                break;
        }
    }

    private void showFullPanelLoading(String titleText) {
        hideInlineStatus();
        if (grid.hasFocus() || btnStateAction.hasFocus()) {
            if (globalSearch && searchField.isEnabled()) focusSearchInput(false);
            else focusActiveSidebarRow();
        }
        grid.setVisibility(View.GONE);
        updateFocusedTitle(null);
        statePanel.setVisibility(View.VISIBLE);
        stateProgress.setVisibility(View.VISIBLE);
        stateIcon.setVisibility(View.GONE);
        btnStateAction.setVisibility(View.GONE);
        stateTitle.setText(titleText);
        stateMessage.setText(R.string.loading_hint);
    }

    private void showCenteredInfoPanel(int iconRes, String title, String message, String actionLabel) {
        hideInlineStatus();
        if (grid.hasFocus()) {
            if (actionLabel == null) {
                if (globalSearch && searchField.isEnabled()) focusSearchInput(false);
                else focusActiveSidebarRow();
            }
        }
        grid.setVisibility(View.GONE);
        updateFocusedTitle(null);
        statePanel.setVisibility(View.VISIBLE);
        stateProgress.setVisibility(View.GONE);
        stateIcon.setImageResource(iconRes);
        stateIcon.setVisibility(View.VISIBLE);
        stateTitle.setText(title);
        stateMessage.setText(message);
        if (actionLabel != null) {
            btnStateAction.setText(actionLabel);
            btnStateAction.setVisibility(View.VISIBLE);
        } else {
            if (btnStateAction.hasFocus()) {
                if (globalSearch && searchField.isEnabled()) focusSearchInput(false);
                else focusActiveSidebarRow();
            }
            btnStateAction.setVisibility(View.GONE);
        }
    }

    private void requestStateActionFocus() {
        btnStateAction.post(() -> {
            if (!isFinishing() && !isDestroyed()
                    && statePanel.getVisibility() == View.VISIBLE
                    && btnStateAction.getVisibility() == View.VISIBLE
                    && !sidebar.hasFocus() && !searchField.hasFocus()) {
                btnStateAction.requestFocus();
            }
        });
    }

    private void updateInlinePaginationStatus() {
        if (globalSearch || historyMode) {
            hideInlineStatus();
            return;
        }
        if (loading) {
            if (btnInlineRetry.hasFocus()) {
                if (!focusLastVisibleGridItem()) focusActiveSidebarRow();
            }
            inlineStatusBar.setVisibility(View.VISIBLE);
            inlineProgress.setVisibility(View.VISIBLE);
            inlineErrorIcon.setVisibility(View.GONE);
            inlineStatusText.setText(R.string.loading_more);
            btnInlineRetry.setVisibility(View.GONE);
        } else if (pageFailed) {
            inlineStatusBar.setVisibility(View.VISIBLE);
            inlineProgress.setVisibility(View.GONE);
            inlineErrorIcon.setVisibility(View.VISIBLE);
            inlineStatusText.setText(isNetworkAvailable()
                    ? R.string.load_more_failed
                    : R.string.error_no_network_title);
            btnInlineRetry.setVisibility(View.VISIBLE);
        } else {
            hideInlineStatus();
        }
    }

    private void hideInlineStatus() {
        if (btnInlineRetry.hasFocus()) {
            if (grid.getVisibility() == View.VISIBLE && focusLastVisibleGridItem()) {
                // Focus moved cleanly back to the grid before hiding retry.
            } else {
                focusActiveSidebarRow();
            }
        }
        btnInlineRetry.setVisibility(View.GONE);
        inlineStatusBar.setVisibility(View.GONE);
    }

    private void moveFocusOutOfHiddenViews(View hiddenView, View fallback) {
        if (hiddenView != null && hiddenView.hasFocus()) {
            if (fallback != null) fallback.requestFocus();
            else focusActiveSidebarRow();
        }
    }

    private void handleStateAction() {
        if (sources.isEmpty()) {
            reloadSources();
        } else if (globalSearch && !searchFailed && !query.isEmpty()) {
            clearSearchAndFocusInput();
        } else if (globalSearch) {
            focusResultsAfterSearch = true;
            searchAllSources();
        } else {
            loadPage();
        }
    }

    private boolean isNetworkAvailable() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception ignored) {
            return true;
        }
    }

    private void updateHomeVersion() {
        try {
            android.content.pm.PackageInfo info =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            String versionName = info.versionName == null ? "—" : info.versionName;
            homeVersion.setText("v" + versionName);
        } catch (Exception ignored) {
            homeVersion.setText("");
        }
    }

    private void showSettings() {
        TvMenu.show(this, R.string.btn_config, new CharSequence[] {
                getString(R.string.movie_sources_settings),
                getString(R.string.btn_refresh),
                getString(R.string.sources_url_title),
                getString(R.string.check_app_update),
                getString(R.string.app_version_info),
                getString(R.string.playback_error_log),
                getString(R.string.backup_restore),
                "Phục hồi dữ liệu từ bản sao lưu"
        }, -1, choice -> {
            switch (choice) {
                case 0: showMovieSourceVisibility(); break;
                case 1: reloadSources(); break;
                case 2: showSourcesUrlDialog(); break;
                case 3: AppUpdate.check(this); break;
                case 4: showInstalledVersion(); break;
                case 5: showPlaybackLogs(); break;
                case 6: showBackupRestoreMenu(); break;
                case 7: startActivity(new android.content.Intent(this, RecoveryActivity.class)); break;
            }
        });
    }

    private void showBackupRestoreMenu() {
        TvMenu.show(this, R.string.backup_restore, new CharSequence[] {
                getString(R.string.backup_choose_folder),
                getString(R.string.backup_now),
                getString(R.string.backup_restore_action),
                getString(R.string.backup_manage_apks)
        }, -1, choice -> {
            switch (choice) {
                case 0: BackupManager.chooseFolder(this); break;
                case 1: createRecoveryBackup(); break;
                case 2:
                    if (!BackupManager.hasFolder(this)) {
                        Toast.makeText(this, R.string.backup_choose_folder_first, Toast.LENGTH_LONG).show();
                        BackupManager.chooseFolder(this);
                    } else {
                        BackupManager.requestRestore(this);
                    }
                    break;
                case 3: showApkBackups(); break;
            }
        });
    }

    private void createRecoveryBackup() {
        if (!BackupManager.hasFolder(this)) {
            Toast.makeText(this, R.string.backup_choose_folder_first, Toast.LENGTH_LONG).show();
            BackupManager.chooseFolder(this);
            return;
        }
        Toast.makeText(this, R.string.backup_working, Toast.LENGTH_SHORT).show();
        IO.execute(() -> {
            try {
                BackupManager.createBackup(this);
                runOnUiThread(() -> Toast.makeText(this, R.string.backup_done, Toast.LENGTH_LONG).show());
            } catch (Exception error) {
                runOnUiThread(() -> Toast.makeText(this,
                        getString(R.string.backup_failed, error.getMessage()), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showApkBackups() {
        IO.execute(() -> {
            try {
                List<String> apks = BackupManager.listApkBackups(this);
                runOnUiThread(() -> {
                    if (apks.isEmpty()) {
                        new AlertDialog.Builder(this).setTitle(R.string.backup_manage_apks)
                                .setMessage(R.string.backup_no_apks)
                                .setPositiveButton(android.R.string.ok, null).show();
                        return;
                    }
                    TvMenu.show(this, R.string.backup_manage_apks,
                            apks.toArray(new CharSequence[0]), -1,
                            choice -> showApkBackupActions(apks.get(choice)));
                });
            } catch (Exception error) {
                runOnUiThread(() -> Toast.makeText(this,
                        getString(R.string.backup_failed, error.getMessage()), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showApkBackupActions(String name) {
        boolean pinned = name.endsWith(".pinned.apk");
        new AlertDialog.Builder(this)
                .setTitle(name)
                .setItems(new CharSequence[] {
                        getString(pinned ? R.string.backup_unpin_apk : R.string.backup_pin_apk),
                        getString(R.string.backup_rollback_to_apk)
                }, (dialog, which) -> {
                    if (which == 0) {
                        IO.execute(() -> {
                            try {
                                BackupManager.togglePinned(this, name);
                                runOnUiThread(() -> Toast.makeText(this, R.string.backup_apk_pin_changed,
                                        Toast.LENGTH_SHORT).show());
                            } catch (Exception error) {
                                runOnUiThread(() -> Toast.makeText(this,
                                        getString(R.string.backup_failed, error.getMessage()),
                                        Toast.LENGTH_LONG).show());
                            }
                        });
                    } else {
                        confirmRollback(name);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmRollback(String apkName) {
        String warning = getString(R.string.backup_rollback_warning, apkName);
        if (!BackupManager.supportsRestore(apkName)) {
            warning += "\n\n" + getString(R.string.backup_rollback_legacy_warning);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.backup_rollback_title)
                .setMessage(warning)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.backup_prepare_rollback, (dialog, which) -> {
                    if (!BackupManager.hasFolder(this)) {
                        Toast.makeText(this, R.string.backup_choose_folder_first, Toast.LENGTH_LONG).show();
                        BackupManager.chooseFolder(this);
                        return;
                    }
                    IO.execute(() -> {
                        try {
                            BackupManager.createBackup(this);
                            runOnUiThread(() -> {
                                int steps = BackupManager.supportsRestore(apkName)
                                        ? R.string.backup_rollback_steps : R.string.backup_rollback_steps_legacy;
                                new AlertDialog.Builder(this)
                                        .setTitle(R.string.backup_rollback_steps_title)
                                        .setMessage(getString(steps, apkName))
                                        .setPositiveButton(android.R.string.ok, null)
                                        .show();
                            });
                        } catch (Exception error) {
                            runOnUiThread(() -> new AlertDialog.Builder(this)
                                    .setTitle(R.string.backup_failed_title)
                                    .setMessage(getString(R.string.backup_failed, error.getMessage()))
                                    .setPositiveButton(android.R.string.ok, null)
                                    .show());
                        }
                    });
                })
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == BackupManager.REQUEST_FOLDER) {
            if (BackupManager.acceptFolderResult(this, resultCode, data)) {
                Toast.makeText(this, R.string.backup_folder_selected, Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == BackupManager.REQUEST_RESTORE
                && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            android.net.Uri backup = data.getData();
            new AlertDialog.Builder(this)
                    .setTitle(R.string.backup_restore_action)
                    .setMessage(R.string.backup_restore_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.backup_restore_action, (dialog, which) -> IO.execute(() -> {
                        try {
                            BackupManager.restoreBackup(this, backup);
                            runOnUiThread(() -> {
                                Toast.makeText(this, R.string.backup_restore_done, Toast.LENGTH_LONG).show();
                                reloadSources();
                                if (historyMode) renderHistory();
                            });
                        } catch (Exception error) {
                            runOnUiThread(() -> Toast.makeText(this,
                                    getString(R.string.backup_failed, error.getMessage()), Toast.LENGTH_LONG).show());
                        }
                    }))
                    .show();
        }
    }

    private void showPlaybackLogs() {
        List<String> entries = PlaybackErrorLog.formattedEntries(this);
        if (entries.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.playback_error_log)
                    .setMessage(R.string.playback_error_log_empty)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }
        CharSequence[] labels = entries.toArray(new CharSequence[0]);
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.playback_error_log_count, entries.size()))
                .setItems(labels, (dialog, which) -> new AlertDialog.Builder(this)
                        .setTitle(R.string.playback_error_log_detail)
                        .setMessage(entries.get(which))
                        .setPositiveButton(android.R.string.ok, null)
                        .show())
                .setNeutralButton(R.string.playback_error_log_clear, (dialog, which) -> {
                    PlaybackErrorLog.clear(this);
                    Toast.makeText(this, R.string.playback_error_log_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showInstalledVersion() {
        try {
            android.content.pm.PackageInfo info =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            String versionName = info.versionName == null ? "—" : info.versionName;
            long versionCode = android.os.Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            new AlertDialog.Builder(this)
                    .setTitle(R.string.app_version_info)
                    .setMessage(getString(R.string.app_version_details, versionName, versionCode))
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        } catch (Exception error) {
            Toast.makeText(this, R.string.app_version_read_failed, Toast.LENGTH_SHORT).show();
        }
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
            selectGlobalSearch(true);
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
        globalSearch = false;
        sourcesLoading = true;
        String previousQuery = query;
        main.removeCallbacks(submitGlobalSearch);
        sidebar.removeAllViews();
        focusedTitle.setSelected(false);
        focusedBar.setVisibility(View.GONE);
        hideSearchChrome();
        renderUiState(false);
        IO.execute(() -> {
            List<SourceConfig.Source> loaded = SourceConfig.loadSources(this);
            main.post(() -> {
                if (!canRender(generation)) return;
                sourcesLoading = false;
                sources = loaded;
                if (sources.isEmpty()) {
                    selected = null;
                    adapter = null;
                    grid.setAdapter(null);
                    renderUiState(true);
                    return;
                }
                selected = null;
                rebuildSidebar();
                if (restoreHistory) {
                    selectHistory();
                } else if (restoreGlobal) {
                    selectGlobalSearch(false);
                    updatingSearchField = true;
                    searchField.setText(previousQuery);
                    updatingSearchField = false;
                    query = previousQuery;
                    btnClearSearch.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                    refreshGlobalSearch();
                } else {
                    openVisibleCategory(categoryId);
                }
                if (!restoreGlobal) {
                    sidebar.post(() -> {
                        if (!isFinishing() && !isDestroyed() && (!initialFocusApplied || getCurrentFocus() == null)) {
                            View current = getCurrentFocus();
                            if (current == null || current == btnConfig) {
                                if (focusActiveSidebarRow()) initialFocusApplied = true;
                            }
                        }
                    });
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
        hideSearchChrome();
        updateSidebarSelection();
        loadedItems.clear();
        loadedIds.clear();
        nextPage = 1;
        loading = false;
        hasMore = "json_api".equals(source.type) && source.catalogUrl.contains("{page}");
        boolean live = "m3u".equals(source.type);
        grid.setLayoutManager(new TvGridLayoutManager(this, metrics.columnCount(live), dp(22), dp(8)));
        adapter = new MediaAdapter(source, live, false);
        grid.setAdapter(adapter);
        renderUiState(false);
        loadPage();
    }

    private void loadPage() {
        if (selected == null || globalSearch || historyMode || loading || (nextPage > 1 && !hasMore)) return;
        pageFailed = false;
        int page = nextPage;
        int generation = loadGeneration;
        SourceConfig.Source source = selected;
        loading = true;
        renderUiState(false);
        IO.execute(() -> {
            try {
                List<SourceConfig.MediaItem> result = SourceConfig.fetchItems(source, page);
                main.post(() -> {
                    if (!canRender(generation)) return;
                    int previousCount = loadedItems.size();
                    for (SourceConfig.MediaItem item : result) {
                        if (loadedIds.add(item.id)) loadedItems.add(item);
                    }
                    if ("m3u".equals(source.type)) {
                        LiveChannelStore.put(source.id, new ArrayList<>(loadedItems));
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
                    renderUiState(loadedItems.isEmpty());
                });
            }
        });
    }

    private void maybeLoadNextPage() {
        if (globalSearch || historyMode || !hasMore || loading || pageFailed || adapter == null) return;
        GridLayoutManager layout = (GridLayoutManager) grid.getLayoutManager();
        if (layout == null) return;
        int lastVisible = layout.findLastVisibleItemPosition();
        if (lastVisible != RecyclerView.NO_POSITION
                && lastVisible >= adapter.getItemCount() - layout.getSpanCount() - 1) {
            loadPage();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            View focused = getCurrentFocus();
            int code = event.getKeyCode();

            if (historyMode && code == KeyEvent.KEYCODE_MENU && focused != null) {
                RecyclerView.ViewHolder holder = grid.findContainingViewHolder(focused);
                if (holder != null && holder.itemView.isLongClickable()) {
                    if (event.getRepeatCount() == 0) holder.itemView.performLongClick();
                    return true;
                }
            }

            if (focused != null && focused.getParent() == sidebar) {
                int index = sidebar.indexOfChild(focused);
                if (code == KeyEvent.KEYCODE_DPAD_UP) {
                    if (index > 0) {
                        sidebar.getChildAt(index - 1).requestFocus();
                    } else if (index == 0) {
                        btnConfig.requestFocus();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (index >= 0 && index < sidebar.getChildCount() - 1) {
                        sidebar.getChildAt(index + 1).requestFocus();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    if (!focusClosest(grid, focused, true)) focusPrimaryContentTarget();
                    return true;
                }
            }

            if (focused == btnConfig) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    if (searchField.getVisibility() == View.VISIBLE && searchField.isEnabled()) {
                        focusSearchInput(false);
                    } else {
                        focusActiveSidebarRow();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    focusFromConfigDown();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    return true;
                }
            }

            if (focused == searchField) {
                int len = searchField.getText() == null ? 0 : searchField.getText().length();
                int selStart = searchField.getSelectionStart();
                int selEnd = searchField.getSelectionEnd();
                if (code == KeyEvent.KEYCODE_DPAD_LEFT && selStart <= 0 && selEnd <= 0) {
                    hideSoftKeyboard();
                    focusActiveSidebarRow();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT && selStart >= len && selEnd >= len) {
                    if (btnClearSearch.getVisibility() == View.VISIBLE) {
                        hideSoftKeyboard();
                        btnClearSearch.requestFocus();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    hideSoftKeyboard();
                    if (!focusFirstVisibleGridItem() && btnStateAction.getVisibility() == View.VISIBLE) {
                        btnStateAction.requestFocus();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP) {
                    hideSoftKeyboard();
                    btnConfig.requestFocus();
                    return true;
                }
            }

            if (focused == btnClearSearch) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    focusSearchInput(false);
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP) {
                    btnConfig.requestFocus();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (!focusFirstVisibleGridItem() && btnStateAction.getVisibility() == View.VISIBLE) {
                        btnStateAction.requestFocus();
                    }
                    return true;
                }
            }

            if (focused == btnStateAction) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    focusActiveSidebarRow();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP) {
                    if (searchField.getVisibility() == View.VISIBLE && searchField.isEnabled()) {
                        focusSearchInput(false);
                    } else if (watchUndoAction.getVisibility() == View.VISIBLE) {
                        watchUndoAction.requestFocus();
                    } else {
                        btnConfig.requestFocus();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    return true;
                }
            }

            if (focused == btnInlineRetry) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    focusActiveSidebarRow();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP) {
                    if (!focusLastVisibleGridItem()) focusActiveSidebarRow();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    return true;
                }
            }

            if (focused == watchUndoAction) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    focusActiveSidebarRow();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP) {
                    btnConfig.requestFocus();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (!focusFirstVisibleGridItem() && btnStateAction.getVisibility() == View.VISIBLE) {
                        btnStateAction.requestFocus();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    return true;
                }
            }

            if (focused != null) {
                RecyclerView.ViewHolder holder = grid.findContainingViewHolder(focused);
                if (holder != null) {
                    if (code == KeyEvent.KEYCODE_DPAD_LEFT && isFirstColumn(holder.itemView)) {
                        if (!focusClosest(sidebar, holder.itemView, false)) focusActiveSidebarRow();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_UP) {
                        int pos = holder.getBindingAdapterPosition();
                        int spans = currentSpanCount();
                        if (pos != RecyclerView.NO_POSITION && pos < spans) {
                            if (watchUndoAction.getVisibility() == View.VISIBLE) {
                                watchUndoAction.requestFocus();
                            } else if (searchField.getVisibility() == View.VISIBLE && searchField.isEnabled()) {
                                focusSearchInput(false);
                            } else {
                                btnConfig.requestFocus();
                            }
                            return true;
                        }
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                        int pos = holder.getBindingAdapterPosition();
                        int spans = currentSpanCount();
                        int count = adapter == null ? 0 : adapter.getItemCount();
                        if (pos != RecyclerView.NO_POSITION && count > 0
                                && (pos / spans) == ((count - 1) / spans)) {
                            if (btnInlineRetry.getVisibility() == View.VISIBLE) {
                                btnInlineRetry.requestFocus();
                            }
                            return true;
                        }
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        View focused = getCurrentFocus();
        TvUiPolicy.FocusArea area = focused != null && focused.getParent() == sidebar
                ? TvUiPolicy.FocusArea.SIDEBAR
                : (focused == searchField
                ? TvUiPolicy.FocusArea.SEARCH_FIELD
                : TvUiPolicy.FocusArea.CONTENT_OR_CHROME);
        boolean hasSearchInput = searchField.getText() != null
                && !searchField.getText().toString().trim().isEmpty();
        switch (TvUiPolicy.resolveBackAction(globalSearch, area, hasSearchInput)) {
            case EXIT_SEARCH_TO_PREVIOUS_CATEGORY:
                returnToPreviousCategory();
                break;
            case CONFIRM_LEAVE_SEARCH:
                confirmLeaveSearchToSidebar();
                break;
            case FOCUS_SEARCH_FIELD:
                focusSearchInput(false);
                break;
            case FOCUS_SIDEBAR:
                focusActiveSidebarRow();
                break;
            case SYSTEM_EXIT:
            default:
                super.onBackPressed();
                break;
        }
    }

    private void returnToPreviousCategory() {
        if (previousWasHistory) {
            selectHistory();
        } else if (previousCategory != null && sidebarSources.contains(previousCategory)) {
            selectCategory(previousCategory);
        } else if (!sidebarSources.isEmpty()) {
            selectCategory(sidebarSources.get(0));
        } else {
            selectHistory();
        }
        focusActiveSidebarRow();
    }

    private void confirmLeaveSearchToSidebar() {
        Dialog dialog = TvMenu.show(this, R.string.search_leave_confirm_title, new CharSequence[] {
                getString(R.string.search_leave_to_sidebar),
                getString(R.string.search_stay_in_field)
        }, 0, choice -> {
            if (choice == 0) {
                focusActiveSidebarRow();
            } else {
                focusSearchInput(false);
            }
        });
        if (dialog != null) {
            dialog.setOnCancelListener(d -> focusSearchInput(false));
        }
    }

    private int currentSpanCount() {
        RecyclerView.LayoutManager manager = grid.getLayoutManager();
        if (manager instanceof GridLayoutManager) {
            return Math.max(1, ((GridLayoutManager) manager).getSpanCount());
        }
        return 1;
    }

    private boolean focusPrimaryContentTarget() {
        if (btnStateAction.getVisibility() == View.VISIBLE && btnStateAction.requestFocus()) return true;
        if (searchField.getVisibility() == View.VISIBLE && searchField.isEnabled()) {
            focusSearchInput(false);
            return true;
        }
        if (watchUndoAction.getVisibility() == View.VISIBLE && watchUndoAction.requestFocus()) return true;
        if (btnInlineRetry.getVisibility() == View.VISIBLE && btnInlineRetry.requestFocus()) return true;
        return btnConfig.requestFocus();
    }

    private void focusFromConfigDown() {
        if (searchField.getVisibility() == View.VISIBLE && searchField.isEnabled()) {
            focusSearchInput(false);
            return;
        }
        if (watchUndoAction.getVisibility() == View.VISIBLE && watchUndoAction.requestFocus()) return;
        if (focusFirstVisibleGridItem()) return;
        if (btnStateAction.getVisibility() == View.VISIBLE && btnStateAction.requestFocus()) return;
        if (btnInlineRetry.getVisibility() == View.VISIBLE && btnInlineRetry.requestFocus()) return;
        focusActiveSidebarRow();
    }

    private boolean focusFirstVisibleGridItem() {
        if (grid.getVisibility() != View.VISIBLE || adapter == null || adapter.getItemCount() == 0) return false;
        RecyclerView.LayoutManager lm = grid.getLayoutManager();
        if (lm instanceof GridLayoutManager) {
            GridLayoutManager gm = (GridLayoutManager) lm;
            int pos = gm.findFirstCompletelyVisibleItemPosition();
            if (pos == RecyclerView.NO_POSITION) pos = gm.findFirstVisibleItemPosition();
            if (pos != RecyclerView.NO_POSITION) {
                RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(pos);
                if (holder != null && holder.itemView.requestFocus()) return true;
            }
        }
        return grid.getChildCount() > 0 && grid.getChildAt(0).requestFocus();
    }

    private boolean focusLastVisibleGridItem() {
        if (grid.getVisibility() != View.VISIBLE || adapter == null || adapter.getItemCount() == 0) return false;
        RecyclerView.LayoutManager lm = grid.getLayoutManager();
        if (lm instanceof GridLayoutManager) {
            GridLayoutManager gm = (GridLayoutManager) lm;
            int pos = gm.findLastCompletelyVisibleItemPosition();
            if (pos == RecyclerView.NO_POSITION) pos = gm.findLastVisibleItemPosition();
            if (pos != RecyclerView.NO_POSITION) {
                RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(pos);
                if (holder != null && holder.itemView.requestFocus()) return true;
            }
        }
        int children = grid.getChildCount();
        return children > 0 && grid.getChildAt(children - 1).requestFocus();
    }

    private boolean focusClosest(ViewGroup target, View from, boolean firstColumn) {
        if (target.getVisibility() != View.VISIBLE) return false;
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
        boolean hasGridItems = grid.getVisibility() == View.VISIBLE
                && adapter != null && adapter.getItemCount() > 0;
        if (historyMode || !hasGridItems) {
            focusedTitle.setSelected(false);
            focusedBar.setVisibility(View.GONE);
            return;
        }
        RecyclerView.ViewHolder holder = focus == null ? null : grid.findContainingViewHolder(focus);
        if (holder instanceof MediaAdapter.Holder && holder.getBindingAdapter() == adapter) {
            int pos = holder.getBindingAdapterPosition();
            SourceConfig.MediaItem item = pos >= 0 && pos < adapter.items.size()
                    ? adapter.items.get(pos) : null;
            SourceConfig.Source itemSource = item == null ? null : resolveItemSource(adapter.source, item);
            if (globalSearch && itemSource != null) {
                focusedBadge.setText(getString(R.string.focused_item_from, categoryName(itemSource)));
            } else {
                focusedBadge.setText(R.string.focused_item_label);
            }
            focusedBar.setVisibility(View.VISIBLE);
            showFocusedTitle(item != null ? item.title : ((MediaAdapter.Holder) holder).title.getText());
        } else {
            focusedTitle.setSelected(false);
            focusedBar.setVisibility(View.INVISIBLE);
        }
    }

    private void showFocusedTitle(CharSequence title) {
        if (title == null) title = "";
        int width = focusedTitle.getWidth() - focusedTitle.getTotalPaddingLeft()
                - focusedTitle.getTotalPaddingRight();
        if (width <= 0) {
            focusedTitle.setSingleLine(false);
            focusedTitle.setMaxLines(2);
            focusedTitle.setEllipsize(null);
            focusedTitle.setSelected(false);
            focusedTitle.setAutoSizeTextTypeUniformWithConfiguration(14, 20, 1, TypedValue.COMPLEX_UNIT_SP);
            focusedTitle.setText(title);
            final CharSequence pending = title;
            focusedTitle.post(() -> {
                if (!isFinishing() && !isDestroyed() && focusedBar.getVisibility() == View.VISIBLE
                        && pending.equals(focusedTitle.getText()) && focusedTitle.getWidth() > 0) {
                    showFocusedTitle(pending);
                }
            });
            return;
        }
        TextPaint paint = new TextPaint(focusedTitle.getPaint());
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14,
                getResources().getDisplayMetrics()));
        boolean needsMarquee = StaticLayout.Builder
                .obtain(title, 0, title.length(), paint, width)
                .setIncludePad(focusedTitle.getIncludeFontPadding())
                .setMaxLines(3)
                .build().getLineCount() > 2;
        if (needsMarquee) {
            focusedTitle.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
            focusedTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
            focusedTitle.setSingleLine(true);
            focusedTitle.setMaxLines(1);
            focusedTitle.setEllipsize(TextUtils.TruncateAt.MARQUEE);
            focusedTitle.setMarqueeRepeatLimit(-1);
            focusedTitle.setHorizontallyScrolling(true);
            focusedTitle.setText(title);
            focusedTitle.setSelected(true);
        } else {
            focusedTitle.setSelected(false);
            focusedTitle.setHorizontallyScrolling(false);
            focusedTitle.setSingleLine(false);
            focusedTitle.setMaxLines(2);
            focusedTitle.setEllipsize(null);
            focusedTitle.setAutoSizeTextTypeUniformWithConfiguration(14, 20, 1, TypedValue.COMPLEX_UNIT_SP);
            focusedTitle.setText(title);
        }
    }

    private void applyOverflowMarquee(TextView view, boolean focused, int restingMaxLines,
                                      int restingMinLines, int restingMinHeightPx) {
        if (!focused) {
            view.setSelected(false);
            view.setHorizontallyScrolling(false);
            view.setSingleLine(false);
            view.setMaxLines(restingMaxLines);
            view.setEllipsize(TextUtils.TruncateAt.END);
            if (restingMinLines > 0) view.setMinLines(restingMinLines);
            else view.setMinHeight(restingMinHeightPx);
            return;
        }
        CharSequence text = view.getText();
        if (text == null || text.length() == 0) return;
        int width = view.getWidth() - view.getTotalPaddingLeft() - view.getTotalPaddingRight();
        if (width <= 0) {
            view.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (isTextViewOrAncestorFocused(view) && view.getWidth() > 0) {
                    applyOverflowMarquee(view, true, restingMaxLines, restingMinLines, restingMinHeightPx);
                }
            });
            return;
        }
        if (exceedsLines(view, text, width, restingMaxLines)) {
            int currentHeight = view.getHeight();
            if (currentHeight > 0) view.setMinHeight(Math.max(restingMinHeightPx, currentHeight));
            view.setSingleLine(true);
            view.setMaxLines(1);
            view.setEllipsize(TextUtils.TruncateAt.MARQUEE);
            view.setMarqueeRepeatLimit(-1);
            view.setHorizontallyScrolling(true);
            view.setSelected(true);
        } else {
            applyOverflowMarquee(view, false, restingMaxLines, restingMinLines, restingMinHeightPx);
        }
    }

    private static boolean isTextViewOrAncestorFocused(TextView view) {
        if (view.hasFocus()) return true;
        if (view.getParent() instanceof View && ((View) view.getParent()).hasFocus()) return true;
        if (view.getParent() != null && view.getParent().getParent() instanceof View) {
            return ((View) view.getParent().getParent()).hasFocus();
        }
        return false;
    }

    private static boolean exceedsLines(TextView view, CharSequence text, int width, int maxLines) {
        if (width <= 0 || text == null || text.length() == 0) return false;
        TextPaint paint = new TextPaint(view.getPaint());
        StaticLayout layout = StaticLayout.Builder
                .obtain(text, 0, text.length(), paint, width)
                .setIncludePad(view.getIncludeFontPadding())
                .setLineSpacing(view.getLineSpacingExtra(), view.getLineSpacingMultiplier())
                .setMaxLines(maxLines + 1)
                .build();
        return layout.getLineCount() > maxLines;
    }

    private SourceConfig.Source resolveItemSource(SourceConfig.Source fixed, SourceConfig.MediaItem item) {
        if (fixed != null) return fixed;
        for (SourceConfig.Source candidate : sources) {
            if (candidate.id.equals(item.sourceId)) return candidate;
        }
        return null;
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
                holder.poster.getLayoutParams().height = dp(metrics.posterHeightDp(live));
                if (live) holder.poster.setPadding(dp(9), dp(5), dp(9), dp(5));
            }
            holder.itemView.setOnFocusChangeListener((view, hasFocus) -> applyCardFocus(holder, hasFocus));
            return holder;
        }

        private void applyCardFocus(Holder holder, boolean hasFocus) {
            float scale = hasFocus ? (horizontal ? 1.03f : 1.05f) : 1.0f;
            float z = hasFocus ? dp(12) : 0f;
            holder.itemView.animate().cancel();
            holder.itemView.animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .translationZ(z)
                    .setDuration(120L)
                    .setInterpolator(FOCUS_INTERPOLATOR)
                    .start();
            holder.title.setTextColor(hasFocus ? 0xFFFFFFFF : (horizontal ? 0xFFFFFFFF : 0xF0FFFFFF));
            applyOverflowMarquee(holder.title, hasFocus, 2, horizontal ? 0 : 2, 0);
            if (hasFocus) {
                updateFocusedTitle(holder.itemView);
            } else {
                grid.post(() -> {
                    if (!isFinishing() && !isDestroyed()) updateFocusedTitle(getCurrentFocus());
                });
            }
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            SourceConfig.MediaItem item = items.get(position);
            SourceConfig.Source destination = resolveItemSource(source, item);
            holder.title.setText(item.title);
            holder.itemView.animate().cancel();
            boolean focused = holder.itemView.hasFocus();
            float scale = focused ? (horizontal ? 1.03f : 1.05f) : 1.0f;
            holder.itemView.setScaleX(scale);
            holder.itemView.setScaleY(scale);
            holder.itemView.setTranslationZ(focused ? dp(12) : 0f);
            holder.title.setTextColor(focused ? 0xFFFFFFFF : (horizontal ? 0xFFFFFFFF : 0xF0FFFFFF));
            applyOverflowMarquee(holder.title, focused, 2, horizontal ? 0 : 2, 0);
            if (!horizontal && focused && this == adapter) {
                updateFocusedTitle(holder.itemView);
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
            ImageLoader.load(holder.poster, item.poster, live);
            holder.itemView.setOnClickListener(destination == null ? null
                    : v -> PlayerActivity.launch(MainActivity.this, destination, item));
            holder.itemView.setOnLongClickListener(horizontal && destination != null
                    ? v -> showWatchItemMenu(holder, destination, item) : null);
        }

        @Override
        public void onViewRecycled(@NonNull Holder holder) {
            holder.itemView.animate().cancel();
            holder.itemView.setScaleX(1.0f);
            holder.itemView.setScaleY(1.0f);
            holder.itemView.setTranslationZ(0f);
            holder.poster.animate().cancel();
            holder.title.setTextColor(horizontal ? 0xFFFFFFFF : 0xF0FFFFFF);
            applyOverflowMarquee(holder.title, false, 2, horizontal ? 0 : 2, 0);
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
