package com.cleanyourtv.stream;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TvLayoutMetricsTest {

    @Test
    public void compact720pScreenClampsSidebarAndCapsPosterHeight() {
        TvLayoutMetrics m = TvLayoutMetrics.from(640, 360);
        assertEquals(20, m.outerHorizontalDp);
        assertEquals(10, m.outerTopDp);
        assertEquals(168, m.sidebarWidthDp);
        assertEquals(418, m.gridWidthDp);
        assertTrue(m.compact);
        assertEquals(2, m.columnCount(false));
        assertEquals(2, m.columnCount(true));
        assertEquals(1, m.watchingColumnCount());
        int movieHeight = m.posterHeightDp(false);
        int liveHeight = m.posterHeightDp(true);
        assertTrue(movieHeight >= 112 && movieHeight <= 140);
        assertTrue(liveHeight >= 76 && liveHeight <= 100);
    }

    @Test
    public void standard1080pTvBalancesFourColumnsAndTwoWatchingColumns() {
        TvLayoutMetrics m = TvLayoutMetrics.from(960, 540);
        assertEquals(32, m.outerHorizontalDp);
        assertEquals(16, m.outerTopDp);
        assertEquals(192, m.sidebarWidthDp);
        assertEquals(690, m.gridWidthDp);
        assertFalse(m.compact);
        assertEquals(4, m.columnCount(false));
        assertEquals(3, m.columnCount(true));
        assertEquals(2, m.watchingColumnCount());
        int movieHeight = m.posterHeightDp(false);
        int liveHeight = m.posterHeightDp(true);
        assertTrue(movieHeight >= 180 && movieHeight <= 224);
        assertTrue(liveHeight >= 90 && liveHeight <= 136);
    }

    @Test
    public void largeScreenCapsSidebarAndColumnCount() {
        TvLayoutMetrics m = TvLayoutMetrics.from(1280, 720);
        assertEquals(224, m.sidebarWidthDp);
        assertEquals(978, m.gridWidthDp);
        assertFalse(m.compact);
        assertEquals(5, m.columnCount(false));
        assertEquals(5, m.columnCount(true));
        assertEquals(2, m.watchingColumnCount());
        assertTrue(m.posterHeightDp(false) <= 230);
        assertTrue(m.posterHeightDp(true) <= 136);
    }

    @Test
    public void verySmallViewportStaysPositiveAndBounded() {
        TvLayoutMetrics m = TvLayoutMetrics.from(320, 240);
        assertTrue(m.gridWidthDp >= 240);
        assertTrue(m.columnCount(false) >= 2);
        assertTrue(m.columnCount(true) >= 2);
        assertTrue(m.posterHeightDp(false) >= 112);
        assertTrue(m.posterHeightDp(true) >= 76);
    }
}
