package com.car.kitkatlauncher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static com.car.kitkatlauncher.ReconnectScheduler.Trouble.NO_SIGNAL;
import static com.car.kitkatlauncher.ReconnectScheduler.Trouble.REFUSED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ReconnectSchedulerTest {

    private static final class FakeTimer implements ReconnectScheduler.Timer {
        Runnable task;
        long now = 5_000L;
        final List<Long> delays = new ArrayList<>();

        @Override
        public void postDelayed(Runnable t, long delayMs) {
            task = t;
            delays.add(delayMs);
        }

        @Override
        public void cancel(Runnable t) {
            if (task == t) task = null;
        }

        @Override
        public long nowMs() {
            return now;
        }

        void elapse() {
            if (task != null) now += delays.get(delays.size() - 1);
            Runnable t = task;
            task = null;
            if (t != null) t.run();
        }
    }

    /** Mất sóng: thử đều mỗi 15 giây trong nửa tiếng, để có sóng lại là nghe được ngay. */
    @Test
    public void keepsLookingForSignalEveryFifteenSecondsForHalfAnHour() {
        FakeTimer timer = new FakeTimer();
        ReconnectScheduler r = new ReconnectScheduler(timer);
        long start = timer.now;
        int attempt = 0;
        while (r.schedule(() -> { }, NO_SIGNAL) != 0) {
            assertEquals(++attempt, r.attempts());
            timer.elapse();
            timer.now += 7_000L; // mỗi lần thử cũng mất vài giây mới biết là chưa có mạng
        }
        assertFalse(r.isWaiting());
        assertEquals(2_000L, (long) timer.delays.get(0));
        for (int i = 1; i < timer.delays.size(); i++) {
            assertTrue(timer.delays.get(i) >= timer.delays.get(i - 1) && timer.delays.get(i) <= 15_000L);
        }
        long minutes = (timer.now - start) / 60_000L;
        assertTrue("khoảng 30 phút, thực tế " + minutes, minutes >= 30 && minutes <= 31);
    }

    /** YouTube từ chối: hỏi thưa dần, hỏi dồn thì càng bị chặn lâu. */
    @Test
    public void asksLessAndLessOftenWhenYouTubeRefuses() {
        FakeTimer timer = new FakeTimer();
        ReconnectScheduler r = new ReconnectScheduler(timer);
        for (int i = 0; i < 9; i++) {
            r.schedule(() -> { }, REFUSED);
            timer.elapse();
        }
        assertEquals(java.util.Arrays.asList(2_000L, 4_000L, 8_000L, 15_000L, 30_000L, 45_000L, 60_000L, 60_000L, 60_000L),
                timer.delays);
    }

    /** Vừa qua đoạn mất sóng dài mà YouTube từ chối một lần thì đó mới là lần đầu, không được bỏ cuộc hay chờ cả phút. */
    @Test
    public void aLongOutageDoesNotUseUpThePatienceForRefusals() {
        FakeTimer timer = new FakeTimer();
        ReconnectScheduler r = new ReconnectScheduler(timer);
        for (int i = 0; i < 20; i++) {
            r.schedule(() -> { }, NO_SIGNAL);
            timer.elapse();
        }
        assertEquals(20, r.inARow(NO_SIGNAL));
        assertEquals(0, r.inARow(REFUSED));
        assertEquals(21, r.schedule(() -> { }, REFUSED));
        assertEquals(2_000L, (long) timer.delays.get(timer.delays.size() - 1));
        assertEquals(1, r.inARow(REFUSED));
        assertEquals(0, r.inARow(NO_SIGNAL));
    }

    @Test
    public void timeSpentWithoutAnyNetworkDoesNotCountTowardsGivingUp() {
        FakeTimer timer = new FakeTimer();
        ReconnectScheduler r = new ReconnectScheduler(timer);
        r.schedule(() -> { }, NO_SIGNAL);
        timer.elapse();
        for (int i = 0; i < 200; i++) { // hơn một tiếng không vào mạng nào
            assertTrue(r.waitForNetwork(() -> { }));
            timer.elapse();
        }
        assertTrue("vừa vào lại mạng thì còn trọn nửa tiếng để thử", r.schedule(() -> { }, NO_SIGNAL) > 0);
    }

    @Test
    public void waitingWithoutAnyNetworkDoesNotUseUpTheAttempts() {
        FakeTimer timer = new FakeTimer();
        ReconnectScheduler r = new ReconnectScheduler(timer);
        int[] runs = new int[1];
        r.schedule(() -> runs[0]++, NO_SIGNAL);
        timer.elapse();
        for (int i = 0; i < ReconnectScheduler.MAX_OFFLINE_CHECKS; i++) {
            assertTrue(r.waitForNetwork(() -> runs[0]++));
            assertEquals(1, r.attempts());
            timer.elapse();
        }
        assertFalse("chờ đủ lâu thì thôi", r.waitForNetwork(() -> runs[0]++));
        assertEquals(1 + ReconnectScheduler.MAX_OFFLINE_CHECKS, runs[0]);
        assertEquals("có mạng lại thì đếm tiếp từ chỗ cũ", 2, r.schedule(() -> runs[0]++, NO_SIGNAL));
        r.reset();
        assertTrue(r.waitForNetwork(() -> runs[0]++));
        assertTrue("hệ thống báo có mạng là làm ngay", r.runNow());
    }

    @Test
    public void networkBackRunsImmediatelyAndOnlyOnce() {
        FakeTimer timer = new FakeTimer();
        ReconnectScheduler r = new ReconnectScheduler(timer);
        int[] runs = new int[1];
        r.schedule(() -> runs[0]++, NO_SIGNAL);
        assertTrue(r.runNow());
        assertFalse(r.runNow());
        timer.elapse();
        assertEquals(1, runs[0]);
    }

    @Test
    public void newRequestDropsTheOldOne() {
        FakeTimer timer = new FakeTimer();
        ReconnectScheduler r = new ReconnectScheduler(timer);
        int[] oldRuns = new int[1];
        int[] newRuns = new int[1];
        r.schedule(() -> oldRuns[0]++, NO_SIGNAL);
        r.schedule(() -> newRuns[0]++, NO_SIGNAL);
        timer.elapse();
        assertEquals(0, oldRuns[0]);
        assertEquals(1, newRuns[0]);

        r.schedule(() -> oldRuns[0]++, NO_SIGNAL);
        r.reset();
        timer.elapse();
        assertEquals(0, oldRuns[0]);
        assertEquals("đếm lại từ đầu", 1, r.schedule(() -> newRuns[0]++, NO_SIGNAL));
    }
}
