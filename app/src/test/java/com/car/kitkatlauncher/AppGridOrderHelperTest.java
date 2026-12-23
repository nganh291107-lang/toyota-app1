package com.car.kitkatlauncher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AppGridOrderHelperTest {

    private static final class StubTile implements AppGridOrderHelper.KeyedItem {
        final String key;

        StubTile(String key) {
            this.key = key;
        }

        @Override
        public String getGridKey() {
            return key;
        }
    }

    @Test
    public void iconSizingScalesLargerAndProtectsCompactScreens() {
        assertEquals(80, AppGridOrderHelper.DEFAULT_GRID_ICON_DP);
        assertEquals(58, AppGridOrderHelper.clampGridIconDp(30));
        assertEquals(104, AppGridOrderHelper.clampGridIconDp(140));

        // 720dp height screen with 2 rows allows full preferred 88dp icon without clipping
        assertEquals(88, AppGridOrderHelper.computeEffectiveGridIconDp(88, 720, 1.0f, 2));

        // Very short 320dp car stage safely caps icon height so 2 rows + labels remain visible
        int compactDp = AppGridOrderHelper.computeEffectiveGridIconDp(96, 320, 1.0f, 2);
        assertTrue("Expected compact cap <= 118, got " + compactDp, compactDp <= 118);
        assertTrue("Expected compact cap > 44, got " + compactDp, compactDp > 44);
    }

    @Test
    public void parseSerializeAndApplySavedOrderHandlesNewAndRemovedApps() {
        List<String> keys = Arrays.asList("builtin:home", "pkg:com.vietmap.live", "builtin:calendar");
        String serialized = AppGridOrderHelper.serializeOrderKeys(keys);
        assertEquals(keys, AppGridOrderHelper.parseOrderKeys(serialized));

        List<StubTile> built = new ArrayList<>(Arrays.asList(
                new StubTile("builtin:calendar"),
                new StubTile("builtin:bluetooth"),
                new StubTile("builtin:home"),
                new StubTile("pkg:com.spotify.music"),
                new StubTile("pkg:com.vietmap.live")
        ));
        // Saved order has old uninstalled pkg:com.removed and omits newly installed pkg:com.spotify.music
        List<String> saved = AppGridOrderHelper.parseOrderKeys(
                "builtin:home|pkg:com.removed|pkg:com.vietmap.live|builtin:calendar");

        List<StubTile> ordered = AppGridOrderHelper.applySavedOrder(built, saved);
        assertEquals(5, ordered.size());
        assertEquals("builtin:home", ordered.get(0).getGridKey());
        assertEquals("pkg:com.vietmap.live", ordered.get(1).getGridKey());
        assertEquals("builtin:calendar", ordered.get(2).getGridKey());
        assertEquals("builtin:bluetooth", ordered.get(3).getGridKey());
        assertEquals("pkg:com.spotify.music", ordered.get(4).getGridKey());
    }

    @Test
    public void swapAndMoveByOffsetReorderCorrectly() {
        List<String> items = new ArrayList<>(Arrays.asList("A", "B", "C", "D"));
        assertTrue(AppGridOrderHelper.swapPositions(items, 0, 3));
        assertEquals(Arrays.asList("D", "B", "C", "A"), items);
        assertFalse(AppGridOrderHelper.swapPositions(items, 1, 1));
        assertFalse(AppGridOrderHelper.swapPositions(items, -1, 2));

        int movedTo = AppGridOrderHelper.moveByOffset(items, 3, -3);
        assertEquals(0, movedTo);
        assertEquals(Arrays.asList("A", "D", "B", "C"), items);
    }
}
