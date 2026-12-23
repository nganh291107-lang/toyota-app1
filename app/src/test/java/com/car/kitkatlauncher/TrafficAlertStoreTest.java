package com.car.kitkatlauncher;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TrafficAlertStoreTest {

    @Test
    public void parseOverpassJsonExtractsCamerasSignalsAndSpeedLimits() {
        String sample = "{"
                + "\"elements\":["
                + "  {\"type\":\"node\",\"lat\":21.594,\"lon\":105.848,\"tags\":{\"highway\":\"speed_camera\",\"maxspeed\":\"50\",\"name\":\"Cam QL3\"}},"
                + "  {\"type\":\"node\",\"lat\":21.595,\"lon\":105.849,\"tags\":{\"highway\":\"traffic_signals\"}},"
                + "  {\"type\":\"node\",\"lat\":21.596,\"lon\":105.851,\"tags\":{\"enforcement\":\"maxspeed\",\"maxspeed\":\"60\"}},"
                + "  {\"type\":\"way\",\"center\":{\"lat\":21.580,\"lon\":105.850},\"tags\":{\"highway\":\"trunk\",\"maxspeed\":\"80\",\"name\":\"Cao toc HN-TN\"}}"
                + "]}";
        List<TrafficAlertStore.TrafficItem> items = TrafficAlertStore.parseOverpassJson(sample);
        assertEquals(4, items.size());
        assertEquals(TrafficAlertStore.KIND_CAMERA, items.get(0).kind);
        assertEquals(50, items.get(0).speedLimitKmh);
        assertEquals(TrafficAlertStore.KIND_TRAFFIC_LIGHT, items.get(1).kind);
        assertEquals(TrafficAlertStore.KIND_CAMERA, items.get(2).kind);
        assertEquals(60, items.get(2).speedLimitKmh);
        assertEquals(TrafficAlertStore.KIND_SPEED_LIMIT, items.get(3).kind);
        assertEquals(80, items.get(3).speedLimitKmh);

        TrafficAlertStore.TrafficItem bundled =
                TrafficAlertStore.parseBundledTsvLine("1\t21.02850\t105.85420\t50\tPhố Huế");
        assertEquals(TrafficAlertStore.KIND_SPEED_LIMIT, bundled.kind);
        assertEquals(50, bundled.speedLimitKmh);
        assertEquals("Phố Huế", bundled.label);
    }

    @Test
    public void speedParsingAndVietnamHighwayDefaultsWorkCleanly() {
        assertEquals(60, TrafficAlertStore.parseSpeedLimitValue("60 km/h"));
        assertEquals(50, TrafficAlertStore.parseSpeedLimitValue("VN:urban"));
        assertEquals(100, TrafficAlertStore.inferDefaultVietnamSpeedLimitByHighway("motorway"));
        assertEquals(80, TrafficAlertStore.inferDefaultVietnamSpeedLimitByHighway("trunk"));
        assertEquals(60, TrafficAlertStore.inferDefaultVietnamSpeedLimitByHighway("primary"));
        assertEquals(50, TrafficAlertStore.inferDefaultVietnamSpeedLimitByHighway("residential"));
        assertTrue(TrafficAlertStore.classifyLabelToTrafficItem(
                21.0, 105.8, "Camera phat nguoi 60", "", "kml").kind == TrafficAlertStore.KIND_CAMERA);
    }

    @Test
    public void tt38LegalSpeedLimitInferenceCoversAllVietnamRoadClasses() {
        // Urban divided dual carriageway (Quang Trung / Lương Ngọc Quyến / Bắc Sơn) -> 60 km/h
        OfflineVectorTileProvider.RoadWayMatch urbanDual = new OfflineVectorTileProvider.RoadWayMatch(
                "Đường Quang Trung", "primary", 0, 60, 4.0, true, "", true);
        TrafficAlertStore.SpeedLimitInfo dualInfo = TrafficAlertStore.inferVietnamSpeedLimitTT38(urbanDual);
        assertEquals(60, dualInfo.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_URBAN_DUAL, dualInfo.source);
        assertFalse(dualInfo.verifiedOsm);

        // Urban undivided two-way street (Việt Bắc) -> 50 km/h
        OfflineVectorTileProvider.RoadWayMatch urban2Way = new OfflineVectorTileProvider.RoadWayMatch(
                "Đường Việt Bắc", "secondary", 0, 50, 4.0, false, "", true);
        TrafficAlertStore.SpeedLimitInfo twoWayInfo = TrafficAlertStore.inferVietnamSpeedLimitTT38(urban2Way);
        assertEquals(50, twoWayInfo.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_URBAN_2WAY, twoWayInfo.source);

        // Rural divided (QL.1A) -> 90 km/h; rural two-way (QL.3) -> 80 km/h
        OfflineVectorTileProvider.RoadWayMatch ruralDual = new OfflineVectorTileProvider.RoadWayMatch(
                "Quốc lộ 1", "trunk", 0, 90, 5.0, true, "QL.1", false);
        assertEquals(90, TrafficAlertStore.inferVietnamSpeedLimitTT38(ruralDual).limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_RURAL_DUAL,
                TrafficAlertStore.inferVietnamSpeedLimitTT38(ruralDual).source);

        OfflineVectorTileProvider.RoadWayMatch rural2Way = new OfflineVectorTileProvider.RoadWayMatch(
                "Quốc lộ 3", "trunk", 0, 80, 5.0, false, "QL.3", false);
        assertEquals(80, TrafficAlertStore.inferVietnamSpeedLimitTT38(rural2Way).limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_RURAL_2WAY,
                TrafficAlertStore.inferVietnamSpeedLimitTT38(rural2Way).source);

        // Expressway (motorway or CT. / Cao tốc) exempt from urban 50/60 cap -> 100 km/h
        OfflineVectorTileProvider.RoadWayMatch urbanMotorway = new OfflineVectorTileProvider.RoadWayMatch(
                "Đường cao tốc Hà Nội - Thái Nguyên", "motorway", 0, 100, 3.0, true, "CT.07", true);
        TrafficAlertStore.SpeedLimitInfo mwInfo = TrafficAlertStore.inferVietnamSpeedLimitTT38(urbanMotorway);
        assertEquals(100, mwInfo.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_EXPRESSWAY, mwInfo.source);

        OfflineVectorTileProvider.RoadWayMatch ctTrunk = new OfflineVectorTileProvider.RoadWayMatch(
                "CT.07", "trunk", 0, 100, 3.0, true, "CT.07", true);
        assertEquals(100, TrafficAlertStore.inferVietnamSpeedLimitTT38(ctTrunk).limitKmh);

        OfflineVectorTileProvider.RoadWayMatch ct01Trunk = new OfflineVectorTileProvider.RoadWayMatch(
                "Cao tốc Pháp Vân - Cầu Giẽ", "trunk", 0, 100, 3.0, true, "CT.01", false);
        assertEquals(100, TrafficAlertStore.inferVietnamSpeedLimitTT38(ct01Trunk).limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_EXPRESSWAY,
                TrafficAlertStore.inferVietnamSpeedLimitTT38(ct01Trunk).source);

        // Planned multi-ref trunk (e.g. CT.02;QL.14;HCM on Đường tránh Buôn Ma Thuột or CT.02;HCM on Cầu vượt QL.22)
        // must NOT be promoted to 100 km/h when roadName is not an expressway
        OfflineVectorTileProvider.RoadWayMatch bmtBypass = new OfflineVectorTileProvider.RoadWayMatch(
                "Đường tránh Buôn Ma Thuột", "trunk", 0, 80, 4.0, false, "CT.02;QL.14;HCM", false);
        TrafficAlertStore.SpeedLimitInfo bmtInfo = TrafficAlertStore.inferVietnamSpeedLimitTT38(bmtBypass);
        assertEquals(80, bmtInfo.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_RURAL_2WAY, bmtInfo.source);

        OfflineVectorTileProvider.RoadWayMatch ql22Overpass = new OfflineVectorTileProvider.RoadWayMatch(
                "Cầu vượt QL.22", "trunk", 0, 60, 4.0, true, "CT.02;HCM", true);
        TrafficAlertStore.SpeedLimitInfo ql22Info = TrafficAlertStore.inferVietnamSpeedLimitTT38(ql22Overpass);
        assertEquals(60, ql22Info.limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_URBAN_DUAL, ql22Info.source);

        // Expressway/trunk ramp link stays 60 km/h even when ref=CT.07
        OfflineVectorTileProvider.RoadWayMatch ctRamp = new OfflineVectorTileProvider.RoadWayMatch(
                "CT.07", "trunk_link", 0, 60, 4.0, true, "CT.07", false);
        assertEquals(60, TrafficAlertStore.inferVietnamSpeedLimitTT38(ctRamp).limitKmh);
        assertEquals(TrafficAlertStore.SOURCE_TT38_LINK,
                TrafficAlertStore.inferVietnamSpeedLimitTT38(ctRamp).source);

        // Alley / living street -> 30 km/h; residential -> 50 km/h; tertiary urban 50 / rural 60
        OfflineVectorTileProvider.RoadWayMatch alley = new OfflineVectorTileProvider.RoadWayMatch(
                "Ngõ 104 Đường Z115", "residential", 0, 30, 3.0, false, "", true);
        assertEquals(30, TrafficAlertStore.inferVietnamSpeedLimitTT38(alley).limitKmh);

        OfflineVectorTileProvider.RoadWayMatch residential = new OfflineVectorTileProvider.RoadWayMatch(
                "Phố Nguyễn Đình Chiểu", "residential", 0, 50, 3.0, false, "", true);
        assertEquals(50, TrafficAlertStore.inferVietnamSpeedLimitTT38(residential).limitKmh);

        OfflineVectorTileProvider.RoadWayMatch tertUrban = new OfflineVectorTileProvider.RoadWayMatch(
                "Đường Minh Cầu", "tertiary", 0, 50, 4.0, false, "", true);
        assertEquals(50, TrafficAlertStore.inferVietnamSpeedLimitTT38(tertUrban).limitKmh);

        OfflineVectorTileProvider.RoadWayMatch tertRural = new OfflineVectorTileProvider.RoadWayMatch(
                "Đường Đá", "tertiary", 0, 60, 4.0, false, "", false);
        assertEquals(60, TrafficAlertStore.inferVietnamSpeedLimitTT38(tertRural).limitKmh);

        // Legacy 5-arg constructor preserves defaults safely
        OfflineVectorTileProvider.RoadWayMatch legacy = new OfflineVectorTileProvider.RoadWayMatch(
                "Phố Huế", "primary", 0, 60, 5.0);
        assertFalse(legacy.oneWay);
        assertEquals("", legacy.roadRef);
        assertTrue(legacy.urbanZone);
    }

    @Test
    public void overpassQueryAndParserSupportDirectionalAndSurveillanceTags() {
        String ql = TrafficAlertStore.buildOverpassMaxspeedQuery(21.5844, 105.8228, 15000);
        assertTrue(ql.contains("maxspeed:forward"));
        assertTrue(ql.contains("maxspeed:backward"));
        assertTrue(ql.contains("zone:maxspeed"));
        assertTrue(ql.contains("surveillance:zone"));
        assertTrue(ql.contains("ALPR"));

        String json = "{"
                + "\"elements\":["
                + "  {\"type\":\"node\",\"lat\":21.5844,\"lon\":105.8228,"
                + "    \"tags\":{\"man_made\":\"surveillance\",\"surveillance:zone\":\"traffic\",\"name\":\"Cam Quang Trung\"}},"
                + "  {\"type\":\"node\",\"lat\":21.5850,\"lon\":105.8230,"
                + "    \"tags\":{\"man_made\":\"surveillance\",\"surveillance:type\":\"ALPR\",\"maxspeed\":\"60\"}},"
                + "  {\"type\":\"way\",\"center\":{\"lat\":21.5900,\"lon\":105.8300},"
                + "    \"tags\":{\"highway\":\"primary\",\"maxspeed:forward\":\"60\",\"name\":\"Đường Hoàng Văn Thụ\"}},"
                + "  {\"type\":\"way\",\"center\":{\"lat\":21.5910,\"lon\":105.8310},"
                + "    \"tags\":{\"highway\":\"secondary\",\"zone:maxspeed\":\"VN:urban\",\"name\":\"Đường Bắc Sơn\"}}"
                + "]}";
        List<TrafficAlertStore.TrafficItem> parsed = TrafficAlertStore.parseOverpassJson(json);
        assertEquals(4, parsed.size());
        assertEquals(TrafficAlertStore.KIND_CAMERA, parsed.get(0).kind);
        assertEquals("Cam Quang Trung", parsed.get(0).label);
        assertEquals(TrafficAlertStore.KIND_CAMERA, parsed.get(1).kind);
        assertEquals(60, parsed.get(1).speedLimitKmh);
        assertEquals(TrafficAlertStore.KIND_SPEED_LIMIT, parsed.get(2).kind);
        assertEquals(60, parsed.get(2).speedLimitKmh);
        assertEquals(TrafficAlertStore.KIND_SPEED_LIMIT, parsed.get(3).kind);
        assertEquals(50, parsed.get(3).speedLimitKmh);
    }

    @Test
    public void userReportsKmlImportsExplicitOsmPriorityAndCameraPointsWork() throws Exception {
        double lat = 21.5844;
        double lon = 105.8228;
        OfflineVectorTileProvider.RoadWayMatch quangTrung = new OfflineVectorTileProvider.RoadWayMatch(
                "Đường Quang Trung", "primary", 0, 60, 4.0, true, "", true);

        // 1) User quick report within 120m overrides TT38 & OSM
        TrafficAlertStore.TrafficItem userReport = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_SPEED_LIMIT, 21.5847, 105.8228, 40, "Tối đa 40 km/h", "user");
        TrafficAlertStore.TrafficItem osmItem = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_SPEED_LIMIT, 21.5844, 105.8228, 50, "Đường Quang Trung", "osm");
        TrafficAlertStore.SpeedLimitInfo userWins = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, quangTrung, Arrays.asList(osmItem, userReport), true);
        assertEquals(40, userWins.limitKmh);
        assertTrue(userWins.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_USER_REPORT, userWins.source);

        // 2) KML import within 120m is honored (no longer dropped by isOsmVerifiedSource!)
        TrafficAlertStore.TrafficItem kmlCam = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_CAMERA, 21.5851, 105.8228, 50, "Camera Quang Trung", "kml");
        TrafficAlertStore.SpeedLimitInfo kmlWins = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, quangTrung, Collections.singletonList(kmlCam), true);
        assertEquals(50, kmlWins.limitKmh);
        assertTrue(kmlWins.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_KML_IMPORT, kmlWins.source);
        assertTrue("Expected camera distance <= 120m, got " + kmlWins.nearestCameraDistM,
                kmlWins.nearestCameraDistM >= 50 && kmlWins.nearestCameraDistM <= 120);

        // 3) User/KML > 120m away does NOT override TT38 speed limit, while camera within 600m still reports dist
        TrafficAlertStore.TrafficItem farKmlCam = new TrafficAlertStore.TrafficItem(
                TrafficAlertStore.KIND_CAMERA, 21.5868, 105.8228, 40, "Camera xa", "kml");
        TrafficAlertStore.SpeedLimitInfo tt38WithCam = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, quangTrung, Collections.singletonList(farKmlCam), true);
        assertEquals(60, tt38WithCam.limitKmh);
        assertFalse(tt38WithCam.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_TT38_URBAN_DUAL, tt38WithCam.source);
        assertTrue(tt38WithCam.nearestCameraDistM >= 200 && tt38WithCam.nearestCameraDistM <= 350);

        // 4) Camera-only report when allowHighwayInference=false still preserves nearestCameraDistM
        TrafficAlertStore.SpeedLimitInfo camNoLimit = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, quangTrung, Collections.singletonList(farKmlCam), false);
        assertEquals(0, camNoLimit.limitKmh);
        assertTrue(camNoLimit.nearestCameraDistM >= 200 && camNoLimit.nearestCameraDistM <= 350);

        // 5) Bundled TSV explicit OSM always wins over TT38 inference
        String tsv = "21.5844\t105.8228\tS\t50\tĐường Quang Trung\t0\n"
                + "21.5855\t105.8228\tC\t60\tCamera Quang Trung\t-1\n";
        TrafficAlertStore.BundledVnSpeedIndex idx = TrafficAlertStore.loadBundledVnIndexFromTsvStream(
                new ByteArrayInputStream(tsv.getBytes(StandardCharsets.UTF_8)));
        TrafficAlertStore.SpeedLimitInfo bundledWins = TrafficAlertStore.resolveSpeedLimitFromSources(
                lat, lon, quangTrung, Collections.<TrafficAlertStore.TrafficItem>emptyList(), idx, true);
        assertEquals(50, bundledWins.limitKmh);
        assertTrue(bundledWins.verifiedOsm);
        assertEquals(TrafficAlertStore.SOURCE_BUNDLED_VN_OSM, bundledWins.source);
        assertTrue(bundledWins.nearestCameraDistM >= 90 && bundledWins.nearestCameraDistM <= 160);

        List<TrafficAlertStore.TrafficItem> camOverlay = new ArrayList<>();
        idx.queryNearbyCamerasInto(lat, lon, 1000.0, camOverlay);
        assertEquals(1, camOverlay.size());
        assertEquals(TrafficAlertStore.KIND_CAMERA, camOverlay.get(0).kind);
    }

    @Test
    public void cameraCalloutLabelFormattingAndInspectMessageAreClean() {
        assertEquals("50 • Ngã tư Đồng Quang", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 21.58836, 105.82880, 50,
                        "Camera phạt nguội • Ngã tư Đồng Quang / Quang Trung", "osm_pack")));
        assertEquals("60 • Đường Giải Phóng", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 20.98055, 105.84116, 60,
                        "Camera giao thông • Đường Giải Phóng", "osm_pack")));
        assertEquals("60 • Hoàng Quốc Việt", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 21.04613, 105.78206, 60,
                        "Camera giao thông • Đường Hoàng Quốc Việt", "osm_pack")));
        assertEquals("90 • CCTV005km62", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 11.80542, 109.07239, 90,
                        "CCTV005km62", "osm_pack")));
        assertEquals("50 • Đường Quang Trung", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 17.44540, 106.63242, 50,
                        "Camera giám sát • Đường Quang Trung (QL.1)", "osm_pack")));
        assertEquals("Cam • CT.01", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 20.78196, 105.90214, 0,
                        "CT.01", "osm")));
        assertEquals("Cam 50", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 20.94451, 105.99144, 50,
                        "Camera tốc độ", "osm_pack")));
        assertEquals("Cam 60", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 10.95609, 106.81294, 60,
                        "", "osm_pack")));
        assertEquals("Camera", TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 20.98566, 106.04495, 0,
                        "Camera giao thông", "osm")));

        String longLabel = TrafficAlertStore.formatCameraCalloutLabel(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 21.04737, 107.10461, 120,
                        "Camera giao thông • Đường cao tốc Hải Phòng - Móng Cái", "osm_pack"));
        assertTrue("Expected ellipsized <= 22 chars, got (" + longLabel.length() + ") " + longLabel,
                longLabel.length() <= 22);
        assertTrue(longLabel.startsWith("120 • Cao tốc"));
        assertTrue(longLabel.endsWith("…"));

        String inspect = TrafficAlertStore.formatCameraInspectMessage(
                new TrafficAlertStore.TrafficItem(
                        TrafficAlertStore.KIND_CAMERA, 21.58836, 105.82880, 50,
                        "Camera phạt nguội • Ngã tư Đồng Quang / Quang Trung", "osm_pack"));
        assertTrue(inspect.contains("Ngã tư Đồng Quang / Quang Trung"));
        assertTrue(inspect.contains("50 km/h"));
    }

    @Test
    public void nationwideCameraOverpassQueryAndDynamicViewportRadiusWork() {
        String camQl = TrafficAlertStore.buildOverpassCameraQuery(16.0544, 108.2022, 120_000);
        assertTrue(camQl.contains("around:65000,16.0544,108.2022"));
        assertTrue(camQl.contains("speed_camera"));
        assertTrue(camQl.contains("\"enforcement\"=\"maxspeed\""));
        assertTrue(camQl.contains("\"surveillance:zone\"=\"traffic\""));
        assertTrue(camQl.contains("\"surveillance:type\"=\"ALPR\""));
        assertTrue(camQl.contains("\"surveillance\"=\"traffic\""));

        // Dynamic fetch radius: min 4500m in city driving, scales 1.35x viewport up to 180km (or 900km < z9.5)
        assertEquals(4500.0, TrafficAlertStore.computeCameraFetchRadiusMeters(800.0, 16.5f), 0.1);
        assertEquals(54_000.0, TrafficAlertStore.computeCameraFetchRadiusMeters(40_000.0, 11.5f), 0.1);
        assertEquals(180_000.0, TrafficAlertStore.computeCameraFetchRadiusMeters(150_000.0, 10.0f), 0.1);
        assertEquals(675_000.0, TrafficAlertStore.computeCameraFetchRadiusMeters(500_000.0, 7.0f), 0.1);

        // Quick refetch triggers on city pan, zoom span change, or initial fetch
        assertTrue(TrafficAlertStore.shouldRefetchCamerasForMove(
                21.0285, 105.8542, Double.NaN, Double.NaN, 1200.0, 4500.0, 0.0, 500L, true));
        assertFalse(TrafficAlertStore.shouldRefetchCamerasForMove(
                21.0285, 105.8542, 21.0286, 105.8542, 1200.0, 4500.0, 4500.0, 1000L, false));
        // Panning 600m at city zoom (> 350m) triggers immediately even after 1s
        assertTrue(TrafficAlertStore.shouldRefetchCamerasForMove(
                21.0345, 105.8542, 21.0285, 105.8542, 1200.0, 4500.0, 4500.0, 1000L, false));
        // Zooming out from 4.5km to 60km at same center triggers immediately
        assertTrue(TrafficAlertStore.shouldRefetchCamerasForMove(
                21.0285, 105.8542, 21.0285, 105.8542, 44_000.0, 60_000.0, 4500.0, 1000L, false));
    }
}
