package com.cleanyourtv.stream;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses public playlist formats into the Live TV model. Private URLs should be imported locally. */
public final class LiveTvParser {
    private static final Pattern ATTRIBUTE = Pattern.compile("([a-zA-Z0-9_-]+)=\\x22([^\\x22]*)\\x22");

    private LiveTvParser() {}

    public static List<LiveChannel> parseM3u(String text, String sourceId) {
        List<LiveChannel> result = new ArrayList<>();
        if (text == null || text.isEmpty()) return result;
        String title = "", logo = "", group = "", tvgId = "";
        Map<String, String> headers = new LinkedHashMap<>();
        int index = 0;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.startsWith("#EXTINF:")) {
                title = afterLastComma(line);
                logo = ""; group = ""; tvgId = "";
                Matcher matcher = ATTRIBUTE.matcher(line);
                while (matcher.find()) {
                    String key = matcher.group(1).toLowerCase(Locale.ROOT);
                    if ("tvg-logo".equals(key)) logo = matcher.group(2);
                    else if ("group-title".equals(key)) group = matcher.group(2);
                    else if ("tvg-id".equals(key)) tvgId = matcher.group(2);
                }
                headers = new LinkedHashMap<>();
            } else if (line.startsWith("#EXTVLCOPT:http-user-agent=")) {
                headers.put("User-Agent", line.substring(line.indexOf('=') + 1).trim());
            } else if (line.startsWith("#EXTVLCOPT:http-referrer=")
                    || line.startsWith("#EXTVLCOPT:http-referer=")) {
                headers.put("Referer", line.substring(line.indexOf('=') + 1).trim());
            } else if (line.startsWith("#EXTGRP:")) {
                group = line.substring(8).trim();
            } else if (!line.isEmpty() && !line.startsWith("#")
                    && (line.startsWith("https://") || line.startsWith("http://"))) {
                List<LiveChannel.Candidate> candidates = new ArrayList<>();
                candidates.add(new LiveChannel.Candidate(line, headers));
                String id = !tvgId.isEmpty() ? tvgId : stableId(title, line, index);
                result.add(new LiveChannel(id, title.isEmpty() ? "Kênh " + (index + 1) : title,
                        group, logo, tvgId, sourceId, candidates));
                index++;
                title = ""; logo = ""; group = ""; tvgId = "";
                headers = new LinkedHashMap<>();
            }
        }
        return result;
    }

    public static List<LiveChannel> parseNetTvJson(String json, String sourceId) {
        List<LiveChannel> result = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return result;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray channels = root.optJSONArray("channels");
            if (channels == null) return result;
            for (int i = 0; i < channels.length(); i++) {
                JSONObject item = channels.optJSONObject(i);
                if (item == null) continue;
                String title = item.optString("title", "").trim();
                if (title.isEmpty()) continue;
                String tvgId = item.optString("tvgId", "").trim();
                String id = item.optString("id", tvgId.isEmpty() ? title : tvgId).trim();
                String group = extractGroup(item);
                String logo = item.optString("thumbnail", "").trim();
                JSONArray urls = item.optJSONArray("urls");
                List<LiveChannel.Candidate> candidates = new ArrayList<>();
                if (urls != null) {
                    for (int j = 0; j < urls.length(); j++) {
                        JSONObject entry = urls.optJSONObject(j);
                        if (!isDirectCandidate(entry)) continue;
                        String url = entry.optString("url", "").trim();
                        if (isHttpUrl(url) && !containsCredentialMaterial(entry, url)) {
                            candidates.add(new LiveChannel.Candidate(url, new LinkedHashMap<>()));
                        }
                    }
                }
                result.add(new LiveChannel(id, title, group, logo, tvgId, sourceId, candidates));
            }
        } catch (Exception ignored) {
            // Invalid input is rejected as an empty list; callers retain their previous data.
        }
        return result;
    }

    public static String normalizeTvgId(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").trim().toLowerCase(Locale.ROOT);
    }

    private static String extractGroup(JSONObject item) {
        Object raw = item.opt("group");
        if (raw instanceof JSONArray) {
            JSONArray arr = (JSONArray) raw;
            for (int i = 0; i < arr.length(); i++) {
                String value = arr.optString(i, "").trim();
                if (!value.isEmpty()) return value;
            }
            return "";
        }
        return item.optString("group", "").trim();
    }

    private static boolean isDirectCandidate(JSONObject entry) {
        if (entry == null) return false;
        String type = entry.optString("type", "").trim();
        if (!type.isEmpty()) return "direct".equalsIgnoreCase(type);
        String provider = entry.optString("provider", "").trim();
        return provider.isEmpty() || "direct".equalsIgnoreCase(provider);
    }

    private static boolean containsCredentialMaterial(JSONObject entry, String url) {
        String[] blocked = {"key", "keys", "license", "licenseUrl", "drm", "clearkey", "widevine",
                "token", "authorization", "cookie", "headers", "httpConfig"};
        for (String field : blocked) {
            if (entry.has(field) && !entry.isNull(field)) return true;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains("keys=") || lower.contains("clearkey")
                || lower.contains("shaka.html") || lower.contains("token=");
    }

    private static boolean isHttpUrl(String url) {
        return url.startsWith("https://") || url.startsWith("http://");
    }

    private static String afterLastComma(String line) {
        int comma = line.lastIndexOf(',');
        return comma < 0 ? "" : line.substring(comma + 1).trim();
    }

    private static String stableId(String title, String url, int index) {
        String seed = (title + "|" + url).toLowerCase(Locale.ROOT);
        return "ch-" + Integer.toHexString(seed.hashCode()) + "-" + index;
    }
}
