import test from 'node:test';
import assert from 'node:assert/strict';
import { parseM3u } from '../src/m3u.js';
import { filterHlsPlaylist } from '../src/hls-filter.js';
import { handleRequest } from '../src/index.js';

test('parseM3u parses EXTINF metadata and stream URLs', () => {
  const sample = `#EXTM3U
#EXTINF:-1 tvg-id="vtv1" tvg-logo="https://img.test/vtv1.png" group-title="News",VTV1 HD
https://cdn.example.com/vtv1/index.m3u8
#EXTINF:-1 group-title="Movies",Classic Cinema
https://cdn.example.com/classic/master.m3u8
`;
  const items = parseM3u(sample, 'vn');
  assert.equal(items.length, 2);
  assert.equal(items[0].name, 'VTV1 HD');
  assert.equal(items[0].poster, 'https://img.test/vtv1.png');
  assert.equal(items[0].group, 'News');
  assert.equal(items[0].url, 'https://cdn.example.com/vtv1/index.m3u8');
  assert.match(items[0].id, /^ctv:vn:0:/);
});

test('filterHlsPlaylist strips discontinuity ad breaks and ad-pattern segments', () => {
  const playlist = `#EXTM3U
#EXT-X-VERSION:3
#EXT-X-TARGETDURATION:10
#EXTINF:10.0,
seg001.ts
#EXTINF:10.0,
seg002.ts
#EXTINF:10.0,
seg003.ts
#EXT-X-DISCONTINUITY
#EXTINF:10.0,
https://ads.thirdparty.net/promo/ad1.ts
#EXTINF:10.0,
https://ads.thirdparty.net/promo/ad2.ts
#EXT-X-DISCONTINUITY
#EXTINF:10.0,
seg004.ts
#EXTINF:10.0,
seg005.ts
#EXT-X-ENDLIST
`;
  const cleaned = filterHlsPlaylist(
    playlist,
    'https://video.example.com/movie/index.m3u8',
    'https://worker.test',
    { stripDiscontinuityAds: true, adPatterns: ['promo', 'ads.'] }
  );
  assert.ok(cleaned.includes('https://video.example.com/movie/seg001.ts'));
  assert.ok(cleaned.includes('https://video.example.com/movie/seg004.ts'));
  assert.ok(!cleaned.includes('ads.thirdparty.net'));
});

test('filterHlsPlaylist trims leading segments according to skipIntroSeconds', () => {
  const playlist = `#EXTM3U
#EXT-X-VERSION:3
#EXT-X-TARGETDURATION:10
#EXTINF:8.0,
intro1.ts
#EXTINF:8.0,
intro2.ts
#EXTINF:10.0,
main1.ts
#EXTINF:10.0,
main2.ts
#EXT-X-ENDLIST
`;
  const cleaned = filterHlsPlaylist(
    playlist,
    'https://video.example.com/ep1/index.m3u8',
    'https://worker.test',
    { skipIntroSeconds: 16 }
  );
  assert.ok(!cleaned.includes('intro1.ts'));
  assert.ok(!cleaned.includes('intro2.ts'));
  assert.ok(cleaned.includes('https://video.example.com/ep1/main1.ts'));
  assert.ok(cleaned.includes('https://video.example.com/ep1/main2.ts'));
});

test('filterHlsPlaylist trims custom per-source skipRanges (intro + mid-roll)', () => {
  const playlist = `#EXTM3U
#EXT-X-VERSION:3
#EXT-X-TARGETDURATION:10
#EXTINF:10.0,
s0_00_10.ts
#EXTINF:10.0,
s1_10_20.ts
#EXTINF:10.0,
s2_20_30.ts
#EXTINF:10.0,
s3_30_40.ts
#EXTINF:10.0,
s4_40_50.ts
#EXTINF:10.0,
s5_50_60.ts
#EXT-X-ENDLIST
`;
  const cleaned = filterHlsPlaylist(
    playlist,
    'https://video.example.com/ep1/index.m3u8',
    'https://worker.test',
    {
      skipRanges: [
        { from: '00:00', to: '00:10' },
        { from: '00:30', to: '00:50' },
      ],
    }
  );
  assert.ok(!cleaned.includes('s0_00_10.ts'));
  assert.ok(cleaned.includes('s1_10_20.ts'));
  assert.ok(cleaned.includes('s2_20_30.ts'));
  assert.ok(!cleaned.includes('s3_30_40.ts'));
  assert.ok(!cleaned.includes('s4_40_50.ts'));
  assert.ok(cleaned.includes('s5_50_60.ts'));
});

test('handleRequest serves Stremio manifest, catalog, and proxied stream', async () => {
  const mockM3u = `#EXTM3U
#EXTINF:-1 tvg-logo="https://img.test/a.png" group-title="Test",Demo Channel
https://cdn.example.com/live/demo.m3u8
`;
  const mockFetcher = async (url) => {
    if (String(url).includes('vn.m3u')) {
      return new Response(mockM3u, { status: 200 });
    }
    return new Response('not found', { status: 404 });
  };

  const manifestRes = await handleRequest(new Request('https://addon.test/manifest.json'), {}, mockFetcher);
  assert.equal(manifestRes.status, 200);
  const manifest = await manifestRes.json();
  assert.equal(manifest.id, 'com.cleanyourtv.sources.addon');
  assert.ok(manifest.catalogs.length >= 1);

  const catRes = await handleRequest(
    new Request('https://addon.test/catalog/tv/ctv-public-m3u-example.json'),
    {},
    mockFetcher
  );
  const cat = await catRes.json();
  assert.equal(cat.metas.length, 1);
  const itemId = cat.metas[0].id;

  const streamRes = await handleRequest(
    new Request(`https://addon.test/stream/tv/${encodeURIComponent(itemId)}.json`),
    {},
    mockFetcher
  );
  const streamData = await streamRes.json();
  assert.equal(streamData.streams.length, 1);
  assert.ok(streamData.streams[0].url.startsWith('https://addon.test/proxy/m3u8?'));
});

test('NguonC source IDs are preserved and primary/fallback catalogs parse', async () => {
  const config = (await import('../../sources.json', { with: { type: 'json' } })).default;
  const sources = config.sources.filter((s) => s.id.startsWith('nguonc-'));
  assert.deepEqual(sources.map((s) => s.id), ['nguonc-phim-le', 'nguonc-phim-bo', 'nguonc-hoat-hinh', 'nguonc-tv-shows']);
  for (const source of sources) {
    const calls = [];
    const fetcher = async (url) => {
      calls.push(url);
      if (url.includes('phim.nguonc.com')) return new Response('blocked', { status: 403 });
      return Response.json({ data: { items: [
        { slug: 'test-movie', name: 'Test Movie', poster_url: 'https://cdn.example.com/poster.jpg' },
      ] } });
    };
    const { fetchJsonCatalog, fetchJsonDetail } = await import('../src/json-source.js');
    const metas = await fetchJsonCatalog(source, {}, fetcher);
    assert.equal(metas.length, 1);
    assert.ok(metas[0].id.includes('test-movie'));
    assert.ok(calls.some((url) => url.includes('nguonc.com/api/films/')));
    const detail = await fetchJsonDetail(source, 'test-movie', async (url) =>
      url.includes('phim.nguonc.com')
        ? new Response('blocked', { status: 403 })
        : Response.json({ movie: { name: 'Test Movie', episodes: [
          { server_name: 'Main', items: [{ name: 'Full', embed: 'https://player.example.com/embed' }] },
        ] } })
    );
    const { extractJsonMetaAndStreams } = await import('../src/json-source.js');
    const parsed = extractJsonMetaAndStreams(source, 'test-movie', detail, 'https://addon.test', config.defaultAdFilter);
    assert.equal(parsed.streams.length, 1);
    assert.equal(parsed.streams[0].externalUrl, 'https://player.example.com/embed');
  }
});
