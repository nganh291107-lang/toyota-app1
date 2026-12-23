package com.car.kitkatlauncher;

/**
 * Tự làm lại một việc (phát bài, tìm bài) khi rớt mạng, giãn dần thời gian chờ giữa các lần.
 * Chỉ gọi trên luồng giao diện. Java thuần để chạy được unit test.
 */
final class ReconnectScheduler {

    interface Timer {
        void postDelayed(Runnable task, long delayMs);

        void cancel(Runnable task);

        /** Mili giây chỉ tăng, không nhảy khi xe chỉnh lại ngày giờ. */
        long nowMs();
    }

    /** Kiểu trục trặc: mỗi kiểu cần nhịp thử lại và mức kiên nhẫn khác nhau. */
    enum Trouble {
        NO_SIGNAL,
        /** Có mạng nhưng YouTube từ chối. */
        REFUSED,
        /** Có máy chủ giả đứng giữa. */
        CERTIFICATE
    }

    private static final long[] DELAYS_MS = {2_000L, 4_000L, 8_000L, 15_000L, 30_000L, 45_000L, 60_000L};
    /** Rớt mạng thì thử đều đặn để có sóng lại là nghe được ngay. Còn YouTube từ chối thì hỏi dồn chỉ tệ thêm. */
    static final long LONGEST_WAIT_FOR_SIGNAL_MS = 15_000L;
    /** Đủ để qua một đoạn đèo mất sóng. Lâu hơn nữa thì không nên tự nhiên phát lại. */
    static final long GIVE_UP_AFTER_MS = 30L * 60_000L;
    /** Chưa vào mạng nào thì có gọi cũng vô ích: chỉ xem lại thỉnh thoảng, phòng khi hệ thống quên báo có mạng. */
    static final long OFFLINE_CHECK_MS = 20_000L;
    /** Hai tiếng: điện thoại hết pin hoặc cầm xuống xe rồi quay lại vẫn nghe tiếp được. */
    static final int MAX_OFFLINE_CHECKS = 360;

    private final Timer timer;
    private Runnable waitingAction;
    private int attempts;
    private Trouble lastTrouble;
    private int sameTroubleInARow;
    /** Lúc bắt đầu trục trặc; -1 là đang yên ổn. */
    private long troubleSinceMs = -1L;
    private int offlineChecks;

    private final Runnable fire = new Runnable() {
        @Override
        public void run() {
            Runnable action = waitingAction;
            waitingAction = null;
            if (action != null) action.run();
        }
    };

    ReconnectScheduler(Timer timer) {
        this.timer = timer;
    }

    /**
     * Hẹn làm lại sau một lúc; việc đang chờ trước đó (nếu có) bị thay thế.
     *
     * @return số thứ tự của lần thử sắp tới (từ 1), hoặc 0 nếu đã thử quá lâu và không hẹn nữa.
     */
    int schedule(Runnable action, Trouble trouble) {
        cancelWaiting();
        long now = timer.nowMs();
        if (troubleSinceMs < 0L) troubleSinceMs = now;
        if (action == null || now - troubleSinceMs >= GIVE_UP_AFTER_MS) return 0;
        waitingAction = action;
        long delayMs = DELAYS_MS[Math.min(inARow(trouble), DELAYS_MS.length - 1)];
        sameTroubleInARow = inARow(trouble) + 1;
        lastTrouble = trouble;
        timer.postDelayed(fire, trouble == Trouble.REFUSED ? delayMs : Math.min(delayMs, LONGEST_WAIT_FOR_SIGNAL_MS));
        return ++attempts;
    }

    /**
     * Máy chưa vào mạng nào: ngồi chờ, không tính vào số lần thử.
     *
     * @return false nếu đã chờ quá lâu và không hẹn nữa
     */
    boolean waitForNetwork(Runnable action) {
        cancelWaiting();
        if (offlineChecks >= MAX_OFFLINE_CHECKS) return false;
        offlineChecks++;
        troubleSinceMs = -1L; // chưa vào mạng thì chưa thể nói là thử mãi không được
        waitingAction = action;
        timer.postDelayed(fire, OFFLINE_CHECK_MS);
        return true;
    }

    /** Số lần đã hẹn làm lại kể từ lần kết nối tốt gần nhất. */
    int attempts() {
        return attempts;
    }

    /** Số lần liền nhau gặp đúng kiểu trục trặc này; vừa qua đoạn mất sóng dài thì những lần mất sóng không tính vào. */
    int inARow(Trouble trouble) {
        return trouble == lastTrouble ? sameTroubleInARow : 0;
    }

    boolean isWaiting() {
        return waitingAction != null;
    }

    /** Có mạng trở lại hoặc người dùng bấm phát: không chờ nữa, làm ngay. */
    boolean runNow() {
        if (waitingAction == null) return false;
        timer.cancel(fire);
        fire.run();
        return true;
    }

    /** Đã kết nối được, hoặc người dùng chuyển sang việc khác: bỏ việc đang chờ và đếm lại từ đầu. */
    void reset() {
        cancelWaiting();
        attempts = 0;
        lastTrouble = null;
        troubleSinceMs = -1L;
        offlineChecks = 0;
    }

    private void cancelWaiting() {
        if (waitingAction != null) timer.cancel(fire);
        waitingAction = null;
    }
}
