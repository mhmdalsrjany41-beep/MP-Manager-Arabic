package io.github.abdurazaaqmohammed.util.misc;

import android.app.Activity;
import androidx.appcompat.app.AppCompatActivity;
import io.github.abdurazaaqmohammed.feature.apk.SignWrapper;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.InstallUtil;

/**
 * Builds a Gradle project online: zips it, pushes it to a private repository in the
 * user's own GitHub account, lets GitHub Actions build it, then downloads the APK.
 * The token lives only in a private preferences file that is excluded from backups and
 * from the settings export. It is sent only to api.github.com and never logged.
 */
public final class GithubBuild {
    private static final String PREFS = "github_build_prefs";
    private static final String KEY = "token";
    private static final String REPO = "mp-manager-builds";
    private static final String API = "https://api.github.com";
    private static final long MAX_ZIP = 25L * 1024 * 1024;

    private static final String ENC = "enc1:";
    private static final String ALIAS = "github_token_key";

    private GithubBuild() {}

    private static javax.crypto.SecretKey aesKey() throws Exception {
        java.security.KeyStore ks = java.security.KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (javax.crypto.SecretKey) ks.getKey(ALIAS, null);
        javax.crypto.KeyGenerator g = javax.crypto.KeyGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new android.security.keystore.KeyGenParameterSpec.Builder(ALIAS, android.security.keystore.KeyProperties.PURPOSE_ENCRYPT | android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    private static String encrypt(String plain) throws Exception {
        javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        c.init(javax.crypto.Cipher.ENCRYPT_MODE, aesKey());
        byte[] out = c.doFinal(plain.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return android.util.Base64.encodeToString(c.getIV(), android.util.Base64.NO_WRAP) + ":" + android.util.Base64.encodeToString(out, android.util.Base64.NO_WRAP);
    }

    private static String decrypt(String data) throws Exception {
        String[] p = data.split(":", -1);
        javax.crypto.Cipher c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        c.init(javax.crypto.Cipher.DECRYPT_MODE, aesKey(), new javax.crypto.spec.GCMParameterSpec(128, android.util.Base64.decode(p[0], android.util.Base64.NO_WRAP)));
        return new String(c.doFinal(android.util.Base64.decode(p[1], android.util.Base64.NO_WRAP)), java.nio.charset.StandardCharsets.UTF_8);
    }

    public static String getToken(Context c) {
        String v = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "");
        if (v.startsWith(ENC)) {
            try { return decrypt(v.substring(ENC.length())); } catch (Exception e) { return ""; }
        }
        return v;
    }

    public static void setToken(Context c, String token) {
        SharedPreferences.Editor e = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (token == null || token.trim().isEmpty()) e.remove(KEY); else {
            String t = token.trim();
            try { t = ENC + encrypt(t); } catch (Exception ignored) { }
            e.putString(KEY, t);
        }
        e.apply();
    }

    /** True when the folder is the root of a Gradle project. */
    public static boolean isGradleRoot(File dir) {
        String[] n = dir.list();
        if (n == null) return false;
        for (String s : n) {
            if (s.equals("settings.gradle") || s.equals("settings.gradle.kts")
                    || s.equals("build.gradle") || s.equals("build.gradle.kts")) return true;
        }
        return false;
    }

    /** Finds a Gradle project root in this folder or a parent (up to 8 levels), or null. */
    public static File findGradleRoot(File dir) {
        for (int i = 0; i < 8 && dir != null; i++, dir = dir.getParentFile()) {
            if (isGradleRoot(dir)) {
                File up = dir.getParentFile();
                // Prefer the folder that has settings.gradle when a module folder was found first.
                if (!new File(dir, "settings.gradle").exists() && !new File(dir, "settings.gradle.kts").exists()
                        && up != null && (new File(up, "settings.gradle").exists() || new File(up, "settings.gradle.kts").exists())) {
                    return up;
                }
                return dir;
            }
        }
        return null;
    }

    private static class Cancelled extends RuntimeException {}

    public static void start(AppCompatActivity act, File project) {
        final String token = getToken(act);
        if (token.isEmpty()) {
            new MaterialAlertDialogBuilder(act).setMessage(R.string.gh_no_token)
                    .setPositiveButton(R.string.gh_ok, null).show();
            return;
        }
        new MaterialAlertDialogBuilder(act)
                .setTitle(R.string.gh_build_title)
                .setMessage(act.getString(R.string.gh_build_confirm, project.getName()))
                .setPositiveButton(R.string.gh_start, (d, w) -> run(act, project, token))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void run(AppCompatActivity act, File project, String token) {
        final boolean[] cancel = {false};
        AlertDialog dlg = new MaterialAlertDialogBuilder(act)
                .setTitle(R.string.gh_build_title)
                .setMessage(R.string.gh_step_zip)
                .setCancelable(false)
                .setNegativeButton(android.R.string.cancel, (d, w) -> cancel[0] = true)
                .show();
        new Thread(() -> {
            File zip = new File(act.getCacheDir(), "gh_project.zip");
            try {
                status(act, dlg, R.string.gh_step_zip, null);
                zipProject(project, zip);
                if (zip.length() > MAX_ZIP) throw new IOException(act.getString(R.string.gh_too_big));
                check(cancel);

                status(act, dlg, R.string.gh_step_repo, null);
                String login = new JSONObject(call("GET", API + "/user", token, null)).getString("login");
                String repoUrl = API + "/repos/" + login + "/" + REPO;
                String branch;
                try {
                    branch = new JSONObject(call("GET", repoUrl, token, null)).getString("default_branch");
                } catch (HttpErr e) {
                    if (e.code != 404) throw e;
                    JSONObject b = new JSONObject().put("name", REPO).put("private", true).put("auto_init", true)
                            .put("description", "MP Manager online builds");
                    call("POST", API + "/user/repos", token, b.toString());
                    Thread.sleep(2500);
                    branch = new JSONObject(call("GET", repoUrl, token, null)).getString("default_branch");
                }
                check(cancel);

                putFile(repoUrl, token, branch, ".github/workflows/build.yml",
                        WORKFLOW.getBytes(StandardCharsets.UTF_8), "Update build workflow");
                check(cancel);

                status(act, dlg, R.string.gh_step_upload, null);
                byte[] data = readAll(zip);
                String sha = putFile(repoUrl, token, branch, "builds/project.zip", data, "Build " + project.getName());
                data = null;
                check(cancel);

                status(act, dlg, R.string.gh_step_wait, null);
                long runId = 0;
                for (int i = 0; i < 40 && runId == 0; i++) {
                    check(cancel);
                    Thread.sleep(4000);
                    JSONArray runs = new JSONObject(call("GET", repoUrl + "/actions/runs?head_sha=" + sha, token, null))
                            .getJSONArray("workflow_runs");
                    for (int k = 0; k < runs.length(); k++) {
                        JSONObject r = runs.getJSONObject(k);
                        if ("Build project".equals(r.optString("name"))) { runId = r.getLong("id"); break; }
                    }
                }
                if (runId == 0) throw new IOException(act.getString(R.string.gh_no_run));
                String runPage = "https://github.com/" + login + "/" + REPO + "/actions/runs/" + runId;

                JSONObject run;
                int tick = 0;
                while (true) {
                    check(cancel);
                    run = new JSONObject(call("GET", repoUrl + "/actions/runs/" + runId, token, null));
                    if ("completed".equals(run.optString("status"))) break;
                    if (++tick > 240) throw new IOException(act.getString(R.string.gh_timeout));
                    status(act, dlg, R.string.gh_step_building, String.valueOf(tick * 10 / 60));
                    Thread.sleep(10000);
                }
                if (!"success".equals(run.optString("conclusion"))) {
                    done(act, dlg, act.getString(R.string.gh_failed, runPage), null);
                    return;
                }

                status(act, dlg, R.string.gh_step_download, null);
                JSONArray arts = new JSONObject(call("GET", repoUrl + "/actions/runs/" + runId + "/artifacts", token, null))
                        .getJSONArray("artifacts");
                long artId = 0;
                for (int k = 0; k < arts.length(); k++) {
                    if ("apk-out".equals(arts.getJSONObject(k).optString("name"))) artId = arts.getJSONObject(k).getLong("id");
                }
                if (artId == 0) throw new IOException(act.getString(R.string.gh_no_apk));
                File artZip = new File(act.getCacheDir(), "gh_artifact.zip");
                download(repoUrl + "/actions/artifacts/" + artId + "/zip", token, artZip);
                List<File> apks = new ArrayList<>();
                try (ZipInputStream zin = new ZipInputStream(new FileInputStream(artZip))) {
                    ZipEntry ze;
                    while ((ze = zin.getNextEntry()) != null) {
                        String n = new File(ze.getName()).getName();
                        if (ze.isDirectory() || !n.endsWith(".apk")) continue;
                        File out = new File(project, n);
                        try (OutputStream os = new FileOutputStream(out)) { copy(zin, os); }
                        apks.add(out);
                    }
                }
                artZip.delete();
                if (apks.isEmpty()) throw new IOException(act.getString(R.string.gh_no_apk));
                final String okMsg = act.getString(R.string.gh_success, apks.get(0).getName(), project.getName());
                status(act, dlg, R.string.gh_step_sign, null);
                // Re-sign with the user's own key so the signature stays the same across builds.
                act.runOnUiThread(() -> SignWrapper.requireAuth(act, sw -> new Thread(() -> {
                    try {
                        for (File f : apks) sw.signApk(f);
                        done(act, dlg, okMsg + "\n" + act.getString(R.string.gh_signed_note), apks.get(0));
                    } catch (Exception e) {
                        done(act, dlg, okMsg + "\n" + act.getString(R.string.gh_sign_failed, String.valueOf(e.getMessage())), apks.get(0));
                    }
                }, "gh-sign").start(), () ->
                        done(act, dlg, okMsg + "\n" + act.getString(R.string.gh_not_signed), apks.get(0))));
            } catch (Cancelled c) {
                act.runOnUiThread(() -> { dlg.dismiss(); io.github.codehasan.colorpicker.extensions.Extensions.showMessage(act, act.getString(R.string.gh_cancelled)); });
            } catch (Exception e) {
                String m = e instanceof HttpErr ? ((HttpErr) e).friendly(act) : String.valueOf(e.getMessage());
                done(act, dlg, act.getString(R.string.gh_error, m), null);
            } finally {
                zip.delete();
            }
        }, "gh-build").start();
    }

    private static void check(boolean[] c) { if (c[0]) throw new Cancelled(); }

    private static void status(Activity a, AlertDialog d, int res, String arg) {
        a.runOnUiThread(() -> d.setMessage(arg == null ? a.getString(res) : a.getString(res, arg)));
    }

    private static void done(Activity a, AlertDialog d, String msg, File apk) {
        a.runOnUiThread(() -> {
            d.dismiss();
            MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(a).setTitle(R.string.gh_build_title).setMessage(msg)
                    .setNegativeButton(R.string.gh_ok, null);
            if (apk != null) b.setPositiveButton(R.string.gh_install, (x, w) -> InstallUtil.installApkWithDialog(a, apk));
            b.show();
        });
    }

    // ---- zip ----
    private static boolean skip(String name) {
        return name.equals("build") || name.equals(".gradle") || name.equals(".git") || name.equals(".idea")
                || name.equals("local.properties") || name.equals("node_modules") || name.endsWith(".apk")
                || name.endsWith(".aab") || name.endsWith(".iml");
    }

    private static void zipProject(File root, File out) throws IOException {
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(out))) {
            add(z, root, "");
        }
    }

    private static void add(ZipOutputStream z, File dir, String prefix) throws IOException {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (skip(f.getName())) continue;
            if (f.isDirectory()) { add(z, f, prefix + f.getName() + "/"); continue; }
            z.putNextEntry(new ZipEntry(prefix + f.getName()));
            try (InputStream in = new FileInputStream(f)) { copy(in, z); }
            z.closeEntry();
        }
    }

    // ---- http ----
    static class HttpErr extends IOException {
        final int code;
        HttpErr(int code, String m) { super(m); this.code = code; }
        String friendly(Context c) {
            if (code == 401) return c.getString(R.string.gh_err_401);
            if (code == 403 || code == 404) return c.getString(R.string.gh_err_403, code);
            return "HTTP " + code;
        }
    }

    private static HttpURLConnection open(String method, String url, String token) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "MP-Manager-Arabic");
        return c;
    }

    private static String call(String method, String url, String token, String body) throws IOException {
        HttpURLConnection c = open(method, url, token);
        try {
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes(StandardCharsets.UTF_8)); }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String s = in == null ? "" : new String(readStream(in), StandardCharsets.UTF_8);
            if (code >= 400) throw new HttpErr(code, "HTTP " + code);
            return s;
        } finally {
            c.disconnect();
        }
    }

    /** Creates or updates a file and returns the commit SHA. */
    private static String putFile(String repoUrl, String token, String branch, String path, byte[] data, String msg) throws Exception {
        String url = repoUrl + "/contents/" + path;
        JSONObject b = new JSONObject().put("message", msg).put("branch", branch)
                .put("content", Base64.encodeToString(data, Base64.NO_WRAP));
        try {
            b.put("sha", new JSONObject(call("GET", url + "?ref=" + branch, token, null)).getString("sha"));
        } catch (HttpErr e) {
            if (e.code != 404) throw e;
        }
        String r = call("PUT", url, token, b.toString());
        return new JSONObject(r).getJSONObject("commit").getString("sha");
    }

    private static void download(String url, String token, File out) throws IOException {
        HttpURLConnection c = open("GET", url, token);
        c.setInstanceFollowRedirects(false);
        int code = c.getResponseCode();
        if (code == 302 || code == 301 || code == 307) {
            String loc = c.getHeaderField("Location");
            c.disconnect();
            // The signed link must be fetched without the token.
            HttpURLConnection d = (HttpURLConnection) new URL(loc).openConnection();
            d.setReadTimeout(120000);
            try (InputStream in = d.getInputStream(); OutputStream os = new FileOutputStream(out)) { copy(in, os); }
            finally { d.disconnect(); }
            return;
        }
        try {
            if (code >= 400) throw new HttpErr(code, "HTTP " + code);
            try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(out)) { copy(in, os); }
        } finally { c.disconnect(); }
    }

    private static byte[] readAll(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return readStream(in); }
    }

    private static byte[] readStream(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        copy(in, bo);
        return bo.toByteArray();
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }

    private static final String WORKFLOW =
            "name: Build project\n"
            + "on:\n"
            + "  push:\n"
            + "    paths:\n"
            + "      - 'builds/project.zip'\n"
            + "jobs:\n"
            + "  build:\n"
            + "    runs-on: ubuntu-latest\n"
            + "    steps:\n"
            + "      - uses: actions/checkout@v4\n"
            + "      - uses: actions/setup-java@v4\n"
            + "        with:\n"
            + "          distribution: temurin\n"
            + "          java-version: '17'\n"
            + "      - name: Build\n"
            + "        run: |\n"
            + "          mkdir work && unzip -q builds/project.zip -d work\n"
            + "          ROOT=$(dirname \"$(find work -maxdepth 3 \\( -name settings.gradle -o -name settings.gradle.kts \\) | head -1)\")\n"
            + "          if [ \"$ROOT\" = \".\" ] || [ ! -d \"$ROOT\" ]; then ROOT=$(dirname \"$(find work -maxdepth 3 \\( -name build.gradle -o -name build.gradle.kts \\) | head -1)\"); fi\n"
            + "          cd \"$ROOT\"\n"
            + "          yes | \"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager\" --licenses > /dev/null 2>&1 || true\n"
            + "          if [ -f gradlew ]; then chmod +x gradlew && ./gradlew assembleDebug --no-daemon --stacktrace; else gradle assembleDebug --no-daemon --stacktrace; fi\n"
            + "          mkdir -p \"$GITHUB_WORKSPACE/out\"\n"
            + "          find . -path '*build/outputs/apk/*' -name '*.apk' -exec cp {} \"$GITHUB_WORKSPACE/out/\" \\;\n"
            + "      - uses: actions/upload-artifact@v4\n"
            + "        with:\n"
            + "          name: apk-out\n"
            + "          path: out/*.apk\n"
            + "          if-no-files-found: error\n";
}
