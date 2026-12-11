package com.cleanyourtv.stream;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Per-source ad-skip timestamp ranges (e.g. "00:00-00:15, 15:00-15:30").
 * Shared schema with stremio-addon/src/hls-filter.js.
 */
public final class SkipRanges {

    public static final class Range {
        public final long fromMs;
        public final long toMs;

        public Range(long fromMs, long toMs) {
            this.fromMs = fromMs;
            this.toMs = toMs;
        }
    }

    private SkipRanges() {}

    public static long parseTimestampMs(Object raw) {
        if (raw == null) return 0L;
        if (raw instanceof Number) {
            double sec = ((Number) raw).doubleValue();
            return sec > 0 ? Math.round(sec * 1000.0) : 0L;
        }
        String s = String.valueOf(raw).trim();
        if (s.isEmpty()) return 0L;
        try {
            if (!s.contains(":")) {
                double sec = Double.parseDouble(s);
                return sec > 0 ? Math.round(sec * 1000.0) : 0L;
            }
            String[] parts = s.split(":");
            if (parts.length == 2) {
                double sec = Double.parseDouble(parts[0]) * 60.0 + Double.parseDouble(parts[1]);
                return sec > 0 ? Math.round(sec * 1000.0) : 0L;
            }
            if (parts.length == 3) {
                double sec = Double.parseDouble(parts[0]) * 3600.0
                        + Double.parseDouble(parts[1]) * 60.0
                        + Double.parseDouble(parts[2]);
                return sec > 0 ? Math.round(sec * 1000.0) : 0L;
            }
        } catch (NumberFormatException ignored) {
        }
        return 0L;
    }

    static long parseClockFields(String hours, String minutes, String seconds) {
        if (hours.isEmpty() && minutes.isEmpty() && seconds.isEmpty()) return -1L;
        int h = clockField(hours, 99);
        int m = clockField(minutes, 59);
        int s = clockField(seconds, 59);
        if (h < 0 || m < 0 || s < 0) return -1L;
        return ((h * 60L + m) * 60L + s) * 1000L;
    }

    private static int clockField(String text, int max) {
        if (text.isEmpty()) return 0;
        if (!text.matches("[0-9]{1,2}")) return -1;
        int value = Integer.parseInt(text);
        return value <= max ? value : -1;
    }

    public static List<Range> fromJson(JSONArray array, long skipIntroSeconds) {
        List<Range> out = new ArrayList<>();
        if (skipIntroSeconds > 0) {
            out.add(new Range(0L, skipIntroSeconds * 1000L));
        }
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                long from = parseTimestampMs(obj.opt("from"));
                long to = parseTimestampMs(obj.opt("to"));
                if (to > from) out.add(new Range(from, to));
            }
        }
        return out;
    }

    public static List<Range> parseText(String text) {
        List<Range> out = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return out;
        for (String chunk : text.split(",")) {
            String[] pair = chunk.trim().split("-");
            if (pair.length != 2) continue;
            long from = parseTimestampMs(pair[0]);
            long to = parseTimestampMs(pair[1]);
            if (to > from) out.add(new Range(from, to));
        }
        return out;
    }

    public static String formatText(List<Range> ranges) {
        if (ranges == null || ranges.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ranges.size(); i++) {
            if (i > 0) sb.append(", ");
            Range r = ranges.get(i);
            sb.append(formatClock(r.fromMs)).append("-").append(formatClock(r.toMs));
        }
        return sb.toString();
    }

    public static String formatClock(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0) return String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%02d:%02d", m, s);
    }

    /** Returns the target seek position (ms) if currentPositionMs is inside a skip range, else -1. */
    public static long findSkipTargetMs(List<Range> ranges, long positionMs) {
        if (ranges == null) return -1L;
        for (Range r : ranges) {
            if (positionMs >= r.fromMs && positionMs < r.toMs - 400L) {
                return r.toMs;
            }
        }
        return -1L;
    }
}
