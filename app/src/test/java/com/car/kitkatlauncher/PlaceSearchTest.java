package com.car.kitkatlauncher;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Tìm địa điểm: kết quả có sẵn trong máy hiện trước, máy chủ bổ sung sau. */
public class PlaceSearchTest {

    private static final double CAR_LAT = 21.03;
    private static final double CAR_LON = 105.80;

    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private volatile long photonDelayMs = 0L;
    private volatile int photonCode = 200;
    private volatile String[] photonNames = {};
    private volatile double[][] photonCoords = {};
    private volatile String photonBox;
    private RouteResolver resolver;

    @Before
    public void setUp() {
        NetHealthChecker.resetStateForTest();
        NetHealthChecker.setReachabilityForTest(() -> true);
        resolver = new RouteResolver(null, new OkHttpClient.Builder().addInterceptor(chain -> {
            String host = chain.request().url().host();
            asked.add(host.startsWith("photon") ? "photon:" + chain.request().url().queryParameter("q") : "nominatim");
            int code = 200;
            String body;
            try {
                if (host.startsWith("photon")) {
                    Thread.sleep(photonDelayMs);
                    code = photonCode;
                    photonBox = chain.request().url().queryParameter("bbox");
                    JSONArray features = new JSONArray();
                    for (int i = 0; i < photonNames.length; i++) {
                        String name = photonNames[i];
                        double[] at = i < photonCoords.length ? photonCoords[i] : new double[]{21.04, 105.81};
                        features.put(new JSONObject()
                                .put("geometry", new JSONObject().put("coordinates", new JSONArray().put(at[1]).put(at[0])))
                                .put("properties", new JSONObject().put("name", name).put("city", "Hà Nội")));
                    }
                    body = new JSONObject().put("features", features).toString();
                } else {
                    body = new JSONArray().put(new JSONObject().put("lat", "21.05").put("lon", "105.82")
                            .put("display_name", "Số 5 phố Lạ, Hà Nội")).toString();
                }
            } catch (Exception e) {
                throw new java.io.IOException(e);
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                    .body(ResponseBody.create(MediaType.parse("application/json"), body)).build();
        }).build());
    }

    @After
    public void tearDown() {
        NetHealthChecker.resetStateForTest();
    }

    private static List<String> names(List<RouteResolver.PlaceResult> places) {
        List<String> out = new ArrayList<>();
        for (RouteResolver.PlaceResult place : places) out.add(place.name);
        return out;
    }

    @Test
    public void whatTheCarAlreadyKnowsIsShownBeforeTheServerAnswers() throws Exception {
        photonDelayMs = 800;
        photonNames = new String[]{"Bến xe Mỹ Đình 2"};
        long start = System.nanoTime();
        List<String> reports = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        resolver.suggestPlaces("ben xe my dinh", CAR_LAT, CAR_LON, true, (places, complete) -> {
            reports.add(names(places) + (complete ? "!" : ""));
            times.add((System.nanoTime() - start) / 1_000_000L);
        });
        assertEquals("[Bến xe Mỹ Đình]", reports.get(0));
        assertTrue("sau " + times.get(0) + " ms", times.get(0) < 600);
        assertEquals("[Bến xe Mỹ Đình, Bến xe Mỹ Đình 2]!", reports.get(reports.size() - 1));
        assertFalse("không hỏi Nominatim khi đang gõ", asked.contains("nominatim"));
    }

    @Test
    public void pressingSearchAfterTypingDoesNotAskTheServerAgain() throws Exception {
        photonNames = new String[]{"Quán Lạ", "Quán Lạ 2", "Quán Lạ 3", "Quán Lạ 4"};
        resolver.suggestPlaces("quán lạ", CAR_LAT, CAR_LON, true, (places, complete) -> { });
        int before = asked.size();
        assertEquals("Quán Lạ", resolver.searchPlacesBlocking("Quán lạ ", CAR_LAT, CAR_LON, true).get(0).name);
        assertEquals(before, asked.size());
        // Xe đã đi xa thì hỏi lại, vì gợi ý phụ thuộc chỗ xe đang đứng.
        resolver.searchPlacesBlocking("Quán lạ", CAR_LAT + 0.1, CAR_LON, true);
        assertTrue(asked.size() > before);

        // Phần gợi ý chỉ được một nơi thì lúc bấm tìm phải hỏi cho kỹ, vì máy sẽ lấy luôn kết quả đầu tiên.
        photonNames = new String[]{"Quán Xa"};
        resolver.suggestPlaces("quán xa", CAR_LAT, CAR_LON, true, (places, complete) -> { });
        assertFalse(asked.contains("nominatim"));
        resolver.searchPlacesBlocking("quán xa", CAR_LAT, CAR_LON, true);
        assertTrue(asked.contains("nominatim"));
        int after = asked.size();
        resolver.searchPlacesBlocking("quán xa", CAR_LAT, CAR_LON, true);
        assertEquals(after, asked.size());
    }

    @Test
    public void theSecondServerHelpsWhenTheFirstIsDownOrKnowsLittle() throws Exception {
        photonCode = 502;
        assertEquals(Collections.singletonList("Số 5 phố Lạ"),
                names(resolver.searchPlacesBlocking("số 5 phố lạ", CAR_LAT, CAR_LON, true)));

        asked.clear();
        photonCode = 200;
        photonNames = new String[]{"Phố Lạ 2"};
        List<String> found = names(resolver.searchPlacesBlocking("phố lạ", CAR_LAT, CAR_LON, true));
        assertTrue(found.toString(), found.containsAll(Arrays.asList("Phố Lạ 2", "Số 5 phố Lạ")));
        assertTrue(asked.contains("nominatim"));

        asked.clear();
        photonNames = new String[]{"Hồ A", "Hồ B", "Hồ C", "Hồ D"};
        resolver.searchPlacesBlocking("hồ", CAR_LAT, CAR_LON, true);
        assertFalse(asked.contains("nominatim"));
    }

    /** Kết quả thật khi gõ "ho guom" ở Thái Nguyên: ba nơi trùng tên hoàn toàn đều ở Đức và Canada. */
    @Test
    public void aPlaceWithTheSameNameAbroadIsNeverChosen() throws Exception {
        photonNames = new String[]{"Ho Guom", "Ho Guom", "Hồ Gươm", "Hồ Gươm Plaza"};
        photonCoords = new double[][]{{48.176, 11.566}, {47.768, 9.171}, {45.391, -75.757}, {20.978, 105.786}};
        List<String> found = names(resolver.searchPlacesBlocking("ho guom", 21.47, 105.85, true));
        assertEquals("chính là hồ Hoàn Kiếm", "Hồ Hoàn Kiếm (Hồ Gươm)", found.get(0));
        assertTrue(found.contains("Hồ Gươm Plaza"));
        assertFalse(found.toString(), found.contains("Ho Guom") || found.contains("Hồ Gươm"));
        assertEquals("chỉ hỏi máy chủ những nơi quanh Việt Nam", "101.8,8.0,109.9,23.6", photonBox);
        assertEquals("Hồ Hoàn Kiếm (Hồ Gươm)",
                resolver.searchPlacesBlocking("hồ hoàn kiếm", 21.47, 105.85, true).get(0).name);

        // Từ Hà Nội vào tận Cà Mau vẫn tìm được.
        assertFalse(RouteResolver.isOutOfReach(21.03, 105.85, 8.60, 104.72));
        assertTrue(RouteResolver.isOutOfReach(21.03, 105.85, 48.176, 11.566));
    }

    @Test
    public void typingOnReplacesTheSuggestionsStillUnderWay() throws Exception {
        photonDelayMs = 5_000;
        CountDownLatch oldEnded = new CountDownLatch(1);
        Thread old = new Thread(() -> {
            try {
                resolver.suggestPlaces("quan", CAR_LAT, CAR_LON, true, (places, complete) -> { });
            } catch (Exception ignored) {
            }
            oldEnded.countDown();
        });
        old.start();
        Thread.sleep(200);
        photonDelayMs = 0;
        photonNames = new String[]{"Quán Lạ"};
        resolver.suggestPlaces("quan la", CAR_LAT, CAR_LON, true, (places, complete) -> { });
        assertTrue(oldEnded.await(2, TimeUnit.SECONDS));
    }

    @Test
    public void samePlaceFromTwoSourcesIsListedOnce() {
        List<RouteResolver.PlaceResult> found = Arrays.asList(
                new RouteResolver.PlaceResult("Chợ Đồng Xuân", "Hà Nội", 21.0380, 105.8500),
                new RouteResolver.PlaceResult("chợ đồng xuân", "Hoàn Kiếm", 21.0381, 105.8502),
                new RouteResolver.PlaceResult("Chợ Đồng Xuân", "Nơi khác", 20.0, 105.0),
                new RouteResolver.PlaceResult("Hàng Đồng Xuân", "Hà Nội", 21.0385, 105.8495));
        List<RouteResolver.PlaceResult> ranked = RouteResolver.rankPlaces(found, "cho dong xuan", 21.03, 105.85, true);
        assertEquals(3, ranked.size());
        assertEquals("Chợ Đồng Xuân", ranked.get(0).name);
        assertEquals(21.0380, ranked.get(0).lat, 1e-9);
    }
}
