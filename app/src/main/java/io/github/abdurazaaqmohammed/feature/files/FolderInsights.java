package io.github.abdurazaaqmohammed.feature.files;

import android.text.format.Formatter;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Read-only folder analysis tools: duplicate finder, largest files, recent files.
 * Works on plain java.io.File folders only. Deleting duplicates is the only
 * write, and only after an explicit confirmation.
 */
public final class FolderInsights {

    private static final int MAX_FILES = 200000;

    private FolderInsights() { }

    private interface Job<T> { T run(AtomicBoolean cancel) throws Exception; }
    private interface Done<T> { void accept(T result); }

    private static <T> void runWithProgress(MainActivity a, int titleRes, Job<T> job, Done<T> done) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (24 * a.getResources().getDisplayMetrics().density);
        box.setPadding(p, p, p, p);
        TextView t = new TextView(a);
        t.setText(titleRes);
        t.setTextSize(16);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        box.addView(t);
        box.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        AtomicBoolean cancel = new AtomicBoolean(false);
        AlertDialog dlg = new MaterialAlertDialogBuilder(a).setView(box).setCancelable(false)
                .setNegativeButton(android.R.string.cancel, (d, w) -> cancel.set(true)).create();
        dlg.show();
        new Thread(() -> {
            try {
                T r = job.run(cancel);
                a.runOnUiThread(() -> {
                    dlg.dismiss();
                    if (!cancel.get()) done.accept(r);
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    dlg.dismiss();
                    new MaterialAlertDialogBuilder(a).setMessage(String.valueOf(e))
                            .setPositiveButton(android.R.string.ok, null).show();
                });
            }
        }, "folder-insights").start();
    }

    private static void walk(File dir, List<File> out, AtomicBoolean cancel) {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File f : kids) {
            if (cancel.get() || out.size() >= MAX_FILES) return;
            try {
                if (java.nio.file.Files.isSymbolicLink(f.toPath())) continue;
            } catch (Exception ignored) { }
            if (f.isDirectory()) walk(f, out, cancel);
            else if (f.isFile()) out.add(f);
        }
    }

    private static String hash(File f, AtomicBoolean cancel) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cancel.get()) return null;
                md.update(buf, 0, n);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    // ---- Duplicate finder ----

    public static void findDuplicates(MainActivity a, File root) {
        if (root == null || root.getClass() != File.class || !root.isDirectory()) {
            io.github.codehasan.colorpicker.extensions.Extensions.showMessage(a, R.string.shortcut_action_unavailable);
            return;
        }
        runWithProgress(a, R.string.dup_scanning, (cancel) -> {
            List<File> files = new ArrayList<>();
            walk(root, files, cancel);
            Map<Long, List<File>> bySize = new HashMap<>();
            for (File f : files) {
                long len = f.length();
                if (len <= 0) continue;
                bySize.computeIfAbsent(len, k -> new ArrayList<>()).add(f);
            }
            List<List<File>> groups = new ArrayList<>();
            for (List<File> same : bySize.values()) {
                if (same.size() < 2) continue;
                Map<String, List<File>> byHash = new HashMap<>();
                for (File f : same) {
                    if (cancel.get()) return groups;
                    try {
                        String h = hash(f, cancel);
                        if (h != null) byHash.computeIfAbsent(h, k -> new ArrayList<>()).add(f);
                    } catch (Exception ignored) { }
                }
                for (List<File> g : byHash.values()) {
                    if (g.size() > 1) {
                        g.sort((x, y) -> Long.compare(x.lastModified(), y.lastModified()));
                        groups.add(g);
                    }
                }
            }
            groups.sort((x, y) -> Long.compare(y.get(0).length() * (y.size() - 1),
                    x.get(0).length() * (x.size() - 1)));
            return groups;
        }, groups -> showDuplicates(a, groups));
    }

    private static void showDuplicates(MainActivity a, List<List<File>> groups) {
        if (groups.isEmpty()) {
            new MaterialAlertDialogBuilder(a).setMessage(R.string.dup_none)
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        List<File> all = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Boolean> checked = new ArrayList<>();
        long wasted = 0;
        int gi = 0;
        for (List<File> g : groups) {
            gi++;
            wasted += g.get(0).length() * (g.size() - 1);
            for (int i = 0; i < g.size(); i++) {
                File f = g.get(i);
                all.add(f);
                labels.add("#" + gi + "  " + f.getName() + "  ("
                        + Formatter.formatShortFileSize(a, f.length()) + ")\n" + f.getParent());
                checked.add(i > 0); // keep the oldest copy
            }
        }
        boolean[] sel = new boolean[all.size()];
        for (int i = 0; i < sel.length; i++) sel[i] = checked.get(i);
        String title = a.getString(R.string.dup_title, groups.size(),
                Formatter.formatShortFileSize(a, wasted));
        new MaterialAlertDialogBuilder(a).setTitle(title)
                .setMultiChoiceItems(labels.toArray(new String[0]), sel, (d, i, c) -> sel[i] = c)
                .setPositiveButton(R.string.dup_delete_selected, (d, w) -> confirmDelete(a, all, sel))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void confirmDelete(MainActivity a, List<File> all, boolean[] sel) {
        int n = 0;
        long bytes = 0;
        for (int i = 0; i < sel.length; i++) if (sel[i]) { n++; bytes += all.get(i).length(); }
        if (n == 0) return;
        final int count = n;
        new MaterialAlertDialogBuilder(a)
                .setMessage(a.getString(R.string.dup_delete_confirm, n, Formatter.formatShortFileSize(a, bytes)))
                .setPositiveButton(R.string.dup_delete_selected, (d, w) -> {
                    int deleted = 0;
                    for (int i = 0; i < sel.length; i++) {
                        if (sel[i] && all.get(i).delete()) deleted++;
                    }
                    new MaterialAlertDialogBuilder(a)
                            .setMessage(a.getString(R.string.dup_deleted, deleted, count))
                            .setPositiveButton(android.R.string.ok, null).show();
                    a.reloadCurrentFolder();
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    // ---- Largest files / recent files ----

    public static void largestFiles(MainActivity a, File root) {
        listFiles(a, root, R.string.largest_title, R.string.largest_scanning,
                (x, y) -> Long.compare(y.length(), x.length()));
    }

    public static void recentFiles(MainActivity a, File root) {
        listFiles(a, root, R.string.recent_title, R.string.recent_scanning,
                (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
    }

    private static void listFiles(MainActivity a, File root, int titleRes, int scanRes,
                                  java.util.Comparator<File> order) {
        if (root == null || root.getClass() != File.class || !root.isDirectory()) {
            io.github.codehasan.colorpicker.extensions.Extensions.showMessage(a, R.string.shortcut_action_unavailable);
            return;
        }
        runWithProgress(a, scanRes, (cancel) -> {
            List<File> files = new ArrayList<>();
            walk(root, files, cancel);
            files.sort(order);
            return new ArrayList<>(files.subList(0, Math.min(50, files.size())));
        }, top -> {
            if (top.isEmpty()) {
                new MaterialAlertDialogBuilder(a).setMessage(R.string.empty_folder)
                        .setPositiveButton(android.R.string.ok, null).show();
                return;
            }
            DateFormat df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
            String[] items = new String[top.size()];
            for (int i = 0; i < items.length; i++) {
                File f = top.get(i);
                items[i] = f.getName() + "\n" + Formatter.formatShortFileSize(a, f.length()) + "  ·  "
                        + df.format(new Date(f.lastModified())) + "\n" + f.getParent();
            }
            new MaterialAlertDialogBuilder(a).setTitle(titleRes)
                    .setItems(items, (d, which) -> {
                        File parent = top.get(which).getParentFile();
                        if (parent != null) a.loadFolderInPane(parent, a.lastPaneSelected == 1);
                    })
                    .setNegativeButton(android.R.string.cancel, null).show();
        });
    }
}
