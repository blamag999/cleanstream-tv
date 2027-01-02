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

    enum GridDirection {
        LEFT,
        RIGHT,
        UP,
        DOWN
    }

    static final int SIDEBAR_EXIT_RIGHT = -1;
    static final int SUBTITLE_PRESET_SYSTEM = 0;
    static final float[] SUBTITLE_SCALES = {0f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f};
    static final float[] PLAYBACK_SPEEDS = {0.75f, 1.0f, 1.25f, 1.5f, 2.0f};

    private TvUiPolicy() {}

    static int nextSidebarSlot(int currentSlot, int categoryCount, GridDirection direction) {
        int count = Math.max(0, categoryCount);
        int slot = Math.max(0, Math.min(currentSlot, count));
        if (direction == null) return slot;
        switch (direction) {
            case UP:
                return Math.max(0, slot - 1);
            case DOWN:
                return Math.min(count, slot + 1);
            case LEFT:
                return slot;
            case RIGHT:
                return SIDEBAR_EXIT_RIGHT;
            default:
                return slot;
        }
    }

    static int normalizeSubtitlePreset(int preset) {
        return preset < 0 || preset >= SUBTITLE_SCALES.length ? SUBTITLE_PRESET_SYSTEM : preset;
    }

    static float subtitleScaleForPreset(int preset) {
        return SUBTITLE_SCALES[normalizeSubtitlePreset(preset)];
    }

    static boolean usesCustomSubtitleSize(int preset) {
        return subtitleScaleForPreset(preset) > 0f;
    }

    static float subtitleTextFraction(int preset, float defaultFraction) {
        return usesCustomSubtitleSize(preset)
                ? defaultFraction * subtitleScaleForPreset(preset)
                : defaultFraction;
    }

    static String formatSpeed(float speed) {
        if (Math.abs(speed - Math.round(speed)) < 0.001f) {
            return Math.round(speed) + "×";
        }
        String text = String.valueOf(speed);
        while (text.contains(".") && (text.endsWith("0") || text.endsWith("."))) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "×";
    }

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

    static int nextBoundedGridIndex(int current, int itemCount, int columns, GridDirection direction) {
        if (itemCount <= 0) return -1;
        int cols = Math.max(1, columns);
        int index = Math.max(0, Math.min(current, itemCount - 1));
        if (direction == null) return index;
        switch (direction) {
            case LEFT:
                return (index % cols) > 0 ? index - 1 : index;
            case RIGHT:
                return ((index % cols) < cols - 1) && (index + 1 < itemCount) ? index + 1 : index;
            case UP:
                return index >= cols ? index - cols : index;
            case DOWN:
                int row = index / cols;
                int lastRow = (itemCount - 1) / cols;
                if (row >= lastRow) return index;
                return Math.min(itemCount - 1, index + cols);
            default:
                return index;
        }
    }
}
