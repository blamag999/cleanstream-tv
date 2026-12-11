import bundledConfig from '../../sources.json' with { type: 'json' };
import { parseM3u } from './m3u.js';
import { buildProxyUrl, filterHlsPlaylist, parseSkipRangesParam } from './hls-filter.js';
import { extractJsonMetaAndStreams, fetchJsonCatalog, fetchJsonDetail, mergeAdFilter } from './json-source.js';

const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, HEAD, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type',
};

let cachedRemoteConfig = null;
let cachedRemoteAt = 0;

export async function loadConfig(env = {}, fetcher = fetch) {
  const remoteUrl = (env.SOURCES_URL || '').trim();
  if (!remoteUrl) return bundledConfig;

  const ttlMs = Math.max(5, Number(env.CACHE_TTL_SECONDS) || 60) * 1000;
  const now = Date.now();
  if (cachedRemoteConfig && now - cachedRemoteAt < ttlMs) {
    return cachedRemoteConfig;
  }

  try {
    const res = await fetcher(remoteUrl, { headers: { 'Cache-Control': 'no-cache' } });
    if (res.ok) {
      const parsed = await res.json();
      if (parsed && Array.isArray(parsed.sources)) {
        cachedRemoteConfig = parsed;
        cachedRemoteAt = now;
        return parsed;
      }
    }
  } catch {
    // Fall back to last cached config or bundled sources.json
  }
  return cachedRemoteConfig || bundledConfig;
}

export function buildManifest(config) {
  const activeSources = (config.sources || []).filter((s) => s.enabled !== false);
  const catalogs = activeSources.map((s) => ({
    type: s.catalogType || (s.type === 'm3u' ? 'tv' : 'movie'),
    id: `ctv-${s.id}`,
    name: s.name,
    extra: [{ name: 'search', isRequired: false }, { name: 'skip', isRequired: false }],
  }));
  const types = Array.from(new Set(catalogs.map((c) => c.type)));
  return {
    id: 'com.cleanyourtv.sources.addon',
    version: '1.0.0',
    name: config.addonName || 'CleanTV Sources',
    description: config.addonDescription || 'Public M3U/M3U8 & JSON API aggregator with HLS ad-filtering.',
    resources: ['catalog', 'meta', 'stream'],
    types: types.length > 0 ? types : ['movie', 'tv'],
    idPrefixes: ['ctv:'],
    catalogs,
  };
}

function parseExtra(extraSegment = '') {
  const out = {};
  if (!extraSegment) return out;
  for (const part of extraSegment.split('&')) {
    const eq = part.indexOf('=');
    if (eq > 0) {
      out[decodeURIComponent(part.slice(0, eq))] = decodeURIComponent(part.slice(eq + 1));
    }
  }
  return out;
}

function jsonResponse(body, status = 200, maxAge = 60) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...CORS_HEADERS,
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': `public, max-age=${maxAge}`,
    },
  });
}

async function handleCatalog(config, catalogId, extra, fetcher) {
  const sourceId = catalogId.replace(/^ctv-/, '');
  const source = (config.sources || []).find((s) => s.id === sourceId && s.enabled !== false);
  if (!source) return jsonResponse({ metas: [] });

  const search = (extra.search || '').trim();
  const skip = Math.max(0, parseInt(extra.skip || '0', 10) || 0);

  if (source.type === 'm3u') {
    const res = await fetcher(source.url, { headers: source.headers || {} });
    if (!res.ok) return jsonResponse({ metas: [] });
    let items = parseM3u(await res.text(), source.id);
    if (search) {
      const q = search.toLowerCase();
      items = items.filter((it) => it.name.toLowerCase().includes(q) || it.group.toLowerCase().includes(q));
    }
    const page = items.slice(skip, skip + 60);
    const type = source.catalogType || 'tv';
    return jsonResponse({
      metas: page.map((it) => ({
        id: it.id,
        type,
        name: it.name,
        poster: it.poster || undefined,
        genres: it.group ? [it.group] : undefined,
      })),
    });
  }

  if (source.type === 'json_api') {
    const metas = await fetchJsonCatalog(source, { search, skip }, fetcher);
    return jsonResponse({ metas });
  }

  return jsonResponse({ metas: [] });
}

async function handleMetaOrStream(config, kind, itemId, proxyOrigin, fetcher) {
  const decoded = decodeURIComponent(itemId);
  const parts = decoded.split(':'); // ctv:<sourceId>:<rest...>
  if (parts.length < 3 || parts[0] !== 'ctv') {
    return jsonResponse(kind === 'meta' ? { meta: null } : { streams: [] });
  }
  const sourceId = parts[1];
  const rest = parts.slice(2).join(':');
  const source = (config.sources || []).find((s) => s.id === sourceId && s.enabled !== false);
  if (!source) return jsonResponse(kind === 'meta' ? { meta: null } : { streams: [] });

  if (source.type === 'm3u') {
    const res = await fetcher(source.url, { headers: source.headers || {} });
    if (!res.ok) return jsonResponse(kind === 'meta' ? { meta: null } : { streams: [] });
    const items = parseM3u(await res.text(), source.id);
    const item = items.find((it) => it.id === decoded);
    if (!item) return jsonResponse(kind === 'meta' ? { meta: null } : { streams: [] });

    if (kind === 'meta') {
      return jsonResponse({
        meta: {
          id: item.id,
          type: source.catalogType || 'tv',
          name: item.name,
          poster: item.poster || undefined,
          genres: item.group ? [item.group] : undefined,
        },
      });
    }

    const adOpts = mergeAdFilter(config.defaultAdFilter, source.adFilter);
    const isHls = /\.m3u8(\?|$)/i.test(item.url);
    const finalUrl = adOpts.enabled && isHls ? buildProxyUrl(proxyOrigin, item.url, adOpts) : item.url;
    return jsonResponse({
      streams: [
        {
          name: source.name,
          title: adOpts.enabled && isHls ? `${item.name} [Ad-Free HLS]` : item.name,
          url: finalUrl,
        },
      ],
    });
  }

  if (source.type === 'json_api') {
    const rawId = decodeURIComponent(rest);
    const detail = await fetchJsonDetail(source, rawId, fetcher);
    if (!detail) return jsonResponse(kind === 'meta' ? { meta: null } : { streams: [] });
    const { meta, streams } = extractJsonMetaAndStreams(source, rawId, detail, proxyOrigin, config.defaultAdFilter);
    return jsonResponse(kind === 'meta' ? { meta } : { streams });
  }

  return jsonResponse(kind === 'meta' ? { meta: null } : { streams: [] });
}

async function handleHlsProxy(url, proxyOrigin, config, fetcher) {
  const target = url.searchParams.get('url');
  if (!target || !/^https?:\/\//i.test(target)) {
    return new Response('Missing or invalid url parameter', { status: 400, headers: CORS_HEADERS });
  }

  const res = await fetcher(target, {
    headers: { 'User-Agent': 'Mozilla/5.0 (Linux; Android 14; TV) AppleWebKit/537.36' },
  });
  if (!res.ok) {
    return new Response(`Upstream error: ${res.status}`, { status: 502, headers: CORS_HEADERS });
  }

  const text = await res.text();
  const defaults = config.defaultAdFilter || {};
  const patParam = url.searchParams.get('pat');
  const opts = {
    stripDiscontinuityAds: url.searchParams.get('disc') !== '0',
    skipIntroSeconds: Number(url.searchParams.get('skip')) || 0,
    skipRanges: parseSkipRangesParam(url.searchParams.get('ranges')),
    minAdBlockSeconds: url.searchParams.has('minAd')
      ? Number(url.searchParams.get('minAd'))
      : (defaults.minAdBlockSeconds ?? 5),
    maxAdBlockSeconds: url.searchParams.has('maxAd')
      ? Number(url.searchParams.get('maxAd'))
      : (defaults.maxAdBlockSeconds ?? 90),
    adPatterns: patParam ? patParam.split(',') : (defaults.adPatterns || []),
  };

  const cleaned = filterHlsPlaylist(text, res.url || target, proxyOrigin, opts);
  return new Response(cleaned, {
    status: 200,
    headers: {
      ...CORS_HEADERS,
      'Content-Type': 'application/vnd.apple.mpegurl; charset=utf-8',
      'Cache-Control': 'no-cache',
    },
  });
}

function landingPage(origin, manifest) {
  const manifestUrl = `${origin}/manifest.json`;
  const stremioUrl = manifestUrl.replace(/^https?:\/\//i, 'stremio://');
  const html = `<!doctype html>
<html lang="vi">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<title>${manifest.name}</title>
<style>
  body { font-family: system-ui, sans-serif; background: #0d1117; color: #f0f6fc; display: grid; place-items: center; min-height: 100vh; margin: 0; }
  .card { background: #161b22; border: 1px solid #30363d; border-radius: 18px; padding: 32px; max-width: 520px; width: 90%; }
  h1 { margin: 0 0 8px; font-size: 24px; }
  p { color: #8b949e; line-height: 1.5; }
  code { display: block; background: #0d1117; padding: 12px; border-radius: 10px; word-break: break-all; margin: 16px 0; color: #38bdf8; }
  a.btn { display: inline-block; background: #38bdf8; color: #0d1117; font-weight: 600; text-decoration: none; padding: 12px 20px; border-radius: 12px; }
</style>
</head>
<body>
  <div class="card">
    <h1>${manifest.name}</h1>
    <p>${manifest.description}</p>
    <p>Số nguồn đang bật: <strong>${manifest.catalogs.length}</strong></p>
    <code>${manifestUrl}</code>
    <a class="btn" href="${stremioUrl}">Cài vào Stremio</a>
  </div>
</body>
</html>`;
  return new Response(html, { headers: { ...CORS_HEADERS, 'Content-Type': 'text/html; charset=utf-8' } });
}

export async function handleRequest(request, env = {}, fetcher = fetch) {
  if (request.method === 'OPTIONS') {
    return new Response(null, { status: 204, headers: CORS_HEADERS });
  }

  const url = new URL(request.url);
  const path = url.pathname;
  const config = await loadConfig(env, fetcher);

  if (path === '/' || path === '') {
    return landingPage(url.origin, buildManifest(config));
  }
  if (path === '/health') {
    return jsonResponse({ ok: true, sources: (config.sources || []).length }, 200, 0);
  }
  if (path === '/manifest.json') {
    return jsonResponse(buildManifest(config), 200, 60);
  }
  if (path === '/proxy/m3u8') {
    return handleHlsProxy(url, url.origin, config, fetcher);
  }

  // /catalog/:type/:id.json or /catalog/:type/:id/:extra.json
  const catalogMatch = path.match(/^\/catalog\/([^/]+)\/([^/]+?)(?:\/([^/]+))?\.json$/);
  if (catalogMatch) {
    return handleCatalog(config, decodeURIComponent(catalogMatch[2]), parseExtra(catalogMatch[3] || ''), fetcher);
  }

  // /meta/:type/:id.json
  const metaMatch = path.match(/^\/meta\/([^/]+)\/(.+)\.json$/);
  if (metaMatch) {
    return handleMetaOrStream(config, 'meta', metaMatch[2], url.origin, fetcher);
  }

  // /stream/:type/:id.json
  const streamMatch = path.match(/^\/stream\/([^/]+)\/(.+)\.json$/);
  if (streamMatch) {
    return handleMetaOrStream(config, 'stream', streamMatch[2], url.origin, fetcher);
  }

  return jsonResponse({ error: 'Not found' }, 404, 0);
}

export default {
  fetch(request, env) {
    return handleRequest(request, env, fetch);
  },
};
