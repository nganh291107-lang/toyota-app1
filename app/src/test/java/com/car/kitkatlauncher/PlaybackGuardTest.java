package com.car.kitkatlauncher;

import org.junit.Test;

import static com.car.kitkatlauncher.PlaybackGuard.State.PLAYING;
import static com.car.kitkatlauncher.PlaybackGuard.State.SILENT_ON_PURPOSE;
import static com.car.kitkatlauncher.PlaybackGuard.State.WAITING_FOR_DATA;
import static com.car.kitkatlauncher.PlaybackGuard.Verdict.FINE;
import static com.car.kitkatlauncher.PlaybackGuard.Verdict.FROZEN;
import static com.car.kitkatlauncher.PlaybackGuard.Verdict.STARVED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlaybackGuardTest {

    private final PlaybackGuard guard = new PlaybackGuard();
    private long now = 50_000L;
    private long position;

    /** Xem mỗi giây một lần; trả về giây thứ mấy thì có kết luận xấu, hoặc -1 nếu suốt thời gian đó đều ổn. */
    private int run(int seconds, PlaybackGuard.State state, long moveEachSecond, boolean live,
            PlaybackGuard.Verdict expected) {
        for (int i = 1; i <= seconds; i++) {
            now += 1_000L;
            position += moveEachSecond;
            PlaybackGuard.Verdict v = guard.look(now, state, position, live);
            if (v != FINE) {
                assertEquals(expected, v);
                return i;
            }
        }
        return -1;
    }

    @Test
    public void normalPlaybackIsLeftAloneAndSettles() {
        guard.restart();
        assertEquals(-1, run(5, WAITING_FOR_DATA, 0L, false, FINE));
        assertFalse(guard.isSettled());
        assertEquals(-1, run(600, PLAYING, 1_000L, false, FINE));
        assertTrue(guard.isSettled());
        assertEquals("nghe chậm một nửa cũng là đang chạy", -1, run(60, PLAYING, 500L, false, FINE));
    }

    @Test
    public void noticesDataThatNeverComesAtTheStartAndInTheMiddle() {
        guard.restart();
        assertEquals(16, run(60, WAITING_FOR_DATA, 0L, false, STARVED));
        guard.restart();
        run(100, PLAYING, 1_000L, false, FINE);
        assertEquals(15, run(60, WAITING_FOR_DATA, 0L, false, STARVED));
        assertFalse("vừa trục trặc thì chưa gọi là êm", guard.isSettled());
    }

    @Test
    public void noticesAPlayerThatClaimsToPlayButDoesNotMove() {
        guard.restart();
        run(100, PLAYING, 1_000L, false, FINE);
        assertEquals(8, run(60, PLAYING, 0L, false, FROZEN));
        assertEquals("sau khi báo thì đợi đủ thời gian mới báo nữa", 8, run(60, PLAYING, 0L, false, FROZEN));
    }

    @Test
    public void shortHiccupsAreForgiven() {
        guard.restart();
        for (int i = 0; i < 20; i++) {
            assertEquals(-1, run(10, WAITING_FOR_DATA, 0L, false, FINE));
            assertEquals(-1, run(5, PLAYING, 1_000L, false, FINE));
        }
    }

    @Test
    public void silenceOnPurposeIsNeverATrouble() {
        guard.restart();
        run(20, PLAYING, 1_000L, false, FINE);
        assertEquals(-1, run(3_600, SILENT_ON_PURPOSE, 0L, false, FINE));
        assertEquals("bấm phát lại thì tính từ lúc bấm", -1, run(7, PLAYING, 0L, false, FINE));
    }

    @Test
    public void liveStreamsAreNotJudgedByPosition() {
        guard.restart();
        assertEquals(-1, run(300, PLAYING, 0L, true, FINE));
        assertTrue(guard.isSettled());
        assertEquals("nhưng chờ dữ liệu quá lâu thì vẫn phải nối lại", 15, run(60, WAITING_FOR_DATA, 0L, true, STARVED));
    }

    @Test
    public void aSleepingDeviceIsNotATrouble() {
        guard.restart();
        run(20, PLAYING, 1_000L, false, FINE);
        now += 3L * 3_600_000L; // xe tắt máy ba tiếng
        assertEquals(FINE, guard.look(now, WAITING_FOR_DATA, position, false));
        assertEquals(-1, run(14, WAITING_FOR_DATA, 0L, false, FINE));
    }

    @Test
    public void tellsACutSongFromAFinishedOne() {
        assertTrue(PlaybackGuard.endedTooEarly(60_000L, 240_000L));
        assertFalse(PlaybackGuard.endedTooEarly(238_000L, 240_000L));
        assertFalse("bài ngắn hơn cả mức cho phép", PlaybackGuard.endedTooEarly(0L, 9_000L));
        assertFalse("không biết độ dài thì không kết luận", PlaybackGuard.endedTooEarly(60_000L, -1L));
    }
}
