package com.cleanyourtv.stream;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class LiveTvParserTest {
    @Test public void parsesM3uMetadataAndHeaders() {
        String m3u = "#EXTM3U\n#EXTINF:-1 tvg-id=\\"vtv1\\" tvg-logo=\\"https://img/logo.png\\" group-title=\\"Trong nước\\",VTV1\n"
                + "#EXTVLCOPT:http-user-agent=TestAgent\n#EXTVLCOPT:http-referrer=https://example.com/\n"
                + "https://example.com/live.m3u8\n";
        List<LiveChannel> channels = LiveTvParser.parseM3u(m3u, "local");
        assertEquals(1, channels.size());
        LiveChannel channel = channels.get(0);
        assertEquals("VTV1", channel.title);
        assertEquals("vtv1", channel.tvgId);
        assertEquals("Trong nước", channel.group);
        assertEquals("TestAgent", channel.candidates.get(0).headers.get("User-Agent"));
        assertEquals("https://example.com/", channel.candidates.get(0).headers.get("Referer"));
    }

    @Test public void parsesOnlyDirectNetTvCandidates() {
        String json = "{\\"channels\\":[{\\"id\\":\\"1\\",\\"title\\":\\"News\\","
                + "\\"group\\":\\"Local\\",\\"tvgId\\":\\"news.id\\","
                + "\\"urls\\":[{\\"type\\":\\"webview\\",\\"url\\":\\"https://page.example\\"},"
                + "{\\"type\\":\\"direct\\",\\"url\\":\\"https://stream.example/live.m3u8\\"},"
                + "{\\"type\\":\\"direct\\",\\"url\\":\\"https://protected.example/live.m3u8\\",\\"license\\":\\"x\\"}]}]}";
        List<LiveChannel> channels = LiveTvParser.parseNetTvJson(json, "personal");
        assertEquals(1, channels.size());
        assertEquals(1, channels.get(0).candidates.size());
        assertEquals("https://stream.example/live.m3u8", channels.get(0).candidates.get(0).url);
    }

    @Test public void malformedJsonReturnsEmptyList() {
        assertTrue(LiveTvParser.parseNetTvJson("{", "x").isEmpty());
    }

    @Test public void normalizesTvgId() {
        assertEquals("vtv1.hd", LiveTvParser.normalizeTvgId("VTV1.HD"));
    }
}
