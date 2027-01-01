package com.cleanyourtv.stream;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class AppUpdate {
    private static final String REPOSITORY = "blamag999/cleanstream-tv";
    private static final int MAX_APK_BYTES = 64 * 1024 * 1024;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private AppUpdate() {}

    static void check(Activity activity) {
        AlertDialog progress = progress(activity, R.string.update_checking);
        IO.execute(() -> {
            try {
                JSONObject release = new JSONObject(SourceConfig.httpGet(
                        "https://api.github.com/repos/" + REPOSITORY + "/releases/latest"));
                String tag = release.getString("tag_name");
                String installed = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
                if (!isNewer(tag, installed)) {
                    finish(activity, progress, () -> notify(activity, R.string.update_none));
                    return;
                }
                String url = releaseAsset(release, tag);
                finish(activity, progress, () -> new AlertDialog.Builder(activity)
                        .setTitle(activity.getString(R.string.update_found, tag))
                        .setPositiveButton(R.string.update_install, (dialog, which) -> download(activity, url))
                        .setNegativeButton(R.string.cancel, null)
                        .show());
            } catch (java.io.FileNotFoundException e) {
                finish(activity, progress, () -> notify(activity, R.string.update_none));
            } catch (Exception e) {
                finish(activity, progress, () -> notify(activity, R.string.update_failed));
            }
        });
    }

    private static boolean isNewer(String tag, String installed) {
        if (!tag.matches("v[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}")) return false;
        String[] candidate = tag.substring(1).split("\\.");
        String[] current = installed.split("\\.");
        for (int i = 0; i < candidate.length; i++) {
            int next = Integer.parseInt(candidate[i]);
            int previous = i < current.length ? Integer.parseInt(current[i]) : 0;
            if (next != previous) return next > previous;
        }
        return false;
    }

    private static String releaseAsset(JSONObject release, String tag) throws Exception {
        JSONArray assets = release.getJSONArray("assets");
        String expectedName = "QuayPhim-TV-" + tag + ".apk";
        String legacyName = "QuayPhim-TV.apk";
        String expectedPrefix = "https://github.com/" + REPOSITORY + "/releases/download/" + tag + "/";
        String legacyUrl = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            String name = asset.optString("name");
            String url = asset.optString("browser_download_url");
            if (!url.startsWith(expectedPrefix)) continue;
            if (expectedName.equals(name) && url.endsWith("/" + expectedName)) return url;
            if (legacyName.equals(name) && url.endsWith("/" + legacyName)) legacyUrl = url;
        }
        if (legacyUrl != null) return legacyUrl;
        throw new IOException("Release APK unavailable for tag " + tag);
    }

    private static void download(Activity activity, String url) {
        if (!BackupManager.hasFolder(activity)) {
            notify(activity, R.string.backup_choose_folder_first);
            return;
        }
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity)
                    .setMessage(R.string.update_permission)
                    .setPositiveButton(R.string.btn_config, (dialog, which) -> {
                        try {
                            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName())));
                        } catch (ActivityNotFoundException e) {
                            notify(activity, R.string.update_failed);
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }

        AlertDialog progress = progress(activity, R.string.update_downloading);
        IO.execute(() -> {
            File target = new File(new File(activity.getCacheDir(), "updates"), "QuayPhim-TV-update.apk");
            try {
                File directory = target.getParentFile();
                if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Update cache unavailable");
                downloadApk(url, target);
                verifyApk(activity, target);
                if (!BackupManager.hasFolder(activity)) {
                    throw new IOException("Hãy chọn thư mục sao lưu trước khi cập nhật");
                }
                // Keep the currently installed, signature-verified APK outside app-private storage
                // before handing the new package to Android's installer.
                BackupManager.archiveInstalledApk(activity);
                finish(activity, progress, () -> install(activity, target));
            } catch (Exception e) {
                target.delete();
                finish(activity, progress, () -> notify(activity, R.string.update_failed));
            }
        });
    }

    private static void downloadApk(String url, File target) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(15_000);
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("APK download returned HTTP " + status);
            try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[8192];
                int size = 0;
                int count;
                while ((count = in.read(buffer)) != -1) {
                    size += count;
                    if (size > MAX_APK_BYTES) throw new IOException("APK exceeds size limit");
                    out.write(buffer, 0, count);
                }
                if (size == 0) throw new IOException("Downloaded APK is empty");
            }
        } finally {
            connection.disconnect();
        }
    }

    @SuppressWarnings("deprecation")
    private static void verifyApk(Activity activity, File target) throws Exception {
        PackageManager manager = activity.getPackageManager();
        PackageInfo installed = manager.getPackageInfo(activity.getPackageName(), PackageManager.GET_SIGNATURES);
        PackageInfo candidate = manager.getPackageArchiveInfo(target.getPath(), PackageManager.GET_SIGNATURES);
        long installedVersion = android.os.Build.VERSION.SDK_INT >= 28
                ? installed.getLongVersionCode() : installed.versionCode;
        long candidateVersion = candidate == null ? -1
                : android.os.Build.VERSION.SDK_INT >= 28
                ? candidate.getLongVersionCode() : candidate.versionCode;
        if (candidate == null || !installed.packageName.equals(candidate.packageName)
                || candidateVersion <= installedVersion || installed.signatures == null
                || candidate.signatures == null
                || !Arrays.equals(installed.signatures, candidate.signatures)) {
            throw new IOException("APK identity or version mismatch");
        }
    }

    private static void install(Activity activity, File target) {
        Uri apk = FileProvider.getUriForFile(activity, activity.getPackageName() + ".updates", target);
        Intent request = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(apk, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivity(request);
        } catch (ActivityNotFoundException | SecurityException e) {
            notify(activity, R.string.update_failed);
        }
    }

    private static AlertDialog progress(Activity activity, int message) {
        return new AlertDialog.Builder(activity).setMessage(message).setCancelable(false).show();
    }

    private static void finish(Activity activity, AlertDialog progress, Runnable action) {
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            progress.dismiss();
            action.run();
        });
    }

    private static void notify(Activity activity, int message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
