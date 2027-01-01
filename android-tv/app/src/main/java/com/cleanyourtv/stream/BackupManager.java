package com.cleanyourtv.stream;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * User-visible backup store. Files live in a SAF-selected shared folder so they survive uninstall.
 * Source catalogues are excluded; only the optional online sources.json URL preference is retained.
 */
final class BackupManager {
    static final int REQUEST_FOLDER = 7101;
    static final int REQUEST_RESTORE = 7102;
    private static final String PREFS = "recovery_manager";
    private static final String KEY_TREE = "backup_tree_uri";
    private static final String BACKUP_PREFIX = "QuayPhimTV_Backup_";
    private static final String APK_PREFIX = "QuayPhim-TV-";
    private static final String LOG_PREFS = "playback_diagnostics";
    private static final String LOG_KEY = "entries";
    private static final int SCHEMA = 1;
    private static final int MAX_LOGS = 200;

    private BackupManager() {}

    static void chooseFolder(Activity activity) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        activity.startActivityForResult(intent, REQUEST_FOLDER);
    }

    static boolean acceptFolderResult(Context context, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return false;
        Uri tree = data.getData();
        int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            context.getContentResolver().takePersistableUriPermission(tree, flags);
        } catch (SecurityException ignored) {
            return false;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TREE, tree.toString()).apply();
        return true;
    }

    static boolean hasFolder(Context context) {
        Uri tree = treeUri(context);
        if (tree == null) return false;
        Cursor cursor = null;
        try {
            cursor = queryChildren(context, tree);
            return cursor != null;
        } catch (Exception e) {
            return false;
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    static void requestRestore(Activity activity) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivityForResult(intent, REQUEST_RESTORE);
    }

    static void createBackup(Context context) throws Exception {
        Uri tree = requireTree(context);
        JSONObject root = new JSONObject();
        JSONObject manifest = new JSONObject();
        android.content.pm.PackageInfo app = context.getPackageManager()
                .getPackageInfo(context.getPackageName(), 0);
        manifest.put("schema", SCHEMA);
        manifest.put("packageName", context.getPackageName());
        manifest.put("versionName", app.versionName == null ? "" : app.versionName);
        manifest.put("versionCode", Build.VERSION.SDK_INT >= 28
                ? app.getLongVersionCode() : app.versionCode);
        manifest.put("createdAt", System.currentTimeMillis());
        root.put("manifest", manifest);
        root.put("settings", exportSettings(context));
        root.put("watchHistory", exportPreferences(context, "watch_history"));
        JSONArray allLogs = readLogs(context);
        root.put("playbackLogs", allLogs);

        String stamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS", java.util.Locale.US)
                .format(new java.util.Date());
        String name = BACKUP_PREFIX + safeVersion(manifest.optString("versionName")) + "_" + stamp + ".json";
        Uri backupFile = writeDocument(context, tree, name, "application/json",
                root.toString(2).getBytes("UTF-8"));
        exportVersionLogs(context, tree, allLogs);
        // Read the written document back and validate its manifest before allowing uninstall.
        try (InputStream check = context.getContentResolver().openInputStream(backupFile)) {
            if (check == null) throw new IOException("Không xác minh được file sao lưu");
            JSONObject verified = new JSONObject(new String(readAll(check), "UTF-8"));
            JSONObject verifiedManifest = verified.optJSONObject("manifest");
            if (verifiedManifest == null || verifiedManifest.optInt("schema", -1) != SCHEMA
                    || verified.optJSONObject("settings") == null
                    || verified.optJSONObject("watchHistory") == null) {
                throw new IOException("File sao lưu không đầy đủ");
            }
        }
    }

    static void restoreBackup(Context context, Uri document) throws Exception {
        JSONObject root;
        try (InputStream in = context.getContentResolver().openInputStream(document)) {
            if (in == null) throw new IOException("Không mở được file sao lưu");
            root = new JSONObject(new String(readAll(in), "UTF-8"));
        }
        JSONObject manifest = root.optJSONObject("manifest");
        JSONObject savedSettings = root.optJSONObject("settings");
        JSONObject savedHistory = root.optJSONObject("watchHistory");
        JSONArray logs = root.optJSONArray("playbackLogs");
        if (manifest == null || manifest.optInt("schema", -1) != SCHEMA
                || !context.getPackageName().equals(manifest.optString("packageName"))
                || savedSettings == null || savedHistory == null || logs == null) {
            throw new IOException("File sao lưu không tương thích hoặc không đầy đủ");
        }

        SharedPreferences settings = context.getSharedPreferences(SourceConfig.PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor settingsEditor = settings.edit().clear();
        putJsonPreferences(settingsEditor, savedSettings);
        if (!settingsEditor.commit()) throw new IOException("Không thể phục hồi cài đặt");

        SharedPreferences history = context.getSharedPreferences("watch_history", Context.MODE_PRIVATE);
        SharedPreferences.Editor historyEditor = history.edit().clear();
        putJsonPreferences(historyEditor, savedHistory);
        if (!historyEditor.commit()) throw new IOException("Không thể phục hồi lịch sử xem");

        mergeLogs(context, logs);
    }

    static void archiveInstalledApk(Context context) throws Exception {
        Uri tree = requireTree(context);
        ApplicationInfo info = context.getApplicationInfo();
        android.content.pm.PackageInfo app = context.getPackageManager()
                .getPackageInfo(context.getPackageName(), 0);
        String version = safeVersion(app.versionName == null ? "unknown" : app.versionName);
        long code = Build.VERSION.SDK_INT >= 28 ? app.getLongVersionCode() : app.versionCode;
        String name = APK_PREFIX + "v" + version + "-c" + code + ".apk";
        copyInstalledApk(context, tree, name, info.sourceDir);
        pruneApks(context, tree);
    }

    static List<String> listApkBackups(Context context) throws Exception {
        Uri tree = requireTree(context);
        List<String> names = new ArrayList<>();
        try (Cursor cursor = queryChildren(context, tree)) {
            int nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            int mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE);
            while (cursor.moveToNext()) {
                String name = cursor.getString(nameCol);
                if (name != null && name.startsWith(APK_PREFIX) && name.endsWith(".apk")) {
                    names.add(name);
                }
            }
        }
        names.sort((a, b) -> {
            int byCode = Long.compare(apkVersionCode(b), apkVersionCode(a));
            return byCode != 0 ? byCode : b.compareTo(a);
        });
        return names;
    }

    static void togglePinned(Context context, String name) throws Exception {
        Uri tree = requireTree(context);
        Uri file = findDocument(context, tree, name);
        if (file == null) throw new IOException("Không tìm thấy APK dự phòng");
        boolean unpin = name.endsWith(".pinned.apk");
        if (!unpin) clearExistingPin(context, tree, name);
        String renamed = unpin
                ? name.substring(0, name.length() - ".pinned.apk".length()) + ".apk"
                : name.substring(0, name.length() - ".apk".length()) + ".pinned.apk";
        DocumentsContract.renameDocument(context.getContentResolver(), file, renamed);
        pruneApks(context, tree);
    }

    static Uri findApk(Context context, String name) throws Exception {
        return findDocument(context, requireTree(context), name);
    }

    static boolean supportsRestore(String apkName) {
        if (apkName == null) return false;
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("-c([0-9]+)(?:\\.pinned)?\\.apk$").matcher(apkName);
        return matcher.find() && Integer.parseInt(matcher.group(1)) >= 15;
    }


    private static JSONObject exportSettings(Context context) throws JSONException {
        JSONObject out = new JSONObject();
        Map<String, ?> all = context.getSharedPreferences(SourceConfig.PREFS, Context.MODE_PRIVATE).getAll();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Set) {
                JSONArray array = new JSONArray();
                for (Object item : (Set<?>) value) array.put(String.valueOf(item));
                out.put(key, array);
            } else if (value instanceof String || value instanceof Boolean || value instanceof Number) {
                out.put(key, value);
            }
        }
        return out;
    }

    private static JSONObject exportPreferences(Context context, String name) throws JSONException {
        JSONObject out = new JSONObject();
        for (Map.Entry<String, ?> entry : context.getSharedPreferences(name, Context.MODE_PRIVATE)
                .getAll().entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String || value instanceof Boolean || value instanceof Number) {
                out.put(entry.getKey(), value);
            }
        }
        return out;
    }

    private static void putJsonPreferences(SharedPreferences.Editor editor, JSONObject values) throws JSONException {
        java.util.Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = values.get(key);
            if (value == JSONObject.NULL) continue;
            if (value instanceof JSONArray) {
                JSONArray array = (JSONArray) value;
                java.util.HashSet<String> set = new java.util.HashSet<>();
                for (int i = 0; i < array.length(); i++) set.add(array.getString(i));
                editor.putStringSet(key, set);
            } else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Double || value instanceof Float) editor.putFloat(key, ((Number) value).floatValue());
            else if (value instanceof Number) editor.putLong(key, ((Number) value).longValue());
            else editor.putString(key, String.valueOf(value));
        }
    }

    private static JSONArray readLogs(Context context) throws JSONException {
        String raw = context.getSharedPreferences(LOG_PREFS, Context.MODE_PRIVATE).getString(LOG_KEY, "[]");
        return new JSONArray(raw);
    }

    private static void exportVersionLogs(Context context, Uri tree, JSONArray entries) throws Exception {
        java.util.Map<String, JSONArray> grouped = new java.util.LinkedHashMap<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null) continue;
            String version = safeVersion(entry.optString("versionName", "unknown"));
            String code = String.valueOf(entry.optLong("versionCode", -1));
            String key = version + "_c" + code;
            grouped.computeIfAbsent(key, ignored -> new JSONArray()).put(entry);
        }
        for (Map.Entry<String, JSONArray> group : grouped.entrySet()) {
            JSONObject file = new JSONObject();
            file.put("version", group.getKey());
            file.put("entries", group.getValue());
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS", java.util.Locale.US)
                    .format(new java.util.Date());
            writeDocument(context, tree, "PlaybackErrors_" + group.getKey() + "_" + stamp + ".json",
                    "application/json", file.toString(2).getBytes("UTF-8"));
        }
    }

    private static void mergeLogs(Context context, JSONArray restored) throws Exception {
        SharedPreferences prefs = context.getSharedPreferences(LOG_PREFS, Context.MODE_PRIVATE);
        JSONArray current = new JSONArray(prefs.getString(LOG_KEY, "[]"));
        JSONArray merged = new JSONArray();
        java.util.LinkedHashMap<String, JSONObject> unique = new java.util.LinkedHashMap<>();
        for (int i = 0; i < current.length(); i++) addLog(unique, current.optJSONObject(i));
        for (int i = 0; i < restored.length(); i++) addLog(unique, restored.optJSONObject(i));
        List<JSONObject> ordered = new ArrayList<>(unique.values());
        ordered.sort(Comparator.comparingLong(o -> o.optLong("time")));
        int start = Math.max(0, ordered.size() - MAX_LOGS);
        for (int i = start; i < ordered.size(); i++) merged.put(ordered.get(i));
        if (!prefs.edit().putString(LOG_KEY, merged.toString()).commit()) {
            throw new IOException("Không thể phục hồi nhật ký lỗi");
        }
    }

    private static void addLog(java.util.Map<String, JSONObject> target, JSONObject entry) {
        if (entry == null) return;
        String key = entry.optLong("time") + "|" + entry.optString("versionName")
                + "|" + entry.optString("code") + "|" + entry.optString("channel");
        target.put(key, entry);
    }

    private static void clearExistingPin(Context context, Uri tree, String exceptName) throws Exception {
        List<String> pinned = new ArrayList<>();
        try (Cursor cursor = queryChildren(context, tree)) {
            int nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            while (cursor.moveToNext()) {
                String name = cursor.getString(nameCol);
                if (name != null && name.startsWith(APK_PREFIX) && name.endsWith(".pinned.apk")
                        && !name.equals(exceptName)) pinned.add(name);
            }
        }
        for (String name : pinned) {
            Uri uri = findDocument(context, tree, name);
            if (uri != null) {
                String normal = name.substring(0, name.length() - ".pinned.apk".length()) + ".apk";
                DocumentsContract.renameDocument(context.getContentResolver(), uri, normal);
            }
        }
    }

    private static void pruneApks(Context context, Uri tree) throws Exception {
        List<ApkDocument> docs = new ArrayList<>();
        try (Cursor cursor = queryChildren(context, tree)) {
            int idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            int modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED);
            while (cursor.moveToNext()) {
                String name = cursor.getString(nameCol);
                if (name == null || !name.startsWith(APK_PREFIX) || !name.endsWith(".apk")
                        || name.endsWith(".pinned.apk")) continue;
                Uri uri = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(idCol));
                docs.add(new ApkDocument(name, uri, cursor.getLong(modifiedCol)));
            }
        }
        docs.sort((a, b) -> {
            int byCode = Long.compare(apkVersionCode(b.name), apkVersionCode(a.name));
            return byCode != 0 ? byCode : Long.compare(b.modified, a.modified);
        });
        for (int i = 2; i < docs.size(); i++) {
            DocumentsContract.deleteDocument(context.getContentResolver(), docs.get(i).uri);
        }
    }

    private static Uri findDocument(Context context, Uri tree, String name) throws Exception {
        try (Cursor cursor = queryChildren(context, tree)) {
            int idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            while (cursor.moveToNext()) {
                if (name.equals(cursor.getString(nameCol))) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(idCol));
                }
            }
        }
        return null;
    }

    private static void copyInstalledApk(Context context, Uri tree, String name, String sourcePath)
            throws Exception {
        Uri existing = findDocument(context, tree, name);
        if (existing != null) DocumentsContract.deleteDocument(context.getContentResolver(), existing);
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree));
        Uri file = DocumentsContract.createDocument(context.getContentResolver(), parent,
                "application/vnd.android.package-archive", name);
        if (file == null) throw new IOException("Không tạo được file APK dự phòng");
        try {
            long total = 0L;
            try (InputStream in = new FileInputStream(sourcePath);
                 OutputStream out = context.getContentResolver().openOutputStream(file, "w")) {
                if (out == null) throw new IOException("Không ghi được APK dự phòng");
                byte[] buffer = new byte[16 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > 128L * 1024L * 1024L) throw new IOException("APK vượt giới hạn dung lượng");
                    out.write(buffer, 0, count);
                }
                out.flush();
            }
            if (total == 0L) throw new IOException("APK hiện tại rỗng");
            long verified = 0L;
            try (InputStream check = context.getContentResolver().openInputStream(file)) {
                if (check == null) throw new IOException("Không xác minh được APK dự phòng");
                byte[] buffer = new byte[16 * 1024];
                int count;
                while ((count = check.read(buffer)) != -1) verified += count;
            }
            if (verified != total) throw new IOException("APK dự phòng không đầy đủ");
        } catch (Exception error) {
            try { DocumentsContract.deleteDocument(context.getContentResolver(), file); }
            catch (Exception ignored) {}
            throw error;
        }
    }

    private static Uri writeDocument(Context context, Uri tree, String name, String mime, byte[] bytes)
            throws Exception {
        Uri existing = findDocument(context, tree, name);
        if (existing != null) DocumentsContract.deleteDocument(context.getContentResolver(), existing);
        String parentId = DocumentsContract.getTreeDocumentId(tree);
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId);
        Uri file = DocumentsContract.createDocument(context.getContentResolver(), parent, mime, name);
        if (file == null) throw new IOException("Không tạo được file " + name);
        try (OutputStream out = context.getContentResolver().openOutputStream(file, "w")) {
            if (out == null) throw new IOException("Không ghi được file " + name);
            out.write(bytes);
            out.flush();
        }
        return file;
    }

    private static Cursor queryChildren(Context context, Uri tree) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree));
        Cursor cursor = context.getContentResolver().query(children,
                new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED},
                null, null, null);
        if (cursor == null) throw new IOException("Không đọc được thư mục sao lưu");
        return cursor;
    }

    private static Uri treeUri(Context context) {
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TREE, "");
        return raw.isEmpty() ? null : Uri.parse(raw);
    }

    private static Uri requireTree(Context context) throws IOException {
        Uri tree = treeUri(context);
        if (tree == null) throw new IOException("Chưa chọn thư mục sao lưu");
        return tree;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        return out.toByteArray();
    }

    private static long apkVersionCode(String name) {
        if (name == null) return -1L;
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("-c([0-9]+)(?:\\.pinned)?\\.apk$").matcher(name);
        if (!matcher.find()) return -1L;
        try { return Long.parseLong(matcher.group(1)); }
        catch (NumberFormatException ignored) { return -1L; }
    }

    private static String safeVersion(String version) {
        return version == null ? "unknown" : version.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static final class ApkDocument {
        final String name;
        final Uri uri;
        final long modified;
        ApkDocument(String name, Uri uri, long modified) {
            this.name = name;
            this.uri = uri;
            this.modified = modified;
        }
    }
}
