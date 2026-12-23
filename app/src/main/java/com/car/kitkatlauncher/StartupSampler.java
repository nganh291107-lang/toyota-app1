package com.car.kitkatlauncher;

import android.content.SharedPreferences;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Xem luồng giao diện bận việc gì trong vài giây đầu khi mở app. Chỉ chạy ở lần mở ngay sau khi bấm "Đo máy", vì chính
 * việc lấy mẫu cũng làm app mở chậm đi.
 */
final class StartupSampler {

    private static final String PREF_ASKED = "diag_sample_start";
    private static final long EVERY_MS = 4L;
    private static final long LENGTH_MS = 5_000L;

    private static volatile String report = "";

    private StartupSampler() {
    }

    static void askForNextStart(SharedPreferences prefs) {
        prefs.edit().putBoolean(PREF_ASKED, true).apply();
    }

    /** Gọi ngay khi bắt đầu dựng màn hình. */
    static void startIfAsked(SharedPreferences prefs) {
        if (!prefs.getBoolean(PREF_ASKED, false)) return;
        prefs.edit().remove(PREF_ASKED).apply();
        final Thread main = Looper.getMainLooper().getThread();
        CarThreads.start("perf-start", CarThreads.WAITED_FOR, () -> {
            Tally tally = new Tally();
            long startMs = SystemClock.elapsedRealtime();
            long lastMs = startMs;
            while (lastMs - startMs < LENGTH_MS) {
                SystemClock.sleep(EVERY_MS);
                long now = SystemClock.elapsedRealtime();
                tally.add(main.getStackTrace(), now - lastMs);
                lastMs = now;
            }
            report = tally.describe();
        });
    }

    /** Rỗng nếu lần mở app này không đo. */
    static String report() {
        return report;
    }

    static final class Tally {
        private final Map<String, Long> ours = new HashMap<>();
        private final Map<String, Long> systems = new HashMap<>();
        private final Map<String, Long> tips = new HashMap<>();
        private long busyMs;

        void add(StackTraceElement[] stack, long ms) {
            if (stack.length == 0 || "nativePollOnce".equals(stack[0].getMethodName())
                    || "nativePollOnce".equals(stack[Math.min(1, stack.length - 1)].getMethodName())) {
                return;
            }
            busyMs += ms;
            Set<String> once = new HashSet<>();
            for (StackTraceElement e : stack) {
                String name = name(e);
                if (once.add(name)) plus(isSystem(e) ? systems : ours, name, ms);
            }
            StringBuilder tip = new StringBuilder();
            for (int i = 0; i < Math.min(4, stack.length); i++) {
                tip.append(i == 0 ? "" : " < ").append(name(stack[i]));
            }
            plus(tips, tip.toString(), ms);
        }

        private static boolean isSystem(StackTraceElement e) {
            String cls = e.getClassName();
            return cls.startsWith("android.") || cls.startsWith("java.") || cls.startsWith("com.android.")
                    || cls.startsWith("dalvik.") || cls.startsWith("libcore.") || cls.startsWith("sun.");
        }

        private static String name(StackTraceElement e) {
            String cls = e.getClassName();
            return cls.substring(cls.lastIndexOf('.') + 1) + "." + e.getMethodName()
                    + (isSystem(e) ? "" : ":" + e.getLineNumber());
        }

        private static void plus(Map<String, Long> to, String key, long ms) {
            Long old = to.get(key);
            to.put(key, (old != null ? old : 0L) + ms);
        }

        String describe() {
            StringBuilder sb = new StringBuilder("Mở app: giao diện bận ").append(busyMs).append(" ms trong ")
                    .append(LENGTH_MS / 1000L).append(" giây đầu");
            append(sb, tips, 14);
            sb.append("\n  Mã của app, tính cả phần được gọi bên trong:");
            append(sb, ours, 45);
            sb.append("\n  Mã của Android:");
            append(sb, systems, 50);
            return sb.toString();
        }

        private static void append(StringBuilder sb, final Map<String, Long> values, int shown) {
            List<String> keys = new ArrayList<>(values.keySet());
            Collections.sort(keys, (a, b) -> values.get(b).compareTo(values.get(a)));
            for (String key : keys.subList(0, Math.min(shown, keys.size()))) {
                sb.append("\n    ").append(values.get(key)).append(" ms ").append(key);
            }
        }
    }
}
