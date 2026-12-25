package com.cleanyourtv.stream;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class VodFailoverPolicyTest {

    private static final class Candidate {
        final String server;
        final String url;
        final boolean embedded;

        Candidate(String server, String url, boolean embedded) {
            this.server = server;
            this.url = url;
            this.embedded = embedded;
        }
    }

    private static VodFailoverPolicy<Candidate> newPolicy() {
        return new VodFailoverPolicy<>(c -> c.url, c -> c.embedded);
    }

    @Test
    public void selectsValidDirectCandidatesInOrderThenExhausts() {
        VodFailoverPolicy<Candidate> policy = newPolicy();
        Candidate s1 = direct("Server 1", "https://cdn1.example/ep1.m3u8");
        Candidate s2 = direct("Server 2", "https://cdn2.example/ep1.m3u8");
        Candidate s3 = direct("Server 3", "https://cdn3.example/ep1.m3u8");
        List<Candidate> available = Arrays.asList(s1, s2, s3);

        policy.markAttempted(s1);
        VodFailoverPolicy.Decision<Candidate> d1 = policy.failAndSelectNext(available, s1);
        assertEquals(VodFailoverPolicy.Status.SELECTED, d1.status);
        assertSame(s2, d1.candidate);

        VodFailoverPolicy.Decision<Candidate> d2 = policy.failAndSelectNext(available, s2);
        assertEquals(VodFailoverPolicy.Status.SELECTED, d2.status);
        assertSame(s3, d2.candidate);

        VodFailoverPolicy.Decision<Candidate> d3 = policy.failAndSelectNext(available, s3);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED, d3.status);
        assertNull(d3.candidate);
    }

    @Test
    public void skipsEmptyAndBlankUrls() {
        VodFailoverPolicy<Candidate> policy = newPolicy();
        Candidate s1 = direct("Server 1", "https://cdn1.example/ep1.m3u8");
        Candidate empty = direct("Empty", "");
        Candidate blank = direct("Blank", "   ");
        Candidate nullUrl = direct("Null", null);
        Candidate s2 = direct("Server 2", "https://cdn2.example/ep1.m3u8");
        List<Candidate> available = Arrays.asList(s1, empty, blank, nullUrl, s2);

        VodFailoverPolicy.Decision<Candidate> decision = policy.failAndSelectNext(available, s1);
        assertTrue(decision.hasCandidate());
        assertSame(s2, decision.candidate);

        VodFailoverPolicy.Decision<Candidate> next = policy.failAndSelectNext(available, s2);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED, next.status);
    }

    @Test
    public void doesNotRetryDuplicateUrls() {
        VodFailoverPolicy<Candidate> policy = newPolicy();
        Candidate s1 = direct("Server 1", "https://cdn.example/ep1.m3u8");
        Candidate dup = direct("Server 1 Mirror Label", "  https://cdn.example/ep1.m3u8  ");
        Candidate s2 = direct("Server 2", "https://cdn2.example/ep1.m3u8");
        List<Candidate> available = Arrays.asList(s1, dup, s2);

        VodFailoverPolicy.Decision<Candidate> d1 = policy.failAndSelectNext(available, s1);
        assertSame(s2, d1.candidate);

        VodFailoverPolicy.Decision<Candidate> d2 = policy.failAndSelectNext(available, s2);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED, d2.status);
    }

    @Test
    public void neverAutoSelectsEmbeddedCandidates() {
        VodFailoverPolicy<Candidate> policy = newPolicy();
        Candidate s1 = direct("Server 1", "https://cdn1.example/ep1.m3u8");
        Candidate embed = embedded("Embed", "https://embed.example/ep1");
        Candidate s2 = direct("Server 2", "https://cdn2.example/ep1.m3u8");
        List<Candidate> available = Arrays.asList(s1, embed, s2);

        VodFailoverPolicy.Decision<Candidate> d1 = policy.failAndSelectNext(available, s1);
        assertSame(s2, d1.candidate);

        VodFailoverPolicy.Decision<Candidate> d2 = policy.failAndSelectNext(available, s2);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED, d2.status);
        assertFalse(policy.isAttempted(embed.url));
    }

    @Test
    public void failedCandidateIsNotRetriedInSameCycle() {
        VodFailoverPolicy<Candidate> policy = newPolicy();
        Candidate s1 = direct("Server 1", "https://cdn1.example/ep1.m3u8");
        Candidate s2 = direct("Server 2", "https://cdn2.example/ep1.m3u8");
        List<Candidate> available = Arrays.asList(s1, s2);

        VodFailoverPolicy.Decision<Candidate> d1 = policy.failAndSelectNext(available, s1);
        assertSame(s2, d1.candidate);
        assertTrue(policy.isAttempted(s1.url));

        VodFailoverPolicy.Decision<Candidate> d2 = policy.failAndSelectNext(available, s2);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED, d2.status);
    }

    @Test
    public void resetForNewEpisodeClearsAttemptedState() {
        VodFailoverPolicy<Candidate> policy = newPolicy();
        Candidate s1 = direct("Server 1", "https://cdn1.example/ep1.m3u8");
        Candidate s2 = direct("Server 2", "https://cdn2.example/ep1.m3u8");
        List<Candidate> available = Arrays.asList(s1, s2);

        policy.failAndSelectNext(available, s1);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED, policy.failAndSelectNext(available, s2).status);

        policy.reset();
        assertFalse(policy.isAttempted(s1.url));
        assertFalse(policy.isAttempted(s2.url));

        VodFailoverPolicy.Decision<Candidate> fresh = policy.failAndSelectNext(available, s1);
        assertSame(s2, fresh.candidate);
    }

    @Test
    public void handlesEmptyListAndUnknownCurrentLinkSafely() {
        VodFailoverPolicy<Candidate> policy = newPolicy();
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED,
                policy.failAndSelectNext(Collections.emptyList(), null).status);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED,
                policy.failAndSelectNext(null, null).status);

        Candidate stale = direct("Stale", "https://stale.example/ep1.m3u8");
        Candidate s1 = direct("Server 1", "https://cdn1.example/ep1.m3u8");
        Candidate s2 = direct("Server 2", "https://cdn2.example/ep1.m3u8");
        List<Candidate> available = Arrays.asList(s1, s2);

        VodFailoverPolicy.Decision<Candidate> d1 = policy.failAndSelectNext(available, stale);
        assertSame(s1, d1.candidate);
        VodFailoverPolicy.Decision<Candidate> d2 = policy.failAndSelectNext(available, stale);
        assertSame(s2, d2.candidate);
        VodFailoverPolicy.Decision<Candidate> d3 = policy.failAndSelectNext(available, stale);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED, d3.status);
    }

    @Test
    public void handlesSingleElementListWhenCurrentLinkNotInList() {
        VodFailoverPolicy<Candidate> policy = newPolicy();
        Candidate stale = direct("Stale", "https://stale.example/ep1.m3u8");
        Candidate only = direct("Only", "https://only.example/ep1.m3u8");

        VodFailoverPolicy.Decision<Candidate> d1 = policy.failAndSelectNext(Collections.singletonList(only), stale);
        assertSame(only, d1.candidate);
        assertEquals(VodFailoverPolicy.Status.EXHAUSTED,
                policy.failAndSelectNext(Collections.singletonList(only), only).status);
    }

    private static Candidate direct(String server, String url) {
        return new Candidate(server, url, false);
    }

    private static Candidate embedded(String server, String url) {
        return new Candidate(server, url, true);
    }
}
