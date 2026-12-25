package com.cleanyourtv.stream;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Local-first Live TV playlist browser backed by RecyclerView for smooth D-pad scrolling
 * across large playlists. Personal playlists stay in app-private internal storage.
 */
public final class LiveTvActivity extends Activity {
    private static final int PICK_PLAYLIST = 4102;
    private static final String PLAYLIST_FILE = "live-tv-source.txt";
    private static final String GROUP_ALL = "__ALL__";
    private static final String GROUP_FAVORITES = "__FAVORITES__";

    private static final class ChannelEntry {
        final int playlistIndex;
        final LiveChannel channel;

        ChannelEntry(int playlistIndex, LiveChannel channel) {
            this.playlistIndex = playlistIndex;
            this.channel = channel;
        }
    }

    private final List<LiveChannel> channels = new ArrayList<>();
    private final List<String> groups = new ArrayList<>();
    private final List<ChannelEntry> visibleChannels = new ArrayList<>();
    private String selectedGroup = GROUP_ALL;

    private TextView status;
    private RecyclerView groupList;
    private RecyclerView channelList;
    private GroupAdapter groupAdapter;
    private ChannelAdapter channelAdapter;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(28), dp(18), dp(28), dp(18));
        root.setBackgroundColor(0xFF101A2B);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Truyền hình trực tiếp");
        title.setTextColor(Color.WHITE);
        title.setTextSize(25);
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button importButton = new Button(this);
        importButton.setText("Nhập M3U / NetTVgo JSON");
        importButton.setOnClickListener(v -> pickPlaylist());
        header.addView(importButton);

        Button recentButton = new Button(this);
        recentButton.setText("Kênh gần đây");
        LinearLayout.LayoutParams recentLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        recentLp.leftMargin = dp(8);
        recentButton.setOnClickListener(v -> {
            String lastId = LiveTvState.getLastChannelId(this);
            int lastIndex = findChannelIndex(lastId);
            if (lastIndex >= 0) openChannel(lastIndex);
            else Toast.makeText(this, "Chưa có kênh đã xem gần đây.", Toast.LENGTH_SHORT).show();
        });
        header.addView(recentButton, recentLp);
        root.addView(header);

        status = new TextView(this);
        status.setTextColor(0xFFDCEBFA);
        status.setTextSize(14);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(8);
        statusLp.bottomMargin = dp(12);
        root.addView(status, statusLp);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);

        groupList = new RecyclerView(this);
        groupList.setLayoutManager(new LinearLayoutManager(this));
        groupList.setBackgroundResource(R.drawable.sidebar_surface);
        groupList.setPadding(dp(8), dp(8), dp(8), dp(8));
        groupList.setClipToPadding(false);
        groupAdapter = new GroupAdapter();
        groupList.setAdapter(groupAdapter);
        LinearLayout.LayoutParams groupLp = new LinearLayout.LayoutParams(
                dp(230), ViewGroup.LayoutParams.MATCH_PARENT);
        groupLp.rightMargin = dp(16);
        body.addView(groupList, groupLp);

        channelList = new RecyclerView(this);
        channelList.setLayoutManager(new LinearLayoutManager(this));
        channelList.setClipToPadding(false);
        channelAdapter = new ChannelAdapter();
        channelList.setAdapter(channelAdapter);
        body.addView(channelList, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));

        root.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        loadSavedPlaylist();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!channels.isEmpty()) applyFilter();
    }

    private void pickPlaylist() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "audio/x-mpegurl", "application/vnd.apple.mpegurl", "application/json", "text/plain"});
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
                Toast.makeText(this, "Playlist không có kênh hợp lệ.", Toast.LENGTH_LONG).show();
                return;
            }
            try (FileOutputStream out = openFileOutput(PLAYLIST_FILE, MODE_PRIVATE)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
            selectedGroup = GROUP_ALL;
            renderPlaylist(parsed);
        } catch (Exception e) {
            Toast.makeText(this, "Không thể nhập playlist: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void loadSavedPlaylist() {
        try (FileInputStream in = openFileInput(PLAYLIST_FILE)) {
            renderPlaylist(parseSource(readAll(in)));
        } catch (Exception e) {
            channels.clear();
            groups.clear();
            visibleChannels.clear();
            groupAdapter.notifyDataSetChanged();
            channelAdapter.notifyDataSetChanged();
            status.setText("Chưa có playlist. Hãy nhập tệp M3U hoặc NetTVgo JSON cá nhân để bắt đầu.");
        }
    }

    private void renderPlaylist(List<LiveChannel> items) {
        channels.clear();
        channels.addAll(items);
        Set<String> seenGroups = new LinkedHashSet<>();
        seenGroups.add(GROUP_ALL);
        seenGroups.add(GROUP_FAVORITES);
        for (LiveChannel channel : channels) {
            seenGroups.add(groupName(channel));
        }
        groups.clear();
        groups.addAll(seenGroups);
        if (!groups.contains(selectedGroup)) selectedGroup = GROUP_ALL;
        groupAdapter.notifyDataSetChanged();
        applyFilter();
    }

    private void applyFilter() {
        visibleChannels.clear();
        for (int i = 0; i < channels.size(); i++) {
            LiveChannel channel = channels.get(i);
            if (GROUP_ALL.equals(selectedGroup)) {
                visibleChannels.add(new ChannelEntry(i, channel));
            } else if (GROUP_FAVORITES.equals(selectedGroup)) {
                if (LiveTvState.isFavorite(this, channel.id)) {
                    visibleChannels.add(new ChannelEntry(i, channel));
                }
            } else if (selectedGroup.equals(groupName(channel))) {
                visibleChannels.add(new ChannelEntry(i, channel));
            }
        }
        channelAdapter.notifyDataSetChanged();
        status.setText(visibleChannels.size() + "/" + channels.size()
                + " kênh · " + displayGroupLabel(selectedGroup)
                + " · Playlist được lưu riêng trên thiết bị");
    }

    private static String groupName(LiveChannel channel) {
        return channel.group.isEmpty() ? "Khác" : channel.group;
    }

    private static String displayGroupLabel(String key) {
        if (GROUP_ALL.equals(key)) return "Tất cả kênh";
        if (GROUP_FAVORITES.equals(key)) return "★ Yêu thích";
        return key;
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class GroupAdapter extends RecyclerView.Adapter<GroupAdapter.Holder> {
        final class Holder extends RecyclerView.ViewHolder {
            final TextView label;

            Holder(TextView label) {
                super(label);
                this.label = label;
            }
        }

        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TextView view = new TextView(LiveTvActivity.this);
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
            String key = groups.get(position);
            boolean active = key.equals(selectedGroup);
            holder.label.setText(displayGroupLabel(key));
            holder.label.setSelected(active);
            holder.label.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            holder.label.setOnClickListener(v -> {
                if (key.equals(selectedGroup)) return;
                selectedGroup = key;
                notifyDataSetChanged();
                applyFilter();
                if (!visibleChannels.isEmpty()) channelList.scrollToPosition(0);
            });
        }

        @Override public int getItemCount() {
            return groups.size();
        }
    }

    private final class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.Holder> {
        final class Holder extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView favorite;

            Holder(View root, TextView title, TextView favorite) {
                super(root);
                this.title = title;
                this.favorite = favorite;
            }
        }

        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(LiveTvActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            RecyclerView.LayoutParams rowLp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(6);
            row.setLayoutParams(rowLp);

            TextView title = new TextView(LiveTvActivity.this);
            title.setBackgroundResource(R.drawable.menu_row);
            title.setTextColor(Color.WHITE);
            title.setTextSize(16);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setGravity(Gravity.CENTER_VERTICAL);
            title.setPadding(dp(14), dp(12), dp(14), dp(12));
            title.setFocusable(true);
            title.setClickable(true);
            row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            TextView fav = new TextView(LiveTvActivity.this);
            fav.setBackgroundResource(R.drawable.menu_row);
            fav.setTextColor(0xFFFFD18A);
            fav.setTextSize(18);
            fav.setGravity(Gravity.CENTER);
            fav.setPadding(dp(14), dp(10), dp(14), dp(10));
            fav.setFocusable(true);
            fav.setClickable(true);
            LinearLayout.LayoutParams favLp = new LinearLayout.LayoutParams(
                    dp(54), ViewGroup.LayoutParams.WRAP_CONTENT);
            favLp.leftMargin = dp(6);
            row.addView(fav, favLp);
            return new Holder(row, title, fav);
        }

        @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
            ChannelEntry entry = visibleChannels.get(position);
            LiveChannel channel = entry.channel;
            String number = String.format(java.util.Locale.ROOT, "%02d  ", entry.playlistIndex + 1);
            String suffix = channel.candidates.isEmpty() ? "  ·  Chưa có URL direct" : "";
            holder.title.setText(number + channel.title + suffix);
            holder.title.setAlpha(channel.candidates.isEmpty() ? 0.55f : 1f);
            holder.title.setOnClickListener(v -> openChannel(entry.playlistIndex));

            boolean isFav = LiveTvState.isFavorite(LiveTvActivity.this, channel.id);
            holder.favorite.setText(isFav ? "★" : "☆");
            holder.favorite.setContentDescription("Bật/tắt yêu thích " + channel.title);
            holder.favorite.setOnClickListener(v -> {
                LiveTvState.toggleFavorite(LiveTvActivity.this, channel.id);
                if (GROUP_FAVORITES.equals(selectedGroup)) {
                    applyFilter();
                } else {
                    notifyItemChanged(holder.getBindingAdapterPosition());
                }
            });
        }

        @Override public int getItemCount() {
            return visibleChannels.size();
        }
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
