package com.cleanyourtv.stream;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** In-process cache of M3U channels shared by the catalog and player activities. */
public final class LiveChannelStore {
    private static final ConcurrentHashMap<String, List<SourceConfig.MediaItem>> CHANNELS =
            new ConcurrentHashMap<>();

    private LiveChannelStore() {}

    public static void put(String sourceId, List<SourceConfig.MediaItem> channels) {
        if (sourceId == null || sourceId.isEmpty() || channels == null) return;
        CHANNELS.put(sourceId, Collections.unmodifiableList(new ArrayList<>(channels)));
    }

    public static List<SourceConfig.MediaItem> get(String sourceId) {
        List<SourceConfig.MediaItem> channels = CHANNELS.get(sourceId);
        return channels == null ? Collections.emptyList() : new ArrayList<>(channels);
    }
}
