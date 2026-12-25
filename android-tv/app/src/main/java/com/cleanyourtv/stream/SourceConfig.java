package com.cleanyourtv.stream;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import android.net.Uri;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Loads shared sources.json (remote URL or bundled asset) and fetches M3U / JSON API items. */
public final class SourceConfig {

    public static final String PREFS = "cleanstream_prefs";
    public static final String KEY_SOURCES_URL = "sources_url";
    private static final String KEY_SKIP_PREFIX = "skip_override_";
    private static final Pattern EPISODE_NUMBER = Pattern.compile(
            "^(?:(?:tap|episode|ep)[- _]*)?0*([0-9]{1,8})$");
    private static final Pattern M3U_ATTR = Pattern.compile("([a-zA-Z0-9_-]+)=\"([^\"]*)\"");

    public static final class Source {
        public final String id;
        public final String name;
        public final String type; // "m3u" or "json_api"
        public final String url;
        public final String baseUrl;
        public final String catalogUrl;
        public final String searchUrl;
        public final String detailUrl;
        public final String catalogFallbackUrl;
        public final String searchFallbackUrl;
        public final String detailFallbackUrl;
        public final String providerId;
        public final String providerName;
        public final boolean series;
        public final JSONObject fields;
        public final List<SkipRanges.Range> defaultSkipRanges;

        Source(String id, String name, String type, String url, String baseUrl,
               String catalogUrl, String searchUrl, String detailUrl,
               String catalogFallbackUrl, String searchFallbackUrl, String detailFallbackUrl, JSONObject fields,
               List<SkipRanges.Range> defaultSkipRanges, String providerId, String providerName, boolean series) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.url = url;
            this.baseUrl = baseUrl;
            this.catalogUrl = catalogUrl;
            this.searchUrl = searchUrl;
            this.detailUrl = detailUrl;
            this.catalogFallbackUrl = catalogFallbackUrl == null ? "" : catalogFallbackUrl;
            this.searchFallbackUrl = searchFallbackUrl == null ? "" : searchFallbackUrl;
            this.detailFallbackUrl = detailFallbackUrl == null ? "" : detailFallbackUrl;
            this.fields = fields != null ? fields : new JSONObject();
            this.defaultSkipRanges = defaultSkipRanges;
            this.providerId = providerId;
            this.providerName = providerName;
            this.series = series;
        }
    }

    public static final class MediaItem {
        public final String sourceId;
        public final String id;
        public final String title;
        public final String poster;
        public final String summary;
        public final String directStreamUrl;

        public MediaItem(String sourceId, String id, String title, String poster, String summary, String directStreamUrl) {
            this.sourceId = sourceId;
            this.id = id;
            this.title = title;
            this.poster = poster;
            this.summary = summary;
            this.directStreamUrl = directStreamUrl;
        }
    }

    public static final class StreamLink {
        public final String label;
        public final String url;
        public final boolean embedded;
        public final String episodeKey;
        public final String episodeName;
        public final String server;

        StreamLink(String label, String url) {
            this(label, url, false, "full", label, label);
        }

        StreamLink(String label, String url, boolean embedded, String episodeKey, String episodeName, String server) {
            this.label = label;
            this.url = url;
            this.embedded = embedded;
            this.episodeKey = episodeKey;
            this.episodeName = episodeName;
            this.server = server;
        }
    }

    public static final class DetailResult {
        public final String title;
        public final String poster;
        public final String summary;
        public final List<StreamLink> links;
        public final boolean episodic;

        public DetailResult(String title, String poster, String summary, List<StreamLink> links, boolean episodic) {
            this.title = title;
            this.poster = poster;
            this.summary = summary;
            this.links = links;
            this.episodic = episodic;
        }
    }

    private SourceConfig() {}

    public static String getSourcesUrl(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SOURCES_URL, "").trim();
    }

    public static void setSourcesUrl(Context ctx, String url) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_SOURCES_URL, url == null ? "" : url.trim()).apply();
    }

    static List<SkipRanges.Range> effectiveSkipRanges(Context ctx, String sourceId, String providerId, List<SkipRanges.Range> defaults) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String providerKey = "skip_provider_" + providerId;
        if (prefs.contains(providerKey)) return SkipRanges.parseText(prefs.getString(providerKey, ""));
        String key = KEY_SKIP_PREFIX + sourceId;
        if (prefs.contains(key)) {
            return SkipRanges.parseText(prefs.getString(key, ""));
        }
        return defaults;
    }

    public static void saveSkipRangesOverride(Context ctx, String providerId, String rawText) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString("skip_provider_" + providerId, rawText == null ? "" : rawText.trim()).apply();
    }

    public static List<Source> loadSources(Context ctx) {
        String remoteUrl = getSourcesUrl(ctx);
        if (remoteUrl.isEmpty()) {
            remoteUrl = "https://raw.githubusercontent.com/blamag999/cleanstream-tv/main/sources.json";
        }
        try {
            String remote = httpGet(remoteUrl);
            if (new JSONObject(remote).optJSONArray("sources") != null) return parseSourcesJson(remote);
        } catch (Exception ignored) {
            // The bundled configuration remains available offline.
        }
        return parseSourcesJson(readAsset(ctx, "sources.json"));
    }

    public static List<Source> parseSourcesJson(String text) {
        List<Source> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        try {
            JSONObject root = new JSONObject(text);
            JSONArray arr = root.optJSONArray("sources");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject s = arr.optJSONObject(i);
                if (s == null || !s.optBoolean("enabled", true)) continue;
                JSONObject adFilter = s.optJSONObject("adFilter");
                List<SkipRanges.Range> ranges = adFilter != null
                        ? SkipRanges.fromJson(adFilter.optJSONArray("skipRanges"), adFilter.optLong("skipIntroSeconds", 0L))
                        : new ArrayList<>();
                out.add(new Source(
                        s.optString("id", "src-" + i),
                        s.optString("name", "Source " + (i + 1)),
                        s.optString("type", "m3u"),
                        s.optString("url", ""),
                        s.optString("baseUrl", ""),
                        s.optString("catalogUrl", ""),
                        s.optString("searchUrl", ""),
                        s.optString("detailUrl", ""),
                        s.optString("catalogFallbackUrl", ""),
                        s.optString("searchFallbackUrl", ""),
                        s.optString("detailFallbackUrl", ""),
                        s.optJSONObject("fields"),
                        ranges,
                        s.optString("providerId", s.optString("id", "src-" + i)),
                        s.optString("providerName", s.optString("name", "Source " + (i + 1))),
                        s.optBoolean("series", false)
                ));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static List<MediaItem> fetchItems(Source source, int page) throws IOException {
        if ("m3u".equals(source.type)) {
            return parseM3u(httpGet(source.url), source.id);
        }
        if ("json_api".equals(source.type)) {
            String url = source.catalogUrl.replace("{page}", Integer.toString(page));
            try {
                List<MediaItem> items = parseJsonCatalog(source, httpGet(url), url);
                if (!items.isEmpty() || source.catalogFallbackUrl.isEmpty()) return items;
            } catch (IOException e) {
                if (source.catalogFallbackUrl.isEmpty()) throw e;
            }
            String fallback = source.catalogFallbackUrl.replace("{page}", Integer.toString(page));
            return parseJsonCatalog(source, httpGet(fallback), fallback);
        }
        return new ArrayList<>();
    }

    public static List<MediaItem> searchItems(Source source, String query) throws IOException {
        String url = source.searchUrl.replace("{query}", Uri.encode(query)).replace("{page}", "1");
        try {
            List<MediaItem> items = parseJsonCatalog(source, httpGet(url), url);
            if (!items.isEmpty() || source.searchFallbackUrl.isEmpty()) return items;
        } catch (IOException e) {
            if (source.searchFallbackUrl.isEmpty()) throw e;
        }
        String fallback = source.searchFallbackUrl.replace("{query}", Uri.encode(query)).replace("{page}", "1");
        return parseJsonCatalog(source, httpGet(fallback), fallback);
    }

    public static DetailResult fetchDetail(Source source, MediaItem item) throws IOException {
        if ("m3u".equals(source.type) || source.detailUrl.isEmpty()) {
            List<StreamLink> directLinks = new ArrayList<>();
            if (item.directStreamUrl != null && !item.directStreamUrl.isEmpty()) {
                directLinks.add(new StreamLink(item.title, item.directStreamUrl));
            }
            return new DetailResult(item.title, item.poster, item.summary, directLinks, source.series);
        }

        String primaryUrl = source.detailUrl.replace("{id}", item.id);
        DetailResult primaryResult = null;
        IOException primaryError = null;
        try {
            primaryResult = parseDetailResponse(source, item, httpGet(primaryUrl));
            if (!primaryResult.links.isEmpty() || source.detailFallbackUrl.isEmpty()) return primaryResult;
        } catch (IOException e) {
            primaryError = e;
            if (source.detailFallbackUrl.isEmpty()) throw e;
        }

        if (!source.detailFallbackUrl.isEmpty()) {
            String fallbackUrl = source.detailFallbackUrl.replace("{id}", item.id);
            try {
                DetailResult fallbackResult = parseDetailResponse(source, item, httpGet(fallbackUrl));
                if (!fallbackResult.links.isEmpty()) return fallbackResult;
                // Keep the primary response's metadata if the mirror also has no playable links.
                return primaryResult != null ? primaryResult : fallbackResult;
            } catch (IOException fallbackError) {
                if (primaryResult != null) return primaryResult;
                throw fallbackError;
            }
        }
        if (primaryError != null) throw primaryError;
        return primaryResult != null ? primaryResult
                : new DetailResult(item.title, item.poster, item.summary, new ArrayList<>(), source.series);
    }

    /** Parses one provider response. Fallback is deliberately confined to the same provider and item ID. */
    private static DetailResult parseDetailResponse(Source source, MediaItem item, String body) {
        List<StreamLink> links = new ArrayList<>();
        try {
            JSONObject json = new JSONObject(body);
            JSONObject f = source.fields;
            Object rootObj = f.has("detailRoot") ? getByPath(json, f.optString("detailRoot")) : json;
            JSONObject root = rootObj instanceof JSONObject ? (JSONObject) rootObj : json;

            String title = stringAt(root, f.optString("name", "name"), item.title);
            String poster = resolveUrl(stringAt(root, f.optString("poster", "poster"), item.poster), source.baseUrl);
            String summary = stripHtml(stringAt(root, f.optString("description", "description"), item.summary));

            String epField = f.optString("episodes", "episodes");
            Object epsObj = getByPath(json, epField);
            if (epsObj == null) epsObj = getByPath(root, epField);
            String epTitleKey = f.optString("episodeTitle", "name");
            String streamKey = f.optString("streamUrl", "link_m3u8");

            if (epsObj instanceof JSONArray) {
                JSONArray arr = (JSONArray) epsObj;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject entry = arr.optJSONObject(i);
                    if (entry == null) continue;
                    Object grouped = getByPath(entry, f.optString("episodeItems", "server_data"));
                    JSONArray serverData = grouped instanceof JSONArray ? (JSONArray) grouped : null;
                    if (serverData != null) {
                        String server = entry.optString("server_name", source.name);
                        for (int j = 0; j < serverData.length(); j++) {
                            JSONObject episode = serverData.optJSONObject(j);
                            if (episode == null) continue;
                            addEpisode(links, episode, stringAt(episode, epTitleKey, "Tập " + (j + 1)),
                                    server, streamKey, f.optString("embedUrl"));
                        }
                    } else {
                        addEpisode(links, entry, stringAt(entry, epTitleKey, "Tập " + (i + 1)),
                                "", streamKey, f.optString("embedUrl"));
                    }
                }
            } else {
                String direct = stringAt(root, streamKey, item.directStreamUrl);
                if (!direct.isEmpty()) links.add(new StreamLink(title, direct));
            }

            String mediaType = root.optString("type");
            JSONObject tmdb = root.optJSONObject("tmdb");
            boolean episodic = source.series || "series".equals(mediaType) || "tvshows".equals(mediaType)
                    || (tmdb != null && "tv".equals(tmdb.optString("type")))
                    || root.optInt("episode_total") > 1 || root.optInt("total_episodes") > 1;
            return new DetailResult(title, poster, summary, links, episodic);
        } catch (Exception ignored) {
            // A malformed or structurally incompatible response is treated as an unusable endpoint.
            return new DetailResult(item.title, item.poster, item.summary, links, source.series);
        }
    }

    static String episodeKey(String slug, String name) {
        String key = slug.trim().toLowerCase(java.util.Locale.ROOT);
        String episodeName = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").trim().toLowerCase(java.util.Locale.ROOT);
        Matcher numbered = EPISODE_NUMBER.matcher(episodeName);
        if (numbered.matches()) return numbered.group(1);
        numbered = EPISODE_NUMBER.matcher(key);
        return numbered.matches() ? numbered.group(1) : key;
    }

    static List<List<StreamLink>> groupEpisodes(List<StreamLink> links) {
        LinkedHashMap<String, List<StreamLink>> episodes = new LinkedHashMap<>();
        for (StreamLink link : links) {
            episodes.computeIfAbsent(link.episodeKey, key -> new ArrayList<>()).add(link);
        }
        List<List<StreamLink>> grouped = new ArrayList<>(episodes.values());
        if (episodes.keySet().stream().allMatch(key -> key.matches("[0-9]{1,8}"))) {
            grouped.sort(Comparator.comparingInt(group -> Integer.parseInt(group.get(0).episodeKey)));
        }
        return grouped;
    }

    private static void addEpisode(List<StreamLink> links, JSONObject episode, String name, String server,
                                   String streamKey, String embedKey) {
        String label = server.isEmpty() ? name : server + " · " + name;
        String key = episodeKey(stringAt(episode, "slug", name), name);
        String direct = stringAt(episode, streamKey, "");
        if (!direct.isEmpty()) {
            links.add(new StreamLink(label, direct, false, key, name, server));
            return;
        }
        String embed = stringAt(episode, embedKey, "");
        if ("https".equals(Uri.parse(embed).getScheme())) links.add(new StreamLink(label, embed, true, key, name, server));
    }

    private static List<MediaItem> parseM3u(String text, String sourceId) {
        List<MediaItem> out = new ArrayList<>();
        String title = null, poster = "", group = "";
        int idx = 0;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXTINF:")) {
                poster = "";
                group = "";
                Matcher m = M3U_ATTR.matcher(line);
                while (m.find()) {
                    String k = m.group(1).toLowerCase();
                    if ("tvg-logo".equals(k)) poster = m.group(2);
                    else if ("group-title".equals(k)) group = m.group(2);
                }
                int comma = line.lastIndexOf(',');
                title = comma >= 0 ? line.substring(comma + 1).trim() : "Stream " + (idx + 1);
            } else if (!line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                out.add(new MediaItem(sourceId, String.valueOf(idx++),
                        title != null && !title.isEmpty() ? title : "Stream " + idx,
                        poster, group, line));
                title = null;
            }
        }
        return out;
    }

    private static List<MediaItem> parseJsonCatalog(Source source, String body, String baseUrl) {
        List<MediaItem> out = new ArrayList<>();
        try {
            Object parsed = body.trim().startsWith("[") ? new JSONArray(body) : new JSONObject(body);
            JSONObject f = source.fields;
            Object listObj = f.has("items") && parsed instanceof JSONObject
                    ? getByPath((JSONObject) parsed, f.optString("items"))
                    : parsed;
            if (!(listObj instanceof JSONArray) && parsed instanceof JSONObject) {
                JSONObject response = (JSONObject) parsed;
                listObj = response.optJSONArray("items");
                if (!(listObj instanceof JSONArray)) {
                    JSONObject data = response.optJSONObject("data");
                    listObj = data == null ? null : data.optJSONArray("items");
                }
            }
            if (!(listObj instanceof JSONArray)) return out;
            JSONArray arr = (JSONArray) listObj;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                String id = stringAt(obj, f.optString("id", "id"), "");
                String title = stringAt(obj, f.optString("name", "name"), "");
                if (id.isEmpty() || title.isEmpty()) continue;
                String posterRaw = stringAt(obj, f.optString("poster", "poster"), "");
                if (posterRaw.isEmpty()) posterRaw = stringAt(obj, "poster_url_webp", stringAt(obj, "thumb_url", ""));
                String poster = resolveUrl(posterRaw, source.baseUrl.isEmpty() ? baseUrl : source.baseUrl);
                String summary = stripHtml(stringAt(obj, f.optString("description", "description"), ""));
                String direct = stringAt(obj, f.optString("streamUrl", "link_m3u8"), "");
                out.add(new MediaItem(source.id, id, title, poster, summary, direct));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static Object getByPath(JSONObject obj, String path) {
        if (obj == null || path == null || path.isEmpty()) return null;
        Object cur = obj;
        for (String part : path.split("\\.")) {
            if (!(cur instanceof JSONObject)) return null;
            cur = ((JSONObject) cur).opt(part);
            if (cur == null || cur == JSONObject.NULL) return null;
        }
        return cur;
    }

    private static String stringAt(JSONObject obj, String path, String fallback) {
        Object val = getByPath(obj, path);
        if (val == null) return fallback != null ? fallback : "";
        String s = String.valueOf(val).trim();
        return s.isEmpty() ? (fallback != null ? fallback : "") : s;
    }

    private static String resolveUrl(String raw, String base) {
        if (raw == null || raw.isEmpty()) return "";
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw;
        try {
            return URI.create(base).resolve(raw).toString();
        } catch (Exception e) {
            return raw;
        }
    }

    private static String stripHtml(String s) {
        return s == null ? "" : s.replaceAll("<[^>]+>", "").trim();
    }

    public static String httpGet(String urlStr) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(10_000);
        conn.setReadTimeout(15_000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
        conn.setRequestProperty("Accept", "application/json, text/plain, */*");
        try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } finally {
            conn.disconnect();
        }
    }

    private static String readAsset(Context ctx, String name) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(ctx.getAssets().open(name), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        } catch (IOException e) {
            return "";
        }
    }
}
