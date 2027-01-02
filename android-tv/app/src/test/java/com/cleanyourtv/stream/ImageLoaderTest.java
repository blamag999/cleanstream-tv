package com.cleanyourtv.stream;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class ImageLoaderTest {

    @Test
    public void calculateInSampleSizeHandlesInvalidAndSmallImages() {
        assertEquals(1, ImageCachePolicy.calculateInSampleSize(0, 300, 280, 380));
        assertEquals(1, ImageCachePolicy.calculateInSampleSize(300, -1, 280, 380));
        assertEquals(1, ImageCachePolicy.calculateInSampleSize(300, 400, 0, 380));
        assertEquals(1, ImageCachePolicy.calculateInSampleSize(300, 400, 280, 0));
        assertEquals(1, ImageCachePolicy.calculateInSampleSize(240, 360,
                ImageCachePolicy.POSTER_MAX_WIDTH, ImageCachePolicy.POSTER_MAX_HEIGHT));
    }

    @Test
    public void calculateInSampleSizeDownsamplesLargePostersAndLiveLogos() {
        // 1000x1500 -> half is 500x750 (>= 280x380), quarter is 250x375 (< 280x380) => sample 2
        assertEquals(2, ImageCachePolicy.calculateInSampleSize(1000, 1500,
                ImageCachePolicy.POSTER_MAX_WIDTH, ImageCachePolicy.POSTER_MAX_HEIGHT));
        // 2000x3000 -> sample 2 gives 500x750 (>= 280x380), sample 4 gives 250x375 => sample 4
        assertEquals(4, ImageCachePolicy.calculateInSampleSize(2000, 3000,
                ImageCachePolicy.POSTER_MAX_WIDTH, ImageCachePolicy.POSTER_MAX_HEIGHT));
        // Wide live logo 1280x800 -> half 640x400, quarter 320x200 (>= 320x200) => sample 4
        assertEquals(4, ImageCachePolicy.calculateInSampleSize(1280, 800,
                ImageCachePolicy.LIVE_MAX_WIDTH, ImageCachePolicy.LIVE_MAX_HEIGHT));
    }

    @Test
    public void memoryCacheSizeKbClampsToSafeBounds() {
        long mb = 1024L * 1024L;
        assertEquals(16 * 1024, ImageCachePolicy.memoryCacheSizeKb(0L));
        assertEquals(16 * 1024, ImageCachePolicy.memoryCacheSizeKb(64L * mb));
        assertEquals(24 * 1024, ImageCachePolicy.memoryCacheSizeKb(144L * mb));
        assertEquals(32 * 1024, ImageCachePolicy.memoryCacheSizeKb(512L * mb));
    }

    @Test
    public void cacheFileNameIsDeterministicSafeAndUnique() {
        String urlA = "https://phimimg.com/upload/vod/2026-01/poster-a.jpg";
        String urlB = "https://phimimg.com/upload/vod/2026-01/poster-b.jpg";
        String fileA1 = ImageCachePolicy.cacheFileName(urlA);
        String fileA2 = ImageCachePolicy.cacheFileName(urlA);
        String fileB = ImageCachePolicy.cacheFileName(urlB);

        assertEquals(fileA1, fileA2);
        assertNotEquals(fileA1, fileB);
        assertTrue(fileA1.endsWith(".img"));
        assertTrue(fileA1.matches("[0-9a-f]{64}\\.img"));
    }

    @Test
    public void memoryKeyDistinguishesLiveAndMovieEntries() {
        String url = "https://example.com/image.png";
        String posterKey = ImageCachePolicy.memoryKey(url, false);
        String liveKey = ImageCachePolicy.memoryKey(url, true);
        assertNotEquals(posterKey, liveKey);
        assertTrue(posterKey.endsWith(url));
        assertTrue(liveKey.endsWith(url));
    }
}
