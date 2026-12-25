package com.cleanyourtv.stream;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Local-first Live TV playlist browser. Personal playlists are kept in app-private storage. */
public final class LiveTvActivity extends Activity {
    private static final int PICK_PLAYLIST = 4102;
    private static final String PLAYLIST_FILE = "live-tv-source.txt";
    private final List<LiveChannel> channels = new ArrayList<>();
    private LinearLayout list;
    private TextView status;
    private boolean showFavorites;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 18, 28, 18);
        root.setBackgroundColor(0xFF101A2B);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Truyền hình trực tiếp");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(25);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button importButton = new Button(this);
        importButton.setText("Nhập M3U / NetTVgo JSON");
        importButton.setOnClickListener(v -> pickPlaylist());
        header.addView(importButton);
        Button favoritesButton = new Button(this);
        favoritesButton.setText("Yêu thích");
        favoritesButton.setOnClickListener(v -> {
            showFavorites = !showFavorites;
            favoritesButton.setText(showFavorites ? "Tất cả kênh" : "Yêu thích");
            render(new ArrayList<>(channels));
        });
        header.addView(favoritesButton);
        Button recentButton = new Button(this);
        recentButton.setText("Kênh gần đây");
        recentButton.setOnClickListener(v -> {
            String lastId = LiveTvState.getLastChannelId(this);
            int lastIndex = findChannelIndex(lastId);
            if (lastIndex >= 0) openChannel(lastIndex);
            else Toast.makeText(this, "Chưa có kênh đã xem gần đây.", Toast.LENGTH_SHORT).show();
        });
        header.addView(recentButton);
        root.addView(header);

        status = new TextView(this);
        status.setTextColor(0xFFDCEBFA);
        status.setTextSize(14);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = 10;
        statusLp.bottomMargin = 10;
        root.addView(status, statusLp);

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        loadSavedPlaylist();
    }

    private void pickPlaylist() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/x-mpegurl", "application/vnd.apple.mpegurl", "application/json", "text/plain"});
        startActivityForResult(intent, PICK_PLAYLIST);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_PLAYLIST || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData())) {
            if (in == null) throw new IllegalStateException("Không đọc được tệp");
            String text = readAll(in);
            List<LiveChannel> parsed = parseSource(text);
            if (parsed.isEmpty()) {
                Toast.makeText(this, "Playlist không có kênh M3U hợp lệ.", Toast.LENGTH_LONG).show();
                return;
            }
            try (FileOutputStream out = openFileOutput(PLAYLIST_FILE, MODE_PRIVATE)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
            render(parsed);
        } catch (Exception e) {
            Toast.makeText(this, "Không thể nhập playlist: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void loadSavedPlaylist() {
        try (FileInputStream in = openFileInput(PLAYLIST_FILE)) {
            render(parseSource(readAll(in)));
        } catch (Exception e) {
            status.setText("Chưa có playlist. Hãy nhập tệp M3U cá nhân để bắt đầu.");
            render(new ArrayList<>());
        }
    }

    private void render(List<LiveChannel> items) {
        channels.clear();
        channels.addAll(items);
        list.removeAllViews();
        status.setText(items.size() + " kênh · Playlist được lưu riêng trên thiết bị");
        String group = null;
        for (int i = 0; i < channels.size(); i++) {
            final int index = i;
            LiveChannel channel = channels.get(i);
            if (showFavorites && !LiveTvState.isFavorite(this, channel.id)) continue;
            String nextGroup = channel.group.isEmpty() ? "Khác" : channel.group;
            if (!nextGroup.equals(group)) {
                group = nextGroup;
                TextView heading = new TextView(this);
                heading.setText(group);
                heading.setTextColor(0xFFFFD18A);
                heading.setTextSize(17);
                heading.setTypeface(null, android.graphics.Typeface.BOLD);
                heading.setPadding(8, 16, 8, 8);
                list.addView(heading);
            }
            LinearLayout channelRow = new LinearLayout(this);
            channelRow.setOrientation(LinearLayout.HORIZONTAL);
            Button row = new Button(this);
            row.setText(channel.title + (channel.candidates.isEmpty() ? "  ·  Chưa có URL direct tương thích" : ""));
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setOnClickListener(v -> openChannel(index));
            channelRow.addView(row, new LinearLayout.LayoutParams(0, -2, 1));
            Button favorite = new Button(this);
            favorite.setText(LiveTvState.isFavorite(this, channel.id) ? "★" : "☆");
            favorite.setContentDescription("Bật/tắt yêu thích " + channel.title);
            favorite.setOnClickListener(v -> {
                LiveTvState.toggleFavorite(this, channel.id);
                favorite.setText(LiveTvState.isFavorite(this, channel.id) ? "★" : "☆");
            });
            channelRow.addView(favorite, new LinearLayout.LayoutParams(-2, -2));
            list.addView(channelRow, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private void openChannel(int index) {
        if (index < 0 || index >= channels.size()) return;
        LiveChannel channel = channels.get(index);
        if (channel.candidates.isEmpty()) {
            Toast.makeText(this, "Kênh này không có luồng direct được hỗ trợ.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent play = new Intent(this, LivePlayerActivity.class);
        play.putExtra(LivePlayerActivity.EXTRA_INDEX, index);
        startActivity(play);
    }

    private int findChannelIndex(String id) {
        if (id == null || id.isEmpty()) return -1;
        for (int i = 0; i < channels.size(); i++) {
            if (id.equals(channels.get(i).id)) return i;
        }
        return -1;
    }

    private static List<LiveChannel> parseSource(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.startsWith("{")) return LiveTvParser.parseNetTvJson(trimmed, "local-nettv-json");
        return LiveTvParser.parseM3u(trimmed, "local-import");
    }

    private String readAll(InputStream input) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toString(StandardCharsets.UTF_8.name());
    }

    static List<LiveChannel> getChannels(Activity activity) {
        try (FileInputStream in = activity.openFileInput(PLAYLIST_FILE)) {
            return parseSource(new String(readStatic(in), StandardCharsets.UTF_8));
        } catch (Exception e) { return new ArrayList<>(); }
    }

    private static byte[] readStatic(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192]; int n;
        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        return out.toByteArray();
    }
}
