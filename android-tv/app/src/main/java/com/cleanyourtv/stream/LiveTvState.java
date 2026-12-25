package com.cleanyourtv.stream;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Device-local Live TV state. Stores channel IDs only, never playlist URLs or headers. */
public final class LiveTvState {
    private static final String PREFS = "live_tv_state";
    private static final String FAVORITES = "favorite_ids";
    private static final String RECENTS = "recent_ids";
    private static final String LAST = "last_channel_id";
    private static final int RECENT_LIMIT = 20;

    private LiveTvState() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isFavorite(Context context, String id) {
        return readIds(prefs(context).getString(FAVORITES, "[]")).contains(id);
    }

    public static void toggleFavorite(Context context, String id) {
        Set<String> ids = readIds(prefs(context).getString(FAVORITES, "[]"));
        if (!ids.add(id)) ids.remove(id);
        prefs(context).edit().putString(FAVORITES, toJson(ids)).apply();
    }

    public static List<String> getFavoriteIds(Context context) {
        return new ArrayList<>(readIds(prefs(context).getString(FAVORITES, "[]")));
    }

    public static List<String> getRecentIds(Context context) {
        return new ArrayList<>(readIds(prefs(context).getString(RECENTS, "[]")));
    }

    public static String getLastChannelId(Context context) {
        return prefs(context).getString(LAST, "");
    }

    public static void recordChannel(Context context, String id) {
        if (id == null || id.trim().isEmpty()) return;
        SharedPreferences p = prefs(context);
        Set<String> recent = readIds(p.getString(RECENTS, "[]"));
        recent.remove(id);
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        ordered.add(id);
        ordered.addAll(recent);
        while (ordered.size() > RECENT_LIMIT) {
            String last = null;
            for (String value : ordered) last = value;
            if (last != null) ordered.remove(last);
        }
        p.edit().putString(RECENTS, toJson(ordered)).putString(LAST, id).apply();
    }

    private static Set<String> readIds(String json) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                String value = array.optString(i, "");
                if (!value.isEmpty()) ids.add(value);
            }
        } catch (Exception ignored) { }
        return ids;
    }

    private static String toJson(Iterable<String> ids) {
        JSONArray array = new JSONArray();
        for (String id : ids) array.put(id);
        return array.toString();
    }
}
