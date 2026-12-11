package com.cleanyourtv.stream;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class EpisodeGroupingTest {
    @Test
    public void groupsEquivalentEpisodeLabelsBeforeSortingNumerically() {
        SourceConfig.StreamLink episodeTen = link("10", "10", "Server B");
        SourceConfig.StreamLink serverA = link("tap-02", "Tập 02", "Server A");
        SourceConfig.StreamLink serverB = link("2", "02", "Server B");
        List<List<SourceConfig.StreamLink>> groups =
                SourceConfig.groupEpisodes(Arrays.asList(episodeTen, serverA, serverB));
        assertEquals(Arrays.asList(serverA, serverB), groups.get(0));
        assertEquals(episodeTen, groups.get(1).get(0));
    }

    @Test
    public void doesNotTreatFullMovieOnTwoServersAsTwoEpisodes() {
        assertEquals(1, SourceConfig.groupEpisodes(Arrays.asList(
                link("full", "Full", "Server A"),
                link("full", "Full", "Server B"))).size());
    }

    private static SourceConfig.StreamLink link(String slug, String name, String server) {
        return new SourceConfig.StreamLink(server + " · " + name, "https://example.invalid/video",
                false, SourceConfig.episodeKey(slug, name), name, server);
    }
}
