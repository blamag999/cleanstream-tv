package com.cleanyourtv.stream;

final class TvLayoutMetrics {
    final int screenWidthDp;
    final int screenHeightDp;
    final int outerHorizontalDp;
    final int outerTopDp;
    final int sidebarWidthDp;
    final int contentGapDp;
    final int gridWidthDp;
    final boolean compact;

    private TvLayoutMetrics(int screenWidthDp, int screenHeightDp, int outerHorizontalDp,
                            int outerTopDp, int sidebarWidthDp, int contentGapDp,
                            int gridWidthDp, boolean compact) {
        this.screenWidthDp = screenWidthDp;
        this.screenHeightDp = screenHeightDp;
        this.outerHorizontalDp = outerHorizontalDp;
        this.outerTopDp = outerTopDp;
        this.sidebarWidthDp = sidebarWidthDp;
        this.contentGapDp = contentGapDp;
        this.gridWidthDp = gridWidthDp;
        this.compact = compact;
    }

    static TvLayoutMetrics from(int screenWidthDp, int screenHeightDp) {
        int safeWidth = Math.max(320, screenWidthDp);
        int safeHeight = Math.max(240, screenHeightDp);
        int outerHorizontalDp = safeWidth >= 900 ? 32 : 20;
        int outerTopDp = safeHeight >= 480 ? 16 : 10;
        int sidebarWidthDp = clamp(Math.round(safeWidth * 0.20f), 168, 224);
        int contentGapDp = 14;
        int gridWidthDp = Math.max(240, safeWidth - outerHorizontalDp * 2 - sidebarWidthDp - contentGapDp);
        boolean compact = safeHeight < 440 || safeWidth < 720;
        return new TvLayoutMetrics(safeWidth, safeHeight, outerHorizontalDp, outerTopDp,
                sidebarWidthDp, contentGapDp, gridWidthDp, compact);
    }

    int columnCount(boolean live) {
        // Movie posters use a consistent five-column grid; live tiles retain their
        // wider adaptive layout because channel logos need more horizontal room.
        return live ? clamp(gridWidthDp / 176, 2, 5) : 5;
    }

    int watchingColumnCount() {
        return gridWidthDp >= 520 ? 2 : 1;
    }

    int posterHeightDp(boolean live) {
        int cols = columnCount(live);
        int cardWidth = Math.max(80, (gridWidthDp - 20) / cols - 10);
        int imageWidth = Math.max(60, cardWidth - 12);
        int natural = live ? (imageWidth * 9 / 16) : (imageWidth * 3 / 2);
        int approxGridHeight = Math.max(180, screenHeightDp - 140);
        if (live) {
            return clamp(natural, 76, Math.min(136, Math.max(80, Math.round(approxGridHeight * 0.38f))));
        }
        // Keep movie cards compact enough for roughly two rows in the main viewport.
        // The title and card padding occupy the remaining vertical space.
        int twoRowPosterBudget = Math.round((approxGridHeight - 140) / 2f);
        return clamp(Math.min(natural, twoRowPosterBudget), 64, 160);
    }

    int cardTitleTextSizeSp(boolean live) {
        if (live) return compact ? 13 : 14;
        return compact ? 12 : 13;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
