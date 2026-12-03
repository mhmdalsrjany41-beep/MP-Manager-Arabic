package io.github.abdurazaaqmohammed.feature.files;

import android.text.InputType;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Project-wide search and replace with a preview, and a per-folder change history.
 * Before any replace, the files that will change are copied to a snapshot in the app's
 * private storage, so the change can be rolled back from the history dialog.
 */
public final class ProjectTools {
    private ProjectTools() {}

    private static final long MAX_BYTES = 4L * 1024 * 1024;
    private static final int MAX_PREVIEW_LINES = 150;

    // ---------------- replace ----------------

    private static final class Hit {
        File file;
        int count;
        String sample;
    }

    public static void replaceInFiles(MainActivity a, File root) {
        if (root == null || !root.isDirectory()) {
            Extensions.showMessage(a, a.getString(R.string.pt_no_folder));
            return;
        }
        float d = a.getResources().getDisplayMetrics().density;
        int pad = (int) (20 * d);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        EditText find = field(a, R.string.pt_find, "");
        EditText repl = field(a, R.string.pt_replace_with, "");
        EditText exts = field(a, R.string.pt_extensions, "smali,xml,json,txt,html,js,css,java,kt,properties,yml,md,gradle");
        CheckBox rx = new CheckBox(a);
        rx.setText(R.string.pt_regex);
        CheckBox mc = new CheckBox(a);
        mc.setText(R.string.pt_match_case);
        mc.setChecked(true);
        for (android.view.View v : new android.view.View[]{find, repl, exts, rx, mc})
            box.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(a)
                .setTitle(a.getString(R.string.pt_replace_title, root.getName()))
                .setView(box)
                .setPositiveButton(R.string.pt_preview, (dlg, w) -> {
                    String q = find.getText().toString();
                    if (q.isEmpty()) {
                        Extensions.showMessage(a, a.getString(R.string.pt_empty_find));
                        return;
                    }
                    Pattern p;
                    try {
                        p = Pattern.compile(rx.isChecked() ? q : Pattern.quote(q), mc.isChecked() ? 0 : Pattern.CASE_INSENSITIVE);
                    } catch (Exception e) {
                        Extensions.showMessage(a, a.getString(R.string.pt_bad_regex));
                        return;
                    }
                    String r = rx.isChecked() ? repl.getText().toString() : Matcher.quoteReplacement(repl.getText().toString());
                    Set<String> ex = new HashSet<>();
                    for (String s : exts.getText().toString().split("[,; ]+")) if (!s.trim().isEmpty()) ex.add(s.trim().toLowerCase(Locale.ROOT).replace(".", ""));
                    preview(a, root, p, r, ex);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static EditText field(MainActivity a, int hint, String text) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setText(text);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        return e;
    }

    private static void preview(MainActivity a, File root, Pattern p, String repl, Set<String> ex) {
        Extensions.showMessage(a, a.getString(R.string.pt_scanning));
        new Thread(() -> {
            List<Hit> hits = new ArrayList<>();
            try {
                scan(root, p, ex, hits);
            } catch (Exception e) {
                a.runOnUiThread(() -> Extensions.showMessage(a, a.getString(R.string.pt_failed, String.valueOf(e.getMessage()))));
                return;
            }
            int files = hits.size();
            int total = 0;
            StringBuilder sb = new StringBuilder();
            int lines = 0;
            for (Hit h : hits) {
                total += h.count;
                if (lines++ < MAX_PREVIEW_LINES) {
                    sb.append(rel(root, h.file)).append("  (").append(h.count).append(")\n   ").append(h.sample).append("\n");
                }
            }
            final int ft = total;
            final String body = sb.toString();
            a.runOnUiThread(() -> {
                if (files == 0) {
                    Extensions.showMessage(a, a.getString(R.string.pt_none));
                    return;
                }
                String msg = a.getString(R.string.pt_preview_summary, files, ft) + "\n\n" + body
                        + (files > MAX_PREVIEW_LINES ? "\n" + a.getString(R.string.pt_more, files - MAX_PREVIEW_LINES) : "");
                new MaterialAlertDialogBuilder(a)
                        .setTitle(R.string.pt_preview)
                        .setMessage(msg)
                        .setPositiveButton(R.string.pt_apply, (dlg, w) -> apply(a, root, p, repl, hits))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            });
        }, "pt-scan").start();
    }

    private static void scan(File dir, Pattern p, Set<String> ex, List<Hit> out) throws IOException {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) {
                if (f.getName().equals(".git")) continue;
                scan(f, p, ex, out);
                continue;
            }
            String n = f.getName().toLowerCase(Locale.ROOT);
            int dot = n.lastIndexOf('.');
            String ext = dot < 0 ? "" : n.substring(dot + 1);
            if (!ex.isEmpty() && !ex.contains(ext)) continue;
            if (f.length() > MAX_BYTES || !f.canWrite()) continue;
            byte[] data = Files.readAllBytes(f.toPath());
            if (isBinary(data)) continue;
            String text = new String(data, StandardCharsets.UTF_8);
            Matcher m = p.matcher(text);
            int c = 0;
            String sample = null;
            while (m.find()) {
                if (sample == null) {
                    int s = text.lastIndexOf('\n', m.start()) + 1;
                    int e = text.indexOf('\n', m.end());
                    if (e < 0) e = text.length();
                    sample = text.substring(s, Math.min(e, s + 160)).trim();
                }
                c++;
                if (m.end() == m.start() && !m.hitEnd()) m.region(Math.min(m.end() + 1, text.length()), text.length());
            }
            if (c > 0) {
                Hit h = new Hit();
                h.file = f;
                h.count = c;
                h.sample = sample;
                out.add(h);
            }
        }
    }

    private static boolean isBinary(byte[] d) {
        int n = Math.min(d.length, 4096);
        for (int i = 0; i < n; i++) if (d[i] == 0) return true;
        return false;
    }

    private static void apply(MainActivity a, File root, Pattern p, String repl, List<Hit> hits) {
        new Thread(() -> {
            try {
                File snap = newSnapshot(a, root, a.getString(R.string.pt_snapshot_replace, p.pattern().length() > 40 ? p.pattern().substring(0, 40) : p.pattern()), filesOf(hits));
                int changed = 0;
                for (Hit h : hits) {
                    String text = new String(Files.readAllBytes(h.file.toPath()), StandardCharsets.UTF_8);
                    String out = p.matcher(text).replaceAll(repl);
                    if (!out.equals(text)) {
                        Files.write(h.file.toPath(), out.getBytes(StandardCharsets.UTF_8));
                        changed++;
                    }
                }
                final int fc = changed;
                a.runOnUiThread(() -> {
                    Extensions.showMessage(a, a.getString(R.string.pt_done, fc));
                    a.reloadCurrentFolder();
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> Extensions.showMessage(a, a.getString(R.string.pt_failed, String.valueOf(e.getMessage()))));
            }
        }, "pt-apply").start();
    }

    private static List<File> filesOf(List<Hit> hits) {
        List<File> l = new ArrayList<>();
        for (Hit h : hits) l.add(h.file);
        return l;
    }

    private static String rel(File root, File f) {
        String r = root.getAbsolutePath();
        String p = f.getAbsolutePath();
        return p.startsWith(r) ? p.substring(r.length()).replaceFirst("^/", "") : p;
    }


    // ---------------- project info and permission scan ----------------

    private static final String[] DANGEROUS = {
            "READ_SMS", "SEND_SMS", "RECEIVE_SMS", "READ_CONTACTS", "WRITE_CONTACTS", "READ_CALL_LOG", "WRITE_CALL_LOG",
            "CALL_PHONE", "RECORD_AUDIO", "CAMERA", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION",
            "ACCESS_BACKGROUND_LOCATION", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "MANAGE_EXTERNAL_STORAGE",
            "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "SYSTEM_ALERT_WINDOW", "REQUEST_INSTALL_PACKAGES",
            "BIND_ACCESSIBILITY_SERVICE", "BIND_DEVICE_ADMIN", "READ_CALENDAR", "WRITE_CALENDAR", "BODY_SENSORS",
            "QUERY_ALL_PACKAGES", "WRITE_SETTINGS", "INSTALL_PACKAGES", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO"};

    /** Summary of a decompiled project: manifest facts and a simple dangerous-permission scan. */
    public static void showProjectInfo(MainActivity a, File root) {
        File manifest = null;
        File dir = root;
        for (int i = 0; i < 6 && dir != null && manifest == null; i++, dir = dir.getParentFile()) {
            File m = new File(dir, "AndroidManifest.xml");
            if (m.isFile()) manifest = m;
        }
        if (manifest == null) {
            Extensions.showMessage(a, a.getString(R.string.open_project_first));
            return;
        }
        final File mf = manifest;
        new Thread(() -> {
            try {
                byte[] data = Files.readAllBytes(mf.toPath());
                if (isBinary(data) || data.length == 0 || data[0] != '<' && data[0] != (byte) 0xEF) {
                    a.runOnUiThread(() -> Extensions.showMessage(a, a.getString(R.string.pt_binary_manifest)));
                    return;
                }
                String x = new String(data, StandardCharsets.UTF_8);
                String pkg = first(x, "<manifest[^>]*?\\spackage=\"([^\"]+)\"");
                String vn = first(x, "android:versionName=\"([^\"]+)\"");
                String vc = first(x, "android:versionCode=\"([^\"]+)\"");
                String min = first(x, "android:minSdkVersion=\"([^\"]+)\"");
                String tgt = first(x, "android:targetSdkVersion=\"([^\"]+)\"");
                List<String> perms = all(x, "<uses-permission[^>]*?android:name=\"([^\"]+)\"");
                int act = all(x, "<activity[\\s>]").size(), srv = all(x, "<service[\\s>]").size(),
                        rcv = all(x, "<receiver[\\s>]").size(), prv = all(x, "<provider[\\s>]").size();
                StringBuilder sb = new StringBuilder();
                sb.append(a.getString(R.string.pt_info_package, nz(pkg))).append('\n');
                sb.append(a.getString(R.string.pt_info_version, nz(vn), nz(vc))).append('\n');
                sb.append(a.getString(R.string.pt_info_sdk, nz(min), nz(tgt))).append('\n');
                sb.append(a.getString(R.string.pt_info_components, act, srv, rcv, prv)).append("\n\n");
                sb.append(a.getString(R.string.pt_info_perms, perms.size())).append('\n');
                List<String> risky = new ArrayList<>();
                for (String pm : perms) {
                    String shortName = pm.substring(pm.lastIndexOf('.') + 1);
                    for (String dg : DANGEROUS) if (dg.equals(shortName)) { risky.add(shortName); break; }
                }
                if (risky.isEmpty()) {
                    sb.append(a.getString(R.string.pt_info_no_risky));
                } else {
                    sb.append(a.getString(R.string.pt_info_risky, risky.size())).append('\n');
                    for (String r : risky) sb.append("• ").append(r).append('\n');
                }
                appendLibraries(a, sb, mf.getParentFile());
                final String msg = sb.toString();
                a.runOnUiThread(() -> new MaterialAlertDialogBuilder(a).setTitle(R.string.pt_info_title)
                        .setMessage(msg).setPositiveButton(R.string.gh_ok, null).show());
            } catch (Exception e) {
                a.runOnUiThread(() -> Extensions.showMessage(a, a.getString(R.string.pt_failed, String.valueOf(e.getMessage()))));
            }
        }, "pt-info").start();
    }

    /** Lists the biggest code packages (from smali folders) and the native libraries of a project. */
    private static void appendLibraries(MainActivity a, StringBuilder sb, File proj) {
        java.util.Map<String, Integer> pk = new java.util.HashMap<>();
        File[] top = proj.listFiles();
        if (top != null) for (File d : top) {
            if (d.isDirectory() && d.getName().startsWith("smali")) countPackages(d, d, pk);
        }
        if (!pk.isEmpty()) {
            List<java.util.Map.Entry<String, Integer>> es = new ArrayList<>(pk.entrySet());
            es.sort((x, y) -> y.getValue() - x.getValue());
            sb.append("\n").append(a.getString(R.string.pt_info_packages)).append('\n');
            for (int i = 0; i < Math.min(15, es.size()); i++) {
                sb.append("• ").append(es.get(i).getKey()).append(" (").append(es.get(i).getValue()).append(")\n");
            }
        }
        java.util.TreeSet<String> so = new java.util.TreeSet<>();
        File lib = new File(proj, "lib");
        File[] abis = lib.listFiles();
        if (abis != null) for (File abi : abis) {
            File[] fs = abi.listFiles();
            if (fs != null) for (File f : fs) if (f.getName().endsWith(".so")) so.add(f.getName());
        }
        if (!so.isEmpty()) {
            sb.append("\n").append(a.getString(R.string.pt_info_native, so.size())).append('\n');
            int n = 0;
            for (String s : so) { if (n++ >= 25) break; sb.append("• ").append(s).append('\n'); }
        }
    }

    private static void countPackages(File root, File dir, java.util.Map<String, Integer> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) {
                countPackages(root, f, out);
            } else if (f.getName().endsWith(".smali")) {
                String r = rel(root, f.getParentFile()).replace('/', '.');
                String[] parts = r.split("\\.");
                if (parts.length < 2) continue;
                String key = parts.length >= 3 ? parts[0] + "." + parts[1] + "." + parts[2] : r;
                out.merge(key, 1, Integer::sum);
            }
        }
    }

    private static String nz(String s) { return s == null ? "-" : s; }

    private static String first(String text, String re) {
        Matcher m = Pattern.compile(re).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static List<String> all(String text, String re) {
        List<String> l = new ArrayList<>();
        Matcher m = Pattern.compile(re).matcher(text);
        while (m.find()) l.add(m.groupCount() > 0 ? m.group(1) : m.group());
        return l;
    }

    // ---------------- history ----------------

    private static File historyDir(MainActivity a, File root) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] h = md.digest(root.getAbsolutePath().getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) sb.append(String.format("%02x", h[i]));
        File d = new File(new File(a.getFilesDir(), "history"), sb.toString());
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** Copies the given files, keeping their path relative to root, and writes a label. */
    private static File newSnapshot(MainActivity a, File root, String label, List<File> files) throws Exception {
        File base = historyDir(a, root);
        File snap = new File(base, new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(new Date()));
        File data = new File(snap, "files");
        data.mkdirs();
        for (File f : files) {
            File dst = new File(data, rel(root, f));
            dst.getParentFile().mkdirs();
            copy(f, dst);
        }
        Files.write(new File(snap, "label.txt").toPath(), (label + "\n" + root.getAbsolutePath()).getBytes(StandardCharsets.UTF_8));
        // Keep the 20 newest snapshots.
        File[] all = base.listFiles(File::isDirectory);
        if (all != null && all.length > 20) {
            Arrays.sort(all);
            for (int i = 0; i < all.length - 20; i++) deleteRec(all[i]);
        }
        return snap;
    }

    public static void showHistory(MainActivity a, File root) {
        if (root == null || !root.isDirectory()) {
            Extensions.showMessage(a, a.getString(R.string.pt_no_folder));
            return;
        }
        File base;
        try {
            base = historyDir(a, root);
        } catch (Exception e) {
            Extensions.showMessage(a, a.getString(R.string.pt_failed, String.valueOf(e.getMessage())));
            return;
        }
        File[] snaps = base.listFiles(File::isDirectory);
        if (snaps == null || snaps.length == 0) {
            Extensions.showMessage(a, a.getString(R.string.pt_history_empty));
            return;
        }
        Arrays.sort(snaps);
        List<File> list = new ArrayList<>(Arrays.asList(snaps));
        java.util.Collections.reverse(list);
        String[] labels = new String[list.size()];
        for (int i = 0; i < labels.length; i++) {
            File s = list.get(i);
            String label = s.getName();
            try {
                label = new String(Files.readAllBytes(new File(s, "label.txt").toPath()), StandardCharsets.UTF_8).split("\n")[0];
            } catch (Exception ignored) { }
            int n = count(new File(s, "files"));
            labels[i] = formatName(s.getName()) + "\n" + label + " (" + n + ")";
        }
        new MaterialAlertDialogBuilder(a)
                .setTitle(a.getString(R.string.pt_history_title, root.getName()))
                .setItems(labels, (dlg, which) -> confirmRestore(a, root, list.get(which)))
                .setNegativeButton(R.string.gh_ok, null)
                .show();
    }

    private static String formatName(String n) {
        try {
            Date d = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).parse(n.substring(0, 15));
            return new SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.US).format(d);
        } catch (Exception e) {
            return n;
        }
    }

    private static void confirmRestore(MainActivity a, File root, File snap) {
        new MaterialAlertDialogBuilder(a)
                .setMessage(R.string.pt_restore_confirm)
                .setPositiveButton(R.string.pt_restore, (d, w) -> new Thread(() -> {
                    try {
                        File data = new File(snap, "files");
                        List<File> current = new ArrayList<>();
                        collect(data, data, root, current);
                        newSnapshot(a, root, a.getString(R.string.pt_snapshot_before_restore), current);
                        int n = restore(data, data, root);
                        a.runOnUiThread(() -> {
                            Extensions.showMessage(a, a.getString(R.string.pt_restored, n));
                            a.reloadCurrentFolder();
                        });
                    } catch (Exception e) {
                        a.runOnUiThread(() -> Extensions.showMessage(a, a.getString(R.string.pt_failed, String.valueOf(e.getMessage()))));
                    }
                }, "pt-restore").start())
                .setNeutralButton(R.string.pt_delete, (d, w) -> {
                    deleteRec(snap);
                    Extensions.showMessage(a, a.getString(R.string.pt_deleted));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** The files in the project that the snapshot covers, so they can be snapshotted before a restore. */
    private static void collect(File dataRoot, File dir, File projectRoot, List<File> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) collect(dataRoot, f, projectRoot, out);
            else {
                File target = new File(projectRoot, rel(dataRoot, f));
                if (target.isFile()) out.add(target);
            }
        }
    }

    private static int restore(File dataRoot, File dir, File projectRoot) throws IOException {
        int n = 0;
        File[] fs = dir.listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            if (f.isDirectory()) n += restore(dataRoot, f, projectRoot);
            else {
                File target = new File(projectRoot, rel(dataRoot, f));
                target.getParentFile().mkdirs();
                copy(f, target);
                n++;
            }
        }
        return n;
    }

    private static int count(File dir) {
        File[] fs = dir.listFiles();
        if (fs == null) return 0;
        int n = 0;
        for (File f : fs) n += f.isDirectory() ? count(f) : 1;
        return n;
    }

    private static void copy(File s, File d) throws IOException {
        try (InputStream in = new FileInputStream(s); OutputStream out = new FileOutputStream(d)) {
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        }
    }

    private static void deleteRec(File f) {
        File[] fs = f.listFiles();
        if (fs != null) for (File c : fs) deleteRec(c);
        f.delete();
    }
}
