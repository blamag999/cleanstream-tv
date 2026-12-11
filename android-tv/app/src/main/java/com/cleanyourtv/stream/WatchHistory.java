package com.cleanyourtv.stream;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class WatchHistory {
    private static final String PREFS = "watch_history";

    private WatchHistory() {}

    static final class Entry {
        final SourceConfig.MediaItem item;
        final String episode;
        final long position;
        final long updatedAt;

        Entry(SourceConfig.MediaItem item, String episode, long position, long updatedAt) {
            this.item = item;
            this.episode = episode;
            this.position = position;
            this.updatedAt = updatedAt;
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(SourceConfig.MediaItem item) {
        return item.sourceId.length() + ":" + item.sourceId + item.id;
    }

    static Entry find(Context context, SourceConfig.MediaItem item) {
        return decode(prefs(context).getString(key(item), null));
    }

    static List<Entry> list(Context context) {
        List<Entry> entries = new ArrayList<>();
        for (Object stored : prefs(context).getAll().values()) {
            Entry entry = decode(stored);
            if (entry != null) entries.add(entry);
        }
        entries.sort(Comparator.comparingLong((Entry entry) -> entry.updatedAt).reversed());
        return entries;
    }

    static void save(Context context, SourceConfig.MediaItem item, String episode, long position) {
        try {
            JSONObject json = new JSONObject();
            json.put("source", item.sourceId);
            json.put("id", item.id);
            json.put("title", item.title);
            json.put("poster", item.poster);
            json.put("episode", episode);
            json.put("position", position);
            json.put("updatedAt", System.currentTimeMillis());
            prefs(context).edit().putString(key(item), json.toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException("Could not serialize playback progress", e);
        }
    }

    static void complete(Context context, SourceConfig.MediaItem item, String episode) {
        Entry entry = find(context, item);
        if (entry != null && episode.equals(entry.episode)) {
            prefs(context).edit().remove(key(item)).apply();
        }
    }

    private static Entry decode(Object value) {
        if (!(value instanceof String)) return null;
        try {
            JSONObject json = new JSONObject((String) value);
            SourceConfig.MediaItem item = new SourceConfig.MediaItem(
                    json.getString("source"), json.getString("id"), json.getString("title"),
                    json.optString("poster"), "", "");
            return new Entry(item, json.getString("episode"),
                    json.getLong("position"), json.getLong("updatedAt"));
        } catch (JSONException ignored) {
            return null;
        }
    }
}
