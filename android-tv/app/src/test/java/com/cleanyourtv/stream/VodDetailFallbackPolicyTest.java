package com.cleanyourtv.stream;

import org.junit.Test;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class VodDetailFallbackPolicyTest {

    private static final class FakeDetail {
        final String title;
        final String summary;
        final List<String> links;

        FakeDetail(String title, String summary, List<String> links) {
            this.title = title;
            this.summary = summary;
            this.links = links;
        }
    }

    @Test
    public void primaryWithStreamsDoesNotCallMirror() throws IOException {
        AtomicInteger mirrorCalls = new AtomicInteger();
        FakeDetail primary = new FakeDetail("Primary Title", "Primary Summary",
                Collections.singletonList("https://primary.example/stream.m3u8"));

        FakeDetail resolved = VodDetailFallbackPolicy.resolve(
                true,
                () -> primary,
                () -> {
                    mirrorCalls.incrementAndGet();
                    return new FakeDetail("Mirror Title", "Mirror Summary",
                            Collections.singletonList("https://mirror.example/stream.m3u8"));
                },
                d -> d.links
        );

        assertSame(primary, resolved);
        assertEquals(0, mirrorCalls.get());
    }

    @Test
    public void primaryWithoutStreamsTriesMirrorAndReturnsValidMirrorStreams() throws IOException {
        AtomicInteger mirrorCalls = new AtomicInteger();
        FakeDetail primary = new FakeDetail("Primary Title", "Primary Summary", Collections.emptyList());
        FakeDetail mirror = new FakeDetail("Mirror Title", "Mirror Summary",
                Collections.singletonList("https://mirror.example/stream.m3u8"));

        FakeDetail resolved = VodDetailFallbackPolicy.resolve(
                true,
                () -> primary,
                () -> {
                    mirrorCalls.incrementAndGet();
                    return mirror;
                },
                d -> d.links
        );

        assertEquals(1, mirrorCalls.get());
        assertSame(mirror, resolved);
        assertEquals(1, resolved.links.size());
    }

    @Test
    public void primaryAndMirrorBothEmptyRetainsPrimaryMetadata() throws IOException {
        FakeDetail primary = new FakeDetail("Primary Title", "Rich Primary Summary", Collections.emptyList());
        FakeDetail mirror = new FakeDetail("Mirror Title", "", Collections.emptyList());

        FakeDetail resolved = VodDetailFallbackPolicy.resolve(
                true,
                () -> primary,
                () -> mirror,
                d -> d.links
        );

        assertSame(primary, resolved);
        assertEquals("Primary Title", resolved.title);
        assertEquals("Rich Primary Summary", resolved.summary);
        assertTrue(resolved.links.isEmpty());
    }

    @Test
    public void primaryEmptyAndMirrorErrorsRetainsPrimaryMetadata() throws IOException {
        FakeDetail primary = new FakeDetail("Primary Title", "Primary Summary", Collections.emptyList());

        FakeDetail resolved = VodDetailFallbackPolicy.resolve(
                true,
                () -> primary,
                () -> { throw new IOException("mirror timeout"); },
                d -> d.links
        );

        assertSame(primary, resolved);
        assertEquals("Primary Title", resolved.title);
    }

    @Test
    public void primaryErrorsAndMirrorSucceedsReturnsMirror() throws IOException {
        FakeDetail mirror = new FakeDetail("Mirror Title", "Mirror Summary",
                Collections.singletonList("https://mirror.example/stream.m3u8"));

        FakeDetail resolved = VodDetailFallbackPolicy.resolve(
                true,
                () -> { throw new IOException("primary 502"); },
                () -> mirror,
                d -> d.links
        );

        assertSame(mirror, resolved);
    }

    @Test
    public void primaryErrorsAndMirrorErrorsThrowsIoException() {
        try {
            VodDetailFallbackPolicy.resolve(
                    true,
                    () -> { throw new IOException("primary 502"); },
                    () -> { throw new IOException("mirror 503"); },
                    (FakeDetail d) -> d.links
            );
            fail("Expected IOException when both primary and mirror fail");
        } catch (IOException expected) {
            assertEquals("mirror 503", expected.getMessage());
        }
    }
}
