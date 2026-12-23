package com.car.kitkatlauncher;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.car.kitkatlauncher.WayMemory.Way.ANDROID;
import static com.car.kitkatlauncher.WayMemory.Way.ANDROID_SEGMENTS;
import static com.car.kitkatlauncher.WayMemory.Way.IOS;
import static com.car.kitkatlauncher.WayMemory.Way.IOS_SEGMENTS;
import static com.car.kitkatlauncher.WayMemory.Way.VISIONOS;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class WayMemoryTest {

    private final FakeYouTube.Memory store = new FakeYouTube.Memory();
    private final WayMemory ways = new WayMemory(store);

    @Test
    public void startsWithTheBuiltInOrderThenPrefersWhatWorked() {
        assertEquals(Arrays.asList(ANDROID, IOS, VISIONOS, ANDROID_SEGMENTS, IOS_SEGMENTS), ways.order(0L));
        assertNull(ways.favourite());
        ways.order(0L);
        ways.worked(VISIONOS);
        assertEquals(Arrays.asList(VISIONOS, ANDROID, IOS, ANDROID_SEGMENTS, IOS_SEGMENTS), ways.order(1L));
        assertEquals("nhớ qua lần tắt máy", VISIONOS, new WayMemory(store).order(0L).get(0));
    }

    /** YouTube chỉ siết tạm thời thì phải tự quay về cách tốt nhất, không dùng mãi cách kém hơn. */
    @Test
    public void goesBackToTheBestWayAfterAWhile() {
        store.value = "VISIONOS";
        assertEquals("bài đầu sau khi mở app dùng luôn cách đã nhớ", VISIONOS, ways.order(5L).get(0));
        assertEquals("bài thứ hai thử lại từ cách tốt nhất", ANDROID, ways.order(200_000L).get(0));
        ways.refused(ANDROID, 200_000L);
        ways.worked(VISIONOS);
        long anHour = WayMemory.LOOK_AGAIN_AFTER_MS;
        for (long now = 300_000L; now < 200_000L + anHour; now += 240_000L) {
            assertEquals("chưa được thì một tiếng mới thử lại", VISIONOS, ways.order(now).get(0));
        }
        assertEquals(ANDROID, ways.order(200_000L + anHour).get(0));
        ways.worked(ANDROID);
        assertEquals(ANDROID, ways.order(201_000L + anHour).get(0));
        assertEquals("ANDROID", store.value);
    }

    @Test
    public void segmentsAreOnlyRememberedUntilTheAppIsClosed() {
        ways.worked(IOS);
        ways.worked(ANDROID_SEGMENTS);
        assertEquals(ANDROID_SEGMENTS, ways.order(0L).get(0));
        ways.order(1L);
        assertEquals(ANDROID_SEGMENTS, ways.order(2L).get(0));
        assertEquals("mở lại app thì thử tải thẳng trước", IOS, new WayMemory(store).order(0L).get(0));
    }

    @Test
    public void refusedWaysGoLastButAreNeverDropped() {
        ways.refused(ANDROID, 0L);
        assertEquals(Arrays.asList(IOS, VISIONOS, ANDROID_SEGMENTS, IOS_SEGMENTS, ANDROID), ways.order(1L));
        assertEquals("nghỉ xong lại lên đầu", ANDROID, ways.order(WayMemory.FIRST_REST_MS).get(0));
        for (WayMemory.Way way : WayMemory.Way.values()) ways.refused(way, 0L);
        List<WayMemory.Way> all = ways.order(1L);
        assertEquals("bị từ chối hết vẫn phải thử đủ", WayMemory.Way.values().length, all.size());
    }

    @Test
    public void restsLongerEachTimeUpToAnHour() {
        long now = 0L;
        for (long rest : new long[]{1L, 4L, 16L, 60L, 60L, 60L}) {
            ways.refused(ANDROID, now);
            assertEquals(ANDROID, ways.order(now + rest * 60_000L - 1L).get(4));
            now += rest * 60_000L;
            assertEquals(ANDROID, ways.order(now).get(0));
        }
        ways.worked(ANDROID);
        ways.refused(ANDROID, now);
        assertEquals("chạy được một lần thì tính lại từ đầu", ANDROID, ways.order(now + 60_000L).get(0));
    }

    @Test
    public void aNewNetworkGivesEveryWayAFreshStart() {
        for (int i = 0; i < 5; i++) ways.refused(ANDROID, 0L);
        ways.forgetRefusals();
        assertEquals(ANDROID, ways.order(1L).get(0));
    }

    @Test
    public void unknownSavedNameIsIgnored() {
        for (String saved : new String[]{"", "TV", null}) {
            store.value = saved;
            assertEquals(Collections.singletonList(ANDROID), new WayMemory(store).order(0L).subList(0, 1));
        }
    }
}
