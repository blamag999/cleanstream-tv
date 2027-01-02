package com.cleanyourtv.stream;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Pure-Java sizing and cache-key rules for ImageLoader (unit-testable without Android). */
final class ImageCachePolicy {
    static final int POSTER_MAX_WIDTH = 280;
    static final int POSTER_MAX_HEIGHT = 380;
    static final int LIVE_MAX_WIDTH = 320;
    static final int LIVE_MAX_HEIGHT = 200;
    static final int MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024;
    static final int MAX_DISK_CACHE_FILES = 240;
    static final long MAX_DISK_CACHE_BYTES = 32L * 1024L * 1024L;

    private static final int MIN_MEMORY_CACHE_KB = 16 * 1024;
    private static final int MAX_MEMORY_CACHE_KB = 32 * 1024;

    private ImageCachePolicy() {}

    static int calculateInSampleSize(int rawWidth, int rawHeight, int reqWidth, int reqHeight) {
        if (rawWidth <= 0 || rawHeight <= 0 || reqWidth <= 0 || reqHeight <= 0) {
            return 1;
        }
        int inSampleSize = 1;
        if (rawHeight > reqHeight || rawWidth > reqWidth) {
            int halfHeight = rawHeight / 2;
            int halfWidth = rawWidth / 2;
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        return inSampleSize;
    }

    static int memoryCacheSizeKb(long maxHeapBytes) {
        long sixthKb = Math.max(0L, maxHeapBytes) / 1024L / 6L;
        if (sixthKb < MIN_MEMORY_CACHE_KB) return MIN_MEMORY_CACHE_KB;
        if (sixthKb > MAX_MEMORY_CACHE_KB) return MAX_MEMORY_CACHE_KB;
        return (int) sixthKb;
    }

    static String cacheFileName(String url) {
        String value = url == null ? "" : url;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2 + 4);
            for (byte b : hash) {
                int v = b & 0xFF;
                if (v < 0x10) hex.append('0');
                hex.append(Integer.toHexString(v));
            }
            hex.append(".img");
            return hex.toString();
        } catch (NoSuchAlgorithmException ignored) {
            return Integer.toHexString(value.hashCode()) + ".img";
        }
    }

    static String memoryKey(String url, boolean live) {
        return (live ? "L|" : "P|") + (url == null ? "" : url);
    }
}
