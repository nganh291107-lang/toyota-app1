package com.car.kitkatlauncher;

import org.junit.Test;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CarPlayIconsTest {

    @Test
    public void iconConstantsCoverAll18TypesUniquely() {
        int[] allIcons = new int[]{
                CarPlayIcons.ICON_YOUTUBE,
                CarPlayIcons.ICON_NOW_PLAYING,
                CarPlayIcons.ICON_PHONE_CARPLAY,
                CarPlayIcons.ICON_WIFI,
                CarPlayIcons.ICON_BLUETOOTH,
                CarPlayIcons.ICON_SETTINGS,
                CarPlayIcons.ICON_WALLPAPER,
                CarPlayIcons.ICON_VPOP,
                CarPlayIcons.ICON_REMIX,
                CarPlayIcons.ICON_CHILL,
                CarPlayIcons.ICON_BOLERO,
                CarPlayIcons.ICON_AUTOKIT,
                CarPlayIcons.ICON_HOME,
                CarPlayIcons.ICON_MAP,
                CarPlayIcons.ICON_SPEED_BUBBLE,
                CarPlayIcons.ICON_LOCAL_MEDIA,
                CarPlayIcons.ICON_CALENDAR,
                CarPlayIcons.ICON_DOCK_CUSTOM
        };
        assertEquals(18, allIcons.length);
        Set<Integer> unique = new HashSet<>();
        for (int i = 0; i < allIcons.length; i++) {
            int iconType = allIcons[i];
            assertEquals(i + 1, iconType);
            assertTrue("Expected unique iconType: " + iconType, unique.add(iconType));
            assertTrue("Expected supported iconType: " + iconType, CarPlayIcons.isSupportedIconType(iconType));
        }
        assertFalse(CarPlayIcons.isSupportedIconType(0));
        assertFalse(CarPlayIcons.isSupportedIconType(19));
    }

    @Test
    public void glyphConstantsAndCarPlayAliasesAreConsistent() {
        int[] coreGlyphs = new int[]{
                CarPlayIcons.GLYPH_GRID,
                CarPlayIcons.GLYPH_DASHBOARD,
                CarPlayIcons.GLYPH_PREV,
                CarPlayIcons.GLYPH_NEXT,
                CarPlayIcons.GLYPH_PLAY,
                CarPlayIcons.GLYPH_PAUSE,
                CarPlayIcons.GLYPH_FULLSCREEN_ON,
                CarPlayIcons.GLYPH_FULLSCREEN_OFF,
                CarPlayIcons.GLYPH_SEARCH,
                CarPlayIcons.GLYPH_CHEVRON,
                CarPlayIcons.GLYPH_SIDEBAR,
                CarPlayIcons.GLYPH_YT_HOME,
                CarPlayIcons.GLYPH_YT_HISTORY,
                CarPlayIcons.GLYPH_YT_PLAYLIST,
                CarPlayIcons.GLYPH_YT_HEART_OUTLINE,
                CarPlayIcons.GLYPH_YT_HEART_FILLED,
                CarPlayIcons.GLYPH_YT_CHANNEL,
                CarPlayIcons.GLYPH_YT_LOCAL,
                CarPlayIcons.GLYPH_KEYBOARD,
                CarPlayIcons.GLYPH_BACK_ARROW,
                CarPlayIcons.GLYPH_SQUARE_HOME,
                CarPlayIcons.GLYPH_DOWNLOAD,
                CarPlayIcons.GLYPH_SKIP_BACK_15,
                CarPlayIcons.GLYPH_SKIP_FWD_15,
                CarPlayIcons.GLYPH_SHUFFLE,
                CarPlayIcons.GLYPH_MORE
        };
        assertEquals(26, coreGlyphs.length);
        Set<Integer> unique = new HashSet<>();
        for (int g : coreGlyphs) {
            assertTrue(g > 0);
            assertTrue("Duplicate glyph id: " + g, unique.add(g));
        }
        assertEquals(CarPlayIcons.GLYPH_GRID, CarPlayIcons.GLYPH_APP_GRID);
        assertEquals(CarPlayIcons.GLYPH_BACK_ARROW, CarPlayIcons.GLYPH_BACK);
        assertEquals(CarPlayIcons.GLYPH_SQUARE_HOME, CarPlayIcons.GLYPH_HOME);
    }

    @Test
    public void multiStopGradientsAndDarkDockColorsAreValidForAllIcons() {
        for (int iconType = 1; iconType <= 18; iconType++) {
            int[] stops = CarPlayIcons.getMultiStopGradientColors(iconType);
            assertNotNull("Stops null for " + iconType, stops);
            assertTrue("Expected >=3 gradient stops for " + iconType, stops.length >= 3);
            for (int c : stops) {
                assertEquals("Gradient stop must be opaque ARGB for " + iconType, 0xFF000000, c & 0xFF000000);
            }

            int[] darkStops = CarPlayIcons.getDarkDockGradientColors(iconType);
            assertNotNull(darkStops);
            assertEquals(3, darkStops.length);
            for (int c : darkStops) {
                assertEquals(0xFF000000, c & 0xFF000000);
            }
        }
    }

    @Test
    public void lightSurfaceAndUploadedAssetMappingsMatchCarPlayDesign() {
        assertTrue(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_CALENDAR));
        assertTrue(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_WALLPAPER));
        assertTrue(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_NOW_PLAYING));
        assertTrue(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_LOCAL_MEDIA));
        assertTrue(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_MAP));
        assertTrue(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_SETTINGS));

        assertFalse(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_BLUETOOTH));
        assertFalse(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_SPEED_BUBBLE));
        assertFalse(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_DOCK_CUSTOM));
        assertFalse(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_HOME));
        assertFalse(CarPlayIcons.isLightIconSurface(CarPlayIcons.ICON_PHONE_CARPLAY));

        assertEquals(R.drawable.ic_ios_map, CarPlayIcons.getUploadedIconResId(CarPlayIcons.ICON_MAP));
        assertEquals(R.drawable.ic_ios_settings, CarPlayIcons.getUploadedIconResId(CarPlayIcons.ICON_SETTINGS));
        assertEquals(R.drawable.ic_ios_photos, CarPlayIcons.getUploadedIconResId(CarPlayIcons.ICON_WALLPAPER));
        assertEquals(R.drawable.ic_ios_music, CarPlayIcons.getUploadedIconResId(CarPlayIcons.ICON_NOW_PLAYING));
        assertEquals(R.drawable.ic_ios_music, CarPlayIcons.getUploadedIconResId(CarPlayIcons.ICON_LOCAL_MEDIA));
        assertArrayEquals(
                CarPlayIcons.getMultiStopGradientColors(CarPlayIcons.ICON_NOW_PLAYING),
                CarPlayIcons.getMultiStopGradientColors(CarPlayIcons.ICON_LOCAL_MEDIA));
        assertEquals(R.drawable.ic_ios_phone, CarPlayIcons.getUploadedIconResId(CarPlayIcons.ICON_PHONE_CARPLAY));
        assertEquals(R.drawable.ic_ios_toyota, CarPlayIcons.getUploadedIconResId(CarPlayIcons.ICON_HOME));
        assertEquals(0, CarPlayIcons.getUploadedIconResId(CarPlayIcons.ICON_BLUETOOTH));
    }

    @Test
    public void calendarWeekdayFormattingAndSquircleMetricsAreAccurate() {
        assertEquals("THỨ HAI", CarPlayIcons.formatVietnameseWeekday(Calendar.MONDAY));
        assertEquals("THỨ BA", CarPlayIcons.formatVietnameseWeekday(Calendar.TUESDAY));
        assertEquals("THỨ TƯ", CarPlayIcons.formatVietnameseWeekday(Calendar.WEDNESDAY));
        assertEquals("THỨ NĂM", CarPlayIcons.formatVietnameseWeekday(Calendar.THURSDAY));
        assertEquals("THỨ SÁU", CarPlayIcons.formatVietnameseWeekday(Calendar.FRIDAY));
        assertEquals("THỨ BẢY", CarPlayIcons.formatVietnameseWeekday(Calendar.SATURDAY));
        assertEquals("CHỦ NHẬT", CarPlayIcons.formatVietnameseWeekday(Calendar.SUNDAY));

        assertEquals(0.2237f, CarPlayIcons.getSquircleCornerRadiusRatio(), 0.0001f);
        assertEquals(0.34f, CarPlayIcons.getSquircleCurvatureFactor(), 0.0001f);
    }

    @Test
    public void nullContextGuardsAndRemoteSheetHelpersWorkSafely() {
        assertEquals(16, CarPlayIcons.dp(null, 16f));
        assertEquals(1, CarPlayIcons.dp(null, 0f));
        assertNull(CarPlayIcons.createSquircleIcon(null, CarPlayIcons.ICON_BLUETOOTH, 48));
        assertNull(CarPlayIcons.createDockGlassIcon(null, CarPlayIcons.ICON_SPEED_BUBBLE, 48));
        assertNull(CarPlayIcons.frameAndroidAppIcon(null, null, 48));
        assertNull(CarPlayIcons.createGlyph(null, CarPlayIcons.GLYPH_APP_GRID, 24, 0xFFFFFFFF));
        assertNull(CarPlayIcons.createYouTubeLogoBadge(null, 40, 28));
        assertNull(CarPlayIcons.createChannelAvatarDrawable(null, "VTV", 40));

        assertNull(RemoteSheetHelper.createIosCloseGlyph(null, 14, 0xFFFFFFFF));
        assertEquals(0xF21C1C1E, RemoteSheetHelper.COLOR_IOS_SHEET_BG);
        assertEquals(0xFF2C2C2E, RemoteSheetHelper.COLOR_IOS_GROUP_CARD);
        assertEquals(0xFF0A84FF, RemoteSheetHelper.COLOR_IOS_BLUE);
        assertEquals(136, RemoteSheetHelper.DEFAULT_QR_FRAME_SIZE_DP);
        assertEquals(
                "Wi-Fi LAN • IP: 10.0.2.15 • Cổng: 8080",
                RemoteSheetHelper.formatCompactEndpointHint("Wi-Fi LAN", "10.0.2.15", 8080));
        RemoteSheetHelper.applySegmentedTabStyle(null, true);
        RemoteSheetHelper.applyActionCapsuleStyle(null, true);
        RemoteSheetHelper.applySheetGlassContainers(null, null, null, null);
    }
}
