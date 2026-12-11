package com.cleanyourtv.stream;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlaybackEndTest {
    @Test
    public void detectsEndOnlyAtOrPastKnownDuration() {
        assertFalse(PlaybackEnd.reachedEnd(12_000L, 0L));
        assertFalse(PlaybackEnd.reachedEnd(12_000L, -1L));
        assertFalse(PlaybackEnd.reachedEnd(599_999L, 600_000L));
        assertTrue(PlaybackEnd.reachedEnd(600_000L, 600_000L));
        assertTrue(PlaybackEnd.reachedEnd(600_250L, 600_000L));
    }

    @Test
    public void creditsRequireBothNinetyFivePercentAndTwoMinutesRemaining() {
        assertFalse(PlaybackEnd.withinCredits(0L, 0L));
        assertFalse(PlaybackEnd.withinCredits(569_999L, 600_000L));
        assertTrue(PlaybackEnd.withinCredits(570_000L, 600_000L));
        assertFalse(PlaybackEnd.withinCredits(7_079_999L, 7_200_000L));
        assertTrue(PlaybackEnd.withinCredits(7_080_000L, 7_200_000L));
        assertFalse(PlaybackEnd.withinCredits(600_000L, 600_000L));
    }
}
