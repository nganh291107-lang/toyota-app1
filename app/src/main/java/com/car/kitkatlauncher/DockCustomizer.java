package com.car.kitkatlauncher;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Manages customizable left CarPlay dock entries (built-in tools and installed Android apps),
 * ordering, persistence in SharedPreferences, and the interactive Dock customization dialog.
 */
public final class DockCustomizer {

    public static final String KEY_DOCK_KEYS = "custom_dock_keys_v1";
    public static final String KEY_DOCK_MIGRATED_LOCAL_TO_MUSIC = "dock_migrated_local_to_music_v1";
    public static final String KEY_DOCK_WIDTH_DP = "custom_dock_width_dp_v1";
    public static final int DEFAULT_DOCK_WIDTH_DP = 82;
    public static final int MIN_DOCK_WIDTH_DP = 54;
    public static final int MAX_DOCK_WIDTH_DP = 112;
    public static final int MAX_DOCK_ITEMS = 8;

    public static final String KEY_MAP = "builtin:map";
    public static final String KEY_MUSIC = "builtin:music";
    public static final String KEY_CALENDAR = "builtin:calendar";
    public static final String KEY_REMOTE = "builtin:remote";
    public static final String KEY_WIFI = "builtin:wifi";
    public static final String KEY_BLUETOOTH = "builtin:bluetooth";
    public static final String KEY_LOCAL = "builtin:local";
    public static final String KEY_SPEED = "builtin:speed";
    public static final String KEY_WALLPAPER = "builtin:wallpaper";
    public static final String KEY_SETTINGS = "builtin:settings";
    public static final String KEY_HOME = "builtin:home";
    public static final String PKG_PREFIX = "pkg:";

    public static final List<String> DEFAULT_KEYS = Collections.unmodifiableList(Arrays.asList(
            KEY_MAP, KEY_MUSIC, KEY_REMOTE
    ));

    public static final class BuiltinDef {
        public final String key;
        public final String label;
        public final int iconType;

        BuiltinDef(String key, String label, int iconType) {
            this.key = key;
            this.label = label;
            this.iconType = iconType;
        }
    }

    public static final List<BuiltinDef> ALL_BUILTINS = Collections.unmodifiableList(Arrays.asList(
            new BuiltinDef(KEY_MAP, "Bản đồ Apple", CarPlayIcons.ICON_MAP),
            new BuiltinDef(KEY_MUSIC, "YouTube & Nhạc", CarPlayIcons.ICON_NOW_PLAYING),
            new BuiltinDef(KEY_CALENDAR, "Lịch Apple", CarPlayIcons.ICON_CALENDAR),
            new BuiltinDef(KEY_REMOTE, "iPhone QR", CarPlayIcons.ICON_PHONE_CARPLAY),
            new BuiltinDef(KEY_WIFI, "Wi-Fi", CarPlayIcons.ICON_WIFI),
            new BuiltinDef(KEY_BLUETOOTH, "Bluetooth", CarPlayIcons.ICON_BLUETOOTH),
            new BuiltinDef(KEY_LOCAL, "Nhạc & Video xe", CarPlayIcons.ICON_LOCAL_MEDIA),
            new BuiltinDef(KEY_SPEED, "Tốc độ nổi", CarPlayIcons.ICON_SPEED_BUBBLE),
            new BuiltinDef(KEY_WALLPAPER, "Hình nền", CarPlayIcons.ICON_WALLPAPER),
            new BuiltinDef(KEY_SETTINGS, "Cài đặt xe", CarPlayIcons.ICON_SETTINGS),
            new BuiltinDef(KEY_HOME, "Toyota", CarPlayIcons.ICON_HOME)
    ));

    public static final class DockOption {
        public final String key;
        public final String label;
        public final int iconType;
        public final ResolveInfo resolveInfo;

        public DockOption(String key, String label, int iconType, ResolveInfo resolveInfo) {
            this.key = key;
            this.label = label;
            this.iconType = iconType;
            this.resolveInfo = resolveInfo;
        }
    }

    public interface HostCallback {
        void onDockItemsUpdated(List<String> newKeys);
        void onDockWidthUpdated(int newWidthDp, boolean commitPrefs);
        void onRightPanelToggled(boolean visible);
        List<DockOption> collectInstalledAppOptions();
    }

    private DockCustomizer() {
    }

    public static BuiltinDef findBuiltin(String key) {
        if (key == null) return null;
        for (BuiltinDef b : ALL_BUILTINS) {
            if (b.key.equals(key)) return b;
        }
        return null;
    }

    public static int clampDockWidthDp(int widthDp) {
        return Math.max(MIN_DOCK_WIDTH_DP, Math.min(MAX_DOCK_WIDTH_DP, widthDp));
    }

    public static List<String> parseDockKeys(String raw) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (raw != null && !raw.trim().isEmpty()) {
            String[] parts = raw.split("\\|");
            for (String p : parts) {
                String k = p != null ? p.trim() : "";
                if (k.isEmpty() || seen.contains(k)) continue;
                boolean validBuiltin = findBuiltin(k) != null;
                boolean validPkg = k.startsWith(PKG_PREFIX) && k.length() > PKG_PREFIX.length();
                if (!validBuiltin && !validPkg) continue;
                seen.add(k);
                out.add(k);
                if (out.size() >= MAX_DOCK_ITEMS) break;
            }
        }
        if (out.isEmpty()) {
            out.addAll(DEFAULT_KEYS);
        }
        return out;
    }

    public static String serializeDockKeys(List<String> keys) {
        if (keys == null || keys.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            String k = keys.get(i);
            if (k == null || k.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append('|');
            sb.append(k.trim());
        }
        return sb.toString();
    }

    /**
     * One-time helper replacing legacy {@link #KEY_LOCAL} dock slots with {@link #KEY_MUSIC}
     * in-place when {@link #KEY_MUSIC} is not already present on the dock.
     */
    public static List<String> migrateLegacyLocalToMusic(List<String> keys) {
        if (keys == null || keys.isEmpty()) return new ArrayList<>(DEFAULT_KEYS);
        List<String> out = new ArrayList<>(keys);
        int localIdx = out.indexOf(KEY_LOCAL);
        if (localIdx >= 0 && !out.contains(KEY_MUSIC)) {
            out.set(localIdx, KEY_MUSIC);
        }
        return out;
    }

    public static List<String> loadDockKeys(SharedPreferences prefs) {
        if (prefs == null) return new ArrayList<>(DEFAULT_KEYS);
        List<String> loaded = parseDockKeys(prefs.getString(KEY_DOCK_KEYS, ""));
        if (!prefs.getBoolean(KEY_DOCK_MIGRATED_LOCAL_TO_MUSIC, false)) {
            List<String> migrated = migrateLegacyLocalToMusic(loaded);
            SharedPreferences.Editor editor = prefs.edit()
                    .putBoolean(KEY_DOCK_MIGRATED_LOCAL_TO_MUSIC, true);
            if (!migrated.equals(loaded)) {
                editor.putString(KEY_DOCK_KEYS, serializeDockKeys(migrated));
            }
            editor.apply();
            return migrated;
        }
        return loaded;
    }

    public static void saveDockKeys(SharedPreferences prefs, List<String> keys) {
        if (prefs == null) return;
        prefs.edit().putString(KEY_DOCK_KEYS, serializeDockKeys(keys)).apply();
    }

    public static List<String> addDockKey(List<String> current, String key) {
        List<String> next = current != null ? new ArrayList<>(current) : new ArrayList<>();
        if (key == null || key.trim().isEmpty()) return next;
        String clean = key.trim();
        if (next.contains(clean) || next.size() >= MAX_DOCK_ITEMS) return next;
        if (findBuiltin(clean) == null && !(clean.startsWith(PKG_PREFIX) && clean.length() > PKG_PREFIX.length())) {
            return next;
        }
        next.add(clean);
        return next;
    }

    public static List<String> removeDockKeyAt(List<String> current, int index) {
        List<String> next = current != null ? new ArrayList<>(current) : new ArrayList<>();
        if (next.size() <= 1 || index < 0 || index >= next.size()) return next;
        next.remove(index);
        return next;
    }

    public static List<String> moveDockKey(List<String> current, int index, int delta) {
        List<String> next = current != null ? new ArrayList<>(current) : new ArrayList<>();
        int target = index + delta;
        if (index < 0 || index >= next.size() || target < 0 || target >= next.size()) return next;
        Collections.swap(next, index, target);
        return next;
    }

    public static String resolveLabel(Context ctx, String key) {
        BuiltinDef b = findBuiltin(key);
        if (b != null) return b.label;
        if (ctx != null && key != null && key.startsWith(PKG_PREFIX)) {
            String pkg = key.substring(PKG_PREFIX.length());
            PackageManager pm = ctx.getPackageManager();
            try {
                CharSequence cs = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                if (cs != null && cs.length() > 0) return cs.toString();
            } catch (Exception ignored) {
            }
            return pkg;
        }
        return key != null ? key : "";
    }

    public static Drawable resolveIcon(Context ctx, String key, int sizeDp) {
        return resolveIconInternal(ctx, key, sizeDp, false);
    }

    public static Drawable resolveDockIcon(Context ctx, String key, int sizeDp) {
        return resolveIconInternal(ctx, key, sizeDp, true);
    }

    private static Drawable resolveIconInternal(Context ctx, String key, int sizeDp, boolean dockGlass) {
        BuiltinDef b = findBuiltin(key);
        if (b != null) {
            return dockGlass
                    ? CarPlayIcons.createDockGlassIcon(ctx, b.iconType, sizeDp)
                    : CarPlayIcons.createSquircleIcon(ctx, b.iconType, sizeDp);
        }
        if (ctx != null && key != null && key.startsWith(PKG_PREFIX)) {
            String pkg = key.substring(PKG_PREFIX.length());
            PackageManager pm = ctx.getPackageManager();
            try {
                Drawable raw = pm.getApplicationIcon(pkg);
                return CarPlayIcons.frameAndroidAppIcon(ctx, raw, sizeDp);
            } catch (Exception ignored) {
                return CarPlayIcons.createSquircleIcon(ctx, CarPlayIcons.ICON_SETTINGS, sizeDp);
            }
        }
        return CarPlayIcons.createSquircleIcon(ctx, CarPlayIcons.ICON_SETTINGS, sizeDp);
    }

    public static void showCustomizeDialog(
            final Context ctx,
            final List<String> initialKeys,
            final int initialWidthDp,
            final boolean initialRightVisible,
            final HostCallback callback) {
        final List<String> working = new ArrayList<>(initialKeys);
        int pad = dp(ctx, 14);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(ctx, 10), pad, dp(ctx, 6));

        // 1. Điều chỉnh co / dãn độ rộng thanh Dock bên trái
        final TextView txtWidthLabel = new TextView(ctx);
        txtWidthLabel.setTextColor(Color.WHITE);
        txtWidthLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        txtWidthLabel.setText("Độ rộng thanh bên trái: " + clampDockWidthDp(initialWidthDp) + " dp");
        root.addView(txtWidthLabel);

        SeekBar sbWidth = new SeekBar(ctx);
        sbWidth.setMax(MAX_DOCK_WIDTH_DP - MIN_DOCK_WIDTH_DP);
        sbWidth.setProgress(clampDockWidthDp(initialWidthDp) - MIN_DOCK_WIDTH_DP);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(ctx, 4);
        sbLp.bottomMargin = dp(ctx, 10);
        root.addView(sbWidth, sbLp);
        sbWidth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int w = MIN_DOCK_WIDTH_DP + progress;
                txtWidthLabel.setText("Độ rộng thanh bên trái: " + w + " dp");
                if (fromUser && callback != null) {
                    callback.onDockWidthUpdated(w, false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int w = MIN_DOCK_WIDTH_DP + seekBar.getProgress();
                if (callback != null) callback.onDockWidthUpdated(w, true);
            }
        });

        final CheckBox chkRightPanel = new CheckBox(ctx);
        chkRightPanel.setText("Hiện thanh công cụ bên phải (Đồng hồ / Đang phát)");
        chkRightPanel.setTextColor(Color.WHITE);
        chkRightPanel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        chkRightPanel.setChecked(initialRightVisible);
        LinearLayout.LayoutParams chkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chkLp.bottomMargin = dp(ctx, 8);
        root.addView(chkRightPanel, chkLp);
        chkRightPanel.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (callback != null) callback.onRightPanelToggled(isChecked);
        });

        final TextView txtCountHint = new TextView(ctx);
        txtCountHint.setTextColor(0xFFAEAEB2);
        txtCountHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        root.addView(txtCountHint);

        ScrollView scroll = new ScrollView(ctx);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 210));
        scLp.topMargin = dp(ctx, 6);
        root.addView(scroll, scLp);

        final LinearLayout listBox = new LinearLayout(ctx);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);

        final Runnable[] rebuildRows = new Runnable[1];
        rebuildRows[0] = () -> {
            txtCountHint.setText("App đang ghim trên thanh trái (" + working.size() + "/" + MAX_DOCK_ITEMS + "):");
            listBox.removeAllViews();
            for (int i = 0; i < working.size(); i++) {
                final int idx = i;
                final String key = working.get(i);

                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(ctx, 4), 0, dp(ctx, 4));

                ImageView iv = new ImageView(ctx);
                iv.setImageDrawable(resolveIcon(ctx, key, 34));
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(ctx, 34), dp(ctx, 34));
                ivLp.rightMargin = dp(ctx, 10);
                row.addView(iv, ivLp);

                TextView tv = new TextView(ctx);
                tv.setText(resolveLabel(ctx, key));
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                tv.setSingleLine(true);
                row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (idx > 0) {
                    row.addView(makeMiniBtn(ctx, "↑", v -> {
                        List<String> moved = moveDockKey(working, idx, -1);
                        working.clear();
                        working.addAll(moved);
                        if (callback != null) callback.onDockItemsUpdated(working);
                        rebuildRows[0].run();
                    }));
                }
                if (idx + 1 < working.size()) {
                    row.addView(makeMiniBtn(ctx, "↓", v -> {
                        List<String> moved = moveDockKey(working, idx, 1);
                        working.clear();
                        working.addAll(moved);
                        if (callback != null) callback.onDockItemsUpdated(working);
                        rebuildRows[0].run();
                    }));
                }
                if (working.size() > 1) {
                    Button del = makeMiniBtn(ctx, "✕", v -> {
                        List<String> trimmed = removeDockKeyAt(working, idx);
                        working.clear();
                        working.addAll(trimmed);
                        if (callback != null) callback.onDockItemsUpdated(working);
                        rebuildRows[0].run();
                    });
                    del.setTextColor(0xFFFF6961);
                    row.addView(del);
                }
                listBox.addView(row);
            }
        };
        rebuildRows[0].run();

        AlertDialog.Builder dlg = new AlertDialog.Builder(ctx)
                .setTitle("Tùy chỉnh thanh tác vụ bên trái")
                .setView(root)
                .setPositiveButton("+ Thêm app", null)
                .setNeutralButton("Mặc định", (d, w) -> {
                    working.clear();
                    working.addAll(DEFAULT_KEYS);
                    sbWidth.setProgress(DEFAULT_DOCK_WIDTH_DP - MIN_DOCK_WIDTH_DP);
                    chkRightPanel.setChecked(true);
                    if (callback != null) {
                        callback.onDockWidthUpdated(DEFAULT_DOCK_WIDTH_DP, true);
                        callback.onRightPanelToggled(true);
                        callback.onDockItemsUpdated(working);
                    }
                    Toast.makeText(ctx, "Đã khôi phục thanh bên trái mặc định", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Xong", null);

        final AlertDialog shown = dlg.create();
        shown.show();
        Button btnAdd = shown.getButton(AlertDialog.BUTTON_POSITIVE);
        if (btnAdd != null) {
            btnAdd.setOnClickListener(v -> {
                if (working.size() >= MAX_DOCK_ITEMS) {
                    Toast.makeText(ctx, "Tối đa " + MAX_DOCK_ITEMS + " biểu tượng — hãy bỏ bớt trước", Toast.LENGTH_SHORT).show();
                    return;
                }
                showAddAppPicker(ctx, working, callback, rebuildRows[0]);
            });
        }
    }

    private static void showAddAppPicker(
            final Context ctx,
            final List<String> working,
            final HostCallback callback,
            final Runnable onAdded) {
        final List<DockOption> candidates = new ArrayList<>();
        Set<String> present = new HashSet<>(working);
        for (BuiltinDef b : ALL_BUILTINS) {
            if (!present.contains(b.key)) {
                candidates.add(new DockOption(b.key, "[Tiện ích] " + b.label, b.iconType, null));
            }
        }
        if (callback != null) {
            List<DockOption> installed = callback.collectInstalledAppOptions();
            if (installed != null) {
                for (DockOption opt : installed) {
                    if (opt != null && !present.contains(opt.key)) {
                        candidates.add(opt);
                    }
                }
            }
        }
        if (candidates.isEmpty()) {
            Toast.makeText(ctx, "Không còn ứng dụng nào để thêm", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] names = new CharSequence[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            names[i] = candidates.get(i).label;
        }
        new AlertDialog.Builder(ctx)
                .setTitle("Chọn app thêm vào thanh bên trái")
                .setItems(names, (d, which) -> {
                    if (which < 0 || which >= candidates.size()) return;
                    DockOption chosen = candidates.get(which);
                    List<String> updated = addDockKey(working, chosen.key);
                    working.clear();
                    working.addAll(updated);
                    if (callback != null) callback.onDockItemsUpdated(working);
                    if (onAdded != null) onAdded.run();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private static Button makeMiniBtn(Context ctx, String text, View.OnClickListener listener) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        b.setTextColor(Color.WHITE);
        b.setBackgroundResource(R.drawable.bg_chip);
        b.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 30));
        lp.leftMargin = dp(ctx, 4);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        return b;
    }

    private static int dp(Context ctx, int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }
}
