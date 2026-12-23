package com.car.kitkatlauncher;

/** Các kiểu ô ảnh nền của bản đồ và nơi tải từng kiểu. Java thuần để chạy được unit test. */
final class TileSources {

    /** Kiểu ô: số chẵn là có chữ, số lẻ kế tiếp là bản không chữ (dùng khi bản đồ xoay). */
    private static final int STANDARD = 0;
    private static final int SATELLITE = 2;
    private static final int TRAFFIC = 4;
    private static final int NIGHT = 6;
    private static final String[] DISK_PREFIX = {"t/", "nl/", "sat/", "sat_nl/", "tr/", "tr_nl/", "dk_t/", "dk_nl/"};

    private static final String GOOGLE = "https://mt1.google.com/vt/lyrs=m&x=%1$d&y=%2$d&z=%3$d&hl=vi";
    private static final String GOOGLE_HTTP = "http://mt1.google.com/vt/lyrs=m&x=%1$d&y=%2$d&z=%3$d&hl=vi";
    private static final String NO_LABEL = "&apistyle=s.e%%3Al%%7Cp.v%%3Aoff";
    private static final String GOOGLE_SAT = "https://mt1.google.com/vt/lyrs=s&x=%1$d&y=%2$d&z=%3$d";
    private static final String GOOGLE_HYBRID = "https://mt1.google.com/vt/lyrs=y&x=%1$d&y=%2$d&z=%3$d&hl=vi";
    private static final String GOOGLE_TRAFFIC =
            "https://mt1.google.com/vt/lyrs=m@221097413,traffic&x=%1$d&y=%2$d&z=%3$d&hl=vi";
    private static final String ARCGIS = "https://server.arcgisonline.com/ArcGIS/rest/services/";
    private static final String ARCGIS_TILE = "/MapServer/tile/%3$d/%2$d/%1$d";
    private static final String ARCGIS_LIGHT = ARCGIS + "Canvas/World_Light_Gray_Base" + ARCGIS_TILE;
    private static final String ARCGIS_TOPO = ARCGIS + "World_Topo_Map" + ARCGIS_TILE;
    private static final String ARCGIS_TOPO_HTTP =
            "http://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map" + ARCGIS_TILE;
    private static final String ARCGIS_SAT = ARCGIS + "World_Imagery" + ARCGIS_TILE;
    private static final String OSM = "https://tile.openstreetmap.org/%3$d/%1$d/%2$d.png";

    private TileSources() {
    }

    static int styleOf(int mapType, boolean withoutLabels) {
        int base = STANDARD;
        if (mapType == MapDisplaySettings.MAP_TYPE_SATELLITE) base = SATELLITE;
        else if (mapType == MapDisplaySettings.MAP_TYPE_TRAFFIC) base = TRAFFIC;
        else if (mapType == MapDisplaySettings.MAP_TYPE_DARK) base = NIGHT;
        return withoutLabels ? base + 1 : base;
    }

    static boolean isWithoutLabels(int style) {
        return (style & 1) == 1;
    }

    static boolean isSatellite(int style) {
        return (style & ~1) == SATELLITE;
    }

    static boolean isTraffic(int style) {
        return (style & ~1) == TRAFFIC;
    }

    static boolean isNight(int style) {
        return (style & ~1) == NIGHT;
    }

    /** Tên ô trong bộ nhớ máy; giữ nguyên như các bản trước để dùng lại được ô đã tải. */
    static String diskKey(int style, int zoom, int x, int y) {
        return DISK_PREFIX[style] + zoom + "/" + x + "/" + y;
    }

    /** Các nguồn ảnh cho một kiểu ô, thử lần lượt. Có bản đồ offline thì ít nguồn hơn, vì tự vẽ được. */
    static String[] urlPatterns(int style, boolean hasVectorMap) {
        switch (style) {
            case SATELLITE:
                return new String[]{GOOGLE_HYBRID, GOOGLE_SAT, ARCGIS_SAT};
            case SATELLITE + 1:
                return new String[]{GOOGLE_SAT, ARCGIS_SAT};
            case TRAFFIC:
                return hasVectorMap ? new String[]{GOOGLE_TRAFFIC, GOOGLE}
                        : new String[]{GOOGLE_TRAFFIC, GOOGLE, OSM};
            case TRAFFIC + 1:
                return hasVectorMap ? new String[]{GOOGLE_TRAFFIC + NO_LABEL, GOOGLE + NO_LABEL}
                        : new String[]{GOOGLE_TRAFFIC + NO_LABEL, GOOGLE + NO_LABEL, ARCGIS_LIGHT};
            case STANDARD + 1:
            case NIGHT + 1:
                return hasVectorMap ? new String[]{GOOGLE + NO_LABEL, ARCGIS_LIGHT}
                        : new String[]{GOOGLE + NO_LABEL, GOOGLE_HTTP + NO_LABEL, ARCGIS_LIGHT};
            default:
                return hasVectorMap ? new String[]{GOOGLE, ARCGIS_TOPO}
                        : new String[]{GOOGLE, ARCGIS_TOPO, GOOGLE_HTTP, ARCGIS_TOPO_HTTP, OSM};
        }
    }
}
