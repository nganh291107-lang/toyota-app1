package com.car.kitkatlauncher;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;

public class MapsLinkAndRemoteServerTest {

    private static final Charset UTF8 = Charset.forName("UTF-8");

    @Before
    public void setUp() {
        NetHealthChecker.resetStateForTest();
    }

    @After
    public void tearDown() {
        NetHealthChecker.resetStateForTest();
    }

    private RouteResolver createResolver() {
        return new RouteResolver(null, new OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .build());
    }

    @Test
    public void testGoogleMapsUrlCoordinateFormats() {
        // /maps/search/LAT,+LON and lowercase %2c / %2b
        RouteResolver.PlaceResult p1 = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/search/21.5823,+105.8244?entry=ttu");
        Assert.assertNotNull(p1);
        Assert.assertEquals(21.5823, p1.lat, 1e-4);
        Assert.assertEquals(105.8244, p1.lon, 1e-4);

        RouteResolver.PlaceResult p1Enc = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/search/21.5823%2c%2b105.8244");
        Assert.assertNotNull(p1Enc);
        Assert.assertEquals(21.5823, p1Enc.lat, 1e-4);
        Assert.assertEquals(105.8244, p1Enc.lon, 1e-4);

        // /maps/place/LAT,LON and /maps/dir//LAT,LON (picks destination, not origin or @viewport)
        RouteResolver.PlaceResult pPlace = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/place/21.0287,+105.8524/@21.0000,105.8000,15z");
        Assert.assertNotNull(pPlace);
        Assert.assertEquals(21.0287, pPlace.lat, 1e-4);
        Assert.assertEquals(105.8524, pPlace.lon, 1e-4);

        RouteResolver.PlaceResult pDirSingle = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/dir//21.5823,105.8244/@21.3000,105.8000,12z");
        Assert.assertNotNull(pDirSingle);
        Assert.assertEquals(21.5823, pDirSingle.lat, 1e-4);
        Assert.assertEquals(105.8244, pDirSingle.lon, 1e-4);

        RouteResolver.PlaceResult pDirMulti = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/dir/21.0285,105.8542/21.5844,+105.8228/@21.3000,105.8000,10z");
        Assert.assertNotNull(pDirMulti);
        Assert.assertEquals(21.5844, pDirMulti.lat, 1e-4);
        Assert.assertEquals(105.8228, pDirMulti.lon, 1e-4);

        // !3d!4d beats @viewport, and !2dLON!3dLAT works too
        RouteResolver.PlaceResult p3d4d = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/place/B%E1%BA%BFn+xe+M%E1%BB%B9+%C4%90%C3%ACnh/@21.0000,105.7000,15z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d21.0286!4d105.7783");
        Assert.assertNotNull(p3d4d);
        Assert.assertEquals("Bến xe Mỹ Đình", p3d4d.name);
        Assert.assertEquals(21.0286, p3d4d.lat, 1e-4);
        Assert.assertEquals(105.7783, p3d4d.lon, 1e-4);

        RouteResolver.PlaceResult p2d3d = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/@21.0000,105.7000,15z/data=!3m1!1e3!2d105.8228056!3d21.5843889");
        Assert.assertNotNull(p2d3d);
        Assert.assertEquals(21.5843889, p2d3d.lat, 1e-5);
        Assert.assertEquals(105.8228056, p2d3d.lon, 1e-5);

        // Query parameter variants + optional '+' + label
        String[] queryUrls = new String[]{
                "https://maps.google.com/?q=loc:21.5823,105.8244",
                "https://www.google.com/maps/search/?api=1&query=%2B21.5823%2C%2B105.8244",
                "https://www.google.com/maps/dir/?api=1&destination=21.5823,+105.8244",
                "https://maps.google.com/?daddr=21.5823,105.8244",
                "https://maps.google.com/?ll=21.5823,105.8244",
                "https://maps.google.com/?sll=21.5823%2c105.8244",
                "https://maps.google.com/?center=21.5823,105.8244"
        };
        for (String u : queryUrls) {
            RouteResolver.PlaceResult qp = RouteResolver.extractCoordinatesFromMapsUrl(u);
            Assert.assertNotNull("Expected coordinates for " + u, qp);
            Assert.assertEquals(21.5823, qp.lat, 1e-4);
            Assert.assertEquals(105.8244, qp.lon, 1e-4);
        }

        RouteResolver.PlaceResult qWithParen = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://maps.google.com/?q=21.5823,105.8244+(Qu%C3%A1n+C%C3%A0+Ph%C3%AA)");
        Assert.assertNotNull(qWithParen);
        Assert.assertEquals("Quán Cà Phê", qWithParen.name);
        Assert.assertEquals(21.5823, qWithParen.lat, 1e-4);
        Assert.assertEquals(105.8244, qWithParen.lon, 1e-4);

        // Consent wrapper unwrapping
        RouteResolver.PlaceResult consentWrapped = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://consent.google.com/m?continue=https%3A%2F%2Fwww.google.com%2Fmaps%2Fsearch%2F21.5823%2C%2B105.8244%3Fentry%3Dttu&gl=VN&m=0");
        Assert.assertNotNull(consentWrapped);
        Assert.assertEquals(21.5823, consentWrapped.lat, 1e-4);
        Assert.assertEquals(105.8244, consentWrapped.lon, 1e-4);

        // Apple Maps links
        RouteResolver.PlaceResult apple = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://maps.apple.com/?address=Pho+Hue&ll=21.0156,105.8512&q=Diem+hen");
        Assert.assertNotNull(apple);
        Assert.assertEquals("Diem hen", apple.name);
        Assert.assertTrue(apple.subtitle.contains("Apple Maps"));
        Assert.assertEquals(21.0156, apple.lat, 1e-4);
        Assert.assertEquals(105.8512, apple.lon, 1e-4);

        RouteResolver.PlaceResult appleCoord = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://maps.apple.com/?coordinate=21.5823,+105.8244");
        Assert.assertNotNull(appleCoord);
        Assert.assertEquals(21.5823, appleCoord.lat, 1e-4);
        Assert.assertEquals(105.8244, appleCoord.lon, 1e-4);
    }

    @Test
    public void testDmsCoordinatesAndPlusCodes() throws Exception {
        // Plain text DMS (N/E and S/W)
        double[] dms1 = RouteResolver.parseDmsCoordinates("21°35'03.8\"N 105°49'22.1\"E");
        Assert.assertNotNull(dms1);
        Assert.assertEquals(21.584389, dms1[0], 1e-5);
        Assert.assertEquals(105.822806, dms1[1], 1e-5);

        double[] dmsSW = RouteResolver.parseDmsCoordinates("33° 52' 07.7\" S, 151° 12' 33.5\" W");
        Assert.assertNotNull(dmsSW);
        Assert.assertEquals(-33.868806, dmsSW[0], 1e-5);
        Assert.assertEquals(-151.209306, dmsSW[1], 1e-5);

        // Encoded & decoded DMS inside Google Maps URLs
        RouteResolver.PlaceResult urlDmsEnc = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/place/21%C2%B035%2703.8%22N+105%C2%B049%2722.1%22E");
        Assert.assertNotNull(urlDmsEnc);
        Assert.assertEquals(21.584389, urlDmsEnc.lat, 1e-5);
        Assert.assertEquals(105.822806, urlDmsEnc.lon, 1e-5);

        RouteResolver.PlaceResult urlDmsRaw = RouteResolver.extractCoordinatesFromMapsUrl(
                "https://www.google.com/maps/place/21°35'03.8\"N+105°49'22.1\"E/");
        Assert.assertNotNull(urlDmsRaw);
        Assert.assertEquals(21.584389, urlDmsRaw.lat, 1e-5);
        Assert.assertEquals(105.822806, urlDmsRaw.lon, 1e-5);

        // Plus Codes: full global and recovered short code
        double[] fullPlus = RouteResolver.decodePlusCode("7PH72VH2+CX", 0.0, 0.0, false);
        Assert.assertNotNull(fullPlus);
        Assert.assertEquals(21.0287, fullPlus[0], 0.0005);
        Assert.assertEquals(105.8524, fullPlus[1], 0.0005);

        double[] shortRecovered = RouteResolver.decodePlusCode("2VH2+CX", 21.0300, 105.8500, true);
        Assert.assertNotNull(shortRecovered);
        Assert.assertEquals(fullPlus[0], shortRecovered[0], 1e-6);
        Assert.assertEquals(fullPlus[1], shortRecovered[1], 1e-6);

        RouteResolver resolver = createResolver();
        RouteResolver.PlaceResult resolvedDms = resolver.resolveUrlLocationBlocking("21°35'03.8\"N 105°49'22.1\"E");
        Assert.assertNotNull(resolvedDms);
        Assert.assertEquals(21.584389, resolvedDms.lat, 1e-5);

        RouteResolver.PlaceResult resolvedPlus = resolver.resolveUrlLocationBlocking("7PH72VH2+CX");
        Assert.assertNotNull(resolvedPlus);
        Assert.assertEquals(21.0287, resolvedPlus.lat, 0.0005);
        Assert.assertEquals(105.8524, resolvedPlus.lon, 0.0005);
    }

    @Test
    public void testHtmlExtractionStaticmapUnicodeAndAppInitBeyond64Kb() {
        // 1. og:image staticmap: its centre is where Google guesses the caller's IP address is, only a marker is a pin
        String htmlStaticmap = "<html><head>"
                + "<meta content=\"Quán Phở Ngon - Google Maps\" property=\"og:title\">"
                + "<meta content=\"https://maps.google.com/maps/api/staticmap?center=21.5823%2C105.8244&amp;zoom=15&amp;size=900x900\" property=\"og:image\">"
                + "</head><body></body></html>";
        RouteResolver.HtmlMapsExtract extCentreOnly = RouteResolver.extractMapsDataFromHtml(
                htmlStaticmap, "https://www.google.com/maps/place/foo");
        Assert.assertNull(extCentreOnly.place);
        Assert.assertEquals("Quán Phở Ngon", extCentreOnly.titleHint);
        RouteResolver.HtmlMapsExtract extStatic = RouteResolver.extractMapsDataFromHtml(
                htmlStaticmap.replace("center=21.5823%2C105.8244", "center=21.1320%2C105.8865&amp;markers=21.5823%2C105.8244"),
                "https://www.google.com/maps/place/foo");
        Assert.assertNotNull(extStatic.place);
        Assert.assertEquals("Quán Phở Ngon", extStatic.place.name);
        Assert.assertEquals(21.5823, extStatic.place.lat, 1e-4);
        Assert.assertEquals(105.8244, extStatic.place.lon, 1e-4);

        // 2. Unicode/hex escaped JS redirect URLs
        String htmlEscaped = "<html><body><script>var u='https:\\u002F\\u002Fwww.google.com\\u002Fmaps\\u002Fsearch\\u002F21.5823,+105.8244\\u003Fentry\\u003dttu\\u0026foo\\x3d1\\x26bar\\x2f2';</script></body></html>";
        RouteResolver.HtmlMapsExtract extEsc = RouteResolver.extractMapsDataFromHtml(
                htmlEscaped, "https://maps.app.goo.gl/abc");
        Assert.assertNotNull(extEsc.place);
        Assert.assertEquals(21.5823, extEsc.place.lat, 1e-4);
        Assert.assertEquals(105.8244, extEsc.place.lon, 1e-4);

        // 3. APP_INITIALIZATION_STATE [null,null,LAT,LON] beyond 64KB (at ~95KB) beats offset staticmap center!
        StringBuilder pad = new StringBuilder(110000);
        pad.append("<html><head><meta content=\"https://maps.google.com/maps/api/staticmap?center=21.1320%2C105.8865&amp;zoom=10\" property=\"og:image\"></head><body>");
        for (int i = 0; i < 9500; i++) {
            pad.append("/*01234567*/");
        }
        pad.append("<script>window.APP_INITIALIZATION_STATE=[[[1000,105.8,21.5]],[\"pin\",[null,null,21.584389,105.822806]]];</script></body></html>");
        Assert.assertTrue(pad.length() > 90000);
        RouteResolver.HtmlMapsExtract extDeep = RouteResolver.extractMapsDataFromHtml(
                pad.toString(), "https://www.google.com/maps/place/dropped");
        Assert.assertNotNull(extDeep.place);
        Assert.assertEquals(21.584389, extDeep.place.lat, 1e-5);
        Assert.assertEquals(105.822806, extDeep.place.lon, 1e-5);

        // 4. <meta http-equiv="refresh"> and <link rel="canonical">
        String htmlRefresh = "<html><head><meta http-equiv=\"refresh\" content=\"0; url=https://www.google.com/maps/dir//21.5823,105.8244\"></head></html>";
        RouteResolver.HtmlMapsExtract extRef = RouteResolver.extractMapsDataFromHtml(htmlRefresh, "https://goo.gl/maps/x");
        Assert.assertNotNull(extRef.place);
        Assert.assertEquals(21.5823, extRef.place.lat, 1e-4);
        Assert.assertEquals(105.8244, extRef.place.lon, 1e-4);
    }

    @Test
    public void testEndToEndShortLinkMultiHopRedirectsAndUrlNonSearchGuard() throws Exception {
        final StringBuilder bigHtml = new StringBuilder(100000);
        bigHtml.append("<html><head><title>Cầu Nhật Tân - Google Maps</title></head><body>");
        for (int i = 0; i < 8000; i++) {
            bigHtml.append("<span>pad</span>");
        }
        bigHtml.append("<script>window.APP_INITIALIZATION_STATE=[null,null,21.0938,105.8199];</script></body></html>");

        final ServerSocket mockSs = new ServerSocket(0);
        final int mockPort = mockSs.getLocalPort();
        Thread serverThread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (!mockSs.isClosed()) {
                    try (Socket s = mockSs.accept()) {
                        s.setSoTimeout(3000);
                        InputStream in = s.getInputStream();
                        ByteArrayOutputStream reqBuf = new ByteArrayOutputStream();
                        int b;
                        while ((b = in.read()) != -1) {
                            reqBuf.write(b);
                            String cur = new String(reqBuf.toByteArray(), UTF8);
                            if (cur.contains("\r\n\r\n")) break;
                        }
                        String reqStr = new String(reqBuf.toByteArray(), UTF8);
                        String path = "/";
                        int sp1 = reqStr.indexOf(' ');
                        int sp2 = sp1 > 0 ? reqStr.indexOf(' ', sp1 + 1) : -1;
                        if (sp1 > 0 && sp2 > sp1) {
                            path = reqStr.substring(sp1 + 1, sp2);
                        }
                        OutputStream out = s.getOutputStream();
                        if (path.startsWith("/maps.app.goo.gl/pin")) {
                            String next = "http://127.0.0.1:" + mockPort + "/consent.google.com/m?continue="
                                    + java.net.URLEncoder.encode("http://127.0.0.1:" + mockPort + "/google.com/maps/htmlpin", "UTF-8");
                            String resp = "HTTP/1.1 302 Found\r\nLocation: " + next + "\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
                            out.write(resp.getBytes(UTF8));
                        } else if (path.startsWith("/google.com/maps/htmlpin")) {
                            byte[] body = bigHtml.toString().getBytes(UTF8);
                            String hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                                    + body.length + "\r\nConnection: close\r\n\r\n";
                            out.write(hdr.getBytes(UTF8));
                            out.write(body);
                        } else {
                            byte[] body = "<html><head><title>Google Maps</title></head><body>No coords</body></html>".getBytes(UTF8);
                            String hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "
                                    + body.length + "\r\nConnection: close\r\n\r\n";
                            out.write(hdr.getBytes(UTF8));
                            out.write(body);
                        }
                        out.flush();
                    } catch (IOException ignored) {
                        if (mockSs.isClosed()) break;
                    }
                }
            }
        }, "mock-maps-http");
        serverThread.setDaemon(true);
        serverThread.start();

        try {
            RouteResolver resolver = createResolver();
            // Pasted share text + multi-hop redirect + consent unwrap + >64KB APP_INITIALIZATION_STATE
            String shareText = "Ghim đã thả\nhttp://127.0.0.1:" + mockPort + "/maps.app.goo.gl/pin?g_st=ic";
            List<RouteResolver.PlaceResult> res = resolver.searchPlacesBlocking(shareText, 21.0, 105.8, true);
            Assert.assertEquals(1, res.size());
            Assert.assertEquals("Cầu Nhật Tân", res.get(0).name);
            Assert.assertEquals(21.0938, res.get(0).lat, 1e-4);
            Assert.assertEquals(105.8199, res.get(0).lon, 1e-4);

            // URL without coordinates or place name must throw clear error and NOT search Photon/Nominatim for raw URL!
            try {
                resolver.searchPlacesBlocking("Ghim đã thả\nhttp://127.0.0.1:" + mockPort + "/maps.app.goo.gl/nocoords", 21.0, 105.8, true);
                Assert.fail("Expected exception when URL yields no coordinates");
            } catch (Exception expected) {
                Assert.assertTrue(expected.getMessage().contains("Không tìm thấy tọa độ"));
            }

            try {
                resolver.resolveUrlLocationBlocking("https://www.google.com/maps/@?api=1&map_action=map");
                Assert.fail("Expected exception for non-coordinate Google Maps action URL");
            } catch (Exception expected) {
                Assert.assertTrue(expected.getMessage().contains("Không tìm thấy tọa độ"));
            }

            try {
                resolver.searchPlacesBlocking("https://example.com/no-coords-here", 21.0, 105.8, true);
                Assert.fail("Expected exception when non-maps URL yields no coordinates");
            } catch (Exception expected) {
                Assert.assertTrue(expected.getMessage().contains("Không tìm thấy tọa độ"));
            }
        } finally {
            mockSs.close();
        }
    }

    @Test
    public void testRemoteServerHttpConcurrencyErrorHandlingAndStrictEs5Js() throws Exception {
        // Verify ES5 JS compatibility and #linkHint completion paths in served HTML
        String html = RemoteServer.buildMobileHtml();
        Assert.assertTrue(html.contains("id='linkHint'"));
        Assert.assertTrue(html.contains("setLinkHint"));
        Assert.assertTrue(html.contains("fetchJsonWithTimeout"));
        Assert.assertTrue(html.contains("routeCardSticky"));
        Assert.assertTrue(html.contains("typeof AbortController!=='undefined'"));
        Assert.assertTrue(html.contains("Đã gửi lên xe:"));

        Matcher scriptM = Pattern.compile("<script>([\\s\\S]*?)</script>").matcher(html);
        Assert.assertTrue("Expected inline <script> in buildMobileHtml", scriptM.find());
        String js = scriptM.group(1);
        Assert.assertFalse("ES6 arrow function not allowed in Safari ES5 UI", js.contains("=>"));
        Assert.assertFalse("ES6 template literal not allowed", js.contains("`"));
        Assert.assertFalse("ES6 let declaration not allowed", Pattern.compile("\\blet\\s+[a-zA-Z_$]").matcher(js).find());
        Assert.assertFalse("ES6 const declaration not allowed", Pattern.compile("\\bconst\\s+[a-zA-Z_$]").matcher(js).find());
        Assert.assertFalse("ES6 async keyword not allowed", Pattern.compile("\\basync\\s+function").matcher(js).find());

        final AtomicInteger statusCalls = new AtomicInteger(0);
        RemoteServer server = new RemoteServer(new RemoteServer.Listener() {
            @Override
            public RemoteServer.StatusSnapshot getStatus() {
                statusCalls.incrementAndGet();
                RemoteServer.StatusSnapshot s = new RemoteServer.StatusSnapshot();
                s.gpsLocked = true;
                s.routeActive = false;
                return s;
            }

            @Override
            public List<YouTubeResolver.SearchItem> searchYouTube(String q, boolean n) {
                return Collections.emptyList();
            }

            @Override public void playFromRemote(String in, String t) {}
            @Override public void performAction(String a) {}
            @Override public void seekFromRemote(long posMs) {}
            @Override public String getYouTubeHistoryJson() { return "{\"ok\":true}"; }
            @Override public String getLocalMediaJson() { return "{\"ok\":true,\"items\":[]}"; }
            @Override public void playLocalMediaFromRemote(String uriOrTitle) {}

            @Override
            public String searchPlacesJson(String query) throws Exception {
                RouteResolver.PlaceResult p = RouteResolver.extractCoordinatesFromMapsUrl(query);
                if (p == null) throw new Exception("Không tìm thấy tọa độ trong link");
                JSONObject item = new JSONObject();
                item.put("name", p.name);
                item.put("subtitle", p.subtitle);
                item.put("lat", p.lat);
                item.put("lon", p.lon);
                JSONObject out = new JSONObject();
                out.put("ok", true);
                out.put("places", new JSONArray().put(item));
                return out.toString();
            }

            @Override public String getRoutePresetsJson() { return "{\"ok\":true}"; }
            @Override public String saveRoutePresetJson(String s, String n, String sub, double la, double lo) { return "{\"ok\":true}"; }

            @Override
            public String startRouteJson(String o, String v, double la, double lo, String n, String dq) throws Exception {
                Thread.sleep(350L);
                if ("boom".equals(dq)) {
                    throw new RuntimeException("Lỗi bất ngờ từ route");
                }
                JSONObject res = new JSONObject();
                res.put("ok", true);
                res.put("dest", n != null && !n.isEmpty() ? n : "Điểm ghim");
                res.put("summary", "12.5 km • 18 phút");
                res.put("steps", new JSONArray());
                return res.toString();
            }

            @Override public String selectRouteJson(int i) { return "{\"ok\":true}"; }
            @Override public void onServerReady(int port) {}
        }, 0);

        server.start();
        Socket idlePreconnect1 = null;
        Socket idlePreconnect2 = null;
        ExecutorService clients = Executors.newFixedThreadPool(4);
        try {
            final int port = server.waitUntilReadyPort(3000L);
            Assert.assertTrue("Port 0 must bind ephemeral port", port > 0);

            // Simulate 2 Safari preconnect sockets holding open without sending HTTP data
            idlePreconnect1 = new Socket("127.0.0.1", port);
            idlePreconnect2 = new Socket("127.0.0.1", port);

            // GET / returns mobile HTML cleanly
            HttpURLConnection homeConn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/").openConnection();
            Assert.assertEquals(200, homeConn.getResponseCode());
            String homeHtml = readAll(homeConn.getInputStream());
            Assert.assertTrue(homeHtml.contains("Dẫn đường ngay"));

            // Concurrent /api/route/go + rapid /api/status polling must all complete without starving!
            final CountDownLatch goStarted = new CountDownLatch(1);
            Future<String> goFuture = clients.submit(new Callable<String>() {
                @Override
                public String call() throws Exception {
                    goStarted.countDown();
                    return postJson("http://127.0.0.1:" + port + "/api/route/go",
                            "{\"destLat\":21.5823,\"destLon\":105.8244,\"destName\":\"Điểm ghim\"}");
                }
            });
            goStarted.await(2, TimeUnit.SECONDS);

            List<Future<String>> statusFutures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                statusFutures.add(clients.submit(new Callable<String>() {
                    @Override
                    public String call() throws Exception {
                        HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/api/status").openConnection();
                        c.setConnectTimeout(2000);
                        c.setReadTimeout(2000);
                        Assert.assertEquals(200, c.getResponseCode());
                        return readAll(c.getInputStream());
                    }
                }));
            }
            for (Future<String> sf : statusFutures) {
                JSONObject st = new JSONObject(sf.get(3, TimeUnit.SECONDS));
                Assert.assertTrue(st.getBoolean("gpsLocked"));
            }
            JSONObject goResp = new JSONObject(goFuture.get(4, TimeUnit.SECONDS));
            Assert.assertTrue(goResp.getBoolean("ok"));
            Assert.assertEquals("Điểm ghim", goResp.getString("dest"));
            Assert.assertEquals(4, statusCalls.get());

            // POST /api/route/search with Google Maps /maps/search/LAT,+LON
            String encUrl = java.net.URLEncoder.encode("https://www.google.com/maps/search/21.5823,+105.8244", "UTF-8");
            HttpURLConnection searchConn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/api/route/search?q=" + encUrl).openConnection();
            Assert.assertEquals(200, searchConn.getResponseCode());
            JSONObject searchResp = new JSONObject(readAll(searchConn.getInputStream()));
            Assert.assertTrue(searchResp.getBoolean("ok"));
            Assert.assertEquals(21.5823, searchResp.getJSONArray("places").getJSONObject(0).getDouble("lat"), 1e-4);

            // Malformed JSON body must return HTTP 400 JSON error rather than hanging/dropping socket!
            HttpURLConnection badConn = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/api/route/go").openConnection();
            badConn.setRequestMethod("POST");
            badConn.setDoOutput(true);
            badConn.setConnectTimeout(2000);
            badConn.setReadTimeout(2000);
            badConn.getOutputStream().write("{not-valid-json".getBytes(UTF8));
            Assert.assertEquals(400, badConn.getResponseCode());
            JSONObject badJson = new JSONObject(readAll(badConn.getErrorStream()));
            Assert.assertFalse(badJson.getBoolean("ok"));
            Assert.assertTrue(badJson.getString("error").length() > 0);

            // Listener exception must return JSON error cleanly rather than hanging
            JSONObject boomJson = new JSONObject(postJson("http://127.0.0.1:" + port + "/api/route/go", "{\"destQuery\":\"boom\"}"));
            Assert.assertFalse(boomJson.getBoolean("ok"));
            Assert.assertEquals("Lỗi bất ngờ từ route", boomJson.getString("error"));
        } finally {
            if (idlePreconnect1 != null) try { idlePreconnect1.close(); } catch (IOException ignored) {}
            if (idlePreconnect2 != null) try { idlePreconnect2.close(); } catch (IOException ignored) {}
            clients.shutdownNow();
            server.stop();
        }
    }

    private static String postJson(String url, String body) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.getOutputStream().write(body.getBytes(UTF8));
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        return readAll(is);
    }

    private static String readAll(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) {
            baos.write(buf, 0, n);
        }
        return new String(baos.toByteArray(), UTF8);
    }
}
