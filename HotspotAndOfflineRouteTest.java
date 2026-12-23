package com.car.kitkatlauncher;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HotspotAndOfflineRouteTest {

    @Test
    public void testWifiQrPayloadEscaping() {
        Assert.assertEquals("WIFI:T:WPA;S:Xe\\;Nha\\:1;P:pass\\,1234;;",
                CarHotspotHelper.buildWifiQrPayload("Xe;Nha:1", "pass,1234"));
        Assert.assertEquals("WIFI:T:nopass;S:CarGuest;;",
                CarHotspotHelper.buildWifiQrPayload("CarGuest", ""));
    }

    @Test
    public void testPickHotspotUrlPrefersSoftApOverLanOrEmpty() {
        List<RemoteServer.EndpointInfo> eps = Arrays.asList(
                new RemoteServer.EndpointInfo("172.20.10.2", "wlan0", "Hotspot iPhone / Bluetooth PAN"),
                new RemoteServer.EndpointInfo("192.168.49.1", "swlan0", "Wi-Fi Phát trực tiếp (Hotspot)")
        );
        Assert.assertEquals("http://192.168.49.1:8080", RemoteServer.pickHotspotUrl(eps, 8080));

        List<RemoteServer.EndpointInfo> noApYet = Collections.singletonList(
                new RemoteServer.EndpointInfo("10.0.2.15", "eth0", "Wi-Fi LAN")
        );
        Assert.assertEquals("http://192.168.43.1:8080", RemoteServer.pickHotspotUrl(noApYet, 8080));
        Assert.assertEquals("http://192.168.43.1:8080", RemoteServer.pickHotspotUrl(Collections.emptyList(), 8080));
    }

    @Test
    public void testParseBRouterGeoJsonMapsTurnsAndStreetNames() throws Exception {
        String geoJson = "{"
                + "\"type\":\"FeatureCollection\","
                + "\"features\":[{"
                + "  \"type\":\"Feature\","
                + "  \"properties\":{"
                + "    \"track-length\":\"530\","
                + "    \"total-time\":\"48\","
                + "    \"voicehints\":[[1,5,0,310,90]],"
                + "    \"messages\":["
                + "      [\"Longitude\",\"Latitude\",\"Elevation\",\"Distance\",\"CostPerKm\",\"ElevCost\",\"TurnCost\",\"NodeCost\",\"InitialCost\",\"WayTags\",\"NodeTags\",\"Time\",\"Energy\"],"
                + "      [\"105851500\",\"21002000\",\"10\",\"310\",\"1000\",\"0\",\"0\",\"0\",\"0\",\"highway=primary name=Phố_Huế\",\"\",\"25\",\"0\"]"
                + "    ]"
                + "  },"
                + "  \"geometry\":{\"type\":\"LineString\",\"coordinates\":[[105.850,21.000,10],[105.850,21.002,10],[105.853,21.002,10]]}"
                + "}]"
                + "}";

        RouteResolver.RouteData route = OfflineRouterEngine.parseBRouterGeoJson(
                geoJson, 21.000, 105.850, "Xuất phát", Double.NaN, Double.NaN, "", false, 21.002, 105.853, "Đích");
        Assert.assertNotNull(route);
        Assert.assertEquals(530.0, route.totalDistanceMeters, 0.1);
        Assert.assertEquals(3, route.steps.size());
        Assert.assertEquals("right", route.steps.get(1).modifier);
        Assert.assertTrue(route.steps.get(1).instructionVi.contains("Phố Huế"));
    }

    @Test
    public void testIosPhoneWebUiHasSafeAreaTabBarAndOfflineAssets() {
        String html = RemoteServer.buildMobileHtml();
        Assert.assertTrue(html.contains("viewport-fit=cover"));
        Assert.assertTrue(html.contains("apple-mobile-web-app-capable"));
        Assert.assertTrue(html.contains("prefers-color-scheme:light"));
        Assert.assertTrue(html.contains("id='tabMusicBtn'"));
        Assert.assertTrue(html.contains("id='tabNavBtn'"));
        Assert.assertTrue(html.contains("id='tabCarBtn'"));
        Assert.assertTrue(html.contains("class='tabbar'"));
        Assert.assertTrue(html.contains("/api/route/go"));
        Assert.assertTrue(html.contains("/api/search"));
        // Must have zero external CDN dependencies so it renders cleanly over offline car Hotspot
        Assert.assertFalse(html.contains("<script src="));
        Assert.assertFalse(html.contains("fonts.googleapis.com"));
    }

    @Test
    public void testRemoteServerOfflinePingAndLocalMediaEndpoints() throws Exception {
        final String[] playedLocal = new String[1];
        RemoteServer server = new RemoteServer(new RemoteServer.Listener() {
            @Override public RemoteServer.StatusSnapshot getStatus() { return new RemoteServer.StatusSnapshot(); }
            @Override public List<YouTubeResolver.SearchItem> searchYouTube(String q, boolean n) { return Collections.emptyList(); }
            @Override public void playFromRemote(String in, String t) {}
            @Override public void performAction(String a) {}
            @Override public void seekFromRemote(long posMs) {}
            @Override public String getYouTubeHistoryJson() { return "{\"ok\":true}"; }
            @Override public String getLocalMediaJson() {
                return "{\"ok\":true,\"items\":[{\"uri\":\"/sdcard/Music/song.mp3\",\"title\":\"Nhạc Offline\",\"subtitle\":\"USB\",\"duration\":\"04:12\",\"isVideo\":false}]}";
            }
            @Override public void playLocalMediaFromRemote(String uriOrTitle) { playedLocal[0] = uriOrTitle; }
            @Override public String searchPlacesJson(String q) { return "{\"ok\":true,\"places\":[]}"; }
            @Override public String getRoutePresetsJson() { return "{\"ok\":true}"; }
            @Override public String saveRoutePresetJson(String s, String n, String sub, double la, double lo) { return "{\"ok\":true}"; }
            @Override public String startRouteJson(String o, String v, double la, double lo, String n, String dq) { return "{\"ok\":true}"; }
            @Override public String selectRouteJson(int i) { return "{\"ok\":true}"; }
            @Override public void onServerReady(int port) {}
        });
        server.start();
        try {
            int port = server.waitUntilReadyPort(3000L);
            Assert.assertTrue("Server must bind to local port", port > 0);

            java.net.HttpURLConnection pingConn = (java.net.HttpURLConnection)
                    new java.net.URL("http://127.0.0.1:" + port + "/api/ping").openConnection();
            Assert.assertEquals(200, pingConn.getResponseCode());
            String pingBody = new java.util.Scanner(pingConn.getInputStream(), "UTF-8").useDelimiter("\\A").next();
            Assert.assertTrue(pingBody.contains("\"ok\":true"));
            Assert.assertTrue(pingBody.contains("CarKitKatLauncher"));

            java.net.HttpURLConnection listConn = (java.net.HttpURLConnection)
                    new java.net.URL("http://127.0.0.1:" + port + "/api/local/list").openConnection();
            Assert.assertEquals(200, listConn.getResponseCode());
            String listBody = new java.util.Scanner(listConn.getInputStream(), "UTF-8").useDelimiter("\\A").next();
            Assert.assertTrue(listBody.contains("Nhạc Offline"));

            java.net.HttpURLConnection playConn = (java.net.HttpURLConnection)
                    new java.net.URL("http://127.0.0.1:" + port + "/api/local/play").openConnection();
            playConn.setRequestMethod("POST");
            playConn.setDoOutput(true);
            playConn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] payload = "{\"input\":\"/sdcard/Music/song.mp3\"}".getBytes("UTF-8");
            playConn.getOutputStream().write(payload);
            Assert.assertEquals(200, playConn.getResponseCode());
            Assert.assertEquals("/sdcard/Music/song.mp3", playedLocal[0]);
        } finally {
            server.stop();
        }
    }

    @Test
    public void testRealBRouterAllProfilesOnE105N20AndVietnamMapSearch() throws Exception {
        java.io.File segDir = new java.io.File("C:/oto");
        java.io.File rd5 = new java.io.File(segDir, "E105_N20.rd5");
        if (!rd5.isFile()) {
            return; // Graceful skip on CI without local .rd5 segments
        }
        java.io.File assetsDir = new java.io.File("src/main/assets/brouter");
        if (!assetsDir.isDirectory()) {
            assetsDir = new java.io.File("app/src/main/assets/brouter");
        }
        java.io.File profDir = java.nio.file.Files.createTempDirectory("brouter_test").toFile();
        try {
            for (String fn : new String[]{"lookups.dat", "car-fast.brf", "car-city.brf", "car-short.brf", "car-eco.brf"}) {
                java.nio.file.Files.copy(
                        new java.io.File(assetsDir, fn).toPath(),
                        new java.io.File(profDir, fn).toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }

            // 1) All 4 .brf profiles MUST succeed with 1/0 keyValues for TN inner-city & TN -> Ha Noi
            double[][] routesToTest = new double[][]{
                    {21.5785, 105.8300, 21.5955, 105.8387}, // TN Thong Nhat -> Dao tron TT TN
                    {21.5785, 105.8300, 21.0285, 105.8542}  // TN Thong Nhat -> Ha Noi
            };
            String[] profiles = new String[]{"car-fast.brf", "car-city.brf", "car-short.brf", "car-eco.brf"};
            for (int rIdx = 0; rIdx < routesToTest.length; rIdx++) {
                double[] r = routesToTest[rIdx];
                for (String prof : profiles) {
                    btools.router.RoutingContext rc = new btools.router.RoutingContext();
                    rc.localFunction = new java.io.File(profDir, prof).getAbsolutePath();
                    rc.alternativeIdx = 0;
                    rc.memoryclass = 48;
                    rc.keyValues = new java.util.HashMap<>();
                    rc.keyValues.put("turnInstructionMode", "3");
                    rc.keyValues.put("avoid_motorways", "car-city.brf".equals(prof) ? "1" : "0");
                    rc.keyValues.put("avoid_toll", "car-city.brf".equals(prof) ? "1" : "0");

                    java.util.List<btools.router.OsmNodeNamed> wpts = new java.util.ArrayList<>();
                    btools.router.OsmNodeNamed o = new btools.router.OsmNodeNamed();
                    o.ilat = (int) Math.round(r[0] * 1_000_000.0) + 90_000_000;
                    o.ilon = (int) Math.round(r[1] * 1_000_000.0) + 180_000_000;
                    o.name = "Start";
                    o.wpttype = btools.mapaccess.MatchedWaypoint.WAYPOINT_TYPE_SHAPING;
                    btools.router.OsmNodeNamed d = new btools.router.OsmNodeNamed();
                    d.ilat = (int) Math.round(r[2] * 1_000_000.0) + 90_000_000;
                    d.ilon = (int) Math.round(r[3] * 1_000_000.0) + 180_000_000;
                    d.name = "Dest";
                    d.wpttype = btools.mapaccess.MatchedWaypoint.WAYPOINT_TYPE_SHAPING;
                    wpts.add(o);
                    wpts.add(d);

                    btools.router.RoutingEngine eng = new btools.router.RoutingEngine(
                            null, null, segDir, wpts, rc, btools.router.RoutingEngine.BROUTER_ENGINEMODE_ROUTING);
                    eng.quite = true;
                    eng.doRun(18_000L);
                    btools.router.OsmTrack trk = eng.getFoundTrack();
                    Assert.assertNotNull("Track must exist for route=" + rIdx + " prof=" + prof
                            + " err=" + eng.getErrorMessage(), trk);
                    Assert.assertTrue("Track nodes >= 2 for " + prof, trk.nodes != null && trk.nodes.size() >= 2);
                    Assert.assertTrue("Track distance > 0 for " + prof, trk.distance > 1000);

                    String json = new btools.router.FormatJson(rc).format(trk);
                    RouteResolver.RouteData rd = OfflineRouterEngine.parseBRouterGeoJson(
                            json, r[0], r[1], "Xuất phát", Double.NaN, Double.NaN, "", false, r[2], r[3], "Đích");
                    Assert.assertNotNull(rd);
                    Assert.assertTrue("Polyline must be populated for " + prof, rd.polyLats.length >= 2);
                    Assert.assertTrue("Vietnamese turn steps >= 2 for " + prof, rd.steps.size() >= 2);
                    Assert.assertTrue(rd.steps.get(0).instructionVi.startsWith("Xuất phát"));
                }
            }

            // 2) Island-recovery snap test: Nội Bài airport center (21.2187, 105.8042) hits service-road island
            // directly, but radial / vietnam.map snap candidates MUST recover a connected route from TN!
            java.io.File mapFile = new java.io.File("C:/oto/vietnam.map");
            org.mapsforge.map.reader.MapFile mf = mapFile.isFile() ? new org.mapsforge.map.reader.MapFile(mapFile) : null;
            try {
                java.util.List<double[]> snaps = new java.util.ArrayList<>();
                if (mf != null) {
                    double[] arterial = OfflineVectorTileProvider.findNearestMainRoadPointOnMapFile(
                            mf, 21.2187, 105.8042, 900.0, true);
                    Assert.assertNotNull("Expected arterial road near Noi Bai Airport", arterial);
                    snaps.add(arterial);

                    // Also verify vietnam.map offline local street search in Thai Nguyen
                    java.util.List<RouteResolver.PlaceResult> tnStreets =
                            OfflineVectorTileProvider.searchOfflinePlacesOnMapFile(
                                    mf, "Lương Ngọc Quyến", 21.5785, 105.8300, 5);
                    Assert.assertFalse("Expected Lương Ngọc Quyến offline from vietnam.map", tnStreets.isEmpty());
                }
                snaps.addAll(OfflineRouterEngine.collectSnapCandidates(21.2187, 105.8042, null));
                boolean recovered = false;
                for (double[] cand : snaps) {
                    btools.router.RoutingContext rc = new btools.router.RoutingContext();
                    rc.localFunction = new java.io.File(profDir, "car-fast.brf").getAbsolutePath();
                    rc.memoryclass = 48;
                    rc.keyValues = new java.util.HashMap<>();
                    rc.keyValues.put("turnInstructionMode", "3");
                    rc.keyValues.put("avoid_motorways", "0");
                    rc.keyValues.put("avoid_toll", "0");
                    java.util.List<btools.router.OsmNodeNamed> wpts = new java.util.ArrayList<>();
                    btools.router.OsmNodeNamed o = new btools.router.OsmNodeNamed();
                    o.ilat = (int) Math.round(21.5785 * 1_000_000.0) + 90_000_000;
                    o.ilon = (int) Math.round(105.8300 * 1_000_000.0) + 180_000_000;
                    o.name = "TN";
                    o.wpttype = btools.mapaccess.MatchedWaypoint.WAYPOINT_TYPE_SHAPING;
                    btools.router.OsmNodeNamed d = new btools.router.OsmNodeNamed();
                    d.ilat = (int) Math.round(cand[0] * 1_000_000.0) + 90_000_000;
                    d.ilon = (int) Math.round(cand[1] * 1_000_000.0) + 180_000_000;
                    d.name = "NoiBai";
                    d.wpttype = btools.mapaccess.MatchedWaypoint.WAYPOINT_TYPE_SHAPING;
                    wpts.add(o);
                    wpts.add(d);
                    btools.router.RoutingEngine eng = new btools.router.RoutingEngine(
                            null, null, segDir, wpts, rc, btools.router.RoutingEngine.BROUTER_ENGINEMODE_ROUTING);
                    eng.quite = true;
                    eng.doRun(10_000L);
                    if (eng.getFoundTrack() != null && eng.getFoundTrack().nodes != null
                            && eng.getFoundTrack().nodes.size() >= 2) {
                        recovered = true;
                        break;
                    }
                }
                Assert.assertTrue("Snap fallback must recover route to Noi Bai Airport", recovered);
            } finally {
                if (mf != null) mf.close();
            }
        } finally {
            java.io.File[] fs = profDir.listFiles();
            if (fs != null) {
                for (java.io.File f : fs) f.delete();
            }
            profDir.delete();
        }
    }

    @Test
    public void testRd5GridTileNamingMissingTileDetectionAndQueryExpansion() throws Exception {
        Assert.assertEquals("E105_N20.rd5", OfflineRouterEngine.computeRequiredRd5Filename(21.5785, 105.8300));
        Assert.assertEquals("E100_N20.rd5", OfflineRouterEngine.computeRequiredRd5Filename(21.3000, 103.9000));
        Assert.assertEquals("E105_N15.rd5", OfflineRouterEngine.computeRequiredRd5Filename(16.0544, 108.2022));
        Assert.assertEquals("E105_N10.rd5", OfflineRouterEngine.computeRequiredRd5Filename(10.7725, 106.6980));
        Assert.assertEquals("E100_N10.rd5", OfflineRouterEngine.computeRequiredRd5Filename(10.2200, 103.9600));
        Assert.assertEquals("E105_N5.rd5", OfflineRouterEngine.computeRequiredRd5Filename(9.1760, 105.1500));

        // Simulate device having only E105_N20.rd5 (North) and routing TN -> Da Nang (E105_N15.rd5)
        java.io.File tmpSeg = java.nio.file.Files.createTempDirectory("rd5_missing").toFile();
        try {
            java.io.File north = new java.io.File(tmpSeg, "E105_N20.rd5");
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(north)) {
                fos.write(new byte[70_000]);
            }
            Assert.assertNull(OfflineRouterEngine.checkMissingRd5ForPoints(
                    tmpSeg, 21.5785, 105.8300, Double.NaN, Double.NaN, false, 21.0285, 105.8542));
            String missCentral = OfflineRouterEngine.checkMissingRd5ForPoints(
                    tmpSeg, 21.5785, 105.8300, Double.NaN, Double.NaN, false, 16.0544, 108.2022);
            Assert.assertNotNull(missCentral);
            Assert.assertTrue(missCentral.contains("E105_N15.rd5"));
            Assert.assertTrue(missCentral.contains("Miền Trung"));

            String missTrans = OfflineRouterEngine.translateMissingDatafileError("datafile E105_N10.rd5 not found");
            Assert.assertTrue(missTrans.contains("E105_N10.rd5"));
            Assert.assertTrue(missTrans.contains("Miền Nam"));
        } finally {
            java.io.File[] fs = tmpSeg.listFiles();
            if (fs != null) {
                for (java.io.File f : fs) f.delete();
            }
            tmpSeg.delete();
        }

        Assert.assertTrue(RouteResolver.isCurrentLocationQuery("Vị trí của bạn"));
        Assert.assertTrue(RouteResolver.isCurrentLocationQuery("vị trí hiện tại"));
        Assert.assertFalse(RouteResolver.isCurrentLocationQuery("Hồ Hoàn Kiếm"));
        Assert.assertEquals("thanh pho Thái Nguyên",
                RouteResolver.expandUnaccentedPlaceQuery("TP. Thái Nguyên"));
        Assert.assertEquals("quoc lo 3", RouteResolver.expandUnaccentedPlaceQuery("QL.3"));
        Assert.assertEquals("thanh pho ho chi minh", RouteResolver.expandUnaccentedPlaceQuery("TP.HCM"));
    }
}
