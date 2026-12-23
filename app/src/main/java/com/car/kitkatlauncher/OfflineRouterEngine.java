package com.car.kitkatlauncher;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import btools.mapaccess.MatchedWaypoint;
import btools.router.FormatJson;
import btools.router.OsmNodeNamed;
import btools.router.OsmTrack;
import btools.router.RoutingContext;
import btools.router.RoutingEngine;

/**
 * Fully offline car route & reroute engine powered by embedded BRouter 1.7.10 and local .rd5 segments.
 * Runs cleanly on Android API 16+ without internet and generates Vietnamese turn instructions aligned
 * with geometry via RouteResolver.
 */
public final class OfflineRouterEngine {

    private final Context appContext;
    private final OfflineMapStore mapStore;
    private volatile OfflineVectorTileProvider vectorProvider;
    /** BRouter dùng nhiều RAM nên mỗi lúc chỉ chạy một lượt. */
    private final Object engineLock = new Object();
    private volatile RoutingEngine running;
    private volatile SearchRace.Sink<RouteResolver.RouteData> runningFor;

    public OfflineRouterEngine(Context context, OfflineMapStore store) {
        this.appContext = context.getApplicationContext();
        this.mapStore = store;
    }

    public void setVectorTileProvider(OfflineVectorTileProvider provider) {
        this.vectorProvider = provider;
    }

    public boolean isReady() {
        return mapStore != null && mapStore.hasRoutingSegments();
    }

    private static final String PROFILE_STAMP = "v211_multistrategy_kv";

    /**
     * Computes the exact BRouter 5x5-degree segment filename (e.g. {@code E105_N20.rd5}) for (lat, lon).
     */
    public static String computeRequiredRd5Filename(double lat, double lon) {
        int lonTile = ((int) Math.floor(lon / 5.0)) * 5;
        int latTile = ((int) Math.floor(lat / 5.0)) * 5;
        String ew = lonTile >= 0 ? ("E" + lonTile) : ("W" + (-lonTile));
        String ns = latTile >= 0 ? ("N" + latTile) : ("S" + (-latTile));
        return ew + "_" + ns + ".rd5";
    }

    public static String describeRegionForRd5(String rd5Filename) {
        if (rd5Filename == null) return "khu vực này";
        if ("E105_N20.rd5".equalsIgnoreCase(rd5Filename) || "E100_N20.rd5".equalsIgnoreCase(rd5Filename)) {
            return "Miền Bắc";
        }
        if ("E105_N15.rd5".equalsIgnoreCase(rd5Filename) || "E100_N15.rd5".equalsIgnoreCase(rd5Filename)) {
            return "Miền Trung";
        }
        if ("E105_N10.rd5".equalsIgnoreCase(rd5Filename)
                || "E100_N10.rd5".equalsIgnoreCase(rd5Filename)
                || "E105_N5.rd5".equalsIgnoreCase(rd5Filename)) {
            return "Miền Nam";
        }
        return "khu vực tương ứng";
    }

    static String checkMissingRd5ForPoints(
            File segDir,
            double oLat, double oLon,
            double viaLat, double viaLon, boolean hasVia,
            double dLat, double dLon) {
        if (segDir == null || !segDir.isDirectory()) {
            return "Chưa có thư mục dữ liệu định tuyến offline (segments4)";
        }
        String oFile = computeRequiredRd5Filename(oLat, oLon);
        if (!hasValidRd5File(segDir, oFile)) {
            return "Thiếu dữ liệu định tuyến offline tại điểm xuất phát: cần tệp "
                    + oFile + " (" + describeRegionForRd5(oFile) + ")";
        }
        if (hasVia && !Double.isNaN(viaLat) && !Double.isNaN(viaLon)) {
            String vFile = computeRequiredRd5Filename(viaLat, viaLon);
            if (!hasValidRd5File(segDir, vFile)) {
                return "Thiếu dữ liệu định tuyến offline tại điểm đi qua: cần tệp "
                        + vFile + " (" + describeRegionForRd5(vFile) + ")";
            }
        }
        String dFile = computeRequiredRd5Filename(dLat, dLon);
        if (!hasValidRd5File(segDir, dFile)) {
            return "Thiếu dữ liệu định tuyến offline cho điểm đến: cần tệp "
                    + dFile + " (" + describeRegionForRd5(dFile) + "). Hãy tải thêm gói miền tương ứng";
        }
        return null;
    }

    private static boolean hasValidRd5File(File segDir, String filename) {
        if (segDir == null || filename == null || filename.isEmpty()) return false;
        File f = new File(segDir, filename);
        return f.isFile() && f.length() >= 65_536L;
    }

    private static boolean isProfileStampValid(File stampFile, String expected) {
        if (!stampFile.isFile() || stampFile.length() > 128L) return false;
        try (FileInputStream fis = new FileInputStream(stampFile)) {
            byte[] data = new byte[(int) stampFile.length()];
            int read = 0;
            while (read < data.length) {
                int r = fis.read(data, read, data.length - read);
                if (r < 0) break;
                read += r;
            }
            return expected.equals(new String(data, 0, read, "UTF-8").trim());
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void writeProfileStamp(File stampFile, String stamp) {
        try (FileOutputStream fos = new FileOutputStream(stampFile, false)) {
            fos.write(stamp.getBytes("UTF-8"));
            fos.flush();
        } catch (Exception ignored) {
        }
    }

    private synchronized File ensureProfilesExtracted() throws Exception {
        File dir = new File(appContext.getFilesDir(), "brouter_profiles");
        if (!dir.exists()) dir.mkdirs();
        File stampFile = new File(dir, ".profile_stamp");
        boolean stampValid = isProfileStampValid(stampFile, PROFILE_STAMP);
        String[] files = new String[]{
                "lookups.dat", "car-fast.brf", "car-eco.brf", "car-city.brf", "car-short.brf"
        };
        for (String name : files) {
            File target = new File(dir, name);
            if (!stampValid || !target.isFile() || target.length() < 64L) {
                try (InputStream is = appContext.getAssets().open("brouter/" + name);
                     FileOutputStream fos = new FileOutputStream(target, false)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                    fos.flush();
                }
            }
        }
        if (!stampValid) {
            writeProfileStamp(stampFile, PROFILE_STAMP);
        }
        return dir;
    }

    /** Một cách tính đường: hồ sơ chi phí nào, tránh gì, và nhãn hiện cho người lái. */
    private static final class Strategy {
        final String profile;
        final int alternativeIdx;
        final boolean avoidMotorways;
        final boolean avoidTolls;
        final String tag;

        Strategy(String profile, int alternativeIdx, boolean avoidMotorways, boolean avoidTolls, String tag) {
            this.profile = profile;
            this.alternativeIdx = alternativeIdx;
            this.avoidMotorways = avoidMotorways;
            this.avoidTolls = avoidTolls;
            this.tag = tag;
        }
    }

    /** Các cách tính theo thứ tự ưu tiên; cách đầu tiên cho ra đường đi ngay, các cách sau cho thêm lựa chọn. */
    private static List<Strategy> strategiesFor(RouteResolver.RouteQuery q) {
        int pref = q.options.preference;
        boolean avoidTolls = q.options.avoidTolls || pref == MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY;
        List<Strategy> out = new ArrayList<>();
        if (pref == MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY) {
            out.add(new Strategy("car-city.brf", 0, true, true, "Tránh cao tốc"));
            if (!q.wantsOneRoute()) {
                out.add(new Strategy("car-city.brf", 1, true, true, "Đường nội đô"));
                out.add(new Strategy("car-short.brf", 0, true, true, "Ngắn nhất"));
            }
        } else if (pref == MapDisplaySettings.ROUTE_PREF_SHORTEST) {
            out.add(new Strategy("car-short.brf", 0, false, avoidTolls, "Ngắn nhất"));
            out.add(new Strategy("car-city.brf", 0, true, avoidTolls, "Tránh cao tốc"));
            if (!q.wantsOneRoute()) out.add(new Strategy("car-fast.brf", 0, false, avoidTolls, "Nhanh nhất"));
        } else if (pref == MapDisplaySettings.ROUTE_PREF_EXPRESSWAY) {
            out.add(new Strategy("car-fast.brf", 0, false, avoidTolls, "Cao tốc"));
            if (q.wantsOneRoute()) {
                out.add(new Strategy("car-city.brf", 0, true, avoidTolls, "Đường nội đô"));
            } else {
                out.add(new Strategy("car-fast.brf", 1, false, avoidTolls, "Thay thế"));
                out.add(new Strategy("car-eco.brf", 0, false, avoidTolls, "Tiết kiệm"));
            }
        } else {
            out.add(new Strategy("car-fast.brf", 0, false, avoidTolls, "Nhanh nhất"));
            out.add(new Strategy("car-city.brf", 0, true, avoidTolls, "Tránh cao tốc"));
            if (!q.wantsOneRoute()) {
                out.add(new Strategy("car-short.brf", 0, false, avoidTolls, "Ngắn nhất"));
                out.add(new Strategy("car-fast.brf", 1, false, avoidTolls, "Thay thế"));
            }
        }
        return out;
    }

    /** Bỏ ngang lượt đang tính nếu không còn ai chờ nó, để trả CPU và để yêu cầu sau không phải xếp hàng. */
    void stopUnwantedRun() {
        RoutingEngine engine = running;
        SearchRace.Sink<RouteResolver.RouteData> client = runningFor;
        if (engine != null && client != null && !client.isWanted()) engine.terminate();
    }

    /** Tính đường bằng dữ liệu trên máy, có đường nào là đưa ra ngay đường đó. */
    void findRoutes(RouteResolver.RouteQuery q, SearchRace.Sink<RouteResolver.RouteData> out) throws Exception {
        if (!isReady()) {
            throw new Exception("Chưa tải dữ liệu định tuyến ngoại tuyến (.rd5). Hãy vào Bản đồ → Ngoại tuyến để tải");
        }
        File segDir = mapStore.findActiveSegmentsDir();
        String missingMsg = checkMissingRd5ForPoints(
                segDir, q.originLat, q.originLon, q.viaLat, q.viaLon, q.hasVia, q.destLat, q.destLon);
        if (missingMsg != null) {
            throw new Exception(missingMsg);
        }
        File profDir = ensureProfilesExtracted();
        double straightKm = RouteResolver.distanceMeters(q.originLat, q.originLon, q.destLat, q.destLon) / 1000.0;
        boolean longTrip = straightKm > 300.0;

        double[] activeEndpoints = new double[]{q.originLat, q.originLon, q.destLat, q.destLon};
        List<RouteResolver.RouteData> results = new ArrayList<>();
        String[] firstErrorOut = new String[1];
        synchronized (engineLock) {
            runningFor = out;
            List<Strategy> strategies = strategiesFor(q);
            for (int i = 0; i < strategies.size() && out.isWanted(); i++) {
                if (i > 0 && q.wantsOneRoute() && !results.isEmpty()) break;
                if (i > 0 && !shouldRunMoreStrategies(results, firstErrorOut[0], straightKm)) break;
                long timeoutMs = q.reroute ? (i == 0 ? 12_000L : 9_000L)
                        : longTrip ? (i == 0 ? 35_000L : 22_000L) : (i == 0 ? 18_000L : 12_000L);
                RouteResolver.RouteData route = safeRunProfileWithSnapRetry(
                        segDir, new File(profDir, strategies.get(i).profile), strategies.get(i), activeEndpoints, q,
                        straightKm, timeoutMs, longTrip ? 64 : 48, out, firstErrorOut);
                if (route != null && out.isWanted() && !hasDuplicateCorridor(results, route)) {
                    results.add(route);
                    out.add(java.util.Collections.singletonList(route));
                }
            }
        }
        if (results.isEmpty() && out.isWanted()) {
            String detail = firstErrorOut[0];
            throw new Exception(detail != null && !detail.isEmpty()
                    ? "Không tính được lộ trình ngoại tuyến: " + detail
                    : "Không tính được lộ trình ngoại tuyến cho khu vực này (hãy kiểm tra đã tải đúng gói miền)");
        }
    }

    private static List<OsmNodeNamed> buildWaypoints(
            double oLat, double oLon, String originName,
            double viaLat, double viaLon, String viaName, boolean hasVia,
            double throughAnchorLat, double throughAnchorLon,
            double dLat, double dLon, String destName) {
        List<OsmNodeNamed> wpts = new ArrayList<>();
        wpts.add(makeWaypoint(oLat, oLon, originName != null ? originName : "Xuất phát", MatchedWaypoint.WAYPOINT_TYPE_SHAPING));
        boolean hasThrough = !hasVia && !Double.isNaN(throughAnchorLat) && !Double.isNaN(throughAnchorLon);
        if (hasVia) {
            wpts.add(makeWaypoint(viaLat, viaLon, viaName != null ? viaName : "Điểm đi qua", MatchedWaypoint.WAYPOINT_TYPE_SHAPING));
        } else if (hasThrough) {
            wpts.add(makeWaypoint(throughAnchorLat, throughAnchorLon, "Quay lại tuyến", MatchedWaypoint.WAYPOINT_TYPE_SHAPING));
        }
        wpts.add(makeWaypoint(dLat, dLon, destName != null ? destName : "Điểm đến", MatchedWaypoint.WAYPOINT_TYPE_SHAPING));
        return wpts;
    }

    private static boolean shouldRunMoreStrategies(
            List<RouteResolver.RouteData> results, String firstErr, double straightKm) {
        if (!results.isEmpty()) {
            return straightKm <= 300.0 || results.size() < 2;
        }
        if (firstErr == null) return true;
        String low = firstErr.toLowerCase(Locale.ROOT);
        return !low.contains("not mapped") && !low.contains("island") && !low.contains("datafile");
    }

    private RouteResolver.RouteData safeRunProfileWithSnapRetry(
            File segDir, File profileFile, Strategy strategy, double[] activeEndpoints, RouteResolver.RouteQuery q,
            double straightKm, long timeoutMs, int memoryClassMb,
            SearchRace.Sink<RouteResolver.RouteData> out, String[] firstErrorOut) {
        List<OsmNodeNamed> wpts = buildWaypoints(
                activeEndpoints[0], activeEndpoints[1], q.originName, q.viaLat, q.viaLon, q.viaName, q.hasVia,
                q.throughLat, q.throughLon, activeEndpoints[2], activeEndpoints[3], q.destName);
        try {
            return runSingleProfile(segDir, profileFile, strategy, wpts, q, straightKm, timeoutMs, memoryClassMb);
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage().trim() : e.getClass().getSimpleName();
            String low = msg.toLowerCase(Locale.ROOT);
            if (low.contains("datafile") && low.contains("not found")) {
                msg = translateMissingDatafileError(msg);
            } else if (out.isWanted() && (low.contains("island") || low.contains("not mapped"))) {
                boolean fixStart = low.contains("start island")
                        || (low.contains("-position not mapped") && !low.contains("điểm đến") && !low.contains("dest") && !low.contains("to "));
                boolean fixTarget = low.contains("target island")
                        || (low.contains("-position not mapped") && (low.contains("điểm đến") || low.contains("dest") || low.contains("to ")));
                if (!fixStart && !fixTarget) {
                    fixStart = true;
                    fixTarget = true;
                }
                RouteResolver.RouteData snappedRoute = retryWithSnappedWaypoints(
                        segDir, profileFile, strategy, activeEndpoints, q,
                        straightKm, timeoutMs, memoryClassMb, out, fixStart, fixTarget);
                if (snappedRoute != null) {
                    return snappedRoute;
                }
            }
            if (firstErrorOut != null && (firstErrorOut[0] == null || firstErrorOut[0].isEmpty())) {
                firstErrorOut[0] = msg;
            }
            return null;
        }
    }

    private RouteResolver.RouteData retryWithSnappedWaypoints(
            File segDir, File profileFile, Strategy strategy, double[] activeEndpoints, RouteResolver.RouteQuery q,
            double straightKm, long timeoutMs, int memoryClassMb,
            SearchRace.Sink<RouteResolver.RouteData> out, boolean fixStart, boolean fixTarget) {
        List<double[]> oCandidates = fixStart
                ? collectSnapCandidates(activeEndpoints[0], activeEndpoints[1], vectorProvider)
                : java.util.Collections.singletonList(new double[]{activeEndpoints[0], activeEndpoints[1]});
        List<double[]> dCandidates = fixTarget
                ? collectSnapCandidates(activeEndpoints[2], activeEndpoints[3], vectorProvider)
                : java.util.Collections.singletonList(new double[]{activeEndpoints[2], activeEndpoints[3]});

        long probeTimeout = Math.min(timeoutMs, 8_000L);
        int maxProbes = 8;
        int probes = 0;
        for (double[] oc : oCandidates) {
            for (double[] dc : dCandidates) {
                if (probes >= maxProbes || !out.isWanted()) return null;
                probes++;
                try {
                    List<OsmNodeNamed> snappedWpts = buildWaypoints(
                            oc[0], oc[1], q.originName, q.viaLat, q.viaLon, q.viaName, q.hasVia,
                            q.throughLat, q.throughLon, dc[0], dc[1], q.destName);
                    RouteResolver.RouteData rt = runSingleProfile(
                            segDir, profileFile, strategy, snappedWpts, q, straightKm, probeTimeout, memoryClassMb);
                    if (rt != null) {
                        activeEndpoints[0] = oc[0];
                        activeEndpoints[1] = oc[1];
                        activeEndpoints[2] = dc[0];
                        activeEndpoints[3] = dc[1];
                        return rt;
                    }
                } catch (Exception tryNextPoint) {
                    // điểm này cũng nằm trên khúc đường cụt
                }
            }
        }
        return null;
    }

    static List<double[]> collectSnapCandidates(
            double lat, double lon, OfflineVectorTileProvider vp) {
        List<double[]> out = new ArrayList<>();
        if (vp != null && vp.isAvailable()) {
            addUniqueSnapPoint(out, vp.findNearestMainRoadPoint(lat, lon, 900.0, true));
            addUniqueSnapPoint(out, vp.findNearestMainRoadPoint(lat, lon, 600.0, false));
        }
        double[] radiiM = new double[]{110.0, 240.0, 420.0};
        double[] dirsDeg = new double[]{0.0, 90.0, 180.0, 270.0, 45.0, 135.0, 225.0, 315.0};
        double cosLat = Math.max(0.2, Math.cos(Math.toRadians(lat)));
        for (double r : radiiM) {
            for (int i = 0; i < dirsDeg.length; i++) {
                if (r < 200.0 && i >= 4) continue;
                double rad = Math.toRadians(dirsDeg[i]);
                double sLat = lat + (r * Math.cos(rad)) / 111_320.0;
                double sLon = lon + (r * Math.sin(rad)) / (111_320.0 * cosLat);
                addUniqueSnapPoint(out, new double[]{sLat, sLon});
            }
        }
        return out;
    }

    private static void addUniqueSnapPoint(List<double[]> list, double[] pt) {
        if (pt == null || pt.length < 2 || Double.isNaN(pt[0]) || Double.isNaN(pt[1])) return;
        for (double[] ex : list) {
            if (RouteResolver.distanceMeters(ex[0], ex[1], pt[0], pt[1]) < 25.0) return;
        }
        list.add(pt);
    }

    static String translateMissingDatafileError(String rawErr) {
        if (rawErr == null) return "Thiếu tệp dữ liệu .rd5 cho tuyến đường này";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("([EW]\\d+_[NS]\\d+\\.rd5)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(rawErr);
        if (m.find()) {
            String rd5 = m.group(1);
            return "Thiếu dữ liệu định tuyến trung gian: cần tệp " + rd5
                    + " (" + describeRegionForRd5(rd5) + "). Hãy tải thêm gói miền tương ứng";
        }
        return rawErr;
    }

    private static boolean hasDuplicateCorridor(
            List<RouteResolver.RouteData> existing, RouteResolver.RouteData cand) {
        for (RouteResolver.RouteData ex : existing) {
            if (RouteResolver.isSameCorridorRoute(ex, cand)) return true;
        }
        return false;
    }

    private RouteResolver.RouteData runSingleProfile(
            File segDir, File profileFile, Strategy strategy, List<OsmNodeNamed> waypoints,
            RouteResolver.RouteQuery q, double straightKm, long timeoutMs, int memoryClassMb) throws Exception {
        RoutingContext rc = new RoutingContext();
        rc.localFunction = profileFile.getAbsolutePath();
        rc.alternativeIdx = strategy.alternativeIdx;
        rc.memoryclass = memoryClassMb;
        rc.keyValues = new HashMap<>();
        rc.keyValues.put("turnInstructionMode", "3"); // OsmAnd-style detailed voice hints
        rc.keyValues.put("avoid_motorways", strategy.avoidMotorways ? "1" : "0");
        rc.keyValues.put("avoid_toll", strategy.avoidTolls ? "1" : "0");
        // BRouter mặc định dò hai lượt, lượt sau loang ra mọi hướng để chắc chắn tối ưu nên lâu gấp mấy lần lượt đầu.
        // Chi phí mỗi mét trong các hồ sơ này không bao giờ dưới 1, nên một lượt với hệ số sát 1 đã cho gần như cùng
        // kết quả; đường dài thì nới hệ số để tính nhanh hơn.
        rc.keyValues.put("pass1coefficient", straightKm > 60.0 ? "1.3" : "1.1");
        rc.keyValues.put("pass2coefficient", "-1");

        RoutingEngine engine = new RoutingEngine(
                null, null, segDir, new ArrayList<>(waypoints), rc, RoutingEngine.BROUTER_ENGINEMODE_ROUTING);
        engine.quite = true;
        long start = System.nanoTime();
        running = engine;
        try {
            if (!runningFor.isWanted()) return null;
            engine.doRun(timeoutMs);
        } finally {
            running = null;
            NetTrace.add("Tìm đường trong máy (" + profileFile.getName() + ", " + Math.round(straightKm) + " km): "
                    + RouteResolver.msSince(start) + " ms" + (engine.isTerminated() ? ", bỏ giữa chừng" : ""));
        }

        String err = engine.getErrorMessage();
        OsmTrack track = engine.getFoundTrack();
        if (track == null || track.nodes == null || track.nodes.size() < 2) {
            if (err != null && !err.trim().isEmpty()) {
                throw new Exception(err.trim());
            }
            return null;
        }
        String jsonStr = new FormatJson(rc).format(track);
        RouteResolver.RouteData parsed = parseBRouterGeoJson(
                jsonStr, q.originLat, q.originLon, q.originName, q.viaLat, q.viaLon, q.viaName, q.hasVia,
                q.destLat, q.destLon, q.destName);
        if (parsed == null) return null;
        boolean hasExp = !strategy.avoidMotorways && RouteResolver.isExpresswayRoute(parsed);
        return parsed.withTags(strategy.tag, hasExp, false, "Offline");
    }

    static RouteResolver.RouteData parseBRouterGeoJson(
            String geoJsonStr,
            double oLat, double oLon, String originName,
            double viaLat, double viaLon, String viaName, boolean hasVia,
            double dLat, double dLon, String destName) throws Exception {
        JSONObject root = new JSONObject(geoJsonStr);
        JSONArray features = root.optJSONArray("features");
        if (features == null || features.length() == 0) return null;
        JSONObject feat = features.optJSONObject(0);
        if (feat == null) return null;
        JSONObject props = feat.optJSONObject("properties");
        JSONObject geom = feat.optJSONObject("geometry");
        if (props == null || geom == null) return null;

        JSONArray coords = geom.optJSONArray("coordinates");
        if (coords == null || coords.length() < 2) return null;
        int n = coords.length();
        double[] polyLats = new double[n];
        double[] polyLons = new double[n];
        for (int i = 0; i < n; i++) {
            JSONArray pt = coords.optJSONArray(i);
            if (pt == null || pt.length() < 2) continue;
            polyLons[i] = pt.optDouble(0);
            polyLats[i] = pt.optDouble(1);
        }

        double totalDist = parseDoubleSafe(props.optString("track-length", "0"), 0.0);
        double totalDur = parseDoubleSafe(props.optString("total-time", "0"), 0.0);

        List<MsgStreet> msgStreets = extractStreetNamesFromMessages(props.optJSONArray("messages"));
        List<RouteResolver.RouteStep> steps = new ArrayList<>();
        String firstStreet = lookupNearestStreet(msgStreets, polyLats, polyLons, 0, true);
        steps.add(new RouteResolver.RouteStep(
                "Xuất phát" + (!firstStreet.isEmpty() ? " • " + firstStreet : ""),
                firstStreet, 0.0, polyLats[0], polyLons[0], "depart", "", 0));

        JSONArray hints = props.optJSONArray("voicehints");
        if (hints != null) {
            for (int i = 0; i < hints.length(); i++) {
                JSONArray h = hints.optJSONArray(i);
                if (h == null || h.length() < 5) continue;
                int trackIdx = Math.max(0, Math.min(n - 1, h.optInt(0, 0)));
                int cmdIdx = h.optInt(1, 1);
                int exitNum = h.optInt(2, 0);
                double distNext = Math.max(0.0, h.optDouble(3, 0.0));
                String[] typeMod = mapBRouterJsonCmdToTypeModifier(cmdIdx);
                String mType = typeMod[0];
                String mMod = RouteResolver.alignModifierWithGeometry(
                        mType, typeMod[1], polyLats, polyLons, trackIdx);
                String street = lookupNearestStreet(msgStreets, polyLats, polyLons, trackIdx, false);
                String instr = buildVietnameseStepText(mType, mMod, exitNum, street, destName);
                // Attach segment distance to previous step so turn previews display distance TO that turn
                if (!steps.isEmpty()) {
                    RouteResolver.RouteStep prev = steps.get(steps.size() - 1);
                    double span = computePolylineSpan(polyLats, polyLons, prev.polyIdx, trackIdx);
                    steps.set(steps.size() - 1, new RouteResolver.RouteStep(
                            prev.instructionVi, prev.streetName, span > 0 ? span : prev.distanceMeters,
                            prev.lat, prev.lon, prev.maneuverType, prev.modifier, prev.polyIdx));
                }
                steps.add(new RouteResolver.RouteStep(
                        instr, street, distNext, polyLats[trackIdx], polyLons[trackIdx], mType, mMod, trackIdx));
            }
        }
        int lastIdx = n - 1;
        if (!steps.isEmpty()) {
            RouteResolver.RouteStep prev = steps.get(steps.size() - 1);
            double tail = computePolylineSpan(polyLats, polyLons, prev.polyIdx, lastIdx);
            if (tail > 0.0) {
                steps.set(steps.size() - 1, new RouteResolver.RouteStep(
                        prev.instructionVi, prev.streetName, tail,
                        prev.lat, prev.lon, prev.maneuverType, prev.modifier, prev.polyIdx));
            }
        }
        steps.add(new RouteResolver.RouteStep(
                destName != null && !destName.isEmpty() ? ("Đến: " + destName) : "Đã đến điểm đích",
                "", 0.0, polyLats[lastIdx], polyLons[lastIdx], "arrive", "", lastIdx));

        if (totalDist <= 0.0) {
            totalDist = computePolylineSpan(polyLats, polyLons, 0, lastIdx);
        }
        if (totalDur <= 0.0) {
            totalDur = totalDist / 11.5;
        }
        steps = RouteResolver.cleanSteps(steps, polyLats, polyLons);
        String roadSum = buildOfflineSummary(steps);
        return new RouteResolver.RouteData(
                originName, destName, viaName, roadSum,
                oLat, oLon, viaLat, viaLon, hasVia, dLat, dLon,
                totalDist, totalDur, polyLats, polyLons, steps);
    }

    static String[] mapBRouterJsonCmdToTypeModifier(int cmdIdx) {
        switch (cmdIdx) {
            case 2:
                return new String[]{"turn", "left"};
            case 3:
                return new String[]{"turn", "slight left"};
            case 4:
                return new String[]{"turn", "sharp left"};
            case 5:
                return new String[]{"turn", "right"};
            case 6:
                return new String[]{"turn", "slight right"};
            case 7:
                return new String[]{"turn", "sharp right"};
            case 8:
                return new String[]{"fork", "slight left"};
            case 9:
                return new String[]{"fork", "slight right"};
            case 10:
            case 11:
            case 15:
                return new String[]{"turn", "uturn"};
            case 13:
            case 14:
                return new String[]{"roundabout", ""};
            case 17:
                return new String[]{"off ramp", "left"};
            case 18:
                return new String[]{"off ramp", "right"};
            default:
                return new String[]{"continue", ""};
        }
    }

    private static String buildVietnameseStepText(
            String mType, String mMod, int exitNum, String street, String destName) {
        if ("roundabout".equals(mType)) {
            String base = exitNum > 0
                    ? ("Vào vòng xuyến, ra lối thứ " + exitNum)
                    : "Vào vòng xuyến";
            return !street.isEmpty() ? (base + " • " + street) : base;
        }
        String dir;
        if ("off ramp".equals(mType) || "fork".equals(mType)) {
            if ("left".equals(mMod)) dir = "Rẽ nhánh trái";
            else if ("right".equals(mMod)) dir = "Rẽ nhánh phải";
            else if ("slight left".equals(mMod)) dir = "Đi chếch trái";
            else if ("slight right".equals(mMod)) dir = "Đi chếch phải";
            else dir = "Đi thẳng";
        } else if ("uturn".equals(mMod)) {
            dir = "Quay đầu";
        } else if ("sharp right".equals(mMod)) {
            dir = "Quặt phải";
        } else if ("right".equals(mMod)) {
            dir = "Rẽ phải";
        } else if ("slight right".equals(mMod)) {
            dir = "Chếch phải";
        } else if ("sharp left".equals(mMod)) {
            dir = "Quặt trái";
        } else if ("left".equals(mMod)) {
            dir = "Rẽ trái";
        } else if ("slight left".equals(mMod)) {
            dir = "Chếch trái";
        } else {
            dir = "Đi thẳng";
        }
        return !street.isEmpty() ? (dir + " • " + street) : dir;
    }

    private static final class MsgStreet {
        final double lat;
        final double lon;
        final String street;

        MsgStreet(double lat, double lon, String street) {
            this.lat = lat;
            this.lon = lon;
            this.street = street;
        }
    }

    private static List<MsgStreet> extractStreetNamesFromMessages(JSONArray msgs) {
        List<MsgStreet> out = new ArrayList<>();
        if (msgs == null || msgs.length() < 2) return out;
        int wayTagCol = 9;
        JSONArray header = msgs.optJSONArray(0);
        if (header != null) {
            for (int c = 0; c < header.length(); c++) {
                if ("WayTags".equalsIgnoreCase(header.optString(c, ""))) {
                    wayTagCol = c;
                    break;
                }
            }
        }
        for (int r = 1; r < msgs.length(); r++) {
            JSONArray row = msgs.optJSONArray(r);
            if (row == null || row.length() <= wayTagCol) continue;
            double mLon = parseDoubleSafe(row.optString(0, "NaN"), Double.NaN) / 1_000_000.0;
            double mLat = parseDoubleSafe(row.optString(1, "NaN"), Double.NaN) / 1_000_000.0;
            if (Double.isNaN(mLat) || Double.isNaN(mLon)) continue;
            String nm = extractWayName(row.optString(wayTagCol, ""));
            if (!nm.isEmpty()) {
                out.add(new MsgStreet(mLat, mLon, nm));
            }
        }
        return out;
    }

    private static String extractWayName(String tags) {
        if (tags == null || tags.isEmpty()) return "";
        String[] parts = tags.split("\\s+");
        String refFallback = "";
        for (String p : parts) {
            if (p.startsWith("name=") && p.length() > 5) {
                return p.substring(5).replace('_', ' ').trim();
            }
            if (refFallback.isEmpty() && p.startsWith("ref=") && p.length() > 4) {
                refFallback = p.substring(4).replace('_', ' ').trim();
            }
        }
        return refFallback;
    }

    private static String lookupNearestStreet(
            List<MsgStreet> msgs, double[] lats, double[] lons, int trackIdx, boolean fromStart) {
        if (msgs == null || msgs.isEmpty() || lats == null || lats.length == 0) return "";
        int probeIdx = fromStart ? 0 : Math.min(lats.length - 1, trackIdx + 1);
        double qLat = lats[probeIdx];
        double qLon = lons[probeIdx];
        String best = "";
        double bestDist = 450.0;
        for (MsgStreet ms : msgs) {
            double d = RouteResolver.distanceMeters(qLat, qLon, ms.lat, ms.lon);
            if (d < bestDist) {
                bestDist = d;
                best = ms.street;
            }
        }
        return best;
    }

    private static double computePolylineSpan(double[] lats, double[] lons, int a, int b) {
        int n = Math.min(lats.length, lons.length);
        int lo = Math.max(0, Math.min(n - 1, a));
        int hi = Math.max(0, Math.min(n - 1, b));
        double sum = 0.0;
        for (int i = lo; i < hi; i++) {
            sum += RouteResolver.distanceMeters(lats[i], lons[i], lats[i + 1], lons[i + 1]);
        }
        return sum;
    }

    private static String buildOfflineSummary(List<RouteResolver.RouteStep> steps) {
        String sum = RouteResolver.summarizeMajorCorridorStreets(steps);
        return (sum != null && !sum.isEmpty() && !"Đường tối ưu".equals(sum))
                ? sum
                : RouteResolver.NO_OFFLINE_SUMMARY;
    }

    private static OsmNodeNamed makeWaypoint(double lat, double lon, String name, byte wptType) {
        OsmNodeNamed node = new OsmNodeNamed();
        node.ilat = (int) Math.round(lat * 1_000_000.0) + 90_000_000;
        node.ilon = (int) Math.round(lon * 1_000_000.0) + 180_000_000;
        node.name = name != null ? name : "Point";
        node.wpttype = wptType;
        return node;
    }

    private static double parseDoubleSafe(String s, double def) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Throwable ignored) {
            return def;
        }
    }
}
