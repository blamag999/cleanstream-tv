package com.cleanyourtv.stream;

final class TvUiPolicy {
    enum FocusArea {
        SIDEBAR,
        SEARCH_FIELD,
        CONTENT_OR_CHROME
    }

    enum BackAction {
        SYSTEM_EXIT,
        FOCUS_SIDEBAR,
        FOCUS_SEARCH_FIELD,
        EXIT_SEARCH_TO_PREVIOUS_CATEGORY,
        CONFIRM_LEAVE_SEARCH
    }

    enum ContentState {
        CONTENT,
        LOADING,
        EMPTY,
        NETWORK_ERROR,
        SEARCH_IDLE
    }

    private TvUiPolicy() {}

    static BackAction resolveBackAction(boolean globalSearch, FocusArea area, boolean hasSearchInput) {
        if (area == FocusArea.SIDEBAR) return BackAction.SYSTEM_EXIT;
        if (globalSearch) {
            if (area == FocusArea.SEARCH_FIELD) {
                return hasSearchInput
                        ? BackAction.CONFIRM_LEAVE_SEARCH
                        : BackAction.EXIT_SEARCH_TO_PREVIOUS_CATEGORY;
            }
            return BackAction.FOCUS_SEARCH_FIELD;
        }
        return BackAction.FOCUS_SIDEBAR;
    }

    static ContentState resolveContentState(int itemCount, boolean globalSearch, boolean hasQuery,
                                            boolean loading, boolean failed) {
        if (itemCount > 0) return ContentState.CONTENT;
        if (globalSearch && !hasQuery) return ContentState.SEARCH_IDLE;
        if (loading) return ContentState.LOADING;
        if (failed) return ContentState.NETWORK_ERROR;
        return ContentState.EMPTY;
    }
}
