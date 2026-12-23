package com.car.kitkatlauncher;

import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Tên đường và camera quanh chỗ đang xem. Lấy ở luồng riêng, có thêm gì mới thì báo cho bản đồ vẽ lại. */
final class MapNearby {

    static final int MAX_CAMERAS = 60;
    private static final int MAX_NAMES = 75;

    static final class RoadName {
        final double worldX;
        final double worldY;
        final String text;
        final String shortText;
        final int priority;

        RoadName(double lat, double lon, String text, int priority) {
            worldX = RouteGeometry.mercatorX(lon);
            worldY = RouteGeometry.mercatorY(lat);
            this.text = text;
            this.shortText = text.length() > 22 ? text.substring(0, 19) + "..." : text;
            this.priority = priority;
        }

        String key() {
            return text.toLowerCase(Locale.ROOT);
        }
    }

    /** Có luồng riêng, không phải đứng sau hàng chục ô bản đồ. */
    private static final ExecutorService WORKER = CarThreads.pool("map-data", 1, CarThreads.CAN_WAIT);

    /** Danh sách mới thay hẳn danh sách cũ, không sửa tại chỗ, nên luồng vẽ đọc không cần khóa. */
    private static volatile List<RoadName> names = Collections.emptyList();
    private static volatile List<TrafficAlertStore.TrafficItem> cameras = Collections.emptyList();
    private static volatile TrafficAlertStore cameraStore;

    private static volatile boolean loadingNames;
    private static volatile long namesAskedAtMs;
    private static volatile double namesLat = Double.NaN;
    private static volatile double namesLon = Double.NaN;

    private static volatile boolean loadingCameras;
    private static volatile long camerasAskedAtMs;
    private static volatile double camerasLat = Double.NaN;
    private static volatile double camerasLon = Double.NaN;
    private static volatile double camerasRadiusM;

    private MapNearby() {
    }

    static List<RoadName> names() {
        return names;
    }

    static List<TrafficAlertStore.TrafficItem> cameras() {
        return cameras;
    }

    static void setCameraStore(TrafficAlertStore store) {
        cameraStore = store;
        camerasAskedAtMs = 0L;
        camerasLat = Double.NaN;
        camerasLon = Double.NaN;
        camerasRadiusM = 0.0;
    }

    private static boolean isNowhere(double lat, double lon) {
        return Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0);
    }

    // --- Tên đường ---------------------------------------------------------------------------------------------

    static void loadNamesAround(final double lat, final double lon) {
        final OfflineVectorTileProvider vector = MapTiles.vectorMap();
        if (loadingNames || isNowhere(lat, lon) || (vector == null && MapTiles.client() == null)) return;
        if (!Double.isNaN(namesLat) && !names.isEmpty()
                && RouteResolver.distanceMeters(lat, lon, namesLat, namesLon) < (vector != null ? 350.0 : 900.0)) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - namesAskedAtMs < 2500L) return;
        loadingNames = true;
        namesAskedAtMs = now;
        namesLat = lat;
        namesLon = lon;
        WORKER.execute(() -> {
            try {
                List<RoadName> found = vector != null ? namesFromMap(vector, lat, lon) : new ArrayList<RoadName>();
                // Đã có tên đường từ bản đồ trên máy thì thôi hỏi mạng: cùng máy chủ với chỗ tìm địa điểm, hỏi nhiều sẽ
                // bị giới hạn đúng lúc người lái cần tìm đường.
                if (found.isEmpty() && MapTiles.mayUseNetwork()) found = namesFromNetwork(lat, lon);
                if (!found.isEmpty()) showNames(lat, lon, found);
            } catch (RuntimeException ignored) {
                // Thiếu tên đường thì bản đồ vẫn dùng được.
            } finally {
                loadingNames = false;
            }
        });
    }

    private static List<RoadName> namesFromMap(OfflineVectorTileProvider vector, double lat, double lon) {
        List<RoadName> out = new ArrayList<>();
        for (OfflineVectorTileProvider.OfflineLabelItem item : vector.queryNearbyLabels(lat, lon)) {
            out.add(new RoadName(item.lat, item.lon, item.text, item.priority));
        }
        return out;
    }

    private static List<RoadName> namesFromNetwork(double lat, double lon) {
        List<RoadName> out = new ArrayList<>();
        OkHttpClient client = MapTiles.client();
        if (client == null) return out;
        Request request = new Request.Builder()
                .url(String.format(Locale.US,
                        "https://photon.komoot.io/reverse?lat=%.5f&lon=%.5f&radius=2.0&limit=45", lat, lon))
                .header("User-Agent", "CarKitKatLauncher/1.50 (AndroidCarNav)")
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) return out;
            NetHealthChecker.markOnlineSuccess();
            JSONArray features = new JSONObject(response.body().string()).optJSONArray("features");
            Set<String> seen = new HashSet<>();
            for (int i = 0; features != null && i < features.length(); i++) {
                JSONObject feature = features.optJSONObject(i);
                if (feature != null) addPhotonNames(feature, seen, out);
            }
        } catch (Exception e) {
            NetHealthChecker.markOnlineFailure(e);
        }
        return out;
    }

    private static void addPhotonNames(JSONObject feature, Set<String> seen, List<RoadName> out) {
        JSONObject props = feature.optJSONObject("properties");
        JSONObject geometry = feature.optJSONObject("geometry");
        JSONArray at = geometry != null ? geometry.optJSONArray("coordinates") : null;
        if (props == null || at == null || at.length() < 2) return;
        double lon = at.optDouble(0, Double.NaN);
        double lat = at.optDouble(1, Double.NaN);
        if (Double.isNaN(lat) || Double.isNaN(lon)) return;
        String kind = props.optString("osm_value", "");
        String name = props.optString("name", "").trim();
        if (name.length() >= 2 && !"service".equals(kind) && seen.add(name.toLowerCase(Locale.ROOT))) {
            out.add(new RoadName(lat, lon, name, photonPriority(props.optString("osm_key", ""), kind, name)));
        }
        String street = props.optString("street", "").trim();
        if (street.length() >= 2 && seen.add(street.toLowerCase(Locale.ROOT))) {
            out.add(new RoadName(lat, lon, street, 52));
        }
    }

    private static int photonPriority(String key, String kind, String name) {
        if ("highway".equals(key)) {
            if ("motorway".equals(kind) || "trunk".equals(kind) || "primary".equals(kind)) return 82;
            return "secondary".equals(kind) || "tertiary".equals(kind) ? 70 : 55;
        }
        if ("park".equals(kind) || "water".equals(kind) || "lake".equals(kind) || "hospital".equals(kind)
                || "neighbourhood".equals(kind) || "suburb".equals(kind)) {
            return 60;
        }
        return name.length() > 20 ? 18 : 26;
    }

    /** Tên mới tìm được, cộng thêm những tên cũ còn ở gần. */
    private static void showNames(double lat, double lon, List<RoadName> found) {
        Set<String> seen = new HashSet<>();
        for (RoadName name : found) seen.add(name.key());
        List<RoadName> all = new ArrayList<>(found);
        double x = RouteGeometry.mercatorX(lon);
        double y = RouteGeometry.mercatorY(lat);
        double reach = 2800.0 / RouteGeometry.metersPerUnit(lat);
        for (RoadName old : names) {
            if (all.size() >= MAX_NAMES) break;
            if (Math.hypot(old.worldX - x, old.worldY - y) <= reach && !seen.contains(old.key())) all.add(old);
        }
        names = all;
        MapTiles.reportChange();
    }

    // --- Camera ------------------------------------------------------------------------------------------------

    static void loadCamerasAround(final double lat, final double lon, double viewRadiusM, float zoom) {
        final TrafficAlertStore store = cameraStore;
        if (store == null || loadingCameras || isNowhere(lat, lon)) return;
        final double radiusM = TrafficAlertStore.computeCameraFetchRadiusMeters(viewRadiusM, zoom);
        long now = SystemClock.uptimeMillis();
        long ageMs = camerasAskedAtMs > 0L ? now - camerasAskedAtMs : Long.MAX_VALUE;
        if (ageMs < 350L || !TrafficAlertStore.shouldRefetchCamerasForMove(
                lat, lon, camerasLat, camerasLon, viewRadiusM, radiusM, camerasRadiusM, ageMs, cameras.isEmpty())) {
            return;
        }
        loadingCameras = true;
        camerasAskedAtMs = now;
        camerasLat = lat;
        camerasLon = lon;
        camerasRadiusM = radiusM;
        WORKER.execute(() -> {
            try {
                showCameras(store.queryNearbyCameras(lat, lon, radiusM, MAX_CAMERAS));
                store.syncCamerasIfMovedAsync(lat, lon, Math.min(65_000.0, radiusM), () -> {
                    try {
                        showCameras(store.queryNearbyCameras(lat, lon, radiusM, MAX_CAMERAS));
                    } catch (RuntimeException closing) {
                        // App đang đóng, cơ sở dữ liệu đã khóa.
                    }
                });
            } catch (RuntimeException ignored) {
                // Thiếu camera thì bản đồ vẫn dùng được.
            } finally {
                loadingCameras = false;
            }
        });
    }

    private static void showCameras(List<TrafficAlertStore.TrafficItem> found) {
        List<TrafficAlertStore.TrafficItem> next = new ArrayList<>();
        if (found != null) next.addAll(found.subList(0, Math.min(MAX_CAMERAS, found.size())));
        if (sameCameras(next, cameras)) return;
        cameras = next;
        MapTiles.reportChange();
    }

    /** Xe đi một đoạn thì hỏi lại, mà thường vẫn là những camera cũ: khỏi vẽ lại bản đồ. */
    private static boolean sameCameras(List<TrafficAlertStore.TrafficItem> a, List<TrafficAlertStore.TrafficItem> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            TrafficAlertStore.TrafficItem p = a.get(i);
            TrafficAlertStore.TrafficItem q = b.get(i);
            if (p.lat != q.lat || p.lon != q.lon || p.speedLimitKmh != q.speedLimitKmh || !p.label.equals(q.label)) {
                return false;
            }
        }
        return true;
    }
}
