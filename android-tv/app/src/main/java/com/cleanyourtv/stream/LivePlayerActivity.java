package com.cleanyourtv.stream;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dedicated Live TV playback surface with bounded startup watchdog, ordered candidate failover,
 * and an in-playback RecyclerView channel overlay. Deliberately separate from VOD watch history.
 */
public final class LivePlayerActivity extends Activity {
    public static final String EXTRA_INDEX = "channel_index";
    private static final long BANNER_HIDE_MS = 4_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final StartupWatchdogPolicy startupWatchdogPolicy = new StartupWatchdogPolicy();
    private Runnable startupWatchdogTask;

    private ExoPlayer player;
    private PlayerView playerView;
    private List<LiveChannel> channels = new ArrayList<>();
    private int channelIndex;
    private int candidateIndex;
    private TextView overlay;
    private final Runnable hideBannerTask = () -> {
        if (overlay != null) overlay.setVisibility(View.GONE);
    };
    private LinearLayout channelDrawer;
    private RecyclerView channelDrawerList;
    private DrawerAdapter drawerAdapter;
    private boolean started;
    private boolean playbackReady;
    private boolean released;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        channels = LiveTvActivity.getChannels(this);
        if (channels.isEmpty()) { finish(); return; }
        channelIndex = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_INDEX, 0), channels.size() - 1));

        FrameLayout root = new FrameLayout(this);
        playerView = new PlayerView(this);
        playerView.setUseController(false);
        root.addView(playerView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        overlay = new TextView(this);
        overlay.setTextColor(Color.WHITE);
        overlay.setTextSize(18);
        overlay.setGravity(Gravity.CENTER);
        overlay.setPadding(dp(20), dp(12), dp(20), dp(12));
        overlay.setBackgroundColor(0xAA000000);
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        buildChannelDrawer(root);
        setContentView(root);

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent("QuayPhim-LiveTV/1.0")
                .setConnectTimeoutMs(10_000)
                .setReadTimeoutMs(15_000);
        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_READY) {
                    playbackReady = true;
                    cancelStartupWatchdog();
                    scheduleBannerHide();
                } else if (playbackState == Player.STATE_BUFFERING) {
                    scheduleStartupWatchdog();
                } else if (playbackState == Player.STATE_IDLE) {
                    cancelStartupWatchdog();
                } else if (playbackState == Player.STATE_ENDED) {
                    cancelStartupWatchdog();
                    if (!playbackReady) {
                        playNextCandidate("Luồng kết thúc sớm, đang thử nguồn tiếp theo…");
                    }
                }
            }

            @Override public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
                if (!playWhenReady) cancelStartupWatchdog();
                else scheduleStartupWatchdog();
            }

            @Override public void onPlayerError(PlaybackException error) {
                cancelStartupWatchdog();
                playNextCandidate("Nguồn phát lỗi, đang thử nguồn tiếp theo…");
            }
        });
        started = true;
        playChannel(channelIndex);
    }

    private void buildChannelDrawer(FrameLayout root) {
        channelDrawer = new LinearLayout(this);
        channelDrawer.setOrientation(LinearLayout.VERTICAL);
        channelDrawer.setBackgroundResource(R.drawable.menu_surface);
        channelDrawer.setPadding(dp(12), dp(14), dp(12), dp(14));
        channelDrawer.setVisibility(View.GONE);

        TextView heading = new TextView(this);
        heading.setText("Danh sách kênh (" + channels.size() + ")");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(18);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setPadding(dp(8), 0, dp(8), dp(10));
        channelDrawer.addView(heading);

        channelDrawerList = new RecyclerView(this);
        channelDrawerList.setLayoutManager(new LinearLayoutManager(this));
        drawerAdapter = new DrawerAdapter();
        channelDrawerList.setAdapter(drawerAdapter);
        channelDrawer.addView(channelDrawerList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(360), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
        lp.setMargins(dp(20), dp(20), dp(20), dp(20));
        root.addView(channelDrawer, lp);
    }

    private boolean isDrawerOpen() {
        return channelDrawer != null && channelDrawer.getVisibility() == View.VISIBLE;
    }

    private void openDrawer() {
        if (channelDrawer == null || channels.isEmpty()) return;
        drawerAdapter.notifyDataSetChanged();
        channelDrawer.setVisibility(View.VISIBLE);
        channelDrawerList.scrollToPosition(channelIndex);
        channelDrawerList.post(() -> {
            RecyclerView.ViewHolder holder = channelDrawerList.findViewHolderForAdapterPosition(channelIndex);
            if (holder != null) holder.itemView.requestFocus();
            else channelDrawerList.requestFocus();
        });
    }

    private void closeDrawer() {
        if (channelDrawer != null) channelDrawer.setVisibility(View.GONE);
        if (playerView != null) playerView.requestFocus();
    }

    private void playChannel(int index) {
        if (channels.isEmpty()) return;
        cancelStartupWatchdog();
        channelIndex = (index + channels.size()) % channels.size();
        candidateIndex = 0;
        playbackReady = false;
        LiveChannel channel = channels.get(channelIndex);
        LiveTvState.recordChannel(this, channel.id);
        showBanner(formatChannelHeader(channel) + "  ·  OK: chọn kênh", false);
        if (channel.candidates.isEmpty()) {
            showBanner(formatChannelHeader(channel) + "  ·  Không có luồng direct tương thích", false);
            return;
        }
        playCandidate(channel);
    }

    private void playCandidate(LiveChannel channel) {
        cancelStartupWatchdog();
        if (released || player == null || candidateIndex >= channel.candidates.size()) {
            if (player != null) player.stop();
            showBanner(formatChannelHeader(channel) + "  ·  Không phát được kênh này (OK: chọn kênh khác)", false);
            Toast.makeText(this, "Đã thử hết luồng của kênh này.", Toast.LENGTH_SHORT).show();
            return;
        }
        playbackReady = false;
        LiveChannel.Candidate candidate = channel.candidates.get(candidateIndex);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(candidate.headers.getOrDefault("User-Agent", "QuayPhim-LiveTV/1.0"))
                .setConnectTimeoutMs(10_000)
                .setReadTimeoutMs(15_000)
                .setDefaultRequestProperties(candidate.headers);
        player.setMediaSource(new DefaultMediaSourceFactory(http)
                .createMediaSource(MediaItem.fromUri(candidate.url)));
        player.prepare();
        player.setPlayWhenReady(true);
        scheduleStartupWatchdog();
    }

    private void playNextCandidate(String statusNote) {
        if (channels.isEmpty() || released) return;
        LiveChannel channel = channels.get(channelIndex);
        candidateIndex++;
        if (candidateIndex < channel.candidates.size()) {
            showBanner(formatChannelHeader(channel) + "  ·  " + statusNote, false);
        }
        playCandidate(channel);
    }

    private void scheduleStartupWatchdog() {
        boolean intendingToPlay = player != null && player.getPlayWhenReady();
        if (!StartupWatchdogPolicy.shouldArm(started && !released, !channels.isEmpty(),
                playbackReady, false, intendingToPlay)) {
            cancelStartupWatchdog();
            return;
        }
        if (startupWatchdogPolicy.isActive()) return;
        final int token = startupWatchdogPolicy.arm();
        if (startupWatchdogTask != null) handler.removeCallbacks(startupWatchdogTask);
        startupWatchdogTask = () -> {
            boolean stillIntending = player != null && player.getPlayWhenReady();
            if (!startupWatchdogPolicy.consumeTimeout(token, started && !released, !channels.isEmpty(),
                    playbackReady, false, stillIntending)) {
                return;
            }
            playNextCandidate("Nguồn phát phản hồi quá lâu, đang thử nguồn tiếp theo…");
        };
        handler.postDelayed(startupWatchdogTask, StartupWatchdogPolicy.DEFAULT_TIMEOUT_MS);
    }

    private void cancelStartupWatchdog() {
        startupWatchdogPolicy.cancel();
        if (startupWatchdogTask != null) {
            handler.removeCallbacks(startupWatchdogTask);
            startupWatchdogTask = null;
        }
    }

    private String formatChannelHeader(LiveChannel channel) {
        return String.format(Locale.ROOT, "%02d  %s  (%d/%d)",
                channelIndex + 1, channel.title, channelIndex + 1, channels.size());
    }

    private void showBanner(String text, boolean autoHide) {
        if (overlay == null) return;
        overlay.setText(text);
        overlay.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideBannerTask);
        if (autoHide) handler.postDelayed(hideBannerTask, BANNER_HIDE_MS);
    }

    private void scheduleBannerHide() {
        handler.removeCallbacks(hideBannerTask);
        handler.postDelayed(hideBannerTask, BANNER_HIDE_MS);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            if (isDrawerOpen()) {
                if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    closeDrawer();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_MENU) {
                openDrawer();
                return true;
            }
            if (code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_DPAD_UP) {
                playChannel(channelIndex - 1);
                return true;
            }
            if (code == KeyEvent.KEYCODE_CHANNEL_DOWN || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                playChannel(channelIndex + 1);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public void onBackPressed() {
        if (isDrawerOpen()) {
            closeDrawer();
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        if (player != null && !playbackReady && player.getPlayWhenReady()) {
            scheduleStartupWatchdog();
        }
    }

    @Override protected void onStop() {
        super.onStop();
        started = false;
        cancelStartupWatchdog();
        if (player != null) player.pause();
    }

    @Override protected void onDestroy() {
        released = true;
        started = false;
        cancelStartupWatchdog();
        handler.removeCallbacksAndMessages(null);
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class DrawerAdapter extends RecyclerView.Adapter<DrawerAdapter.Holder> {
        final class Holder extends RecyclerView.ViewHolder {
            final TextView label;

            Holder(TextView label) {
                super(label);
                this.label = label;
            }
        }

        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TextView view = new TextView(LivePlayerActivity.this);
            view.setBackgroundResource(R.drawable.menu_row);
            view.setTextColor(Color.WHITE);
            view.setTextSize(15);
            view.setSingleLine(true);
            view.setEllipsize(TextUtils.TruncateAt.END);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setPadding(dp(12), dp(10), dp(12), dp(10));
            view.setFocusable(true);
            view.setClickable(true);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(4);
            view.setLayoutParams(lp);
            return new Holder(view);
        }

        @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
            LiveChannel ch = channels.get(position);
            boolean active = position == channelIndex;
            holder.label.setText(String.format(Locale.ROOT, "%02d  %s", position + 1, ch.title));
            holder.label.setSelected(active);
            holder.label.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            holder.label.setOnClickListener(v -> {
                closeDrawer();
                if (position != channelIndex) playChannel(position);
            });
        }

        @Override public int getItemCount() {
            return channels.size();
        }
    }
}
