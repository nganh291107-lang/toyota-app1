package com.car.kitkatlauncher;

import org.junit.Test;
import org.mapsforge.core.model.Tag;
import org.mapsforge.map.reader.MapFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.GZIPInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for offline OSM/Overpass speed limit parsing, honest SpeedLimitInfo priority,
 * Mapsforge tag extraction, and fast off-route reroute detection.
 */
public class OfflineSpeedRerouteTest {

    @Test
    public void osmMaxspeedAndMapsforgeTagParsing() {
        assertEquals(50, TrafficAlertStore.parseSpeedLimitValue("50"));
        assertEquals(60, TrafficAlertStore.parseSpeedLimitValue("60 km/h"));
        assertEquals(50, TrafficAlertStore.parseSpeedLimitValue("VN:urban"));
        assertEquals(80, TrafficAlertStore.parseSpeedLimitValue("VN:rural"));
        assertEquals(100, TrafficAlertStore.parseSpeedLimitValue("VN:motorway"));
        assertEquals(48, TrafficAlertStore.parseSpeedLimitValue("30 mph"));
        assertEquals(0, TrafficAlertStore.parseSpeedLimitValue("none"));
        assertEquals(0, TrafficAlertStore.parseSpeedLimitValue("signals"));

        assertEquals(50, TrafficAlertStore.parseTrafficSignSpeedLimit("VN:P.127[50]"));
        assertEquals(60, TrafficAlertStore.parseTrafficSignSpeedLimit("VN:P.127(60)"));
        assertEquals(80, TrafficAlertStore.parseTrafficSignSpeedLimit("DE:274-80"));

        List<Tag> explicitTags = Arrays.asList(
                new Tag("highway", "primary"),
                new Tag("name", "Đại lộ Thăng Long"),
                new Tag("maxspeed", "80 km/h")
        );
        assertEquals(80, OfflineVectorTileProvider.extractExplicitMaxSpeed(explicitTags));

        List<Tag> forwardTags = Arrays.asList(
                new Tag("highway", "trunk"),
                new Tag("maxspeed:forward", "VN:rural")
        );
        assertEquals(80, OfflineVectorTileProvider.extractExplicitMaxSpeed(forwardTags));

        List<Tag> noMaxspeedTags = Arrays.asList(
                new Tag("highway", "primary"),
                new Tag("name", "Phố Huế")
        );
        assertEquals(0, OfflineVectorTileProvider.extractExplicitMaxSpeed(noMaxspeedTags));
        assertTrue(OfflineVectorTileProvider.isDrivableCarHighway("primary"));
        assertFalse(OfflineVectorTileProvider.isDrivableCarHighway("footway"));
    }

    @Test
    public void overpassJsonParsingSupportsWayGeometryNodeMaxspeedAndCameras() {
        String query = TrafficAlertStore.buildOverpassMaxspeedQuery(21.0285, 105.8542, 12000);
        assertTrue(query.contains("way[\"maxspeed\"](around:12000,21.0285,105.8542)"));
        assertTrue(query.contains("node[\"maxspeed\"](around:12000,21.0285,105.8542)"));
        assertTrue(query.contains("node[\"highway\"=\"speed_camera\"](around:12000,21.0285,105.8542)"));

        String json = "{"
                + "\"elements\":["
                + "  {\"type\":\"node\",\"lat\":21.0285,\"lon\":105.8542,\"tags\":{\"maxspeed\":\"50\",\"name\":\"Phố Huế\"}},"
                + "  {\"type\":\"node\",\"lat\":21.0295,\"lon\":105.8542,\"tags\":{\"highway\":\"speed_camera\",\"maxspeed\":\"50\",\"name\":\"Cam Ngã Tư\"}},"
                + "  {\"type\":\"way\",\"center\":{\"lat\":21.0400,\"lon\":105.8600},"
                + "    \"geometry\":[{\"lat\":21.0360,\"lon\":105.8600},{\"lat\":21.0390,\"lon\":105.8600},{\"lat\":21.0420,\"lon\":105.8600}],"
                + "    \"tags\":{\"highway\":\"trunk\",\"maxspeed\":\"80 km/h\",\"ref\":\"QL5\"}}"
                + "]}";

        List<TrafficAlertStore.TrafficItem> items = TrafficAlertStore.parseOverpassJson(json);
        // 1 node[maxspeed] + 1 speed_camera + 3 sampled points along 660m way geometry
        assertEquals(5, items.size());

        TrafficAlertStore.TrafficItem nodeSpeed = items.get(0);
        assertEquals(TrafficAlertStore.KIND_SPEED_LIMIT, nodeSpeed.kind);
        assertEquals(50, nodeSpeed.speedLimitKmh);
        assertEquals("Phố Huế", nodeSpeed.label);

        TrafficAlertStore.TrafficItem cam = items.get(1);
        assertEquals(TrafficAlertStore.KIND_CAMERA, cam.kind);
        assertEquals(50, cam.speedLimitKmh);

        TrafficAlertStore.TrafficItem waySample = items.get(2);
        assertEquals(TrafficAlertStore.KIND_SPEED_LIMIT, waySample.kind);
        assertEquals(80, waySample.speedLimitKmh);
        assertEquals("QL5", waySample.label);
    }

    @Test
    public void speedLimitInfoPriorityAndHonestyAreStrict() {
        double lat = 21.0285;
        double lon = 105.8542;

        TrafficAlertStore.TrafficItem cachedOverpassLimit = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_SPEED_LIMIT, 21.0287, 105.8542, 50, "Phố Huế", "osm");
        TrafficAlertStore.TrafficItem nearbyCamera = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_CAMERA, 21.0300, 105.8542, 60, "Camera tốc độ", "osm");
        List<TrafficAlertStore.TrafficItem> sqliteItems = Arrays.asList(cachedOverpassLimit, nearbyCamera);

        // Priority 1: .map explicit OSM maxspeed wins over Overpass cache & highway default
        OfflineVectorTileProvider.RoadWayMatch explicitMapWay = new OfflineVectorTileProvider.RoadWayMatch(
                "Phố Huế", "primary", 40, 60, 6.0);
        TrafficAlertStore.SpeedLimitInfo p1 = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, explicitMapWay, sqliteItems, true);
        assertEquals(40, p1.limitKmh);
        assertTrue(p1.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_MAP_MAXSPEED, p1.source);
        assertEquals("Phố Huế", p1.roadName);
        assertEquals(60, p1.cameraLimitKmh);
        assertTrue(p1.nearestCameraDistM > 100 && p1.nearestCameraDistM < 250);

        // Priority 2: Overpass cache wins when .map way has NO explicit maxspeed tag
        OfflineVectorTileProvider.RoadWayMatch untaggedMapWay = new OfflineVectorTileProvider.RoadWayMatch(
                "Phố Huế", "primary", 0, 60, 5.0);
        TrafficAlertStore.SpeedLimitInfo p2 = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, untaggedMapWay, sqliteItems, true);
        assertEquals(50, p2.limitKmh);
        assertTrue(p2.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_OVERPASS_CACHE, p2.source);
        assertEquals("Phố Huế", p2.roadName);

        // Priority 3 (honest unknown): without inference flag, untagged road + empty cache returns 0
        TrafficAlertStore.SpeedLimitInfo honestEmpty = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, untaggedMapWay, Collections.<TrafficAlertStore.TrafficItem>emptyList(), false);
        assertEquals(0, honestEmpty.limitKmh);
        assertFalse(honestEmpty.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_NONE, honestEmpty.source);
        assertEquals("Phố Huế", honestEmpty.roadName);
        assertEquals(-1, honestEmpty.nearestCameraDistM);
        assertEquals(0, honestEmpty.cameraLimitKmh);

        // Priority 3 (explicit caller request): TT 38/2024 inferred default is clearly marked unverified
        TrafficAlertStore.SpeedLimitInfo inferred = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, untaggedMapWay, Collections.<TrafficAlertStore.TrafficItem>emptyList(), true);
        assertEquals(50, inferred.limitKmh);
        assertFalse(inferred.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_TT38_URBAN_2WAY, inferred.source);

        OfflineVectorTileProvider.RoadWayMatch untaggedDualWay = new OfflineVectorTileProvider.RoadWayMatch(
                "Đường Quang Trung", "primary", 0, 60, 4.0, true, "", true);
        TrafficAlertStore.SpeedLimitInfo inferredDual = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.57734, 105.81461, untaggedDualWay, Collections.<TrafficAlertStore.TrafficItem>emptyList(), true);
        assertEquals(60, inferredDual.limitKmh);
        assertFalse(inferredDual.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_TT38_URBAN_DUAL, inferredDual.source);
    }

    @Test
    public void fastOffRouteRerouteTriggersQuicklyForTurnsAndIgnoresSingleGpsJump() {
        double base = 44.0;
        double forkThresh = RouteResolver.computeEffectiveOffRouteThresholdMeters(base, 22, 45f);
        double turnThresh = RouteResolver.computeEffectiveOffRouteThresholdMeters(base, 22, 90f);
        double uturnThresh = RouteResolver.computeEffectiveOffRouteThresholdMeters(base, 22, 140f);
        double straightThresh = RouteResolver.computeEffectiveOffRouteThresholdMeters(base, 22, 5f);

        assertEquals(35.0, forkThresh, 0.01);
        assertEquals(32.0, turnThresh, 0.01);
        assertEquals(26.0, uturnThresh, 0.01);
        assertEquals(44.0, straightThresh, 0.01);

        // 1-sample stationary or single GPS jump MUST NOT trigger reroute
        assertFalse(RouteResolver.shouldTriggerAutoReroute(
                true, false, 48.0, turnThresh, base, 25.0, 0L, 1, 22, 8000L, 5500L, 900.0, false));

        // Duplicate 100ms provider callback with 1m move MUST NOT trigger reroute
        assertFalse(RouteResolver.shouldTriggerAutoReroute(
                true, false, 34.0, turnThresh, base, 1.0, 100L, 2, 18, 8000L, 5500L, 900.0, false));

        // Stationary GPS drift at traffic light (speed=2 km/h, moved=3m) MUST NOT trigger reroute
        assertFalse(RouteResolver.shouldTriggerAutoReroute(
                true, false, 36.0, turnThresh, base, 3.0, 2000L, 3, 2, 8000L, 5500L, 900.0, false));

        // Real turn onto different road: 2 consecutive moving fixes (~1s, 36m off-route) triggers fast reroute
        assertTrue(RouteResolver.shouldTriggerAutoReroute(
                true, false, 36.0, turnThresh, base, 7.0, 1000L, 2, 22, 8000L, 5500L, 900.0, false));

        // Real turn moving >= 12m between two fixes triggers fast reroute even under 1s
        assertTrue(RouteResolver.shouldTriggerAutoReroute(
                true, false, 34.0, turnThresh, base, 14.0, 850L, 2, 28, 8000L, 5500L, 900.0, false));

        // U-turn / wrong ramp (>26m) with 2 moving fixes & >= 20m moved away triggers immediately
        assertTrue(RouteResolver.shouldTriggerAutoReroute(
                true, false, 29.0, uturnThresh, base, 21.0, 1000L, 2, 25, 8000L, 5500L, 900.0, false));

        // Respects previewVisible, cooldown, and near-destination guards
        assertFalse(RouteResolver.shouldTriggerAutoReroute(
                true, true, 50.0, turnThresh, base, 25.0, 2000L, 3, 30, 8000L, 5500L, 900.0, false));
        assertFalse(RouteResolver.shouldTriggerAutoReroute(
                true, false, 50.0, turnThresh, base, 25.0, 2000L, 3, 30, 2000L, 5500L, 900.0, false));
        assertFalse(RouteResolver.shouldTriggerAutoReroute(
                true, false, 50.0, turnThresh, base, 25.0, 2000L, 3, 30, 8000L, 5500L, 60.0, false));
    }

    @Test
    public void bundledVietnamOsmAssetLoadsAndResolvesHanoiHcmcAndPriority() throws Exception {
        File assetFile = findBundledVnAssetFile();
        assertTrue("offline_vn_speed_limits.tsv.gz must exist in app/speed-data", assetFile.isFile());
        assertTrue("Asset should be non-empty", assetFile.length() > 50_000L);
        assertTrue("Asset should stay compact under 2.5 MB", assetFile.length() <= 2_621_440L);

        TrafficAlertStore.BundledVnSpeedIndex index;
        try (FileInputStream fis = new FileInputStream(assetFile)) {
            index = TrafficAlertStore.loadBundledVnIndexFromAutoStream(fis);
        }
        assertNotNull(index);
        assertTrue("Expected > 5000 real Vietnam points, got " + index.size(), index.size() > 5000);
        assertTrue("Expected nationwide grid cells, got " + index.getCellCount(), index.getCellCount() > 500);
        assertTrue("Expected thousands of road names, got " + index.getUniqueRoadNameCount(),
                index.getUniqueRoadNameCount() > 500);

        // Verify auto-stream also loads plain UTF-8 TSV stream (as extracted by aapt2 in APK assets/)
        TrafficAlertStore.BundledVnSpeedIndex plainIndex;
        try (GZIPInputStream gis = new GZIPInputStream(new FileInputStream(assetFile))) {
            plainIndex = TrafficAlertStore.loadBundledVnIndexFromAutoStream(gis);
        }
        assertNotNull(plainIndex);
        assertEquals(index.size(), plainIndex.size());

        // 1) BlueStacks Hanoi test area (21.027764, 105.834160 — Cát Linh / Tôn Đức Thắng / Quốc Tử Giám)
        TrafficAlertStore.SpeedLimitInfo bsInfo = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.027764, 105.834160, null, Collections.<TrafficAlertStore.TrafficItem>emptyList(), index, false);
        assertTrue(bsInfo.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, bsInfo.source);
        assertTrue(bsInfo.limitKmh == 50 || bsInfo.limitKmh == 60);
        assertFalse(bsInfo.roadName.isEmpty());

        // Prefer matching road name when .map identifies Phố Quốc Tử Giám without explicit maxspeed
        OfflineVectorTileProvider.RoadWayMatch quocTuGiamWay = new OfflineVectorTileProvider.RoadWayMatch(
                "Phố Quốc Tử Giám", "tertiary", 0, 50, 6.0);
        TrafficAlertStore.SpeedLimitInfo qtgInfo = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.027764, 105.834160, quocTuGiamWay,
                Collections.<TrafficAlertStore.TrafficItem>emptyList(), index, true);
        assertEquals(50, qtgInfo.limitKmh);
        assertTrue(qtgInfo.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, qtgInfo.source);
        assertEquals("Phố Quốc Tử Giám", qtgInfo.roadName);

        // 2) Hanoi Phố Huế (60 km/h) & Đại lộ Thăng Long (100 km/h)
        TrafficAlertStore.SpeedLimitInfo phoHueInfo = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.01068, 105.85156, null, Collections.<TrafficAlertStore.TrafficItem>emptyList(), index, false);
        assertEquals(60, phoHueInfo.limitKmh);
        assertTrue(phoHueInfo.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, phoHueInfo.source);
        assertTrue(phoHueInfo.roadName.contains("Huế"));

        TrafficAlertStore.SpeedLimitInfo thangLongInfo = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.00218, 105.78479,
                new OfflineVectorTileProvider.RoadWayMatch("Đại lộ Thăng Long", "trunk", 0, 80, 4.0),
                Collections.<TrafficAlertStore.TrafficItem>emptyList(), index, true);
        assertEquals(100, thangLongInfo.limitKmh);
        assertTrue(thangLongInfo.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, thangLongInfo.source);

        // 3) HCMC Mai Chí Thọ (60 km/h)
        TrafficAlertStore.SpeedLimitInfo hcmcInfo = TrafficAlertStore.resolveSpeedLimitFromSources(
                10.77045, 106.71292,
                new OfflineVectorTileProvider.RoadWayMatch("Mai Chí Thọ", "primary", 0, 60, 4.0),
                Collections.<TrafficAlertStore.TrafficItem>emptyList(), index, true);
        assertEquals(60, hcmcInfo.limitKmh);
        assertTrue(hcmcInfo.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, hcmcInfo.source);

        // 4) Strict priority: .map explicit > SQLite Overpass cache > Bundled VN OSM
        OfflineVectorTileProvider.RoadWayMatch explicitMapWay = new OfflineVectorTileProvider.RoadWayMatch(
                "Phố Huế", "secondary", 40, 60, 5.0);
        TrafficAlertStore.TrafficItem overpassItem = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_SPEED_LIMIT, 21.01070, 105.85156, 50, "Phố Huế", "osm");
        TrafficAlertStore.SpeedLimitInfo p1 = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.01068, 105.85156, explicitMapWay, Collections.singletonList(overpassItem), index, true);
        assertEquals(40, p1.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_MAP_MAXSPEED, p1.source);

        TrafficAlertStore.SpeedLimitInfo p2 = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.01068, 105.85156,
                new OfflineVectorTileProvider.RoadWayMatch("Phố Huế", "secondary", 0, 60, 5.0),
                Collections.singletonList(overpassItem), index, true);
        assertEquals(50, p2.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_OVERPASS_CACHE, p2.source);

        // 5) Honest unknown in open sea (no fabricated limits!)
        TrafficAlertStore.SpeedLimitInfo seaInfo = TrafficAlertStore.resolveSpeedLimitFromSources(
                10.00000, 108.50000, null, Collections.<TrafficAlertStore.TrafficItem>emptyList(), index, false);
        assertEquals(0, seaInfo.limitKmh);
        assertFalse(seaInfo.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_NONE, seaInfo.source);
        assertEquals(-1, seaInfo.nearestCameraDistM);

        // 6) Bundled KIND_CAMERA resolution (~155m from real Bien Hoa camera at 10.95609, 106.81294)
        TrafficAlertStore.SpeedLimitInfo camInfo = TrafficAlertStore.resolveSpeedLimitFromSources(
                10.95750, 106.81294, null, Collections.<TrafficAlertStore.TrafficItem>emptyList(), index, false);
        assertTrue("Expected camera within 100..250m, got " + camInfo.nearestCameraDistM,
                camInfo.nearestCameraDistM >= 100 && camInfo.nearestCameraDistM <= 250);
        assertEquals(60, camInfo.cameraLimitKmh);

        List<TrafficAlertStore.TrafficItem> nearbyOverlay = new ArrayList<>();
        index.queryNearbyInto(10.95750, 106.81294, 1500.0, 20, nearbyOverlay);
        boolean foundCamOverlay = false;
        for (TrafficAlertStore.TrafficItem it : nearbyOverlay) {
            if (it.kind == TrafficAlertStore.KIND_CAMERA) {
                foundCamOverlay = true;
                break;
            }
        }
        assertTrue("Expected bundled camera in nearby map overlay query", foundCamOverlay);

        // 7) Bundled TSV parser supports both S/C 5-column format and legacy numeric format
        TrafficAlertStore.TrafficItem parsedSpeed = TrafficAlertStore.parseBundledTsvLine(
                "21.01068\t105.85156\tS\t60\tPhố Huế");
        assertNotNull(parsedSpeed);
        assertEquals(TrafficAlertStore.KIND_SPEED_LIMIT, parsedSpeed.kind);
        assertEquals(60, parsedSpeed.speedLimitKmh);
        assertEquals("Phố Huế", parsedSpeed.label);

        TrafficAlertStore.TrafficItem parsedCam = TrafficAlertStore.parseBundledTsvLine(
                "10.95609\t106.81294\tC\t60\t");
        assertNotNull(parsedCam);
        assertEquals(TrafficAlertStore.KIND_CAMERA, parsedCam.kind);
        assertEquals(60, parsedCam.speedLimitKmh);
    }

    @Test
    public void tonDucThangAndCatLinhHaveZeroFlickerWithHeadingAndStabilityFilter() throws Exception {
        File assetFile = findBundledVnAssetFile();
        assertTrue("offline_vn_speed_limits.tsv.gz must exist in app/speed-data", assetFile.isFile());
        TrafficAlertStore.BundledVnSpeedIndex index;
        try (FileInputStream fis = new FileInputStream(assetFile)) {
            index = TrafficAlertStore.loadBundledVnIndexFromAutoStream(fis);
        }
        assertNotNull(index);

        // 1) Drive north along Phố Tôn Đức Thắng (21.01911..21.02644, bearing ~23 deg)
        double[][] tonDucThangPts = new double[][]{
                {21.01911, 105.83024},
                {21.01931, 105.83033},
                {21.01979, 105.83055},
                {21.02016, 105.83072},
                {21.02088, 105.83106},
                {21.02103, 105.83105},
                {21.02136, 105.83129},
                {21.02151, 105.83127},
                {21.02184, 105.83150},
                {21.02199, 105.83149},
                {21.02247, 105.83171},
                {21.02295, 105.83193},
                {21.02351, 105.83227},
                {21.02430, 105.83255},
                {21.02478, 105.83277},
                {21.02526, 105.83299},
                {21.02599, 105.83332},
                {21.02644, 105.83361}
        };

        TrafficAlertStore.SpeedLimitStabilityFilter filter = new TrafficAlertStore.SpeedLimitStabilityFilter();
        List<Integer> rawTdtLimits = new ArrayList<>();
        List<Integer> tdtLimits = new ArrayList<>();
        long uptimeMs = 1_000L;
        String activeRoad = "";
        for (int i = 0; i < tonDucThangPts.length; i++) {
            double lat = tonDucThangPts[i][0];
            double lon = tonDucThangPts[i][1];
            if (i > 0) {
                double stepM = RouteResolver.distanceMeters(
                        tonDucThangPts[i - 1][0], tonDucThangPts[i - 1][1], lat, lon);
                uptimeMs += Math.max(1800L, Math.round((stepM / 13.8) * 1000.0));
            }
            TrafficAlertStore.SpeedLimitInfo raw = TrafficAlertStore.resolveSpeedLimitFromSources(
                    lat, lon, null, Collections.<TrafficAlertStore.TrafficItem>emptyList(),
                    index, 23f, activeRoad, false);
            if (rawTdtLimits.isEmpty() || rawTdtLimits.get(rawTdtLimits.size() - 1) != raw.limitKmh) {
                rawTdtLimits.add(raw.limitKmh);
            }
            TrafficAlertStore.SpeedLimitInfo stabilized = filter.update(raw, lat, lon, uptimeMs);
            assertTrue("Expected positive limit on Phố Tôn Đức Thắng at idx " + i, stabilized.limitKmh > 0);
            if (!stabilized.roadName.isEmpty()) {
                activeRoad = stabilized.roadName;
            }
            if (tdtLimits.isEmpty() || tdtLimits.get(tdtLimits.size() - 1) != stabilized.limitKmh) {
                tdtLimits.add(stabilized.limitKmh);
            }
        }
        assertFalse("Raw BundledVnSpeedIndex must never flicker 50 -> 60 -> 50 on Phố Tôn Đức Thắng: " + rawTdtLimits,
                containsPattern506050(rawTdtLimits));
        assertFalse("Must never flicker 50 -> 60 -> 50 on Phố Tôn Đức Thắng: " + tdtLimits,
                containsPattern506050(tdtLimits));
        assertEquals("Should finish Phố Tôn Đức Thắng northbound on 60 km/h zone",
                60, (int) tdtLimits.get(tdtLimits.size() - 1));

        // 2) Turn onto Phố Cát Linh heading WNW (21.02775..21.02954, bearing ~293 deg)
        double[][] catLinhPts = new double[][]{
                {21.02775, 105.83413},
                {21.02802, 105.83368},
                {21.02822, 105.83318},
                {21.02832, 105.83270},
                {21.02858, 105.83228},
                {21.02867, 105.83180},
                {21.02897, 105.83079},
                {21.02907, 105.83024},
                {21.02912, 105.82996},
                {21.02922, 105.82944},
                {21.02932, 105.82890},
                {21.02945, 105.82816},
                {21.02954, 105.82762}
        };
        filter.reset();
        activeRoad = "";
        List<Integer> catLinhLimits = new ArrayList<>();
        for (int i = 0; i < catLinhPts.length; i++) {
            double lat = catLinhPts[i][0];
            double lon = catLinhPts[i][1];
            if (i > 0) {
                double stepM = RouteResolver.distanceMeters(
                        catLinhPts[i - 1][0], catLinhPts[i - 1][1], lat, lon);
                uptimeMs += Math.max(1800L, Math.round((stepM / 13.8) * 1000.0));
            }
            TrafficAlertStore.SpeedLimitInfo raw = TrafficAlertStore.resolveSpeedLimitFromSources(
                    lat, lon, null, Collections.<TrafficAlertStore.TrafficItem>emptyList(),
                    index, 293f, activeRoad, false);
            TrafficAlertStore.SpeedLimitInfo stabilized = filter.update(raw, lat, lon, uptimeMs);
            assertTrue("Expected positive limit on Phố Cát Linh at idx " + i, stabilized.limitKmh > 0);
            if (!stabilized.roadName.isEmpty()) {
                activeRoad = stabilized.roadName;
            }
            if (catLinhLimits.isEmpty() || catLinhLimits.get(catLinhLimits.size() - 1) != stabilized.limitKmh) {
                catLinhLimits.add(stabilized.limitKmh);
            }
        }
        assertFalse("Must never flicker 50 -> 60 -> 50 on Phố Cát Linh: " + catLinhLimits,
                containsPattern506050(catLinhLimits));
        assertFalse("Must never flicker 60 -> 50 -> 60 on Phố Cát Linh: " + catLinhLimits,
                containsPattern605060(catLinhLimits));
        assertEquals("Phố Cát Linh starts at 60 km/h", 60, (int) catLinhLimits.get(0));
    }

    @Test
    public void sqliteOverpassSideStreet150mAwayDoesNotOverrideCurrentRoad() throws Exception {
        File assetFile = findBundledVnAssetFile();
        assertNotNull(assetFile);
        TrafficAlertStore.BundledVnSpeedIndex index;
        try (FileInputStream fis = new FileInputStream(assetFile)) {
            index = TrafficAlertStore.loadBundledVnIndexFromAutoStream(fis);
        }
        assertNotNull(index);

        // Current car at Phố Huế (21.01068, 105.85156 = 60 km/h in bundled OSM)
        // Side-street Overpass node ~150m away (21.01068, 105.85300) with speed 50
        TrafficAlertStore.TrafficItem distantSideStreet = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_SPEED_LIMIT, 21.01068, 105.85300, 50, "Ngõ Đoàn Kết", "osm");
        double sideDist = RouteResolver.distanceMeters(21.01068, 105.85156, 21.01068, 105.85300);
        assertTrue("Expected ~150m test separation, got " + sideDist, sideDist > 135.0 && sideDist < 170.0);

        TrafficAlertStore.SpeedLimitInfo res = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.01068, 105.85156, null, Collections.singletonList(distantSideStreet), index, true);
        assertEquals(60, res.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, res.source);

        // Even a closer 45m side-street Overpass node with different name must not hijack 0m Phố Huế
        TrafficAlertStore.TrafficItem closeSideStreet = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_SPEED_LIMIT, 21.01068, 105.85199, 50, "Ngõ Đoàn Kết", "osm");
        TrafficAlertStore.SpeedLimitInfo resCloseSide = TrafficAlertStore.resolveSpeedLimitFromSources(
                21.01068, 105.85156,
                new OfflineVectorTileProvider.RoadWayMatch("Phố Huế", "secondary", 0, 60, 4.0),
                Collections.singletonList(closeSideStreet), index, true);
        assertEquals(60, resCloseSide.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, resCloseSide.source);
    }

    @Test
    public void optionalSixColumnTsvAndStabilityFilterRulesWorkStrictly() throws Exception {
        String tsv = ""
                + "21.02136\t105.83129\tS\t50\tPhố Tôn Đức Thắng\t23\n"
                + "21.02145\t105.83133\tS\t50\tPhố Tôn Đức Thắng\t23\n"
                + "21.02136\t105.83127\tS\t60\tPhố Tôn Đức Thắng\t203\n"
                + "21.01068\t105.85156\tS\t60\tPhố Huế\n";
        TrafficAlertStore.BundledVnSpeedIndex idx = TrafficAlertStore.loadBundledVnIndexFromTsvStream(
                new ByteArrayInputStream(tsv.getBytes(StandardCharsets.UTF_8)));
        assertNotNull(idx);
        assertEquals(4, idx.size());

        // Driving north (23 deg) selects 50 even when standing right on southbound 60 point
        TrafficAlertStore.BundledVnSpeedIndex.MatchResult north =
                idx.queryMatch(21.02136, 105.83127, "", 23f, 55.0, 600.0);
        assertEquals(50, north.limitKmh);

        // Driving south (203 deg) selects 60
        TrafficAlertStore.BundledVnSpeedIndex.MatchResult south =
                idx.queryMatch(21.02136, 105.83129, "", 203f, 55.0, 600.0);
        assertEquals(60, south.limitKmh);

        // Backward-compatible 5-column row works cleanly
        TrafficAlertStore.BundledVnSpeedIndex.MatchResult hue =
                idx.queryMatch(21.01068, 105.85156, "", Float.NaN, 55.0, 600.0);
        assertEquals(60, hue.limitKmh);
        assertEquals("Phố Huế", hue.roadName);

        // 6-column line in parseBundledTsvLine must not leak bearing into label
        TrafficAlertStore.TrafficItem parsed6 = TrafficAlertStore.parseBundledTsvLine(
                "21.02136\t105.83129\tS\t50\tPhố Tôn Đức Thắng\t23");
        assertNotNull(parsed6);
        assertEquals(50, parsed6.speedLimitKmh);
        assertEquals("Phố Tôn Đức Thắng", parsed6.label);

        // Alley must not falsely match main street name
        assertFalse(TrafficAlertStore.roadNamesLooselyMatch("Phố Cát Linh", "Ngõ 20 Phố Cát Linh"));
        assertTrue(TrafficAlertStore.roadNamesLooselyMatch("Phố Huế", "Huế"));

        // Hysteresis filter rules: same-road requires >=2 updates AND (>=4000ms OR >=80m)
        TrafficAlertStore.SpeedLimitStabilityFilter filter = new TrafficAlertStore.SpeedLimitStabilityFilter();
        TrafficAlertStore.SpeedLimitInfo initial60 = new TrafficAlertStore.SpeedLimitInfo(
                60, "Phố Tôn Đức Thắng", TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, true, 0, -1);
        TrafficAlertStore.SpeedLimitInfo cand50 = new TrafficAlertStore.SpeedLimitInfo(
                50, "Phố Tôn Đức Thắng", TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, true, 0, -1);

        assertEquals(60, filter.update(initial60, 21.02100, 105.83110, 1000L).limitKmh);
        // 1st 50 fix -> held at 60
        assertEquals(60, filter.update(cand50, 21.02110, 105.83115, 2000L).limitKmh);
        // 2nd 50 fix after only 1500ms & ~22m -> STILL held at 60
        assertEquals(60, filter.update(cand50, 21.02130, 105.83124, 3500L).limitKmh);
        // 3rd 50 fix at +4200ms (>= 4000ms since candidate started) -> commits 50
        assertEquals(50, filter.update(cand50, 21.02145, 105.83131, 6200L).limitKmh);

        // Road change commits quickly (>= 2 fixes) within < 500m
        TrafficAlertStore.SpeedLimitInfo catLinh60 = new TrafficAlertStore.SpeedLimitInfo(
                60, "Phố Cát Linh", TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, true, 0, -1);
        filter.reset();
        assertEquals(50, filter.update(cand50, 21.02750, 105.83400, 1000L).limitKmh);
        assertEquals(50, filter.update(catLinh60, 21.02775, 105.83413, 2000L).limitKmh);
        assertEquals(60, filter.update(catLinh60, 21.02785, 105.83417, 3000L).limitKmh);

        // Large GPS jump (> 500m) resets stability filter and commits new road limit immediately
        TrafficAlertStore.SpeedLimitInfo far40 = new TrafficAlertStore.SpeedLimitInfo(
                40, "Đường Láng", TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, true, 0, -1);
        assertEquals(40, filter.update(far40, 21.01500, 105.81000, 4000L).limitKmh);
    }

    @Test
    public void realVietnamMapUrbanZoneAndTT38Integration() throws Exception {
        File mapFile = new File("C:\\oto\\vietnam.map");
        if (!mapFile.isFile()) {
            return; // Graceful skip on CI environments without external 291 MB vietnam.map
        }
        MapFile mf = new MapFile(mapFile);
        try {
            // Urban coordinates MUST detect urbanZone = true
            double[][] urbanCoords = new double[][]{
                    {21.5844, 105.8228},   // Đường Quang Trung (Thái Nguyên)
                    {21.57734, 105.81461}, // Đường Quang Trung oneway divided section
                    {21.59234, 105.83414}, // Đường Hoàng Văn Thụ
                    {21.58877, 105.82821}, // Đường Lương Ngọc Quyến
                    {21.59758, 105.83439}, // Đường Bắc Sơn
                    {21.57646, 105.83316}, // Đường Việt Bắc
                    {21.57692, 105.84972}, // Đường Cách Mạng Tháng Tám
                    {21.4665, 105.8482},   // TP. Sông Công
                    {21.01068, 105.85156}, // Hà Nội Phố Huế
                    {10.77045, 106.71292}  // TP.HCM Mai Chí Thọ
            };
            for (double[] c : urbanCoords) {
                OfflineVectorTileProvider.RoadWayMatch m =
                        OfflineVectorTileProvider.queryWayMatchOnMapFile(mf, c[0], c[1]);
                assertNotNull("Expected way match at " + c[0] + "," + c[1], m);
                assertTrue("Expected urbanZone=true at " + c[0] + "," + c[1] + " (" + m.roadName + ")",
                        m.urbanZone);
            }

            // Specific TT 38/2024 spot checks on real Thái Nguyên streets
            OfflineVectorTileProvider.RoadWayMatch qtDual =
                    OfflineVectorTileProvider.queryWayMatchOnMapFile(mf, 21.57734, 105.81461);
            assertNotNull(qtDual);
            assertTrue(qtDual.roadName.contains("Quang Trung"));
            assertTrue(qtDual.oneWay);
            TrafficAlertStore.SpeedLimitInfo qtInfo = TrafficAlertStore.resolveSpeedLimitFromSources(
                    21.57734, 105.81461, qtDual, Collections.<TrafficAlertStore.TrafficItem>emptyList(), true);
            assertEquals(60, qtInfo.limitKmh);
            assertEquals(TrafficAlertStore.SOURCE_TT38_URBAN_DUAL, qtInfo.source);

            OfflineVectorTileProvider.RoadWayMatch vb2Way =
                    OfflineVectorTileProvider.queryWayMatchOnMapFile(mf, 21.57646, 105.83316);
            assertNotNull(vb2Way);
            assertTrue(vb2Way.roadName.contains("Việt Bắc"));
            assertFalse(vb2Way.oneWay);
            assertEquals(50, TrafficAlertStore.inferVietnamSpeedLimitTT38(vb2Way).limitKmh);

            // Rural coordinates (including post-2025 place=town rural Xã traps!) MUST detect urbanZone = false
            double[][] ruralCoords = new double[][]{
                    {21.53915, 105.77524}, // Tân Cương (place=town rural Xã trap)
                    {21.6467, 105.7569},   // Vô Tranh (place=town rural Xã trap)
                    {21.7300, 105.7300},   // Phú Lương QL.3
                    {21.3500, 105.8600},   // CT.07 rural Phổ Yên
                    {20.3800, 105.9200}    // QL.1A rural Hà Nam
            };
            for (double[] c : ruralCoords) {
                OfflineVectorTileProvider.RoadWayMatch m =
                        OfflineVectorTileProvider.queryWayMatchOnMapFile(mf, c[0], c[1]);
                assertNotNull("Expected way match at rural " + c[0] + "," + c[1], m);
                assertFalse("Expected urbanZone=false at rural " + c[0] + "," + c[1] + " (" + m.roadName + ")",
                        m.urbanZone);
            }

        // QL.1A rural Hà Nam oneway=yes -> 90 km/h (tt38_rural_dual)
        OfflineVectorTileProvider.RoadWayMatch ql1a =
                OfflineVectorTileProvider.queryWayMatchOnMapFile(mf, 20.3800, 105.9200);
        assertNotNull(ql1a);
        assertEquals("QL.1", ql1a.roadRef);
        assertTrue(ql1a.oneWay);
        assertFalse(ql1a.urbanZone);
        TrafficAlertStore.SpeedLimitInfo ql1aInfo = TrafficAlertStore.inferVietnamSpeedLimitTT38(ql1a);
        assertEquals(90, ql1aInfo.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_RURAL_DUAL, ql1aInfo.source);
        } finally {
            mf.close();
        }
    }

    @Test
    public void bundledNationwideCameraQueryAndSpatialClusteringCoverVietnam() throws Exception {
        File assetFile = findBundledVnAssetFile();
        assertNotNull(assetFile);
        TrafficAlertStore.BundledVnSpeedIndex index;
        try (FileInputStream fis = new FileInputStream(assetFile)) {
            index = TrafficAlertStore.loadBundledVnIndexFromAutoStream(fis);
        }
        assertNotNull(index);
        assertTrue("Expected bundled cameras >= 70, got " + index.getBundledCameraCount(),
                index.getBundledCameraCount() >= 70);

        // Wide 180km query around Hanoi captures both Hanoi & Thai Nguyen cameras (far beyond old 4.5km/25km caps)
        List<TrafficAlertStore.TrafficItem> northern = new ArrayList<>();
        index.queryNearbyCamerasInto(21.0285, 105.8542, 180_000.0, northern);
        boolean sawHanoi = false;
        boolean sawThaiNguyen = false;
        for (TrafficAlertStore.TrafficItem cam : northern) {
            if (cam.label.contains("Giải Phóng") || cam.label.contains("Hoàng Quốc Việt")) {
                sawHanoi = true;
            }
            if (cam.label.contains("Đồng Quang") || cam.label.contains("Thái Nguyên")) {
                sawThaiNguyen = true;
            }
        }
        assertTrue("Expected Hanoi camera within 180km", sawHanoi);
        assertTrue("Expected Thai Nguyen camera within 180km", sawThaiNguyen);

        // Nationwide 900km query from central Vietnam covers North + Central + South cameras
        List<TrafficAlertStore.TrafficItem> nationwide = new ArrayList<>();
        index.queryNearbyCamerasInto(16.0544, 108.2022, 900_000.0, nationwide);
        assertTrue("Expected >= 55 nationwide camera nodes, got " + nationwide.size(), nationwide.size() >= 55);

        // Spatial clustering preserves spread across regions & prefers richer named speed-limit cameras
        List<TrafficAlertStore.TrafficItem> clustered =
                TrafficAlertStore.clusterCamerasSpatially(nationwide, 16.0544, 108.2022, 900_000.0, 24);
        assertEquals(24, clustered.size());
        boolean hasNorth = false;
        boolean hasSouth = false;
        for (TrafficAlertStore.TrafficItem cam : clustered) {
            if (cam.lat >= 20.5) hasNorth = true;
            if (cam.lat <= 12.0) hasSouth = true;
        }
        assertTrue("Clustered nationwide sample should retain northern Vietnam cameras", hasNorth);
        assertTrue("Clustered nationwide sample should retain southern Vietnam cameras", hasSouth);

        // Richness merge keeps speed limit & road name when a generic 0-limit Overpass node overlaps bundled cam
        List<TrafficAlertStore.TrafficItem> merged = new ArrayList<>();
        TrafficAlertStore.mergeCameraItemInto(merged, new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_CAMERA, 21.58836, 105.82880, 0, "Camera tốc độ", "osm"), 45.0);
        TrafficAlertStore.mergeCameraItemInto(merged, new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_CAMERA, 21.58840, 105.82882, 50,
                "Camera phạt nguội • Ngã tư Đồng Quang / Quang Trung", "osm_pack"), 45.0);
        assertEquals(1, merged.size());
        assertEquals(50, merged.get(0).speedLimitKmh);
        assertTrue(merged.get(0).label.contains("Ngã tư Đồng Quang"));
    }

    private static boolean containsPattern506050(List<Integer> seq) {
        for (int i = 0; i + 2 < seq.size(); i++) {
            if (seq.get(i) == 50 && seq.get(i + 1) == 60 && seq.get(i + 2) == 50) return true;
        }
        return false;
    }

    private static boolean containsPattern605060(List<Integer> seq) {
        for (int i = 0; i + 2 < seq.size(); i++) {
            if (seq.get(i) == 60 && seq.get(i + 1) == 50 && seq.get(i + 2) == 60) return true;
        }
        return false;
    }

    private static File findBundledVnAssetFile() {
        return BundledSpeedCacheTest.textPackFile();
    }
}
