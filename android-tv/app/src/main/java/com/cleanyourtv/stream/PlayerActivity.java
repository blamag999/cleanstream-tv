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
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.TrackSelectionDialogBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight Media3/ExoPlayer activity with automatic per-source skipRanges (works for MP4 & HLS),
 * playback resume, and quick D-pad skip (+15s / +30s).
 */
public final class PlayerActivity extends Activity {

    private static final String KEY_RESUME_PREFIX = "resume_";
    private static final long MIN_RESUME_MS = 5_000L;
    private static final long SAVE_INTERVAL_MS = 10_000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private TextView skipBanner;
    private List<SkipRanges.Range> skipRanges;
    private List<SkipRanges.Range> defaultSkipRanges;
    private String streamUrl;
    private String sourceId;
    private String episode;
    private SourceConfig.MediaItem watching;
    private PlayerView playerView;
    private long savedPosition;
    private boolean playWhenReady = true;
    private boolean playbackReady;
    private boolean completed;
    private long lastSavedAt;
    private long lastSkippedTarget = -1L;

    private final Runnable skipWatcher = new Runnable() {
        @Override
        public void run() {
            if (player == null) return;
            if (player.isPlaying()) {
                long pos = player.getCurrentPosition();
                long now = android.os.SystemClock.elapsedRealtime();
                if (now - lastSavedAt >= SAVE_INTERVAL_MS) {
                    saveProgress();
                    lastSavedAt = now;
                }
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

    public static void launch(Context ctx, SourceConfig.Source source, SourceConfig.MediaItem item,
                              SourceConfig.StreamLink link) {
        ctx.startActivity(new Intent(ctx, PlayerActivity.class)
                .putExtra("url", link.url)
                .putExtra("sourceId", source.id)
                .putExtra("defaultSkipRanges", SkipRanges.formatText(source.defaultSkipRanges))
                .putExtra("track", !"m3u".equals(source.type))
                .putExtra("mediaId", item.id)
                .putExtra("mediaTitle", item.title)
                .putExtra("poster", item.poster)
                .putExtra("episode", link.label));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);
        Intent intent = getIntent();
        streamUrl = intent.getStringExtra("url");
        sourceId = intent.getStringExtra("sourceId");
        episode = intent.getStringExtra("episode");
        if (streamUrl == null || streamUrl.isEmpty() || sourceId == null || episode == null) {
            finish();
            return;
        }
        String ranges = intent.getStringExtra("defaultSkipRanges");
        defaultSkipRanges = SkipRanges.parseText(ranges == null ? "" : ranges);
        skipRanges = SourceConfig.effectiveSkipRanges(this, sourceId, defaultSkipRanges);
        if (intent.getBooleanExtra("track", false)) {
            watching = new SourceConfig.MediaItem(sourceId, intent.getStringExtra("mediaId"),
                    intent.getStringExtra("mediaTitle"), intent.getStringExtra("poster"), "", "");
        }
        WatchHistory.Entry progress = watching == null ? null : WatchHistory.find(this, watching);
        if (progress != null && episode.equals(progress.episode)) {
            savedPosition = progress.position;
        } else if (watching != null) {
            savedPosition = legacyPrefs().getLong(KEY_RESUME_PREFIX + streamUrl.hashCode(), 0L);
        }
        if (savedInstanceState != null) {
            savedPosition = savedInstanceState.getLong("position", savedPosition);
            playWhenReady = savedInstanceState.getBoolean("playWhenReady", true);
        }

        skipBanner = findViewById(R.id.skipBanner);
        playerView = findViewById(R.id.playerView);
        View settings = playerView.findViewById(androidx.media3.ui.R.id.exo_settings);
        if (settings != null) settings.setOnClickListener(v -> showPlaybackSettings());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (isFinishing() || playerView == null) return;
        playbackReady = false;
        lastSavedAt = android.os.SystemClock.elapsedRealtime();
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) playbackReady = true;
                if (state == Player.STATE_ENDED) {
                    completed = true;
                    savedPosition = 0L;
                    if (watching != null) WatchHistory.complete(PlayerActivity.this, watching, episode);
                    legacyPrefs().edit().remove(KEY_RESUME_PREFIX + streamUrl.hashCode()).apply();
                }
            }

            @Override
            public void onIsPlayingChanged(boolean playing) {
                if (playing && completed) completed = false;
            }
        });
        player.setMediaItem(MediaItem.fromUri(streamUrl), savedPosition);
        player.prepare();
        player.setPlayWhenReady(playWhenReady);
        handler.postDelayed(skipWatcher, 500L);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong("position", player == null || completed ? savedPosition : player.getCurrentPosition());
        outState.putBoolean("playWhenReady", player == null ? playWhenReady : player.getPlayWhenReady());
    }

    private SharedPreferences legacyPrefs() {
        return getSharedPreferences(SourceConfig.PREFS, MODE_PRIVATE);
    }

    private void saveProgress() {
        if (watching == null || player == null || !playbackReady || completed || !player.isCurrentMediaItemSeekable()) return;
        long position = player.getCurrentPosition();
        if (position >= MIN_RESUME_MS) {
            WatchHistory.save(this, watching, episode, position);
            legacyPrefs().edit().remove(KEY_RESUME_PREFIX + streamUrl.hashCode()).apply();
        } else {
            WatchHistory.Entry existing = WatchHistory.find(this, watching);
            if (existing != null && episode.equals(existing.episode)) {
                WatchHistory.save(this, watching, episode, position);
            }
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && player != null) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_MENU) {
                if (event.getRepeatCount() == 0) showPlaybackSettings();
                return true;
            }
            if (code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                player.seekTo(player.getCurrentPosition() + 30_000L);
                showBanner(getString(R.string.quick_skip));
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void showPlaybackSettings() {
        if (player == null) return;
        List<CharSequence> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(getString(R.string.skip_ranges_btn));
        actions.add(this::showSkipRangesMenu);
        if (player.isCommandAvailable(Player.COMMAND_SET_SPEED_AND_PITCH)) {
            labels.add(getString(androidx.media3.ui.R.string.exo_controls_playback_speed));
            actions.add(this::showPlaybackSpeed);
        }
        if (player.isCommandAvailable(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS)
                && player.getCurrentTracks().isTypeSupported(C.TRACK_TYPE_AUDIO)) {
            String title = getString(androidx.media3.ui.R.string.exo_track_selection_title_audio);
            labels.add(title);
            actions.add(() -> new TrackSelectionDialogBuilder(this, title, player, C.TRACK_TYPE_AUDIO)
                    .setAllowAdaptiveSelections(true)
                    .build().show());
        }
        TvMenu.show(this, R.string.playback_settings, labels.toArray(new CharSequence[0]), -1,
                choice -> actions.get(choice).run());
    }

    private void showPlaybackSpeed() {
        float[] speeds = {0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
        CharSequence[] labels = new CharSequence[speeds.length];
        int active = -1;
        for (int i = 0; i < speeds.length; i++) {
            labels[i] = speeds[i] + "×";
            if (speeds[i] == player.getPlaybackParameters().speed) active = i;
        }
        TvMenu.show(this, androidx.media3.ui.R.string.exo_controls_playback_speed, labels, active,
                choice -> player.setPlaybackSpeed(speeds[choice]));
    }

    private void showSkipRangesMenu() {
        List<SkipRanges.Range> ranges = new ArrayList<>(skipRanges);
        CharSequence[] labels = new CharSequence[ranges.size() + 1];
        labels[0] = getString(R.string.skip_range_add);
        for (int i = 0; i < ranges.size(); i++) {
            SkipRanges.Range range = ranges.get(i);
            labels[i + 1] = getString(R.string.skip_range_label,
                    SkipRanges.formatClock(range.fromMs), SkipRanges.formatClock(range.toMs));
        }
        TvMenu.show(this, R.string.skip_ranges_btn, labels, -1, choice ->
                SkipRangeEditor.show(this, ranges, choice - 1, player.getCurrentPosition(), updated -> {
                    SourceConfig.saveSkipRangesOverride(this, sourceId, SkipRanges.formatText(updated));
                    skipRanges = updated;
                    lastSkippedTarget = -1L;
                    Toast.makeText(this, R.string.save, Toast.LENGTH_SHORT).show();
                }));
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
    protected void onPause() {
        saveProgress();
        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            saveProgress();
            savedPosition = completed ? 0L : player.getCurrentPosition();
            playWhenReady = player.getPlayWhenReady();
            playerView.setPlayer(null);
            player.release();
            player = null;
        }
    }
}
