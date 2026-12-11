/**
 * Lightweight M3U / M3U8 playlist parser for Stremio catalogs and streams.
 */

const ATTR_RE = /([a-zA-Z0-9_-]+)="([^"]*)"/g;

export function parseM3u(text, sourceId) {
  const lines = String(text || '').split(/\r?\n/);
  const items = [];
  let pending = null;

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i].trim();
    if (!line) continue;

    if (line.startsWith('#EXTINF:')) {
      const attrs = {};
      let m;
      ATTR_RE.lastIndex = 0;
      while ((m = ATTR_RE.exec(line)) !== null) {
        attrs[m[1].toLowerCase()] = m[2];
      }
      const comma = line.lastIndexOf(',');
      const title = comma >= 0 ? line.slice(comma + 1).trim() : (attrs['tvg-name'] || 'Untitled');
      pending = {
        name: title || attrs['tvg-name'] || 'Untitled',
        poster: attrs['tvg-logo'] || '',
        group: attrs['group-title'] || '',
        tvgId: attrs['tvg-id'] || '',
      };
      continue;
    }

    if (line.startsWith('#')) continue;

    // Stream URL line
    if (/^https?:\/\//i.test(line)) {
      const idx = items.length;
      const meta = pending || { name: `Stream ${idx + 1}`, poster: '', group: '', tvgId: '' };
      const slug = slugify(meta.tvgId || meta.name) || String(idx);
      items.push({
        id: `ctv:${sourceId}:${idx}:${slug}`,
        name: meta.name,
        poster: meta.poster,
        group: meta.group,
        url: line,
      });
      pending = null;
    }
  }

  return items;
}

function slugify(str) {
  return String(str || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 40);
}
