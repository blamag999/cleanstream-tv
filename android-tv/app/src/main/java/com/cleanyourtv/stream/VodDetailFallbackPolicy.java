package com.cleanyourtv.stream;

import java.io.IOException;
import java.util.List;

/**
 * Pure-Java provider-local detail fallback policy.
 * Tries the configured same-provider mirror only when the primary endpoint errors
 * or returns no playable links, preserving primary metadata when the mirror cannot do better.
 */
final class VodDetailFallbackPolicy {

    interface Endpoint<T> {
        T fetch() throws IOException;
    }

    interface LinkExtractor<T> {
        List<?> linksOf(T result);
    }

    private VodDetailFallbackPolicy() {}

    static <T> T resolve(boolean hasFallback,
                         Endpoint<T> primary,
                         Endpoint<T> fallback,
                         LinkExtractor<T> linkExtractor) throws IOException {
        T primaryResult = null;
        IOException primaryError = null;
        try {
            primaryResult = primary.fetch();
            if (hasLinks(primaryResult, linkExtractor) || !hasFallback || fallback == null) {
                return primaryResult;
            }
        } catch (IOException e) {
            primaryError = e;
            if (!hasFallback || fallback == null) throw e;
        }

        try {
            T fallbackResult = fallback.fetch();
            if (hasLinks(fallbackResult, linkExtractor)) return fallbackResult;
            return primaryResult != null ? primaryResult : fallbackResult;
        } catch (IOException fallbackError) {
            if (primaryResult != null) return primaryResult;
            throw fallbackError != null ? fallbackError : primaryError;
        }
    }

    private static <T> boolean hasLinks(T result, LinkExtractor<T> linkExtractor) {
        if (result == null) return false;
        List<?> links = linkExtractor.linksOf(result);
        return links != null && !links.isEmpty();
    }
}
