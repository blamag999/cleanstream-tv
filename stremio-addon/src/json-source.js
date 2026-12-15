/**
 * Generic configurable REST JSON API adapter driven by sources.json field mappings.
 */

import { buildProxyUrl, resolveUrl } from './hls-filter.js';

export function getByPath(obj, path) {
  if (!obj || !path) return undefined;
  const parts = String(path).split('.');
  let cur = obj;
  for (const p of parts) {
    if (cur == null) return undefined;
    cur = cur[p];
  }
  return cur;
}

export function mergeAdFilter(defaultFilter = {}, sourceFilter = {}) {
  const mergedPatterns = Array.from(
    new Set([...(defaultFilter.adPatterns || []), ...(sourceFilter.adPatterns || [])])
  );
  return {
    enabled: sourceFilter.enabled !== undefined ? Boolean(sourceFilter.enabled) : Boolean(defaultFilter.enabled),
    stripDiscontinuityAds:
      sourceFilter.stripDiscontinuityAds !== undefined
        ? Boolean(sourceFilter.stripDiscontinuityAds)
        : defaultFilter.stripDiscontinuityAds !== false,
    minAdBlockSeconds: sourceFilter.minAdBlockSeconds ?? defaultFilter.minAdBlockSeconds ?? 5,
    maxAdBlockSeconds: sourceFilter.maxAdBlockSeconds ?? defaultFilter.maxAdBlockSeconds ?? 90,
    skipIntroSeconds: sourceFilter.skipIntroSeconds ?? 0,
    skipRanges: Array.isArray(sourceFilter.skipRanges) ? sourceFilter.skipRanges : [],
    adPatterns: mergedPatterns,
  };
}

/**
 * NguonC exposes its API on two public hosts. Try a fallback when the
 * primary is blocked, returns invalid JSON, or returns an empty catalog.
 */
async function fetchJsonCandidates(urls, fetcher, source, pick) {
  for (const url of urls.filter(Boolean)) {
    try {
      const res = await fetcher(url, {
        headers: { Accept: 'application/json', ...(source.headers || {}) },
      });
      if (!res.ok) continue;
      const data = await res.json();
      if (pick(data)) return data;
    } catch {
      // A host may fail DNS, HTTP, or JSON parsing; try the other host.
    }
  }
  return null;
}

export async function fetchJsonCatalog(source, { search = '', skip = 0 } = {}, fetcher = fetch) {
  const page = Math.floor(skip / (source.pageSize || 20)) + 1;
  const searching = Boolean(search && source.searchUrl);
  const template = searching ? source.searchUrl : source.catalogUrl;
  const fallback = searching ? source.searchFallbackUrl : source.catalogFallbackUrl;
  if (!template) return [];

  const expand = (url) => url
    ?.replace('{page}', encodeURIComponent(String(page)))
    .replace('{query}', encodeURIComponent(search));
  const f = source.fields || {};
  const getItems = (data) => {
    if (Array.isArray(data)) return data;
    const mapped = f.items ? getByPath(data, f.items) : null;
    return Array.isArray(mapped) ? mapped :
      (Array.isArray(data?.items) ? data.items :
      (Array.isArray(data?.data?.items) ? data.data.items : []));
  };
  const json = await fetchJsonCandidates(
    [expand(template), expand(fallback)], fetcher, source,
    (data) => getItems(data).length > 0
  );
  if (!json) return [];
  const list = getItems(json);
  const type = source.catalogType || 'movie';
  return list.map((entry) => {
    const rawId = getByPath(entry, f.id || 'id');
    const name = getByPath(entry, f.name || 'name');
    if (rawId == null || !name) return null;
    const posterRaw = getByPath(entry, f.poster || 'poster')
      || entry.poster_url_webp || entry.poster_url || entry.thumb_url;
    const poster = posterRaw
      ? resolveUrl(String(posterRaw), source.posterBaseUrl || source.baseUrl || template)
      : undefined;
    const year = getByPath(entry, f.year || 'year');
    return {
      id: `ctv:${source.id}:${encodeURIComponent(String(rawId))}`,
      type, name: String(name), poster,
      releaseInfo: year ? String(year) : undefined,
    };
  }).filter(Boolean);
}

export async function fetchJsonDetail(source, rawItemId, fetcher = fetch) {
  if (!source.detailUrl) return null;
  const expand = (url) => url?.replace('{id}', encodeURIComponent(rawItemId));
  return fetchJsonCandidates(
    [expand(source.detailUrl), expand(source.detailFallbackUrl)],
    fetcher, source,
    (data) => Boolean(data && (getByPath(data, source.fields?.detailRoot || '') || data.movie || data.name))
  );
}

export function extractJsonMetaAndStreams(source, rawItemId, json, proxyOrigin, defaultAdFilter) {
  const f = source.fields || {};
  const root = f.detailRoot ? getByPath(json, f.detailRoot) : json;
  if (!root) return { meta: null, streams: [] };

  const type = source.catalogType || 'movie';
  const name = String(getByPath(root, f.name || 'name') || rawItemId);
  const posterRaw = getByPath(root, f.poster || 'poster');
  const poster = posterRaw ? resolveUrl(String(posterRaw), source.posterBaseUrl || source.baseUrl || '') : undefined;
  const description = getByPath(root, f.description || 'description');
  const year = getByPath(root, f.year || 'year');

  const adOpts = mergeAdFilter(defaultAdFilter, source.adFilter);
  const streams = [];
  const rawEpisodes = f.episodes ? getByPath(json, f.episodes) ?? getByPath(root, f.episodes) : null;

  const pushStream = (title, rawUrl) => {
    if (!rawUrl || !/^https?:\/\//i.test(String(rawUrl))) return;
    const urlStr = String(rawUrl);
    const isHls = /\.m3u8(\?|$)/i.test(urlStr);
    const finalUrl = adOpts.enabled && isHls && proxyOrigin
      ? buildProxyUrl(proxyOrigin, urlStr, adOpts)
      : urlStr;
    streams.push({
      name: source.name,
      title: adOpts.enabled && isHls ? `${title} [Ad-Free HLS]` : title,
      url: finalUrl,
    });
  };

  const pushEpisode = (title, ep) => {
    const direct = getByPath(ep, f.streamUrl || 'link_m3u8');
    const embed = f.embedUrl ? getByPath(ep, f.embedUrl) : undefined;
    if (direct) {
      pushStream(title, direct);
    } else if (typeof embed === 'string' && /^https:\/\//i.test(embed)) {
      streams.push({ name: source.name, title, externalUrl: embed });
    }
  };

  if (Array.isArray(rawEpisodes)) {
    for (const groupOrEp of rawEpisodes) {
      const group = getByPath(groupOrEp, f.episodeItems || 'server_data');
      if (Array.isArray(group)) {
        const serverName = groupOrEp.server_name || source.name;
        for (const ep of group) {
          const epTitle = getByPath(ep, f.episodeTitle || 'name') || 'Play';
          pushEpisode(`${serverName} · ${epTitle}`, ep);
        }
      } else {
        const epTitle = getByPath(groupOrEp, f.episodeTitle || 'name') || 'Play';
        pushEpisode(epTitle, groupOrEp);
      }
    }
  } else {
    const directUrl = getByPath(root, f.streamUrl || 'link_m3u8');
    pushStream(name, directUrl);
  }

  return {
    meta: {
      id: `ctv:${source.id}:${encodeURIComponent(rawItemId)}`,
      type,
      name,
      poster,
      description: description ? String(description) : undefined,
      releaseInfo: year ? String(year) : undefined,
    },
    streams,
  };
}
