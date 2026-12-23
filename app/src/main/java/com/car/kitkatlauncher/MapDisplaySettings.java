package com.car.kitkatlauncher;

import android.content.SharedPreferences;

/**
 * Unified preferences state for VietMap-Live-inspired Map styles, POI layers,
 * smart auto-zoom, route line colors, reroute sensitivity, and HUD options.
 */
public final class MapDisplaySettings {

    public static final int MAP_TYPE_STANDARD = 0; // Light / Crisp Standard
    public static final int MAP_TYPE_DARK = 1;     // Night Dark
    public static final int MAP_TYPE_SATELLITE = 2; // Hybrid Satellite
    public static final int MAP_TYPE_TRAFFIC = 3;  // Live Traffic Layer

    public static final int REROUTE_LOW = 0;
    public static final int REROUTE_MEDIUM = 1;
    public static final int REROUTE_HIGH = 2;

    public static final int ROUTE_PREF_BALANCED = 0;
    public static final int ROUTE_PREF_FASTEST = 1;
    public static final int ROUTE_PREF_SHORTEST = 2;
    public static final int ROUTE_PREF_AVOID_EXPRESSWAY = 3;
    public static final int ROUTE_PREF_EXPRESSWAY = 4;

    public static final float MIN_SPEED_ICON_SCALE = 0.25f;
    public static final float MAX_SPEED_ICON_SCALE = 3.0f;
    public static final float DEFAULT_SPEED_ICON_SCALE = 1.0f;

    public static final float MIN_DAY_BRIGHTNESS = 0.35f;
    public static final float MAX_DAY_BRIGHTNESS = 1.00f;
    /** Default anti-glare Day brightness (~40% dimmer highlights for 6-inch car TN panels). */
    public static final float DEFAULT_DAY_BRIGHTNESS = 0.60f;

    public static final int[] ROUTE_CORE_COLORS = {
            0xFF2800A8, // Deep Royal Purple-Blue (VietMap default)
            0xFF0A84FF, // Apple Blue
            0xFF06B6D4, // Cyan Teal
            0xFFE11D48, // Vibrant Rose Red
            0xFF7C3AED  // Vivid Violet
    };

    public static final int[] ROUTE_OUTLINE_COLORS = {
            0xFF19006E,
            0xFF004FC4,
            0xFF0E7490,
            0xFF9F1239,
            0xFF4C1D95
    };

    public static final String[] ROUTE_COLOR_NAMES = {
            "Tím đậm", "Xanh dương", "Ngọc lam", "Đỏ hồng", "Tím sáng"
    };

    private static final String KEY_MAP_TYPE = "vmap_type";
    private static final String KEY_AUTO_ZOOM_NAV = "vmap_auto_zoom_nav";
    private static final String KEY_AUTO_ZOOM_FREE = "vmap_auto_zoom_free";
    private static final String KEY_POI_PARKING = "vmap_poi_parking";
    private static final String KEY_POI_FUEL = "vmap_poi_fuel";
    private static final String KEY_POI_SIGNAL = "vmap_poi_signal";
    private static final String KEY_POI_CAMERA = "vmap_poi_camera";
    private static final String KEY_POI_TOLL = "vmap_poi_toll";
    private static final String KEY_POI_EXIT = "vmap_poi_exit";
    private static final String KEY_TURN_ALERT_M = "vmap_turn_alert_dist_m";
    private static final String KEY_REROUTE_SENS = "vmap_reroute_sensitivity";
    private static final String KEY_ROUTE_COLOR_IDX = "vmap_route_color_idx";
    private static final String KEY_SHOW_GPS_HALO = "vmap_show_gps_halo";
    private static final String KEY_SHOW_ROUTE_SHIMMER = "vmap_show_route_shimmer";
    private static final String KEY_SHOW_NEXT_TURN_BUBBLE = "vmap_show_next_turn_bubble";
    private static final String KEY_SHOW_ROUTE_BAR = "vmap_show_route_bar";
    private static final String KEY_SHOW_DEST_CARD = "vmap_show_dest_card";
    private static final String KEY_SHOW_UPCOMING_TOLLS = "vmap_show_upcoming_tolls";
    private static final String KEY_SPEED_ICON_SCALE = "vmap_speed_icon_scale";
    private static final String KEY_DAY_MAP_BRIGHTNESS = "vmap_day_brightness";
    private static final String KEY_ROUTE_PREFERENCE = "vmap_route_preference";
    private static final String KEY_AVOID_TOLLS = "vmap_avoid_tolls";
    private static final String KEY_PREFER_GOOGLE_ROUTES_API = "vmap_prefer_google_routes_api";
    private static final String KEY_GOOGLE_MAPS_API_KEY = "vmap_google_maps_api_key";
    private static final String KEY_SHOW_ALT_PILLS_IN_NAV = "vmap_show_alt_pills_in_nav";

    public int mapType = MAP_TYPE_STANDARD;
    public boolean autoZoomNav = true;
    public boolean autoZoomFree = true;

    public boolean showPoiParking = true;
    public boolean showPoiFuel = true;
    public boolean showPoiTrafficLight = true;
    public boolean showPoiCamera = true;
    public boolean showPoiToll = true;
    public boolean showPoiExit = true;

    public int turnAlertDistMeters = 50; // 20 or 50
    public int rerouteSensitivity = REROUTE_MEDIUM;
    public int routeColorIdx = 0;

    public boolean showGpsHalo = true;
    public boolean showRouteShimmer = true;
    public boolean showNextTurnCallout = true;
    public boolean showRouteProgressBar = true;
    public boolean showDestCard = true;
    public boolean showUpcomingTollsAndRests = true;
    public float speedIconScale = DEFAULT_SPEED_ICON_SCALE;
    public float dayMapBrightness = DEFAULT_DAY_BRIGHTNESS;

    public int routePreference = ROUTE_PREF_BALANCED;
    public boolean avoidTolls = false;
    public boolean preferGoogleRoutesApi = true;
    public String googleMapsApiKey = "";
    public boolean showAltRoutePillsInNav = true;

    public void load(SharedPreferences prefs, boolean legacyDarkStyle) {
        if (prefs == null) return;
        mapType = prefs.getInt(KEY_MAP_TYPE, legacyDarkStyle ? MAP_TYPE_DARK : MAP_TYPE_STANDARD);
        if (mapType < 0 || mapType > MAP_TYPE_TRAFFIC) mapType = MAP_TYPE_STANDARD;
        autoZoomNav = prefs.getBoolean(KEY_AUTO_ZOOM_NAV, true);
        autoZoomFree = prefs.getBoolean(KEY_AUTO_ZOOM_FREE, true);
        showPoiParking = prefs.getBoolean(KEY_POI_PARKING, true);
        showPoiFuel = prefs.getBoolean(KEY_POI_FUEL, true);
        showPoiTrafficLight = prefs.getBoolean(KEY_POI_SIGNAL, true);
        showPoiCamera = prefs.getBoolean(KEY_POI_CAMERA, true);
        showPoiToll = prefs.getBoolean(KEY_POI_TOLL, true);
        showPoiExit = prefs.getBoolean(KEY_POI_EXIT, true);
        turnAlertDistMeters = prefs.getInt(KEY_TURN_ALERT_M, 50) <= 25 ? 20 : 50;
        rerouteSensitivity = Math.max(0, Math.min(2, prefs.getInt(KEY_REROUTE_SENS, REROUTE_MEDIUM)));
        routeColorIdx = Math.max(0, Math.min(ROUTE_CORE_COLORS.length - 1, prefs.getInt(KEY_ROUTE_COLOR_IDX, 0)));
        showGpsHalo = prefs.getBoolean(KEY_SHOW_GPS_HALO, true);
        showRouteShimmer = prefs.getBoolean(KEY_SHOW_ROUTE_SHIMMER, true);
        showNextTurnCallout = prefs.getBoolean(KEY_SHOW_NEXT_TURN_BUBBLE, true);
        showRouteProgressBar = prefs.getBoolean(KEY_SHOW_ROUTE_BAR, true);
        showDestCard = prefs.getBoolean(KEY_SHOW_DEST_CARD, true);
        showUpcomingTollsAndRests = prefs.getBoolean(KEY_SHOW_UPCOMING_TOLLS, true);
        speedIconScale = clampSpeedIconScale(prefs.getFloat(KEY_SPEED_ICON_SCALE, DEFAULT_SPEED_ICON_SCALE));
        dayMapBrightness = clampDayBrightness(prefs.getFloat(KEY_DAY_MAP_BRIGHTNESS, DEFAULT_DAY_BRIGHTNESS));
        routePreference = clampRoutePreference(prefs.getInt(KEY_ROUTE_PREFERENCE, ROUTE_PREF_BALANCED));
        avoidTolls = prefs.getBoolean(KEY_AVOID_TOLLS, false);
        preferGoogleRoutesApi = prefs.getBoolean(KEY_PREFER_GOOGLE_ROUTES_API, true);
        String rawKey = prefs.getString(KEY_GOOGLE_MAPS_API_KEY, "");
        googleMapsApiKey = rawKey != null ? rawKey.trim() : "";
        showAltRoutePillsInNav = prefs.getBoolean(KEY_SHOW_ALT_PILLS_IN_NAV, true);
    }

    public void save(SharedPreferences prefs) {
        if (prefs == null) return;
        String cleanKey = googleMapsApiKey != null ? googleMapsApiKey.trim() : "";
        prefs.edit()
                .putInt(KEY_MAP_TYPE, mapType)
                .putBoolean(KEY_AUTO_ZOOM_NAV, autoZoomNav)
                .putBoolean(KEY_AUTO_ZOOM_FREE, autoZoomFree)
                .putBoolean(KEY_POI_PARKING, showPoiParking)
                .putBoolean(KEY_POI_FUEL, showPoiFuel)
                .putBoolean(KEY_POI_SIGNAL, showPoiTrafficLight)
                .putBoolean(KEY_POI_CAMERA, showPoiCamera)
                .putBoolean(KEY_POI_TOLL, showPoiToll)
                .putBoolean(KEY_POI_EXIT, showPoiExit)
                .putInt(KEY_TURN_ALERT_M, turnAlertDistMeters)
                .putInt(KEY_REROUTE_SENS, rerouteSensitivity)
                .putInt(KEY_ROUTE_COLOR_IDX, routeColorIdx)
                .putBoolean(KEY_SHOW_GPS_HALO, showGpsHalo)
                .putBoolean(KEY_SHOW_ROUTE_SHIMMER, showRouteShimmer)
                .putBoolean(KEY_SHOW_NEXT_TURN_BUBBLE, showNextTurnCallout)
                .putBoolean(KEY_SHOW_ROUTE_BAR, showRouteProgressBar)
                .putBoolean(KEY_SHOW_DEST_CARD, showDestCard)
                .putBoolean(KEY_SHOW_UPCOMING_TOLLS, showUpcomingTollsAndRests)
                .putFloat(KEY_SPEED_ICON_SCALE, clampSpeedIconScale(speedIconScale))
                .putFloat(KEY_DAY_MAP_BRIGHTNESS, clampDayBrightness(dayMapBrightness))
                .putInt(KEY_ROUTE_PREFERENCE, clampRoutePreference(routePreference))
                .putBoolean(KEY_AVOID_TOLLS, avoidTolls)
                .putBoolean(KEY_PREFER_GOOGLE_ROUTES_API, preferGoogleRoutesApi)
                .putString(KEY_GOOGLE_MAPS_API_KEY, cleanKey)
                .putBoolean(KEY_SHOW_ALT_PILLS_IN_NAV, showAltRoutePillsInNav)
                .apply();
    }

    public static float clampDayBrightness(float brightness) {
        if (Float.isNaN(brightness)) return DEFAULT_DAY_BRIGHTNESS;
        float clamped = Math.max(MIN_DAY_BRIGHTNESS, Math.min(MAX_DAY_BRIGHTNESS, brightness));
        return Math.round(clamped * 20f) / 20f;
    }

    /** Computes translucent slate anti-glare alpha drawn over Day map tiles (route/labels stay 100% vivid). */
    public static int computeDayTileScrimAlpha(float brightness) {
        float b = clampDayBrightness(brightness);
        if (b >= 0.99f) return 0;
        return Math.max(0, Math.min(180, Math.round((1.0f - b) * 215f)));
    }

    /** Computes soft matte stone canvas clear color matching the dimmed Day map tile luminance. */
    public static int blendDayBaseBackground(float brightness) {
        float b = clampDayBrightness(brightness);
        float factor = 0.25f + 0.62f * b;
        int r = Math.max(48, Math.min(235, Math.round(212f * factor)));
        int g = Math.max(52, Math.min(238, Math.round(216f * factor)));
        int bl = Math.max(58, Math.min(242, Math.round(224f * factor)));
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    public static float clampSpeedIconScale(float scale) {
        if (Float.isNaN(scale)) return DEFAULT_SPEED_ICON_SCALE;
        float clamped = Math.max(MIN_SPEED_ICON_SCALE, Math.min(MAX_SPEED_ICON_SCALE, scale));
        return Math.round(clamped * 4f) / 4f; // Snap to clean 0.25x increments (0.25x .. 3.0x)
    }

    public int getActiveRouteCoreColor() {
        return ROUTE_CORE_COLORS[Math.max(0, Math.min(ROUTE_CORE_COLORS.length - 1, routeColorIdx))];
    }

    public int getActiveRouteOutlineColor() {
        return ROUTE_OUTLINE_COLORS[Math.max(0, Math.min(ROUTE_OUTLINE_COLORS.length - 1, routeColorIdx))];
    }

    public double getOffRouteThresholdMeters(float gpsAccuracyM) {
        float acc = (gpsAccuracyM > 0f && gpsAccuracyM < 80f) ? gpsAccuracyM : 20f;
        switch (rerouteSensitivity) {
            case REROUTE_HIGH:
                return Math.max(24.0, Math.min(48.0, acc * 1.15 + 8.0));
            case REROUTE_LOW:
                return Math.max(70.0, Math.min(125.0, acc * 1.65 + 32.0));
            default:
                return Math.max(40.0, Math.min(85.0, acc * 1.45 + 15.0));
        }
    }

    public boolean isDarkRendering() {
        return mapType == MAP_TYPE_DARK;
    }

    public static int clampRoutePreference(int pref) {
        return (pref >= ROUTE_PREF_BALANCED && pref <= ROUTE_PREF_EXPRESSWAY)
                ? pref : ROUTE_PREF_BALANCED;
    }

    public static String getRoutePreferenceLabel(int pref) {
        switch (clampRoutePreference(pref)) {
            case ROUTE_PREF_FASTEST:
                return "Nhanh nhất";
            case ROUTE_PREF_SHORTEST:
                return "Ngắn nhất";
            case ROUTE_PREF_AVOID_EXPRESSWAY:
                return "Tránh cao tốc";
            case ROUTE_PREF_EXPRESSWAY:
                return "Ưu tiên cao tốc";
            default:
                return "Cân bằng (Đa tuyến)";
        }
    }

    public static String getRoutePreferenceShortLabel(int pref) {
        switch (clampRoutePreference(pref)) {
            case ROUTE_PREF_FASTEST:
                return "Nhanh nhất";
            case ROUTE_PREF_SHORTEST:
                return "Ngắn nhất";
            case ROUTE_PREF_AVOID_EXPRESSWAY:
                return "Tránh CT";
            case ROUTE_PREF_EXPRESSWAY:
                return "Cao tốc";
            default:
                return "Đa tuyến";
        }
    }

    public boolean hasGoogleMapsApiKey() {
        return googleMapsApiKey != null && !googleMapsApiKey.trim().isEmpty();
    }

    public static String maskApiKey(String key) {
        if (key == null) return "";
        String t = key.trim();
        if (t.isEmpty()) return "";
        if (t.length() <= 8) return "••••" + t.substring(Math.max(0, t.length() - 2));
        return t.substring(0, 4) + "…" + t.substring(t.length() - 4);
    }

    public RouteResolver.RouteOptions toRouteOptions() {
        return new RouteResolver.RouteOptions(
                clampRoutePreference(routePreference),
                avoidTolls,
                googleMapsApiKey != null ? googleMapsApiKey.trim() : "",
                preferGoogleRoutesApi);
    }
}
