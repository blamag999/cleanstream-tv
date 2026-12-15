package com.cleanyourtv.stream;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Ultra-lightweight poster loader with small LRU cache (zero external image library bloat). */
final class ImageLoader {
    private static final ExecutorService IO = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(12 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };

    private ImageLoader() {}

    static void load(ImageView target, String url) {
        load(target, url, false);
    }

    static void load(ImageView target, String url, boolean live) {
        String key = url == null ? "" : url;
        target.animate().cancel();
        target.setTag(key);
        ImageView.ScaleType targetScale = live ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP;
        int placeholder = live ? R.drawable.ic_channel_placeholder : R.drawable.ic_poster_placeholder;
        if (key.isEmpty()) {
            showPlaceholder(target, placeholder);
            return;
        }
        Bitmap cached = CACHE.get(key);
        if (cached != null) {
            target.setScaleType(targetScale);
            target.setAlpha(1f);
            target.setImageBitmap(cached);
            return;
        }
        showPlaceholder(target, placeholder);
        IO.execute(() -> {
            Bitmap bmp = decode(key);
            if (bmp != null) CACHE.put(key, bmp);
            MAIN.post(() -> {
                if (!key.equals(target.getTag())) return;
                if (bmp == null) return;
                target.setScaleType(targetScale);
                target.setAlpha(0f);
                target.setImageBitmap(bmp);
                target.animate().alpha(1f).setDuration(140L).start();
            });
        });
    }

    private static void showPlaceholder(ImageView target, int placeholder) {
        target.setAlpha(1f);
        target.setScaleType(ImageView.ScaleType.CENTER);
        target.setImageResource(placeholder);
    }

    private static Bitmap decode(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(6_000);
            conn.setReadTimeout(8_000);
            conn.setInstanceFollowRedirects(true);
            try (InputStream in = conn.getInputStream()) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                return BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
