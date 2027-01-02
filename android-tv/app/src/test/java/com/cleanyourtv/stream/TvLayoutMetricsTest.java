package com.cleanyourtv.stream;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TvLayoutMetricsTest {

    @Test
    public void compact720pScreenKeepsFiveMovieColumnsAndCompactPosters() {
        TvLayoutMetrics m = TvLayoutMetrics.from(640, 360);
        assertEquals(20, m.outerHorizontalDp);
        assertEquals(10, m.outerTopDp);
        assertEquals(168, m.sidebarWidthDp);
        assertEquals(418, m.gridWidthDp);
        assertTrue(m.compact);
        assertEquals(5, m.columnCount(false));
        assertEquals(2, m.columnCount(true));
        assertEquals(1, m.watchingColumnCount());
        assertEquals(64, m.posterHeightDp(false));
        assertEquals(12, m.cardTitleTextSizeSp(false));
        assertEquals(13, m.cardTitleTextSizeSp(true));
        int liveHeight = m.posterHeightDp(true);
        assertTrue(liveHeight >= 76 && liveHeight <= 100);
    }

    @Test
    public void standard1080pTvUsesFiveMovieColumnsAndBalancesTwoRows() {
        TvLayoutMetrics m = TvLayoutMetrics.from(960, 540);
        assertEquals(32, m.outerHorizontalDp);
        assertEquals(16, m.outerTopDp);
        assertEquals(192, m.sidebarWidthDp);
        assertEquals(690, m.gridWidthDp);
        assertFalse(m.compact);
        assertEquals(5, m.columnCount(false));
        assertEquals(3, m.columnCount(true));
        assertEquals(2, m.watchingColumnCount());
        assertEquals(130, m.posterHeightDp(false));
        assertEquals(13, m.cardTitleTextSizeSp(false));
        assertEquals(14, m.cardTitleTextSizeSp(true));
        int liveHeight = m.posterHeightDp(true);
        assertTrue(liveHeight >= 90 && liveHeight <= 136);
    }

    @Test
    public void largeScreenKeepsFiveMovieColumnsAndCapsPosterHeight() {
        TvLayoutMetrics m = TvLayoutMetrics.from(1280, 720);
        assertEquals(224, m.sidebarWidthDp);
        assertEquals(978, m.gridWidthDp);
        assertFalse(m.compact);
        assertEquals(5, m.columnCount(false));
        assertEquals(5, m.columnCount(true));
        assertEquals(2, m.watchingColumnCount());
        assertEquals(160, m.posterHeightDp(false));
        assertEquals(13, m.cardTitleTextSizeSp(false));
        assertEquals(14, m.cardTitleTextSizeSp(true));
        assertTrue(m.posterHeightDp(true) <= 136);
    }

    @Test
    public void verySmallViewportStaysPositiveAndBounded() {
        TvLayoutMetrics m = TvLayoutMetrics.from(320, 240);
        assertTrue(m.gridWidthDp >= 240);
        assertEquals(5, m.columnCount(false));
        assertTrue(m.columnCount(true) >= 2);
        assertEquals(64, m.posterHeightDp(false));
        assertTrue(m.posterHeightDp(true) >= 76);
    }
}
