package com.car.kitkatlauncher;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class DockCustomizerAndSplitTest {

    @Test
    public void testDockKeysParseSerializeAddRemoveAndMove() {
        List<String> def = DockCustomizer.parseDockKeys("");
        Assert.assertEquals(DockCustomizer.DEFAULT_KEYS, def);

        List<String> custom = DockCustomizer.parseDockKeys(
                "builtin:map|pkg:com.zing.mp3|builtin:map|invalid_bad|builtin:settings|pkg:");
        Assert.assertEquals(Arrays.asList("builtin:map", "pkg:com.zing.mp3", "builtin:settings"), custom);
        Assert.assertEquals("builtin:map|pkg:com.zing.mp3|builtin:settings",
                DockCustomizer.serializeDockKeys(custom));

        List<String> added = DockCustomizer.addDockKey(custom, "pkg:com.vietmap.s2");
        Assert.assertEquals(4, added.size());
        Assert.assertEquals("pkg:com.vietmap.s2", added.get(3));

        // Dedup check
        Assert.assertEquals(4, DockCustomizer.addDockKey(added, "pkg:com.vietmap.s2").size());

        List<String> moved = DockCustomizer.moveDockKey(added, 3, -1);
        Assert.assertEquals("pkg:com.vietmap.s2", moved.get(2));
        Assert.assertEquals("builtin:settings", moved.get(3));

        // Never allow removing the last remaining dock item
        List<String> single = Collections.singletonList("builtin:map");
        Assert.assertEquals(1, DockCustomizer.removeDockKeyAt(single, 0).size());
        Assert.assertEquals(3, DockCustomizer.removeDockKeyAt(moved, 1).size());
    }

    @Test
    public void testSplitRatioClampAndDockMetricsScaling() {
        Assert.assertEquals(SplitLayoutHelper.DEFAULT_LEFT_RATIO,
                SplitLayoutHelper.clampRatio(Float.NaN,
                        SplitLayoutHelper.MIN_LEFT_RATIO, SplitLayoutHelper.MAX_LEFT_RATIO,
                        SplitLayoutHelper.DEFAULT_LEFT_RATIO), 0.001f);
        Assert.assertEquals(SplitLayoutHelper.MIN_LEFT_RATIO,
                SplitLayoutHelper.clampRatio(0.10f,
                        SplitLayoutHelper.MIN_LEFT_RATIO, SplitLayoutHelper.MAX_LEFT_RATIO,
                        SplitLayoutHelper.DEFAULT_LEFT_RATIO), 0.001f);
        Assert.assertEquals(SplitLayoutHelper.MAX_LEFT_RATIO,
                SplitLayoutHelper.clampRatio(0.95f,
                        SplitLayoutHelper.MIN_LEFT_RATIO, SplitLayoutHelper.MAX_LEFT_RATIO,
                        SplitLayoutHelper.DEFAULT_LEFT_RATIO), 0.001f);

        Assert.assertEquals(54, DockCustomizer.clampDockWidthDp(20));
        Assert.assertEquals(112, DockCustomizer.clampDockWidthDp(200));

        // Compact screen with max 8 dock items must shrink boxes so all icons fit within height
        SplitLayoutHelper.DockMetrics packed = SplitLayoutHelper.computeDockMetrics(96, 480, 1.0f, 8);
        int totalUsedHeight = packed.iconBoxPx * 8 + packed.iconGapPx * 7 + packed.homeBoxPx;
        Assert.assertTrue("8 dock items + home must fit in 480px height, got " + totalUsedHeight,
                totalUsedHeight < 480);

        SplitLayoutHelper.DockMetrics wide = SplitLayoutHelper.computeDockMetrics(106, 900, 1.0f, 5);
        SplitLayoutHelper.DockMetrics narrow = SplitLayoutHelper.computeDockMetrics(58, 900, 1.0f, 5);
        Assert.assertTrue(wide.dockWidthPx > narrow.dockWidthPx);
        Assert.assertTrue(wide.iconBoxPx > narrow.iconBoxPx);
        Assert.assertTrue(wide.clockSp > narrow.clockSp);
    }

    @Test
    public void testWallpaperThemeCountAndNormalization() {
        Assert.assertEquals(10, CarPlayWallpaperView.THEME_COUNT);
        Assert.assertEquals(0, CarPlayWallpaperView.normalizeThemeIndex(10));
        Assert.assertEquals(9, CarPlayWallpaperView.normalizeThemeIndex(-1));
        for (int i = 0; i < CarPlayWallpaperView.THEME_COUNT; i++) {
            String name = CarPlayWallpaperView.getThemeName(i);
            Assert.assertNotNull(name);
            Assert.assertFalse(name.isEmpty());
        }
    }

    @Test
    public void testSmallPhysicalCarScreenAndCompactMapHudDetection() {
        // Corolla Altis 2012 6-inch 800x480 @ 160dpi
        Assert.assertTrue(SplitLayoutHelper.isSmallPhysicalCarScreen(800, 480, 1.0f));
        // Large 1920x1080 display is not small physical
        Assert.assertFalse(SplitLayoutHelper.isSmallPhysicalCarScreen(1920, 1080, 1.5f));
        // Compact Map HUD when map viewport width < 560dp
        Assert.assertTrue(SplitLayoutHelper.isCompactMapViewport(460));
        Assert.assertFalse(SplitLayoutHelper.isCompactMapViewport(700));
    }

    @Test
    public void testSignalIndicatorVisibilityPolicy() {
        Assert.assertFalse(CarPlaySignalView.shouldShowIndicator(false, false, 4));
        Assert.assertFalse(CarPlaySignalView.shouldShowIndicator(true, false, 0));
        Assert.assertTrue(CarPlaySignalView.shouldShowIndicator(true, false, 3));
        Assert.assertTrue(CarPlaySignalView.shouldShowIndicator(false, true, 2));
    }

    @Test
    public void testToyotaHomeLabelAndOriginalLauncherSelection() {
        String toyotaLabel = null;
        for (DockCustomizer.BuiltinDef def : DockCustomizer.ALL_BUILTINS) {
            if (DockCustomizer.KEY_HOME.equals(def.key)) {
                toyotaLabel = def.label;
                break;
            }
        }
        Assert.assertEquals("Toyota", toyotaLabel);

        List<String> candidates = Arrays.asList(
                "com.car.kitkatlauncher",
                "android",
                "com.android.provision",
                "com.ts.MainUI.launcher"
        );
        Assert.assertEquals(3, MainActivity.pickBestOriginalHomeIndex(candidates, "com.car.kitkatlauncher"));

        Assert.assertEquals(-1, MainActivity.pickBestOriginalHomeIndex(
                Arrays.asList("com.car.kitkatlauncher", "android"), "com.car.kitkatlauncher"));
    }

    @Test
    public void testDualSplitClampSnapAndEdgeActions() {
        // Clamp bounds & NaN/Infinite safety
        Assert.assertEquals(SplitLayoutHelper.DEFAULT_DUAL_RATIO,
                SplitLayoutHelper.clampDualLeftRatio(Float.NaN), 0.001f);
        Assert.assertEquals(SplitLayoutHelper.DEFAULT_DUAL_RATIO,
                SplitLayoutHelper.clampDualLeftRatio(Float.POSITIVE_INFINITY), 0.001f);
        Assert.assertEquals(SplitLayoutHelper.MIN_DUAL_RATIO,
                SplitLayoutHelper.clampDualLeftRatio(0.10f), 0.001f);
        Assert.assertEquals(SplitLayoutHelper.MAX_DUAL_RATIO,
                SplitLayoutHelper.clampDualLeftRatio(0.92f), 0.001f);
        Assert.assertEquals(0.44f,
                SplitLayoutHelper.clampDualLeftRatio(0.44f), 0.001f);

        // Magnetic preset snapping to {0.35, 0.50, 0.65} within +-0.03
        Assert.assertEquals(SplitLayoutHelper.DEFAULT_DUAL_RATIO,
                SplitLayoutHelper.snapDualLeftRatio(Float.NaN), 0.001f);
        Assert.assertEquals(0.35f, SplitLayoutHelper.snapDualLeftRatio(0.12f), 0.001f);
        Assert.assertEquals(0.35f, SplitLayoutHelper.snapDualLeftRatio(0.37f), 0.001f);
        Assert.assertEquals(0.35f, SplitLayoutHelper.snapDualLeftRatio(0.38f), 0.001f);
        Assert.assertEquals(0.42f, SplitLayoutHelper.snapDualLeftRatio(0.42f), 0.001f);
        Assert.assertEquals(0.50f, SplitLayoutHelper.snapDualLeftRatio(0.47f), 0.001f);
        Assert.assertEquals(0.50f, SplitLayoutHelper.snapDualLeftRatio(0.52f), 0.001f);
        Assert.assertEquals(0.50f, SplitLayoutHelper.snapDualLeftRatio(0.53f), 0.001f);
        Assert.assertEquals(0.58f, SplitLayoutHelper.snapDualLeftRatio(0.58f), 0.001f);
        Assert.assertEquals(0.65f, SplitLayoutHelper.snapDualLeftRatio(0.62f), 0.001f);
        Assert.assertEquals(0.65f, SplitLayoutHelper.snapDualLeftRatio(0.88f), 0.001f);

        // Live drag visual ratio allows smooth travel into edge collapse zones [0.15..0.85]
        Assert.assertEquals(0.24f, SplitLayoutHelper.computeLiveDualVisualRatio(0.24f), 0.001f);
        Assert.assertEquals(0.15f, SplitLayoutHelper.computeLiveDualVisualRatio(0.05f), 0.001f);
        Assert.assertEquals(0.50f, SplitLayoutHelper.computeLiveDualVisualRatio(0.485f), 0.001f);
        Assert.assertEquals(0.76f, SplitLayoutHelper.computeLiveDualVisualRatio(0.76f), 0.001f);
        Assert.assertEquals(0.85f, SplitLayoutHelper.computeLiveDualVisualRatio(0.95f), 0.001f);

        // Edge collapse evaluation
        Assert.assertEquals(SplitLayoutHelper.EDGE_ACTION_COLLAPSE_LEFT,
                SplitLayoutHelper.evaluateDualEdgeAction(0.15f));
        Assert.assertEquals(SplitLayoutHelper.EDGE_ACTION_COLLAPSE_LEFT,
                SplitLayoutHelper.evaluateDualEdgeAction(0.20f));
        Assert.assertEquals(SplitLayoutHelper.EDGE_ACTION_STAY_SPLIT,
                SplitLayoutHelper.evaluateDualEdgeAction(0.25f));
        Assert.assertEquals(SplitLayoutHelper.EDGE_ACTION_STAY_SPLIT,
                SplitLayoutHelper.evaluateDualEdgeAction(0.50f));
        Assert.assertEquals(SplitLayoutHelper.EDGE_ACTION_STAY_SPLIT,
                SplitLayoutHelper.evaluateDualEdgeAction(0.75f));
        Assert.assertEquals(SplitLayoutHelper.EDGE_ACTION_COLLAPSE_RIGHT,
                SplitLayoutHelper.evaluateDualEdgeAction(0.80f));
        Assert.assertEquals(SplitLayoutHelper.EDGE_ACTION_COLLAPSE_RIGHT,
                SplitLayoutHelper.evaluateDualEdgeAction(0.85f));
        Assert.assertEquals(SplitLayoutHelper.EDGE_ACTION_STAY_SPLIT,
                SplitLayoutHelper.evaluateDualEdgeAction(Float.NaN));

        // Pane swap threshold & ratio badge labels
        Assert.assertFalse(SplitLayoutHelper.hasCrossedSwapThreshold(100f, 400));
        Assert.assertTrue(SplitLayoutHelper.hasCrossedSwapThreshold(112f, 400));
        Assert.assertTrue(SplitLayoutHelper.hasCrossedSwapThreshold(-120f, 400));
        Assert.assertFalse(SplitLayoutHelper.hasCrossedSwapThreshold(200f, 0));

        Assert.assertEquals("50% | 50%",
                SplitLayoutHelper.formatSplitRatioLabel(0.50f, SplitLayoutHelper.EDGE_ACTION_STAY_SPLIT));
        Assert.assertEquals("35% | 65%",
                SplitLayoutHelper.formatSplitRatioLabel(0.35f, SplitLayoutHelper.EDGE_ACTION_STAY_SPLIT));
        Assert.assertEquals("Thả để mở Phải 100%",
                SplitLayoutHelper.formatSplitRatioLabel(0.18f, SplitLayoutHelper.EDGE_ACTION_COLLAPSE_LEFT));
        Assert.assertEquals("Thả để mở Trái 100%",
                SplitLayoutHelper.formatSplitRatioLabel(0.82f, SplitLayoutHelper.EDGE_ACTION_COLLAPSE_RIGHT));
    }
}
