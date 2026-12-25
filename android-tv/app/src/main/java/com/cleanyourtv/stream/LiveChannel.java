package com.cleanyourtv.stream;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Normalized channel metadata and ordered, direct playback candidates. */
public final class LiveChannel {
    public final String id;
    public final String title;
    public final String group;
    public final String logo;
    public final String tvgId;
    public final String sourceId;
    public final List<Candidate> candidates;

    public LiveChannel(String id, String title, String group, String logo, String tvgId,
                       String sourceId, List<Candidate> candidates) {
        this.id = safe(id);
        this.title = safe(title);
        this.group = safe(group);
        this.logo = safe(logo);
        this.tvgId = safe(tvgId);
        this.sourceId = safe(sourceId);
        this.candidates = Collections.unmodifiableList(new ArrayList<>(candidates == null
                ? Collections.emptyList() : candidates));
    }

    private static String safe(String value) { return value == null ? "" : value.trim(); }

    public static final class Candidate {
        public final String url;
        public final Map<String, String> headers;

        public Candidate(String url, Map<String, String> headers) {
            this.url = safe(url);
            this.headers = Collections.unmodifiableMap(new LinkedHashMap<>(headers == null
                    ? Collections.emptyMap() : headers));
        }
    }
}
