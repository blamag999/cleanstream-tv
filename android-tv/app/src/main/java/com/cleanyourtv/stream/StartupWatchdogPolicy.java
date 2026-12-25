package com.cleanyourtv.stream;

/**
 * Pure-Java state machine for bounded playback startup watchdog and completion guards.
 * Ensures at most one active timeout generation exists at a time and prevents live or
 * unknown-duration streams from being marked as completed VOD episodes.
 */
final class StartupWatchdogPolicy {

    static final long DEFAULT_TIMEOUT_MS = 15_000L;

    private int generation;
    private boolean active;

    boolean isActive() {
        return active;
    }

    int currentGeneration() {
        return generation;
    }

    static boolean shouldArm(boolean started, boolean hasCurrentLink,
                             boolean playbackReady, boolean completed, boolean playWhenReady) {
        return started && hasCurrentLink && !playbackReady && !completed && playWhenReady;
    }

    /** Arms a new watchdog generation, invalidating any previously scheduled callback. */
    int arm() {
        generation++;
        active = true;
        return generation;
    }

    /** Cancels any active watchdog generation. */
    void cancel() {
        generation++;
        active = false;
    }

    /**
     * Validates that a scheduled timeout callback belongs to the latest generation and that
     * playback is still intending to start without having reached STATE_READY.
     */
    boolean consumeTimeout(int token, boolean started, boolean hasCurrentLink,
                           boolean playbackReady, boolean completed, boolean playWhenReady) {
        if (!active || token != generation) return false;
        active = false;
        return shouldArm(started, hasCurrentLink, playbackReady, completed, playWhenReady);
    }

    /**
     * Episode completion applies only to VOD items that reached READY with a known fixed duration.
     * Live streams and streams without a valid duration must never be marked completed.
     */
    static boolean canCompleteEpisode(boolean trackHistory, boolean playbackReady, boolean hasFixedDuration) {
        return trackHistory && playbackReady && hasFixedDuration;
    }
}
