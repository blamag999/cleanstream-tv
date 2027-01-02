package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.app.Dialog;
import android.view.KeyEvent;
import android.view.View;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.SubtitleView;
import androidx.media3.ui.TrackSelectionDialogBuilder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;

/**
 * Lightweight Media3/ExoPlayer activity with automatic per-source skipRanges (works for MP4 & HLS),
 * playback resume, and quick D-pad skip (+15s / +30s).
 */
public final class PlayerActivity extends Activity {

    private static final String KEY_RESUME_PREFIX = "resume_";
    private static final long MIN_RESUME_MS = 5_000L;
    private static final long SAVE_INTERVAL_MS = 10_000L;
    private static final long LIVE_STALL_TIMEOUT_MS = 5_000L;
    private static final long LIVE_INITIAL_BUFFER_TIMEOUT_MS = 60_000L;
    private static final long LIVE_REBUFFER_TIMEOUT_MS = 5_000L;
    private static final long LIVE_RELOAD_BUFFER_TIMEOUT_MS = 30_000L;
    private static final long LIVE_STABLE_BEFORE_WATCHDOG_MS = 30_000L;
    private static final int MAX_LIVE_RECOVERIES = 3;
    private static final long LIVE_RETRY_DELAY_MS = 10_000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private TextView skipBanner;
    private List<SkipRanges.Range> skipRanges;
    private static final ExecutorService IO = Executors.newFixedThreadPool(2);
    private static final String AUTO_NEXT = "auto_next_episode";
    private static final String KEY_SUBTITLE_SIZE = "subtitle_size_preset";
    private SourceConfig.Source source;
    private SourceConfig.MediaItem item;
    private SourceConfig.StreamLink currentLink;
    private final List<List<SourceConfig.StreamLink>> episodes = new ArrayList<>();
    private int episodeIndex;
    private boolean episodic;
    private boolean resolving;
    private boolean started;
    private Dialog playerDialog;
    private boolean trackHistory;
    private String restoredEpisode;
    private String restoredServer;
    private long backDeadline;
    private PlayerView playerView;
    private ViewGroup bottomControls;
    private View transportControls;
    private View playPauseControl;
    private View pauseIndicator;
    private TextView playerStatus;
    private String lastQuickControlsSignature = "";
    private FrameLayout liveChannelPanel;
    private LinearLayout liveChannelRows;
    private View liveChannelButton;
    private List<SourceConfig.MediaItem> liveChannels = new ArrayList<>();
    private boolean liveChannelDrawerOpen;
    private int liveChannelFocusIndex;
    private long savedPosition;
    private boolean playWhenReady = true;
    private boolean playbackReady;
    private boolean completed;
    private long lastSavedAt;
    private long lastSkippedTarget = -1L;
    private long lastLiveProgressAt;
    private long lastLivePositionMs = -1L;
    private long liveBufferingSince;
    private long liveNotPlayingSince;
    private long liveRecoveryStartedAt;
    private long liveRecoveryBufferGraceUntil;
    private long liveStableSince;
    private long liveReadySince;
    private int liveRecoveryCount;
    private boolean liveRecoveryInProgress;
    private boolean liveRecoveryExhausted;
    private boolean liveWatchdogStarted;
    private boolean liveHasReachedReady;
    private Runnable liveRecoveryRunnable;
    // Invalidates delayed retries whenever the user changes channel or playback is restarted.
    private int livePlaybackGeneration;

    private final Runnable liveWatchdog = new Runnable() {
        @Override public void run() {
            if (!started || !isLiveSource() || player == null || isFinishing() || liveRecoveryExhausted) return;
            if (liveRecoveryInProgress || !player.getPlayWhenReady()) {
                handler.postDelayed(this, 1_000L);
                return;
            }
            long now = SystemClock.elapsedRealtime();
            int state = player.getPlaybackState();
            if (state == Player.STATE_BUFFERING) {
                liveStableSince = 0L;
                liveReadySince = 0L;
                if (liveBufferingSince == 0L) liveBufferingSince = now;
                if (liveRecoveryBufferGraceUntil > 0L) {
                    if (now >= liveRecoveryBufferGraceUntil) {
                        liveRecoveryBufferGraceUntil = 0L;
                        attemptLiveRecovery("P002", "Luồng vẫn chưa ổn định sau 30 giây kể từ lần tải lại");
                    }
                    // Until the 30-second deadline, do not trigger another recovery.
                } else {
                    long bufferingTimeout = liveHasReachedReady
                            ? LIVE_REBUFFER_TIMEOUT_MS : LIVE_INITIAL_BUFFER_TIMEOUT_MS;
                    if (now - liveBufferingSince >= bufferingTimeout) {
                        attemptLiveRecovery("P002", liveHasReachedReady
                                ? "Buffering sau khi phát ổn định kéo dài quá 5 giây"
                                : "Lần tải kênh đầu tiên kéo dài quá 60 giây");
                    }
                }
            } else {
                liveBufferingSince = 0L;
                if (state == Player.STATE_READY && player.isPlaying()) {
                    if (liveRecoveryBufferGraceUntil > 0L && now >= liveRecoveryBufferGraceUntil) {
                        liveRecoveryBufferGraceUntil = 0L;
                    }
                    liveNotPlayingSince = 0L;
                    if (liveStableSince == 0L) liveStableSince = now;
                    long position = player.getCurrentPosition();
                    if (lastLivePositionMs < 0L || position > lastLivePositionMs + 250L
                            || position < lastLivePositionMs - 1_000L) {
                        lastLivePositionMs = position;
                        lastLiveProgressAt = now;
                        if (liveRecoveryCount > 0 && now - liveRecoveryStartedAt >= 30_000L) {
                            liveRecoveryCount = 0;
                        }
                    } else if (liveStableSince > 0L
                            && now - liveStableSince >= LIVE_STABLE_BEFORE_WATCHDOG_MS
                            && lastLiveProgressAt > 0L
                            && now - lastLiveProgressAt >= LIVE_STALL_TIMEOUT_MS) {
                        attemptLiveRecovery("P001", "Luồng đã ổn định nhưng vị trí phát đứng quá 5 giây");
                    }
                } else if (state == Player.STATE_READY && player.getPlayWhenReady()) {
                    if (liveNotPlayingSince == 0L) liveNotPlayingSince = now;
                    boolean hadStablePlayback = liveStableSince > 0L
                            && now - liveStableSince >= LIVE_STABLE_BEFORE_WATCHDOG_MS;
                    boolean readyTooLong = liveReadySince > 0L
                            && now - liveReadySince >= LIVE_STABLE_BEFORE_WATCHDOG_MS;
                    if ((hadStablePlayback || readyTooLong)
                            && now - liveNotPlayingSince >= LIVE_STALL_TIMEOUT_MS) {
                        attemptLiveRecovery("P001", "Player READY nhưng không còn trạng thái đang phát");
                    }
                } else if (state == Player.STATE_READY) {
                    liveNotPlayingSince = 0L;
                    liveStableSince = 0L;
                    lastLiveProgressAt = now;
                    lastLivePositionMs = player.getCurrentPosition();
                } else {
                    liveStableSince = 0L;
                }
            }
            handler.postDelayed(this, 2_000L);
        }
    };

    private boolean isLiveSource() {
        return source != null && "m3u".equals(source.type);
    }

    private void startLiveWatchdog() {
        if (!isLiveSource() || liveWatchdogStarted) return;
        liveWatchdogStarted = true;
        lastLivePositionMs = player == null ? -1L : player.getCurrentPosition();
        lastLiveProgressAt = SystemClock.elapsedRealtime();
        handler.removeCallbacks(liveWatchdog);
        handler.postDelayed(liveWatchdog, 1_000L);
    }

    private void attemptLiveRecovery(String code, String detail) {
        if (!isLiveSource() || player == null || currentLink == null || liveRecoveryInProgress) return;
        if (liveRecoveryCount >= MAX_LIVE_RECOVERIES) {
            PlaybackErrorLog.add(this, "P006", item == null ? "Kênh TV" : item.title,
                    code + ": " + detail, liveRecoveryCount, "Khôi phục tự động thất bại");
            liveRecoveryInProgress = false;
            liveRecoveryExhausted = true;
            Toast.makeText(this, "P006 · Không thể tự khôi phục. Mở Nhật ký lỗi trong Cài đặt.", Toast.LENGTH_LONG).show();
            showPlaybackError();
            return;
        }
        int attempt = ++liveRecoveryCount;
        long delay = LIVE_RETRY_DELAY_MS;
        liveRecoveryInProgress = true;
        liveRecoveryStartedAt = SystemClock.elapsedRealtime();
        liveRecoveryBufferGraceUntil = 0L;
        liveStableSince = 0L;
        final boolean resyncLiveWindow = "P005".equals(code);
        final boolean refreshPlaylist = "P004".equals(code) || "P001".equals(code) || "P002".equals(code);
        final int expectedGeneration = livePlaybackGeneration;
        final SourceConfig.StreamLink expectedLink = currentLink;
        PlaybackErrorLog.add(this, code, item == null ? "Kênh TV" : item.title,
                detail, attempt, "Thử khôi phục sau " + (delay / 1000L) + " giây");
        showBanner("Tín hiệu bị gián đoạn · Đang khôi phục " + attempt + "/" + MAX_LIVE_RECOVERIES, delay);
        liveRecoveryRunnable = () -> {
            liveRecoveryRunnable = null;
            // A delayed retry must never restart a different channel or override a user pause.
            if (expectedGeneration != livePlaybackGeneration || expectedLink != currentLink) return;
            if (!started || player == null || isFinishing() || !player.getPlayWhenReady()) {
                liveRecoveryInProgress = false;
                return;
            }
            // HLS live-window errors are repaired by resyncing the current media item.
            if (resyncLiveWindow) {
                try {
                    player.seekToDefaultPosition();
                    player.prepare();
                    player.setPlayWhenReady(true);
                    armLiveReloadGrace();
                } catch (Exception failure) {
                    liveRecoveryInProgress = false;
                    attemptLiveRecovery("P003", "Không thể đồng bộ live window: "
                            + failure.getClass().getSimpleName());
                }
                return;
            }
            // For transient network errors, retry the current URL first. Refresh M3U only
            // when HTTP errors or a stalled stream suggest that its signed URL may be stale.
            if (!refreshPlaylist) {
                try {
                    player.stop();
                    player.prepare();
                    player.setPlayWhenReady(true);
                    armLiveReloadGrace();
                } catch (Exception failure) {
                    liveRecoveryInProgress = false;
                    attemptLiveRecovery("P003", failure.getClass().getSimpleName());
                }
                return;
            }
            IO.execute(() -> {
                SourceConfig.MediaItem refreshedChannel = null;
                List<SourceConfig.MediaItem> refreshedChannels = null;
                try {
                    if (source != null && !source.url.isEmpty()) {
                        refreshedChannels = SourceConfig.fetchItems(source, 1);
                        String currentTitle = item == null ? "" : item.title;
                        String currentId = item == null ? "" : item.id;
                        for (SourceConfig.MediaItem candidate : refreshedChannels) {
                            if (candidate.title.equals(currentTitle)) {
                                refreshedChannel = candidate;
                                break;
                            }
                        }
                        if (refreshedChannel == null) {
                            for (SourceConfig.MediaItem candidate : refreshedChannels) {
                                if (candidate.id.equals(currentId)) {
                                    refreshedChannel = candidate;
                                    break;
                                }
                            }
                        }
                        LiveChannelStore.put(source.id, refreshedChannels);
                    }
                } catch (Exception ignored) {
                    // A failed playlist refresh must not prevent retrying the last known URL.
                }
                final SourceConfig.MediaItem updatedChannel = refreshedChannel;
                final List<SourceConfig.MediaItem> updatedChannels = refreshedChannels;
                runOnUiThread(() -> {
                    if (expectedGeneration != livePlaybackGeneration || expectedLink != currentLink) return;
                    if (!started || player == null || isFinishing() || !player.getPlayWhenReady()) {
                        liveRecoveryInProgress = false;
                        return;
                    }
                    SourceConfig.StreamLink recoveryLink = expectedLink;
                    if (updatedChannel != null && updatedChannel.directStreamUrl != null
                            && !updatedChannel.directStreamUrl.isEmpty()) {
                        item = updatedChannel;
                        recoveryLink = new SourceConfig.StreamLink(updatedChannel.title,
                                updatedChannel.directStreamUrl);
                        currentLink = recoveryLink;
                    }
                    if (updatedChannels != null && !updatedChannels.isEmpty()) {
                        liveChannels = new ArrayList<>(updatedChannels);
                        renderLiveChannelRows();
                        addQuickSelectionControls();
                    }
                    try {
                        player.stop();
                        player.setMediaItem(MediaItem.fromUri(recoveryLink.url));
                        player.prepare();
                        player.setPlayWhenReady(true);
                        lastLivePositionMs = -1L;
                        lastLiveProgressAt = SystemClock.elapsedRealtime();
                        liveBufferingSince = 0L;
                        liveNotPlayingSince = 0L;
                        armLiveReloadGrace();
                    } catch (Exception failure) {
                        liveRecoveryInProgress = false;
                        attemptLiveRecovery("P003", failure.getClass().getSimpleName());
                    }
                });
            });
        };
        handler.postDelayed(liveRecoveryRunnable, delay);
    }

    private void armLiveReloadGrace() {
        liveRecoveryBufferGraceUntil = SystemClock.elapsedRealtime()
                + LIVE_RELOAD_BUFFER_TIMEOUT_MS;
        liveBufferingSince = SystemClock.elapsedRealtime();
        liveStableSince = 0L;
        liveNotPlayingSince = 0L;
        liveRecoveryInProgress = false;
        showBanner("Đang tải lại luồng · Chờ tối đa 30 giây", LIVE_RELOAD_BUFFER_TIMEOUT_MS);
    }

    private final Runnable skipWatcher = new Runnable() {
        @Override
        public void run() {
            if (player == null) return;
            long delay = 500L;
            if (player.isPlaying() && player.isCurrentMediaItemSeekable()) {
                long pos = player.getCurrentPosition();
                long duration = player.getDuration();
                if (!completed && hasFixedDuration()) {
                    if (PlaybackEnd.reachedEnd(pos, duration)) {
                        finishPlayback();
                        handler.postDelayed(this, delay);
                        return;
                    }
                    delay = Math.max(25L, Math.min(delay,
                            Math.round((duration - pos) / player.getPlaybackParameters().speed)));
                }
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
            handler.postDelayed(this, delay);
        }
    };

    public static void launch(Context ctx, SourceConfig.Source source, SourceConfig.MediaItem item) {
        ctx.startActivity(new Intent(ctx, PlayerActivity.class)
                .putExtra("sourceId", source.id)
                .putExtra("sourceName", source.name)
                .putExtra("providerId", source.providerId)
                .putExtra("providerName", source.providerName)
                .putExtra("series", source.series)
                .putExtra("type", source.type)
                .putExtra("sourceUrl", source.url)
                .putExtra("baseUrl", source.baseUrl)
                .putExtra("detailUrl", source.detailUrl)
                .putExtra("detailFallbackUrl", source.detailFallbackUrl)
                .putExtra("fields", source.fields.toString())
                .putExtra("defaultSkipRanges", SkipRanges.formatText(source.defaultSkipRanges))
                .putExtra("mediaId", item.id)
                .putExtra("channelId", item.id)
                .putExtra("mediaTitle", item.title)
                .putExtra("poster", item.poster)
                .putExtra("directUrl", item.directStreamUrl));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_player);
        Intent intent = getIntent();
        try {
            source = new SourceConfig.Source(intent.getStringExtra("sourceId"),
                    intent.getStringExtra("sourceName"), intent.getStringExtra("type"),
                    intent.getStringExtra("sourceUrl"), intent.getStringExtra("baseUrl"), "", "", intent.getStringExtra("detailUrl"),
                    "", "", intent.getStringExtra("detailFallbackUrl"),
                    new JSONObject(intent.getStringExtra("fields")),
                    SkipRanges.parseText(intent.getStringExtra("defaultSkipRanges")),
                    intent.getStringExtra("providerId"), intent.getStringExtra("providerName"),
                    intent.getBooleanExtra("series", false));
        } catch (Exception invalid) {
            finish();
            return;
        }
        item = new SourceConfig.MediaItem(source.id, intent.getStringExtra("mediaId"),
                intent.getStringExtra("mediaTitle"), intent.getStringExtra("poster"), "",
                intent.getStringExtra("directUrl"));
        trackHistory = !"m3u".equals(source.type);
        skipRanges = SourceConfig.effectiveSkipRanges(this, source.id, source.providerId, source.defaultSkipRanges);
        skipBanner = findViewById(R.id.skipBanner);
        playerView = findViewById(R.id.playerView);
        applySubtitleSize();
        pauseIndicator = findViewById(R.id.pauseIndicator);
        playerStatus = findViewById(R.id.playerStatus);
        if (isLiveSource()) {
            liveChannels = LiveChannelStore.get(source.id);
            createLiveChannelDrawer();
            if (liveChannels.isEmpty() && !source.url.isEmpty()) reloadLiveChannels();
        }
        configureBottomControls();
        playerView.setOnClickListener(v -> {
            if (player != null) revealControls(false);
        });
        playerView.setOnLongClickListener(v -> {
            showPlaybackSettings();
            return true;
        });
        playerStatus.setOnClickListener(v -> cancelNextEpisode());
        playerView.requestFocus();
        if (state != null) {
            restoredEpisode = state.getString("episode");
            restoredServer = state.getString("server");
            savedPosition = state.getLong("position");
            playWhenReady = state.getBoolean("playWhenReady", true);
        }
    }

    private int currentSubtitlePreset() {
        return TvUiPolicy.normalizeSubtitlePreset(
                legacyPrefs().getInt(KEY_SUBTITLE_SIZE, TvUiPolicy.SUBTITLE_PRESET_SYSTEM));
    }

    private String subtitlePresetLabel(int preset) {
        switch (TvUiPolicy.normalizeSubtitlePreset(preset)) {
            case 1: return getString(R.string.subtitle_size_small);
            case 2: return getString(R.string.subtitle_size_medium);
            case 3: return getString(R.string.subtitle_size_large);
            case 4: return getString(R.string.subtitle_size_xlarge);
            case 5: return getString(R.string.subtitle_size_xxlarge);
            case 0:
            default: return getString(R.string.subtitle_size_system);
        }
    }

    private void applySubtitleSize() {
        SubtitleView subtitleView = playerView == null ? null : playerView.getSubtitleView();
        if (subtitleView == null) return;
        int preset = currentSubtitlePreset();
        if (TvUiPolicy.usesCustomSubtitleSize(preset)) {
            subtitleView.setApplyEmbeddedFontSizes(false);
            subtitleView.setFractionalTextSize(
                    TvUiPolicy.subtitleTextFraction(preset, SubtitleView.DEFAULT_TEXT_SIZE_FRACTION));
        } else {
            subtitleView.setApplyEmbeddedFontSizes(true);
            subtitleView.setUserDefaultTextSize();
        }
    }

    private void attachControlFocusEffect(View view) {
        view.setOnFocusChangeListener((v, hasFocus) -> {
            v.animate().cancel();
            v.animate()
                    .scaleX(hasFocus ? 1.08f : 1.0f)
                    .scaleY(hasFocus ? 1.08f : 1.0f)
                    .translationZ(hasFocus ? dp(6) : 0f)
                    .setDuration(100L)
                    .start();
        });
    }

    private void configureBottomControls() {
        bottomControls = playerView.findViewById(androidx.media3.ui.R.id.exo_bottom_bar);
        transportControls = playerView.findViewById(androidx.media3.ui.R.id.exo_center_controls);
        playPauseControl = playerView.findViewById(androidx.media3.ui.R.id.exo_play_pause);
        playerView.setShowSubtitleButton(false);

        int[] hiddenIds = {
                androidx.media3.ui.R.id.exo_basic_controls,
                androidx.media3.ui.R.id.exo_extra_controls_scroll_view,
                androidx.media3.ui.R.id.exo_settings,
                androidx.media3.ui.R.id.exo_minimal_controls
        };
        for (int id : hiddenIds) {
            View chrome = playerView.findViewById(id);
            if (chrome != null) chrome.setVisibility(View.GONE);
        }

        if (bottomControls != null) {
            bottomControls.setClipChildren(false);
            bottomControls.setClipToPadding(false);
            if (bottomControls.getParent() instanceof ViewGroup) {
                ViewGroup parent = (ViewGroup) bottomControls.getParent();
                parent.setClipChildren(false);
                parent.setClipToPadding(false);
            }
        }

        if (transportControls != null) {
            if (transportControls.getParent() instanceof ViewGroup) {
                ((ViewGroup) transportControls.getParent()).removeView(transportControls);
            }
            transportControls.setPadding(0, 0, 0, 0);
            if (transportControls instanceof ViewGroup) {
                ViewGroup buttons = (ViewGroup) transportControls;
                buttons.setClipChildren(false);
                buttons.setClipToPadding(false);
                if (buttons instanceof LinearLayout) {
                    ((LinearLayout) buttons).setGravity(Gravity.CENTER);
                }
                ColorStateList pillText = getColorStateList(R.color.pill_text);
                int size = dp(46);
                int margin = dp(6);
                for (int i = 0; i < buttons.getChildCount(); i++) {
                    View button = buttons.getChildAt(i);
                    ViewGroup.LayoutParams raw = button.getLayoutParams();
                    ViewGroup.MarginLayoutParams layout;
                    if (buttons instanceof LinearLayout) {
                        layout = new LinearLayout.LayoutParams(size, size);
                    } else if (raw instanceof ViewGroup.MarginLayoutParams) {
                        layout = (ViewGroup.MarginLayoutParams) raw;
                        layout.width = size;
                        layout.height = size;
                    } else {
                        layout = new ViewGroup.MarginLayoutParams(size, size);
                    }
                    layout.leftMargin = margin;
                    layout.rightMargin = margin;
                    button.setLayoutParams(layout);
                    button.setBackgroundResource(R.drawable.player_control_bg);
                    button.setBackgroundTintList(null);
                    if (button instanceof ImageButton) {
                        ((ImageButton) button).setImageTintList(pillText);
                        ((ImageButton) button).setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
                        button.setPadding(dp(9), dp(9), dp(9), dp(9));
                    } else if (button instanceof TextView) {
                        ((TextView) button).setTextColor(pillText);
                        button.setForegroundTintList(pillText);
                        button.setPadding(0, 0, 0, dp(14));
                    }
                    attachControlFocusEffect(button);
                }
            }
            if (bottomControls instanceof FrameLayout && !isLiveSource()) {
                FrameLayout.LayoutParams transportParams = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER);
                bottomControls.addView(transportControls, transportParams);
            }
        }
        View backdrop = playerView.findViewById(androidx.media3.ui.R.id.exo_controls_background);
        if (backdrop != null) backdrop.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        if (playPauseControl != null) playPauseControl.setOnClickListener(v -> {
            if (player == null) return;
            togglePlayback();
            playerView.showController();
        });
        playerView.setShowPreviousButton(false);
        playerView.setShowNextButton(false);
        addQuickSelectionControls();
        updateControlsForContentType();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void updateControlsForContentType() {
        boolean live = isLiveSource();
        View time = playerView.findViewById(androidx.media3.ui.R.id.exo_time);
        View progress = playerView.findViewById(androidx.media3.ui.R.id.exo_progress);
        View position = playerView.findViewById(androidx.media3.ui.R.id.exo_position);
        View duration = playerView.findViewById(androidx.media3.ui.R.id.exo_duration);
        if (time != null) time.setVisibility(live ? View.GONE : View.VISIBLE);
        if (progress != null) progress.setVisibility(live ? View.GONE : View.VISIBLE);
        if (position != null) position.setVisibility(live ? View.GONE : View.VISIBLE);
        if (duration != null) duration.setVisibility(live ? View.GONE : View.VISIBLE);
        View transport = transportControls != null
                ? transportControls
                : playerView.findViewById(androidx.media3.ui.R.id.exo_center_controls);
        if (transport instanceof ViewGroup) {
            ViewGroup buttons = (ViewGroup) transport;
            for (int i = 0; i < buttons.getChildCount(); i++) {
                View button = buttons.getChildAt(i);
                button.setVisibility(!live || button == playPauseControl ? View.VISIBLE : View.GONE);
            }
        }
    }

    private boolean hasSubtitleTracks() {
        return player != null
                && player.isCommandAvailable(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS)
                && player.getCurrentTracks().isTypeSupported(C.TRACK_TYPE_TEXT);
    }

    private boolean hasMultipleAudioTracks() {
        if (player == null || !player.isCommandAvailable(Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS)) {
            return false;
        }
        int supportedCount = 0;
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_AUDIO) continue;
            for (int i = 0; i < group.length; i++) {
                if (group.isTrackSupported(i)) {
                    supportedCount++;
                    if (supportedCount >= 2) return true;
                }
            }
        }
        return false;
    }

    private void addQuickSelectionControls() {
        if (!(bottomControls instanceof FrameLayout)) return;
        boolean live = isLiveSource();
        boolean showChannels = live && !liveChannels.isEmpty();
        boolean showEpisodes = !live && (episodic || episodes.size() > 1);
        boolean showSource = !live && episodeIndex >= 0 && episodeIndex < episodes.size()
                && episodes.get(episodeIndex).size() > 1;
        boolean showSubtitles = hasSubtitleTracks();
        boolean showAudio = hasMultipleAudioTracks();
        String signature = live + "|" + showChannels + "|" + showEpisodes + "|"
                + showSource + "|" + showSubtitles + "|" + showAudio;

        View oldGroup = null;
        for (int i = 0; i < bottomControls.getChildCount(); i++) {
            View child = bottomControls.getChildAt(i);
            if ("quick-selection-group".equals(child.getTag())) {
                oldGroup = child;
                break;
            }
        }
        if (oldGroup != null && signature.equals(lastQuickControlsSignature)) return;

        View focusedView = getCurrentFocus();
        String focusedTag = null;
        View focusedTransport = null;
        if (transportControls != null && transportControls.hasFocus()) {
            focusedTransport = focusedView;
        } else if (oldGroup != null && oldGroup.hasFocus() && focusedView != null
                && focusedView.getTag() instanceof String) {
            focusedTag = (String) focusedView.getTag();
        }

        if (oldGroup != null) bottomControls.removeView(oldGroup);
        lastQuickControlsSignature = signature;

        LinearLayout group = new LinearLayout(this);
        group.setTag("quick-selection-group");
        group.setOrientation(LinearLayout.HORIZONTAL);
        group.setGravity(Gravity.CENTER_VERTICAL);
        group.setClipChildren(false);
        group.setClipToPadding(false);
        FrameLayout.LayoutParams groupParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                live ? Gravity.CENTER : Gravity.END | Gravity.CENTER_VERTICAL);
        if (!live) groupParams.rightMargin = dp(12);

        if (live) {
            if (transportControls != null) {
                if (transportControls.getParent() instanceof ViewGroup) {
                    ((ViewGroup) transportControls.getParent()).removeView(transportControls);
                }
                LinearLayout.LayoutParams transportParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
                transportControls.setLayoutParams(transportParams);
                group.addView(transportControls);
            }
            if (showChannels) {
                liveChannelButton = createPillButton(group, "btn-channels", R.drawable.ic_select_content,
                        R.string.player_btn_channels, R.string.live_channels, this::showLiveChannels);
            } else {
                liveChannelButton = null;
            }
            if (showSubtitles) {
                createIconButton(group, "btn-subtitles", R.drawable.ic_subtitles,
                        R.string.playback_subtitles, () -> showSubtitleMenu(0));
            }
            if (showAudio) {
                createIconButton(group, "btn-audio", R.drawable.ic_audio_track,
                        R.string.playback_audio, () -> showAudioTrackDialog(null));
            }
        } else {
            if (transportControls != null && transportControls.getParent() != bottomControls) {
                if (transportControls.getParent() instanceof ViewGroup) {
                    ((ViewGroup) transportControls.getParent()).removeView(transportControls);
                }
                FrameLayout.LayoutParams transportParams = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER);
                bottomControls.addView(transportControls, transportParams);
            }
            if (showEpisodes) {
                createPillButton(group, "btn-episodes", R.drawable.ic_select_content,
                        R.string.player_btn_episodes, R.string.choose_episode, () -> showEpisodes(false));
            }
            if (showSource) {
                createPillButton(group, "btn-source", R.drawable.ic_select_source,
                        R.string.player_btn_source, R.string.choose_stream, this::showServers);
            }
            if (showSubtitles) {
                createIconButton(group, "btn-subtitles", R.drawable.ic_subtitles,
                        R.string.playback_subtitles, () -> showSubtitleMenu(0));
            }
            if (showAudio) {
                createIconButton(group, "btn-audio", R.drawable.ic_audio_track,
                        R.string.playback_audio, () -> showAudioTrackDialog(null));
            }
            createIconButton(group, "btn-settings", android.R.drawable.ic_menu_preferences,
                    R.string.playback_settings, () -> showPlaybackSettings(0));
        }
        bottomControls.addView(group, groupParams);

        if (focusedTransport != null) {
            focusedTransport.requestFocus();
        } else if (focusedTag != null) {
            View target = group.findViewWithTag(focusedTag);
            if (target != null) target.requestFocus();
            else if (playPauseControl != null) playPauseControl.requestFocus();
        }
    }

    private View createPillButton(LinearLayout group, String tag, int iconRes, int labelRes,
                                  int descriptionRes, Runnable action) {
        TextView button = new TextView(this);
        ColorStateList pillText = getColorStateList(R.color.pill_text);
        button.setTag(tag);
        button.setText(labelRes);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(pillText);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setBackgroundResource(R.drawable.player_control_bg);
        button.setPadding(dp(14), 0, dp(14), 0);
        Drawable icon = getDrawable(iconRes);
        if (icon != null) {
            icon = icon.mutate();
            int size = dp(20);
            icon.setBounds(0, 0, size, size);
            button.setCompoundDrawablesRelative(icon, null, null, null);
            button.setCompoundDrawablePadding(dp(7));
            button.setCompoundDrawableTintList(pillText);
        }
        button.setContentDescription(getString(descriptionRes));
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        button.setClickable(true);
        button.setOnClickListener(v -> {
            if (playerDialog == null) action.run();
        });
        attachControlFocusEffect(button);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(46));
        params.leftMargin = dp(3);
        params.rightMargin = dp(3);
        group.addView(button, params);
        return button;
    }

    private View createIconButton(LinearLayout group, String tag, int icon, int description, Runnable action) {
        ImageButton button = new ImageButton(this);
        button.setTag(tag);
        button.setImageResource(icon);
        button.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        button.setPadding(dp(10), dp(10), dp(10), dp(10));
        button.setBackgroundResource(R.drawable.player_control_bg);
        button.setContentDescription(getString(description));
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        button.setClickable(true);
        button.setImageTintList(getColorStateList(R.color.pill_text));
        button.setOnClickListener(v -> {
            if (playerDialog == null) action.run();
        });
        attachControlFocusEffect(button);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(46), dp(46));
        params.leftMargin = dp(3);
        params.rightMargin = dp(3);
        group.addView(button, params);
        return button;
    }

    private void createLiveChannelDrawer() {
        FrameLayout content = findViewById(android.R.id.content);
        liveChannelPanel = new FrameLayout(this);
        liveChannelPanel.setVisibility(View.GONE);
        liveChannelPanel.setFocusable(false);
        liveChannelPanel.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        // Frosted-glass treatment: translucent cool-blue surface with a subtle glass edge.
        // Keep the video visible beneath the drawer instead of using an opaque panel.
        android.graphics.drawable.GradientDrawable glass = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {0xA6294058, 0x8C17283B, 0xA6294058});
        glass.setCornerRadius(dp(18));
        glass.setStroke(dp(1), 0x66D7ECFF);
        liveChannelPanel.setBackground(glass);
        int width = Math.round(360 * getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                width, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START | Gravity.CENTER_VERTICAL);
        panelParams.topMargin = Math.round(24 * getResources().getDisplayMetrics().density);
        panelParams.bottomMargin = Math.round(24 * getResources().getDisplayMetrics().density);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setFocusable(false);
        liveChannelRows = new LinearLayout(this);
        liveChannelRows.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(18 * getResources().getDisplayMetrics().density);
        liveChannelRows.setPadding(padding, padding, padding, padding);
        scroll.addView(liveChannelRows, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        liveChannelPanel.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(liveChannelPanel, panelParams);
        renderLiveChannelRows();
    }

    private void reloadLiveChannels() {
        IO.execute(() -> {
            try {
                List<SourceConfig.MediaItem> fetched = SourceConfig.fetchItems(source, 1);
                LiveChannelStore.put(source.id, fetched);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    liveChannels = new ArrayList<>(fetched);
                    renderLiveChannelRows();
                    addQuickSelectionControls();
                    if (liveChannelDrawerOpen) {
                        liveChannelPanel.post(() -> focusLiveChannelCell(liveChannelFocusIndex));
                    }
                });
            } catch (Exception ignored) {
                // Keep the current stream usable even if the channel list cannot be reloaded.
            }
        });
    }

    private void renderLiveChannelRows() {
        if (liveChannelRows == null) return;
        liveChannelRows.removeAllViews();
        for (int i = 0; i < liveChannels.size(); i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(10);
            liveChannelRows.addView(row, rowParams);
            for (int column = 0; column < 3 && i + column < liveChannels.size(); column++) {
                final int cellIndex = i + column;
                SourceConfig.MediaItem channel = liveChannels.get(cellIndex);
                boolean active = item != null && item.id.equals(channel.id);
                LinearLayout cell = new LinearLayout(this);
                cell.setTag(cellIndex);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(5), dp(7), dp(5), dp(7));
                cell.setFocusable(true);
                cell.setFocusableInTouchMode(true);
                cell.setClickable(true);
                cell.setBackgroundColor(active ? 0xFF29445F : 0xFF1D2A3A);
                cell.setContentDescription(channel.title);
                cell.setOnFocusChangeListener((view, focused) -> {
                    if (focused) liveChannelFocusIndex = cellIndex;
                    view.setBackgroundColor(focused ? 0xFF426B91 : active ? 0xFF29445F : 0xFF1D2A3A);
                });

                android.widget.ImageView logo = new android.widget.ImageView(this);
                logo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                logo.setAdjustViewBounds(false);
                logo.setContentDescription(channel.title);
                LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(62));
                cell.addView(logo, logoParams);
                ImageLoader.load(logo, channel.poster, true);

                TextView name = new TextView(this);
                name.setText(channel.title == null || channel.title.trim().isEmpty()
                        ? "TV" : channel.title.trim());
                name.setTextColor(0xFFFFFFFF);
                name.setTextSize(12);
                name.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
                name.setGravity(Gravity.CENTER);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                name.setPadding(0, dp(5), 0, 0);
                cell.addView(name, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                if (active) {
                    name.setText("▶ " + name.getText());
                }
                cell.setOnClickListener(v -> selectLiveChannel(channel));
                LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cellParams.leftMargin = dp(3);
                cellParams.rightMargin = dp(3);
                row.addView(cell, cellParams);
            }
        }
    }

    private void showLiveChannels() {
        if (!isLiveSource() || liveChannelDrawerOpen || liveChannels.isEmpty()) return;
        liveChannelDrawerOpen = true;
        playerView.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        playerView.setFocusable(false);
        playerView.setControllerShowTimeoutMs(0);
        playerView.showController();
        liveChannelPanel.setVisibility(View.VISIBLE);
        renderLiveChannelRows();
        int selected = 0;
        for (int i = 0; i < liveChannels.size(); i++) {
            if (item != null && item.id.equals(liveChannels.get(i).id)) {
                selected = i;
                break;
            }
        }
        liveChannelFocusIndex = selected;
        liveChannelPanel.post(() -> focusLiveChannelCell(liveChannelFocusIndex));
    }

    private void focusLiveChannelCell(int index) {
        if (!liveChannelDrawerOpen || liveChannelRows == null
                || liveChannelRows.getChildCount() == 0 || liveChannels.isEmpty()) return;
        int target = Math.max(0, Math.min(index, liveChannels.size() - 1));
        liveChannelFocusIndex = target;
        int rowIndex = target / 3;
        if (rowIndex < 0 || rowIndex >= liveChannelRows.getChildCount()) return;
        View row = liveChannelRows.getChildAt(rowIndex);
        if (row instanceof ViewGroup) {
            ViewGroup rowGroup = (ViewGroup) row;
            int colIndex = target % 3;
            if (colIndex >= 0 && colIndex < rowGroup.getChildCount()) {
                View cell = rowGroup.getChildAt(colIndex);
                if (cell != null) {
                    cell.requestFocus();
                    cell.requestRectangleOnScreen(
                            new android.graphics.Rect(0, -dp(12), cell.getWidth(), cell.getHeight() + dp(12)),
                            false);
                }
            }
        }
    }

    private boolean isFocusInsideLiveChannelDrawer() {
        View current = getCurrentFocus();
        while (current != null) {
            if (current == liveChannelPanel) return true;
            if (!(current.getParent() instanceof View)) break;
            current = (View) current.getParent();
        }
        return false;
    }

    private int focusedLiveChannelIndex() {
        View current = getCurrentFocus();
        if (current != null && isFocusInsideLiveChannelDrawer() && current.getTag() instanceof Integer) {
            return (Integer) current.getTag();
        }
        return liveChannelFocusIndex;
    }

    private void moveLiveChannelFocus(TvUiPolicy.GridDirection direction) {
        int current = focusedLiveChannelIndex();
        int next = TvUiPolicy.nextBoundedGridIndex(current, liveChannels.size(), 3, direction);
        if (next >= 0) focusLiveChannelCell(next);
    }

    private static TvUiPolicy.GridDirection gridDirectionForKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return TvUiPolicy.GridDirection.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return TvUiPolicy.GridDirection.RIGHT;
            case KeyEvent.KEYCODE_DPAD_UP: return TvUiPolicy.GridDirection.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return TvUiPolicy.GridDirection.DOWN;
            default: return null;
        }
    }

    private void closeLiveChannels() {
        if (!liveChannelDrawerOpen) return;
        liveChannelDrawerOpen = false;
        liveChannelPanel.setVisibility(View.GONE);
        playerView.setFocusable(true);
        playerView.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        playerView.setControllerShowTimeoutMs(5_000);
        playerView.showController();
        if (liveChannelButton != null && liveChannelButton.getVisibility() == View.VISIBLE) {
            liveChannelButton.requestFocus();
            liveChannelButton.post(() -> {
                if (!liveChannelDrawerOpen && liveChannelButton != null
                        && liveChannelButton.getVisibility() == View.VISIBLE) {
                    liveChannelButton.requestFocus();
                }
            });
        } else {
            playerView.requestFocus();
        }
    }

    private void selectLiveChannel(SourceConfig.MediaItem channel) {
        if (channel == null || (item != null && item.id.equals(channel.id))) {
            closeLiveChannels();
            return;
        }
        item = channel;
        renderLiveChannelRows();
        closeLiveChannels();
        startLink(new SourceConfig.StreamLink(channel.title, channel.directStreamUrl), 0L, true);
        playerView.showController();
        if (liveChannelButton != null) liveChannelButton.requestFocus();
    }

    private void revealControls(boolean focusLast) {
        playerView.showController();
        View target = null;
        if (focusLast && bottomControls != null && bottomControls.getChildCount() > 0) {
            target = bottomControls.getChildAt(bottomControls.getChildCount() - 1);
        } else if (playPauseControl != null) {
            target = playPauseControl;
        }
        if (target != null) target.requestFocus();
    }

    private boolean openQuickContentSelection() {
        if (isLiveSource()) {
            if (liveChannels.isEmpty()) return false;
            showLiveChannels();
            return true;
        }
        if (episodic || episodes.size() > 1) {
            if (episodes.isEmpty() || playerDialog != null) return false;
            showEpisodes(false);
            return true;
        }
        return false;
    }

    private boolean controlsVisible() {
        return playerView != null && playerView.isControllerFullyVisible();
    }

    private boolean bottomControlsHaveFocus() {
        return controlsVisible() && bottomControls != null && bottomControls.hasFocus();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (isFinishing() || playerView == null) return;
        started = true;
        if (currentLink != null) {
            startLink(currentLink, savedPosition, playWhenReady);
        } else if (!episodes.isEmpty()) {
            openInitialSelection();
        } else if (!resolving) {
            resolve();
        }
    }

    private void resolve() {
        resolving = true;
        playerStatus.setText(R.string.loading);
        playerStatus.setVisibility(View.VISIBLE);
        IO.execute(() -> {
            try {
                SourceConfig.DetailResult result = SourceConfig.fetchDetail(source, item);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    resolving = false;
                    item = new SourceConfig.MediaItem(item.sourceId, item.id, result.title,
                            result.poster, result.summary, item.directStreamUrl);
                    episodic = result.episodic;
                    episodes.addAll(SourceConfig.groupEpisodes(result.links));
                    addQuickSelectionControls();
                    if (started) openInitialSelection();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    resolving = false;
                    if (started && !isFinishing()) showPlaybackError();
                });
            }
        });
    }

    private void openInitialSelection() {
        if (playerDialog != null) return;
        if (episodes.isEmpty()) {
            showPlaybackError();
            return;
        }
        if (restoredEpisode != null) {
            for (int i = 0; i < episodes.size(); i++) {
                if (episodes.get(i).get(0).episodeKey.equals(restoredEpisode)) {
                    episodeIndex = i;
                    addQuickSelectionControls();
                    for (SourceConfig.StreamLink link : episodes.get(i)) {
                        if (link.server.equals(restoredServer)) {
                            startLink(link, savedPosition, playWhenReady);
                            return;
                        }
                    }
                    openEpisode(i);
                    return;
                }
            }
        }
        if (episodic || episodes.size() > 1) {
            playerStatus.setVisibility(View.GONE);
            showEpisodes(true);
        } else {
            openEpisode(0);
        }
    }

    private String serverPreference() {
        return "play_server_" + source.providerId;
    }

    private SourceConfig.StreamLink preferredLink(List<SourceConfig.StreamLink> links) {
        String server = legacyPrefs().getString(serverPreference(), "");
        for (SourceConfig.StreamLink link : links) if (link.server.equals(server)) return link;
        for (SourceConfig.StreamLink link : links) if (!link.embedded) return link;
        return links.get(0);
    }

    private void openEpisode(int index) {
        saveProgress();
        clearNextEpisode();
        episodeIndex = index;
        addQuickSelectionControls();
        SourceConfig.StreamLink link = preferredLink(episodes.get(index));
        startLink(link, resumePosition(link), true);
    }

    private long resumePosition(SourceConfig.StreamLink link) {
        if (!trackHistory) return 0;
        WatchHistory.Entry entry = WatchHistory.find(this, item);
        if (entry != null) {
            for (SourceConfig.StreamLink alternative : episodes.get(episodeIndex)) {
                if (entry.episode.equals(alternative.label)) return entry.position;
            }
        }
        return WatchHistory.canResumeLegacy(this, item)
                ? legacyPrefs().getLong(KEY_RESUME_PREFIX + link.url.hashCode(), 0L) : 0L;
    }

    private void startLink(SourceConfig.StreamLink link, long position, boolean autoplay) {
        if (link.embedded) {
            startActivity(new Intent(this, EmbedActivity.class).setData(android.net.Uri.parse(link.url)));
            finish();
            return;
        }
        currentLink = link;
        if (isLiveSource()) {
            livePlaybackGeneration++;
            handler.removeCallbacks(liveWatchdog);
            if (liveRecoveryRunnable != null) handler.removeCallbacks(liveRecoveryRunnable);
            liveRecoveryRunnable = null;
            // Re-arm player-owned timers after invalidating any retry from the previous channel.
            liveWatchdogStarted = false;
            liveRecoveryCount = 0;
            liveRecoveryInProgress = false;
            liveRecoveryExhausted = false;
            liveBufferingSince = 0L;
            liveHasReachedReady = false;
            liveNotPlayingSince = 0L;
            liveRecoveryStartedAt = 0L;
            liveRecoveryBufferGraceUntil = 0L;
            liveStableSince = 0L;
            liveReadySince = 0L;
        }
        savedPosition = position;
        completed = false;
        playbackReady = false;
        lastSkippedTarget = -1L;
        lastSavedAt = SystemClock.elapsedRealtime();
        playerStatus.setVisibility(View.GONE);
        if (player == null) {
            player = new ExoPlayer.Builder(this)
                    .setSeekBackIncrementMs(10_000L)
                    .setSeekForwardIncrementMs(10_000L)
                    .build();
            playerView.setPlayer(player);
            player.addListener(new Player.Listener() {
                @Override public void onPlaybackStateChanged(int state) {
                    if (state == Player.STATE_READY) {
                        playbackReady = true;
                        if (isLiveSource()) {
                            liveHasReachedReady = true;
                            liveReadySince = SystemClock.elapsedRealtime();
                            liveStableSince = 0L;
                        }
                        if (isLiveSource() && player != null && player.getPlayWhenReady()) {
                            lastLivePositionMs = player.getCurrentPosition();
                            lastLiveProgressAt = SystemClock.elapsedRealtime();
                        }
                    }
                    if (state == Player.STATE_ENDED) finishPlayback();
                    updatePauseIndicator();
                }
                @Override public void onPlayWhenReadyChanged(boolean ready, int reason) {
                    if (isLiveSource()) {
                        if (ready) {
                            liveNotPlayingSince = 0L;
                            liveReadySince = SystemClock.elapsedRealtime();
                            liveStableSince = 0L;
                            lastLivePositionMs = player == null ? -1L : player.getCurrentPosition();
                            lastLiveProgressAt = SystemClock.elapsedRealtime();
                            startLiveWatchdog();
                        } else {
                            // Cancel a pending recovery when the user pauses. Resuming later
                            // must not trigger a stale retry that was queued before the pause.
                            if (liveRecoveryRunnable != null || liveRecoveryInProgress) {
                                if (liveRecoveryRunnable != null) handler.removeCallbacks(liveRecoveryRunnable);
                                liveRecoveryRunnable = null;
                                // Also invalidate an M3U refresh already running on the IO executor.
                                livePlaybackGeneration++;
                            }
                            liveRecoveryInProgress = false;
                            liveRecoveryCount = 0;
                            liveNotPlayingSince = 0L;
                            liveBufferingSince = 0L;
                        }
                    }
                    updatePauseIndicator();
                }
                @Override public void onPositionDiscontinuity(Player.PositionInfo oldPosition,
                        Player.PositionInfo newPosition, int reason) {
                    if (completed && reason == Player.DISCONTINUITY_REASON_SEEK
                            && hasFixedDuration()
                            && newPosition.positionMs < player.getDuration()) {
                        completed = false;
                        clearNextEpisode();
                        updatePauseIndicator();
                    }
                }
                @Override public void onTracksChanged(Tracks tracks) {
                    addQuickSelectionControls();
                }
                @Override public void onPlayerError(PlaybackException error) {
                    if (isLiveSource()) {
                        String name = PlaybackException.getErrorCodeName(error.errorCode);
                        String detail = name == null ? "Media3 playback error" : name;
                        boolean behindLiveWindow = false;
                        Throwable cause = error;
                        while (cause != null) {
                            if ("BehindLiveWindowException".equals(cause.getClass().getSimpleName())) {
                                behindLiveWindow = true;
                                break;
                            }
                            cause = cause.getCause();
                        }
                        String code = behindLiveWindow ? "P005"
                                : name != null && name.contains("HTTP") ? "P004"
                                : name != null && (name.contains("NETWORK") || name.contains("TIMEOUT"))
                                    ? "P003" : "P007";
                        if (behindLiveWindow) detail = "HLS live window bị trượt; đồng bộ lại vị trí live";
                        attemptLiveRecovery(code, detail);
                    } else {
                        PlaybackErrorLog.add(PlayerActivity.this, "P007",
                                item == null ? "Nội dung không rõ" : item.title,
                                PlaybackException.getErrorCodeName(error.errorCode), 0, "Lỗi phát VOD");
                        showPlaybackError();
                    }
                }
            });
            handler.removeCallbacks(skipWatcher);
            handler.postDelayed(skipWatcher, 500L);
        }
        player.setMediaItem(MediaItem.fromUri(link.url), position);
        player.prepare();
        player.setPlayWhenReady(autoplay);
        if (isLiveSource() && autoplay) startLiveWatchdog();
        updatePauseIndicator();
    }

    private boolean hasFixedDuration() {
        return player != null && player.isCurrentMediaItemSeekable() && !player.isCurrentMediaItemLive()
                && player.getDuration() > 0;
    }

    private void finishPlayback() {
        if (completed || currentLink == null) return;
        completed = true;
        savedPosition = 0L;
        player.pause();
        clearEpisodeProgress();
        updatePauseIndicator();
        maybeQueueNextEpisode();
    }

    private void clearEpisodeProgress() {
        if (!trackHistory || currentLink == null) return;
        WatchHistory.Entry progress = WatchHistory.find(this, item);
        SharedPreferences.Editor legacy = legacyPrefs().edit();
        for (SourceConfig.StreamLink alternative : episodes.get(episodeIndex)) {
            if (progress != null && alternative.label.equals(progress.episode)) {
                WatchHistory.complete(this, item, progress.episode);
            }
            legacy.remove(KEY_RESUME_PREFIX + alternative.url.hashCode());
        }
        legacy.apply();
    }

    private void saveWhenLeaving() {
        if (trackHistory && playbackReady && !completed && hasFixedDuration()) {
            long position = player.getCurrentPosition();
            long duration = player.getDuration();
            if (PlaybackEnd.reachedEnd(position, duration) || PlaybackEnd.withinCredits(position, duration)) {
                clearEpisodeProgress();
                return;
            }
        }
        saveProgress();
    }

    private void updatePauseIndicator() {
        pauseIndicator.setVisibility(player != null && playbackReady && !completed
                && !player.getPlayWhenReady() && playerDialog == null ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (currentLink != null) {
            state.putString("episode", currentLink.episodeKey);
            state.putString("server", currentLink.server);
        }
        state.putLong("position", player == null || completed ? savedPosition : player.getCurrentPosition());
        state.putBoolean("playWhenReady", player == null ? playWhenReady : player.getPlayWhenReady());
    }

    private SharedPreferences legacyPrefs() {
        return getSharedPreferences(SourceConfig.PREFS, MODE_PRIVATE);
    }

    private void saveProgress() {
        if (!trackHistory || currentLink == null || player == null || !playbackReady || completed
                || !player.isCurrentMediaItemSeekable()) return;
        long position = player.getCurrentPosition();
        WatchHistory.Entry previous = WatchHistory.find(this, item);
        if (position >= MIN_RESUME_MS || (previous != null && currentLink.label.equals(previous.episode))) {
            WatchHistory.save(this, item, currentLink.label, position);
            legacyPrefs().edit().remove(KEY_RESUME_PREFIX + currentLink.url.hashCode()).apply();
        }
    }

    @Override
    public void onBackPressed() {
        if (liveChannelDrawerOpen) {
            closeLiveChannels();
            return;
        }
        if (cancelNextEpisode()) return;
        // Back first dismisses the visible player controls. Exiting still requires
        // the existing two-press confirmation after the controls are hidden.
        if (controlsVisible()) {
            backDeadline = 0L;
            playerView.hideController();
            playerView.requestFocus();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now < backDeadline) {
            finish();
        } else {
            backDeadline = now + 2_000L;
            showBanner(getString(R.string.playback_back_again), 2_000L);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN && code != KeyEvent.KEYCODE_BACK) backDeadline = 0;
        boolean select = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER;
        if (liveChannelDrawerOpen) {
            if (code == KeyEvent.KEYCODE_BACK
                    || code == KeyEvent.KEYCODE_VOLUME_UP
                    || code == KeyEvent.KEYCODE_VOLUME_DOWN
                    || code == KeyEvent.KEYCODE_VOLUME_MUTE) {
                return super.dispatchKeyEvent(event);
            }
            TvUiPolicy.GridDirection direction = gridDirectionForKey(code);
            if (direction != null) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    moveLiveChannelFocus(direction);
                }
                return true;
            }
            if (select || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && !isFocusInsideLiveChannelDrawer()) {
                    focusLiveChannelCell(liveChannelFocusIndex);
                }
                return super.dispatchKeyEvent(event);
            }
            return true;
        }
        if (playerDialog != null) return super.dispatchKeyEvent(event);
        if (player != null && (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {
            if (!controlsVisible()) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    if (code == KeyEvent.KEYCODE_DPAD_UP && openQuickContentSelection()) {
                        // UP opens the relevant content list directly while controls are hidden.
                    } else {
                        revealControls(code == KeyEvent.KEYCODE_DPAD_DOWN);
                    }
                }
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (player != null && controlsVisible()
                && (select || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            return super.dispatchKeyEvent(event);
        }
        if (player != null && select) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) selectHeld = false;
                else if (!selectHeld && (event.isLongPress()
                        || event.getEventTime() - event.getDownTime() >= 500L)) {
                    selectHeld = true;
                    showPlaybackSettings();
                }
            } else if (event.getAction() == KeyEvent.ACTION_UP && !selectHeld && !event.isCanceled()) {
                togglePlayback();
            }
            return true;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && player != null) {
            if (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_SETTINGS) {
                if (event.getRepeatCount() == 0) showPlaybackSettings();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_MEDIA_REWIND) {
                seekRelative(-10_000L);
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                seekRelative(10_000L);
                return true;
            }
            if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                if (event.getRepeatCount() == 0) togglePlayback();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean selectHeld;
    private void togglePlayback() {
        if (cancelNextEpisode()) return;
        if (completed && !player.isCurrentMediaItemSeekable()) return;
        if (completed) {
            clearNextEpisode();
            completed = false;
            player.seekTo(0);
            player.play();
        } else if (player.getPlayWhenReady()) {
            player.pause();
        } else {
            player.play();
        }
    }

    private void seekRelative(long delta) {
        if (!player.isCurrentMediaItemSeekable()) return;
        long position = Math.max(0L, player.getCurrentPosition() + delta);
        long duration = player.getDuration();
        if (duration != C.TIME_UNSET) position = Math.min(position, duration);
        player.seekTo(position);
        showBanner(SkipRanges.formatClock(position));
    }

    private void showPlaybackSettings() {
        showPlaybackSettings(0);
    }

    private void showPlaybackSettings(int focusIndex) {
        if (player == null || playerDialog != null) return;
        backDeadline = 0;
        clearNextEpisode();
        List<CharSequence> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (!isLiveSource() && player.isCommandAvailable(Player.COMMAND_SET_SPEED_AND_PITCH)) {
            int idx = labels.size();
            labels.add(getString(R.string.playback_speed_item,
                    TvUiPolicy.formatSpeed(player.getPlaybackParameters().speed)));
            actions.add(() -> showPlaybackSpeed(idx));
        }
        if (player.isCurrentMediaItemSeekable()) {
            int idx = labels.size();
            labels.add(getString(R.string.skip_provider_title, source.providerName));
            actions.add(() -> showSkipRangesMenu(0, idx));
        }
        if (episodes.size() > 1) {
            int idx = labels.size();
            boolean enabled = legacyPrefs().getBoolean(AUTO_NEXT, true);
            labels.add(getString(enabled ? R.string.auto_next_on : R.string.auto_next_off));
            actions.add(() -> {
                legacyPrefs().edit().putBoolean(AUTO_NEXT, !enabled).apply();
                Toast.makeText(this, !enabled ? R.string.auto_next_on : R.string.auto_next_off,
                        Toast.LENGTH_SHORT).show();
                showPlaybackSettings(idx);
            });
        }
        if (player.isCurrentMediaItemSeekable()) {
            labels.add(getString(R.string.play_from_start));
            actions.add(() -> {
                completed = false;
                player.seekTo(0);
                player.play();
                saveProgress();
            });
        }
        if (labels.isEmpty()) return;
        openMenu(R.string.playback_settings, labels.toArray(new CharSequence[0]), -1, focusIndex,
                choice -> actions.get(choice).run(), null);
    }

    private void showSubtitleMenu(int focusIndex) {
        if (player == null || playerDialog != null) return;
        CharSequence[] options = {
                getString(R.string.subtitle_choose_track),
                getString(R.string.subtitle_size_item, subtitlePresetLabel(currentSubtitlePreset()))
        };
        openMenu(R.string.playback_subtitles, options, -1, focusIndex, choice -> {
            if (choice == 0) {
                watchDialog(new TrackSelectionDialogBuilder(
                        this, getString(R.string.playback_subtitles), player, C.TRACK_TYPE_TEXT)
                        .setShowDisableOption(true)
                        .build(), () -> showSubtitleMenu(0));
            } else {
                showSubtitleSizeMenu(1);
            }
        }, null);
    }

    private void showSubtitleSizeMenu(int returnIndex) {
        if (player == null || playerDialog != null) return;
        CharSequence[] labels = {
                getString(R.string.subtitle_size_system),
                getString(R.string.subtitle_size_small),
                getString(R.string.subtitle_size_medium),
                getString(R.string.subtitle_size_large),
                getString(R.string.subtitle_size_xlarge),
                getString(R.string.subtitle_size_xxlarge)
        };
        int current = currentSubtitlePreset();
        openMenu(R.string.subtitle_size_title, labels, current, current, choice -> {
            legacyPrefs().edit().putInt(KEY_SUBTITLE_SIZE, choice).apply();
            applySubtitleSize();
            showSubtitleMenu(returnIndex);
        }, () -> showSubtitleMenu(returnIndex));
    }

    private void showAudioTrackDialog(Runnable cancel) {
        if (player == null || playerDialog != null || !hasMultipleAudioTracks()) return;
        watchDialog(new TrackSelectionDialogBuilder(
                this,
                getString(androidx.media3.ui.R.string.exo_track_selection_title_audio),
                player,
                C.TRACK_TYPE_AUDIO)
                .setAllowAdaptiveSelections(true)
                .build(), cancel);
    }

    private void openMenu(int title, CharSequence[] options, int selected,
                          java.util.function.IntConsumer action, Runnable cancel) {
        openMenu(title, options, selected, Math.max(0, selected), action, cancel);
    }

    private void openMenu(int title, CharSequence[] options, int selected, int focusIndex,
                          java.util.function.IntConsumer action, Runnable cancel) {
        Dialog[] ref = new Dialog[1];
        Dialog dialog = TvMenu.show(this, title, options, selected, focusIndex, choice -> {
            if (playerDialog == ref[0]) playerDialog = null;
            action.accept(choice);
        });
        ref[0] = dialog;
        watchDialog(dialog, cancel);
    }

    private void watchDialog(Dialog dialog, Runnable cancel) {
        if (dialog == null) return;
        playerDialog = dialog;
        boolean[] cancelled = {false};
        if (cancel != null) {
            dialog.setOnCancelListener(view -> cancelled[0] = true);
        }
        dialog.setOnDismissListener(view -> {
            if (playerDialog == dialog) playerDialog = null;
            updatePauseIndicator();
            if (cancelled[0] && cancel != null && !isFinishing() && !isDestroyed()) {
                cancel.run();
            }
        });
        if (!dialog.isShowing()) dialog.show();
        if (cancel != null && dialog instanceof AlertDialog) {
            View negative = ((AlertDialog) dialog).getButton(AlertDialog.BUTTON_NEGATIVE);
            if (negative != null) negative.setOnClickListener(v -> dialog.cancel());
        }
        updatePauseIndicator();
    }

    private void showEpisodes(boolean initial) {
        List<String> labels = new ArrayList<>(episodes.size());
        int focus = episodeIndex;
        WatchHistory.Entry previous = trackHistory ? WatchHistory.find(this, item) : null;
        for (int i = 0; i < episodes.size(); i++) {
            List<SourceConfig.StreamLink> group = episodes.get(i);
            String label = group.get(0).episodeName;
            if (initial && previous != null) {
                for (SourceConfig.StreamLink link : group) {
                    if (previous.episode.equals(link.label)) {
                        label = getString(R.string.episode_resume_at, label,
                                SkipRanges.formatClock(previous.position));
                        focus = i;
                        break;
                    }
                }
            }
            labels.add(label);
        }
        Dialog dialog = EpisodeGridDialog.show(this, labels, focus, this::openEpisode);
        watchDialog(dialog, initial ? this::finish : null);
    }

    private void showServers() {
        List<SourceConfig.StreamLink> available = episodes.get(episodeIndex);
        CharSequence[] labels = new CharSequence[available.size()];
        for (int i = 0; i < labels.length; i++) {
            SourceConfig.StreamLink link = available.get(i);
            labels[i] = link.server.isEmpty() ? link.label : link.server;
        }
        openMenu(R.string.choose_stream, labels, available.indexOf(currentLink), choice -> {
            SourceConfig.StreamLink link = available.get(choice);
            if (link == currentLink) return;
            long position = player == null ? 0L : player.getCurrentPosition();
            boolean autoplay = player == null || player.getPlayWhenReady();
            saveProgress();
            legacyPrefs().edit().putString(serverPreference(), link.server).apply();
            startLink(link, position, autoplay);
        }, null);
    }

    private void showPlaybackSpeed(int settingsReturnIndex) {
        float[] speeds = TvUiPolicy.PLAYBACK_SPEEDS;
        CharSequence[] labels = new CharSequence[speeds.length];
        float current = player.getPlaybackParameters().speed;
        int active = -1;
        for (int i = 0; i < speeds.length; i++) {
            labels[i] = TvUiPolicy.formatSpeed(speeds[i]);
            if (Math.abs(speeds[i] - current) < 0.01f) active = i;
        }
        openMenu(androidx.media3.ui.R.string.exo_controls_playback_speed, labels,
                active, active >= 0 ? active : 1,
                choice -> player.setPlaybackSpeed(speeds[choice]),
                () -> showPlaybackSettings(settingsReturnIndex));
    }

    private void showSkipRangesMenu(int focusIndex, int settingsReturnIndex) {
        List<SkipRanges.Range> ranges = new ArrayList<>(skipRanges);
        CharSequence[] labels = new CharSequence[ranges.size() + 1];
        labels[0] = getString(R.string.skip_range_add);
        for (int i = 0; i < ranges.size(); i++) {
            SkipRanges.Range range = ranges.get(i);
            labels[i + 1] = getString(R.string.skip_range_label,
                    SkipRanges.formatClock(range.fromMs), SkipRanges.formatClock(range.toMs));
        }
        openMenu(R.string.skip_ranges_btn, labels, -1, focusIndex, choice ->
                watchDialog(SkipRangeEditor.show(this, ranges, choice - 1, player.getCurrentPosition(), updated -> {
                    SourceConfig.saveSkipRangesOverride(this, source.providerId, SkipRanges.formatText(updated));
                    skipRanges = updated;
                    lastSkippedTarget = -1L;
                    Toast.makeText(this, R.string.save, Toast.LENGTH_SHORT).show();
                    handler.post(() -> {
                        if (!isFinishing() && !isDestroyed() && playerDialog == null) {
                            showSkipRangesMenu(0, settingsReturnIndex);
                        }
                    });
                }), () -> showSkipRangesMenu(choice, settingsReturnIndex)),
                () -> showPlaybackSettings(settingsReturnIndex));
    }

    private int nextCountdown;
    private boolean nextEpisodeQueued;
    private final Runnable nextEpisodeTick = new Runnable() {
        @Override public void run() {
            if (!started || !completed) return;
            if (nextCountdown == 0) {
                clearNextEpisode();
                openEpisode(episodeIndex + 1);
            } else {
                playerStatus.setText(getString(R.string.next_episode_countdown, nextCountdown--));
                handler.postDelayed(this, 1_000L);
            }
        }
    };

    private void maybeQueueNextEpisode() {
        if (episodeIndex + 1 >= episodes.size() || !legacyPrefs().getBoolean(AUTO_NEXT, true)
                || playerDialog != null) return;
        nextEpisodeQueued = true;
        nextCountdown = 10;
        playerStatus.setVisibility(View.VISIBLE);
        nextEpisodeTick.run();
    }

    private boolean cancelNextEpisode() {
        if (!nextEpisodeQueued) return false;
        clearNextEpisode();
        showBanner(getString(R.string.next_episode_cancelled));
        return true;
    }

    private void clearNextEpisode() {
        nextEpisodeQueued = false;
        handler.removeCallbacks(nextEpisodeTick);
        if (playerStatus != null) playerStatus.setVisibility(View.GONE);
    }

    private void showPlaybackError() {
        if (playerDialog != null || isFinishing()) return;
        playerStatus.setVisibility(View.GONE);
        boolean hasEpisodeGroup = episodeIndex >= 0 && episodeIndex < episodes.size();
        boolean alternatives = currentLink != null && hasEpisodeGroup && episodes.get(episodeIndex).size() > 1;
        boolean episodeChoice = episodes.size() > 1;
        List<CharSequence> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add(getString(R.string.retry_load));
        actions.add(() -> {
            if (currentLink == null) resolve();
            else startLink(currentLink, player.getCurrentPosition(), true);
        });
        if (alternatives) {
            labels.add(getString(R.string.choose_stream));
            actions.add(this::showServers);
        }
        if (episodeChoice) {
            labels.add(getString(R.string.choose_episode));
            actions.add(() -> showEpisodes(false));
        }
        labels.add(getString(R.string.back_to_detail));
        actions.add(this::finish);
        openMenu(R.string.playback_failed, labels.toArray(new CharSequence[0]), -1,
                choice -> actions.get(choice).run(), this::finish);
    }

    private void showBanner(String text) {
        showBanner(text, 2_500L);
    }

    private void showBanner(String text, long duration) {
        skipBanner.setText(text);
        skipBanner.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideBanner);
        handler.postDelayed(hideBanner, duration);
    }

    private final Runnable hideBanner = () -> {
        if (skipBanner != null) skipBanner.setVisibility(View.GONE);
    };

    @Override
    protected void onPause() {
        saveWhenLeaving();
        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        started = false;
        liveWatchdogStarted = false;
        liveRecoveryInProgress = false;
        liveNotPlayingSince = 0L;
        livePlaybackGeneration++;
        if (liveRecoveryRunnable != null) handler.removeCallbacks(liveRecoveryRunnable);
        liveRecoveryRunnable = null;
        handler.removeCallbacks(liveWatchdog);
        clearNextEpisode();
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            saveWhenLeaving();
            savedPosition = completed ? 0L : player.getCurrentPosition();
            playWhenReady = player.getPlayWhenReady();
            playerView.setPlayer(null);
            player.release();
            player = null;
        }
    }
}
