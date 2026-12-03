package io.github.abdurazaaqmohammed.util.misc;

import static android.content.Context.DOWNLOAD_SERVICE;

import android.app.DownloadManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textview.MaterialTextView;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.noties.markwon.Markwon;

public class UpdateUtil {

    public static final String PREF_LAST_VER_CHECKED = "lastVerChecked";
    public static final String PREF_LAST_SHOWN_AT = "lastUpdateDialogAt";
    public static final String PREF_LAST_CHECK_AT = "lastUpdateCheckAt";
    public static final String PREF_DOWNLOAD_ID = "downloadId";
    public static final String PREF_PENDING_VERSION = "pendingUpdateVersion";

    /** True when dotted version a is greater than b (numeric per component). */
    static boolean isNewer(String a, String b) {
        if (TextUtils.isEmpty(b)) return true;
        String[] x = a.split("\\."), y = b.replaceAll("[^0-9.].*$", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int xi = 0, yi = 0;
            try { xi = i < x.length ? Integer.parseInt(x[i]) : 0; } catch (Exception ignored) { }
            try { yi = i < y.length ? Integer.parseInt(y[i]) : 0; } catch (Exception ignored) { }
            if (xi != yi) return xi > yi;
        }
        return false;
    }

    /** Shows "updated successfully" once, on the first launch after an update the user started here. */
    public static void notifyIfJustUpdated(AppCompatActivity context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String pending = prefs.getString(PREF_PENDING_VERSION, null);
        if (TextUtils.isEmpty(pending)) return;
        String cur;
        try {
            cur = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return;
        }
        if (!isNewer(pending, cur)) {
            prefs.edit().remove(PREF_PENDING_VERSION).apply();
            Extensions.showMessage(context, R.string.updated_successfully);
        }
    }
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    /** Tag that names an app version: "1.0.9" or "v1.0.9". */
    private static final Pattern VERSION_TAG =
            Pattern.compile("^v?(\\d+(?:\\.\\d+)*)(?:-ar)?$");

    /** The app's own APK asset, e.g. MP-Manager.1.0.9.apk. */
    private static final String APP_APK_PREFIX = "mp-manager-arabic";

    /** An MP-Manager release: newest first, tag, APK asset and changelog. */
    private static final class AppRelease {
        String version;
        String apkName;
        String apkUrl;
        String changelog;
    }

    /**
     * Automatic check for start, resume and right after an update. Runs on every open and every
     * return to the app, skipping only a check that ran in the last 10 seconds or while the prompt is on screen.
     */
    private static volatile AlertDialog SHOWN_DIALOG = null;

    private static boolean updateDialogShowing() {
        AlertDialog d = SHOWN_DIALOG;
        return d != null && d.isShowing();
    }
    private static volatile long lastAutoCheckAt = 0;

    public static void checkIfDue(AppCompatActivity context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String cur = "";
        try {
            cur = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception ignored) { }
        long now = System.currentTimeMillis();
        if (updateDialogShowing()) return;
        if (now - lastAutoCheckAt < 10L * 1000) return;
        lastAutoCheckAt = now;
        prefs.edit().putLong(PREF_LAST_CHECK_AT, now).putString("lastCheckedAppVersion", cur).apply();
        checkForUpdates(false, context);
    }

    public static void checkForUpdates(boolean toast, AppCompatActivity context) {
        Resources rss = context.getResources();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String lastVerChecked = prefs.getString(PREF_LAST_VER_CHECKED, null);
        AppExecutors.io().execute(() -> {
            try {
                String json = read(getHttpURLConnection());
                String currentVer;
                try {
                    currentVer = (context).getPackageManager().getPackageInfo((context).getPackageName(), 0).versionName;
                } catch (Exception e) {
                    currentVer = null;
                }
                AppRelease release = latestAppRelease(json);
                if (release == null) {
                    if (toast) Extensions.showMessage(context, R.string.no_update_found);
                    return;
                }
                boolean newVer = isNewer(release.version, currentVer);
                if (!newVer) {
                    if (toast) Extensions.showMessage(context, R.string.no_update_found);
                    return;
                }
                if (updateDialogShowing()) return;
                String filename = release.apkName;
                String link = release.apkUrl;
                Markwon markwon = Markwon.create(context);

                DisplayMetrics dm = rss.getDisplayMetrics();
                MaterialTextView tv = new MaterialTextView(context);
                tv.setMaxHeight(dm.heightPixels / 2);
                markwon.setMarkdown(tv, release.changelog);
                int p = (int) (16 * dm.density + 0.5f);
                tv.setPadding(p, p, p, p);

                MAIN_HANDLER.post(() -> {
                    if (updateDialogShowing() || context.isFinishing() || context.isDestroyed()) return;
                    AlertDialog alertDialog = new MaterialAlertDialogBuilder(context)
                            .setTitle(rss.getString(R.string.new_ver, release.version)).setView(tv)
                            .setPositiveButton(rss.getString(R.string.update), (dialog, which) -> {
                                prefs.edit().putString(PREF_PENDING_VERSION, release.version).apply();
                                startDownload(context, link, filename);
                            })
                                    .setNegativeButton(rss.getString(R.string.update_open_release), (dialog, which) -> context
                                            .startActivity(new Intent(Intent.ACTION_VIEW).setData(Uri.parse(
                                                    "https://github.com/mhmdalsrjany41-beep/MP-Manager-Arabic/releases/tag/" + release.version))))
                                    .setNeutralButton(rss.getString(android.R.string.cancel), null).create();
                    alertDialog.setOnDismissListener(dialog -> { SHOWN_DIALOG = null; prefs.edit()
                            .putString(PREF_LAST_VER_CHECKED, release.version)
                            .putLong(PREF_LAST_SHOWN_AT, System.currentTimeMillis()).apply(); });
                    SHOWN_DIALOG = alertDialog;
                    alertDialog.show();
                    DialogUtil.keepButtonsHorizontal(alertDialog);
                    alertDialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnLongClickListener(v -> {
                        Extensions.showMessage(context, link);
                        return false;
                    });
                });
            } catch (Exception e) {
                if (toast) Extensions.showMessage(context, R.string.failed_to_check_for_update);
            }
        });
    }

    private static void startDownload(AppCompatActivity context, String link, String filename) {
        Resources rss = context.getResources();
        float d = rss.getDisplayMetrics().density;
        android.widget.LinearLayout box = new android.widget.LinearLayout(context);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (24 * d);
        box.setPadding(pad, pad, pad, pad / 2);
        android.widget.TextView label = new android.widget.TextView(context);
        label.setTextSize(16);
        android.widget.ProgressBar bar = new android.widget.ProgressBar(context, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        box.addView(label);
        box.addView(bar, new android.widget.LinearLayout.LayoutParams(-1, -2));
        label.setText(rss.getString(R.string.update_downloading, 0));

        final DownloadManager dm = (DownloadManager) context.getSystemService(DOWNLOAD_SERVICE);
        final long[] id = {-1};
        final boolean[] stop = {false};
        final AlertDialog[] dlg = new AlertDialog[1];
        dlg[0] = new MaterialAlertDialogBuilder(context)
                .setView(box).setCancelable(false)
                .setNegativeButton(rss.getString(android.R.string.cancel), (x, w) -> {
                    stop[0] = true;
                    try { if (id[0] != -1) dm.remove(id[0]); } catch (Exception ignored) { }
                })
                .create();
        dlg[0].show();
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(link))
                    .setTitle(filename).setDescription(filename)
                    .setMimeType("application/vnd.android.package-archive")
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
            id[0] = dm.enqueue(request);
        } catch (Exception e) {
            dlg[0].dismiss();
            downloadFailed(context, link, filename);
            return;
        }
        Runnable[] poll = new Runnable[1];
        poll[0] = () -> {
            if (stop[0] || context.isFinishing() || context.isDestroyed()) return;
            int status = -1;
            long got = 0, total = 0;
            String uri = null;
            try (android.database.Cursor c = dm.query(new DownloadManager.Query().setFilterById(id[0]))) {
                if (c != null && c.moveToFirst()) {
                    status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    uri = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                } else {
                    dlg[0].dismiss();
                    return;
                }
            } catch (Exception ignored) { }
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                dlg[0].dismiss();
                try {
                    java.io.File f = new java.io.File(Uri.parse(uri).getPath());
                    if (!sameSigner(context, f)) {
                        downloadFailed(context, link, filename);
                        return;
                    }
                    io.github.abdurazaaqmohammed.feature.apk.InstallUtil.installApkWithDialog(context, f);
                } catch (Exception e) {
                    downloadFailed(context, link, filename);
                }
                return;
            }
            if (status == DownloadManager.STATUS_FAILED) {
                dlg[0].dismiss();
                try { dm.remove(id[0]); } catch (Exception ignored) { }
                downloadFailed(context, link, filename);
                return;
            }
            if (total > 0) {
                int pct = (int) (got * 100 / total);
                bar.setIndeterminate(false);
                bar.setProgress(pct);
                label.setText(rss.getString(R.string.update_downloading, pct));
            }
            MAIN_HANDLER.postDelayed(poll[0], 300);
        };
        MAIN_HANDLER.postDelayed(poll[0], 300);
    }

    /** The downloaded update must be signed with the same certificate as the running app. */
    @SuppressWarnings("deprecation")
    private static boolean sameSigner(AppCompatActivity context, java.io.File apk) {
        try {
            android.content.pm.PackageManager pm = context.getPackageManager();
            android.content.pm.PackageInfo cur = pm.getPackageInfo(context.getPackageName(), android.content.pm.PackageManager.GET_SIGNATURES);
            android.content.pm.PackageInfo dl = pm.getPackageArchiveInfo(apk.getPath(), android.content.pm.PackageManager.GET_SIGNATURES);
            if (cur == null || dl == null || cur.signatures == null || dl.signatures == null
                    || cur.signatures.length == 0 || dl.signatures.length == 0) return false;
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] a = md.digest(cur.signatures[0].toByteArray());
            byte[] b = md.digest(dl.signatures[0].toByteArray());
            return java.security.MessageDigest.isEqual(a, b);
        } catch (Exception e) {
            return false;
        }
    }

    private static void downloadFailed(AppCompatActivity context, String link, String filename) {
        Resources rss = context.getResources();
        new MaterialAlertDialogBuilder(context)
                .setMessage(rss.getString(R.string.update_download_failed))
                .setPositiveButton(rss.getString(R.string.update_retry), (x, w) -> startDownload(context, link, filename))
                .setNegativeButton(rss.getString(android.R.string.cancel), null)
                .show();
    }

    /**
     * Newest release that is actually the app: a version tag plus an
     * MP-Manager.*.apk asset. The repo also hosts distribution releases
     * (tool-packs, native-tools) that share this API but are not app
     * updates, so they must not be offered as one.
     */
    private static AppRelease latestAppRelease(String json) throws Exception {
        JSONArray releases = new JSONArray(json);
        AppRelease latest = null;
        // Always the highest version of all releases, whatever their order or gaps between them.
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null || release.optBoolean("draft", false)) continue;
            String tag = release.optString("tag_name", "").trim();
            Matcher tagMatcher = VERSION_TAG.matcher(tag);
            if (!tagMatcher.find()) continue;
            JSONArray assets = release.optJSONArray("assets");
            if (assets == null) continue;
            AppRelease best = null;
            for (int j = 0; j < assets.length(); j++) {
                JSONObject asset = assets.optJSONObject(j);
                if (asset == null) continue;
                String name = asset.optString("name", "");
                String url = asset.optString("browser_download_url", "");
                String lower = name.toLowerCase();
                if (!lower.startsWith(APP_APK_PREFIX) || !lower.endsWith(".apk") || url.isEmpty()) continue;
                boolean universal = lower.contains("universal");
                if (best != null && !universal) continue;
                AppRelease out = new AppRelease();
                out.version = tagMatcher.group(1);
                out.apkName = name;
                out.apkUrl = url;
                out.changelog = release.optString("body", "");
                best = out;
                if (universal) break;
            }
            if (best != null && (latest == null || isNewer(best.version, latest.version))) latest = best;
        }
        return latest;
    }

    private static String read(HttpURLConnection conn) throws IOException {
        try (InputStream inputStream = conn.getInputStream();
             InputStreamReader in = new InputStreamReader(inputStream);
             BufferedReader reader = new BufferedReader(in)) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            return sb.toString();
        }
    }

    @NonNull
    private static HttpURLConnection getHttpURLConnection() throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL("https://api.github.com/repos/mhmdalsrjany41-beep/MP-Manager-Arabic/releases").openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36 Edg/128.0.0.0");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("Cache-Control", "no-cache");
        conn.setUseCaches(false);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        return conn;
    }
}