package com.car.kitkatlauncher;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SearchRaceTest {

    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final List<String> reports = Collections.synchronizedList(new ArrayList<>());

    @After
    public void tearDown() {
        pool.shutdownNow();
    }

    private static SearchRace.Source<String> after(long ms, String... routes) {
        return out -> {
            Thread.sleep(ms);
            out.add(Arrays.asList(routes));
        };
    }

    private static SearchRace.Source<String> failsAfter(long ms) {
        return out -> {
            Thread.sleep(ms);
            throw new Exception("máy chủ hỏng");
        };
    }

    private boolean report(List<String> all, boolean finished) {
        reports.add(all + (finished ? "!" : ""));
        return true;
    }

    @Test
    public void slowServerDoesNotHoldBackTheFirstRoute() throws Exception {
        long start = System.nanoTime();
        List<Long> times = Collections.synchronizedList(new ArrayList<>());
        List<String> all = new SearchRace<String>(pool, 40)
                .primary(after(20, "A"))
                .primary(after(400, "B"))
                .run((found, finished) -> {
                    times.add((System.nanoTime() - start) / 1_000_000L);
                    return report(found, finished);
                });
        assertEquals(Arrays.asList("A", "B"), all);
        assertEquals(Arrays.asList("[A]", "[A, B]!"), reports);
        assertTrue("đường đầu tiên hiện sau " + times.get(0) + " ms", times.get(0) < 300);
    }

    @Test
    public void quickSecondServerIsRankedTogetherWithTheFirst() throws Exception {
        new SearchRace<String>(pool, 400).primary(after(10, "A")).primary(after(60, "B")).run(this::report);
        assertEquals(Collections.singletonList("[A, B]!"), reports);
    }

    @Test
    public void backupStartsOnlyWhenTheOthersAreSlowOrBroken() throws Exception {
        AtomicBoolean backupRan = new AtomicBoolean();
        SearchRace.Source<String> backup = out -> {
            backupRan.set(true);
            out.add(Collections.singletonList("offline"));
        };
        new SearchRace<String>(pool, 5).primary(after(20, "A")).backup(200, backup).run(this::report);
        assertFalse(backupRan.get());

        reports.clear();
        long start = System.nanoTime();
        SearchRace<String> race = new SearchRace<String>(pool, 5).primary(failsAfter(10)).backup(30_000, backup);
        race.run(this::report);
        assertEquals("máy chủ hỏng thì chạy ngay, không đợi hết giờ", "[offline]!", reports.get(reports.size() - 1));
        assertTrue((System.nanoTime() - start) / 1_000_000L < 5_000);
        assertEquals("máy chủ hỏng", race.firstError().getMessage());

        reports.clear();
        new SearchRace<String>(pool, 5).primary(after(400, "A")).backup(50, backup).run(this::report);
        assertEquals(Arrays.asList("[offline]", "[offline, A]!"), reports);
    }

    @Test
    public void backupIsDroppedOnceAServerAnswers() throws Exception {
        CountDownLatch backupToldToStop = new CountDownLatch(1);
        long start = System.nanoTime();
        List<String> all = new SearchRace<String>(pool, 5)
                .primary(after(150, "A"))
                .backup(20, out -> {
                    while (out.isWanted()) Thread.sleep(5);
                    backupToldToStop.countDown();
                    Thread.sleep(60_000);
                    out.add(Collections.singletonList("offline"));
                })
                .run(this::report);
        assertEquals(Collections.singletonList("A"), all);
        assertEquals(Collections.singletonList("[A]!"), reports);
        assertTrue("không đợi nguồn dự phòng", (System.nanoTime() - start) / 1_000_000L < 5_000);
        assertTrue(backupToldToStop.await(2, TimeUnit.SECONDS));
    }

    @Test
    public void backupsTakeTurnsWhenEverythingBeforeThemFailed() throws Exception {
        List<String> order = Collections.synchronizedList(new ArrayList<>());
        long start = System.nanoTime();
        List<String> all = new SearchRace<String>(pool, 5)
                .primary(failsAfter(10))
                .backup(30_000, out -> {
                    order.add("sau cùng");
                    out.add(Collections.singletonList("C"));
                })
                .backup(20_000, out -> {
                    order.add("trước");
                    Thread.sleep(50);
                    throw new Exception("cũng hỏng");
                })
                .run(this::report);
        assertEquals(Collections.singletonList("C"), all);
        assertEquals(Arrays.asList("trước", "sau cùng"), order);
        assertTrue((System.nanoTime() - start) / 1_000_000L < 5_000);

        order.clear();
        new SearchRace<String>(pool, 5)
                .primary(failsAfter(10))
                .backup(20_000, after(50, "B"))
                .backup(30_000, out -> order.add("thừa"))
                .run(this::report);
        assertTrue("đã có đường thì không gọi thêm nguồn dự phòng", order.isEmpty());
    }

    @Test
    public void extrasRunLastAndOnlyIfNeeded() throws Exception {
        new SearchRace<String>(pool, 5)
                .primary(after(10, "A"))
                .extra(found -> found.size() < 2, after(10, "B"))
                .extra(found -> found.size() > 5, after(10, "không cần"))
                .run(this::report);
        assertEquals("[A, B]!", reports.get(reports.size() - 1));

        reports.clear();
        new SearchRace<String>(pool, 5).primary(failsAfter(5)).extra(found -> true, after(5, "B")).run(this::report);
        assertTrue("không có đường chính thì không có gì để bổ sung", reports.isEmpty());

        AtomicBoolean extraRan = new AtomicBoolean();
        new SearchRace<String>(pool, 5)
                .primary(failsAfter(5))
                .backup(10_000, after(5, "offline"))
                .extra(found -> true, out -> extraRan.set(true))
                .run(this::report);
        assertEquals("[offline]!", reports.get(reports.size() - 1));
        assertFalse("máy chủ đã hỏng thì không hỏi thêm máy chủ nữa", extraRan.get());
    }

    @Test
    public void oneSourceCanDeliverSeveralTimesAndStopsWhenNobodyListens() throws Exception {
        CountDownLatch stoppedEarly = new CountDownLatch(1);
        List<String> all = new SearchRace<String>(pool, 0)
                .primary(out -> {
                    for (int i = 0; out.isWanted() && i < 1000; i++) {
                        out.add(Collections.singletonList("r" + i));
                        Thread.sleep(20);
                    }
                    stoppedEarly.countDown();
                })
                .run((found, finished) -> found.size() < 3);
        assertTrue(all.size() >= 3 && all.size() < 100);
        assertTrue(stoppedEarly.await(2, TimeUnit.SECONDS));
    }

    @Test
    public void cancelReturnsAtOnce() throws Exception {
        SearchRace<String> race = new SearchRace<String>(pool, 5).primary(after(60_000, "A"));
        pool.execute(() -> {
            try {
                Thread.sleep(30);
            } catch (InterruptedException ignored) {
            }
            race.cancel();
        });
        long start = System.nanoTime();
        assertTrue(race.run(this::report).isEmpty());
        assertTrue((System.nanoTime() - start) / 1_000_000L < 5_000);
        assertTrue(reports.isEmpty());
    }
}
