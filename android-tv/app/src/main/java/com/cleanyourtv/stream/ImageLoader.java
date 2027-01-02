package com.cleanyourtv.stream;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight poster loader with downsampled bitmaps, memory/disk LRU caches,
 * LIFO scheduling, and in-flight deduplication so posters stay visible when scrolling.
 */
final class ImageLoader {
    private static final int MAX_REDIRECTS = 5;
    private static final int DISK_PRUNE_INTERVAL = 25;
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android TV) CleanStreamTV";
    private static final String ACCEPT_HEADER = "image/*,*/*;q=0.8";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ThreadPoolExecutor IO = createExecutor();
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(
            ImageCachePolicy.memoryCacheSizeKb(Runtime.getRuntime().maxMemory())) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };

    private static final Object IN_FLIGHT_LOCK = new Object();
    private static final Map<String, List<PendingTarget>> IN_FLIGHT = new HashMap<>();
    private static final AtomicInteger DISK_WRITE_COUNT = new AtomicInteger();

    private ImageLoader() {}

    private static ThreadPoolExecutor createExecutor() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                4,
                4,
                30L,
                TimeUnit.SECONDS,
                new LifoDeque<>()
        );
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    static void load(ImageView target, String url) {
        load(target, url, false);
    }

    static void load(ImageView target, String url, boolean live) {
        if (target == null) return;
        String key = url == null ? "" : url.trim();
        target.animate().cancel();
        target.setAlpha(1f);

        ImageView.ScaleType targetScale = live
                ? ImageView.ScaleType.FIT_CENTER
                : ImageView.ScaleType.CENTER_CROP;
        int placeholder = live
                ? R.drawable.ic_channel_placeholder
                : R.drawable.ic_poster_placeholder;

        if (key.isEmpty()) {
            target.setTag(new TagState("", "", live));
            showPlaceholder(target, placeholder);
            return;
        }

        String memKey = ImageCachePolicy.memoryKey(key, live);
        Bitmap cached = CACHE.get(memKey);
        if (cached != null && !cached.isRecycled()) {
            target.setTag(new TagState(key, key, live));
            target.setScaleType(targetScale);
            target.setAlpha(1f);
            target.setImageBitmap(cached);
            return;
        }

        TagState prev = readTag(target);
        if (prev != null && key.equals(prev.loadedUrl) && prev.live == live) {
            Bitmap existing = drawableBitmap(target.getDrawable());
            if (existing != null && !existing.isRecycled()) {
                CACHE.put(memKey, existing);
                target.setTag(new TagState(key, key, live));
                target.setScaleType(targetScale);
                target.setAlpha(1f);
                return;
            }
        }

        target.setTag(new TagState(key, "", live));
        showPlaceholder(target, placeholder);

        boolean shouldStart;
        PendingTarget pending = new PendingTarget(target, targetScale, key, live);
        synchronized (IN_FLIGHT_LOCK) {
            List<PendingTarget> waiters = IN_FLIGHT.get(memKey);
            if (waiters != null) {
                addWaiterIfAbsent(waiters, pending, target);
                shouldStart = false;
            } else {
                waiters = new ArrayList<>(2);
                waiters.add(pending);
                IN_FLIGHT.put(memKey, waiters);
                shouldStart = true;
            }
        }

        if (!shouldStart) return;

        File cacheDir = new File(target.getContext().getApplicationContext().getCacheDir(), "posters");
        IO.execute(() -> runFetch(memKey, key, live, cacheDir));
    }

    static void cancel(ImageView target) {
        if (target == null) return;
        target.animate().cancel();
        target.setAlpha(1f);
        target.setTag(null);
    }

    static void ensureLoaded(ImageView target) {
        if (target == null) return;
        target.animate().cancel();
        target.setAlpha(1f);
        TagState state = readTag(target);
        if (state == null || state.requestedUrl.isEmpty()) return;

        if (state.requestedUrl.equals(state.loadedUrl)) {
            Bitmap existing = drawableBitmap(target.getDrawable());
            if (existing != null && !existing.isRecycled()) {
                return;
            }
        }

        String memKey = ImageCachePolicy.memoryKey(state.requestedUrl, state.live);
        synchronized (IN_FLIGHT_LOCK) {
            if (containsTarget(IN_FLIGHT.get(memKey), target)) {
                return;
            }
        }
        load(target, state.requestedUrl, state.live);
    }

    private static void runFetch(String memKey, String url, boolean live, File cacheDir) {
        boolean removed = false;
        Bitmap bmp = null;
        boolean fromDisk = false;
        List<PendingTarget> waiters = null;

        try {
            Bitmap memCached = CACHE.get(memKey);
            if (memCached != null && !memCached.isRecycled()) {
                bmp = memCached;
                fromDisk = true;
            } else {
                if (!hasActiveWaiter(memKey, url, live)) {
                    synchronized (IN_FLIGHT_LOCK) {
                        IN_FLIGHT.remove(memKey);
                        removed = true;
                    }
                    return;
                }

                File diskFile = new File(cacheDir, ImageCachePolicy.cacheFileName(url));
                if (diskFile.isFile()) {
                    byte[] diskBytes = readFileBytes(diskFile);
                    if (diskBytes != null) {
                        bmp = decodeBytes(diskBytes, live);
                    }
                    if (bmp != null) {
                        fromDisk = true;
                        // Touch timestamp for approximate LRU pruning on disk.
                        diskFile.setLastModified(System.currentTimeMillis());
                    } else {
                        diskFile.delete();
                    }
                }

                if (bmp == null) {
                    byte[] downloaded = downloadBytes(url);
                    if (downloaded != null) {
                        bmp = decodeBytes(downloaded, live);
                        if (bmp != null) {
                            writeDiskCache(cacheDir, diskFile, downloaded);
                        }
                    }
                }

                if (bmp != null && !bmp.isRecycled()) {
                    CACHE.put(memKey, bmp);
                }
            }

            synchronized (IN_FLIGHT_LOCK) {
                waiters = IN_FLIGHT.remove(memKey);
                removed = true;
            }
        } finally {
            if (!removed) {
                synchronized (IN_FLIGHT_LOCK) {
                    IN_FLIGHT.remove(memKey);
                }
            }
        }

        if (waiters == null || waiters.isEmpty()) return;

        final Bitmap result = bmp;
        final boolean instant = fromDisk;
        final List<PendingTarget> targets = waiters;
        MAIN.post(() -> deliver(targets, result, instant));
    }

    private static void deliver(List<PendingTarget> waiters, Bitmap bmp, boolean fromDisk) {
        if (bmp == null || bmp.isRecycled()) return;
        for (PendingTarget waiter : waiters) {
            ImageView view = waiter.ref.get();
            if (view == null) continue;
            TagState state = readTag(view);
            if (state == null || state.live != waiter.live || !waiter.url.equals(state.requestedUrl)) {
                continue;
            }
            view.animate().cancel();
            view.setTag(new TagState(waiter.url, waiter.url, waiter.live));
            view.setScaleType(waiter.scaleType);
            view.setImageBitmap(bmp);
            if (!fromDisk && view.isAttachedToWindow()) {
                view.setAlpha(0f);
                view.animate().alpha(1f).setDuration(120L).start();
            } else {
                // Never leave recycled or detached views invisible inside RecyclerView cache.
                view.setAlpha(1f);
            }
        }
    }

    private static boolean hasActiveWaiter(String memKey, String url, boolean live) {
        synchronized (IN_FLIGHT_LOCK) {
            List<PendingTarget> waiters = IN_FLIGHT.get(memKey);
            if (waiters == null || waiters.isEmpty()) return false;
            for (PendingTarget waiter : waiters) {
                ImageView view = waiter.ref.get();
                if (view == null) continue;
                TagState state = readTag(view);
                if (state != null && state.live == live && url.equals(state.requestedUrl)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static void addWaiterIfAbsent(List<PendingTarget> waiters, PendingTarget pending, ImageView target) {
        if (!containsTarget(waiters, target)) {
            waiters.add(pending);
        }
    }

    private static boolean containsTarget(List<PendingTarget> waiters, ImageView target) {
        if (waiters == null) return false;
        for (PendingTarget waiter : waiters) {
            if (waiter.ref.get() == target) return true;
        }
        return false;
    }

    private static TagState readTag(ImageView target) {
        Object tag = target.getTag();
        return tag instanceof TagState ? (TagState) tag : null;
    }

    private static Bitmap drawableBitmap(Drawable drawable) {
        if (drawable instanceof BitmapDrawable) {
            return ((BitmapDrawable) drawable).getBitmap();
        }
        return null;
    }

    private static void showPlaceholder(ImageView target, int placeholder) {
        target.setAlpha(1f);
        target.setScaleType(ImageView.ScaleType.CENTER);
        target.setImageResource(placeholder);
    }

    private static byte[] downloadBytes(String urlStr) {
        String current = urlStr;
        for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(current);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(6_000);
                conn.setReadTimeout(10_000);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestProperty("User-Agent", USER_AGENT);
                conn.setRequestProperty("Accept", ACCEPT_HEADER);

                int code = conn.getResponseCode();
                if (isRedirect(code)) {
                    String location = conn.getHeaderField("Location");
                    if (location == null || location.trim().isEmpty()) return null;
                    current = new URL(url, location.trim()).toString();
                    continue;
                }
                if (code < 200 || code >= 300) return null;

                try (InputStream in = conn.getInputStream()) {
                    return readStreamCapped(in, ImageCachePolicy.MAX_DOWNLOAD_BYTES);
                }
            } catch (Exception ignored) {
                return null;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return null;
    }

    private static boolean isRedirect(int code) {
        return code == HttpURLConnection.HTTP_MOVED_PERM
                || code == HttpURLConnection.HTTP_MOVED_TEMP
                || code == HttpURLConnection.HTTP_SEE_OTHER
                || code == 307
                || code == 308;
    }

    private static byte[] readFileBytes(File file) {
        long len = file.length();
        if (len <= 0L || len > ImageCachePolicy.MAX_DOWNLOAD_BYTES) return null;
        try (InputStream in = new FileInputStream(file)) {
            return readStreamCapped(in, ImageCachePolicy.MAX_DOWNLOAD_BYTES);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static byte[] readStreamCapped(InputStream in, int maxBytes) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(16 * 1024);
        byte[] buf = new byte[8192];
        int total = 0;
        int read;
        while ((read = in.read(buf)) != -1) {
            total += read;
            if (total > maxBytes) return null;
            out.write(buf, 0, read);
        }
        return total == 0 ? null : out.toByteArray();
    }

    private static Bitmap decodeBytes(byte[] bytes, boolean live) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int reqWidth = live ? ImageCachePolicy.LIVE_MAX_WIDTH : ImageCachePolicy.POSTER_MAX_WIDTH;
            int reqHeight = live ? ImageCachePolicy.LIVE_MAX_HEIGHT : ImageCachePolicy.POSTER_MAX_HEIGHT;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = ImageCachePolicy.calculateInSampleSize(
                    bounds.outWidth, bounds.outHeight, reqWidth, reqHeight);
            opts.inPreferredConfig = live ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        } catch (OutOfMemoryError | Exception ignored) {
            return null;
        }
    }

    private static void writeDiskCache(File cacheDir, File target, byte[] bytes) {
        try {
            if (!cacheDir.isDirectory() && !cacheDir.mkdirs()) return;
            File tmp = new File(cacheDir, target.getName() + "." + Thread.currentThread().getId() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(bytes);
                out.flush();
            }
            if (target.exists()) target.delete();
            if (!tmp.renameTo(target)) {
                tmp.delete();
                return;
            }
            if (DISK_WRITE_COUNT.incrementAndGet() % DISK_PRUNE_INTERVAL == 0) {
                pruneDiskCache(cacheDir);
            }
        } catch (Exception ignored) {
            // Disk cache is best-effort; memory cache still holds the decoded bitmap.
        }
    }

    private static void pruneDiskCache(File cacheDir) {
        File[] files = cacheDir.listFiles((dir, name) -> name.endsWith(".img"));
        if (files == null || files.length == 0) return;

        long totalBytes = 0L;
        for (File f : files) {
            totalBytes += Math.max(0L, f.length());
        }
        if (files.length <= ImageCachePolicy.MAX_DISK_CACHE_FILES
                && totalBytes <= ImageCachePolicy.MAX_DISK_CACHE_BYTES) {
            return;
        }

        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        int remaining = files.length;
        for (File f : files) {
            if (remaining <= ImageCachePolicy.MAX_DISK_CACHE_FILES
                    && totalBytes <= ImageCachePolicy.MAX_DISK_CACHE_BYTES) {
                break;
            }
            long size = Math.max(0L, f.length());
            if (f.delete()) {
                remaining--;
                totalBytes -= size;
            }
        }
    }

    private static final class TagState {
        final String requestedUrl;
        final String loadedUrl;
        final boolean live;

        TagState(String requestedUrl, String loadedUrl, boolean live) {
            this.requestedUrl = requestedUrl;
            this.loadedUrl = loadedUrl;
            this.live = live;
        }
    }

    private static final class PendingTarget {
        final WeakReference<ImageView> ref;
        final ImageView.ScaleType scaleType;
        final String url;
        final boolean live;

        PendingTarget(ImageView view, ImageView.ScaleType scaleType, String url, boolean live) {
            this.ref = new WeakReference<>(view);
            this.scaleType = scaleType;
            this.url = url;
            this.live = live;
        }
    }

    private static final class LifoDeque<E> extends LinkedBlockingDeque<E> {
        @Override
        public boolean offer(E e) {
            return offerFirst(e);
        }

        @Override
        public boolean offer(E e, long timeout, TimeUnit unit) throws InterruptedException {
            return offerFirst(e, timeout, unit);
        }

        @Override
        public boolean add(E e) {
            addFirst(e);
            return true;
        }

        @Override
        public void put(E e) throws InterruptedException {
            putFirst(e);
        }
    }
}
