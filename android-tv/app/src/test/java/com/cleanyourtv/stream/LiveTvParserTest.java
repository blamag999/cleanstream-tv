package com.cleanyourtv.stream;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class LiveTvParserTest {
    @Test public void parsesM3uMetadataAndHeaders() {
        String m3u = """
                #EXTM3U
                #EXTINF:-1 tvg-id="vtv1" tvg-logo="https://img/logo.png" group-title="Trong nước",VTV1
                #EXTVLCOPT:http-user-agent=TestAgent
                #EXTVLCOPT:http-referrer=https://example.com/
                https://example.com/live.m3u8
                """;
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
        String json = """
                {"channels":[{"id":"1","title":"News","group":["Local","Extra"],"tvgId":"news.id",
                "urls":[{"type":"webview","url":"https://page.example"},
                {"type":"direct","url":"https://stream.example/live.m3u8"},
                {"provider":"direct","url":"https://stream2.example/live.m3u8"},
                {"url":"https://proxy.example/shaka.html?videoUrl=x&keys=a:b"},
                {"type":"direct","url":"https://protected.example/live.m3u8","license":"x"},
                {"type":"direct","url":"https://authed.example/live.m3u8","headers":{"Authorization":"Bearer x"}}]}]}
                """;
        List<LiveChannel> channels = LiveTvParser.parseNetTvJson(json, "personal");
        assertEquals(1, channels.size());
        assertEquals("Local", channels.get(0).group);
        assertEquals(2, channels.get(0).candidates.size());
        assertEquals("https://stream.example/live.m3u8", channels.get(0).candidates.get(0).url);
        assertEquals("https://stream2.example/live.m3u8", channels.get(0).candidates.get(1).url);
    }

    @Test public void malformedJsonReturnsEmptyList() {
        assertTrue(LiveTvParser.parseNetTvJson("{", "x").isEmpty());
    }

    @Test public void normalizesTvgId() {
        assertEquals("vtv1.hd", LiveTvParser.normalizeTvgId("VTV1.HD"));
    }
}
