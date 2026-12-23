package com.car.kitkatlauncher;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Lightweight geocoding and OSRM driving route resolver using shared Conscrypt OkHttpClient.
 * Supports Vietnamese address queries, coordinates, and shared Google Maps URLs on API 16+.
 */
public final class RouteResolver {

    public static final class PlaceResult {
        public final String name;
        public final String subtitle;
        public final double lat;
        public final double lon;

        public PlaceResult(String name, String subtitle, double lat, double lon) {
            this.name = name;
            this.subtitle = subtitle;
            this.lat = lat;
            this.lon = lon;
        }
    }

    public static final class RouteStep {
        public final String instructionVi;
        public final String streetName;
        public final double distanceMeters;
        public final double lat;
        public final double lon;
        public final String maneuverType;
        public final String modifier;
        public final int polyIdx;

        public RouteStep(
                String instructionVi,
                String streetName,
                double distanceMeters,
                double lat,
                double lon,
                String maneuverType,
                String modifier) {
            this(instructionVi, streetName, distanceMeters, lat, lon, maneuverType, modifier, -1);
        }

        public RouteStep(
                String instructionVi,
                String streetName,
                double distanceMeters,
                double lat,
                double lon,
                String maneuverType,
                String modifier,
                int polyIdx) {
            this.instructionVi = instructionVi;
            this.streetName = streetName;
            this.distanceMeters = distanceMeters;
            this.lat = lat;
            this.lon = lon;
            this.maneuverType = maneuverType;
            this.modifier = modifier;
            this.polyIdx = polyIdx;
        }
    }

    public static final class RouteOptions {
        public static final RouteOptions DEFAULT = new RouteOptions(
                MapDisplaySettings.ROUTE_PREF_BALANCED, false, "", false);

        public final int preference;
        public final boolean avoidTolls;
        public final String googleApiKey;
        public final boolean preferGoogleApi;

        public RouteOptions(int preference, boolean avoidTolls, String googleApiKey, boolean preferGoogleApi) {
            this.preference = MapDisplaySettings.clampRoutePreference(preference);
            this.avoidTolls = avoidTolls;
            this.googleApiKey = googleApiKey != null ? googleApiKey.trim() : "";
            this.preferGoogleApi = preferGoogleApi;
        }

        public boolean hasGoogleKey() {
            return googleApiKey != null && !googleApiKey.isEmpty();
        }

        public RouteOptions withPreference(int nextPreference) {
            return new RouteOptions(nextPreference, avoidTolls, googleApiKey, preferGoogleApi);
        }

        public RouteOptions withAvoidTolls(boolean nextAvoidTolls) {
            return new RouteOptions(preference, nextAvoidTolls, googleApiKey, preferGoogleApi);
        }
    }

    public static final class RouteData {
        public final String originName;
        public final String destName;
        public final String viaName;
        public final String roadSummary;
        public final double originLat;
        public final double originLon;
        public final double viaLat;
        public final double viaLon;
        public final boolean hasVia;
        public final double destLat;
        public final double destLon;
        public final double totalDistanceMeters;
        public final double totalDurationSec;
        public final double[] polyLats;
        public final double[] polyLons;
        public final List<RouteStep> steps;
        public final String strategyTag;
        public final boolean hasExpressway;
        public final boolean hasToll;
        public final String providerTag;
        private volatile RouteGeometry geometry;
        private volatile double expresswayMeters = -1.0;

        /** Số liệu tính sẵn để vẽ và bám theo lộ trình; lần gọi đầu mới tính. */
        RouteGeometry geometry() {
            RouteGeometry g = geometry;
            if (g == null) {
                g = new RouteGeometry(polyLats, polyLons);
                geometry = g;
            }
            return g;
        }

        public RouteData(
                String originName,
                String destName,
                String viaName,
                String roadSummary,
                double originLat,
                double originLon,
                double viaLat,
                double viaLon,
                boolean hasVia,
                double destLat,
                double destLon,
                double totalDistanceMeters,
                double totalDurationSec,
                double[] polyLats,
                double[] polyLons,
                List<RouteStep> steps) {
            this(originName, destName, viaName, roadSummary,
                    originLat, originLon, viaLat, viaLon, hasVia,
                    destLat, destLon, totalDistanceMeters, totalDurationSec,
                    polyLats, polyLons, steps, "", false, false, "");
        }

        public RouteData(
                String originName,
                String destName,
                String viaName,
                String roadSummary,
                double originLat,
                double originLon,
                double viaLat,
                double viaLon,
                boolean hasVia,
                double destLat,
                double destLon,
                double totalDistanceMeters,
                double totalDurationSec,
                double[] polyLats,
                double[] polyLons,
                List<RouteStep> steps,
                String strategyTag,
                boolean hasExpressway,
                boolean hasToll,
                String providerTag) {
            this.originName = originName;
            this.destName = destName;
            this.viaName = viaName != null ? viaName : "";
            this.roadSummary = roadSummary != null ? roadSummary : "";
            this.originLat = originLat;
            this.originLon = originLon;
            this.viaLat = viaLat;
            this.viaLon = viaLon;
            this.hasVia = hasVia;
            this.destLat = destLat;
            this.destLon = destLon;
            this.totalDistanceMeters = totalDistanceMeters;
            this.totalDurationSec = totalDurationSec;
            this.polyLats = polyLats;
            this.polyLons = polyLons;
            this.steps = steps != null ? steps : Collections.<RouteStep>emptyList();
            this.strategyTag = strategyTag != null ? strategyTag : "";
            this.hasExpressway = hasExpressway;
            this.hasToll = hasToll;
            this.providerTag = providerTag != null ? providerTag : "";
        }

        public RouteData withTags(
                String nextStrategyTag,
                boolean nextHasExpressway,
                boolean nextHasToll,
                String nextProviderTag) {
            RouteData copy = new RouteData(
                    originName, destName, viaName, roadSummary,
                    originLat, originLon, viaLat, viaLon, hasVia,
                    destLat, destLon, totalDistanceMeters, totalDurationSec,
                    polyLats, polyLons, steps,
                    nextStrategyTag, nextHasExpressway, nextHasToll, nextProviderTag);
            copy.geometry = geometry;
            copy.expresswayMeters = expresswayMeters;
            return copy;
        }

        /** Cùng lộ trình nhưng thay danh sách chỉ dẫn (số bước giữ nguyên), dùng khi tra thêm được tên đường. */
        RouteData withSteps(List<RouteStep> nextSteps, String nextRoadSummary) {
            RouteData copy = new RouteData(
                    originName, destName, viaName, nextRoadSummary,
                    originLat, originLon, viaLat, viaLon, hasVia,
                    destLat, destLon, totalDistanceMeters, totalDurationSec,
                    polyLats, polyLons, nextSteps,
                    strategyTag, hasExpressway, hasToll, providerTag);
            copy.geometry = geometry;
            return copy;
        }

        /** Cùng một lộ trình, dù nhãn hoặc tên đường có khác. */
        boolean isSameRouteAs(RouteData other) {
            return other != null && polyLats == other.polyLats && polyLons == other.polyLons;
        }

        /** Tổng quãng đường đi trên cao tốc. Phải dò chữ trong từng chỉ dẫn nên chỉ tính một lần. */
        double expresswayMeters() {
            double meters = expresswayMeters;
            if (meters < 0.0) {
                meters = computeExpresswayMeters(steps);
                expresswayMeters = meters;
            }
            return meters;
        }
    }

    /** Một yêu cầu tìm đường: từ đâu, qua đâu, tới đâu và người lái thích kiểu đường nào. */
    public static final class RouteQuery {
        final double originLat;
        final double originLon;
        final String originName;
        /** Hướng đầu xe (độ), NaN nếu không biết. */
        final double originBearing;
        final double viaLat;
        final double viaLon;
        final String viaName;
        final boolean hasVia;
        /** Chỗ phải nhập lại lộ trình cũ khi tính lại đường, NaN nếu không cần. */
        final double throughLat;
        final double throughLon;
        final double destLat;
        final double destLon;
        final String destName;
        final RouteOptions options;
        final boolean reroute;

        RouteQuery(double originLat, double originLon, String originName,
                   double viaLat, double viaLon, String viaName,
                   double destLat, double destLon, String destName, RouteOptions options) {
            this(originLat, originLon, originName, Double.NaN, viaLat, viaLon, viaName,
                    Double.NaN, Double.NaN, destLat, destLon, destName, options, false);
        }

        private RouteQuery(double originLat, double originLon, String originName, double originBearing,
                           double viaLat, double viaLon, String viaName, double throughLat, double throughLon,
                           double destLat, double destLon, String destName, RouteOptions options, boolean reroute) {
            this.originLat = originLat;
            this.originLon = originLon;
            this.originName = originName;
            this.originBearing = originBearing;
            this.viaLat = viaLat;
            this.viaLon = viaLon;
            this.viaName = viaName != null ? viaName : "";
            this.hasVia = !Double.isNaN(viaLat) && !Double.isNaN(viaLon);
            this.throughLat = throughLat;
            this.throughLon = throughLon;
            this.destLat = destLat;
            this.destLon = destLon;
            this.destName = destName;
            this.options = options != null ? options : RouteOptions.DEFAULT;
            this.reroute = reroute;
        }

        /** Xe đi chệch: từ chỗ xe đang đứng tới đích của lộ trình cũ. */
        static RouteQuery reroute(double carLat, double carLon, double carBearing,
                                  RouteData old, boolean keepVia, RouteOptions options) {
            return new RouteQuery(carLat, carLon, "Vị trí xe", carBearing,
                    keepVia ? old.viaLat : Double.NaN, keepVia ? old.viaLon : Double.NaN, keepVia ? old.viaName : "",
                    Double.NaN, Double.NaN, old.destLat, old.destLon, old.destName, options, true);
        }

        /** Vẫn tới đích cũ nhưng phải nhập lại lộ trình cũ ở điểm này. */
        private RouteQuery rejoiningAt(double lat, double lon) {
            return new RouteQuery(originLat, originLon, originName, originBearing, viaLat, viaLon, viaName,
                    lat, lon, destLat, destLon, destName, options, reroute);
        }

        boolean hasThrough() {
            return !hasVia && !Double.isNaN(throughLat) && !Double.isNaN(throughLon);
        }

        boolean wantsOneRoute() {
            return reroute || hasThrough();
        }

        private RouteData toRoute(String roadSummary, double distanceM, double durationSec,
                                  double[] lats, double[] lons, List<RouteStep> steps) {
            return new RouteData(originName, destName, viaName, roadSummary, originLat, originLon,
                    viaLat, viaLon, hasVia, destLat, destLon, distanceM, durationSec, lats, lons, steps);
        }
    }

    /** Nơi nhận lộ trình tìm được. */
    public interface RouteListener {
        /**
         * Gọi ngay khi có đường đầu tiên, rồi gọi lại mỗi khi có thêm. Đường đã báo giữ nguyên thứ tự, lần sau chỉ thêm
         * đường mới vào cuối hoặc điền thêm tên đường. Chạy trên luồng nền nên phải trả về nhanh.
         *
         * @param complete không còn tìm thêm đường nào nữa
         * @return false nếu không cần nữa
         */
        boolean onRoutes(List<RouteData> routes, boolean complete);
    }

    private static final String USER_AGENT = "CarKitKatLauncher/1.15 (Android Car Navigation)";
    private static final String BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    private static final int MAX_LINK_HTML_BYTES = 512 * 1024;
    private static final int MAX_REDIRECT_HOPS = 8;
    private static final long LINK_FOUND_TTL_MS = 30L * 60_000L;
    private static final long LINK_NOT_FOUND_TTL_MS = 8_000L;
    private static final String OLC_ALPHABET = "23456789CFGHJMPQRVWX";
    /**
     * Các mẫu để đọc liên kết bản đồ. Để riêng một lớp thì khi nào có người dán liên kết mới phải dựng: lớp ngoài được dùng
     * ngay lúc mở app chỉ để tính khoảng cách, mà dựng chừng này mẫu làm đầu xe đứng thêm một nhịp.
     */
    private static final class LinkPatterns {
        static final Pattern LAT_LON_PAIR = Pattern.compile(
                "^\\s*(?:loc\\s*:\\s*)?([+-]?\\d{1,2}(?:\\.\\d+)?)\\s*,\\s*([+-]?\\d{1,3}(?:\\.\\d+)?)\\s*(?:\\(([^)]+)\\))?\\s*$",
                Pattern.CASE_INSENSITIVE);
        static final Pattern LAT_LON_DECIMAL_PAIR = Pattern.compile(
                "^\\s*(?:loc\\s*:\\s*)?([+-]?\\d{1,2}\\.\\d+)\\s*,\\s*([+-]?\\d{1,3}\\.\\d+)\\s*(?:\\(([^)]+)\\))?\\s*$",
                Pattern.CASE_INSENSITIVE);
        static final Pattern DMS_PART = Pattern.compile(
                "(\\d{1,3})\\s*[°º]\\s*(?:(\\d{1,2}(?:\\.\\d+)?)\\s*(?:['′’])?\\s*(?:(\\d{1,2}(?:\\.\\d+)?)\\s*(?:[\"″”]|'')?)?)?\\s*([NSEW])",
                Pattern.CASE_INSENSITIVE);
        static final Pattern OLC_TOKEN = Pattern.compile(
                "^([23456789CFGHJMPQRVWX0]{2,8}\\+[23456789CFGHJMPQRVWX]{0,4})(?:[\\s,]+(.*))?$",
                Pattern.CASE_INSENSITIVE);
        static final Pattern EMBEDDED_URL = Pattern.compile("(https?://[^\\s<>\"']+)", Pattern.CASE_INSENSITIVE);
        static final Pattern HTML_MAPS_URL = Pattern.compile(
                "(https?://(?:www\\.)?(?:google\\.[^\"'<>\\s\\\\]+/maps[^\"'<>\\s\\\\]*|maps\\.google\\.[^\"'<>\\s\\\\]*|maps\\.apple\\.com[^\"'<>\\s\\\\]*))",
                Pattern.CASE_INSENSITIVE);
        /** !3dLAT!4dLON: the place itself. */
        static final Pattern PIN_3D_4D = Pattern.compile("!3d(-?\\d{1,2}\\.\\d+)!4d([+-]?\\d{1,3}\\.\\d+)");
        /** !2m2!1dLON!2dLAT: one stop of a directions link. */
        static final Pattern DIR_STOP_PIN = Pattern.compile("!2m2!1d([+-]?\\d{1,3}\\.\\d+)!2d(-?\\d{1,2}\\.\\d+)");
        /** !2dLON!3dLAT and @LAT,LON: where the map was centred, not the place. */
        static final Pattern CENTRE_2D_3D = Pattern.compile("!2d([+-]?\\d{1,3}\\.\\d+)!3d(-?\\d{1,2}\\.\\d+)");
        static final Pattern AT_LAT_LON = Pattern.compile("@(-?\\d{1,2}\\.\\d+),([+-]?\\d{1,3}\\.\\d+)");
        static final Pattern AT_CLOSE_UP = Pattern.compile("@[^,/?#]+,[^,/?#]+,(?:(?:1[5-9]|2\\d)(?:\\.\\d+)?z|\\d{1,3}m|[\\d.]+a)");
        /** APP_INITIALIZATION_STATE=[[[distance,LON,LAT]: the centre of the served page. */
        static final Pattern PAGE_CENTRE = Pattern.compile(
                "APP_INITIALIZATION_STATE\\s*=\\s*\\[\\[\\[[\\d.]+,([+-]?\\d{1,3}\\.\\d+),(-?\\d{1,2}\\.\\d+)\\]");
        static final Pattern APP_INIT_PIN = Pattern.compile(
                "\\[\\s*null\\s*,\\s*null\\s*,\\s*(-?\\d{1,2}\\.\\d{3,})\\s*,\\s*([+-]?\\d{1,3}\\.\\d{3,})\\s*\\]");
        static final Pattern PLACE_PATH = Pattern.compile("/maps/place/([^/@?#]+)");
        static final Pattern SEARCH_PATH = Pattern.compile("/maps/search/([^/@?#]+)");
        static final Pattern DIR_PATH = Pattern.compile("/maps/dir/([^?#]+)");
        static final Pattern META_TAG = Pattern.compile("<meta\\b([^>]{1,1200})>", Pattern.CASE_INSENSITIVE);
        static final Pattern LINK_TAG = Pattern.compile("<link\\b([^>]{1,1200})>", Pattern.CASE_INSENSITIVE);
        static final Pattern TITLE_TAG = Pattern.compile("<title[^>]*>([^<]{1,240})</title>", Pattern.CASE_INSENSITIVE);
    }

    private static final int MAX_ROUTES = 4;
    /** Tên lộ trình khi không biết tên con đường nào. */
    private static final String NO_SUMMARY = "Đường tối ưu";
    static final String NO_OFFLINE_SUMMARY = "Tuyến đường ngoại tuyến";
    /** Có đường đầu tiên thì đợi thêm chừng này, để máy chủ thứ hai kịp trả lời và xếp hạng chung một lượt. */
    private static final long FIRST_ANSWER_GRACE_MS = 700L;
    private static final long REROUTE_GRACE_MS = 250L;
    /** Mạng chưa trả lời sau chừng này thì tính luôn bằng dữ liệu trong máy. */
    private static final long OFFLINE_AFTER_MS = 2_500L;
    private static final long REROUTE_OFFLINE_AFTER_MS = 2_000L;
    private static final long SECOND_CHOICE_AFTER_MS = 4_000L;
    private static final long KEEP_WARM_MS = 200_000L;
    private static final String VALHALLA_URL = "https://valhalla1.openstreetmap.de";
    private static final String OSRM_URL = "https://router.project-osrm.org";
    private static final String PHOTON_URL = "https://photon.komoot.io";

    private static final ExecutorService FETCH_POOL = CarThreads.growingPool("route-fetch", CarThreads.WAITED_FOR);
    private final OkHttpClient client;
    private final OkHttpClient placeClient;
    private final OkHttpClient linkResolveClient;
    private final OkHttpClient routeClient;
    private final OkHttpClient rerouteClient;
    private final Context appContext;
    private volatile OfflinePlaceIndex offlinePlaceIndex;
    private volatile OfflineRouterEngine offlineRouterEngine;
    private volatile OfflineVectorTileProvider offlineVectorTileProvider;
    private volatile String lastRouteNotice = "";
    private final AtomicReference<Search> userSearch = new AtomicReference<>();
    private final AtomicReference<Search> rerouteSearch = new AtomicReference<>();
    private final Map<String, Long> openedAtMs = new HashMap<>();
    private final Map<String, CachedLink> linkCache = new LinkedHashMap<>();

    public RouteResolver(Context context, OkHttpClient sharedClient) {
        this.appContext = context != null ? context.getApplicationContext() : null;
        this.client = sharedClient != null ? sharedClient : TlsHelper.createOkHttpClient(context);
        this.placeClient = this.client.newBuilder()
                .connectTimeout(5_000L, TimeUnit.MILLISECONDS)
                .readTimeout(4_500L, TimeUnit.MILLISECONDS)
                .callTimeout(6_500L, TimeUnit.MILLISECONDS)
                .build();
        this.linkResolveClient = this.client.newBuilder()
                .connectTimeout(4000L, TimeUnit.MILLISECONDS)
                .readTimeout(5000L, TimeUnit.MILLISECONDS)
                .writeTimeout(4000L, TimeUnit.MILLISECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
        this.routeClient = this.client.newBuilder()
                .connectTimeout(8_000L, TimeUnit.MILLISECONDS)
                .readTimeout(14_000L, TimeUnit.MILLISECONDS)
                .callTimeout(20_000L, TimeUnit.MILLISECONDS)
                .build();
        this.rerouteClient = this.client.newBuilder()
                .connectTimeout(5_000L, TimeUnit.MILLISECONDS)
                .readTimeout(7_000L, TimeUnit.MILLISECONDS)
                .callTimeout(11_000L, TimeUnit.MILLISECONDS)
                .build();
    }

    public String getLastRouteNotice() {
        return lastRouteNotice;
    }

    public void clearLastRouteNotice() {
        lastRouteNotice = "";
    }

    public void setOfflineEngines(OfflinePlaceIndex placeIndex, OfflineRouterEngine routerEngine) {
        setOfflineEngines(placeIndex, routerEngine, null);
    }

    public void setOfflineEngines(
            OfflinePlaceIndex placeIndex,
            OfflineRouterEngine routerEngine,
            OfflineVectorTileProvider vectorProvider) {
        this.offlinePlaceIndex = placeIndex;
        this.offlineRouterEngine = routerEngine;
        this.offlineVectorTileProvider = vectorProvider;
        if (routerEngine != null && vectorProvider != null) {
            routerEngine.setVectorTileProvider(vectorProvider);
        }
    }

    private boolean isNetworkAvailable() {
        return NetHealthChecker.shouldAttemptOnline(appContext);
    }

    private static final PlaceResult[] POPULAR_VIETNAM_PLACES = new PlaceResult[]{
            new PlaceResult("Bến xe Mỹ Đình", "Nam Từ Liêm, Hà Nội", 21.0286, 105.7783),
            new PlaceResult("Bến xe Giáp Bát", "Hoàng Mai, Hà Nội", 20.9806, 105.8414),
            new PlaceResult("Bến xe Nước Ngầm", "Hoàng Mai, Hà Nội", 20.9635, 105.8405),
            new PlaceResult("Bến xe Yên Nghĩa", "Hà Đông, Hà Nội", 20.9507, 105.7441),
            new PlaceResult("Bến xe Gia Lâm", "Long Biên, Hà Nội", 21.0493, 105.8768),
            new PlaceResult("Sân bay Quốc tế Nội Bài", "Sóc Sơn, Hà Nội", 21.2187, 105.8042),
            new PlaceResult("Hồ Hoàn Kiếm (Hồ Gươm)", "Hoàn Kiếm, Hà Nội", 21.0287, 105.8524),
            new PlaceResult("Bệnh viện Bạch Mai", "Đống Đa, Hà Nội", 21.0023, 105.8407),
            new PlaceResult("Bệnh viện Việt Đức", "Hoàn Kiếm, Hà Nội", 21.0294, 105.8473),
            new PlaceResult("Bệnh viện Trung ương Quân đội 108", "Hai Bà Trưng, Hà Nội", 21.0185, 105.8606),
            new PlaceResult("Ngã Tư Sở", "Đống Đa, Hà Nội", 21.0033, 105.8204),
            new PlaceResult("Aeon Mall Long Biên", "Long Biên, Hà Nội", 21.0268, 105.8998),
            new PlaceResult("Aeon Mall Hà Đông", "Hà Đông, Hà Nội", 20.9896, 105.7519),
            new PlaceResult("Royal City", "Thanh Xuân, Hà Nội", 21.0029, 105.8152),
            new PlaceResult("Times City", "Hai Bà Trưng, Hà Nội", 20.9953, 105.8679),
            new PlaceResult("Thành phố Bắc Ninh", "Tỉnh Bắc Ninh", 21.1861, 106.0763),
            new PlaceResult("Thành phố Hải Phòng", "Hải Phòng", 20.8449, 106.6881),
            new PlaceResult("Thành phố Hạ Long", "Quảng Ninh", 20.9599, 107.0425),
            new PlaceResult("Thành phố Ninh Bình", "Ninh Bình", 20.2506, 105.9745),
            new PlaceResult("Thành phố Thanh Hóa", "Thanh Hóa", 19.8067, 105.7852),
            new PlaceResult("Thành phố Vinh", "Nghệ An", 18.6796, 105.6813),
            new PlaceResult("Thành phố Đà Nẵng", "Đà Nẵng", 16.0544, 108.2022),
            new PlaceResult("Thành phố Nha Trang", "Khánh Hòa", 12.2388, 109.1967),
            new PlaceResult("Thành phố Đà Lạt", "Lâm Đồng", 11.9404, 108.4583),
            new PlaceResult("Chợ Bến Thành", "Quận 1, TP.HCM", 10.7725, 106.6980),
            new PlaceResult("Sân bay Tân Sơn Nhất", "Tân Bình, TP.HCM", 10.8185, 106.6588),
            new PlaceResult("Bến xe Miền Đông mới", "Thủ Đức, TP.HCM", 10.8797, 106.8136),
            new PlaceResult("Bến xe Miền Tây", "Bình Tân, TP.HCM", 10.7405, 106.6197),
            new PlaceResult("Thành phố Cần Thơ", "Cần Thơ", 10.0452, 105.7469)
    };

    /** Bỏ dấu tiếng Việt và viết thường. Mỗi lượt tìm địa điểm gọi hàm này hàng nghìn lần nên phải thật nhẹ. */
    public static String foldVietnamese(String input) {
        if (input == null) return "";
        String s = input.trim();
        int n = s.length();
        char[] out = new char[n];
        int len = 0;
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c < 0x80) {
                out[len++] = c >= 'A' && c <= 'Z' ? (char) (c + 32) : c;
            } else if (c < 0x300 || (c >= 0x1E00 && c < 0x1F00)) {
                char plain = FoldTable.plain(c);
                if (plain == 0) return foldAnyScript(s);
                out[len++] = plain;
            } else if (c > 0x36F) { // từ 0x300 tới 0x36F là dấu rời, bỏ đi
                return foldAnyScript(s);
            }
        }
        return new String(out, 0, len);
    }

    private static String foldAnyScript(String s) {
        String nfd = Normalizer.normalize(s.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(nfd.length());
        for (int i = 0; i < nfd.length(); i++) {
            char c = nfd.charAt(i);
            if (c < 0x300 || c > 0x36F) out.append(c);
        }
        return out.toString().toLowerCase(Locale.ROOT);
    }

    /** Chữ Latin có dấu dựng sẵn (cả tiếng Việt) đổi ra chữ thường không dấu; 0 là chữ không đổi gọn được. */
    private static final class FoldTable {
        private static final char[] LATIN = build(0x80, 0x300);
        private static final char[] LATIN_ADDITIONAL = build(0x1E00, 0x1F00);

        static char plain(char c) {
            return c < 0x300 ? LATIN[c - 0x80] : LATIN_ADDITIONAL[c - 0x1E00];
        }

        private static char[] build(int from, int to) {
            char[] table = new char[to - from];
            for (int c = from; c < to; c++) {
                String folded = foldAnyScript(String.valueOf((char) c));
                table[c - from] = folded.length() == 1 ? folded.charAt(0) : 0;
            }
            return table;
        }
    }

    public static boolean isCurrentLocationQuery(String raw) {
        if (raw == null) return false;
        String f = foldVietnamese(raw).replaceAll("[.,()]+", " ").replaceAll("\\s+", " ").trim();
        return "vi tri cua ban".equals(f)
                || "vi tri hien tai".equals(f)
                || "vi tri xe".equals(f)
                || "vi tri gps".equals(f)
                || "current location".equals(f)
                || "my location".equals(f)
                || f.startsWith("vi tri cua ban ")
                || f.startsWith("vi tri hien tai ");
    }

    public static String expandUnaccentedPlaceQuery(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return "";
        String normalized = trimmed
                .replaceAll("(?i)\\btp\\.?\\s*hcm\\b", "thanh pho ho chi minh")
                .replaceAll("(?i)\\btp\\.?\\s*hn\\b", "ha noi")
                .replaceAll("(?i)\\bql\\.?\\s*(\\d+[a-z]?)", "quoc lo $1")
                .replaceAll("(?i)\\b(?:tl|dt|đt)\\.?\\s*(\\d+[a-z]?)", "tinh lo $1")
                .replaceAll("(?i)\\bct\\.?\\s*(\\d+)", "cao toc $1");
        String[] words = normalized.split("\\s+");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0) out.append(' ');
            String w = words[i];
            String lw = foldVietnamese(w).replaceAll("^[.,]+|[.,]+$", "");
            if ("bx".equals(lw)) out.append("ben xe");
            else if ("bv".equals(lw)) out.append("benh vien");
            else if ("sb".equals(lw)) out.append("san bay");
            else if ("dh".equals(lw)) out.append("dai hoc");
            else if ("ql".equals(lw)) out.append("quoc lo");
            else if ("tp".equals(lw)) out.append("thanh pho");
            else if ("tx".equals(lw)) out.append("thi xa");
            else if ("tt".equals(lw)) out.append("thi tran");
            else if ("cx".equals(lw)) out.append("tram xang");
            else if ("tttm".equals(lw)) out.append("trung tam thuong mai");
            else out.append(w);
        }
        return out.toString();
    }

    public static List<PlaceResult> getSuggestedQuickPlaces(double biasLat, double biasLon, boolean hasBias) {
        List<PlaceResult> list = new ArrayList<>();
        Collections.addAll(list, POPULAR_VIETNAM_PLACES);
        if (hasBias) {
            Collections.sort(list, new Comparator<PlaceResult>() {
                @Override
                public int compare(PlaceResult a, PlaceResult b) {
                    double da = distanceMeters(biasLat, biasLon, a.lat, a.lon);
                    double db = distanceMeters(biasLat, biasLon, b.lat, b.lon);
                    return Double.compare(da, db);
                }
            });
        }
        return list.subList(0, Math.min(8, list.size()));
    }

    private static List<PlaceResult> matchLocalPlacesFolded(String query) {
        String foldedQ = foldVietnamese(query);
        if (foldedQ.length() < 2) return Collections.emptyList();
        String[] tokens = foldedQ.split("\\s+");
        List<PlaceResult> out = new ArrayList<>();
        for (PlaceResult p : POPULAR_VIETNAM_PLACES) {
            String hay = foldVietnamese(p.name + " " + p.subtitle);
            boolean allMatch = true;
            for (String tok : tokens) {
                if (!tok.isEmpty() && !hay.contains(tok)) {
                    allMatch = false;
                    break;
                }
            }
            if (allMatch) {
                out.add(p);
            }
        }
        return out;
    }

    /** Nơi nhận gợi ý địa điểm. */
    public interface PlaceListener {
        /**
         * Gọi ngay khi có gợi ý, thường là dữ liệu có sẵn trong máy, rồi gọi lại khi có thêm. Chạy trên luồng nền.
         *
         * @param complete không còn gợi ý nào tới nữa
         */
        void onPlaces(List<PlaceResult> places, boolean complete);
    }

    /** Gợi ý trong lúc người lái đang gõ: có gì hiện nấy. Lần gọi sau thay cho lần trước nếu lần trước còn dở. */
    public void suggestPlaces(
            String text, double biasLat, double biasLon, boolean hasBias, PlaceListener listener) throws Exception {
        listener.onPlaces(searchPlaces(text, biasLat, biasLon, hasBias, listener), true);
    }

    /** Tìm địa điểm, nhận cả tọa độ và link Google Maps. Đợi đủ kết quả rồi mới trả về. */
    public List<PlaceResult> searchPlacesBlocking(
            String queryOrMapsUrl,
            double biasLat,
            double biasLon,
            boolean hasBias) throws Exception {
        return searchPlaces(queryOrMapsUrl, biasLat, biasLon, hasBias, null);
    }

    /** @param typing nơi nhận kết quả dần dần trong lúc người lái đang gõ, hoặc null nếu chỉ cần kết quả cuối cùng */
    private List<PlaceResult> searchPlaces(
            String queryOrMapsUrl,
            double biasLat,
            double biasLon,
            boolean hasBias,
            PlaceListener typing) throws Exception {
        String raw = queryOrMapsUrl == null ? "" : queryOrMapsUrl.trim();
        if (raw.isEmpty()) {
            throw new Exception("Chưa nhập điểm đến");
        }

        UrlResolveOutcome urlOutcome = resolveUrlInternal(raw, hasBias ? new double[]{biasLat, biasLon} : null);
        if (urlOutcome.resolvedPlace != null) {
            return Collections.singletonList(urlOutcome.resolvedPlace);
        }
        if (urlOutcome.looksLikeUrl) {
            return searchLinkedPlaceByName(urlOutcome, biasLat, biasLon, hasBias);
        }

        String textQuery = raw;

        // Short Plus Code with optional locality (e.g. "HVPW+X8 Thái Nguyên" or "HVPW+X8" near GPS)
        Matcher olcMatcher = LinkPatterns.OLC_TOKEN.matcher(textQuery);
        if (olcMatcher.matches()) {
            String codePart = olcMatcher.group(1);
            String localityPart = olcMatcher.group(2) != null ? olcMatcher.group(2).replaceFirst("^[,\\s]+", "").trim() : "";
            double[] fullOnly = decodePlusCode(codePart, 0.0, 0.0, false);
            if (fullOnly != null) {
                return Collections.singletonList(new PlaceResult(
                        "Plus Code " + codePart.toUpperCase(Locale.US),
                        String.format(Locale.US, "Google Maps (%.4f, %.4f)", fullOnly[0], fullOnly[1]),
                        fullOnly[0], fullOnly[1]));
            }
            if (!localityPart.isEmpty()) {
                List<PlaceResult> locPlaces = searchPlacesBlocking(localityPart, biasLat, biasLon, hasBias);
                if (!locPlaces.isEmpty()) {
                    PlaceResult ref = locPlaces.get(0);
                    double[] recovered = decodePlusCode(codePart, ref.lat, ref.lon, true);
                    if (recovered != null) {
                        return Collections.singletonList(new PlaceResult(
                                codePart.toUpperCase(Locale.US) + " • " + ref.name,
                                String.format(Locale.US, "Plus Code (%.4f, %.4f)", recovered[0], recovered[1]),
                                recovered[0], recovered[1]));
                    }
                }
            } else if (hasBias && isValidCoordinate(biasLat, biasLon)) {
                double[] recovered = decodePlusCode(codePart, biasLat, biasLon, true);
                if (recovered != null) {
                    return Collections.singletonList(new PlaceResult(
                            "Plus Code " + codePart.toUpperCase(Locale.US),
                            String.format(Locale.US, "Gần vị trí xe (%.4f, %.4f)", recovered[0], recovered[1]),
                            recovered[0], recovered[1]));
                }
            }
        }

        if (hasBias && isCurrentLocationQuery(textQuery)) {
            List<PlaceResult> curOut = new ArrayList<>();
            curOut.add(new PlaceResult("Vị trí hiện tại (GPS xe)", "Tọa độ GPS hiện tại", biasLat, biasLon));
            return curOut;
        }

        return searchPlacesByName(textQuery, biasLat, biasLon, hasBias, typing);
    }

    private static final int MAX_PLACES = 10;
    private static final long PLACE_GRACE_MS = 120L;
    private static final long PLACES_FRESH_MS = 600_000L;

    /** Kết quả của câu vừa tìm, để lúc bấm tìm đường khỏi phải hỏi lại đúng câu mà phần gợi ý đã hỏi. */
    private static final class FoundPlaces {
        final List<PlaceResult> places;
        final double lat;
        final double lon;
        final boolean askedEveryone;
        final long atMs = System.nanoTime() / 1_000_000L;

        FoundPlaces(List<PlaceResult> places, double lat, double lon, boolean askedEveryone) {
            this.places = places;
            this.lat = lat;
            this.lon = lon;
            this.askedEveryone = askedEveryone;
        }
    }

    private final Map<String, FoundPlaces> foundPlaces = new LinkedHashMap<String, FoundPlaces>(16, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, FoundPlaces> eldest) {
            return size() > 16;
        }
    };
    private final AtomicReference<SearchRace<PlaceResult>> suggesting = new AtomicReference<>();

    private List<PlaceResult> searchPlacesByName(final String text, final double lat, final double lon,
                                                 final boolean hasBias, final PlaceListener typing) throws Exception {
        final String cacheKey = text.toLowerCase(Locale.ROOT);
        synchronized (foundPlaces) {
            FoundPlaces known = foundPlaces.get(cacheKey);
            if (known != null && System.nanoTime() / 1_000_000L - known.atMs < PLACES_FRESH_MS
                    && (typing != null || known.askedEveryone || known.places.size() >= 4)
                    && (!hasBias || distanceMeters(known.lat, known.lon, lat, lon) < 3_000.0)) {
                return known.places;
            }
        }

        final String query = expandUnaccentedPlaceQuery(text);
        final boolean rewritten = !query.equalsIgnoreCase(text);
        final List<PlaceResult> online = Collections.synchronizedList(new ArrayList<>());
        final SearchRace<PlaceResult> race = new SearchRace<>(FETCH_POOL, typing != null ? PLACE_GRACE_MS : 0L);
        race.primary(out -> {
            List<PlaceResult> found = new ArrayList<>(matchLocalPlacesFolded(query));
            OfflinePlaceIndex index = offlinePlaceIndex;
            if (index != null) {
                found.addAll(index.searchOffline(query, lat, lon, hasBias, 12));
                if (rewritten) found.addAll(index.searchOffline(text, lat, lon, hasBias, 8));
            }
            out.add(found);
        });
        final OfflineVectorTileProvider map = offlineVectorTileProvider;
        if (hasBias && map != null && map.isAvailable()) {
            race.primary(out -> {
                out.add(map.searchOfflinePlaces(query, lat, lon, true, MAX_PLACES));
                if (rewritten) out.add(map.searchOfflinePlaces(text, lat, lon, true, 6));
            });
        }
        if (isNetworkAvailable()) {
            race.primary(fromServer(online, () -> searchPhoton(query, lat, lon, hasBias, 15)));
            if (rewritten) {
                SearchRace.Source<PlaceResult> asTyped = fromServer(online, () -> searchPhoton(text, lat, lon, hasBias, 12));
                race.backup(4_000L, asTyped).extra(found -> online.isEmpty(), asTyped);
            }
            if (typing == null) {
                // Nominatim không cho dùng để gợi ý từng chữ, nên chỉ hỏi khi người lái đã bấm tìm.
                SearchRace.Source<PlaceResult> nominatim = fromServer(online, () -> searchNominatim(query, lat, lon, hasBias));
                race.backup(5_000L, nominatim).extra(found -> online.size() < 4, nominatim);
            }
        }
        if (typing != null) {
            SearchRace<PlaceResult> previous = suggesting.getAndSet(race);
            if (previous != null) previous.cancel();
        }

        List<PlaceResult> found = race.run((all, finished) -> {
            if (typing != null && !finished) typing.onPlaces(rankPlaces(all, query, lat, lon, hasBias), false);
            return true;
        });
        List<PlaceResult> ranked = rankPlaces(found, query, lat, lon, hasBias);
        final List<PlaceResult> toKeep = new ArrayList<>(online);
        if (!toKeep.isEmpty()) {
            synchronized (foundPlaces) {
                foundPlaces.put(cacheKey, new FoundPlaces(ranked, lat, lon, typing == null));
            }
            final OfflinePlaceIndex index = offlinePlaceIndex;
            // Ghi xuống thẻ nhớ mất cả trăm mili giây, đừng bắt người lái đợi.
            if (index != null) {
                CarThreads.start("place-cache", CarThreads.CAN_WAIT, () -> index.cacheOnlineResults(toKeep));
            }
        }
        return ranked;
    }

    private static SearchRace.Source<PlaceResult> fromServer(
            final List<PlaceResult> online, final Callable<List<PlaceResult>> fetch) {
        return out -> {
            List<PlaceResult> places = fetch.call();
            online.addAll(places);
            out.add(places);
        };
    }

    /** Bỏ nơi trùng nhau (cùng tên không dấu, cách nhau dưới 350 m) rồi xếp theo độ khớp chữ và độ gần xe. */
    static List<PlaceResult> rankPlaces(
            List<PlaceResult> found, String query, double lat, double lon, boolean hasBias) {
        String folded = foldVietnamese(query);
        String[] words = folded.split("\\s+");
        List<PlaceResult> places = new ArrayList<>();
        List<String> names = new ArrayList<>();
        final Map<PlaceResult, Integer> scores = new IdentityHashMap<>();
        for (PlaceResult place : found) {
            if (hasBias && isOutOfReach(lat, lon, place.lat, place.lon)) continue;
            String name = foldVietnamese(place.name);
            boolean repeated = false;
            for (int i = 0; i < places.size() && !repeated; i++) {
                repeated = name.equals(names.get(i))
                        && distanceMeters(place.lat, place.lon, places.get(i).lat, places.get(i).lon) < 350.0;
            }
            if (repeated) continue;
            places.add(place);
            names.add(name);
            scores.put(place, scorePlace(place, name, folded, words, lat, lon, hasBias));
        }
        Collections.sort(places, (a, b) -> Integer.compare(scores.get(b), scores.get(a)));
        return places.size() > MAX_PLACES ? new ArrayList<>(places.subList(0, MAX_PLACES)) : places;
    }

    /**
     * Quá xa để lái xe tới: từ Hà Nội vào Cà Mau mới khoảng 1.500 km đường chim bay. Không có giới hạn này thì gõ
     * "ho guom" rồi bấm tìm đường là xe được dẫn sang quán Ho Guom ở Đức, vì quán đó trùng tên hoàn toàn.
     */
    static boolean isOutOfReach(double carLat, double carLon, double lat, double lon) {
        return distanceMeters(carLat, carLon, lat, lon) > 2_500_000.0;
    }

    /** "Hồ Hoàn Kiếm (Hồ Gươm)": cả tên trước ngoặc lẫn tên trong ngoặc đều là tên của nơi đó. */
    private static boolean isOneOfItsNames(String nameFold, String qFold) {
        int open = nameFold.indexOf('(');
        int close = nameFold.indexOf(')', open + 1);
        return open > 0 && close > open
                && (nameFold.substring(0, open).trim().equals(qFold)
                || nameFold.substring(open + 1, close).trim().equals(qFold));
    }

    private static int scorePlace(PlaceResult p, String nameFold, String qFold, String[] qTokens,
                                  double bLat, double bLon, boolean hasBias) {
        String fullFold = foldVietnamese(p.name + " " + p.subtitle);
        int score = 0;
        if (nameFold.equals(qFold) || isOneOfItsNames(nameFold, qFold)) score += 200;
        else if (nameFold.startsWith(qFold)) score += 120;
        else if (nameFold.contains(qFold)) score += 80;
        for (String tok : qTokens) {
            if (!tok.isEmpty()) {
                if (nameFold.contains(tok)) score += 25;
                else if (fullFold.contains(tok)) score += 10;
            }
        }
        if (hasBias) {
            double km = distanceMeters(bLat, bLon, p.lat, p.lon) / 1000.0;
            if (km < 5.0) score += 45;
            else if (km < 20.0) score += 30;
            else if (km < 60.0) score += 15;
            else if (km > 300.0) score -= 25;
        }
        return score;
    }

    /**
     * Last resort for a link that names a place Google would not locate. Any other hit of a text search would silently
     * send the car somewhere else, so only a place carrying the same full name, near the linked area, is accepted.
     */
    private List<PlaceResult> searchLinkedPlaceByName(
            UrlResolveOutcome link, double biasLat, double biasLon, boolean hasBias) throws Exception {
        if (link.fallbackPlaceQuery.isEmpty()) {
            throw new Exception(link.failureReason);
        }
        String name = GoogleMapsLink.splitNameAndAddress(link.fallbackPlaceQuery)[0];
        double[] near = link.area != null ? link.area : (hasBias ? new double[]{biasLat, biasLon} : null);
        List<PlaceResult> sameName = new ArrayList<>();
        for (PlaceResult p : searchPlacesBlocking(
                name, near != null ? near[0] : 0.0, near != null ? near[1] : 0.0, near != null)) {
            if (GoogleMapsLink.carriesSameName(name, p.name)
                    && (link.area == null || isWithinArea(link.area, p.lat, p.lon))) {
                sameName.add(p);
            }
        }
        if (sameName.isEmpty()) {
            throw new Exception(link.failureReason);
        }
        return sameName;
    }

    private static boolean isWithinArea(double[] area, double lat, double lon) {
        return area != null && distanceMeters(area[0], area[1], lat, lon) <= GoogleMapsLink.AREA_RADIUS_M;
    }

    static final class HtmlMapsExtract {
        final PlaceResult place;
        final String redirectUrl;
        final String titleHint;

        HtmlMapsExtract(PlaceResult place, String redirectUrl, String titleHint) {
            this.place = place;
            this.redirectUrl = redirectUrl != null ? redirectUrl : "";
            this.titleHint = titleHint != null ? titleHint : "";
        }
    }

    private static final class UrlResolveOutcome {
        final boolean looksLikeUrl;
        final PlaceResult resolvedPlace;
        final String fallbackPlaceQuery;
        final String failureReason;
        /** Roughly where the linked place is ({lat, lon}), or null when the link gives no clue. */
        final double[] area;

        UrlResolveOutcome(boolean looksLikeUrl, PlaceResult resolvedPlace, String fallbackPlaceQuery, String failureReason) {
            this(looksLikeUrl, resolvedPlace, fallbackPlaceQuery, failureReason, null);
        }

        UrlResolveOutcome(boolean looksLikeUrl, PlaceResult resolvedPlace, String fallbackPlaceQuery,
                          String failureReason, double[] area) {
            this.looksLikeUrl = looksLikeUrl;
            this.resolvedPlace = resolvedPlace;
            this.fallbackPlaceQuery = fallbackPlaceQuery != null ? fallbackPlaceQuery : "";
            this.failureReason = failureReason != null ? failureReason : "";
            this.area = area;
        }
    }

    private static final class CachedLink {
        final UrlResolveOutcome outcome;
        final long atMs;

        CachedLink(UrlResolveOutcome outcome, long atMs) {
            this.outcome = outcome;
            this.atMs = atMs;
        }
    }

    /**
     * Resolves coordinates from pasted coordinates, DMS strings, full Plus Codes, or shared Google/Apple Maps URLs.
     * Returns null for plain place-name queries (or Maps URLs containing a named place when coords aren't present).
     * Throws a descriptive Vietnamese error if the input is a URL that cannot yield coordinates or a place query.
     */
    public PlaceResult resolveUrlLocationBlocking(String queryOrMapsUrl) throws Exception {
        UrlResolveOutcome out = resolveUrlInternal(queryOrMapsUrl, null);
        if (out.resolvedPlace != null) {
            return out.resolvedPlace;
        }
        if (out.looksLikeUrl && out.fallbackPlaceQuery.isEmpty()) {
            throw new Exception(out.failureReason);
        }
        return null;
    }

    /** {@code near} is the car's position when known; it only helps Google read links that carry nothing but words. */
    private UrlResolveOutcome resolveUrlInternal(String queryOrMapsUrl, double[] near) {
        String raw = queryOrMapsUrl == null ? "" : queryOrMapsUrl.trim();
        if (raw.isEmpty()) {
            return new UrlResolveOutcome(false, null, "", "");
        }
        if (!containsHttpUrl(raw)) {
            return resolveTypedCoordinates(raw);
        }

        // The phone previews a link and then starts the route: answer the second request without asking Google again.
        long now = System.nanoTime() / 1_000_000L;
        synchronized (linkCache) {
            CachedLink hit = linkCache.get(raw);
            if (hit != null && now - hit.atMs < (hit.outcome.resolvedPlace != null
                    ? LINK_FOUND_TTL_MS : LINK_NOT_FOUND_TTL_MS)) {
                return hit.outcome;
            }
        }
        UrlResolveOutcome outcome = resolveSharedLink(raw, near);
        synchronized (linkCache) {
            linkCache.remove(raw);
            linkCache.put(raw, new CachedLink(outcome, System.nanoTime() / 1_000_000L));
            if (linkCache.size() > 24) {
                linkCache.remove(linkCache.keySet().iterator().next());
            }
        }
        return outcome;
    }

    private static UrlResolveOutcome resolveTypedCoordinates(String raw) {
        double[] pair = parseLatLonPairText(raw);
        if (pair != null) {
            return new UrlResolveOutcome(false, new PlaceResult(
                    String.format(Locale.US, "%.5f, %.5f", pair[0], pair[1]),
                    "Tọa độ trực tiếp", pair[0], pair[1]), "", "");
        }

        double[] dms = parseDmsCoordinates(raw);
        if (dms != null) {
            return new UrlResolveOutcome(false, new PlaceResult(
                    String.format(Locale.US, "Điểm ghim (%.5f, %.5f)", dms[0], dms[1]),
                    String.format(Locale.US, "Tọa độ DMS (%.4f, %.4f)", dms[0], dms[1]),
                    dms[0], dms[1]), "", "");
        }

        double[] fullPlus = decodePlusCode(raw, 0.0, 0.0, false);
        if (fullPlus != null) {
            return new UrlResolveOutcome(false, new PlaceResult(
                    "Plus Code " + raw.trim().toUpperCase(Locale.US),
                    String.format(Locale.US, "Google Maps (%.4f, %.4f)", fullPlus[0], fullPlus[1]),
                    fullPlus[0], fullPlus[1]), "", "");
        }
        return new UrlResolveOutcome(false, null, "", "");
    }

    private UrlResolveOutcome resolveSharedLink(String raw, double[] near) {
        Matcher em = LinkPatterns.EMBEDDED_URL.matcher(raw);
        if (!em.find()) {
            return new UrlResolveOutcome(true, null, "", "Link bản đồ không hợp lệ");
        }
        String urlPart = trimTrailingUrlPunctuation(em.group(1));
        String beforeUrl = raw.substring(0, em.start()).replace('\n', ' ').replace('\r', ' ').trim();
        String afterUrl = raw.substring(em.end()).replace('\n', ' ').replace('\r', ' ').trim();
        String rawTitleHint = !beforeUrl.isEmpty() ? beforeUrl : afterUrl;
        String shareTitleHint = isGenericPinLabel(rawTitleHint) ? "" : rawTitleHint;

        // If user pasted "21°35'03.8"N 105°49'22.1"E https://maps.app.goo.gl/..." we already have exact DMS coords!
        double[] dms = parseDmsCoordinates(raw);
        if (dms != null) {
            String lbl = !shareTitleHint.isEmpty() ? shareTitleHint : "Điểm ghim Google Maps";
            return new UrlResolveOutcome(true, new PlaceResult(
                    lbl, String.format(Locale.US, "Google Maps (%.4f, %.4f)", dms[0], dms[1]), dms[0], dms[1]), "", "");
        }

        String unwrapped = unwrapGoogleWrapperUrl(urlPart);
        PlaceResult direct = extractExactPinFromMapsUrl(unwrapped);
        if (direct != null) {
            return new UrlResolveOutcome(true, applyShareTitleHint(direct, shareTitleHint), "", "");
        }

        String finalUrl = unwrapped;
        boolean fetchable = shouldFetchMapsUrl(unwrapped);
        boolean online = isNetworkAvailable();
        boolean networkFailed = false;
        if (fetchable && online) {
            HopResolveResult hopRes = resolveUrlHops(unwrapped);
            finalUrl = hopRes.finalUrl;
            networkFailed = hopRes.networkError;
            if (hopRes.place != null) {
                return new UrlResolveOutcome(true, applyShareTitleHint(hopRes.place, shareTitleHint), "", "");
            }
        }

        // From here on the link only names a place (words and/or a feature id) or only shows a map view.
        String featureId = GoogleMapsLink.extractFeatureId(finalUrl);
        String linkText = extractPlaceQueryFromMapsUrl(finalUrl, "");
        String placeText = linkText.isEmpty() ? extractPlaceQueryFromMapsUrl("", shareTitleHint) : linkText;
        PlaceResult centre = extractMapCentreFromMapsUrl(finalUrl);
        boolean closeUp = centre != null && LinkPatterns.AT_CLOSE_UP.matcher(finalUrl).find();
        double[] area = GoogleMapsLink.approximateArea(featureId);
        if (area == null && closeUp) {
            area = new double[]{centre.lat, centre.lon};
        }
        double[] lookAround = area != null ? area
                : (centre != null ? new double[]{centre.lat, centre.lon} : near);
        if (fetchable && online && !networkFailed && isGoogleUrl(finalUrl)) {
            try {
                PlaceResult located = lookUpLinkedPlace(featureId, linkText, area, lookAround);
                if (located != null) {
                    return new UrlResolveOutcome(true, located, "", "");
                }
            } catch (IOException e) {
                NetHealthChecker.markOnlineFailure(e);
                networkFailed = true;
            }
        }

        double[] plusCode = GoogleMapsLink.coordinatesFromPlusCode(placeText, area);
        if (plusCode != null) {
            String[] split = GoogleMapsLink.splitNameAndAddress(placeText);
            return new UrlResolveOutcome(true, new PlaceResult(split[0],
                    (split[1].isEmpty() ? "" : split[1] + " • ") + "theo mã Plus " + GoogleMapsLink.findPlusCode(placeText),
                    plusCode[0], plusCode[1]), "", "");
        }

        if (centre != null) {
            if (featureId.isEmpty() && placeText.isEmpty()) {
                return new UrlResolveOutcome(true, centre, "", "");
            }
            if (closeUp) {
                return new UrlResolveOutcome(true, new PlaceResult(
                        placeText.isEmpty() ? centre.name : GoogleMapsLink.splitNameAndAddress(placeText)[0],
                        "Vị trí gần đúng • " + centre.subtitle, centre.lat, centre.lon), "", "");
            }
        }

        String failMsg;
        if (fetchable && !online) {
            failMsg = "Đầu xe đang ngoại tuyến — không thể mở link Google Maps. Hãy dán tọa độ hoặc kiểm tra mạng.";
        } else if (networkFailed) {
            failMsg = "Không kết nối được tới Google Maps để giải mã link";
        } else if (!placeText.isEmpty()) {
            failMsg = "Không xác định được vị trí chính xác của \"" + GoogleMapsLink.splitNameAndAddress(placeText)[0]
                    + "\". Hãy nhấn giữ đúng chỗ đó trên bản đồ để thả ghim rồi chia sẻ lại link.";
        } else {
            failMsg = "Không tìm thấy tọa độ trong link Google/Apple Maps";
        }
        return new UrlResolveOutcome(true, null, placeText, failMsg, area);
    }

    /**
     * Asks Google's "embed a map" page where the linked place is. Null when Google names no single place for the link
     * (or one outside the linked area); throws when the page cannot be reached.
     */
    private PlaceResult lookUpLinkedPlace(String featureId, String linkText, double[] area, double[] lookAround)
            throws IOException {
        if (!featureId.isEmpty()) {
            GoogleMapsLink.Place byId = fetchEmbedPlace(GoogleMapsLink.embedUrlForFeature(featureId));
            if (byId != null && (GoogleMapsLink.sameFeature(byId.featureId, featureId)
                    || isWithinArea(area, byId.lat, byId.lon))) {
                return toPlaceResult(byId);
            }
        }
        if (!linkText.isEmpty()) {
            GoogleMapsLink.Place byText = fetchEmbedPlace(GoogleMapsLink.embedUrlForText(linkText, lookAround));
            if (byText != null && (area == null || isWithinArea(area, byText.lat, byText.lon))) {
                return toPlaceResult(byText);
            }
        }
        return null;
    }

    private static PlaceResult toPlaceResult(GoogleMapsLink.Place p) {
        String coords = String.format(Locale.US, "Google Maps (%.5f, %.5f)", p.lat, p.lon);
        return new PlaceResult(p.name.isEmpty() ? "Điểm ghim Google Maps" : p.name,
                p.address.isEmpty() ? coords : p.address + " • " + coords, p.lat, p.lon);
    }

    private GoogleMapsLink.Place fetchEmbedPlace(String embedUrl) throws IOException {
        IOException failure = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try (Response resp = linkResolveClient.newCall(mapsPageRequest(embedUrl)).execute()) {
                if (!resp.isSuccessful()) return null;
                String html = readBodyBoundedUtf8(resp.body(), 64 * 1024);
                if (!html.isEmpty()) {
                    NetHealthChecker.markOnlineSuccess();
                    return GoogleMapsLink.parseEmbedPage(html);
                }
                failure = new IOException("empty embed page");
            } catch (IOException e) {
                failure = e;
            }
        }
        throw failure;
    }

    private static Request mapsPageRequest(String url) {
        return new Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7")
                .build();
    }

    private static boolean isGoogleUrl(String url) {
        return url != null && url.toLowerCase(Locale.ROOT).contains("google.");
    }

    /** The link identifies its place by name or feature id. Google's page for it adds no coordinates, so stop there. */
    private static boolean namesGooglePlace(String url) {
        return isGoogleUrl(url)
                && (!GoogleMapsLink.extractFeatureId(url).isEmpty() || !extractPlaceQueryFromMapsUrl(url, "").isEmpty());
    }

    private static boolean containsHttpUrl(String raw) {
        if (raw == null) return false;
        String low = raw.toLowerCase(Locale.ROOT);
        return low.contains("http://") || low.contains("https://");
    }

    private static String trimTrailingUrlPunctuation(String u) {
        if (u == null) return "";
        String s = u.trim();
        while (!s.isEmpty()) {
            char last = s.charAt(s.length() - 1);
            if (last == ')' || last == ']' || last == '>' || last == ',' || last == '.'
                    || last == ';' || last == '"' || last == '\'') {
                s = s.substring(0, s.length() - 1);
            } else {
                break;
            }
        }
        return s;
    }

    private static boolean isGenericPinLabel(String s) {
        if (s == null) return true;
        String f = foldVietnamese(s).replaceAll("[.,:!?()\\[\\]]+", " ").replaceAll("\\s+", " ").trim();
        if (f.isEmpty()) return true;
        return "ghim da tha".equals(f)
                || "dropped pin".equals(f)
                || "pinned location".equals(f)
                || "marked location".equals(f)
                || "vi tri da chia se".equals(f)
                || "vi tri duoc ghim".equals(f)
                || "shared location".equals(f)
                || "google maps".equals(f)
                || "apple maps".equals(f)
                || f.startsWith("http://")
                || f.startsWith("https://");
    }

    private static PlaceResult applyShareTitleHint(PlaceResult place, String shareTitleHint) {
        if (place == null || shareTitleHint == null || shareTitleHint.isEmpty()) return place;
        if (place.name == null || place.name.startsWith("Điểm ghim") || place.name.startsWith("Plus Code")) {
            return new PlaceResult(shareTitleHint, place.subtitle, place.lat, place.lon);
        }
        return place;
    }

    private static boolean shouldFetchMapsUrl(String url) {
        if (url == null || url.isEmpty()) return false;
        String low = url.toLowerCase(Locale.ROOT);
        if (low.contains("map_action=map") && !low.contains("center=") && !low.contains("q=")) {
            return false;
        }
        return low.contains("goo.gl")
                || low.contains("g.co")
                || low.contains("consent.google.")
                || low.contains("google.")
                || low.contains("maps.apple.com");
    }

    private static final class HopResolveResult {
        final String finalUrl;
        final PlaceResult place;
        final boolean networkError;

        HopResolveResult(String finalUrl, PlaceResult place, boolean networkError) {
            this.finalUrl = finalUrl;
            this.place = place;
            this.networkError = networkError;
        }
    }

    private HopResolveResult resolveUrlHops(String startUrl) {
        String current = unwrapGoogleWrapperUrl(startUrl);
        Set<String> visited = new HashSet<>();
        boolean networkError = false;
        String bestTitleHint = "";

        for (int hop = 0; hop < MAX_REDIRECT_HOPS; hop++) {
            current = unwrapGoogleWrapperUrl(current);
            PlaceResult direct = extractExactPinFromMapsUrl(current);
            if (direct != null) {
                return new HopResolveResult(current, applyShareTitleHint(direct, bestTitleHint), false);
            }
            if (namesGooglePlace(current) || !visited.add(current)) {
                break;
            }
            try (Response resp = linkResolveClient.newCall(mapsPageRequest(current)).execute()) {
                NetHealthChecker.markOnlineSuccess();
                String reqUrl = unwrapGoogleWrapperUrl(resp.request().url().toString());

                if (resp.isRedirect()) {
                    String loc = resp.header("Location");
                    if (loc == null || loc.trim().isEmpty()) {
                        current = reqUrl;
                        break;
                    }
                    okhttp3.HttpUrl resolved = resp.request().url().resolve(loc.trim());
                    current = resolved != null ? resolved.toString() : loc.trim();
                    continue;
                }

                if (resp.body() != null) {
                    String html = readBodyBoundedUtf8(resp.body(), MAX_LINK_HTML_BYTES);
                    if (!html.isEmpty()) {
                        HtmlMapsExtract extract = extractMapsDataFromHtml(html, reqUrl);
                        if (!extract.titleHint.isEmpty() && bestTitleHint.isEmpty()) {
                            bestTitleHint = extract.titleHint;
                        }
                        if (extract.place != null) {
                            return new HopResolveResult(reqUrl, applyShareTitleHint(extract.place, bestTitleHint), false);
                        }
                        if (!extract.redirectUrl.isEmpty() && !visited.contains(extract.redirectUrl)) {
                            current = extract.redirectUrl;
                            continue;
                        }
                    }
                }
                current = reqUrl;
                break;
            } catch (Exception e) {
                if (NetHealthChecker.isLikelyConnectivityFailure(e)) {
                    NetHealthChecker.markOnlineFailure(e);
                }
                networkError = true;
                break;
            }
        }
        return new HopResolveResult(current, extractExactPinFromMapsUrl(current), networkError);
    }

    private static String readBodyBoundedUtf8(okhttp3.ResponseBody body, int maxBytes) {
        if (body == null) return "";
        try (java.io.InputStream is = body.byteStream()) {
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream(Math.min(maxBytes, 32768));
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while (total < maxBytes && (n = is.read(buf, 0, Math.min(buf.length, maxBytes - total))) > 0) {
                baos.write(buf, 0, n);
                total += n;
            }
            return new String(baos.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    static HtmlMapsExtract extractMapsDataFromHtml(String html, String baseUrl) {
        if (html == null || html.isEmpty()) {
            return new HtmlMapsExtract(null, "", "");
        }
        String snippet = html.length() > MAX_LINK_HTML_BYTES ? html.substring(0, MAX_LINK_HTML_BYTES) : html;
        String unescaped = unescapeHtmlAndJsUrlChars(snippet);

        String titleHint = extractTitleHintFromHtml(snippet);
        String nextRedirect = "";
        PlaceResult staticMapPlace = null;
        // Without coordinates in the link, Google centres the page on the caller's IP address. That is not the place.
        List<double[]> pageCentres = new ArrayList<>();
        Matcher centreM = LinkPatterns.PAGE_CENTRE.matcher(unescaped);
        while (centreM.find()) {
            pageCentres.add(new double[]{Double.parseDouble(centreM.group(2)), Double.parseDouble(centreM.group(1))});
        }

        // 1. <meta http-equiv="refresh" ...>, og:url, and staticmap image (its single marker, never its centre)
        Matcher metaM = LinkPatterns.META_TAG.matcher(snippet);
        while (metaM.find()) {
            String attrs = metaM.group(1);
            String httpEquiv = readHtmlAttr(attrs, "http-equiv");
            String prop = readHtmlAttr(attrs, "property");
            String itemprop = readHtmlAttr(attrs, "itemprop");
            String content = readHtmlAttr(attrs, "content");
            if (content.isEmpty()) continue;

            if ("refresh".equalsIgnoreCase(httpEquiv)) {
                String refUrl = extractRefreshUrl(content);
                if (!refUrl.isEmpty() && !refUrl.contains("'+") && !refUrl.contains("\"+")) {
                    refUrl = resolveRelativeOrRawUrl(baseUrl, unescapeHtmlAndJsUrlChars(refUrl));
                    PlaceResult p = extractExactPinFromMapsUrl(refUrl);
                    if (p != null) {
                        return new HtmlMapsExtract(applyShareTitleHint(p, titleHint), refUrl, titleHint);
                    }
                    if (nextRedirect.isEmpty() && isHttpUrl(refUrl)) {
                        nextRedirect = refUrl;
                    }
                }
            } else if ("og:url".equalsIgnoreCase(prop)) {
                String ogUrl = resolveRelativeOrRawUrl(baseUrl, unescapeHtmlAndJsUrlChars(content));
                PlaceResult p = extractExactPinFromMapsUrl(ogUrl);
                if (p != null) {
                    return new HtmlMapsExtract(applyShareTitleHint(p, titleHint), ogUrl, titleHint);
                }
                if (nextRedirect.isEmpty() && isHttpUrl(ogUrl) && !ogUrl.equals(baseUrl)) {
                    nextRedirect = ogUrl;
                }
            } else if (staticMapPlace == null
                    && ("og:image".equalsIgnoreCase(prop) || "image".equalsIgnoreCase(itemprop))) {
                String imgUrl = resolveRelativeOrRawUrl(baseUrl, unescapeHtmlAndJsUrlChars(content));
                if (imgUrl.toLowerCase(Locale.ROOT).contains("staticmap")) {
                    staticMapPlace = applyShareTitleHint(extractExactPinFromMapsUrl(imgUrl), titleHint);
                    double[] centre = parseCoordsOrDmsOrPlusCode(getRawQueryParam(imgUrl, "center"));
                    if (centre != null) pageCentres.add(centre);
                }
            }
        }

        // 2. <link rel="canonical" href="...">
        Matcher linkM = LinkPatterns.LINK_TAG.matcher(snippet);
        while (linkM.find()) {
            String attrs = linkM.group(1);
            String rel = readHtmlAttr(attrs, "rel");
            if ("canonical".equalsIgnoreCase(rel)) {
                String href = readHtmlAttr(attrs, "href");
                if (!href.isEmpty()) {
                    String canonUrl = resolveRelativeOrRawUrl(baseUrl, unescapeHtmlAndJsUrlChars(href));
                    PlaceResult p = extractExactPinFromMapsUrl(canonUrl);
                    if (p != null) {
                        return new HtmlMapsExtract(applyShareTitleHint(p, titleHint), canonUrl, titleHint);
                    }
                    if (nextRedirect.isEmpty() && isHttpUrl(canonUrl) && !canonUrl.equals(baseUrl)) {
                        nextRedirect = canonUrl;
                    }
                }
            }
        }

        // 3. APP_INITIALIZATION_STATE [null,null,LAT,LON] and inline protobuf coords across up to 512KB
        Matcher initPin = LinkPatterns.APP_INIT_PIN.matcher(unescaped);
        while (initPin.find()) {
            PlaceResult p = makePlace(titleHint.isEmpty() ? "Điểm ghim Google Maps" : titleHint,
                    false, initPin.group(1), initPin.group(2));
            if (p != null && !isPageCentre(p, pageCentres)) {
                return new HtmlMapsExtract(p, "", titleHint);
            }
        }

        Matcher pin34 = LinkPatterns.PIN_3D_4D.matcher(unescaped);
        while (pin34.find()) {
            PlaceResult p = makePlace(titleHint.isEmpty() ? "Điểm ghim Google Maps" : titleHint,
                    false, pin34.group(1), pin34.group(2));
            if (p != null) {
                return new HtmlMapsExtract(p, "", titleHint);
            }
        }

        // 4. Maps URL embedded anywhere in unescaped HTML/JS (e.g. window.location / APP_INIT)
        Matcher hm = LinkPatterns.HTML_MAPS_URL.matcher(unescaped);
        String fallbackUrl = "";
        while (hm.find()) {
            String candUrl = trimTrailingUrlPunctuation(hm.group(1));
            if (candUrl.contains("staticmap")) continue;
            PlaceResult p = extractExactPinFromMapsUrl(candUrl);
            if (p != null) {
                return new HtmlMapsExtract(applyShareTitleHint(p, titleHint), candUrl, titleHint);
            }
            if (fallbackUrl.isEmpty() && !candUrl.equals(baseUrl)
                    && (candUrl.contains("/maps/place/") || candUrl.contains("/maps/search/") || candUrl.contains("/maps/dir/"))) {
                fallbackUrl = candUrl;
            }
        }

        if (staticMapPlace != null) {
            return new HtmlMapsExtract(staticMapPlace, "", titleHint);
        }

        if (nextRedirect.isEmpty() && !fallbackUrl.isEmpty()) {
            nextRedirect = fallbackUrl;
        }
        return new HtmlMapsExtract(null, nextRedirect, titleHint);
    }

    private static boolean isPageCentre(PlaceResult p, List<double[]> pageCentres) {
        for (double[] c : pageCentres) {
            if (distanceMeters(p.lat, p.lon, c[0], c[1]) < 1000.0) return true;
        }
        return false;
    }

    private static String extractTitleHintFromHtml(String snippet) {
        Matcher metaM = LinkPatterns.META_TAG.matcher(snippet);
        while (metaM.find()) {
            String attrs = metaM.group(1);
            String prop = readHtmlAttr(attrs, "property");
            String itemprop = readHtmlAttr(attrs, "itemprop");
            if ("og:title".equalsIgnoreCase(prop) || "name".equalsIgnoreCase(itemprop)) {
                String content = unescapeHtmlBasic(readHtmlAttr(attrs, "content")).trim();
                String cleaned = cleanMapsPageTitle(content);
                if (!cleaned.isEmpty()) return cleaned;
            }
        }
        Matcher tm = LinkPatterns.TITLE_TAG.matcher(snippet);
        if (tm.find()) {
            String cleaned = cleanMapsPageTitle(unescapeHtmlBasic(tm.group(1)).trim());
            if (!cleaned.isEmpty()) return cleaned;
        }
        return "";
    }

    private static String cleanMapsPageTitle(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        t = t.replaceAll("\\s*[-–·]\\s*Google Maps\\s*$", "");
        t = t.replaceAll("\\s*[-–·]\\s*Apple Maps\\s*$", "");
        t = t.trim();
        if (t.isEmpty() || isGenericPinLabel(t)) return "";
        if (parseLatLonPairText(t) != null || parseDmsCoordinates(t) != null) return "";
        return t;
    }

    private static String readHtmlAttr(String attrs, String attrName) {
        if (attrs == null || attrName == null) return "";
        Pattern p = Pattern.compile(
                "(?:^|\\s)" + Pattern.quote(attrName) + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(attrs);
        if (m.find()) {
            if (m.group(1) != null) return m.group(1);
            if (m.group(2) != null) return m.group(2);
            if (m.group(3) != null) return m.group(3);
        }
        return "";
    }

    private static String extractRefreshUrl(String content) {
        if (content == null) return "";
        Matcher m = Pattern.compile("url\\s*=\\s*['\"]?([^'\"\\s;]+)['\"]?", Pattern.CASE_INSENSITIVE).matcher(content);
        return m.find() ? m.group(1).trim() : "";
    }

    private static String resolveRelativeOrRawUrl(String baseUrl, String cand) {
        if (cand == null) return "";
        String c = cand.trim();
        if (c.startsWith("//")) return "https:" + c;
        if (isHttpUrl(c)) return c;
        if (baseUrl != null && !baseUrl.isEmpty()) {
            okhttp3.HttpUrl base = okhttp3.HttpUrl.parse(baseUrl);
            if (base != null) {
                okhttp3.HttpUrl res = base.resolve(c);
                if (res != null) return res.toString();
            }
        }
        return c;
    }

    private static boolean isHttpUrl(String u) {
        if (u == null) return false;
        String low = u.toLowerCase(Locale.ROOT);
        return low.startsWith("http://") || low.startsWith("https://");
    }

    private static String unescapeHtmlBasic(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.replace("&amp;", "&")
                .replace("&#38;", "&")
                .replace("&#x26;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
    }

    static String unescapeHtmlAndJsUrlChars(String s) {
        if (s == null || s.isEmpty()) return "";
        return unescapeHtmlBasic(s)
                .replace("\\u002F", "/")
                .replace("\\u002f", "/")
                .replace("\\u003D", "=")
                .replace("\\u003d", "=")
                .replace("\\u0026", "&")
                .replace("\\u003A", ":")
                .replace("\\u003a", ":")
                .replace("\\u002B", "+")
                .replace("\\u002b", "+")
                .replace("\\u002C", ",")
                .replace("\\u002c", ",")
                .replace("\\u003F", "?")
                .replace("\\u003f", "?")
                .replace("\\u0027", "'")
                .replace("\\u0022", "\"")
                .replace("\\u00B0", "°")
                .replace("\\u00b0", "°")
                .replace("\\x2F", "/")
                .replace("\\x2f", "/")
                .replace("\\x3D", "=")
                .replace("\\x3d", "=")
                .replace("\\x26", "&")
                .replace("\\x3A", ":")
                .replace("\\x3a", ":")
                .replace("\\x2B", "+")
                .replace("\\x2b", "+")
                .replace("\\x2C", ",")
                .replace("\\x2c", ",")
                .replace("\\x3F", "?")
                .replace("\\x3f", "?")
                .replace("\\x27", "'")
                .replace("\\x22", "\"")
                .replace("\\/", "/");
    }

    static String unwrapGoogleWrapperUrl(String url) {
        if (url == null) return "";
        String current = url.trim();
        for (int i = 0; i < 4; i++) {
            String low = current.toLowerCase(Locale.ROOT);
            String targetParam = null;
            if (low.contains("consent.google.")) {
                targetParam = getQueryParam(current, "continue");
            } else if (low.contains("://www.google.") && low.contains("/url?")
                    || low.contains("://google.") && low.contains("/url?")) {
                targetParam = getQueryParam(current, "q");
                if (targetParam == null || targetParam.isEmpty()) {
                    targetParam = getQueryParam(current, "url");
                }
            }
            if (targetParam != null && isHttpUrl(targetParam)) {
                current = targetParam;
            } else {
                break;
            }
        }
        return current;
    }

    private static String getQueryParam(String url, String key) {
        if (url == null || key == null) return null;
        int qIdx = url.indexOf('?');
        if (qIdx < 0 || qIdx >= url.length() - 1) return null;
        String qs = url.substring(qIdx + 1);
        int hashIdx = qs.indexOf('#');
        if (hashIdx >= 0) qs = qs.substring(0, hashIdx);
        String[] pairs = qs.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String k = safeUrlDecode(pair.substring(0, eq), true);
            if (key.equalsIgnoreCase(k)) {
                return safeUrlDecode(pair.substring(eq + 1), false);
            }
        }
        return null;
    }

    private static String safeUrlDecode(String raw, boolean plusAsSpace) {
        if (raw == null || raw.isEmpty()) return "";
        String prep = plusAsSpace ? raw : raw.replace("+", "%2B");
        try {
            return URLDecoder.decode(prep, "UTF-8");
        } catch (Exception e) {
            return plusAsSpace ? raw.replace('+', ' ') : raw;
        }
    }

    public static boolean isValidCoordinate(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || Double.isInfinite(lat) || Double.isInfinite(lon)) {
            return false;
        }
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
            return false;
        }
        return Math.abs(lat) >= 0.0001 || Math.abs(lon) >= 0.0001;
    }

    public static double[] parseLatLonPairText(String text) {
        if (text == null) return null;
        String decoded = safeUrlDecode(text.trim(), true).trim();
        Matcher m = LinkPatterns.LAT_LON_PAIR.matcher(decoded);
        if (!m.matches()) {
            return null;
        }
        try {
            double lat = Double.parseDouble(m.group(1));
            double lon = Double.parseDouble(m.group(2));
            return isValidCoordinate(lat, lon) ? new double[]{lat, lon} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static double[] parseDecimalLatLonPairText(String text) {
        if (text == null) return null;
        String decoded = safeUrlDecode(text.trim(), true).trim();
        Matcher m = LinkPatterns.LAT_LON_DECIMAL_PAIR.matcher(decoded);
        if (!m.matches()) {
            return null;
        }
        try {
            double lat = Double.parseDouble(m.group(1));
            double lon = Double.parseDouble(m.group(2));
            return isValidCoordinate(lat, lon) ? new double[]{lat, lon} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static double[] parseDmsCoordinates(String text) {
        if (text == null || text.isEmpty()) return null;
        String decoded = safeUrlDecode(text, true).trim();
        if (!decoded.contains("°") && !decoded.contains("º")) {
            return null;
        }
        Matcher m = LinkPatterns.DMS_PART.matcher(decoded);
        double lat = Double.NaN;
        double lon = Double.NaN;
        while (m.find()) {
            try {
                double deg = Double.parseDouble(m.group(1));
                double min = m.group(2) != null ? Double.parseDouble(m.group(2)) : 0.0;
                double sec = m.group(3) != null ? Double.parseDouble(m.group(3)) : 0.0;
                String hemi = m.group(4).toUpperCase(Locale.US);
                if (min < 0.0 || min >= 60.0 || sec < 0.0 || sec >= 60.0) {
                    continue;
                }
                double val = deg + (min / 60.0) + (sec / 3600.0);
                if ("S".equals(hemi) || "W".equals(hemi)) {
                    val = -val;
                }
                if (("N".equals(hemi) || "S".equals(hemi)) && Double.isNaN(lat) && Math.abs(val) <= 90.0) {
                    lat = val;
                } else if (("E".equals(hemi) || "W".equals(hemi)) && Double.isNaN(lon) && Math.abs(val) <= 180.0) {
                    lon = val;
                }
                if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                    return isValidCoordinate(lat, lon) ? new double[]{lat, lon} : null;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    public static double[] decodePlusCode(String rawInput, double refLat, double refLon, boolean hasRef) {
        if (rawInput == null) return null;
        String s = safeUrlDecode(rawInput.trim(), false).trim().toUpperCase(Locale.US);
        int spaceIdx = s.indexOf(' ');
        if (spaceIdx > 0) s = s.substring(0, spaceIdx);
        int commaIdx = s.indexOf(',');
        if (commaIdx > 0) s = s.substring(0, commaIdx);
        int plusIdx = s.indexOf('+');
        if (plusIdx < 2 || plusIdx > 8 || (plusIdx % 2) != 0) return null;

        String clean = s.replace("+", "");
        if (clean.length() < 4 || clean.length() > 15) return null;
        if (plusIdx < 8) {
            if (!hasRef || !isValidCoordinate(refLat, refLon) || clean.indexOf('0') >= 0) {
                return null;
            }
            int paddingLen = 8 - plusIdx;
            String prefix = encodePlusCodePrefix(refLat, refLon, paddingLen);
            if (prefix == null) return null;
            double[] recovered = decodeFullPlusCode(prefix + s);
            if (recovered == null) return null;
            double res = Math.pow(20.0, 2.0 - (paddingLen / 2.0));
            double halfRes = res * 0.5;
            double rLat = recovered[0];
            double rLon = recovered[1];
            if (refLat - rLat > halfRes && rLat + res <= 90.0) rLat += res;
            else if (rLat - refLat > halfRes && rLat - res >= -90.0) rLat -= res;
            if (refLon - rLon > halfRes) rLon += res;
            else if (rLon - refLon > halfRes) rLon -= res;
            if (rLon > 180.0) rLon -= 360.0;
            if (rLon < -180.0) rLon += 360.0;
            return isValidCoordinate(rLat, rLon) ? new double[]{rLat, rLon} : null;
        }
        return decodeFullPlusCode(s);
    }

    private static String encodePlusCodePrefix(double lat, double lon, int prefixLen) {
        double clampedLat = Math.max(-90.0, Math.min(90.0, lat));
        if (clampedLat >= 90.0) clampedLat = 89.999999;
        double normLon = lon;
        while (normLon < -180.0) normLon += 360.0;
        while (normLon >= 180.0) normLon -= 360.0;

        double adjLat = clampedLat + 90.0 + 1e-12;
        double adjLon = normLon + 180.0 + 1e-12;
        StringBuilder sb = new StringBuilder(prefixLen);
        double step = 20.0;
        for (int pair = 0; pair < prefixLen / 2; pair++) {
            int latDigit = Math.min(19, Math.max(0, (int) Math.floor(adjLat / step)));
            int lonDigit = Math.min(19, Math.max(0, (int) Math.floor(adjLon / step)));
            sb.append(OLC_ALPHABET.charAt(latDigit));
            sb.append(OLC_ALPHABET.charAt(lonDigit));
            adjLat -= latDigit * step;
            adjLon -= lonDigit * step;
            step /= 20.0;
        }
        return sb.toString();
    }

    private static double[] decodeFullPlusCode(String code) {
        if (code == null) return null;
        int plusIdx = code.indexOf('+');
        if (plusIdx != 8) return null;
        String clean = code.replace("+", "");
        boolean seenPad = false;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (c == '0') {
                if (i >= 8) return null;
                seenPad = true;
            } else {
                if (seenPad || OLC_ALPHABET.indexOf(c) < 0) return null;
            }
        }
        double latLo = -90.0;
        double lonLo = -180.0;
        double latRes = 400.0;
        double lonRes = 400.0;
        int pairCount = Math.min(clean.length(), 10);
        for (int i = 0; i < pairCount; i += 2) {
            latRes /= 20.0;
            lonRes /= 20.0;
            char lc = clean.charAt(i);
            char nc = clean.charAt(i + 1);
            if (lc == '0' || nc == '0') break;
            latLo += OLC_ALPHABET.indexOf(lc) * latRes;
            lonLo += OLC_ALPHABET.indexOf(nc) * lonRes;
        }
        for (int i = 10; i < clean.length(); i++) {
            int val = OLC_ALPHABET.indexOf(clean.charAt(i));
            latRes /= 5.0;
            lonRes /= 4.0;
            latLo += (val / 4) * latRes;
            lonLo += (val % 4) * lonRes;
        }
        double cLat = Math.max(-90.0, Math.min(90.0, latLo + latRes * 0.5));
        double cLon = Math.max(-180.0, Math.min(180.0, lonLo + lonRes * 0.5));
        return isValidCoordinate(cLat, cLon) ? new double[]{cLat, cLon} : null;
    }

    /** Any coordinates in a Maps link: the place itself when stated, otherwise where the map was centred. */
    static PlaceResult extractCoordinatesFromMapsUrl(String url) {
        PlaceResult exact = extractExactPinFromMapsUrl(url);
        return exact != null ? exact : extractMapCentreFromMapsUrl(url);
    }

    /** The coordinates a link states for the place itself; null when it only names a place or only shows a map view. */
    static PlaceResult extractExactPinFromMapsUrl(String url) {
        if (url == null || url.trim().isEmpty()) return null;
        String unwrapped = unwrapGoogleWrapperUrl(url);
        boolean isApple = unwrapped.toLowerCase(Locale.ROOT).contains("maps.apple.com");
        String label = extractPlaceLabelFromMapsUrl(unwrapped, isApple);

        // 1. /maps/dir/<orig>/.../<dest>: only the last stop is the destination
        String destStop = lastDirectionsStop(unwrapped);
        if (!destStop.isEmpty()) {
            double[] coords = parseCoordsOrDmsOrPlusCode(destStop);
            if (coords != null) return makePlace(label, isApple, coords[0], coords[1]);
            PlaceResult destPin = null;
            Matcher stop = LinkPatterns.DIR_STOP_PIN.matcher(unwrapped);
            while (stop.find()) {
                PlaceResult cand = makePlace(safeUrlDecode(destStop, true).trim(), isApple, stop.group(2), stop.group(1));
                if (cand != null) destPin = cand;
            }
            return destPin;
        }

        // 2. Pinned protobuf coordinates !3dLAT!4dLON
        PlaceResult from3d4d = null;
        Matcher pin34 = LinkPatterns.PIN_3D_4D.matcher(unwrapped);
        while (pin34.find()) {
            PlaceResult cand = makePlace(label, isApple, pin34.group(1), pin34.group(2));
            if (cand != null) from3d4d = cand;
        }
        if (from3d4d != null) return from3d4d;

        // 3. /maps/search/LAT,+LON or /maps/place/LAT,LON or /maps/place/DMS
        Matcher sm = LinkPatterns.SEARCH_PATH.matcher(unwrapped);
        if (sm.find()) {
            double[] coords = parseCoordsOrDmsOrPlusCode(sm.group(1));
            if (coords != null) return makePlace(label, isApple, coords[0], coords[1]);
        }
        Matcher pm = LinkPatterns.PLACE_PATH.matcher(unwrapped);
        if (pm.find()) {
            double[] coords = parseCoordsOrDmsOrPlusCode(pm.group(1));
            if (coords != null) return makePlace(label, isApple, coords[0], coords[1]);
        }

        // 4. Query parameters. In Apple links "ll" is the pin itself; in Google links it is only the map centre.
        String[] pinParams = isApple
                ? new String[]{"destination", "daddr", "q", "query", "coordinate", "ll"}
                : new String[]{"destination", "daddr", "q", "query", "coordinate"};
        PlaceResult fromParam = placeFromParams(unwrapped, pinParams, label, isApple);
        if (fromParam != null) return fromParam;

        // 5. staticmap?markers=...: a pin only when there is exactly one (several markers are a list of search results)
        String markers = getRawQueryParam(unwrapped, "markers");
        if (markers != null) {
            double[] only = null;
            for (String part : safeUrlDecode(markers, false).split("\\|")) {
                double[] coords = parseCoordsOrDmsOrPlusCode(part);
                if (coords == null) continue;
                if (only != null) return null;
                only = coords;
            }
            if (only != null) return makePlace(label, isApple, only[0], only[1]);
        }
        return null;
    }

    /** Where the map was centred when the link was made. Close to the place at best, so only a fallback. */
    private static PlaceResult extractMapCentreFromMapsUrl(String url) {
        if (url == null || url.trim().isEmpty()) return null;
        String unwrapped = unwrapGoogleWrapperUrl(url);
        boolean isApple = unwrapped.toLowerCase(Locale.ROOT).contains("maps.apple.com");
        String label = extractPlaceLabelFromMapsUrl(unwrapped, isApple);

        PlaceResult from2d3d = null;
        Matcher c23 = LinkPatterns.CENTRE_2D_3D.matcher(unwrapped);
        while (c23.find()) {
            PlaceResult cand = makePlace(label, isApple, c23.group(2), c23.group(1));
            if (cand != null) from2d3d = cand;
        }
        if (from2d3d != null) return from2d3d;

        PlaceResult fromParam = placeFromParams(unwrapped, new String[]{"ll", "center", "sll"}, label, isApple);
        if (fromParam != null) return fromParam;

        Matcher atm = LinkPatterns.AT_LAT_LON.matcher(unwrapped);
        return atm.find() ? makePlace(label, isApple, atm.group(1), atm.group(2)) : null;
    }

    private static PlaceResult placeFromParams(String url, String[] keys, String label, boolean isApple) {
        for (String key : keys) {
            String rawVal = getRawQueryParam(url, key);
            if (rawVal == null || rawVal.isEmpty()) continue;
            double[] coords = parseCoordsOrDmsOrPlusCode(rawVal);
            if (coords != null) {
                String qLabel = label;
                if (qLabel.startsWith("Điểm ghim")) {
                    String paren = extractParenLabel(safeUrlDecode(rawVal, true));
                    if (!paren.isEmpty() && !isGenericPinLabel(paren)) {
                        qLabel = paren;
                    }
                }
                return makePlace(qLabel, isApple, coords[0], coords[1]);
            }
        }
        return null;
    }

    /** The raw (still encoded) last stop of a /maps/dir/A/B/C link, or "". */
    private static String lastDirectionsStop(String url) {
        Matcher dm = LinkPatterns.DIR_PATH.matcher(url);
        if (!dm.find()) return "";
        String dirPath = dm.group(1);
        int atCut = dirPath.indexOf("/@");
        if (atCut >= 0) dirPath = dirPath.substring(0, atCut);
        int dataCut = dirPath.indexOf("/data=");
        if (dataCut >= 0) dirPath = dirPath.substring(0, dataCut);
        String last = "";
        for (String seg : dirPath.split("/")) {
            if (!seg.trim().isEmpty()) last = seg.trim();
        }
        return last;
    }

    private static String extractParenLabel(String decoded) {
        if (decoded == null || decoded.isEmpty()) return "";
        Matcher m = LinkPatterns.LAT_LON_PAIR.matcher(decoded.trim());
        if (m.matches() && m.groupCount() >= 3 && m.group(3) != null) {
            return m.group(3).trim();
        }
        return "";
    }

    private static double[] parseCoordsOrDmsOrPlusCode(String seg) {
        if (seg == null || seg.trim().isEmpty()) return null;
        double[] dec = parseDecimalLatLonPairText(seg);
        if (dec != null) return dec;
        double[] dms = parseDmsCoordinates(seg);
        if (dms != null) return dms;
        String rawPlus = safeUrlDecode(seg.trim(), false).trim();
        double[] plus = decodePlusCode(rawPlus, 0.0, 0.0, false);
        if (plus != null) return plus;
        // Fallback integer+decimal coordinate only if preceded by loc:
        String decoded = safeUrlDecode(seg.trim(), true).trim();
        if (decoded.toLowerCase(Locale.ROOT).startsWith("loc:")) {
            return parseLatLonPairText(decoded);
        }
        return null;
    }

    private static String getRawQueryParam(String url, String key) {
        if (url == null || key == null) return null;
        int qIdx = url.indexOf('?');
        if (qIdx < 0 || qIdx >= url.length() - 1) return null;
        String qs = url.substring(qIdx + 1);
        int hashIdx = qs.indexOf('#');
        if (hashIdx >= 0) qs = qs.substring(0, hashIdx);
        String[] pairs = qs.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String k = safeUrlDecode(pair.substring(0, eq), true);
            if (key.equalsIgnoreCase(k)) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }

    private static String extractPlaceLabelFromMapsUrl(String url, boolean isApple) {
        String fallback = isApple ? "Điểm ghim Apple Maps" : "Điểm ghim Google Maps";
        try {
            Matcher pm = LinkPatterns.PLACE_PATH.matcher(url);
            if (pm.find()) {
                String decoded = safeUrlDecode(pm.group(1), true).trim();
                if (!decoded.isEmpty()
                        && parseDecimalLatLonPairText(decoded) == null
                        && parseDmsCoordinates(decoded) == null
                        && decodePlusCode(pm.group(1), 0.0, 0.0, false) == null
                        && !isGenericPinLabel(decoded)) {
                    return decoded;
                }
            }
            for (String key : new String[]{"name", "q", "query", "daddr", "address"}) {
                String rawVal = getRawQueryParam(url, key);
                if (rawVal == null || rawVal.isEmpty()) continue;
                String decoded = safeUrlDecode(rawVal, true).trim();
                if (!decoded.isEmpty()
                        && parseLatLonPairText(decoded) == null
                        && parseDmsCoordinates(decoded) == null
                        && decodePlusCode(rawVal, 0.0, 0.0, false) == null
                        && !isGenericPinLabel(decoded)) {
                    return decoded;
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private static String extractPlaceQueryFromMapsUrl(String url, String shareTitleHint) {
        if (url != null) {
            Matcher pm = LinkPatterns.PLACE_PATH.matcher(url);
            if (pm.find()) {
                String decoded = safeUrlDecode(pm.group(1), true).trim();
                if (!decoded.isEmpty()
                        && !containsHttpUrl(decoded)
                        && parseDecimalLatLonPairText(decoded) == null
                        && parseDmsCoordinates(decoded) == null
                        && !isGenericPinLabel(decoded)) {
                    return decoded;
                }
            }
            Matcher sm = LinkPatterns.SEARCH_PATH.matcher(url);
            if (sm.find()) {
                String decoded = safeUrlDecode(sm.group(1), true).trim();
                if (!decoded.isEmpty()
                        && !containsHttpUrl(decoded)
                        && parseDecimalLatLonPairText(decoded) == null
                        && parseDmsCoordinates(decoded) == null
                        && !isGenericPinLabel(decoded)) {
                    return decoded;
                }
            }
            String destStop = safeUrlDecode(lastDirectionsStop(url), true).trim();
            if (!destStop.isEmpty() && parseCoordsOrDmsOrPlusCode(destStop) == null) {
                return destStop;
            }
            for (String key : new String[]{"destination", "daddr", "name", "q", "query", "address"}) {
                String rawVal = getRawQueryParam(url, key);
                if (rawVal == null || rawVal.isEmpty()) continue;
                String decoded = safeUrlDecode(rawVal, true).trim();
                if (!decoded.isEmpty()
                        && !containsHttpUrl(decoded)
                        && !decoded.startsWith("place_id:")
                        && parseLatLonPairText(decoded) == null
                        && parseDmsCoordinates(decoded) == null
                        && !isGenericPinLabel(decoded)) {
                    return decoded;
                }
            }
        }
        if (shareTitleHint != null && !shareTitleHint.isEmpty()
                && !containsHttpUrl(shareTitleHint)
                && !isGenericPinLabel(shareTitleHint)) {
            return shareTitleHint;
        }
        return "";
    }

    private static PlaceResult makePlace(String label, boolean isApple, double lat, double lon) {
        if (!isValidCoordinate(lat, lon)) return null;
        String src = isApple ? "Apple Maps" : "Google Maps";
        return new PlaceResult(label, String.format(Locale.US, "%s (%.4f, %.4f)", src, lat, lon), lat, lon);
    }

    private static PlaceResult makePlace(String label, boolean isApple, String latStr, String lonStr) {
        try {
            double lat = Double.parseDouble(latStr);
            double lon = Double.parseDouble(lonStr);
            return makePlace(label, isApple, lat, lon);
        } catch (Exception e) {
            return null;
        }
    }

    /** Khung quanh Việt Nam: kinh độ, vĩ độ nhỏ nhất rồi lớn nhất. */
    private static final String AROUND_VIETNAM = "101.8,8.0,109.9,23.6";

    private static boolean isAroundVietnam(double lat, double lon) {
        return lat > 8.0 && lat < 23.6 && lon > 101.8 && lon < 109.9;
    }

    private List<PlaceResult> searchPhoton(String query, double biasLat, double biasLon, boolean hasBias, int limit) throws Exception {
        StringBuilder sb = new StringBuilder(PHOTON_URL).append("/api/?limit=").append(limit).append("&q=");
        sb.append(URLEncoder.encode(query, "UTF-8"));
        if (hasBias) {
            sb.append("&lat=").append(biasLat).append("&lon=").append(biasLon);
        }
        if (!hasBias || isAroundVietnam(biasLat, biasLon)) {
            sb.append("&bbox=").append(AROUND_VIETNAM); // không thì nơi trùng tên ở nước khác chiếm hết chỗ
        }
        String json = askPlaceServer(sb.toString());
        JSONObject root = new JSONObject(json);
        JSONArray features = root.optJSONArray("features");
        List<PlaceResult> out = new ArrayList<>();
        if (features == null) return out;
        for (int i = 0; i < features.length(); i++) {
            JSONObject f = features.optJSONObject(i);
            if (f == null) continue;
            JSONObject geom = f.optJSONObject("geometry");
            JSONObject props = f.optJSONObject("properties");
            if (geom == null || props == null) continue;
            JSONArray coords = geom.optJSONArray("coordinates");
            if (coords == null || coords.length() < 2) continue;
            double lon = coords.optDouble(0);
            double lat = coords.optDouble(1);

            String name = optStr(props, "name", "");
            String street = optStr(props, "street", "");
            String district = optStr(props, "district", "");
            String city = optStr(props, "city", optStr(props, "county", optStr(props, "state", "")));
            String country = optStr(props, "country", "");

            if (name.isEmpty()) {
                name = !street.isEmpty() ? street : (!city.isEmpty() ? city : query);
            }
            StringBuilder sub = new StringBuilder();
            appendPart(sub, street);
            appendPart(sub, district);
            appendPart(sub, city);
            appendPart(sub, country);
            out.add(new PlaceResult(name, sub.length() > 0 ? sub.toString() : "Bản đồ", lat, lon));
        }
        return out;
    }

    private List<PlaceResult> searchNominatim(String query, double biasLat, double biasLon, boolean hasBias) throws Exception {
        StringBuilder sb = new StringBuilder("https://nominatim.openstreetmap.org/search?format=json&limit=8&countrycodes=vn&q=");
        sb.append(URLEncoder.encode(query, "UTF-8"));
        if (hasBias) {
            double dLat = 0.65;
            double dLon = 0.65;
            sb.append(String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f",
                    biasLon - dLon, biasLat + dLat, biasLon + dLon, biasLat - dLat));
        }
        String json = askPlaceServer(sb.toString());
        JSONArray arr = new JSONArray(json);
        List<PlaceResult> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject item = arr.optJSONObject(i);
            if (item == null) continue;
            double lat = Double.parseDouble(item.getString("lat"));
            double lon = Double.parseDouble(item.getString("lon"));
            String display = optStr(item, "display_name", query);
            int comma = display.indexOf(',');
            String title = comma > 0 ? display.substring(0, comma).trim() : display;
            String sub = comma > 0 ? display.substring(comma + 1).trim() : "";
            out.add(new PlaceResult(title, sub, lat, lon));
        }
        return out;
    }

    public static String buildGoogleMapsNavigationUri(
            double destLat, double destLon, String destName, boolean avoidHighways, boolean avoidTolls) {
        String destParam = String.format(Locale.US, "%.6f,%.6f", destLat, destLon);
        StringBuilder sb = new StringBuilder("https://www.google.com/maps/dir/?api=1&travelmode=driving&dir_action=navigate&destination=");
        try {
            sb.append(URLEncoder.encode(destParam, "UTF-8"));
        } catch (Exception e) {
            sb.append(destParam);
        }
        return sb.toString();
    }

    public static final class PolylineProjection {
        public final int segIndex;
        public final double distanceMeters;
        public final double projLat;
        public final double projLon;
        public final float segBearingDeg;
        public final double remainingAlongRouteMeters;

        public PolylineProjection(
                int segIndex,
                double distanceMeters,
                double projLat,
                double projLon,
                float segBearingDeg,
                double remainingAlongRouteMeters) {
            this.segIndex = segIndex;
            this.distanceMeters = distanceMeters;
            this.projLat = projLat;
            this.projLon = projLon;
            this.segBearingDeg = segBearingDeg;
            this.remainingAlongRouteMeters = remainingAlongRouteMeters;
        }
    }

    public static PolylineProjection projectOntoPolyline(
            double lat,
            double lon,
            double[] polyLats,
            double[] polyLons,
            int minIdx,
            int maxIdx) {
        return projectOntoPolyline(lat, lon, polyLats, polyLons, minIdx, maxIdx, null);
    }

    /** @param remainingM quãng đường tới đích tính sẵn cho từng điểm ({@link RouteGeometry#remainingM}), hoặc null */
    private static PolylineProjection projectOntoPolyline(
            double lat,
            double lon,
            double[] polyLats,
            double[] polyLons,
            int minIdx,
            int maxIdx,
            double[] remainingM) {
        if (polyLats == null || polyLons == null || polyLats.length == 0) {
            return new PolylineProjection(0, Double.MAX_VALUE, lat, lon, 0f, 0.0);
        }
        int n = Math.min(polyLats.length, polyLons.length);
        if (n == 1) {
            double d = distanceMeters(lat, lon, polyLats[0], polyLons[0]);
            return new PolylineProjection(0, d, polyLats[0], polyLons[0], 0f, 0.0);
        }
        int lo = Math.max(0, minIdx);
        int hi = Math.min(n - 2, maxIdx);
        if (hi < lo) {
            lo = 0;
            hi = n - 2;
        }
        double cosLat = Math.max(0.15, Math.cos(Math.toRadians(lat)));
        double mPerDegLat = 111320.0;
        double mPerDegLon = 111320.0 * cosLat;

        int bestSeg = lo;
        double bestDist2 = Double.MAX_VALUE;
        double bestProjLat = polyLats[lo];
        double bestProjLon = polyLons[lo];

        for (int i = lo; i <= hi; i++) {
            double aLat = polyLats[i];
            double aLon = polyLons[i];
            double bLat = polyLats[i + 1];
            double bLon = polyLons[i + 1];
            double abX = (bLon - aLon) * mPerDegLon;
            double abY = (bLat - aLat) * mPerDegLat;
            double apX = (lon - aLon) * mPerDegLon;
            double apY = (lat - aLat) * mPerDegLat;
            double len2 = abX * abX + abY * abY;
            double t = len2 > 1e-6 ? ((apX * abX + apY * abY) / len2) : 0.0;
            if (t < 0.0) t = 0.0;
            else if (t > 1.0) t = 1.0;
            double pLat = aLat + (bLat - aLat) * t;
            double pLon = aLon + (bLon - aLon) * t;
            double dx = (lon - pLon) * mPerDegLon;
            double dy = (lat - pLat) * mPerDegLat;
            double d2 = dx * dx + dy * dy;
            if (d2 < bestDist2) {
                bestDist2 = d2;
                bestSeg = i;
                bestProjLat = pLat;
                bestProjLon = pLon;
            }
        }
        float segBearing = bearingDeg(
                polyLats[bestSeg], polyLons[bestSeg],
                polyLats[bestSeg + 1], polyLons[bestSeg + 1]);
        double remM = distanceMeters(bestProjLat, bestProjLon, polyLats[bestSeg + 1], polyLons[bestSeg + 1]);
        if (remainingM != null) {
            remM += remainingM[bestSeg + 1];
        } else {
            for (int i = bestSeg + 1; i < n - 1; i++) {
                remM += distanceMeters(polyLats[i], polyLons[i], polyLats[i + 1], polyLons[i + 1]);
            }
        }
        return new PolylineProjection(bestSeg, Math.sqrt(bestDist2), bestProjLat, bestProjLon, segBearing, remM);
    }

    /** Vị trí xe trên lộ trình đang đi. Gọi mỗi lần GPS báo nên không cộng lại quãng đường còn lại từ đầu. */
    static PolylineProjection projectOntoRoute(RouteData route, double lat, double lon, int hintSegIdx) {
        return projectOntoPolylineFast(
                lat, lon, route.polyLats, route.polyLons, hintSegIdx, route.geometry().remainingM);
    }

    public static double[] pickRejoinAnchorOnRoute(
            RouteData oldRoute,
            int fromSegIdx,
            double distOffRouteM) {
        if (oldRoute == null || oldRoute.polyLats == null || oldRoute.polyLons == null) return null;
        int n = Math.min(oldRoute.polyLats.length, oldRoute.polyLons.length);
        if (n < 2) return null;
        int start = Math.max(0, Math.min(n - 2, fromSegIdx));
        double remOldM = 0.0;
        for (int i = start; i < n - 1; i++) {
            remOldM += distanceMeters(
                    oldRoute.polyLats[i], oldRoute.polyLons[i],
                    oldRoute.polyLats[i + 1], oldRoute.polyLons[i + 1]);
        }
        if (remOldM < 1100.0) return null;
        double lookaheadM = Math.max(700.0, Math.min(3600.0, Math.max(distOffRouteM * 2.5, 950.0)));
        lookaheadM = Math.min(lookaheadM, remOldM - 500.0);
        if (lookaheadM < 450.0) return null;

        double acc = 0.0;
        for (int i = start; i < n - 1; i++) {
            double segM = distanceMeters(
                    oldRoute.polyLats[i], oldRoute.polyLons[i],
                    oldRoute.polyLats[i + 1], oldRoute.polyLons[i + 1]);
            if (acc + segM >= lookaheadM && segM > 1.0) {
                double frac = Math.max(0.0, Math.min(1.0, (lookaheadM - acc) / segM));
                double aLat = oldRoute.polyLats[i] + (oldRoute.polyLats[i + 1] - oldRoute.polyLats[i]) * frac;
                double aLon = oldRoute.polyLons[i] + (oldRoute.polyLons[i + 1] - oldRoute.polyLons[i]) * frac;
                return new double[]{aLat, aLon};
            }
            acc += segM;
        }
        return null;
    }

    /**
     * Checks a narrow window around {@code hintSegIdx} first on every GPS tick before
     * falling back to a full-route projection scan when off-route or uncertain.
     */
    public static PolylineProjection projectOntoPolylineFast(
            double lat,
            double lon,
            double[] polyLats,
            double[] polyLons,
            int hintSegIdx) {
        return projectOntoPolylineFast(lat, lon, polyLats, polyLons, hintSegIdx, null);
    }

    private static PolylineProjection projectOntoPolylineFast(
            double lat,
            double lon,
            double[] polyLats,
            double[] polyLons,
            int hintSegIdx,
            double[] remainingM) {
        if (polyLats == null || polyLons == null || polyLats.length == 0) {
            return new PolylineProjection(0, Double.MAX_VALUE, lat, lon, 0f, 0.0);
        }
        int n = Math.min(polyLats.length, polyLons.length);
        if (n > 2 && hintSegIdx >= 0 && hintSegIdx < n - 1) {
            int winLo = Math.max(0, hintSegIdx - 6);
            int winHi = Math.min(n - 2, hintSegIdx + 48);
            PolylineProjection local = projectOntoPolyline(lat, lon, polyLats, polyLons, winLo, winHi, remainingM);
            if (local.distanceMeters <= 45.0) {
                return local;
            }
        }
        return projectOntoPolyline(lat, lon, polyLats, polyLons, 0, n - 1, remainingM);
    }

    public static float angularDiffDeg(float bearingA, float bearingB) {
        return Math.abs(((bearingA - bearingB + 540f) % 360f) - 180f);
    }

    public static float normalizeDeg(float deg) {
        float m = deg % 360f;
        return m < 0f ? (m + 360f) : m;
    }

    public static float shortestAngleDeltaDeg(float startDeg, float targetDeg) {
        return ((targetDeg - startDeg + 540f) % 360f) - 180f;
    }

    public static float lerpAngleDeg(float startDeg, float targetDeg, float t) {
        float clampedT = Math.max(0f, Math.min(1f, t));
        return normalizeDeg(startDeg + shortestAngleDeltaDeg(startDeg, targetDeg) * clampedT);
    }

    public static long computeGlideDurationMs(long fixIntervalMs, double stepMeters, float speedKmh) {
        if (stepMeters > 300.0) return 0L;
        if (fixIntervalMs <= 0L || fixIntervalMs > 2400L) {
            return (speedKmh >= 3f || stepMeters >= 2.0) ? 880L : 260L;
        }
        long scaled = Math.round(fixIntervalMs * 0.96);
        return Math.max(220L, Math.min(1050L, scaled));
    }

    public static double computeEffectiveOffRouteThresholdMeters(
            double baseThresholdM,
            int speedKmh,
            float angleDiffDeg) {
        if (speedKmh >= 10 && angleDiffDeg >= 115f) {
            return Math.min(baseThresholdM, 26.0);
        }
        if (speedKmh >= 8 && angleDiffDeg >= 65f) {
            return Math.min(baseThresholdM, 32.0);
        }
        if (speedKmh >= 10 && angleDiffDeg >= 35f) {
            return Math.min(baseThresholdM, 35.0);
        }
        return baseThresholdM;
    }

    public static boolean shouldTriggerAutoReroute(
            boolean hasEnteredRoute,
            boolean previewVisible,
            double minDistToPolyM,
            double effectiveThresholdM,
            double baseThresholdM,
            double movedSinceDeviatedM,
            long sustainedMs,
            int consecutiveFixes,
            int speedKmh,
            long msSinceLastReroute,
            long cooldownMs,
            double remainingToDestM,
            boolean rerouteInProgress) {
        if (!hasEnteredRoute || previewVisible || rerouteInProgress) return false;
        if (minDistToPolyM <= effectiveThresholdM) return false;
        if (remainingToDestM <= 80.0 || msSinceLastReroute < cooldownMs) return false;
        if (consecutiveFixes < 2) return false;

        boolean twoDistinctMovingFixes = speedKmh >= 8
                && (movedSinceDeviatedM >= 12.0
                    || (sustainedMs >= 750L && (movedSinceDeviatedM >= 5.0 || minDistToPolyM >= Math.max(32.0, effectiveThresholdM + 3.0)))
                    || minDistToPolyM > baseThresholdM + 18.0);
        boolean steadyDrift = sustainedMs >= 1500L
                && (movedSinceDeviatedM >= 15.0 || minDistToPolyM > baseThresholdM + 25.0);
        return twoDistinctMovingFixes || steadyDrift;
    }

    private static boolean isDuplicateInList(List<RouteData> existing, RouteData cand) {
        for (RouteData ex : existing) {
            if (ex == cand || isSameCorridorRoute(ex, cand)) return true;
        }
        return false;
    }

    /**
     * Tìm đường, báo ngay khi có đường đầu tiên. Gọi từ luồng nền; trả về khi không còn tìm thêm.
     * Lần tìm mới thay cho lần trước nếu lần trước còn dở.
     *
     * @throws Exception khi không tìm được đường nào, kèm lý do để báo người lái
     */
    public void findRoutes(RouteQuery query, RouteListener listener) throws Exception {
        Search search = new Search(query, listener);
        abandon(userSearch.getAndSet(search));
        abandon(rerouteSearch.getAndSet(null));
        search.run();
    }

    /** Tính lại đường khi xe đi chệch. Chỉ cần một đường nên có là thôi, sau đó chỉ điền thêm tên đường. */
    public void findReroute(RouteQuery query, RouteData oldRoute, int fromPolyIdx, double distOffRouteM,
                            RouteListener listener) throws Exception {
        Search direct = new Search(query, listener);
        abandon(rerouteSearch.getAndSet(direct));
        try {
            direct.run();
        } catch (Exception noDirectRoute) {
            double[] anchor = direct.gotAnswer() && !query.hasVia
                    ? pickRejoinAnchorOnRoute(oldRoute, fromPolyIdx, distOffRouteM) : null;
            if (anchor == null
                    || distanceMeters(query.originLat, query.originLon, anchor[0], anchor[1]) < 220.0) {
                throw noDirectRoute;
            }
            Search rejoining = new Search(query.rejoiningAt(anchor[0], anchor[1]), listener);
            if (!rerouteSearch.compareAndSet(direct, rejoining)) throw noDirectRoute;
            try {
                rejoining.run();
            } catch (Exception alsoFailed) {
                throw noDirectRoute;
            }
        }
    }

    private static void abandon(Search search) {
        if (search != null) search.abandon();
    }

    /**
     * Gọi lúc người lái vừa mở ô tìm đường: mở sẵn kết nối tới các máy chủ (bắt tay bảo mật trên đầu xe mất cả giây) và
     * đọc sẵn tên đường quanh xe trong bản đồ trên máy, để gõ chữ đầu tiên là có gợi ý.
     */
    public void prepareForSearch(final double lat, final double lon, final boolean hasFix) {
        CarThreads.start("search-prepare", CarThreads.CAN_WAIT, () -> {
            OfflinePlaceIndex index = offlinePlaceIndex;
            if (index != null) index.ensureSeededBlocking();
            OfflineVectorTileProvider map = offlineVectorTileProvider;
            if (hasFix && map != null && map.isAvailable()) map.placesAround(lat, lon);
        });
        openRouteServersAsync();
        openConnectionAsync(PHOTON_URL + "/");
    }

    /** Mở sẵn kết nối tới các máy chủ tìm đường. Gọi được thường xuyên, kết nối còn dùng được thì không làm gì. */
    public void openRouteServersAsync() {
        openConnectionAsync(VALHALLA_URL + "/status");
        openConnectionAsync(OSRM_URL + "/");
    }

    private void openConnectionAsync(final String url) {
        final long now = System.nanoTime() / 1_000_000L;
        synchronized (openedAtMs) {
            Long openedAt = openedAtMs.get(url);
            if (openedAt != null && now - openedAt < KEEP_WARM_MS) return;
            openedAtMs.put(url, now);
        }
        FETCH_POOL.execute(() -> {
            Request ping = new Request.Builder().url(url).header("User-Agent", USER_AGENT).head().build();
            try (Response opened = placeClient.newCall(ping).execute()) {
                NetHealthChecker.markOnlineSuccess();
            } catch (Exception notReachable) {
                synchronized (openedAtMs) {
                    openedAtMs.remove(url);
                }
            }
        });
    }

    /** Máy chủ hiểu câu hỏi nhưng không có đường nối hai điểm. */
    private static final class NoRouteException extends Exception {
        private static final long serialVersionUID = 1L;

        NoRouteException() {
            super("Không có đường ô tô nối hai điểm này");
        }
    }

    /** Một lần tìm đường. Người lái đổi ý thì bỏ ngang được, kể cả khi đang chờ máy chủ. */
    private final class Search {
        final RouteQuery q;
        private final RouteListener listener;
        private final SearchRace<RouteData> race;
        private final Set<Call> calls = new HashSet<>();
        private boolean closed;
        private volatile boolean serverAnswered;
        private volatile Exception onlineError;
        private volatile Exception offlineError;

        // Phần dưới do khóa của chính đối tượng này bảo vệ.
        private List<RouteData> picks = Collections.emptyList();
        private final Set<double[]> namesLookedUp = Collections.newSetFromMap(new IdentityHashMap<>());
        private boolean namesRunning;
        private boolean complete;
        private boolean wanted = true;

        Search(RouteQuery q, RouteListener listener) {
            this.q = q;
            this.listener = listener;
            this.race = new SearchRace<>(FETCH_POOL, q.reroute ? REROUTE_GRACE_MS : FIRST_ANSWER_GRACE_MS);
        }

        void run() throws Exception {
            lastRouteNotice = "";
            final OfflineRouterEngine engine = offlineRouterEngine;
            boolean onDevice = engine != null && engine.isReady();
            boolean connected = NetHealthChecker.isTransportConnected(appContext);
            if (connected) addServers();
            if (onDevice) {
                SearchRace.Source<RouteData> source = out -> {
                    try {
                        engine.findRoutes(q, out);
                    } catch (Exception e) {
                        offlineError = e;
                        throw e;
                    }
                };
                if (connected && isNetworkAvailable()) {
                    long afterMs = q.reroute ? REROUTE_OFFLINE_AFTER_MS : OFFLINE_AFTER_MS;
                    race.backup(asksGoogle() ? SECOND_CHOICE_AFTER_MS + afterMs : afterMs, source);
                } else {
                    race.primary(source);
                }
            }
            List<RouteData> found;
            try {
                found = race.run(this::onFound);
            } finally {
                close();
            }
            if (found.isEmpty()) {
                if (isAbandoned()) return;
                throw new Exception(explainFailure(connected, onDevice));
            }
        }

        private boolean asksGoogle() {
            return q.options.preferGoogleApi && q.options.hasGoogleKey();
        }

        /** Chọn máy chủ theo kiểu đường người lái muốn. */
        private void addServers() {
            final int pref = q.options.preference;
            final boolean avoidTolls = q.options.avoidTolls || pref == MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY;
            SearchRace.Source<RouteData> valhalla =
                    online("Valhalla", () -> fetchValhallaRoutes(this, valhallaModeFor(pref), avoidTolls));
            SearchRace.Source<RouteData> osrm = online("OSRM", () -> fetchOsrmRoutes(this));
            if (asksGoogle()) {
                race.primary(online("Google", () -> fetchGoogleRoutes(this)));
                race.backup(SECOND_CHOICE_AFTER_MS, valhalla);
                if (!avoidTolls) race.backup(SECOND_CHOICE_AFTER_MS, osrm);
                return;
            }
            race.primary(valhalla);
            if (avoidTolls) {
                // OSRM không biết tránh cao tốc và trạm thu phí, chỉ hỏi khi không còn cách nào khác.
                race.backup(SECOND_CHOICE_AFTER_MS, osrm);
            } else {
                race.primary(osrm);
            }
            if (q.wantsOneRoute() || pref == MapDisplaySettings.ROUTE_PREF_EXPRESSWAY) return;
            if (pref == MapDisplaySettings.ROUTE_PREF_SHORTEST) {
                race.extra(found -> serverAnswered && countDistinct(found) < 3, online("Valhalla tránh cao tốc",
                        () -> fetchValhallaRoutes(this, VALHALLA_MODE_AVOID_EXPRESSWAY, avoidTolls)));
            } else if (pref == MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY) {
                race.extra(found -> serverAnswered && countDistinct(found) < 2, online("Valhalla ngắn nhất",
                        () -> fetchValhallaRoutes(this, VALHALLA_MODE_SHORTEST, true)));
            } else {
                race.extra(found -> serverAnswered && allUseExpressway(found), online("Valhalla tránh cao tốc",
                        () -> fetchValhallaRoutes(this, VALHALLA_MODE_AVOID_EXPRESSWAY, avoidTolls)));
                race.extra(found -> serverAnswered && countDistinct(found) < 3, online("Valhalla ngắn nhất",
                        () -> fetchValhallaRoutes(this, VALHALLA_MODE_SHORTEST, avoidTolls)));
            }
        }

        private SearchRace.Source<RouteData> online(String name, Callable<List<RouteData>> fetch) {
            return out -> {
                long start = System.nanoTime();
                try {
                    List<RouteData> routes = fetch.call();
                    out.add(routes);
                    NetTrace.add("Tìm đường qua " + name + ": " + routes.size() + " đường, " + msSince(start) + " ms");
                } catch (Exception e) {
                    if (onlineError == null || onlineError instanceof NoRouteException) onlineError = e;
                    if (out.isWanted()) {
                        NetTrace.add("Tìm đường qua " + name + ": hỏng sau " + msSince(start) + " ms, " + e);
                    }
                    throw e;
                }
            };
        }

        /** @return nội dung trả lời, null nếu máy chủ từ chối câu hỏi (HTTP 400: không có đường, sai hướng xe...) */
        String fetch(Request request) throws Exception {
            Call call = (q.reroute ? rerouteClient : routeClient).newCall(request);
            synchronized (calls) {
                if (closed) throw new InterruptedIOException("Đã bỏ lần tìm này");
                calls.add(call);
            }
            try (Response resp = call.execute()) {
                String body = resp.body() != null ? resp.body().string() : "";
                NetHealthChecker.markOnlineSuccess();
                if (!resp.isSuccessful() && resp.code() != 400) {
                    throw new Exception("Máy chủ tìm đường đang bận (HTTP " + resp.code() + ")");
                }
                serverAnswered = true;
                return resp.isSuccessful() ? body : null;
            } catch (IOException e) {
                if (!call.isCanceled()) NetHealthChecker.markOnlineFailure(e);
                throw e;
            } finally {
                synchronized (calls) {
                    calls.remove(call);
                }
            }
        }

        /** Có nơi đã trả lời, nên không có đường là do hai điểm này chứ không phải do mạng. */
        boolean gotAnswer() {
            return serverAnswered || offlineError != null;
        }

        void abandon() {
            synchronized (this) {
                wanted = false;
            }
            close();
        }

        private synchronized boolean isAbandoned() {
            return !wanted;
        }

        private void close() {
            race.cancel();
            List<Call> pending;
            synchronized (calls) {
                closed = true;
                pending = new ArrayList<>(calls);
            }
            for (Call call : pending) call.cancel();
            OfflineRouterEngine engine = offlineRouterEngine;
            if (engine != null) engine.stopUnwantedRun();
        }

        private synchronized boolean onFound(List<RouteData> found, boolean finished) {
            if (!wanted) return false;
            // Mạng đã trả lời thì dừng luôn lượt tính bằng dữ liệu trong máy, trả CPU cho giao diện.
            OfflineRouterEngine engine = offlineRouterEngine;
            if (engine != null) engine.stopUnwantedRun();
            picks = extendPicks(picks, found, q.options, q.reroute);
            complete = finished || q.reroute;
            // Tính sẵn số liệu hình học ở đây để luồng giao diện khỏi phải tính.
            for (RouteData route : picks) route.geometry();
            deliver();
            if (wanted && !namesRunning) {
                namesRunning = true;
                CarThreads.start("street-names", CarThreads.CAN_WAIT, this::lookUpStreetNames);
            }
            return wanted && !q.reroute;
        }

        private void deliver() {
            if (!wanted || picks.isEmpty()) return;
            if (!listener.onRoutes(assignStrategyTags(picks, q.options), complete)) wanted = false;
        }

        /** Điền tên cho những đoạn máy chủ không ghi tên. Làm sau khi đã báo đường, vì phải đọc bản đồ trên thẻ nhớ. */
        private void lookUpStreetNames() {
            while (true) {
                RouteData route = null;
                synchronized (this) {
                    for (RouteData pick : picks) {
                        if (wanted && namesLookedUp.add(pick.polyLats)) {
                            route = pick;
                            break;
                        }
                    }
                    if (route == null) {
                        namesRunning = false;
                        return;
                    }
                }
                RouteData named;
                try {
                    named = fillStreetNames(route);
                } catch (Throwable mapUnreadable) {
                    continue; // thiếu tên thì vẫn dẫn đường được
                }
                if (named == route) continue;
                synchronized (this) {
                    List<RouteData> next = new ArrayList<>(picks);
                    for (int i = 0; i < next.size(); i++) {
                        if (next.get(i).isSameRouteAs(named)) next.set(i, named);
                    }
                    picks = next;
                    deliver();
                }
            }
        }

        /** Nói rõ vì sao không có đường, để người lái biết phải làm gì tiếp. */
        private String explainFailure(boolean connected, boolean onDevice) {
            String why = offlineError != null && offlineError.getMessage() != null ? offlineError.getMessage() : "";
            if (!connected) {
                return !onDevice ? "Xe chưa có mạng và trong máy chưa có dữ liệu đường (.rd5)"
                        : why.isEmpty() ? "Xe chưa có mạng, dữ liệu trong máy cũng không có đường này" : "Xe chưa có mạng. " + why;
            }
            if (onlineError instanceof NoRouteException) return onlineError.getMessage();
            return "Máy chủ tìm đường chưa trả lời, mạng có thể đang yếu. Bấm tìm lại giúp"
                    + (why.isEmpty() ? "" : ". " + why);
        }
    }

    static long msSince(long startNs) {
        return (System.nanoTime() - startNs) / 1_000_000L;
    }

    private static int valhallaModeFor(int preference) {
        switch (preference) {
            case MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY:
                return VALHALLA_MODE_AVOID_EXPRESSWAY;
            case MapDisplaySettings.ROUTE_PREF_SHORTEST:
                return VALHALLA_MODE_SHORTEST;
            case MapDisplaySettings.ROUTE_PREF_EXPRESSWAY:
                return VALHALLA_MODE_EXPRESSWAY;
            default:
                return VALHALLA_MODE_BALANCED;
        }
    }

    private static boolean allUseExpressway(List<RouteData> routes) {
        for (RouteData route : routes) {
            if (!isExpresswayRoute(route)) return false;
        }
        return true;
    }

    private static int countDistinct(List<RouteData> routes) {
        List<RouteData> distinct = new ArrayList<>();
        for (RouteData route : routes) {
            if (!isDuplicateInList(distinct, route)) distinct.add(route);
        }
        return distinct.size();
    }

    /** Danh sách để hiện cho người lái: đường đã hiện giữ nguyên chỗ, đường tìm được sau chỉ thêm vào cuối. */
    static List<RouteData> extendPicks(
            List<RouteData> shown, List<RouteData> found, RouteOptions options, boolean isReroute) {
        List<RouteData> ranked = rankRoutes(found, options, isReroute);
        if (shown.isEmpty()) return ranked;
        List<RouteData> out = new ArrayList<>(shown);
        for (RouteData route : ranked) {
            if (out.size() >= MAX_ROUTES) break;
            if (!isDuplicateInList(out, route)) out.add(route);
        }
        return out;
    }

    private static boolean isExpresswayText(String upperText) {
        if (upperText == null || upperText.isEmpty()) return false;
        return upperText.contains("CT.")
                || upperText.contains("CT ")
                || upperText.contains("CT0")
                || upperText.contains("CT1")
                || upperText.contains("CT2")
                || upperText.contains("CT3")
                || upperText.contains("CT4")
                || upperText.contains("CT5")
                || upperText.contains("CT6")
                || upperText.contains("CT7")
                || upperText.contains("CT8")
                || upperText.contains("CT9")
                || upperText.contains("DCT")
                || upperText.contains("ĐCT")
                || upperText.contains("CAO TỐC")
                || upperText.contains("CAO TOC")
                || upperText.contains("ĐẠI LỘ")
                || upperText.contains("DAI LO")
                || upperText.contains("VÀNH ĐAI 3")
                || upperText.contains("VANH DAI 3")
                || upperText.contains("PHÁP VÂN")
                || upperText.contains("PHÙ ĐỔNG")
                || upperText.contains("THANH TRÌ")
                || upperText.contains("CỔ LINH")
                || upperText.contains("VÕ NGUYÊN GIÁP")
                || upperText.contains("LÀN KHẨN CẤP")
                || upperText.contains("EXPRESSWAY")
                || upperText.contains("MOTORWAY");
    }

    private static boolean isNationalHighwayText(String upperText) {
        if (upperText == null || upperText.isEmpty()) return false;
        return upperText.contains("QL.")
                || upperText.contains("QL ")
                || upperText.contains("QUỐC LỘ")
                || upperText.contains("QUOC LO")
                || upperText.contains("AH1");
    }

    private static double computeExpresswayMeters(List<RouteStep> steps) {
        if (steps == null) return 0.0;
        double sum = 0.0;
        for (RouteStep st : steps) {
            if (st.distanceMeters <= 0.0) continue;
            String upper = ((st.streetName != null ? st.streetName : "")
                    + " " + (st.instructionVi != null ? st.instructionVi : "")).toUpperCase(Locale.ROOT);
            if (isExpresswayText(upper)) {
                sum += st.distanceMeters;
            }
        }
        return sum;
    }

    static boolean isExpresswayRoute(RouteData rt) {
        if (rt == null) return false;
        if (rt.expresswayMeters() >= 1500.0) {
            return true;
        }
        String sumUpper = rt.roadSummary != null ? rt.roadSummary.toUpperCase(Locale.ROOT) : "";
        if (isExpresswayText(sumUpper)) {
            return true;
        }
        // High-speed continuous corridor (>= 70 km/h average over >= 8 km) reliably indicates expressway offline/online
        if (rt.totalDistanceMeters >= 8000.0 && rt.totalDurationSec > 0.0) {
            double avgMps = rt.totalDistanceMeters / rt.totalDurationSec;
            if (avgMps >= 19.5) {
                return true;
            }
        }
        return false;
    }

    private static final int VALHALLA_MODE_BALANCED = 0;
    private static final int VALHALLA_MODE_AVOID_EXPRESSWAY = 1;
    private static final int VALHALLA_MODE_SHORTEST = 2;
    private static final int VALHALLA_MODE_EXPRESSWAY = 3;

    static List<RouteData> selectCarExpresswayRoutes(List<RouteData> ranked, boolean isReroute) {
        if (ranked == null || ranked.isEmpty()) return Collections.emptyList();
        if (isReroute) {
            return ranked;
        }
        List<RouteData> expressways = new ArrayList<>();
        for (RouteData rt : ranked) {
            if (isExpresswayRoute(rt)) {
                expressways.add(rt);
            }
        }
        return expressways.isEmpty() ? ranked : expressways;
    }

    /**
     * Ranks, deduplicates and diversifies up to {@link #MAX_ROUTES} candidate routes according to {@link RouteOptions}.
     * In default BALANCED mode, guarantees non-expressway/local & shortest alternatives remain visible
     * alongside expressway/fastest options instead of hiding city routes or taking long expressway detours.
     */
    static List<RouteData> rankRoutes(
            List<RouteData> allCandidates, RouteOptions options, boolean isReroute) {
        if (allCandidates == null || allCandidates.isEmpty()) return Collections.emptyList();
        final RouteOptions opts = options != null ? options : RouteOptions.DEFAULT;
        final int pref = opts.preference;

        double minDistMeters = Double.MAX_VALUE;
        double minDurSec = Double.MAX_VALUE;
        for (RouteData rt : allCandidates) {
            if (rt == null) continue;
            if (rt.totalDistanceMeters > 0.0 && rt.totalDistanceMeters < minDistMeters) {
                minDistMeters = rt.totalDistanceMeters;
            }
            if (rt.totalDurationSec > 0.0 && rt.totalDurationSec < minDurSec) {
                minDurSec = rt.totalDurationSec;
            }
        }
        if (minDistMeters == Double.MAX_VALUE) minDistMeters = 0.0;
        if (minDurSec == Double.MAX_VALUE) minDurSec = 0.0;
        final double refMinDist = minDistMeters;
        final double refMinDur = minDurSec;

        List<RouteData> working = new ArrayList<>(allCandidates.size());
        for (RouteData rt : allCandidates) {
            if (rt != null) working.add(rt);
        }
        if (working.isEmpty()) return Collections.emptyList();

        // Chấm điểm theo nấc 8 giây: hai đường gần như bằng nhau thì lấy đường ngắn hơn.
        final Map<RouteData, Long> scores = new IdentityHashMap<>();
        for (RouteData rt : working) {
            scores.put(rt, Math.round(computeRouteScore(rt, refMinDist, refMinDur, pref, opts.avoidTolls) / 8.0));
        }
        Collections.sort(working, (a, b) -> {
            int byScore = scores.get(a).compareTo(scores.get(b));
            return byScore != 0 ? byScore : Double.compare(a.totalDistanceMeters, b.totalDistanceMeters);
        });

        // Filter strictly when user explicitly requested AVOID_EXPRESSWAY or EXPRESSWAY (outside reroute)
        List<RouteData> pool = working;
        if (pref == MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY) {
            List<RouteData> nonExp = new ArrayList<>();
            for (RouteData rt : working) {
                if (!isExpresswayRoute(rt)) nonExp.add(rt);
            }
            if (!nonExp.isEmpty()) pool = nonExp;
        } else if (pref == MapDisplaySettings.ROUTE_PREF_EXPRESSWAY && !isReroute) {
            pool = selectCarExpresswayRoutes(working, false);
        }

        List<RouteData> deduped = new ArrayList<>(MAX_ROUTES);
        for (RouteData rt : pool) {
            if (!isDuplicateInList(deduped, rt)) {
                deduped.add(rt);
                if (deduped.size() >= MAX_ROUTES) break;
            }
        }

        // In BALANCED/FASTEST mode, guarantee at least 1 distinct local/avoid-expressway or shortest option
        // survives inside the top 4 if present in working candidates.
        if (!isReroute && (pref == MapDisplaySettings.ROUTE_PREF_BALANCED
                || pref == MapDisplaySettings.ROUTE_PREF_FASTEST)) {
            boolean hasNonExp = false;
            for (RouteData rt : deduped) {
                if (!isExpresswayRoute(rt)) {
                    hasNonExp = true;
                    break;
                }
            }
            if (!hasNonExp) {
                for (RouteData cand : working) {
                    if (!isExpresswayRoute(cand) && !isDuplicateInList(deduped, cand)) {
                        if (deduped.size() >= MAX_ROUTES) {
                            deduped.set(deduped.size() - 1, cand);
                        } else {
                            deduped.add(cand);
                        }
                        break;
                    }
                }
            }
            RouteData shortestCand = null;
            for (RouteData cand : working) {
                if (cand.totalDistanceMeters > 0.0
                        && (shortestCand == null || cand.totalDistanceMeters < shortestCand.totalDistanceMeters)) {
                    shortestCand = cand;
                }
            }
            if (shortestCand != null && !isDuplicateInList(deduped, shortestCand)) {
                if (deduped.size() < MAX_ROUTES) {
                    deduped.add(shortestCand);
                } else {
                    deduped.set(deduped.size() - 1, shortestCand);
                }
            }
        }

        return deduped;
    }

    static List<RouteData> assignStrategyTags(List<RouteData> routes, RouteOptions opts) {
        if (routes == null || routes.isEmpty()) return Collections.emptyList();
        double minDur = Double.MAX_VALUE;
        double minDist = Double.MAX_VALUE;
        boolean anyExp = false;
        for (RouteData rt : routes) {
            if (rt.totalDurationSec > 0.0 && rt.totalDurationSec < minDur) minDur = rt.totalDurationSec;
            if (rt.totalDistanceMeters > 0.0 && rt.totalDistanceMeters < minDist) minDist = rt.totalDistanceMeters;
            if (isExpresswayRoute(rt)) anyExp = true;
        }

        // Đường tìm được sau nằm cuối danh sách nhưng vẫn có thể là đường nhanh nhất.
        boolean firstIsFastest = Math.abs(routes.get(0).totalDurationSec - minDur) <= 60.0;
        List<RouteData> tagged = new ArrayList<>(routes.size());
        for (int i = 0; i < routes.size(); i++) {
            RouteData rt = routes.get(i);
            boolean exp = rt.hasExpressway || isExpresswayRoute(rt);
            boolean isFastest = Math.abs(rt.totalDurationSec - minDur) <= 30.0;
            boolean isShortest = Math.abs(rt.totalDistanceMeters - minDist) <= 150.0;
            String tag = rt.strategyTag != null ? rt.strategyTag.trim() : "";

            if (opts.preference == MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY) {
                if (tag.isEmpty()) {
                    tag = !exp ? (isShortest ? "Tránh CT • Ngắn nhất" : "Tránh cao tốc") : "Có cao tốc";
                }
            } else if (opts.preference == MapDisplaySettings.ROUTE_PREF_SHORTEST) {
                if (isShortest) tag = "Ngắn nhất";
                else if (tag.isEmpty()) tag = !exp ? "Đường nội đô" : "Cao tốc";
            } else {
                if (i == 0 && isFastest && isShortest) {
                    tag = "Tối ưu nhất";
                } else if (isFastest && (i == 0 || !firstIsFastest)) {
                    tag = "Nhanh nhất";
                } else if (isShortest && rt.totalDistanceMeters + 250.0 < routes.get(0).totalDistanceMeters) {
                    tag = "Ngắn nhất";
                } else if (!exp && anyExp) {
                    tag = "Tránh cao tốc";
                } else if (exp && !tag.equals("Cao tốc") && !tag.equals("Nhanh nhất")) {
                    tag = "Cao tốc";
                } else if (tag.isEmpty()) {
                    tag = isFastest ? "Nhanh nhất" : (isShortest ? "Ngắn nhất" : "Thay thế");
                }
            }
            tagged.add(rt.withTags(tag, exp, rt.hasToll, rt.providerTag));
        }
        return tagged;
    }

    static double computeRouteScore(
            RouteData rt, double minDistMeters, double minDurSec, int preference, boolean avoidTolls) {
        double dur = rt.totalDurationSec > 0.0
                ? rt.totalDurationSec
                : estimateGoogleDriveSeconds(rt.steps, rt.totalDistanceMeters / 11.5);
        double dist = Math.max(0.0, rt.totalDistanceMeters);
        boolean exp = rt.hasExpressway || isExpresswayRoute(rt);
        double tollPenalty = (avoidTolls && rt.hasToll) ? 2400.0 : 0.0;

        switch (preference) {
            case MapDisplaySettings.ROUTE_PREF_SHORTEST:
                return dist + dur * 0.25 + tollPenalty;
            case MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY: {
                double expPen = exp ? (3600.0 + rt.expresswayMeters() * 0.5) : 0.0;
                double tollPen = rt.hasToll ? 1800.0 : 0.0;
                return dur + expPen + tollPen;
            }
            case MapDisplaySettings.ROUTE_PREF_EXPRESSWAY: {
                double expBonus = exp
                        ? Math.min(480.0, Math.max(120.0, rt.expresswayMeters() / 50.0))
                        : 0.0;
                double detourPen = Math.max(0.0, dist - minDistMeters) / 22.0;
                return dur + detourPen + tollPenalty - expBonus;
            }
            case MapDisplaySettings.ROUTE_PREF_FASTEST:
                return dur + tollPenalty + Math.max(0.0, dist - minDistMeters * 1.45) / 18.0;
            default: {
                // ROUTE_PREF_BALANCED: fair travel-time ranking with penalty for long detours, zero expressway bias
                double reasonableDistCap = minDistMeters * 1.25;
                double detourPenalty = Math.max(0.0, dist - reasonableDistCap) / 14.0;
                return dur + detourPenalty + tollPenalty;
            }
        }
    }

    private static double estimateGoogleDriveSeconds(List<RouteStep> steps, double fallbackDurSec) {
        if (steps == null || steps.isEmpty()) return fallbackDurSec;
        double estSec = 0.0;
        for (RouteStep st : steps) {
            double d = st.distanceMeters;
            if (d <= 0.0) continue;
            String upper = ((st.streetName != null ? st.streetName : "")
                    + " " + (st.instructionVi != null ? st.instructionVi : "")).toUpperCase(Locale.ROOT);
            if (isExpresswayText(upper)) {
                estSec += d / 23.5; // ~85 km/h cao tốc
            } else if (isNationalHighwayText(upper)) {
                estSec += d / 15.0; // ~54 km/h quốc lộ
            } else {
                estSec += d / 10.8; // ~39 km/h nội đô / đường tỉnh
            }
            estSec += 8.0;
        }
        return estSec > 0.0 ? estSec : fallbackDurSec;
    }

    /** Hai đường thực ra là một: dài gần bằng nhau và suốt dọc đường không lúc nào cách nhau quá xa. */
    public static boolean isSameCorridorRoute(RouteData a, RouteData b) {
        double shorter = Math.min(a.totalDistanceMeters, b.totalDistanceMeters);
        if (Math.abs(a.totalDistanceMeters - b.totalDistanceMeters) >= Math.max(220.0, shorter * 0.005)) {
            return false;
        }
        RouteGeometry ga = a.geometry();
        RouteGeometry gb = b.geometry();
        if (ga.size < 3 || gb.size < 3) {
            return Math.abs(a.totalDurationSec - b.totalDurationSec) < 30.0;
        }
        final int samples = 8;
        int next = 1;
        for (int i = 0; i < ga.size && next < samples; i++) {
            if (ga.remainingM[i] > ga.remainingM[0] * (samples - next) / samples) continue;
            if (gb.distanceMetersTo(a.polyLats[i], a.polyLons[i]) >= 160.0) return false;
            next++;
        }
        return true;
    }

    private List<RouteData> fetchOsrmRoutes(Search search) throws Exception {
        RouteQuery q = search.q;
        StringBuilder url = new StringBuilder(OSRM_URL).append("/route/v1/driving/");
        appendLonLat(url, q.originLat, q.originLon);
        if (q.hasVia) appendLonLat(url.append(';'), q.viaLat, q.viaLon);
        else if (q.hasThrough()) appendLonLat(url.append(';'), q.throughLat, q.throughLon);
        appendLonLat(url.append(';'), q.destLat, q.destLon);
        url.append("?overview=full&geometries=polyline6&steps=true&alternatives=")
                .append(q.hasThrough() ? "false" : "3").append("&continue_straight=false");
        String reply = null;
        if (hasBearing(q)) {
            reply = search.fetch(jsonGet(url + "&bearings=" + wholeBearing(q.originBearing) + ",55;"
                    + (q.hasVia || q.hasThrough() ? ";" : "")));
        }
        if (reply == null) reply = search.fetch(jsonGet(url.toString()));
        if (reply == null) throw new NoRouteException();
        List<RouteData> routes = parseOsrmRoutes(reply, q);
        if (routes.isEmpty()) throw new NoRouteException();
        return routes;
    }

    private static void appendLonLat(StringBuilder url, double lat, double lon) {
        url.append(String.format(Locale.US, "%.6f,%.6f", lon, lat));
    }

    private static boolean hasBearing(RouteQuery q) {
        return !Double.isNaN(q.originBearing) && q.originBearing >= 0.0;
    }

    private static int wholeBearing(double degrees) {
        return ((int) Math.round(degrees) % 360 + 360) % 360;
    }

    private static Request jsonGet(String url) {
        return new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build();
    }

    /**
     * OSRM liệt kê mọi ngã rẽ dọc đường, chiếm phần lớn câu trả lời mà app không dùng tới. Bỏ đi trước khi phân tích,
     * vì trên đầu xe đọc cả đống đó mất thêm gần một giây.
     */
    static String emptyArrays(String json, String key) {
        String opening = "\"" + key + "\":[";
        int at = json.indexOf(opening);
        if (at < 0) return json;
        StringBuilder out = new StringBuilder(json.length() / 2);
        int copied = 0;
        while (at >= 0) {
            int i = at + opening.length();
            out.append(json, copied, i);
            int depth = 1;
            boolean inText = false;
            for (; i < json.length() && depth > 0; i++) {
                char c = json.charAt(i);
                if (inText) {
                    if (c == '\\') i++;
                    else if (c == '"') inText = false;
                } else if (c == '"') {
                    inText = true;
                } else if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth--;
                }
            }
            copied = i - 1; // giữ lại dấu ] đóng
            at = json.indexOf(opening, i);
        }
        return out.append(json, copied, json.length()).toString();
    }

    static List<RouteData> parseOsrmRoutes(String json, RouteQuery q) throws Exception {
        List<RouteData> result = new ArrayList<>();
        JSONArray routes = new JSONObject(emptyArrays(json, "intersections")).optJSONArray("routes");
        int count = routes != null ? Math.min(3, routes.length()) : 0;
        for (int rIdx = 0; rIdx < count; rIdx++) {
            JSONObject rt = routes.getJSONObject(rIdx);
            double[][] line = decodePolyline(rt.getString("geometry"), 1e6);
            double[] polyLats = line[0];
            double[] polyLons = line[1];
            if (polyLats.length < 2) continue;

            List<RouteStep> steps = new ArrayList<>();
            int lastStepPolyIdx = 0;
            StringBuilder summary = new StringBuilder();
            JSONArray legs = rt.optJSONArray("legs");
            int legCount = legs != null ? legs.length() : 0;
            for (int lIdx = 0; lIdx < legCount; lIdx++) {
                JSONObject leg = legs.optJSONObject(lIdx);
                if (leg == null) continue;
                String legSum = optStr(leg, "summary", "").trim();
                if (!legSum.isEmpty()) {
                    if (summary.length() > 0) summary.append(" → ");
                    summary.append(legSum);
                }
                JSONArray stepArr = leg.optJSONArray("steps");
                if (stepArr == null) continue;
                boolean lastLeg = lIdx == legCount - 1;
                for (int i = 0; i < stepArr.length(); i++) {
                    JSONObject st = stepArr.optJSONObject(i);
                    if (st == null) continue;
                    String street = optStr(st, "name", "");
                    if (street.isEmpty()) street = optStr(st, "ref", "");
                    double dist = st.optDouble("distance", 0.0);
                    JSONObject man = st.optJSONObject("maneuver");
                    String mType = optStr(man, "type", "continue");
                    String mMod = optStr(man, "modifier", "");
                    JSONArray loc = man != null ? man.optJSONArray("location") : null;
                    double sLat = loc != null ? loc.optDouble(1, q.originLat) : q.originLat;
                    double sLon = loc != null ? loc.optDouble(0, q.originLon) : q.originLon;
                    if (q.hasThrough() && (("arrive".equals(mType) && !lastLeg)
                            || ("depart".equals(mType) && lIdx > 0))) {
                        continue;
                    }
                    int ptIdx = findNearestVertexMonotonic(polyLats, polyLons, sLat, sLon, lastStepPolyIdx);
                    lastStepPolyIdx = Math.max(lastStepPolyIdx, ptIdx);
                    if ("arrive".equals(mType) && q.hasVia && !lastLeg) {
                        steps.add(viaStep(q, street, dist, sLat, sLon, ptIdx));
                    } else {
                        String correctedMod = alignModifierWithGeometry(mType, mMod, polyLats, polyLons, ptIdx);
                        String instr = translateInstruction(mType, correctedMod, street, q.destName);
                        steps.add(new RouteStep(instr, street, dist, sLat, sLon, mType, correctedMod, ptIdx));
                    }
                }
            }
            RouteData route = q.toRoute(summary.toString(), rt.optDouble("distance", 0.0), rt.optDouble("duration", 0.0),
                    polyLats, polyLons, cleanSteps(steps, polyLats, polyLons));
            result.add(route.withTags("", isExpresswayRoute(route), false, "OSRM"));
        }
        return result;
    }

    private static RouteStep viaStep(RouteQuery q, String street, double dist, double lat, double lon, int polyIdx) {
        return new RouteStep("Đi qua: " + (q.viaName.isEmpty() ? "Điểm đi qua" : q.viaName),
                street, dist, lat, lon, "continue", "", polyIdx);
    }

    private List<RouteData> fetchGoogleRoutes(Search search) throws Exception {
        RouteQuery q = search.q;
        boolean avoidExpressway = q.options.preference == MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY;
        boolean avoidTolls = q.options.avoidTolls || avoidExpressway;
        boolean plainTrip = !q.hasVia && !q.wantsOneRoute();
        List<RouteData> out = new ArrayList<>(askGoogle(search, avoidExpressway, avoidTolls, plainTrip));

        // Google chỉ đưa toàn đường cao tốc thì hỏi thêm một đường không cao tốc để có cái so sánh.
        if (plainTrip && q.options.preference == MapDisplaySettings.ROUTE_PREF_BALANCED && allUseExpressway(out)) {
            try {
                out.addAll(askGoogle(search, true, avoidTolls, false));
            } catch (Exception keepWhatWeHave) {
                // đã có đường để đi rồi
            }
        }
        return out;
    }

    private List<RouteData> askGoogle(
            Search search, boolean avoidHighways, boolean avoidTolls, boolean alternatives) throws Exception {
        RouteQuery q = search.q;
        JSONObject origin = googlePoint(q.originLat, q.originLon);
        JSONObject payload = new JSONObject()
                .put("origin", origin)
                .put("destination", googlePoint(q.destLat, q.destLon))
                .put("travelMode", "DRIVE")
                .put("routingPreference", q.reroute ? "TRAFFIC_UNAWARE" : "TRAFFIC_AWARE")
                .put("computeAlternativeRoutes", alternatives)
                .put("languageCode", "vi")
                .put("units", "METRIC")
                .put("polylineQuality", "HIGH_QUALITY")
                .put("polylineEncoding", "ENCODED_POLYLINE");
        if (q.hasVia) {
            payload.put("intermediates", new JSONArray().put(googlePoint(q.viaLat, q.viaLon)));
        } else if (q.hasThrough()) {
            payload.put("intermediates", new JSONArray().put(googlePoint(q.throughLat, q.throughLon).put("via", true)));
        }
        if (avoidHighways || avoidTolls) {
            JSONObject modifiers = new JSONObject();
            if (avoidHighways) modifiers.put("avoidHighways", true);
            if (avoidTolls) modifiers.put("avoidTolls", true);
            payload.put("routeModifiers", modifiers);
        }

        try {
            String reply = null;
            if (hasBearing(q)) {
                origin.getJSONObject("location").put("heading", wholeBearing(q.originBearing));
                reply = search.fetch(googleRequest(q.options.googleApiKey, payload));
                origin.getJSONObject("location").remove("heading");
            }
            if (reply == null) reply = search.fetch(googleRequest(q.options.googleApiKey, payload));
            if (reply == null) throw new NoRouteException();
            List<RouteData> routes = parseGoogleRoutes(new JSONObject(reply), q, avoidHighways);
            if (routes.isEmpty()) throw new NoRouteException();
            return routes;
        } catch (Exception e) {
            lastRouteNotice = "Google Routes API không dùng được, đã chuyển sang máy chủ dự phòng";
            throw e;
        }
    }

    private static JSONObject googlePoint(double lat, double lon) throws Exception {
        return new JSONObject().put("location", new JSONObject()
                .put("latLng", new JSONObject().put("latitude", lat).put("longitude", lon)));
    }

    private static Request googleRequest(String apiKey, JSONObject payload) {
        return new Request.Builder()
                .url("https://routes.googleapis.com/directions/v2:computeRoutes")
                .header("X-Goog-Api-Key", apiKey)
                .header("X-Goog-FieldMask", "routes.duration,routes.distanceMeters,routes.description,routes.routeLabels,"
                        + "routes.travelAdvisory.tollInfo,routes.polyline.encodedPolyline,"
                        + "routes.legs.steps.distanceMeters,routes.legs.steps.navigationInstruction,"
                        + "routes.legs.steps.startLocation,routes.legs.steps.endLocation")
                .post(RequestBody.create(MediaType.parse("application/json; charset=utf-8"), payload.toString()))
                .build();
    }

    static List<RouteData> parseGoogleRoutes(JSONObject root, RouteQuery q, boolean requestedAvoidHighways) {
        List<RouteData> out = new ArrayList<>();
        JSONArray routes = root.optJSONArray("routes");
        if (routes == null || routes.length() == 0) return out;

        for (int rIdx = 0; rIdx < routes.length(); rIdx++) {
            JSONObject rt = routes.optJSONObject(rIdx);
            if (rt == null) continue;
            JSONObject polyObj = rt.optJSONObject("polyline");
            String encoded = polyObj != null ? optStr(polyObj, "encodedPolyline", "") : "";
            double[][] line = decodePolyline(encoded, 1e5);
            double[] polyLats = line[0];
            double[] polyLons = line[1];
            if (polyLats.length < 2) continue;

            double totalDist = rt.optDouble("distanceMeters", 0.0);
            if (totalDist <= 0.0) {
                totalDist = polylineDistanceBetweenVertices(polyLats, polyLons, 0, polyLats.length - 1);
            }
            double totalDur = parseGoogleDurationSeconds(optStr(rt, "duration", "0s"));
            if (totalDur <= 0.0) totalDur = totalDist / 11.5;

            boolean hasToll = false;
            JSONObject adv = rt.optJSONObject("travelAdvisory");
            if (adv != null) {
                JSONObject tollInfo = adv.optJSONObject("tollInfo");
                if (tollInfo != null) {
                    JSONArray prices = tollInfo.optJSONArray("estimatedPrice");
                    hasToll = (prices != null && prices.length() > 0) || tollInfo.length() > 0;
                }
            }

            List<RouteStep> steps = new ArrayList<>();
            int lastPolyIdx = 0;
            JSONArray legs = rt.optJSONArray("legs");
            if (legs != null) {
                for (int lIdx = 0; lIdx < legs.length(); lIdx++) {
                    JSONObject leg = legs.optJSONObject(lIdx);
                    if (leg == null) continue;
                    JSONArray stepArr = leg.optJSONArray("steps");
                    if (stepArr == null) continue;
                    for (int sIdx = 0; sIdx < stepArr.length(); sIdx++) {
                        JSONObject st = stepArr.optJSONObject(sIdx);
                        if (st == null) continue;
                        double distM = st.optDouble("distanceMeters", 0.0);
                        double sLat = q.originLat;
                        double sLon = q.originLon;
                        JSONObject startLoc = st.optJSONObject("startLocation");
                        if (startLoc != null) {
                            JSONObject ll = startLoc.optJSONObject("latLng");
                            if (ll != null) {
                                sLat = ll.optDouble("latitude", q.originLat);
                                sLon = ll.optDouble("longitude", q.originLon);
                            }
                        }
                        int ptIdx = findNearestVertexMonotonic(polyLats, polyLons, sLat, sLon, lastPolyIdx);
                        if (ptIdx > lastPolyIdx) lastPolyIdx = ptIdx;

                        JSONObject navInstr = st.optJSONObject("navigationInstruction");
                        String gMan = navInstr != null ? optStr(navInstr, "maneuver", "") : "";
                        String gText = navInstr != null ? optStr(navInstr, "instructions", "") : "";
                        String cleanText = gText.replace('\n', ' ').replaceAll("\\s+", " ").trim();
                        String[] tm = mapGoogleManeuver(gMan);
                        String mType = (lIdx == 0 && sIdx == 0 && "continue".equals(tm[0])) ? "depart" : tm[0];
                        String mMod = alignModifierWithGeometry(mType, tm[1], polyLats, polyLons, ptIdx);
                        String street = extractStreetFromInstruction(cleanText);
                        if (cleanText.isEmpty()) {
                            cleanText = translateInstruction(mType, mMod, street, q.destName);
                        }
                        steps.add(new RouteStep(cleanText, street, distM, sLat, sLon, mType, mMod, ptIdx));
                    }
                    if (q.hasVia && lIdx < legs.length() - 1) {
                        steps.add(viaStep(q, "", 0.0, q.viaLat, q.viaLon, lastPolyIdx));
                    }
                }
            }
            if (steps.isEmpty()) {
                steps.add(new RouteStep("Xuất phát", "", totalDist, polyLats[0], polyLons[0], "depart", "", 0));
            }
            int endIdx = polyLats.length - 1;
            if (!"arrive".equalsIgnoreCase(steps.get(steps.size() - 1).maneuverType)) {
                steps.add(new RouteStep(translateInstruction("arrive", "", "", q.destName),
                        "", 0.0, polyLats[endIdx], polyLons[endIdx], "arrive", "", endIdx));
            }

            steps = cleanSteps(steps, polyLats, polyLons);
            String desc = optStr(rt, "description", "").trim();
            if (desc.isEmpty()) desc = summarizeMajorCorridorStreets(steps);

            String labelStrategy = "";
            JSONArray labels = rt.optJSONArray("routeLabels");
            if (labels != null) {
                for (int i = 0; i < labels.length(); i++) {
                    String lbl = labels.optString(i, "");
                    if ("FUEL_EFFICIENT".equals(lbl)) labelStrategy = "Tiết kiệm";
                    else if ("SHORTER_DISTANCE".equals(lbl)) labelStrategy = "Ngắn nhất";
                    else if ("DEFAULT_ROUTE".equals(lbl) && labelStrategy.isEmpty()) {
                        labelStrategy = requestedAvoidHighways ? "Tránh cao tốc" : "Nhanh nhất";
                    }
                }
            }
            if (requestedAvoidHighways && labelStrategy.isEmpty()) {
                labelStrategy = "Tránh cao tốc";
            }

            RouteData built = q.toRoute(desc, totalDist, totalDur, polyLats, polyLons, steps);
            out.add(built.withTags(labelStrategy, isExpresswayRoute(built), hasToll, "Google"));
        }
        return out;
    }

    static double parseGoogleDurationSeconds(String dur) {
        if (dur == null) return 0.0;
        String s = dur.trim();
        if (s.endsWith("s") || s.endsWith("S")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        try {
            return Math.max(0.0, Double.parseDouble(s));
        } catch (Exception ignored) {
            return 0.0;
        }
    }

    private static String[] mapGoogleManeuver(String gMan) {
        if (gMan == null) return new String[]{"continue", ""};
        switch (gMan) {
            case "TURN_LEFT":
                return new String[]{"turn", "left"};
            case "TURN_SLIGHT_LEFT":
                return new String[]{"turn", "slight left"};
            case "TURN_SHARP_LEFT":
                return new String[]{"turn", "sharp left"};
            case "TURN_RIGHT":
                return new String[]{"turn", "right"};
            case "TURN_SLIGHT_RIGHT":
                return new String[]{"turn", "slight right"};
            case "TURN_SHARP_RIGHT":
                return new String[]{"turn", "sharp right"};
            case "UTURN_LEFT":
            case "UTURN_RIGHT":
                return new String[]{"turn", "uturn"};
            case "ROUNDABOUT_LEFT":
            case "ROUNDABOUT_RIGHT":
                return new String[]{"roundabout", ""};
            case "RAMP_LEFT":
                return new String[]{"off ramp", "left"};
            case "RAMP_RIGHT":
                return new String[]{"off ramp", "right"};
            case "FORK_LEFT":
                return new String[]{"fork", "slight left"};
            case "FORK_RIGHT":
                return new String[]{"fork", "slight right"};
            case "MERGE":
                return new String[]{"merge", ""};
            case "DEPART":
                return new String[]{"depart", ""};
            default:
                return new String[]{"continue", ""};
        }
    }

    private static String extractStreetFromInstruction(String instr) {
        if (instr == null || instr.isEmpty()) return "";
        String[] markers = new String[]{" vào ", " theo ", " lên ", " qua "};
        String low = instr.toLowerCase(Locale.ROOT);
        int bestPos = -1;
        int markerLen = 0;
        for (String m : markers) {
            int idx = low.indexOf(m);
            if (idx >= 0 && (bestPos < 0 || idx < bestPos)) {
                bestPos = idx;
                markerLen = m.length();
            }
        }
        if (bestPos < 0) return "";
        String tail = instr.substring(bestPos + markerLen).trim();
        int cut = tail.length();
        String[] stopTokens = new String[]{"Đi qua", "Điểm đến", " để ", " về hướng ", ",", "."};
        for (String st : stopTokens) {
            int p = tail.indexOf(st);
            if (p > 2 && p < cut) cut = p;
        }
        String cand = tail.substring(0, cut).trim();
        return cand.length() > 48 ? cand.substring(0, 48).trim() : cand;
    }

    private List<RouteData> fetchValhallaRoutes(Search search, int valhallaMode, boolean avoidTolls) throws Exception {
        RouteQuery q = search.q;
        JSONObject origin = new JSONObject().put("lat", q.originLat).put("lon", q.originLon);
        if (hasBearing(q)) {
            origin.put("heading", wholeBearing(q.originBearing)).put("heading_tolerance", 55);
        }
        JSONArray locs = new JSONArray().put(origin);
        if (q.hasVia) {
            locs.put(new JSONObject().put("lat", q.viaLat).put("lon", q.viaLon));
        } else if (q.hasThrough()) {
            locs.put(new JSONObject().put("lat", q.throughLat).put("lon", q.throughLon).put("type", "through"));
        }
        locs.put(new JSONObject().put("lat", q.destLat).put("lon", q.destLon));

        JSONObject autoOpts = new JSONObject().put("use_tracks", 0.0);
        String defaultTag = "";
        if (valhallaMode == VALHALLA_MODE_AVOID_EXPRESSWAY) {
            autoOpts.put("use_highways", 0.0)
                    .put("use_tolls", 0.0)
                    .put("alley_factor", 2.5)
                    .put("maneuver_penalty", 3.0);
            defaultTag = "Tránh cao tốc";
        } else if (valhallaMode == VALHALLA_MODE_SHORTEST) {
            autoOpts.put("shortest", true)
                    .put("use_highways", 0.35)
                    .put("use_tolls", avoidTolls ? 0.0 : 0.5)
                    .put("alley_factor", 2.0)
                    .put("maneuver_penalty", 2.0);
            defaultTag = "Ngắn nhất";
        } else if (valhallaMode == VALHALLA_MODE_EXPRESSWAY) {
            autoOpts.put("use_highways", 0.95)
                    .put("use_tolls", avoidTolls ? 0.0 : 0.9)
                    .put("alley_factor", 8.0)
                    .put("maneuver_penalty", 12.0);
            defaultTag = "Cao tốc";
        } else {
            // VALHALLA_MODE_BALANCED: Google-like balance without forcing expressway detours
            autoOpts.put("use_highways", 0.55)
                    .put("use_tolls", avoidTolls ? 0.0 : 0.75)
                    .put("alley_factor", 4.0)
                    .put("maneuver_penalty", 5.0);
        }

        JSONObject payload = new JSONObject()
                .put("locations", locs)
                .put("costing", "auto")
                .put("costing_options", new JSONObject().put("auto", autoOpts))
                .put("directions_options", new JSONObject().put("units", "kilometers").put("language", "vi-VN"));
        if (!q.hasVia && !q.wantsOneRoute()) {
            payload.put("alternates", valhallaMode == VALHALLA_MODE_SHORTEST ? 1 : 2);
        }

        String reply = search.fetch(valhallaRequest(payload));
        if (reply == null && payload.remove("alternates") != null) {
            reply = search.fetch(valhallaRequest(payload));
        }
        if (reply == null && origin.remove("heading") != null) {
            origin.remove("heading_tolerance");
            reply = search.fetch(valhallaRequest(payload));
        }
        if (reply == null) throw new NoRouteException();
        List<RouteData> routes = parseValhallaRoutes(new JSONObject(reply), q, defaultTag);
        if (routes.isEmpty()) throw new NoRouteException();
        return routes;
    }

    private static Request valhallaRequest(JSONObject payload) {
        return new Request.Builder()
                .url(VALHALLA_URL + "/route")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .post(RequestBody.create(MediaType.parse("application/json; charset=utf-8"), payload.toString()))
                .build();
    }

    static List<RouteData> parseValhallaRoutes(JSONObject root, RouteQuery q, String defaultTag) {
        List<RouteData> out = new ArrayList<>();
        RouteData main = parseValhallaTrip(root.optJSONObject("trip"), q);
        if (main != null) {
            out.add(main.withTags(defaultTag, isExpresswayRoute(main), main.hasToll, "Valhalla"));
        }
        JSONArray alts = root.optJSONArray("alternates");
        for (int i = 0; alts != null && i < alts.length(); i++) {
            JSONObject alt = alts.optJSONObject(i);
            RouteData route = alt != null ? parseValhallaTrip(alt.optJSONObject("trip"), q) : null;
            if (route != null) out.add(route);
        }
        return out;
    }

    private static RouteData parseValhallaTrip(JSONObject trip, RouteQuery q) {
        if (trip == null) return null;
        JSONObject sumObj = trip.optJSONObject("summary");
        JSONArray legs = trip.optJSONArray("legs");
        if (sumObj == null || legs == null || legs.length() == 0) return null;
        double totalDist = sumObj.optDouble("length", 0.0) * 1000.0;
        if (totalDist <= 0.0) return null;

        double[] polyLats = new double[0];
        double[] polyLons = new double[0];
        List<RouteStep> steps = new ArrayList<>();
        for (int lIdx = 0; lIdx < legs.length(); lIdx++) {
            JSONObject leg = legs.optJSONObject(lIdx);
            if (leg == null) continue;
            int basePtOffset = polyLats.length;
            double[][] line = decodePolyline(optStr(leg, "shape", ""), 1e6);
            polyLats = concat(polyLats, line[0]);
            polyLons = concat(polyLons, line[1]);

            JSONArray manArr = leg.optJSONArray("maneuvers");
            if (manArr == null || polyLats.length == 0) continue;
            for (int i = 0; i < manArr.length(); i++) {
                JSONObject m = manArr.optJSONObject(i);
                if (m == null) continue;
                int vType = m.optInt("type", 8);
                int ptIdx = Math.max(0, Math.min(polyLats.length - 1, basePtOffset + m.optInt("begin_shape_index", 0)));
                double distM = m.optDouble("length", 0.0) * 1000.0;
                String street = "";
                JSONArray sNames = m.optJSONArray("street_names");
                if (sNames != null && sNames.length() > 0) {
                    street = sNames.optString(0, "").trim();
                }
                String mType = mapValhallaManeuverType(vType);
                if ("arrive".equals(mType) && q.hasVia && lIdx < legs.length() - 1) {
                    steps.add(viaStep(q, street, distM, polyLats[ptIdx], polyLons[ptIdx], ptIdx));
                    continue;
                }
                String mMod = mapValhallaManeuverModifier(vType);
                String instr = optStr(m, "instruction", "").trim();
                if (instr.isEmpty()) {
                    instr = translateInstruction(mType, mMod, street, q.destName);
                } else if (instr.endsWith(".")) {
                    instr = instr.substring(0, instr.length() - 1);
                }
                steps.add(new RouteStep(instr, street, distM, polyLats[ptIdx], polyLons[ptIdx], mType, mMod, ptIdx));
            }
        }
        if (polyLats.length < 2) return null;
        refineValhallaStepsWithGeometry(steps, polyLats, polyLons, q.destName);
        steps = cleanSteps(steps, polyLats, polyLons);
        RouteData parsed = q.toRoute(summarizeMajorCorridorStreets(steps), totalDist, sumObj.optDouble("time", 0.0),
                polyLats, polyLons, steps);
        return parsed.withTags("", isExpresswayRoute(parsed), sumObj.optBoolean("has_toll", false), "Valhalla");
    }

    private static double[] concat(double[] a, double[] b) {
        if (a.length == 0) return b;
        double[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    public static boolean isUsefulCorridorRoadName(String name) {
        if (name == null) return false;
        String t = name.trim();
        if (t.length() < 2) return false;
        String low = t.toLowerCase(Locale.ROOT);
        return !low.contains("làn khẩn cấp")
                && !low.contains("lan khan cap")
                && !low.contains("emergency")
                && !low.contains("nút giao")
                && !low.contains("nut giao")
                && !low.contains("lối rẽ")
                && !low.contains("loi re")
                && !low.contains("unnamed");
    }

    public static String summarizeMajorCorridorStreets(List<RouteStep> steps) {
        if (steps == null || steps.isEmpty()) return NO_SUMMARY;
        final List<String> names = new ArrayList<>();
        final List<Double> scores = new ArrayList<>();
        for (RouteStep st : steps) {
            if (st == null || st.streetName == null) continue;
            String nm = st.streetName.trim();
            if (!isUsefulCorridorRoadName(nm)) continue;
            String upper = nm.toUpperCase(Locale.ROOT);
            double weight = Math.max(40.0, st.distanceMeters);
            if (isExpresswayText(upper)) {
                weight += 120000.0;
            } else if (isNationalHighwayText(upper)) {
                weight += 45000.0;
            }
            int idx = names.indexOf(nm);
            if (idx >= 0) {
                scores.set(idx, scores.get(idx) + Math.max(40.0, st.distanceMeters));
            } else {
                names.add(nm);
                scores.add(weight);
            }
        }
        if (names.isEmpty()) return NO_SUMMARY;
        List<Integer> orderByScore = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            orderByScore.add(i);
        }
        Collections.sort(orderByScore, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Double.compare(scores.get(b), scores.get(a));
            }
        });
        int limit = Math.min(3, orderByScore.size());
        List<Integer> selectedInTravelOrder = new ArrayList<>(orderByScore.subList(0, limit));
        Collections.sort(selectedInTravelOrder);
        List<String> topNames = new ArrayList<>(limit);
        for (int i : selectedInTravelOrder) {
            topNames.add(names.get(i));
        }
        return joinStrings(", ", topNames);
    }

    private static String joinStrings(String sep, List<String> parts) {
        if (parts == null || parts.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    /** @return hai mảng vĩ độ và kinh độ */
    static double[][] decodePolyline(String encoded, double scale) {
        int len = encoded.length();
        double[] lats = new double[len / 4 + 1];
        double[] lons = new double[len / 4 + 1];
        int count = 0;
        int index = 0;
        int lat = 0;
        int lon = 0;
        while (index < len) {
            for (int axis = 0; axis < 2; axis++) {
                int shift = 0;
                int result = 0;
                int b = 0x20;
                while (b >= 0x20 && index < len) {
                    b = encoded.charAt(index++) - 63;
                    result |= (b & 0x1f) << shift;
                    shift += 5;
                }
                int delta = (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
                if (axis == 0) lat += delta;
                else lon += delta;
            }
            if (count == lats.length) {
                lats = Arrays.copyOf(lats, count * 2);
                lons = Arrays.copyOf(lons, count * 2);
            }
            lats[count] = lat / scale;
            lons[count++] = lon / scale;
        }
        return new double[][]{Arrays.copyOf(lats, count), Arrays.copyOf(lons, count)};
    }

    public static String mapValhallaManeuverType(int t) {
        if (t >= 1 && t <= 3) return "depart";
        if (t >= 4 && t <= 6) return "arrive";
        if (t == 26 || t == 27) return "roundabout";
        if (t >= 9 && t <= 16) return "turn";
        if (t >= 17 && t <= 21) return "off ramp";
        if (t >= 22 && t <= 24) return "fork";
        if (t == 25 || t == 37 || t == 38) return "merge";
        return "continue";
    }

    public static String mapValhallaManeuverModifier(int t) {
        switch (t) {
            case 9:
            case 18:
            case 23:
            case 37:
                return "slight right";
            case 10:
            case 20:
                return "right";
            case 11:
                return "sharp right";
            case 12:
            case 13:
                return "uturn";
            case 14:
                return "sharp left";
            case 15:
            case 21:
                return "left";
            case 16:
            case 19:
            case 24:
            case 38:
                return "slight left";
            default:
                return "";
        }
    }

    public static String formatDistance(double meters) {
        if (meters >= 1000.0) {
            return String.format(Locale.US, "%.1f km", meters / 1000.0);
        }
        int m = Math.max(10, ((int) Math.round(meters / 10.0)) * 10);
        return m + " m";
    }

    public static String formatEta(double seconds) {
        int min = Math.max(1, (int) Math.round(seconds / 60.0));
        if (min >= 60) {
            return (min / 60) + "g " + (min % 60) + "p";
        }
        return min + " phút";
    }

    public static String maneuverArrow(String type, String modifier) {
        if ("arrive".equals(type)) return "🏁";
        if ("roundabout".equals(type) || "rotary".equals(type)) return "⟲";
        if ("uturn".equals(modifier)) return "↩";
        if ("sharp right".equals(modifier) || "right".equals(modifier)) return "↱";
        if ("slight right".equals(modifier)) return "↗";
        if ("sharp left".equals(modifier) || "left".equals(modifier)) return "↰";
        if ("slight left".equals(modifier)) return "↖";
        return "↑";
    }

    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        if (Math.abs(dLat) < 0.005 && Math.abs(dLon) < 0.005) {
            // Dưới khoảng 30 km coi mặt đất là phẳng: sai chưa tới một phần triệu mà nhanh hơn công thức cầu nhiều lần.
            double east = dLon * Math.cos(Math.toRadians((lat1 + lat2) * 0.5));
            return r * Math.sqrt(dLat * dLat + east * east);
        }
        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        return 2.0 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
    }

    public static float bearingDeg(double lat1, double lon1, double lat2, double lon2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dLon = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dLon) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLon);
        double br = Math.toDegrees(Math.atan2(y, x));
        return (float) ((br + 360.0) % 360.0);
    }

    public static int findNearestVertexMonotonic(
            double[] lats, double[] lons, double targetLat, double targetLon, int startIdx) {
        if (lats == null || lons == null) return 0;
        int n = Math.min(lats.length, lons.length);
        if (n <= 1) return 0;
        int lo = Math.max(0, Math.min(n - 1, startIdx));
        int bestIdx = lo;
        double bestDist = distanceMeters(targetLat, targetLon, lats[lo], lons[lo]);
        for (int i = lo + 1; i < n; i++) {
            double d = distanceMeters(targetLat, targetLon, lats[i], lons[i]);
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            } else if (bestDist <= 10.0 && d > bestDist + 25.0) {
                break;
            }
        }
        return bestIdx;
    }

    private static double[] interpolateFromVertex(
            double[] lats, double[] lons, int startIdx, double signedDistMeters) {
        int n = Math.min(lats.length, lons.length);
        if (n == 0) return new double[] {0.0, 0.0, 0.0};
        int idx = Math.max(0, Math.min(n - 1, startIdx));
        double target = Math.abs(signedDistMeters);
        double accum = 0.0;
        if (signedDistMeters < 0.0) {
            for (int i = idx; i > 0; i--) {
                double segLen = distanceMeters(lats[i], lons[i], lats[i - 1], lons[i - 1]);
                if (segLen < 0.05) continue;
                if (accum + segLen >= target) {
                    double frac = (target - accum) / segLen;
                    double pLat = lats[i] + (lats[i - 1] - lats[i]) * frac;
                    double pLon = lons[i] + (lons[i - 1] - lons[i]) * frac;
                    return new double[] {pLat, pLon, target};
                }
                accum += segLen;
            }
            return new double[] {lats[0], lons[0], accum};
        } else {
            for (int i = idx; i < n - 1; i++) {
                double segLen = distanceMeters(lats[i], lons[i], lats[i + 1], lons[i + 1]);
                if (segLen < 0.05) continue;
                if (accum + segLen >= target) {
                    double frac = (target - accum) / segLen;
                    double pLat = lats[i] + (lats[i + 1] - lats[i]) * frac;
                    double pLon = lons[i] + (lons[i + 1] - lons[i]) * frac;
                    return new double[] {pLat, pLon, target};
                }
                accum += segLen;
            }
            return new double[] {lats[n - 1], lons[n - 1], accum};
        }
    }

    private static double computeWindowTurnDeltaDeg(
            double[] lats, double[] lons, int polyIdx, double windowMeters) {
        if (lats == null || lons == null) return Double.NaN;
        int n = Math.min(lats.length, lons.length);
        if (n < 3 || polyIdx <= 0 || polyIdx >= n - 1) return Double.NaN;
        double[] beforePt = interpolateFromVertex(lats, lons, polyIdx, -windowMeters);
        double[] afterPt = interpolateFromVertex(lats, lons, polyIdx, windowMeters);
        if (beforePt[2] < 6.0 || afterPt[2] < 6.0) return Double.NaN;
        double vLat = lats[polyIdx];
        double vLon = lons[polyIdx];
        double bIn = bearingDeg(beforePt[0], beforePt[1], vLat, vLon);
        double bOut = bearingDeg(vLat, vLon, afterPt[0], afterPt[1]);
        return ((bOut - bIn + 540.0) % 360.0) - 180.0;
    }

    /** Returns signed turn angle at polyIdx in degrees (+ right, - left) using 18m/38m road vectors. */
    public static double computeStepTurnDeltaDeg(double[] lats, double[] lons, int polyIdx) {
        double d18 = computeWindowTurnDeltaDeg(lats, lons, polyIdx, 18.0);
        if (!Double.isNaN(d18) && Math.abs(d18) >= 32.0) {
            return d18;
        }
        double d38 = computeWindowTurnDeltaDeg(lats, lons, polyIdx, 38.0);
        if (!Double.isNaN(d38) && Math.abs(d38) >= 36.0
                && (Double.isNaN(d18) || Math.abs(d18) < 10.0 || Math.signum(d18) == Math.signum(d38))) {
            return d38;
        }
        return d18;
    }

    /** Computes forward bearing along route polyline starting at segIndex (~lookAheadMeters ahead). */
    public static float polylineBearingAheadDeg(
            double[] lats, double[] lons, int segIndex, double lookAheadMeters) {
        if (lats == null || lons == null) return 0f;
        int n = Math.min(lats.length, lons.length);
        if (n < 2) return 0f;
        int idx = Math.max(0, Math.min(n - 2, segIndex));
        double[] ahead = interpolateFromVertex(lats, lons, idx, Math.max(8.0, lookAheadMeters));
        if (distanceMeters(lats[idx], lons[idx], ahead[0], ahead[1]) >= 2.0) {
            return bearingDeg(lats[idx], lons[idx], ahead[0], ahead[1]);
        }
        return bearingDeg(lats[idx], lons[idx], lats[idx + 1], lons[idx + 1]);
    }

    /** Verifies or corrects Left/Right turn modifier against decoded polyline geometry. */
    public static String alignModifierWithGeometry(
            String type, String modifier, double[] lats, double[] lons, int polyIdx) {
        String m = modifier != null ? modifier.trim().toLowerCase(Locale.US) : "";
        String t = type != null ? type.trim().toLowerCase(Locale.US) : "";
        if ("depart".equals(t) || "arrive".equals(t) || "roundabout".equals(t)
                || "rotary".equals(t) || "uturn".equals(m)) {
            return m;
        }
        double delta = computeStepTurnDeltaDeg(lats, lons, polyIdx);
        if (Double.isNaN(delta)) {
            return m;
        }
        double absDelta = Math.abs(delta);
        if (absDelta < 32.0 || absDelta > 165.0) {
            return m;
        }
        if (m.contains("right") && delta < 0.0) {
            return m.replace("right", "left");
        }
        if (m.contains("left") && delta > 0.0) {
            return m.replace("left", "right");
        }
        if (m.isEmpty() && ("turn".equals(t) || "off ramp".equals(t) || "fork".equals(t)
                || "merge".equals(t) || "end of road".equals(t))) {
            if (delta >= 40.0) {
                return delta >= 120.0 ? "sharp right" : (delta >= 55.0 ? "right" : "slight right");
            }
            if (delta <= -40.0) {
                return delta <= -120.0 ? "sharp left" : (delta <= -55.0 ? "left" : "slight left");
            }
        }
        return m;
    }

    private static String inferDirectionalHintFromViText(String instr) {
        if (instr == null || instr.isEmpty()) return "";
        String low = instr.toLowerCase(Locale.ROOT);
        boolean hasLeft = low.contains("rẽ trái") || low.contains("chếch trái")
                || low.contains("quặt trái") || low.contains("bên trái") || low.contains("lối trái");
        boolean hasRight = low.contains("rẽ phải") || low.contains("chếch phải")
                || low.contains("quặt phải") || low.contains("bên phải") || low.contains("lối phải");
        if (hasLeft && !hasRight) return "left";
        if (hasRight && !hasLeft) return "right";
        return "";
    }

    private static boolean instructionContradictsModifier(String instr, String type, String modifier) {
        if (instr == null || instr.isEmpty() || modifier == null || modifier.isEmpty()) return false;
        String t = type != null ? type.toLowerCase(Locale.US) : "";
        if ("depart".equals(t) || "arrive".equals(t) || "roundabout".equals(t) || "rotary".equals(t)) {
            return false;
        }
        String hint = inferDirectionalHintFromViText(instr);
        if (hint.isEmpty()) return false;
        if (modifier.contains("right") && "left".equals(hint)) return true;
        return modifier.contains("left") && "right".equals(hint);
    }

    private static void refineValhallaStepsWithGeometry(
            List<RouteStep> steps, double[] polyLats, double[] polyLons, String destName) {
        if (steps == null || polyLats == null || polyLons == null) return;
        for (int i = 0; i < steps.size(); i++) {
            RouteStep st = steps.get(i);
            if (st.instructionVi != null && st.instructionVi.startsWith("Đi qua:")) continue;
            String origMod = st.modifier != null ? st.modifier : "";
            String checkMod = !origMod.isEmpty() ? origMod : inferDirectionalHintFromViText(st.instructionVi);
            String correctedMod = alignModifierWithGeometry(
                    st.maneuverType, checkMod, polyLats, polyLons, st.polyIdx);
            String instr = st.instructionVi != null ? st.instructionVi : "";
            boolean changed = !correctedMod.equals(origMod);
            if (instr.isEmpty() || changed || instructionContradictsModifier(instr, st.maneuverType, correctedMod)) {
                instr = translateInstruction(st.maneuverType, correctedMod, st.streetName, destName);
            }
            if (!correctedMod.equals(origMod) || !instr.equals(st.instructionVi)) {
                steps.set(i, new RouteStep(
                        instr, st.streetName, st.distanceMeters, st.lat, st.lon,
                        st.maneuverType, correctedMod, st.polyIdx));
            }
        }
    }

    /**
     * Strips non-turn noise steps ("Đi thẳng" continuations, sub-25-degree curve wiggles) while preserving
     * route span distances.
     */
    static List<RouteStep> cleanSteps(List<RouteStep> rawSteps, double[] lats, double[] lons) {
        if (rawSteps == null || rawSteps.isEmpty()) return rawSteps;
        boolean hasPoly = lats != null && lons != null && Math.min(lats.length, lons.length) >= 2;
        RouteStep last = rawSteps.get(rawSteps.size() - 1);
        List<RouteStep> kept = new ArrayList<>(rawSteps.size());
        int prevPIdx = 0;
        for (int i = 0; i < rawSteps.size(); i++) {
            RouteStep st = rawSteps.get(i);
            int pIdx = hasPoly ? resolveStepPolyIdx(st, lats, lons, prevPIdx) : st.polyIdx;
            prevPIdx = Math.max(prevPIdx, pIdx);
            if (pIdx != st.polyIdx) {
                st = new RouteStep(st.instructionVi, st.streetName, st.distanceMeters, st.lat, st.lon,
                        st.maneuverType, st.modifier, pIdx);
            }
            RouteStep prev = kept.isEmpty() ? null : kept.get(kept.size() - 1);
            if (prev != null && i < rawSteps.size() - 1
                    && isRedundantNavigationStep(st, last, prev, lats, lons, hasPoly)) {
                kept.set(kept.size() - 1, new RouteStep(
                        prev.instructionVi, prev.streetName,
                        prev.distanceMeters + Math.max(0.0, st.distanceMeters),
                        prev.lat, prev.lon, prev.maneuverType, prev.modifier, prev.polyIdx));
            } else {
                kept.add(st);
            }
        }
        return kept;
    }

    /** Tra nốt tên đường máy chủ không ghi, trong bản đồ trên máy. Số bước giữ nguyên để chỗ đang dẫn không bị lệch. */
    private RouteData fillStreetNames(RouteData route) {
        OfflineVectorTileProvider map = offlineVectorTileProvider;
        if (map == null || !map.isAvailable()) return route;
        List<RouteStep> named = null;
        for (int i = 0; i < route.steps.size(); i++) {
            RouteStep st = route.steps.get(i);
            if (st.streetName.trim().length() > 0 || st.polyIdx < 0
                    || "arrive".equals(st.maneuverType) || st.instructionVi.startsWith("Đi qua:")) {
                continue;
            }
            String street = lookUpStreet(map, route, st);
            if (street.isEmpty()) continue;
            boolean roundabout = "roundabout".equals(st.maneuverType) || "rotary".equals(st.maneuverType);
            String instr = roundabout ? st.instructionVi + " • " + street
                    : translateInstruction(st.maneuverType, st.modifier, street, route.destName);
            if (named == null) named = new ArrayList<>(route.steps);
            named.set(i, new RouteStep(instr, street, st.distanceMeters, st.lat, st.lon,
                    st.maneuverType, st.modifier, st.polyIdx));
        }
        if (named == null) return route;
        String summary = route.roadSummary;
        if (summary.isEmpty() || summary.equals(NO_SUMMARY) || summary.equals(NO_OFFLINE_SUMMARY)) {
            String fromNames = summarizeMajorCorridorStreets(named);
            if (!fromNames.equals(NO_SUMMARY)) summary = fromNames;
        }
        return route.withSteps(named, summary);
    }

    private static String lookUpStreet(OfflineVectorTileProvider map, RouteData route, RouteStep st) {
        double[] lats = route.polyLats;
        double[] lons = route.polyLons;
        boolean depart = "depart".equals(st.maneuverType);
        double[] ahead = interpolateFromVertex(lats, lons, st.polyIdx, depart ? 18.0 : 32.0);
        String street = map.queryOutgoingStreetName(lats[st.polyIdx], lons[st.polyIdx], ahead[0], ahead[1]);
        if (street.isEmpty() && !depart) {
            double[] further = interpolateFromVertex(lats, lons, st.polyIdx, 72.0);
            street = map.queryOutgoingStreetName(ahead[0], ahead[1], further[0], further[1]);
        }
        return street;
    }

    private static boolean isRedundantNavigationStep(
            RouteStep st, RouteStep lastStep, RouteStep prevKept,
            double[] lats, double[] lons, boolean hasPoly) {
        if (st.instructionVi != null && st.instructionVi.startsWith("Đi qua:")) return false;
        String t = st.maneuverType != null ? st.maneuverType.toLowerCase(Locale.US) : "";
        String m = st.modifier != null ? st.modifier.toLowerCase(Locale.US) : "";
        if ("depart".equals(t) || "arrive".equals(t) || "roundabout".equals(t)
                || "rotary".equals(t) || "uturn".equals(m)) {
            return false;
        }
        if ("continue".equals(t) && (m.isEmpty() || "straight".equals(m))) {
            return true;
        }
        if (("slight left".equals(m) || "slight right".equals(m))
                && !"fork".equals(t) && !"off ramp".equals(t) && !"merge".equals(t)) {
            double delta = hasPoly ? computeStepTurnDeltaDeg(lats, lons, st.polyIdx) : Double.NaN;
            boolean minorAngle = !Double.isNaN(delta) && Math.abs(delta) < 25.0;
            boolean sameStreet = prevKept != null && !prevKept.streetName.isEmpty()
                    && prevKept.streetName.equalsIgnoreCase(st.streetName);
            if (minorAngle || (sameStreet && (Double.isNaN(delta) || Math.abs(delta) < 34.0))) {
                return true;
            }
        }
        return false;
    }

    private static double polylineDistanceBetweenVertices(
            double[] lats, double[] lons, int idxA, int idxB) {
        int n = Math.min(lats.length, lons.length);
        int lo = Math.max(0, Math.min(n - 1, idxA));
        int hi = Math.max(0, Math.min(n - 1, idxB));
        if (hi <= lo) return 0.0;
        double sum = 0.0;
        for (int i = lo; i < hi; i++) {
            sum += distanceMeters(lats[i], lons[i], lats[i + 1], lons[i + 1]);
        }
        return sum;
    }

    /** Signed along-route meters relative to vertexIdx (<0 ahead of vertex, >=0 past vertex). */
    private static double signedDistAlongPolylineFromVertex(
            double[] lats, double[] lons, int projSegIdx, double projLat, double projLon, int vertexIdx) {
        int n = Math.min(lats.length, lons.length);
        if (n < 2) return 0.0;
        int seg = Math.max(0, Math.min(n - 2, projSegIdx));
        int v = Math.max(0, Math.min(n - 1, vertexIdx));
        if (seg < v) {
            double d = distanceMeters(projLat, projLon, lats[seg + 1], lons[seg + 1]);
            for (int i = seg + 1; i < v; i++) {
                d += distanceMeters(lats[i], lons[i], lats[i + 1], lons[i + 1]);
            }
            return -d;
        }
        double d = 0.0;
        for (int i = v; i < seg; i++) {
            d += distanceMeters(lats[i], lons[i], lats[i + 1], lons[i + 1]);
        }
        d += distanceMeters(lats[seg], lons[seg], projLat, projLon);
        return d;
    }

    private static int resolveStepPolyIdx(
            RouteStep step, double[] lats, double[] lons, int minSearchIdx) {
        int n = Math.min(lats.length, lons.length);
        if (step.polyIdx >= 0 && step.polyIdx < n) {
            return step.polyIdx;
        }
        return findNearestVertexMonotonic(lats, lons, step.lat, step.lon, minSearchIdx);
    }

    /** Advances active step only after passing maneuver vertex along the route polyline. */
    public static int pickActiveStepIndex(
            List<RouteStep> steps,
            double[] lats,
            double[] lons,
            int projSegIdx,
            double projLat,
            double projLon,
            double carLat,
            double carLon,
            int curStepIdx) {
        if (steps == null || steps.isEmpty()) return 0;
        int lastIdx = steps.size() - 1;
        int idx = Math.max(0, Math.min(lastIdx, curStepIdx));
        if (lats == null || lons == null || Math.min(lats.length, lons.length) < 2) {
            return idx;
        }
        int minSearch = Math.max(0, Math.min(lats.length - 1, resolveStepPolyIdx(steps.get(idx), lats, lons, 0)));
        while (idx < lastIdx) {
            RouteStep cur = steps.get(idx);
            int curPolyIdx = resolveStepPolyIdx(cur, lats, lons, minSearch);
            minSearch = Math.max(minSearch, curPolyIdx);
            double signedPast = signedDistAlongPolylineFromVertex(
                    lats, lons, projSegIdx, projLat, projLon, curPolyIdx);
            double threshold;
            if ("depart".equalsIgnoreCase(cur.maneuverType)) {
                threshold = 0.0;
            } else {
                RouteStep next = steps.get(idx + 1);
                int nextPolyIdx = resolveStepPolyIdx(next, lats, lons, curPolyIdx);
                double spanToNext = polylineDistanceBetweenVertices(lats, lons, curPolyIdx, nextPolyIdx);
                threshold = (spanToNext > 0.0 && spanToNext < 22.0)
                        ? Math.max(4.0, spanToNext * 0.45)
                        : 10.0;
            }
            if (signedPast >= threshold) {
                idx++;
            } else {
                break;
            }
        }
        return idx;
    }

    /** Returns along-route distance remaining from car projection to step vertex. */
    public static double distanceAlongRouteToStep(
            RouteStep step,
            double[] lats,
            double[] lons,
            int projSegIdx,
            double projLat,
            double projLon,
            double carLat,
            double carLon,
            boolean onRoute) {
        if (step == null) return 0.0;
        if (!onRoute) return step.distanceMeters;
        if (lats == null || lons == null || Math.min(lats.length, lons.length) < 2) {
            return distanceMeters(carLat, carLon, step.lat, step.lon);
        }
        int vIdx = resolveStepPolyIdx(step, lats, lons, projSegIdx);
        double signedPast = signedDistAlongPolylineFromVertex(lats, lons, projSegIdx, projLat, projLon, vIdx);
        return signedPast < 0.0 ? -signedPast : 0.0;
    }

    private static String translateInstruction(String type, String modifier, String street, String destName) {
        String action;
        if ("depart".equals(type)) {
            action = "Xuất phát";
        } else if ("arrive".equals(type)) {
            return destName != null && !destName.isEmpty() ? ("Đến: " + destName) : "Đã đến điểm đích";
        } else if ("roundabout".equals(type) || "rotary".equals(type)) {
            action = "Vào vòng xuyến";
        } else if ("merge".equals(type)) {
            if (modifier != null && modifier.contains("right")) {
                action = "Nhập làn phải";
            } else if (modifier != null && modifier.contains("left")) {
                action = "Nhập làn trái";
            } else {
                action = "Nhập làn";
            }
        } else if ("off ramp".equals(type) || "fork".equals(type)) {
            action = (modifier != null && !modifier.isEmpty())
                    ? ("Rẽ nhánh " + translateModifier(modifier))
                    : "Đi thẳng";
        } else {
            action = translateModifier(modifier);
        }
        if (street != null && !street.isEmpty()) {
            return action + " • " + street;
        }
        return action;
    }

    private static String translateModifier(String modifier) {
        if (modifier == null) return "Đi thẳng";
        switch (modifier) {
            case "right":
                return "Rẽ phải";
            case "slight right":
                return "Chếch phải";
            case "sharp right":
                return "Quặt phải";
            case "left":
                return "Rẽ trái";
            case "slight left":
                return "Chếch trái";
            case "sharp left":
                return "Quặt trái";
            case "uturn":
                return "Quay đầu";
            default:
                return "Đi thẳng";
        }
    }

    private String askPlaceServer(String url) throws Exception {
        try (Response resp = placeClient.newCall(jsonGet(url)).execute()) {
            NetHealthChecker.markOnlineSuccess();
            if (!resp.isSuccessful() || resp.body() == null) {
                throw new Exception("Lỗi máy chủ bản đồ (HTTP " + resp.code() + ")");
            }
            return resp.body().string();
        } catch (IOException e) {
            NetHealthChecker.markOnlineFailure(e);
            throw e;
        }
    }

    private static void appendPart(StringBuilder sb, String part) {
        if (part == null || part.isEmpty()) return;
        if (sb.indexOf(part) >= 0) return;
        if (sb.length() > 0) sb.append(", ");
        sb.append(part);
    }

    private static String optStr(JSONObject obj, String key, String fallback) {
        if (obj == null || obj.isNull(key)) return fallback;
        String val = obj.optString(key, fallback);
        return (val == null || "null".equals(val)) ? fallback : val;
    }
}
