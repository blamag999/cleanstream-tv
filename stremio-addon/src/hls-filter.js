/**
 * HLS (.m3u8) Ad-Stripping & Intro-Skip Filter.
 *
 * - Rewrites relative segment/key URLs to absolute URLs so Stremio streams media segments
 *   directly from the origin CDN (the Worker only processes tiny text playlists).
 * - Strips segments matching adPatterns (e.g. doubleclick, /ads/, preroll, midroll...).
 * - Optionally strips short #EXT-X-DISCONTINUITY ad blocks whose host or path prefix differs
 *   from the main content stream.
 * - Optionally trims leading segments up to skipIntroSeconds (for fixed pre-roll ads).
 */

export function resolveUrl(uri, baseUrl) {
  try {
    return new URL(uri, baseUrl).toString();
  } catch {
    return uri;
  }
}

export function parseTimestampSeconds(val) {
  if (typeof val === 'number' && Number.isFinite(val)) return Math.max(0, val);
  const str = String(val || '').trim();
  if (!str) return 0;
  if (/^\d+(\.\d+)?$/.test(str)) return Math.max(0, parseFloat(str));
  const parts = str.split(':').map((p) => parseFloat(p));
  if (parts.some((n) => !Number.isFinite(n))) return 0;
  if (parts.length === 2) return Math.max(0, parts[0] * 60 + parts[1]);
  if (parts.length === 3) return Math.max(0, parts[0] * 3600 + parts[1] * 60 + parts[2]);
  return 0;
}

export function normalizeSkipRanges(ranges = [], skipIntroSeconds = 0) {
  const out = [];
  const intro = parseTimestampSeconds(skipIntroSeconds);
  if (intro > 0) out.push({ from: 0, to: intro });
  if (Array.isArray(ranges)) {
    for (const r of ranges) {
      if (!r) continue;
      const from = parseTimestampSeconds(r.from ?? r[0]);
      const to = parseTimestampSeconds(r.to ?? r[1]);
      if (to > from) out.push({ from, to });
    }
  }
  return out;
}

export function serializeSkipRanges(ranges = []) {
  return ranges.map((r) => `${r.from}-${r.to}`).join(',');
}

export function parseSkipRangesParam(param) {
  if (!param) return [];
  return String(param)
    .split(',')
    .map((chunk) => {
      const [a, b] = chunk.split('-');
      const from = parseTimestampSeconds(a);
      const to = parseTimestampSeconds(b);
      return to > from ? { from, to } : null;
    })
    .filter(Boolean);
}

export function buildProxyUrl(proxyOrigin, targetUrl, filterOpts = {}) {
  const u = new URL('/proxy/m3u8', proxyOrigin);
  u.searchParams.set('url', targetUrl);
  const ranges = normalizeSkipRanges(filterOpts.skipRanges, filterOpts.skipIntroSeconds);
  if (ranges.length > 0) {
    u.searchParams.set('ranges', serializeSkipRanges(ranges));
  }
  if (filterOpts.stripDiscontinuityAds === false) {
    u.searchParams.set('disc', '0');
  }
  if (filterOpts.minAdBlockSeconds != null) {
    u.searchParams.set('minAd', String(filterOpts.minAdBlockSeconds));
  }
  if (filterOpts.maxAdBlockSeconds != null) {
    u.searchParams.set('maxAd', String(filterOpts.maxAdBlockSeconds));
  }
  if (Array.isArray(filterOpts.adPatterns) && filterOpts.adPatterns.length > 0) {
    u.searchParams.set('pat', filterOpts.adPatterns.join(','));
  }
  return u.toString();
}

export function filterHlsPlaylist(playlistText, baseUrl, proxyOrigin, opts = {}) {
  const lines = String(playlistText || '').split(/\r?\n/);
  const isMaster = lines.some((l) => l.trim().startsWith('#EXT-X-STREAM-INF'));

  if (isMaster) {
    return rewriteMasterPlaylist(lines, baseUrl, proxyOrigin, opts);
  }
  return filterMediaPlaylist(lines, baseUrl, opts);
}

function rewriteMasterPlaylist(lines, baseUrl, proxyOrigin, opts) {
  const out = [];
  for (let i = 0; i < lines.length; i++) {
    const raw = lines[i];
    const trimmed = raw.trim();
    if (!trimmed) continue;

    if (trimmed.startsWith('#')) {
      // Rewrite URI="..." inside #EXT-X-MEDIA (audio/subtitle tracks) to absolute URLs
      out.push(rewriteTagUri(raw, baseUrl));
      continue;
    }

    const abs = resolveUrl(trimmed, baseUrl);
    out.push(proxyOrigin ? buildProxyUrl(proxyOrigin, abs, opts) : abs);
  }
  return out.join('\n') + '\n';
}

function filterMediaPlaylist(lines, baseUrl, opts) {
  const stripDisc = opts.stripDiscontinuityAds !== false;
  const minAd = Number.isFinite(opts.minAdBlockSeconds) ? opts.minAdBlockSeconds : 5;
  const maxAd = Number.isFinite(opts.maxAdBlockSeconds) ? opts.maxAdBlockSeconds : 90;
  const skipRanges = normalizeSkipRanges(opts.skipRanges, opts.skipIntroSeconds);
  const patterns = (opts.adPatterns || [])
    .map((p) => String(p).trim().toLowerCase())
    .filter(Boolean);

  const header = [];
  const footer = [];
  const blocks = [[]]; // array of discontinuity blocks, each containing segment objects
  let pendingTags = [];
  let inSegments = false;

  for (let i = 0; i < lines.length; i++) {
    const raw = lines[i];
    const trimmed = raw.trim();
    if (!trimmed) continue;

    if (trimmed === '#EXT-X-ENDLIST') {
      footer.push(trimmed);
      continue;
    }

    if (trimmed === '#EXT-X-DISCONTINUITY') {
      inSegments = true;
      if (blocks[blocks.length - 1].length > 0) {
        blocks.push([]);
      }
      continue;
    }

    if (trimmed.startsWith('#EXTINF:')) {
      inSegments = true;
      const dur = parseFloat(trimmed.slice('#EXTINF:'.length).split(',')[0]) || 0;
      pendingTags.push({ raw, duration: dur });
      continue;
    }

    if (trimmed.startsWith('#')) {
      const rewritten = rewriteTagUri(raw, baseUrl);
      if (!inSegments) {
        header.push(rewritten);
      } else {
        pendingTags.push({ raw: rewritten, duration: 0 });
      }
      continue;
    }

    // Segment URI line
    inSegments = true;
    const absUri = resolveUrl(trimmed, baseUrl);
    const dur = pendingTags.reduce((acc, t) => acc + t.duration, 0);
    blocks[blocks.length - 1].push({
      tags: pendingTags.map((t) => t.raw),
      uri: absUri,
      duration: dur,
      prefix: segmentPrefix(absUri),
    });
    pendingTags = [];
  }

  // Determine dominant content prefix (longest total duration across blocks)
  const prefixDurations = new Map();
  for (const block of blocks) {
    for (const seg of block) {
      prefixDurations.set(seg.prefix, (prefixDurations.get(seg.prefix) || 0) + seg.duration);
    }
  }
  let mainPrefix = '';
  let maxDur = -1;
  for (const [prefix, total] of prefixDurations.entries()) {
    if (total > maxDur) {
      maxDur = total;
      mainPrefix = prefix;
    }
  }

  // Filter ad blocks and ad-matching segments
  const keptBlocks = [];
  for (let b = 0; b < blocks.length; b++) {
    const block = blocks[b];
    if (block.length === 0) continue;

    const blockDuration = block.reduce((acc, s) => acc + s.duration, 0);
    const matchesPattern = block.some((s) => isAdUri(s.uri, patterns));
    const foreignPrefix = mainPrefix && block.every((s) => s.prefix !== mainPrefix);

    if (matchesPattern) {
      // Strip matching segments; if the whole discontinuity block is short, drop the block
      if (blocks.length > 1 && blockDuration <= maxAd) continue;
      const cleanSegs = block.filter((s) => !isAdUri(s.uri, patterns));
      if (cleanSegs.length > 0) keptBlocks.push(cleanSegs);
      continue;
    }

    if (stripDisc && blocks.length > 1 && foreignPrefix && blockDuration >= minAd && blockDuration <= maxAd) {
      // Short discontinuity block from a different host/path prefix -> SSAI ad break
      continue;
    }

    keptBlocks.push(block);
  }

  // Apply skipRanges (including skipIntroSeconds) by tracking cumulative media time
  let cursor = 0;
  const finalBlocks = [];
  for (const block of keptBlocks) {
    const outSegs = [];
    for (const seg of block) {
      const segStart = cursor;
      const segEnd = cursor + seg.duration;
      cursor = segEnd;
      const segMid = segStart + seg.duration * 0.5;
      const inSkipRange = skipRanges.some((r) => segMid >= r.from && segMid < r.to);
      if (inSkipRange) continue;
      outSegs.push(seg);
    }
    if (outSegs.length > 0) finalBlocks.push(outSegs);
  }

  // Reassemble playlist
  const out = [...header];
  for (let b = 0; b < finalBlocks.length; b++) {
    if (b > 0) out.push('#EXT-X-DISCONTINUITY');
    for (const seg of finalBlocks[b]) {
      for (const tag of seg.tags) out.push(tag);
      out.push(seg.uri);
    }
  }
  for (const f of footer) out.push(f);
  return out.join('\n') + '\n';
}

function isAdUri(uri, patterns) {
  if (!patterns.length) return false;
  const lower = uri.toLowerCase();
  return patterns.some((p) => lower.includes(p));
}

function segmentPrefix(uri) {
  try {
    const u = new URL(uri);
    const parts = u.pathname.split('/').filter(Boolean);
    const dir = parts.slice(0, Math.max(0, parts.length - 1)).join('/');
    return `${u.host}/${dir}`;
  } catch {
    return '';
  }
}

function rewriteTagUri(line, baseUrl) {
  return line.replace(/URI="([^"]+)"/g, (_, uri) => `URI="${resolveUrl(uri, baseUrl)}"`);
}
