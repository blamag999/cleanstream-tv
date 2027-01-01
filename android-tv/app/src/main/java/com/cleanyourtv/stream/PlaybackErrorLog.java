package com.cleanyourtv.stream;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Small, bounded local playback diagnostic log. Stream URLs and credentials are never stored. */
public final class PlaybackErrorLog {
    private static final String PREFS = "playback_diagnostics";
    private static final String KEY_ENTRIES = "entries";
    private static final int MAX_ENTRIES = 200;

    private PlaybackErrorLog() {}

    public static synchronized void add(Context context, String code, String channel,
            String detail, int retry, String result) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray oldEntries;
        try {
            oldEntries = new JSONArray(prefs.getString(KEY_ENTRIES, "[]"));
        } catch (JSONException ignored) {
            oldEntries = new JSONArray();
        }
        JSONArray entries = new JSONArray();
        JSONObject entry = new JSONObject();
        try {
            entry.put("time", System.currentTimeMillis());
            try {
                android.content.pm.PackageInfo app = context.getPackageManager()
                        .getPackageInfo(context.getPackageName(), 0);
                entry.put("versionName", app.versionName == null ? "" : app.versionName);
                entry.put("versionCode", android.os.Build.VERSION.SDK_INT >= 28
                        ? app.getLongVersionCode() : app.versionCode);
            } catch (Exception ignored) {
                entry.put("versionName", "unknown");
                entry.put("versionCode", -1);
            }
            entry.put("code", safe(code, 12));
            entry.put("channel", safe(channel, 100));
            entry.put("detail", safe(detail, 240));
            entry.put("retry", retry);
            entry.put("result", safe(result, 80));
            entries.put(entry);
            int start = Math.max(0, oldEntries.length() - (MAX_ENTRIES - 1));
            for (int i = start; i < oldEntries.length(); i++) {
                JSONObject previous = oldEntries.optJSONObject(i);
                if (previous != null) entries.put(previous);
            }
            prefs.edit().putString(KEY_ENTRIES, entries.toString()).apply();
        } catch (JSONException ignored) {
            // Diagnostic logging must never interrupt playback.
        }
    }

    public static synchronized List<String> formattedEntries(Context context) {
        JSONArray entries;
        try {
            entries = new JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_ENTRIES, "[]"));
        } catch (JSONException ignored) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        SimpleDateFormat format = new SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault());
        for (int i = 0; i < entries.length(); i++) {
            JSONObject item = entries.optJSONObject(i);
            if (item == null) continue;
            String time = format.format(new Date(item.optLong("time")));
            String version = item.optString("versionName", "—");
            long versionCode = item.optLong("versionCode", -1L);
            result.add(time + "  [v" + version + " / " + versionCode + "] ["
                    + item.optString("code", "P000") + "] "
                    + item.optString("channel", "Không rõ kênh")
                    + "\n" + item.optString("result", "")
                    + (item.optString("detail").isEmpty() ? "" : "\n" + item.optString("detail")));
        }
        return result;
    }

    public static synchronized void clear(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ENTRIES).apply();
    }

    private static String safe(String value, int maxLength) {
        if (value == null) return "";
        String cleaned = value.replaceAll("[\\r\\n\\t]+", " ").trim();
        return cleaned.length() > maxLength ? cleaned.substring(0, maxLength) : cleaned;
    }
}
