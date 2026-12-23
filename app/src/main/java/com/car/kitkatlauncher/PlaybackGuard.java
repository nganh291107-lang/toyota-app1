package com.car.kitkatlauncher;

/**
 * Canh lúc nhạc im tiếng dù đang bật phát. Trình phát chỉ báo lỗi khi kết nối hỏng hẳn; còn khi dữ liệu về nhỏ giọt hoặc
 * đường ra loa bị treo thì nó cứ lặng lẽ chờ. Lớp này xem vị trí bài hát mỗi giây để biết nhạc có thật sự chạy không.
 * Java thuần để chạy được unit test.
 */
final class PlaybackGuard {

    /** Trình phát tự nhận là đang làm gì. */
    enum State {
        /** Đang tạm dừng, chưa có bài hoặc đã hết bài: im tiếng là đúng. */
        SILENT_ON_PURPOSE,
        WAITING_FOR_DATA,
        PLAYING
    }

    enum Verdict {
        FINE,
        /** Chờ dữ liệu quá lâu: nên nối lại từ chỗ đang nghe. */
        STARVED,
        /** Đã có dữ liệu mà bài không chạy: nên dựng lại trình phát. */
        FROZEN
    }

    static final long STARVED_AFTER_MS = 15_000L;
    static final long FROZEN_AFTER_MS = 8_000L;
    /** Chạy êm chừng này rồi thì coi như lần trục trặc trước đã qua. */
    static final long SETTLED_AFTER_MS = 30_000L;
    /** Hai lần xem cách nhau quá lâu (máy vừa ngủ, giao diện bận) thì không kết luận được gì. */
    private static final long TOO_LONG_BETWEEN_LOOKS_MS = 5_000L;
    private static final long REAL_MOVE_MS = 100L;
    private static final long EARLY_END_MS = 15_000L;

    private long lastLookMs = -1L;
    private long lastMoveMs;
    private long lastPositionMs;
    private long playedMs;

    /** Vừa nạp một luồng mới vào trình phát. */
    void restart() {
        lastLookMs = -1L;
        playedMs = 0L;
    }

    /** @param live buổi phát trực tiếp: vị trí tính theo đoạn đang phát nên gần như đứng yên, không xét được */
    Verdict look(long nowMs, State state, long positionMs, boolean live) {
        long sinceLastLook = nowMs - lastLookMs;
        boolean known = lastLookMs >= 0L && sinceLastLook <= TOO_LONG_BETWEEN_LOOKS_MS;
        lastLookMs = nowMs;
        if (!known || state == State.SILENT_ON_PURPOSE) {
            lastMoveMs = nowMs;
            lastPositionMs = positionMs;
            return Verdict.FINE;
        }
        if (state == State.PLAYING && (live || Math.abs(positionMs - lastPositionMs) >= REAL_MOVE_MS)) {
            lastMoveMs = nowMs;
            lastPositionMs = positionMs;
            playedMs += sinceLastLook;
            return Verdict.FINE;
        }
        boolean waiting = state == State.WAITING_FOR_DATA;
        if (nowMs - lastMoveMs < (waiting ? STARVED_AFTER_MS : FROZEN_AFTER_MS)) return Verdict.FINE;
        lastMoveMs = nowMs;
        playedMs = 0L;
        return waiting ? Verdict.STARVED : Verdict.FROZEN;
    }

    boolean isSettled() {
        return playedMs >= SETTLED_AFTER_MS;
    }

    /** Luồng bị cắt cụt thì trình phát tưởng là hết bài, trong khi mới nghe được một đoạn. */
    static boolean endedTooEarly(long positionMs, long durationMs) {
        return durationMs > 0L && durationMs - positionMs > EARLY_END_MS;
    }
}
