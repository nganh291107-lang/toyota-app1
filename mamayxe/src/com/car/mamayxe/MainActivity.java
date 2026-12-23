package com.car.mamayxe;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Chỉ đọc: gom thông tin máy và những chỗ có thể chứa mã cài đặt nhà máy của màn Android trên xe. Không sửa gì. */
public class MainActivity extends Activity {

    private static final Pattern SECRET = Pattern.compile(
            "(?i)(passw(or)?d|passwd|\\bpwd\\b|_pwd|pwd_|factory.?(code|pass|mode|set)|engineer.?(code|mode)|密码)");
    private static final Pattern VENDOR_APP = Pattern.compile("(?i)(factory|engineer|setting|hct|autochips|mcu|carset|carinfo|ac82)");
    private static final Pattern CONFIG_FILE = Pattern.compile("(?i).*\\.(xml|ini|cfg|conf|prop|txt|json|properties)");
    private static final String[] CONFIG_DIRS = {"/system/etc", "/system/vendor", "/vendor", "/oem", "/system/usr/share", "/custom"};
    private static final int MAX_FILE = 512 * 1024;
    private static final int MAX_CODE_APK = 16 * 1024 * 1024;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<String> openable = new ArrayList<>(); // "gói/lớp" của các màn cài đặt mở được
    private TextView body;
    private Button scan;
    private String report = "";

    @Override
    protected void onCreate(Bundle state) {
        setTheme(android.R.style.Theme_Black_NoTitleBar);
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF10131C);
        LinearLayout bar = new LinearLayout(this);
        scan = button(bar, "Quét lại");
        Button save = button(bar, "Lưu ra tệp");
        Button open = button(bar, "Mở cài đặt nhà máy");
        root.addView(bar);
        body = new TextView(this);
        body.setTextColor(0xFFE5E7EB);
        body.setTextSize(15f);
        int pad = Math.round(12 * getResources().getDisplayMetrics().density);
        body.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        scan.setOnClickListener(v -> startScan());
        save.setOnClickListener(v -> save());
        open.setOnClickListener(v -> chooseScreen());
        startScan();
    }

    private Button button(LinearLayout bar, String text) {
        Button b = new Button(this);
        b.setText(text);
        bar.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return b;
    }

    private void startScan() {
        scan.setEnabled(false);
        openable.clear();
        final StringBuilder sb = new StringBuilder("MÃ MÁY XE\n\nĐang quét, chờ chút (có thể mất 1 phút)...");
        body.setText(sb);
        new Thread(() -> {
            final List<String> screens = new ArrayList<>();
            final String result = buildReport(screens);
            main.post(() -> {
                report = result;
                body.setText(result);
                openable.addAll(screens);
                scan.setEnabled(true);
            });
        }, "quet").start();
    }

    private void progress(final String step) {
        main.post(() -> body.setText("MÃ MÁY XE\n\nĐang quét: " + step));
    }

    private String buildReport(List<String> screens) {
        StringBuilder sb = new StringBuilder("MÃ MÁY XE\n");
        section(sb, "MÁY", machine());
        progress("thuộc tính hệ thống");
        section(sb, "MÃ, MẬT KHẨU TÌM THẤY TRONG CÀI ĐẶT", settingsAndProperties());
        progress("tệp cấu hình");
        section(sb, "TRONG TỆP CẤU HÌNH", configFiles());
        progress("app cài đặt của hãng");
        section(sb, "DÃY SỐ NẰM TRONG APP CỦA HÃNG (một trong số này có thể là mã)", vendorApps(screens));
        section(sb, "MÃ HAY GẶP TRÊN MÀN ANDROID TRUNG QUỐC (chỉ là gợi ý, không chắc đúng máy bạn)",
                "8888 • 3368 • 1234 • 0000 • 126 • 1111 • 000000 • 888888 • 123456 • 5678");
        sb.append("\nLƯU Ý: trong cài đặt nhà máy, chụp ảnh lại mọi thông số TRƯỚC khi đổi. "
                + "Chọn sai độ phân giải hay loại màn hình có thể làm màn đen.\n");
        return sb.toString();
    }

    private static void section(StringBuilder sb, String title, String text) {
        sb.append("\n== ").append(title).append(" ==\n").append(text.length() == 0 ? "không thấy gì" : text).append('\n');
    }

    private String machine() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        ((ActivityManager) getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(memory);
        boolean rooted = new File("/system/bin/su").exists() || new File("/system/xbin/su").exists()
                || new File("/sbin/su").exists();
        return "Model: " + Build.MODEL
                + "\nThiết bị: " + Build.DEVICE + " • Bo mạch: " + Build.BOARD + " • Chip: " + Build.HARDWARE
                + "\nBản phần mềm: " + Build.DISPLAY
                + "\nHãng ghi trong máy: " + Build.MANUFACTURER + " / " + Build.BRAND
                + "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nMàn hình: " + dm.widthPixels + "×" + dm.heightPixels + " • " + dm.densityDpi + " dpi"
                + "\nRAM: " + (Build.VERSION.SDK_INT >= 16 ? memory.totalMem / (1024 * 1024) + " MB" : "?")
                + "\nĐã root sẵn: " + (rooted ? "CÓ" : "không")
                + "\nNgày làm phần mềm: " + property("ro.build.date");
    }

    private static String property(String name) {
        for (String line : run("getprop", name)) return line;
        return "?";
    }

    private static List<String> run(String... command) {
        List<String> lines = new ArrayList<>();
        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream(), "UTF-8"));
            for (String line; (line = in.readLine()) != null && lines.size() < 3000; ) lines.add(line);
        } catch (Exception ignored) {
        } finally {
            if (process != null) process.destroy();
        }
        return lines;
    }

    private String settingsAndProperties() {
        StringBuilder sb = new StringBuilder();
        for (String line : run("getprop")) {
            if (SECRET.matcher(line).find() || line.toLowerCase(Locale.ROOT).contains("mcu")) {
                sb.append("thuộc tính ").append(line).append('\n');
            }
        }
        for (String table : new String[]{"system", "secure", "global"}) {
            if (table.equals("global") && Build.VERSION.SDK_INT < 17) continue;
            Cursor c = null;
            try {
                c = getContentResolver().query(Uri.parse("content://settings/" + table), null, null, null, null);
                while (c != null && c.moveToNext()) {
                    String name = c.getString(c.getColumnIndex("name"));
                    String value = c.getString(c.getColumnIndex("value"));
                    // mấy mục mật khẩu có sẵn của Android không liên quan tới mã nhà máy
                    if (name != null && SECRET.matcher(name).find()
                            && !name.matches("(?i)(speak_|show_|lock|.*lockscreen).*")) {
                        sb.append("cài đặt ").append(table).append(": ").append(name).append(" = ").append(value).append('\n');
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.close();
            }
        }
        return sb.toString();
    }

    private String configFiles() {
        StringBuilder sb = new StringBuilder();
        int[] seen = {0};
        for (String dir : CONFIG_DIRS) walk(new File(dir), 0, seen, sb);
        return sb.toString();
    }

    private void walk(File file, int depth, int[] seen, StringBuilder sb) {
        if (sb.length() > 6000 || seen[0] > 2500) return;
        if (file.isDirectory()) {
            File[] children = depth < 4 ? file.listFiles() : null;
            if (children != null) for (File child : children) walk(child, depth + 1, seen, sb);
            return;
        }
        if (!CONFIG_FILE.matcher(file.getName()).matches() || file.length() > MAX_FILE || !file.canRead()) return;
        seen[0]++;
        BufferedReader in = null;
        try {
            in = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            int hits = 0;
            for (String line; hits < 6 && (line = in.readLine()) != null; ) {
                if (!SECRET.matcher(line).find()) continue;
                line = line.trim();
                sb.append(file.getPath()).append(": ").append(line.length() > 160 ? line.substring(0, 160) : line).append('\n');
                hits++;
            }
        } catch (Exception ignored) {
        } finally {
            close(in);
        }
    }

    private String vendorApps(List<String> screens) {
        StringBuilder sb = new StringBuilder();
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> apps = new ArrayList<>(pm.getInstalledApplications(0));
        // App Cài đặt của Android có rất nhiều dãy số không liên quan, nên để cuối; nhiều màn xe giấu mã trong đó.
        for (int i = 0, n = apps.size(); i < n; i++) {
            if ("com.android.settings".equals(apps.get(i).packageName)) {
                apps.add(apps.remove(i));
                break;
            }
        }
        for (ApplicationInfo app : apps) {
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) == 0 || app.sourceDir == null) continue;
            String label = String.valueOf(pm.getApplicationLabel(app));
            if (!VENDOR_APP.matcher(app.packageName + " " + label + " " + new File(app.sourceDir).getName()).find()
                    && !label.contains("工厂") && !label.contains("设置")) {
                continue;
            }
            progress(label);
            try {
                PackageInfo info = pm.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES);
                for (int i = 0; info.activities != null && i < info.activities.length; i++) {
                    ActivityInfo activity = info.activities[i];
                    String shortName = activity.name.substring(activity.name.lastIndexOf('.') + 1);
                    boolean special = shortName.matches("(?i).*(factory|engineer).*");
                    // App Cài đặt gốc có hàng chục màn Wi-Fi, Bluetooth... chỉ giữ màn chính và màn nhà máy.
                    boolean wanted = app.packageName.equals("com.android.settings")
                            ? special || activity.name.equals("com.android.settings.Settings")
                            : special || shortName.matches("(?i).*(setting|main).*");
                    String entry = app.packageName + "/" + activity.name;
                    if (activity.exported && activity.enabled && wanted && !screens.contains(entry) && screens.size() < 40) {
                        screens.add(special ? 0 : screens.size(), entry);
                    }
                }
            } catch (Exception ignored) {
            }
            if (app.packageName.startsWith("com.android.providers")) continue;
            Set<String> codes = new LinkedHashSet<>();
            boolean asksPassword = readApp(app.sourceDir, codes);
            if (codes.isEmpty()) continue;
            sb.append(label).append(" (").append(app.packageName).append(")")
                    .append(asksPassword ? " — app này CÓ HỎI MẬT KHẨU" : "").append(":\n   ");
            int shown = 0;
            // Mã nhà máy thường dài 4, 6 hoặc 8 số nên đưa lên trước.
            for (String code : byLikelihood(codes)) {
                if (shown++ == 60) {
                    sb.append("...");
                    break;
                }
                sb.append(code).append("  ");
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static List<String> byLikelihood(Set<String> codes) {
        List<String> ordered = new ArrayList<>();
        for (int length : new int[]{4, 6, 8, 3, 5, 7}) {
            for (String code : codes) if (code.length() == length) ordered.add(code);
        }
        return ordered;
    }

    /** Đọc tệp chương trình và tài nguyên của một app hệ thống (ai cũng đọc được), gom các dãy số. */
    private boolean readApp(String apkPath, Set<String> codes) {
        boolean asksPassword = false;
        List<String> strings = new ArrayList<>();
        ZipFile zip = null;
        try {
            zip = new ZipFile(apkPath);
            byte[] dex = entry(zip, "classes.dex");
            if (dex == null) {
                // Android cũ tách phần chương trình của app hệ thống ra tệp .odex nằm cạnh apk.
                File odex = new File(apkPath.replaceAll("\\.apk$", ".odex"));
                if (odex.canRead() && odex.length() <= MAX_CODE_APK) dex = readAll(new FileInputStream(odex), (int) odex.length());
            }
            if (dex != null) strings.addAll(Strings.ofDex(dex));
            byte[] resources = entry(zip, "resources.arsc");
            if (resources != null) strings.addAll(Strings.ofResources(resources));
        } catch (Throwable ignored) {
            // hết bộ nhớ hay tệp hỏng thì bỏ qua app này
        } finally {
            if (zip != null) {
                try {
                    zip.close();
                } catch (IOException ignored) {
                }
            }
        }
        for (String s : strings) {
            if (Strings.looksLikeCode(s)) codes.add(s);
            if (!asksPassword && s.length() < 80 && (SECRET.matcher(s).find())) asksPassword = true;
        }
        return asksPassword;
    }

    private static byte[] entry(ZipFile zip, String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        if (e == null || e.getSize() < 0 || e.getSize() > MAX_CODE_APK) return null;
        return readAll(zip.getInputStream(e), (int) e.getSize());
    }

    private static byte[] readAll(InputStream in, int size) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(32, size));
            byte[] buffer = new byte[16 * 1024];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            close(in);
        }
    }

    private static void close(java.io.Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (IOException ignored) {
        }
    }

    private void save() {
        if (report.length() == 0) return;
        File file = new File(Environment.getExternalStorageDirectory(), "MaMayXe.txt");
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(report.getBytes("UTF-8"));
            } finally {
                out.close();
            }
            Toast.makeText(this, "Đã lưu vào " + file.getPath(), Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Toast.makeText(this, "Không lưu được: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void chooseScreen() {
        if (openable.isEmpty()) {
            Toast.makeText(this, "Không thấy màn cài đặt nào của hãng mở được. Vào Cài đặt của màn và tìm mục "
                    + "\"Cài đặt nhà máy\" (Factory)", Toast.LENGTH_LONG).show();
            return;
        }
        final String[] items = openable.toArray(new String[0]);
        String[] shown = new String[items.length];
        for (int i = 0; i < items.length; i++) {
            int slash = items[i].indexOf('/');
            String app = items[i].substring(0, slash);
            try {
                app = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(app, 0)));
            } catch (PackageManager.NameNotFoundException ignored) {
            }
            shown[i] = app + " — " + items[i].substring(items[i].lastIndexOf('.') + 1);
        }
        new AlertDialog.Builder(this)
                .setTitle("Chọn màn để mở")
                .setItems(shown, (d, which) -> {
                    int slash = items[which].indexOf('/');
                    try {
                        startActivity(new Intent().setComponent(new ComponentName(
                                items[which].substring(0, slash), items[which].substring(slash + 1)))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (Exception e) {
                        Toast.makeText(this, "Màn này không cho mở", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }
}
