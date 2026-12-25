package com.cleanyourtv.stream;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Pure-Java bounded failover policy for same-episode VOD stream selection.
 * Each normalized direct URL is attempted at most once per episode cycle.
 * Embedded/WebView candidates are never auto-selected.
 */
final class VodFailoverPolicy<T> {

    enum Status {
        SELECTED,
        EXHAUSTED
    }

    static final class Decision<T> {
        final Status status;
        final T candidate;

        private Decision(Status status, T candidate) {
            this.status = status;
            this.candidate = candidate;
        }

        static <T> Decision<T> selected(T candidate) {
            return new Decision<>(Status.SELECTED, candidate);
        }

        static <T> Decision<T> exhausted() {
            return new Decision<>(Status.EXHAUSTED, null);
        }

        boolean hasCandidate() {
            return status == Status.SELECTED && candidate != null;
        }
    }

    private final Function<T, String> urlExtractor;
    private final Predicate<T> embeddedCheck;
    private final Set<String> attemptedUrls = new HashSet<>();

    VodFailoverPolicy(Function<T, String> urlExtractor, Predicate<T> embeddedCheck) {
        this.urlExtractor = urlExtractor;
        this.embeddedCheck = embeddedCheck;
    }

    void reset() {
        attemptedUrls.clear();
    }

    void markAttempted(T link) {
        if (link == null) return;
        markAttemptedUrl(urlExtractor.apply(link));
    }

    void markAttemptedUrl(String url) {
        String normalized = normalizeUrl(url);
        if (!normalized.isEmpty()) attemptedUrls.add(normalized);
    }

    void unmarkAttempted(T link) {
        if (link == null) return;
        String normalized = normalizeUrl(urlExtractor.apply(link));
        if (!normalized.isEmpty()) attemptedUrls.remove(normalized);
    }

    boolean isAttempted(String url) {
        String normalized = normalizeUrl(url);
        return !normalized.isEmpty() && attemptedUrls.contains(normalized);
    }

    /**
     * Records the current link as attempted and selects the next untried direct candidate
     * in order within the same episode. Never selects embedded, null, empty, or duplicate URLs.
     */
    Decision<T> failAndSelectNext(List<T> available, T currentLink) {
        markAttempted(currentLink);
        if (available == null || available.isEmpty()) return Decision.exhausted();

        int size = available.size();
        int currentIndex = currentLink == null ? -1 : available.indexOf(currentLink);
        int start = currentIndex < 0 ? 0 : (currentIndex + 1) % size;
        int steps = currentIndex < 0 ? size : size - 1;

        for (int step = 0; step < steps; step++) {
            T candidate = available.get((start + step) % size);
            if (!isEligibleDirectCandidate(candidate)) continue;
            String normalized = normalizeUrl(urlExtractor.apply(candidate));
            if (attemptedUrls.contains(normalized)) continue;
            attemptedUrls.add(normalized);
            return Decision.selected(candidate);
        }
        return Decision.exhausted();
    }

    boolean isEligibleDirectCandidate(T candidate) {
        return candidate != null
                && !embeddedCheck.test(candidate)
                && !normalizeUrl(urlExtractor.apply(candidate)).isEmpty();
    }

    static String normalizeUrl(String url) {
        return url == null ? "" : url.trim();
    }
}
