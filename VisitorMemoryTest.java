package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class VisitorMemoryTest {

    private static final long HOUR = 3_600_000L;

    private static final class FakeStore implements VisitorMemory.Store {
        String value;
        int writes;

        @Override
        public String load() {
            return value;
        }

        @Override
        public void save(String v) {
            value = v;
            writes++;
        }
    }

    @Test
    public void goodVisitorSurvivesARestart() {
        FakeStore store = new FakeStore();
        VisitorMemory first = new VisitorMemory(store);
        assertNull(first.current(1_000L));
        first.offer("a", 1_000L);
        assertEquals("a", first.current(2_000L));
        assertEquals("chưa phát được bài nào thì chưa lưu", 0, store.writes);
        first.accept("a", 3_000L);
        first.accept("a", 4_000L);
        assertEquals("chỉ ghi một lần", 1, store.writes);

        VisitorMemory afterRestart = new VisitorMemory(store);
        assertEquals("a", afterRestart.current(5_000L));
        assertNull("quá cũ thì xin mã mới", afterRestart.current(1_000L + VisitorMemory.MAX_AGE_MS + HOUR));
    }

    @Test
    public void refusedVisitorIsForgottenEverywhere() {
        FakeStore store = new FakeStore();
        VisitorMemory m = new VisitorMemory(store);
        m.offer("a", 0L);
        m.accept("a", 0L);
        m.reject("a");
        assertNull(m.current(1L));
        assertNull(new VisitorMemory(store).current(1L));
    }

    @Test
    public void lateRefusalOfAnOldVisitorKeepsTheNewOne() {
        VisitorMemory m = new VisitorMemory(new FakeStore());
        m.offer("a", 0L);
        m.offer("b", 1L);
        m.reject("a");
        assertEquals("b", m.current(2L));
    }

    @Test
    public void damagedOrFutureSaveIsIgnored() {
        FakeStore store = new FakeStore();
        for (String bad : new String[]{"", "abc", "x|y", "|a"}) {
            store.value = bad;
            assertNull(bad, new VisitorMemory(store).current(10L));
        }
        store.value = (50L * HOUR) + "|a";
        assertNull("đồng hồ xe vừa bị lùi lại", new VisitorMemory(store).current(HOUR));
    }
}
