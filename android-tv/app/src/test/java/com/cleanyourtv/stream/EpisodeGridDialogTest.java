package com.cleanyourtv.stream;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class EpisodeGridDialogTest {

    @Test
    public void columnCountClampsBetweenSixAndEight() {
        assertEquals(6, EpisodeGridDialog.columnCount(640));
        assertEquals(7, EpisodeGridDialog.columnCount(840));
        assertEquals(8, EpisodeGridDialog.columnCount(960));
        assertEquals(8, EpisodeGridDialog.columnCount(1280));
    }

    @Test
    public void findEpisodeMatchesExactAndZeroPaddedNumbers() {
        List<String> labels = Arrays.asList("Tập 1", "Tập 05", "Tập 12 (03:15)");
        assertEquals(0, EpisodeGridDialog.findEpisode(labels, "1"));
        assertEquals(1, EpisodeGridDialog.findEpisode(labels, "5"));
        assertEquals(1, EpisodeGridDialog.findEpisode(labels, "05"));
        assertEquals(2, EpisodeGridDialog.findEpisode(labels, "12"));

        List<String> unpadded = Arrays.asList("Tập 1", "Tập 5", "Tập 12");
        assertEquals(1, EpisodeGridDialog.findEpisode(unpadded, "05"));
    }

    @Test
    public void findEpisodeFallsBackToClampedOrdinal() {
        List<String> labels = Arrays.asList("Full", "Special");
        assertEquals(0, EpisodeGridDialog.findEpisode(labels, "1"));
        assertEquals(1, EpisodeGridDialog.findEpisode(labels, "2"));
        assertEquals(1, EpisodeGridDialog.findEpisode(labels, "999"));
        assertEquals(0, EpisodeGridDialog.findEpisode(labels, "0"));
    }

    @Test
    public void findEpisodeHandlesEmptyAndInvalidInputs() {
        List<String> labels = Arrays.asList("Tập 1", "Tập 2");
        assertEquals(0, EpisodeGridDialog.findEpisode(Collections.emptyList(), "1"));
        assertEquals(0, EpisodeGridDialog.findEpisode(null, "1"));
        assertEquals(0, EpisodeGridDialog.findEpisode(labels, ""));
        assertEquals(0, EpisodeGridDialog.findEpisode(labels, "   "));
        assertEquals(0, EpisodeGridDialog.findEpisode(labels, "abc"));
        assertEquals(0, EpisodeGridDialog.findEpisode(labels, null));
    }
}
