package com.car.kitkatlauncher;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.ConnectionPool;
import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Bảng "Chẩn đoán": chụp một ảnh là đủ biết nhạc YouTube hỏng ở bước nào, giao diện khựng ở đâu và phần nào làm máy
 * nặng ("Đo máy", xem {@link PerfProbe}).
 */
final class DiagnosticsDialog {

    static final String PREF_PLAIN_MAP = "diag_plain_map";
    /** Kết quả lần đo gần nhất, để đóng bảng rồi mở lại vẫn còn. */
    private static String lastMeasurement = "";

    private static final int LINES_SHOWN = 24;
    private static final String[] HOSTS = {
            "www.youtube.com", "youtubei.googleapis.com", "redirector.googlevideo.com"
    };

    private DiagnosticsDialog() {
    }

    /** @param youTube null nếu app chưa khởi động xong phần YouTube */
    static void show(final Activity activity, final String appVersion, final YouTubeResolver youTube,
            final Runnable onDismiss, final Runnable checkUpdate) {
        final int pad = CarPlayIcons.dp(activity, 14);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF151926);
        bg.setCornerRadius(pad);
        bg.setStroke(CarPlayIcons.dp(activity, 1), 0x33FFFFFF);
        root.setBackgroundDrawable(bg);

        TextView title = new TextView(activity);
        title.setText("Chẩn đoán • " + appVersion);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(15f);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        root.addView(title);

        final TextView body = new TextView(activity);
        body.setTextColor(0xFFD1D5DB);
        body.setTextSize(12f);
        body.setLineSpacing(0f, 1.1f);
        body.setText(content(activity, ""));
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = pad / 2;
        root.addView(scroll, scrollLp);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setGravity(Gravity.RIGHT);
        final Button test = makeButton(activity, "Kiểm tra mạng", 0xFF0A84FF);
        Button measure = makeButton(activity, "Đo máy " + PerfProbe.SECONDS + " giây", 0xFF248A3D);
        Button close = makeButton(activity, "Đóng", 0xFF2B354B);
        Button update = makeButton(activity, "Kiểm tra bản mới", 0xFF5856D6);
        buttons.addView(makeMapSwitch(activity));
        buttons.addView(update);
        buttons.addView(measure);
        buttons.addView(test);
        buttons.addView(close);
        root.addView(buttons);

        final AlertDialog dialog = new AlertDialog.Builder(activity).setView(root).create();
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(d -> onDismiss.run());
        close.setOnClickListener(v -> dialog.dismiss());
        update.setOnClickListener(v -> {
            dialog.dismiss();
            checkUpdate.run();
        });
        measure.setOnClickListener(v -> {
            dialog.dismiss();
            StartupSampler.askForNextStart(activity.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE));
            Toast.makeText(activity, "Đang đo " + PerfProbe.SECONDS + " giây. Cứ dùng app như bình thường",
                    Toast.LENGTH_LONG).show();
            PerfProbe.measure(activity, report -> {
                lastMeasurement = report;
                if (!activity.isFinishing()) show(activity, appVersion, youTube, onDismiss, checkUpdate);
            });
        });
        final Handler main = new Handler(Looper.getMainLooper());
        test.setOnClickListener(v -> {
            test.setEnabled(false);
            test.setText("Đang kiểm tra...");
            CarThreads.start("yt-diagnose", CarThreads.WAITED_FOR, () -> {
                final String result = checkHosts(activity.getApplicationContext())
                        + (youTube != null ? youTube.describeWays() : "");
                main.post(() -> {
                    if (!dialog.isShowing()) return;
                    test.setEnabled(true);
                    test.setText("Kiểm tra lại");
                    body.setText(content(activity, result));
                });
            });
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                    Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.86f),
                    Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.92f));
        }
    }

    private static String content(Context context, String hostResults) {
        StringBuilder sb = new StringBuilder(deviceSummary(context)).append('\n');
        sb.append("Tự cập nhật: ").append(AppUpdater.status)
                .append(" • Máy đã root: ").append(AppUpdater.isRooted() ? "có" : "không").append("\n\n");
        if (!hostResults.isEmpty()) sb.append(hostResults).append('\n');
        if (!lastMeasurement.isEmpty()) sb.append(lastMeasurement).append("\n\n");
        List<String> failures = FailureLog.read(context.getFilesDir());
        if (!failures.isEmpty()) {
            sb.append("Các lần không phát được:");
            for (String line : failures.subList(0, Math.min(5, failures.size()))) sb.append('\n').append(line);
            sb.append("\n\n");
        }
        sb.append(recentLines());
        if (!StartupSampler.report().isEmpty()) sb.append("\n\n").append(StartupSampler.report());
        return sb.toString();
    }

    /** Bản đồ hiện méo hoặc nháy thì tắt cách vẽ mượt để quay về cách vẽ lại từng khung hình. */
    private static Button makeMapSwitch(final Activity activity) {
        final SharedPreferences prefs = activity.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE);
        final Button b = makeButton(activity, "", 0xFF2B354B);
        b.setText(prefs.getBoolean(PREF_PLAIN_MAP, false) ? "Bản đồ mượt: tắt" : "Bản đồ mượt: BẬT");
        b.setOnClickListener(v -> {
            boolean plain = !prefs.getBoolean(PREF_PLAIN_MAP, false);
            prefs.edit().putBoolean(PREF_PLAIN_MAP, plain).apply();
            CarPlayRouteView.setPlainDrawing(plain);
            b.setText(plain ? "Bản đồ mượt: tắt" : "Bản đồ mượt: BẬT");
        });
        return b;
    }

    private static Button makeButton(Activity activity, String text, int color) {
        Button b = new Button(activity);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(CarPlayIcons.dp(activity, 10));
        b.setBackgroundDrawable(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                CarPlayIcons.dp(activity, 132), CarPlayIcons.dp(activity, 42));
        lp.leftMargin = CarPlayIcons.dp(activity, 10);
        lp.topMargin = CarPlayIcons.dp(activity, 8);
        b.setLayoutParams(lp);
        return b;
    }

    private static String deviceSummary(Context context) {
        StringBuilder sb = new StringBuilder();
        sb.append("Giờ máy ").append(new SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.US).format(new Date()));
        if (TlsHelper.isSystemClockSuspicious()) sb.append(" (SAI)");
        sb.append(" • Mạng: ").append(NetHealthChecker.isTransportConnected(context) ? "có" : "KHÔNG");
        sb.append(" • TLS mới: ").append(TlsHelper.isConscryptLoaded() ? "có" : "KHÔNG");
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mem);
            sb.append(" • RAM trống ").append(mem.availMem >> 20).append(" MB");
            if (mem.lowMemory) sb.append(" (THIẾU)");
        }
        Runtime rt = Runtime.getRuntime();
        sb.append(" • App dùng ").append((rt.totalMemory() - rt.freeMemory()) >> 20)
                .append('/').append(rt.maxMemory() >> 20).append(" MB");
        return sb.toString();
    }

    private static String recentLines() {
        List<String> lines = NetTrace.latest(LINES_SHOWN);
        if (lines.isEmpty()) return "Chưa có gì để ghi lại.";
        StringBuilder sb = new StringBuilder("Gần đây (mới nhất ở trên):");
        for (String line : lines) sb.append('\n').append(line);
        return sb.toString();
    }

    /** Nối thử tới từng máy chủ theo hai cách, để thấy DNS của điện thoại có trỏ sang máy chủ giả không. */
    private static String checkHosts(Context context) {
        OkHttpClient ours = TlsHelper.createYouTubeClient(context).newBuilder()
                .connectionPool(new ConnectionPool(0, 1, TimeUnit.SECONDS))
                .callTimeout(8, TimeUnit.SECONDS)
                .build();
        OkHttpClient.Builder phone = ours.newBuilder().dns(Dns.SYSTEM);
        phone.interceptors().clear();
        OkHttpClient viaPhoneDns = phone.build();
        StringBuilder sb = new StringBuilder();
        for (String host : HOSTS) {
            sb.append(host)
                    .append("\n    app: ").append(tryHttps(ours, host))
                    .append("\n    qua DNS điện thoại: ").append(tryHttps(viaPhoneDns, host))
                    .append('\n');
        }
        return sb.toString();
    }

    private static String tryHttps(OkHttpClient client, String host) {
        final long startNs = System.nanoTime();
        Request request = new Request.Builder().url("https://" + host + "/generate_204").build();
        try (Response response = client.newCall(request).execute()) {
            return "máy chủ thật, " + (System.nanoTime() - startNs) / 1_000_000L + " ms";
        } catch (Exception e) {
            return (AudioErrorText.isCertificateFailure(e) ? "MÁY CHỦ GIẢ, " : "lỗi, ") + AudioErrorText.describe(e);
        }
    }
}
