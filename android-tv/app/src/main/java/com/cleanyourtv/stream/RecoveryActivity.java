package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Iterator;

/** Minimal v1.7.3 recovery importer for backups created by v1.7.4+. */
public final class RecoveryActivity extends Activity {
    private static final int REQUEST_BACKUP = 7301;
    private static final int SCHEMA = 1;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(48), dp(28), dp(48), dp(28));
        root.setBackgroundColor(0xFF101820);

        TextView title = new TextView(this);
        title.setText("Phục hồi dữ liệu Quầy Phim");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView note = new TextView(this);
        note.setText("Chọn file backup JSON đã tạo từ Quầy Phim v1.7.4. "
                + "Cài đặt và lịch sử xem hiện tại sẽ được thay thế; nhật ký lỗi sẽ được phục hồi.");
        note.setTextColor(0xFFDFE8F0);
        note.setTextSize(16);
        note.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.setMargins(0, dp(20), 0, dp(24));
        root.addView(note, noteLp);

        Button choose = new Button(this);
        choose.setText("Chọn file backup");
        choose.setOnClickListener(v -> chooseBackup());
        root.addView(choose, new LinearLayout.LayoutParams(-1, dp(58)));

        Button close = new Button(this);
        close.setText("Đóng");
        close.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(-1, dp(58));
        closeLp.setMargins(0, dp(12), 0, 0);
        root.addView(close, closeLp);
        setContentView(root);
        choose.requestFocus();
    }

    private void chooseBackup() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_BACKUP);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_BACKUP || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Xác nhận phục hồi")
                .setMessage("Thao tác sẽ thay thế cài đặt và lịch sử xem hiện tại. Tiếp tục?")
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Phục hồi", (dialog, which) -> restore(data))
                .show();
    }

    private void restore(Intent data) {
        try (InputStream in = getContentResolver().openInputStream(data.getData())) {
            if (in == null) throw new IOException("Không mở được file backup");
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
            JSONObject root = new JSONObject(bytes.toString("UTF-8"));
            JSONObject manifest = root.optJSONObject("manifest");
            JSONObject settings = root.optJSONObject("settings");
            JSONObject history = root.optJSONObject("watchHistory");
            JSONArray logs = root.optJSONArray("playbackLogs");
            if (manifest == null || manifest.optInt("schema", -1) != SCHEMA
                    || !getPackageName().equals(manifest.optString("packageName"))
                    || settings == null || history == null || logs == null) {
                throw new IOException("Backup không tương thích hoặc thiếu dữ liệu");
            }

            SharedPreferences.Editor settingsEditor = getSharedPreferences(
                    SourceConfig.PREFS, MODE_PRIVATE).edit().clear();
            putValues(settingsEditor, settings);
            if (!settingsEditor.commit()) throw new IOException("Không thể phục hồi cài đặt");

            SharedPreferences.Editor historyEditor = getSharedPreferences(
                    "watch_history", MODE_PRIVATE).edit().clear();
            putValues(historyEditor, history);
            if (!historyEditor.commit()) throw new IOException("Không thể phục hồi lịch sử xem");

            getSharedPreferences("playback_diagnostics", MODE_PRIVATE).edit()
                    .putString("entries", logs.toString()).commit();

            new AlertDialog.Builder(this)
                    .setTitle("Phục hồi hoàn tất")
                    .setMessage("Đã nhập dữ liệu. Hãy đóng ứng dụng và mở lại để tải cấu hình đã phục hồi.")
                    .setPositiveButton("Đóng", (d, w) -> finish())
                    .show();
        } catch (Exception error) {
            new AlertDialog.Builder(this)
                    .setTitle("Không thể phục hồi")
                    .setMessage(error.getMessage() == null ? "File backup không hợp lệ" : error.getMessage())
                    .setPositiveButton("Đóng", null)
                    .show();
        }
    }

    private static void putValues(SharedPreferences.Editor editor, JSONObject values) throws Exception {
        Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = values.get(key);
            if (value == JSONObject.NULL) continue;
            if (value instanceof JSONArray) {
                JSONArray array = (JSONArray) value;
                HashSet<String> set = new HashSet<>();
                for (int i = 0; i < array.length(); i++) set.add(array.getString(i));
                editor.putStringSet(key, set);
            } else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Double || value instanceof Float)
                editor.putFloat(key, ((Number) value).floatValue());
            else if (value instanceof Number) editor.putLong(key, ((Number) value).longValue());
            else editor.putString(key, String.valueOf(value));
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
