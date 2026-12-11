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

export async function fetchJsonCatalog(source, { search = '', skip = 0 } = {}, fetcher = fetch) {
  const page = Math.floor(skip / (source.pageSize || 20)) + 1;
  const template = search && source.searchUrl ? source.searchUrl : source.catalogUrl;
  if (!template) return [];

  const url = template
    .replace('{page}', encodeURIComponent(String(page)))
    .replace('{query}', encodeURIComponent(search));

  const res = await fetcher(url, { headers: source.headers || {} });
  if (!res.ok) return [];
  const json = await res.json();

  const f = source.fields || {};
  const list = f.items ? getByPath(json, f.items) : (Array.isArray(json) ? json : []);
  if (!Array.isArray(list)) return [];

  const type = source.catalogType || 'movie';
  return list
    .map((entry) => {
      const rawId = getByPath(entry, f.id || 'id');
      const name = getByPath(entry, f.name || 'name');
      if (rawId == null || !name) return null;
      const posterRaw = getByPath(entry, f.poster || 'poster');
      const poster = posterRaw ? resolveUrl(String(posterRaw), source.posterBaseUrl || source.baseUrl || url) : undefined;
      const year = getByPath(entry, f.year || 'year');
      return {
        id: `ctv:${source.id}:${encodeURIComponent(String(rawId))}`,
        type,
        name: String(name),
        poster,
        releaseInfo: year ? String(year) : undefined,
      };
    })
    .filter(Boolean);
}

export async function fetchJsonDetail(source, rawItemId, fetcher = fetch) {
  if (!source.detailUrl) return null;
  const url = source.detailUrl.replace('{id}', encodeURIComponent(rawItemId));
  const res = await fetcher(url, { headers: source.headers || {} });
  if (!res.ok) return null;
  return res.json();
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
