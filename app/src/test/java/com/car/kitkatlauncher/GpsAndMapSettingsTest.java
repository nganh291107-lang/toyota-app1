package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GpsAndMapSettingsTest {

    @Test
    public void gpsStabilizerRespectsDenoiseAndLagReductionOptions() {
        GpsStabilizer gps = new GpsStabilizer();
        gps.setFilterOptions(true, true);

        long t = 1_000_000L;
        assertTrue(gps.acceptRawSample(21.5940, 105.8480, 8f, 10f, true, 90f, "gps", t));
        assertEquals(36, gps.speedKmh);

        // Coarse >100m spike rejected when denoiseEnabled = true
        assertFalse(gps.acceptRawSample(21.6000, 105.8500, 150f, 12f, true, 90f, "network", t + 1000L));
        assertEquals(21.5940, gps.lat, 1e-6);

        // With lagReductionEnabled = false, new speed applies immediately without EMA blending
        gps.setFilterOptions(false, false);
        assertTrue(gps.acceptRawSample(21.5942, 105.8482, 15f, 20f, true, 120f, "gps", t + 2000L));
        assertEquals(72, gps.speedKmh);
        assertEquals(120f, gps.bearingDeg, 0.1f);
        assertEquals("gps", gps.lastProviderName);
    }

    @Test
    public void mapSpeedIconScaleClampsAndSnapsQuarterIncrements() {
        assertEquals(0.25f, MapDisplaySettings.clampSpeedIconScale(0.05f), 0.001f);
        assertEquals(3.00f, MapDisplaySettings.clampSpeedIconScale(4.50f), 0.001f);
        assertEquals(1.00f, MapDisplaySettings.clampSpeedIconScale(Float.NaN), 0.001f);
        assertEquals(1.75f, MapDisplaySettings.clampSpeedIconScale(1.70f), 0.001f);
    }

    @Test
    public void dayMapBrightnessClampsAndComputesAntiGlareScrim() {
        assertEquals(0.35f, MapDisplaySettings.clampDayBrightness(0.10f), 0.001f);
        assertEquals(1.00f, MapDisplaySettings.clampDayBrightness(1.40f), 0.001f);
        assertEquals(MapDisplaySettings.DEFAULT_DAY_BRIGHTNESS,
                MapDisplaySettings.clampDayBrightness(Float.NaN), 0.001f);
        assertEquals(0, MapDisplaySettings.computeDayTileScrimAlpha(1.00f));
        assertTrue(MapDisplaySettings.computeDayTileScrimAlpha(0.60f) >= 75);
        assertTrue(MapDisplaySettings.computeDayTileScrimAlpha(0.45f)
                > MapDisplaySettings.computeDayTileScrimAlpha(0.60f));
        int dimmedBg = MapDisplaySettings.blendDayBaseBackground(0.60f);
        int brightBg = MapDisplaySettings.blendDayBaseBackground(1.00f);
        assertTrue((dimmedBg & 0xFF) < (brightBg & 0xFF));
    }

    @Test
    public void settingsTabsSeparateGpsAndMapDistinctly() {
        assertTrue(SettingsModalHelper.TAB_GPS != SettingsModalHelper.TAB_MAP);
        assertTrue(SettingsModalHelper.TAB_GPS != SettingsModalHelper.TAB_WIDGETS);
        assertTrue(SettingsModalHelper.TAB_MAP != SettingsModalHelper.TAB_NAVIGATION);
        assertTrue(SettingsModalHelper.TAB_SYSTEM != SettingsModalHelper.TAB_ABOUT);
    }

    @Test
    public void routeOptionsAndGoogleApiKeyHelpersWorkCleanly() {
        assertEquals(MapDisplaySettings.ROUTE_PREF_BALANCED, MapDisplaySettings.clampRoutePreference(-3));
        assertEquals(MapDisplaySettings.ROUTE_PREF_BALANCED, MapDisplaySettings.clampRoutePreference(99));
        assertEquals(MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY,
                MapDisplaySettings.clampRoutePreference(MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY));
        assertEquals("Tránh cao tốc",
                MapDisplaySettings.getRoutePreferenceLabel(MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY));
        assertEquals("Ngắn nhất",
                MapDisplaySettings.getRoutePreferenceShortLabel(MapDisplaySettings.ROUTE_PREF_SHORTEST));

        assertEquals("AIza…6789", MapDisplaySettings.maskApiKey("  AIzaSyDemoKey123456789  "));
        assertEquals("", MapDisplaySettings.maskApiKey("   "));

        MapDisplaySettings ms = new MapDisplaySettings();
        assertEquals(MapDisplaySettings.ROUTE_PREF_BALANCED, ms.routePreference);
        assertFalse(ms.hasGoogleMapsApiKey());
        ms.routePreference = MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY;
        ms.avoidTolls = true;
        ms.googleMapsApiKey = " AIzaSyTestKey123456 ";
        ms.preferGoogleRoutesApi = true;

        assertTrue(ms.hasGoogleMapsApiKey());
        RouteResolver.RouteOptions opts = ms.toRouteOptions();
        assertEquals(MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY, opts.preference);
        assertTrue(opts.avoidTolls);
        assertTrue(opts.hasGoogleKey());
        assertEquals("AIzaSyTestKey123456", opts.googleApiKey);
    }
}
