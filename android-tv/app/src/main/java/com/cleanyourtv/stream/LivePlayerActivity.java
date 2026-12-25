package com.cleanyourtv.stream;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.List;

/** Dedicated Live TV playback surface; deliberately separate from VOD watch history. */
public final class LivePlayerActivity extends Activity {
    public static final String EXTRA_INDEX = "channel_index";
    private ExoPlayer player;
    private List<LiveChannel> channels = new ArrayList<>();
    private int channelIndex;
    private int candidateIndex;
    private TextView overlay;
    private boolean released;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        channels = LiveTvActivity.getChannels(this);
        channelIndex = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_INDEX, 0), channels.size() - 1));
        if (channels.isEmpty()) { finish(); return; }

        FrameLayout root = new FrameLayout(this);
        PlayerView playerView = new PlayerView(this);
        playerView.setUseController(true);
        playerView.setControllerAutoShow(true);
        root.addView(playerView, new FrameLayout.LayoutParams(-1, -1));

        overlay = new TextView(this);
        overlay.setTextColor(0xFFFFFFFF);
        overlay.setTextSize(18);
        overlay.setGravity(Gravity.CENTER);
        overlay.setPadding(20, 12, 20, 12);
        overlay.setBackgroundColor(0x99000000);
        FrameLayout.LayoutParams overlayLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(overlay, overlayLp);
        setContentView(root);

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent("QuayPhim-LiveTV/1.0")
                .setConnectTimeoutMs(10000)
                .setReadTimeoutMs(15000);
        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onPlayerError(PlaybackException error) {
                playNextCandidate();
            }
        });
        playChannel(channelIndex);
    }

    private void playChannel(int index) {
        if (channels.isEmpty()) return;
        channelIndex = (index + channels.size()) % channels.size();
        candidateIndex = 0;
        LiveChannel channel = channels.get(channelIndex);
        LiveTvState.recordChannel(this, channel.id);
        overlay.setText(channel.title + "  ·  " + (channelIndex + 1) + "/" + channels.size());
        if (channel.candidates.isEmpty()) {
            Toast.makeText(this, "Kênh không có luồng direct tương thích.", Toast.LENGTH_SHORT).show();
            return;
        }
        playCandidate(channel);
    }

    private void playCandidate(LiveChannel channel) {
        if (released || player == null || candidateIndex >= channel.candidates.size()) {
            Toast.makeText(this, "Đã thử hết luồng của kênh này.", Toast.LENGTH_LONG).show();
            return;
        }
        LiveChannel.Candidate candidate = channel.candidates.get(candidateIndex);
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(candidate.headers.getOrDefault("User-Agent", "QuayPhim-LiveTV/1.0"))
                .setConnectTimeoutMs(10000)
                .setReadTimeoutMs(15000)
                .setDefaultRequestProperties(candidate.headers);
        player.setMediaSource(new DefaultMediaSourceFactory(http)
                .createMediaSource(MediaItem.fromUri(candidate.url)));
        player.prepare();
        player.play();
    }

    private void playNextCandidate() {
        if (channels.isEmpty()) return;
        candidateIndex++;
        playCandidate(channels.get(channelIndex));
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_CHANNEL_UP || event.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP) {
                playChannel(channelIndex - 1); return true;
            }
            if (event.getKeyCode() == KeyEvent.KEYCODE_CHANNEL_DOWN || event.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN) {
                playChannel(channelIndex + 1); return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onStop() {
        super.onStop();
        if (player != null) player.pause();
    }

    @Override protected void onDestroy() {
        released = true;
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }
}
