package com.cleanyourtv.stream;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class SkipRangesTest {

    @Test
    public void validateTimeFieldsForRemoteEntry() {
        assertEquals(0L, SkipRanges.parseClockFields("", "", "00"));
        assertEquals(90_000L, SkipRanges.parseClockFields("", "01", "30"));
        assertEquals(3_661_000L, SkipRanges.parseClockFields("01", "01", "01"));
        assertEquals(-1L, SkipRanges.parseClockFields("", "", ""));
        assertEquals(-1L, SkipRanges.parseClockFields("00", "60", "00"));
        assertEquals(-1L, SkipRanges.parseClockFields("00", "00", "60"));
        assertEquals(-1L, SkipRanges.parseClockFields("100", "00", "00"));
    }

    @Test
    public void parseAndFormatClockRanges() {
        List<SkipRanges.Range> ranges = SkipRanges.parseText("00:00-00:15, 15:00-15:30");
        assertEquals(2, ranges.size());
        assertEquals(0L, ranges.get(0).fromMs);
        assertEquals(15_000L, ranges.get(0).toMs);
        assertEquals(900_000L, ranges.get(1).fromMs);
        assertEquals(930_000L, ranges.get(1).toMs);
        assertEquals("00:00-00:15, 15:00-15:30", SkipRanges.formatText(ranges));
    }

    @Test
    public void findSkipTargetMatchesInsideRange() {
        List<SkipRanges.Range> ranges = SkipRanges.parseText("00:00-00:15, 15:00-15:30");
        assertEquals(15_000L, SkipRanges.findSkipTargetMs(ranges, 2_000L));
        assertEquals(-1L, SkipRanges.findSkipTargetMs(ranges, 20_000L));
        assertEquals(930_000L, SkipRanges.findSkipTargetMs(ranges, 905_000L));
        assertEquals(-1L, SkipRanges.findSkipTargetMs(ranges, 930_000L));
    }
}
