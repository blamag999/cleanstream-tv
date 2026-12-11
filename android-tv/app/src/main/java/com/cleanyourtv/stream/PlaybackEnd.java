package com.cleanyourtv.stream;

final class PlaybackEnd {
    private static final long CREDITS_WINDOW_MS = 120_000L;

    private PlaybackEnd() {}

    static boolean reachedEnd(long position, long duration) {
        return duration > 0 && position >= duration;
    }

    static boolean withinCredits(long position, long duration) {
        if (duration <= 0 || position <= 0 || position >= duration) return false;
        long remaining = duration - position;
        return remaining <= CREDITS_WINDOW_MS && remaining <= duration / 20;
    }
}
