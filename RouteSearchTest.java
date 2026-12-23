package com.car.kitkatlauncher;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Tìm đường qua mạng với các máy chủ giả: máy chủ nào nhanh thì đường của nó hiện trước. */
public class RouteSearchTest {

    private static final String VALHALLA = "valhalla1.openstreetmap.de";
    private static final String OSRM = "router.project-osrm.org";

    /** Hai con đường khác hẳn nhau từ A tới B. */
    private static final double[][] WEST = {{21.00, 21.02, 21.04, 21.06, 21.08}, {105.80, 105.78, 105.77, 105.78, 105.80}};
    private static final double[][] EAST = {{21.00, 21.02, 21.04, 21.06, 21.08}, {105.80, 105.82, 105.83, 105.82, 105.80}};
    private static final double[][] MIDDLE = {{21.00, 21.02, 21.04, 21.06, 21.08}, {105.80, 105.80, 105.80, 105.80, 105.80}};

    private interface Server {
        /** @return nội dung trả lời; ném lỗi nếu máy chủ hỏng */
        String answer(String request) throws Exception;
    }

    private static final class HttpError extends Exception {
        private static final long serialVersionUID = 1L;
        final int code;

        HttpError(int code) {
            this.code = code;
        }
    }

    private final Map<String, Server> servers = new ConcurrentHashMap<>();
    private final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    private final List<String> reports = Collections.synchronizedList(new ArrayList<>());
    private final List<Long> reportTimes = Collections.synchronizedList(new ArrayList<>());
    private RouteResolver resolver;
    private long startedAt;

    @Before
    public void setUp() {
        NetHealthChecker.resetStateForTest();
        NetHealthChecker.setReachabilityForTest(() -> true);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            String body = "";
            if (request.body() != null) {
                Buffer sent = new Buffer();
                request.body().writeTo(sent);
                body = sent.readUtf8();
            }
            asked.add(request.url() + " " + body);
            int code = 200;
            String answer = "{}";
            try {
                answer = servers.get(request.url().host()).answer(request.url() + " " + body);
            } catch (HttpError e) {
                code = e.code;
            } catch (java.io.IOException e) {
                throw e;
            } catch (Exception e) {
                throw new java.io.IOException(e);
            }
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("")
                    .body(ResponseBody.create(MediaType.parse("application/json"), answer)).build();
        }).build();
        resolver = new RouteResolver(null, client);
        startedAt = System.nanoTime();
    }

    @After
    public void tearDown() {
        NetHealthChecker.resetStateForTest();
    }

    // ------------------------------------------------------------------ máy chủ giả

    private static Server after(long ms, String answer) {
        return request -> {
            Thread.sleep(ms);
            return answer;
        };
    }

    private static Server fails(int code) {
        return request -> {
            throw new HttpError(code);
        };
    }

    private static Server unreachable() {
        return request -> {
            throw new SocketTimeoutException("timeout");
        };
    }

    private static String encode(double[][] line) {
        StringBuilder out = new StringBuilder();
        long[] last = new long[2];
        for (int i = 0; i < line[0].length; i++) {
            for (int axis = 0; axis < 2; axis++) {
                long value = Math.round(line[axis][i] * 1e6);
                long delta = value - last[axis];
                last[axis] = value;
                long bits = delta < 0 ? ~(delta << 1) : delta << 1;
                while (bits >= 0x20) {
                    out.append((char) ((0x20 | (bits & 0x1f)) + 63));
                    bits >>= 5;
                }
                out.append((char) (bits + 63));
            }
        }
        return out.toString();
    }

    private static JSONObject trip(double[][] line, double km, double seconds, String street) throws Exception {
        return new JSONObject()
                .put("summary", new JSONObject().put("length", km).put("time", seconds).put("has_toll", false))
                .put("legs", new JSONArray().put(new JSONObject().put("shape", encode(line)).put("maneuvers", new JSONArray()
                        .put(new JSONObject().put("type", 1).put("instruction", "Đi về hướng bắc trên " + street + ".")
                                .put("street_names", new JSONArray().put(street)).put("begin_shape_index", 0).put("length", km / 2))
                        .put(new JSONObject().put("type", 10).put("instruction", "Rẽ phải vào " + street + ".")
                                .put("street_names", new JSONArray().put(street)).put("begin_shape_index", 2).put("length", km / 2))
                        .put(new JSONObject().put("type", 4).put("instruction", "Đã tới nơi.")
                                .put("begin_shape_index", 4).put("length", 0)))));
    }

    private static String valhalla(double[][] line, double km, double seconds, String street) throws Exception {
        return new JSONObject().put("trip", trip(line, km, seconds, street)).toString();
    }

    private static String osrm(double[][] line, double km, double seconds, String street) throws Exception {
        JSONArray junk = new JSONArray().put(new JSONObject().put("bearings", new JSONArray("[10,190]"))
                .put("classes", new JSONArray().put("ngoặc ] và \" trong chữ")).put("location", new JSONArray("[105.8,21.0]")));
        JSONArray steps = new JSONArray();
        String[][] turns = {{"depart", ""}, {"turn", "right"}, {"arrive", ""}};
        int[] at = {0, 2, 4};
        for (int i = 0; i < turns.length; i++) {
            steps.put(new JSONObject().put("intersections", junk).put("name", street).put("geometry", "??")
                    .put("distance", i < 2 ? km * 500 : 0)
                    .put("maneuver", new JSONObject().put("type", turns[i][0]).put("modifier", turns[i][1])
                            .put("location", new JSONArray().put(line[1][at[i]]).put(line[0][at[i]]))));
        }
        return new JSONObject().put("code", "Ok").put("routes", new JSONArray().put(new JSONObject()
                .put("distance", km * 1000).put("duration", seconds).put("geometry", encode(line))
                .put("legs", new JSONArray().put(new JSONObject().put("summary", street).put("steps", steps))))).toString();
    }

    private static RouteResolver.RouteQuery query(int preference) {
        return new RouteResolver.RouteQuery(21.00, 105.80, "Vị trí xe", Double.NaN, Double.NaN, "",
                21.08, 105.80, "Đích", new RouteResolver.RouteOptions(preference, false, "", false));
    }

    private boolean report(List<RouteResolver.RouteData> routes, boolean complete) {
        StringBuilder names = new StringBuilder();
        for (RouteResolver.RouteData route : routes) {
            names.append(names.length() > 0 ? "|" : "").append(route.roadSummary);
        }
        reports.add(names + (complete ? "!" : ""));
        reportTimes.add((System.nanoTime() - startedAt) / 1_000_000L);
        return true;
    }

    private int countAsked(String part) {
        int count = 0;
        for (String request : asked.toArray(new String[0])) {
            if (request.contains(part)) count++;
        }
        return count;
    }

    // ------------------------------------------------------------------ kiểm tra

    @Test
    public void fastServerShowsItsRouteWhileTheSlowOneIsStillThinking() throws Exception {
        servers.put(OSRM, after(20, osrm(WEST, 11, 900, "Đường Tây")));
        servers.put(VALHALLA, after(1_500, valhalla(EAST, 11.5, 700, "Đường Đông")));
        resolver.findRoutes(query(MapDisplaySettings.ROUTE_PREF_BALANCED), this::report);

        assertEquals("Đường Tây", reports.get(0));
        assertTrue("hiện sau " + reportTimes.get(0) + " ms", reportTimes.get(0) < 1_300);
        assertEquals("đường đã hiện giữ nguyên chỗ dù đường sau nhanh hơn", "Đường Tây|Đường Đông!",
                reports.get(reports.size() - 1));
    }

    @Test
    public void answersThatComeTogetherAreRankedTogether() throws Exception {
        servers.put(OSRM, after(10, osrm(WEST, 11, 900, "Đường Tây")));
        servers.put(VALHALLA, after(150, valhalla(EAST, 11.5, 700, "Đường Đông")));
        List<RouteResolver.RouteData> last = new ArrayList<>();
        resolver.findRoutes(query(MapDisplaySettings.ROUTE_PREF_BALANCED), (routes, complete) -> {
            last.clear();
            last.addAll(routes);
            return report(routes, complete);
        });
        assertEquals("Đường Đông|Đường Tây", reports.get(0));
        RouteResolver.RouteData best = last.get(0);
        assertEquals("Nhanh nhất", best.strategyTag);
        assertEquals("Valhalla", best.providerTag);
        assertEquals("Ngắn nhất", last.get(1).strategyTag);
        assertEquals(3, best.steps.size());
        assertEquals("máy chủ ghi rẽ phải nhưng đường vòng sang trái", "Rẽ trái • Đường Đông", best.steps.get(1).instructionVi);
        assertEquals(2, best.steps.get(1).polyIdx);
        assertEquals("Rẽ phải • Đường Tây", last.get(1).steps.get(1).instructionVi);
        assertEquals("Đến: Đích", last.get(1).steps.get(2).instructionVi);
        assertEquals(21.04, last.get(1).polyLats[2], 1e-6);
        assertEquals(105.77, last.get(1).polyLons[2], 1e-6);
    }

    @Test
    public void asksForARouteWithoutExpresswayOnlyWhenEveryRouteUsesOne() throws Exception {
        servers.put(OSRM, after(10, osrm(WEST, 11, 900, "CT.07")));
        servers.put(VALHALLA, request -> request.contains("\"use_highways\":0,") || request.contains("\"use_highways\":0}")
                || request.contains("\"use_highways\":0.0")
                ? valhalla(MIDDLE, 9.5, 1300, "Đường làng") : valhalla(EAST, 11.5, 700, "CT.01"));
        resolver.findRoutes(query(MapDisplaySettings.ROUTE_PREF_BALANCED), this::report);
        assertEquals("CT.01|CT.07", reports.get(0));
        assertEquals("CT.01|CT.07|Đường làng!", reports.get(reports.size() - 1));
        assertEquals("đủ ba đường khác nhau thì không hỏi thêm đường ngắn nhất", 2, countAsked(VALHALLA));
    }

    @Test
    public void osrmIsNotAskedWhenExpresswaysMustBeAvoided() throws Exception {
        servers.put(OSRM, after(0, osrm(WEST, 11, 900, "CT.07")));
        servers.put(VALHALLA, after(50, valhalla(MIDDLE, 9.5, 1300, "Đường làng")));
        resolver.findRoutes(query(MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY), this::report);
        assertEquals("Đường làng", reports.get(0).replace("!", ""));
        assertEquals(0, countAsked(OSRM));

        // Máy chủ chính hỏng thì có còn hơn không, nhưng phải nói rõ là đường này có cao tốc.
        servers.put(VALHALLA, fails(504));
        AtomicReference<String> tag = new AtomicReference<>();
        resolver.findRoutes(query(MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY), (routes, complete) -> {
            tag.set(routes.get(0).strategyTag);
            return true;
        });
        assertEquals("Có cao tốc", tag.get());
    }

    @Test
    public void failuresAreExplained() {
        servers.put(OSRM, fails(400));
        servers.put(VALHALLA, fails(400));
        assertEquals("Không có đường ô tô nối hai điểm này", failure());

        servers.put(OSRM, unreachable());
        servers.put(VALHALLA, fails(503));
        assertTrue(failure().startsWith("Máy chủ tìm đường chưa trả lời"));
        assertTrue(reports.isEmpty());
    }

    private String failure() {
        try {
            resolver.findRoutes(query(MapDisplaySettings.ROUTE_PREF_BALANCED), this::report);
        } catch (Exception e) {
            return e.getMessage();
        }
        fail("phải báo lỗi");
        return null;
    }

    @Test
    public void rerouteTakesTheFirstAnswerAndUsesTheHeadingOfTheCar() throws Exception {
        servers.put(OSRM, after(10, osrm(WEST, 11, 900, "Đường Tây")));
        servers.put(VALHALLA, after(3_000, valhalla(EAST, 11.5, 700, "Đường Đông")));
        double[][] old = MIDDLE;
        RouteResolver.RouteData oldRoute = new RouteResolver.RouteData("Vị trí xe", "Đích", "", "", 21.0, 105.8,
                Double.NaN, Double.NaN, false, 21.08, 105.8, 9_000, 800, old[0], old[1], Collections.emptyList());
        RouteResolver.RouteQuery query = RouteResolver.RouteQuery.reroute(
                21.001, 105.799, 93.4, oldRoute, false, RouteResolver.RouteOptions.DEFAULT);
        resolver.findReroute(query, oldRoute, 0, 120.0, this::report);
        assertEquals(Collections.singletonList("Đường Tây!"), reports);
        assertTrue(reportTimes.get(0) < 1_500);
        assertEquals(1, countAsked("&bearings=93,55;"));
        assertEquals(1, countAsked("\"heading\":93"));
    }

    @Test
    public void aRefusedHeadingIsAskedAgainWithoutIt() throws Exception {
        Server pickyOsrm = request -> {
            if (request.contains("bearings")) throw new HttpError(400);
            return osrm(WEST, 11, 900, "Đường Tây");
        };
        servers.put(OSRM, pickyOsrm);
        servers.put(VALHALLA, unreachable());
        RouteResolver.RouteData oldRoute = new RouteResolver.RouteData("Vị trí xe", "Đích", "", "", 21.0, 105.8,
                Double.NaN, Double.NaN, false, 21.08, 105.8, 9_000, 800, MIDDLE[0], MIDDLE[1], Collections.emptyList());
        resolver.findReroute(RouteResolver.RouteQuery.reroute(
                21.001, 105.799, 93.4, oldRoute, false, RouteResolver.RouteOptions.DEFAULT), oldRoute, 0, 120.0, this::report);
        assertEquals(Collections.singletonList("Đường Tây!"), reports);
        assertEquals(2, countAsked(OSRM));
    }

    @Test
    public void aNewSearchReplacesTheOneStillRunning() throws Exception {
        servers.put(OSRM, request -> request.contains("21.080000")
                ? after(20_000, "{}").answer(request) : osrm(WEST, 11, 900, "Đường Tây"));
        servers.put(VALHALLA, request -> request.contains("21.08,") || request.contains("21.08}")
                ? after(20_000, "{}").answer(request) : valhalla(EAST, 11.5, 700, "Đường Đông"));
        CountDownLatch firstEnded = new CountDownLatch(1);
        List<String> firstReports = Collections.synchronizedList(new ArrayList<>());
        Thread first = new Thread(() -> {
            try {
                resolver.findRoutes(query(MapDisplaySettings.ROUTE_PREF_BALANCED), (routes, complete) -> firstReports.add("có"));
                firstEnded.countDown();
            } catch (Exception unexpected) {
                firstReports.add(unexpected.toString());
            }
        });
        first.start();
        Thread.sleep(200);
        RouteResolver.RouteQuery elsewhere = new RouteResolver.RouteQuery(21.00, 105.80, "Vị trí xe",
                Double.NaN, Double.NaN, "", 21.07, 105.80, "Nơi khác", RouteResolver.RouteOptions.DEFAULT);
        resolver.findRoutes(elsewhere, this::report);
        assertTrue(firstEnded.await(2, TimeUnit.SECONDS));
        assertTrue(firstReports.toString(), firstReports.isEmpty());
        assertFalse(reports.isEmpty());
    }

    @Test
    public void bulkyArraysAreEmptiedWithoutTouchingTheRest() {
        assertEquals("{\"a\":[],\"b\":[1],\"c\":{\"a\":[]}}",
                RouteResolver.emptyArrays("{\"a\":[{\"x\":[1,2]},\"]\\\"]\"],\"b\":[1],\"c\":{\"a\":[]}}", "a"));
        assertEquals("{\"b\":[1]}", RouteResolver.emptyArrays("{\"b\":[1]}", "a"));
    }

    @Test
    public void sameRoadWithDifferentVerticesIsOneRoute() {
        double[] denseLats = new double[41];
        double[] denseLons = new double[41];
        for (int i = 0; i <= 40; i++) {
            // Dày điểm ở nửa đầu, thưa ở nửa sau, vẫn nằm trên đúng con đường WEST.
            double along = i <= 30 ? i / 15.0 : 2.0 + (i - 30) / 5.0;
            int seg = Math.min(3, (int) along);
            denseLats[i] = WEST[0][seg] + (WEST[0][seg + 1] - WEST[0][seg]) * (along - seg);
            denseLons[i] = WEST[1][seg] + (WEST[1][seg + 1] - WEST[1][seg]) * (along - seg);
        }
        RouteResolver.RouteData sparse = route(WEST[0], WEST[1], 11_000);
        assertTrue(RouteResolver.isSameCorridorRoute(sparse, route(denseLats, denseLons, 11_150)));
        assertTrue(RouteResolver.isSameCorridorRoute(route(denseLats, denseLons, 11_150), sparse));
        assertFalse(RouteResolver.isSameCorridorRoute(sparse, route(EAST[0], EAST[1], 11_000)));
    }

    private static RouteResolver.RouteData route(double[] lats, double[] lons, double meters) {
        return new RouteResolver.RouteData("A", "B", "", "", lats[0], lons[0], Double.NaN, Double.NaN, false,
                lats[lats.length - 1], lons[lons.length - 1], meters, 900, lats, lons, Collections.emptyList());
    }

    @Test
    public void laterRoutesAreAddedAtTheEndAndTheListStaysShort() {
        List<RouteResolver.RouteData> shown = RouteResolver.extendPicks(Collections.emptyList(),
                Collections.singletonList(route(WEST[0], WEST[1], 11_000)), RouteResolver.RouteOptions.DEFAULT, false);
        List<RouteResolver.RouteData> found = new ArrayList<>(shown);
        found.addAll(Arrays.asList(route(MIDDLE[0], MIDDLE[1], 9_000), route(EAST[0], EAST[1], 11_500)));
        for (int i = 1; i <= 3; i++) {
            double[] lons = EAST[1].clone();
            lons[2] += 0.01 * i;
            found.add(route(EAST[0], lons, 12_000 + 500 * i));
        }
        List<RouteResolver.RouteData> more = RouteResolver.extendPicks(shown, found, RouteResolver.RouteOptions.DEFAULT, false);
        assertEquals(4, more.size());
        assertTrue(more.get(0).isSameRouteAs(shown.get(0)));
        assertNull("không có đường nào bị lặp", duplicateIn(more));
    }

    private static String duplicateIn(List<RouteResolver.RouteData> routes) {
        for (int i = 0; i < routes.size(); i++) {
            for (int j = i + 1; j < routes.size(); j++) {
                if (RouteResolver.isSameCorridorRoute(routes.get(i), routes.get(j))) return i + "=" + j;
            }
        }
        return null;
    }
}
