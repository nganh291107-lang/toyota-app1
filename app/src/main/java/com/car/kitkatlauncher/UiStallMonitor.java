package com.car.kitkatlauncher;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Canh luồng giao diện: khi nó khựng lâu (bấm không ăn) thì ghi lại lúc đó đang chạy đoạn mã nào. Trên xe không đo
 * được bằng công cụ của Android Studio, nên đây là cách duy nhất để biết app giật ở đâu thay vì đoán.
 */
final class UiStallMonitor {

    private static final long BEAT_EVERY_MS = 500L;
    private static final long STALL_MS = 900L;

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile long lastBeatMs;
    /** Tăng mỗi lần bật hoặc tắt; luồng canh của lần bật cũ thấy số đổi thì tự dừng. */
    private volatile int session;
    private boolean running;

    private final Runnable beat = new Runnable() {
        @Override
        public void run() {
            lastBeatMs = SystemClock.uptimeMillis();
            main.postDelayed(this, BEAT_EVERY_MS);
        }
    };

    /** Gọi trên luồng giao diện, khi màn hình đang hiện. */
    void start() {
        if (running) return;
        running = true;
        final int mine = ++session;
        lastBeatMs = SystemClock.uptimeMillis();
        main.postDelayed(beat, BEAT_EVERY_MS);
        CarThreads.start("ui-stall-watch", CarThreads.CAN_WAIT, () -> watch(mine));
    }

    void stop() {
        running = false;
        session++;
        main.removeCallbacks(beat);
    }

    private void watch(int mine) {
        String stalledAt = null;
        long lastGoodBeatMs = 0L;
        while (session == mine) {
            SystemClock.sleep(300L);
            long beatMs = lastBeatMs;
            boolean late = SystemClock.uptimeMillis() - beatMs > BEAT_EVERY_MS + STALL_MS;
            if (late && stalledAt == null) {
                lastGoodBeatMs = beatMs;
                stalledAt = describe(Looper.getMainLooper().getThread().getStackTrace());
            } else if (!late && stalledAt != null) {
                NetTrace.add("Giao diện khựng " + (beatMs - lastGoodBeatMs - BEAT_EVERY_MS) + " ms tại " + stalledAt);
                stalledAt = null;
            }
        }
    }

    /** Ba lớp gọi gần nhất thuộc về app, bỏ qua các lớp của Android và Java. */
    static String describe(StackTraceElement[] stack) {
        StringBuilder out = new StringBuilder();
        int shown = 0;
        for (StackTraceElement e : stack) {
            String cls = e.getClassName();
            boolean system = cls.startsWith("android.") || cls.startsWith("java.") || cls.startsWith("com.android.")
                    || cls.startsWith("dalvik.") || cls.startsWith("libcore.");
            if (system && !(shown == 0 && out.length() == 0)) continue;
            if (out.length() > 0) out.append(" < ");
            out.append(cls.substring(cls.lastIndexOf('.') + 1)).append('.').append(e.getMethodName())
                    .append(':').append(e.getLineNumber());
            if (!system && ++shown >= 3) break;
        }
        return out.toString();
    }
}
