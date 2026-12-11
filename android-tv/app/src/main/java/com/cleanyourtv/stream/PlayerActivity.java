package com.cleanyourtv.stream;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.util.List;

/**
 * Lightweight Media3/ExoPlayer activity with automatic per-source skipRanges (works for MP4 & HLS),
 * playback resume, and quick D-pad skip (+15s / +30s).
 */
public final class PlayerActivity extends Activity {

    private static final String KEY_RESUME_PREFIX = "resume_";
    private static SourceConfig.Source pendingSource;
    private static String pendingTitle;
    private static String pendingUrl;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private TextView skipBanner;
    private List<SkipRanges.Range> skipRanges;
    private String streamUrl;
    private long lastSkippedTarget = -1L;

    private final Runnable skipWatcher = new Runnable() {
        @Override
        public void run() {
            if (player == null) return;
            if (player.isPlaying()) {
                long pos = player.getCurrentPosition();
                long target = SkipRanges.findSkipTargetMs(skipRanges, pos);
                if (target > 0 && target != lastSkippedTarget) {
                    lastSkippedTarget = target;
                    player.seekTo(target);
                    showBanner(getString(R.string.auto_skipped, SkipRanges.formatClock(target)));
                } else if (target < 0) {
                    lastSkippedTarget = -1L;
                }
            }
            handler.postDelayed(this, 500L);
        }
    };

    public static void launch(Context ctx, SourceConfig.Source source, String title, String url) {
        pendingSource = source;
        pendingTitle = title;
        pendingUrl = url;
        ctx.startActivity(new Intent(ctx, PlayerActivity.class));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        if (pendingUrl == null || pendingUrl.isEmpty()) {
            finish();
            return;
        }
        streamUrl = pendingUrl;
        skipRanges = pendingSource != null
                ? SourceConfig.effectiveSkipRanges(this, pendingSource)
                : java.util.Collections.emptyList();

        skipBanner = findViewById(R.id.skipBanner);
        PlayerView playerView = findViewById(R.id.playerView);
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);

        MediaItem mediaItem = MediaItem.fromUri(streamUrl);
        player.setMediaItem(mediaItem);
        long savedPos = getSharedPreferences(SourceConfig.PREFS, MODE_PRIVATE)
                .getLong(KEY_RESUME_PREFIX + streamUrl.hashCode(), 0L);
        if (savedPos > 5_000L) {
            player.seekTo(savedPos);
        }
        player.prepare();
        player.setPlayWhenReady(true);
        handler.postDelayed(skipWatcher, 500L);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && player != null) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                player.seekTo(player.getCurrentPosition() + 30_000L);
                showBanner(getString(R.string.quick_skip));
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void showBanner(String text) {
        skipBanner.setText(text);
        skipBanner.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideBanner);
        handler.postDelayed(hideBanner, 2500L);
    }

    private final Runnable hideBanner = () -> {
        if (skipBanner != null) skipBanner.setVisibility(View.GONE);
    };

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            long pos = player.getCurrentPosition();
            if (pos > 5_000L && streamUrl != null) {
                SharedPreferences prefs = getSharedPreferences(SourceConfig.PREFS, MODE_PRIVATE);
                prefs.edit().putLong(KEY_RESUME_PREFIX + streamUrl.hashCode(), pos).apply();
            }
            player.release();
            player = null;
        }
    }
}
