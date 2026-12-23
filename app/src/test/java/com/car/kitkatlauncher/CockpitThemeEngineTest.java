package com.car.kitkatlauncher;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class CockpitThemeEngineTest {

    @Test
    public void defaultThemeIsLiquidGlassAndFiveThemesAreDistinct() {
        assertEquals(CockpitThemeEngine.THEME_LIQUID_GLASS, CockpitThemeEngine.DEFAULT_THEME);
        CockpitThemeEngine.ThemeSpec[] all = CockpitThemeEngine.getAllSpecs();
        assertEquals(CockpitThemeEngine.THEME_COUNT, all.length);
        assertEquals(5, all.length);

        Set<String> names = new HashSet<>();
        for (int i = 0; i < all.length; i++) {
            CockpitThemeEngine.ThemeSpec s = all[i];
            assertEquals(i, s.id);
            assertFalse("Theme name must not be empty", s.name == null || s.name.trim().isEmpty());
            assertFalse("Theme tagline must not be empty", s.tagline == null || s.tagline.trim().isEmpty());
            assertTrue("Duplicate theme name: " + s.name, names.add(s.name));
            assertNotEquals(0, s.panelBg);
            assertNotEquals(0, s.accent);
            assertNotEquals(s.panelBg, s.textPrimary);
        }
    }

    @Test
    public void porcelainThemeIsLightAndClampingIsSafe() {
        CockpitThemeEngine.ThemeSpec light = CockpitThemeEngine.getSpec(CockpitThemeEngine.THEME_PORCELAIN_LIGHT);
        assertTrue(light.isLight);
        assertEquals(0xFF0F172A, light.textPrimary);

        CockpitThemeEngine.ThemeSpec glass = CockpitThemeEngine.getSpec(CockpitThemeEngine.THEME_LIQUID_GLASS);
        assertFalse(glass.isLight);
        assertEquals(0xFFFFFFFF, glass.textPrimary);

        assertEquals(CockpitThemeEngine.DEFAULT_THEME, CockpitThemeEngine.clampThemeId(-3));
        assertEquals(CockpitThemeEngine.THEME_COUNT - 1, CockpitThemeEngine.clampThemeId(99));
        assertEquals(CockpitThemeEngine.THEME_TOYOTA_SPORT,
                CockpitThemeEngine.clampThemeId(CockpitThemeEngine.THEME_TOYOTA_SPORT));
    }

    @Test
    public void mapHudContrastHandlesLightAndSatelliteModes() {
        CockpitThemeEngine.ThemeSpec light = CockpitThemeEngine.getSpec(CockpitThemeEngine.THEME_PORCELAIN_LIGHT);
        int lightStdFill = CockpitThemeEngine.resolveMapHudBg(light, false);
        int lightDarkSatFill = CockpitThemeEngine.resolveMapHudBg(light, true);
        assertEquals(0xEAFFFFFF, lightStdFill);
        assertNotEquals(lightStdFill, lightDarkSatFill);

        CockpitThemeEngine.ThemeSpec glass = CockpitThemeEngine.getSpec(CockpitThemeEngine.THEME_LIQUID_GLASS);
        assertEquals(0xD4101B30, CockpitThemeEngine.resolveMapHudBg(glass, false));
        assertEquals(0xD4101B30, CockpitThemeEngine.resolveMapHudBg(glass, true));
    }
}
