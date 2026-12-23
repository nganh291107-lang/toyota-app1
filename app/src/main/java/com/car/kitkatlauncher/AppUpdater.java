package com.car.kitkatlauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StrictMode;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Tự cập nhật từ trang "Releases" của một kho GitHub công khai.
 * Cách ra bản mới: tạo một release, đính tệp APK (tên có số bản, ví dụ CarKitKatLauncher-2.15.apk) rồi bấm Publish.
 * Tệp tải về chỉ được cài khi đúng là app này, số bản cao hơn và cùng chữ ký; Android cũng tự kiểm chữ ký lần nữa.
 */
final class AppUpdater {

    /** "tên-tài-khoản/tên-kho" trên GitHub. Để trống thì chức năng tự cập nhật tắt. */
    static final String REPO = "nganh291107-lang/toyota-app";

    private static final String FILE_NAME = "Toyota-cap-nhat.apk";
    private static final long MAX_BYTES = 100L << 20;
    private static final Pattern VERSION = Pattern.compile("\\d+(\\.\\d+)+");

    /** Câu cho người dùng đọc trong bảng chẩn đoán. */
    static volatile String status = REPO.length() == 0 ? "chưa gắn kho GitHub" : "chưa kiểm tra";
    /** true nếu lần kiểm tra vừa rồi hỏng vì mạng hay máy chủ bận, đáng thử lại. */
    static volatile boolean worthRetrying = false;

    static final class Release {
        final String version;
        final String url;
        final long size;

        Release(String version, String url, long size) {
            this.version = version;
            this.url = url;
            this.size = size;
        }
    }

    private AppUpdater() {
    }

    /** @return bản APK trong câu trả lời "latest release" của GitHub, hoặc null nếu release đó không đính APK */
    static Release parse(String json) throws Exception {
        JSONObject release = new JSONObject(json);
        JSONArray assets = release.optJSONArray("assets");
        for (int i = 0; assets != null && i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            String name = asset.optString("name", "");
            String url = asset.optString("browser_download_url", "");
            // Bản chạy thử không bao giờ được tự cài lên xe.
            if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk") || name.contains("THU") || !url.startsWith("https://")) continue;
            String version = versionIn(name);
            if (version == null) version = versionIn(release.optString("tag_name", ""));
            if (version != null) return new Release(version, url, asset.optLong("size", 0L));
        }
        return null;
    }

    static String versionIn(String text) {
        Matcher m = VERSION.matcher(text == null ? "" : text);
        return m.find() ? m.group() : null;
    }

    /** So từng số một: 2.10 mới hơn 2.9. */
    static boolean isNewer(String candidate, String current) {
        String a = versionIn(candidate);
        String b = versionIn(current);
        if (a == null || b == null) return false;
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long p = i < x.length ? Long.parseLong(x[i]) : 0;
            long q = i < y.length ? Long.parseLong(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    /** Chạy ở luồng nền. @return tệp APK mới đã tải và kiểm tra, hoặc null (lý do nằm ở {@link #status}) */
    static synchronized File checkAndDownload(Context context, OkHttpClient base) {
        worthRetrying = false;
        if (REPO.length() == 0) {
            status = "chưa gắn kho GitHub";
            return null;
        }
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo own = pm.getPackageInfo(context.getPackageName(), 0);
            OkHttpClient client = base.newBuilder()
                    .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                    .build();
            status = "đang hỏi GitHub...";
            Release release;
            Response answer = client.newCall(new Request.Builder()
                    .url("https://api.github.com/repos/" + REPO + "/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Toyota-launcher")
                    .build()).execute();
            try {
                if (answer.code() == 404) {
                    status = "kho chưa có bản phát hành nào";
                    return null;
                }
                if (!answer.isSuccessful() || answer.body() == null) {
                    worthRetrying = true;
                    status = "GitHub trả lời " + answer.code() + ", sẽ thử lại";
                    return null;
                }
                release = parse(answer.body().string());
            } finally {
                answer.close();
            }
            if (release == null || !isNewer(release.version, own.versionName)) {
                status = "đang là bản mới nhất (" + own.versionName + ")";
                return null;
            }
            File file = target(context);
            if (!isGoodApk(context, file, own.versionCode)) {
                status = "đang tải bản " + release.version + "...";
                download(client, release, file);
                if (!isGoodApk(context, file, own.versionCode)) {
                    file.delete();
                    status = "tệp bản " + release.version + " không hợp lệ (sai chữ ký hoặc số bản), không cài";
                    return null;
                }
            }
            status = "đã tải bản " + release.version + ", chờ cài";
            return file;
        } catch (Exception e) {
            worthRetrying = true;
            status = "chưa tải được (" + e.getClass().getSimpleName() + "), sẽ thử lại";
            return null;
        }
    }

    /** Trình cài của Android phải đọc được tệp, nên để ở thư mục Download chung; không có thẻ nhớ thì để trong app. */
    private static File target(Context context) {
        if (Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if ((dir.isDirectory() || dir.mkdirs()) && dir.canWrite()) return new File(dir, FILE_NAME);
        }
        return new File(context.getFilesDir(), FILE_NAME);
    }

    private static void download(OkHttpClient client, Release release, File file) throws IOException {
        File part = new File(file.getPath() + ".part");
        Response answer = client.newCall(new Request.Builder().url(release.url)
                .header("User-Agent", "Toyota-launcher").build()).execute();
        try {
            if (!answer.isSuccessful() || answer.body() == null) throw new IOException("HTTP " + answer.code());
            InputStream in = answer.body().byteStream();
            OutputStream out = new FileOutputStream(part);
            long total = 0;
            try {
                byte[] buffer = new byte[16 * 1024];
                for (int n; (n = in.read(buffer)) > 0; ) {
                    total += n;
                    if (total > MAX_BYTES) throw new IOException("tệp quá lớn");
                    out.write(buffer, 0, n);
                }
            } finally {
                out.close();
            }
            if (release.size > 0 && total != release.size) throw new IOException("tải thiếu");
            file.delete();
            if (!part.renameTo(file)) throw new IOException("không lưu được");
            file.setReadable(true, false);
        } finally {
            answer.close();
            part.delete();
        }
    }

    @SuppressWarnings("deprecation")
    private static boolean isGoodApk(Context context, File file, int currentCode) {
        if (!file.isFile()) return false;
        PackageManager pm = context.getPackageManager();
        PackageInfo next = pm.getPackageArchiveInfo(file.getPath(), PackageManager.GET_SIGNATURES);
        if (next == null || !context.getPackageName().equals(next.packageName) || next.versionCode <= currentCode) return false;
        try {
            Signature[] mine = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES).signatures;
            // Vài bản Android không đọc được chữ ký của tệp chưa cài; khi đó để trình cài đặt kiểm.
            if (next.signatures == null || mine == null) return true;
            return new HashSet<>(Arrays.asList(mine)).equals(new HashSet<>(Arrays.asList(next.signatures)));
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Máy đã được root sẵn từ trước hay chưa (app không tự root gì cả). */
    static boolean isRooted() {
        return new File("/system/bin/su").exists() || new File("/system/xbin/su").exists() || new File("/sbin/su").exists();
    }

    /** Chỉ cho máy đã root sẵn, chạy ở luồng nền. Cài được thì Android tự đóng app này ngay giữa chừng. */
    static boolean installSilently(File file) {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", "pm install -r '" + file.getPath() + "'")
                    .redirectErrorStream(true).start();
            final Process running = process;
            Thread watchdog = new Thread(() -> {
                try {
                    Thread.sleep(90_000L);
                    running.destroy(); // hộp hỏi quyền root không ai bấm thì đừng treo mãi
                } catch (InterruptedException ignored) {
                }
            });
            watchdog.start();
            BufferedReader out = new BufferedReader(new InputStreamReader(process.getInputStream(), "UTF-8"));
            boolean success = false;
            for (String line; (line = out.readLine()) != null; ) success |= line.contains("Success");
            watchdog.interrupt();
            return success;
        } catch (Exception e) {
            return false;
        } finally {
            if (process != null) process.destroy();
        }
    }

    /** Mở màn hình cài đặt của Android; người dùng bấm "Cài đặt". */
    static void openInstaller(Context context, File file) {
        if (Build.VERSION.SDK_INT >= 24) StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder().build());
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(Uri.fromFile(file), "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }
}
