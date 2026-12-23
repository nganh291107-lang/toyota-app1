package com.car.kitkatlauncher;

import android.os.Build;
import android.os.SystemClock;

/**
 * Nhịp chung cho mọi thứ tự chuyển động (đĩa nhạc quay, bản đồ trôi theo xe). Cùng một nhịp thì Android vẽ chung trong một
 * khung hình; mỗi thứ một nhịp riêng thì đầu xe phải vẽ gấp đôi số khung hình mà mắt không thấy mượt hơn.
 */
final class FramePacer {

    /** Android 4.x chạy trên đầu xe chip yếu: 22 hình mỗi giây. Máy mới hơn: 30 hình. */
    private static final long FRAME_MS = Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP ? 45L : 33L;

    private FramePacer() {
    }

    /** Còn bao lâu nữa tới nhịp kế tiếp. */
    static long untilNextFrame() {
        return delayFrom(SystemClock.uptimeMillis(), FRAME_MS);
    }

    static long delayFrom(long nowMs, long frameMs) {
        return frameMs - nowMs % frameMs;
    }
}
