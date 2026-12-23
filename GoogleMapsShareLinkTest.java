package com.car.kitkatlauncher;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Links shared from the Google Maps phone app only carry a place name and a feature id (q=...&ftid=...). The page
 * behind them is centred on where Google thinks the caller's IP address is, which must never become the destination.
 * The payloads below were recorded from Google on 2026-12-22 for a real shop in Thái Nguyên.
 */
public class GoogleMapsShareLinkTest {

    private static final String SHOP_NAME = "Rửa xe và Làm đẹp xe Mạnh Giáp";
    private static final String SHOP_TEXT = SHOP_NAME + ", HV53+92W, Đ. Dốc, Tích Lương, Thái Nguyên";
    private static final String SHOP_FTID = "0x313521891571bb9b:0x8d8e648390afe256";
    private static final double SHOP_LAT = 21.5584766;
    private static final double SHOP_LON = 105.8525862;

    /** Centre Google guessed from the network's IP address: Đông Anh, Hà Nội, 47 km from the shop. */
    private static final double IP_LAT = 21.1320832;
    private static final double IP_LON = 105.8865152;

    private static final double CAR_LAT = 21.5785;
    private static final double CAR_LON = 105.8300;

    private static final String SHORT_LINK = "https://maps.app.goo.gl/Z3hCoc8zC6HabcdE7?g_st=ic";
    private static final String IPHONE_TARGET = "https://maps.google.com?q=" + enc(SHOP_TEXT) + "&ftid=" + SHOP_FTID
            + "&entry=gps&shh=CAE&lucs=,94297699,100826475&g_ep=CAISEjI2&skid=5653c1e3-b8b3-46cb&g_st=ic";

    private static final String SHOP_EMBED = "<!DOCTYPE html><html><body><div id=\"mapDiv\"></div><script>function onEmbedLoad() {"
            + "initEmbed([null,null,null,null,null,[[[2,\"spotlit\",null,null]],null,null,[[null,[[[\"3545777154278144923\","
            + "\"10200200722271691350\"],\"/g/11sjwhby4t\",null,[215584766,1058525862],null,\"gcid:car_wash\"],0]]]],null,[\"vi\",\"\"],"
            + "null,null,null,[[[3000,105.8525862,21.5584766],[0,0,0],null,13.10000038146973],null,0,"
            + "[[\"0x313521891571bb9b:0x8d8e648390afe256\",\"HV53+92W Rửa xe và Làm đẹp xe Mạnh Giáp, Đ. Dốc, Tích Lương, Thái Nguyên\","
            + "[21.5584766,105.8525862],\"10200200722271691350\"],\"Rửa xe và Làm đẹp xe Mạnh Giáp\","
            + "[\"HV53+92W, Đ. Dốc\",\"Tích Lương\",\"Thái Nguyên\"],4,\"1 bài đánh giá\","
            + "\"https://search.google.com/local/reviews?placeid=ChIJm7txFYkhNTERVuKvkINkjo0\\u0026q=*\"]]);}</script></body></html>";

    /** Embed page when Google knows no such place: the only coordinates left are the requested map centre. */
    private static final String EMBED_WITHOUT_PLACE = "<html><script>initEmbed([null,null,null,null,null,[],null,[\"vi\",\"\"],"
            + "null,null,null,[[[30000," + IP_LON + "," + IP_LAT + "],[0,0,0],null,13.10000038146973],null,0],null,[1]]);</script></html>";

    private final List<String> requests = Collections.synchronizedList(new ArrayList<String>());

    @Before
    public void setUp() {
        NetHealthChecker.resetStateForTest();
    }

    @After
    public void tearDown() {
        NetHealthChecker.resetStateForTest();
    }

    // ---------------------------------------------------------------- the reported bug

    @Test
    public void iphoneShareLinkGoesToThePinnedShop() throws Exception {
        RouteResolver resolver = resolver(new Google() {
            @Override
            public String answer(String url) {
                if (url.startsWith("https://maps.app.goo.gl/")) return "302 " + IPHONE_TARGET;
                if (isEmbed(url)) return url.contains(SHOP_FTID.replace(":", "%3A")) ? SHOP_EMBED : EMBED_WITHOUT_PLACE;
                return genericMapsShell();
            }
        });

        List<RouteResolver.PlaceResult> found = resolver.searchPlacesBlocking(SHORT_LINK, CAR_LAT, CAR_LON, true);

        Assert.assertEquals(1, found.size());
        assertIsShop(found.get(0), 1.0);
        Assert.assertEquals(SHOP_NAME, found.get(0).name);
        Assert.assertEquals("HV53+92W, Đ. Dốc, Tích Lương, Thái Nguyên • Google Maps (21.55848, 105.85259)", found.get(0).subtitle);
        Assert.assertEquals("Chỉ cần mở link rút gọn rồi hỏi đúng mã địa điểm: " + requests, 2, requests.size());

        // "Dẫn đường ngay" right after the preview must reuse the answer, even with the network gone
        assertIsShop(resolver.resolveUrlLocationBlocking(SHORT_LINK), 1.0);
        Assert.assertEquals(2, requests.size());
    }

    @Test
    public void androidShareLinkAndCidLinkGoToTheSamePlace() throws Exception {
        Google google = new Google() {
            @Override
            public String answer(String url) {
                if (url.startsWith("https://maps.app.goo.gl/")) {
                    return "302 https://www.google.com/maps/place/" + enc(SHOP_TEXT)
                            + "/data=!4m2!3m1!1s" + SHOP_FTID + "?utm_source=mstt_1&entry=gps";
                }
                return isEmbed(url) ? SHOP_EMBED : genericMapsShell();
            }
        };
        assertIsShop(resolver(google).resolveUrlLocationBlocking(SHORT_LINK), 1.0);
        assertIsShop(resolver(google).resolveUrlLocationBlocking("https://maps.google.com/?cid=10200200722271691350"), 1.0);
        assertIsShop(resolver(google).resolveUrlLocationBlocking(
                "https://www.google.com/maps/place/?q=place_id:ChIJm7txFYkhNTERVuKvkINkjo0"), 1.0);
    }

    @Test
    public void plusCodeInTheLinkTextStillFindsTheShopWhenTheLookupFails() throws Exception {
        RouteResolver resolver = resolver(new Google() {
            @Override
            public String answer(String url) {
                if (url.startsWith("https://maps.app.goo.gl/")) return "302 " + IPHONE_TARGET;
                return null;
            }
        });
        RouteResolver.PlaceResult p = resolver.resolveUrlLocationBlocking(SHORT_LINK);
        assertIsShop(p, 10.0);
        Assert.assertEquals(SHOP_NAME, p.name);
        Assert.assertTrue(p.subtitle, p.subtitle.contains("mã Plus HV53+92W"));
    }

    @Test
    public void clearErrorInsteadOfAWrongDestination() throws Exception {
        final String noPlusCode = SHOP_NAME + ", Tích Lương, Thái Nguyên";
        for (final String embedAnswer : new String[]{EMBED_WITHOUT_PLACE, null}) {
            NetHealthChecker.resetStateForTest();
            RouteResolver resolver = resolver(new Google() {
                @Override
                public String answer(String url) {
                    if (url.startsWith("https://maps.app.goo.gl/")) {
                        return "302 https://maps.google.com?q=" + enc(noPlusCode) + "&ftid=" + SHOP_FTID + "&g_st=ic";
                    }
                    if (isEmbed(url)) return embedAnswer;
                    return url.contains("google.") ? genericMapsShell() : photonHit("Rửa xe Hoàng Gia", 21.03, 105.80);
                }
            });
            try {
                List<RouteResolver.PlaceResult> wrong = resolver.searchPlacesBlocking(SHORT_LINK, CAR_LAT, CAR_LON, true);
                Assert.fail("Không được đoán bừa điểm đến: " + wrong.get(0).name + " " + wrong.get(0).lat + "," + wrong.get(0).lon);
            } catch (Exception expected) {
                Assert.assertTrue(expected.getMessage(), expected.getMessage().contains(embedAnswer != null
                        ? "Không xác định được vị trí chính xác của \"" + SHOP_NAME + "\""
                        : "Không kết nối được tới Google Maps"));
            }
        }
    }

    @Test
    public void placeFromAnotherProvinceIsNotAccepted() throws Exception {
        // Google answers this id with some other feature in Hà Nội, 47 km away
        final String elsewhere = SHOP_EMBED.replace("0x313521891571bb9b:0x8d8e648390afe256", "0x3135ab953357c995:0x1babf6bb4f9a20e")
                .replace("[21.5584766,105.8525862]", "[21.0286669,105.8521484]");
        final String[] byText = {elsewhere};
        Google google = new Google() {
            @Override
            public String answer(String url) {
                if (isEmbed(url)) return url.contains("!2m1!1s") ? byText[0] : elsewhere;
                return genericMapsShell();
            }
        };
        String link = "https://maps.google.com/?q=" + enc(SHOP_NAME) + "&ftid=" + SHOP_FTID;
        RouteResolver.PlaceResult p = resolver(google).resolveUrlLocationBlocking(link);
        Assert.assertNull(p == null ? "" : p.name + " " + p.lat + "," + p.lon, p);

        // the id is stale but the words of the link still lead to the shop
        byText[0] = SHOP_EMBED;
        assertIsShop(resolver(google).resolveUrlLocationBlocking(link), 1.0);
    }

    // ---------------------------------------------------------------- other link shapes

    @Test
    public void droppedPinLinkNeedsNoLookup() throws Exception {
        RouteResolver resolver = resolver(new Google() {
            @Override
            public String answer(String url) {
                return "302 https://maps.google.com?q=21.558477,105.852586&ftid=0x0:0x8d8e648390afe256&entry=gps&g_st=ic";
            }
        });
        RouteResolver.PlaceResult p = resolver.resolveUrlLocationBlocking("Ghim đã thả\n" + SHORT_LINK);
        assertIsShop(p, 1.0);
        Assert.assertEquals(1, requests.size());
    }

    @Test
    public void linkWithWordsOnlyIsReadByGoogleAndListsAreRejected() throws Exception {
        final String[] embed = {SHOP_EMBED};
        Google google = new Google() {
            @Override
            public String answer(String url) {
                if (isEmbed(url)) return embed[0];
                return url.contains("photon") || url.contains("nominatim") ? "{\"features\":[]}" : genericMapsShell();
            }
        };
        String link = "https://www.google.com/maps/search/?api=1&query=" + enc(SHOP_TEXT);
        RouteResolver.PlaceResult p = resolver(google).searchPlacesBlocking(link, CAR_LAT, CAR_LON, true).get(0);
        assertIsShop(p, 1.0);
        Assert.assertTrue(requests.toString(), requests.get(0).contains("!2m1!1sR%E1%BB%ADa%20xe"));

        // several different places on the page: Google is not sure either
        embed[0] = SHOP_EMBED + SHOP_EMBED.replace("0x313521891571bb9b:0x8d8e648390afe256", "0x3135ab953357c995:0x1babf6bb4f9a20e");
        Assert.assertNull(resolver(google).resolveUrlLocationBlocking(
                "https://www.google.com/maps/search/?api=1&query=" + enc("rửa xe Thái Nguyên")));
    }

    @Test
    public void directionsLinkUsesTheLastStopNotTheOrigin() throws Exception {
        String named = "https://www.google.com/maps/dir/21.5785,105.83/" + enc(SHOP_NAME) + "/@21.5681,105.8208,14z";
        RouteResolver.PlaceResult withPin = RouteResolver.extractExactPinFromMapsUrl(named
                + "/data=!3m1!4b1!4m10!4m9!1m1!4e1!1m5!1m1!1s" + SHOP_FTID + "!2m2!1d105.8525862!2d21.5584766!3e0");
        assertIsShop(withPin, 1.0);
        Assert.assertEquals(SHOP_NAME, withPin.name);

        Assert.assertNull("Điểm đi không phải điểm đến", RouteResolver.extractExactPinFromMapsUrl(named));
        RouteResolver resolver = resolver(new Google() {
            @Override
            public String answer(String url) {
                return isEmbed(url) ? SHOP_EMBED : genericMapsShell();
            }
        });
        assertIsShop(resolver.resolveUrlLocationBlocking(named), 1.0);
    }

    @Test
    public void mapCentreIsOnlyUsedForPlainMapViews() throws Exception {
        Google knowsNothing = new Google() {
            @Override
            public String answer(String url) {
                if (isEmbed(url)) return EMBED_WITHOUT_PLACE;
                return url.contains("google.") ? genericMapsShell() : "{\"features\":[]}";
            }
        };
        RouteResolver.PlaceResult view = resolver(knowsNothing).resolveUrlLocationBlocking(
                "https://www.google.com/maps/@21.5584766,105.8525862,12z");
        assertIsShop(view, 1.0);

        String place = "https://www.google.com/maps/place/" + enc(SHOP_NAME) + "/@21.5601,105.8511,";
        RouteResolver.PlaceResult closeUp = resolver(knowsNothing).resolveUrlLocationBlocking(place + "17z");
        assertIsShop(closeUp, 400.0);
        Assert.assertTrue(closeUp.subtitle, closeUp.subtitle.startsWith("Vị trí gần đúng"));
        Assert.assertNull("Tâm bản đồ khi thu nhỏ không phải địa điểm",
                resolver(knowsNothing).resolveUrlLocationBlocking(place + "10z"));
    }

    // ---------------------------------------------------------------- pages

    @Test
    public void ipGuessedCentreOfGooglePageIsIgnored() {
        Assert.assertNull(RouteResolver.extractMapsDataFromHtml(genericMapsShell(), "https://www.google.com/maps").place);

        // the same guess spelled in every other way the page may carry it
        String page = genericMapsShell().replace("</body>", "<script>var a=[null,null," + IP_LAT + "," + IP_LON + "];"
                + "var b='/maps/preview/place?pb=!1m3!1d476353.29!2d" + IP_LON + "!3d" + IP_LAT + "';"
                + "var c='https:\\/\\/www.google.com\\/maps\\/@" + IP_LAT + "," + IP_LON + ",10z';</script></body>");
        Assert.assertNull(RouteResolver.extractMapsDataFromHtml(page, "https://www.google.com/maps").place);
    }

    @Test
    public void staticMapCountsOnlyWithASingleMarker() {
        String img = "https://maps.google.com/maps/api/staticmap?center=" + IP_LAT + "%2C" + IP_LON + "&zoom=11&markers=";
        assertIsShop(RouteResolver.extractExactPinFromMapsUrl(img + "color:red%7C21.5584766%2C105.8525862&sensor=false"), 1.0);
        Assert.assertNull(RouteResolver.extractExactPinFromMapsUrl(img + "21.6072533%2C105.903761%7C21.6036902%2C105.8387756"));
        Assert.assertNull(RouteResolver.extractExactPinFromMapsUrl(img));
    }

    @Test
    public void embedPageParsing() {
        GoogleMapsLink.Place shop = GoogleMapsLink.parseEmbedPage(SHOP_EMBED);
        Assert.assertEquals(SHOP_FTID, shop.featureId);
        Assert.assertEquals(SHOP_NAME, shop.name);
        Assert.assertEquals("HV53+92W, Đ. Dốc, Tích Lương, Thái Nguyên", shop.address);
        Assert.assertEquals(SHOP_LAT, shop.lat, 1e-9);
        Assert.assertEquals(SHOP_LON, shop.lon, 1e-9);

        Assert.assertNull(GoogleMapsLink.parseEmbedPage(EMBED_WITHOUT_PLACE));
        Assert.assertNull(GoogleMapsLink.parseEmbedPage(genericMapsShell()));
        Assert.assertNull(GoogleMapsLink.parseEmbedPage(""));

        GoogleMapsLink.Place escaped = GoogleMapsLink.parseEmbedPage(
                "0,[[\"0x3135ab953357c995:0x1babf6bb4f9a20e\",\"Phở \\\"Bò\\\" \\u0026 Gà, Hà Nội\",[21.0286669,105.8521484]]],null");
        Assert.assertEquals("Phở \"Bò\" & Gà", escaped.name);
        Assert.assertEquals("Hà Nội", escaped.address);
    }

    // ---------------------------------------------------------------- feature ids

    @Test
    public void featureIdIsFoundInEveryLinkShape() {
        Assert.assertEquals(SHOP_FTID, GoogleMapsLink.extractFeatureId(IPHONE_TARGET));
        Assert.assertEquals(SHOP_FTID, GoogleMapsLink.extractFeatureId(IPHONE_TARGET.replace(SHOP_FTID, SHOP_FTID.replace(":", "%3A"))));
        Assert.assertEquals(SHOP_FTID, GoogleMapsLink.extractFeatureId(
                "https://www.google.com/maps/place/x/data=!4m2!3m1!1s" + SHOP_FTID + "?utm_source=mstt_1"));
        Assert.assertEquals(SHOP_FTID, GoogleMapsLink.extractFeatureId(
                "https://www.google.com/maps/search/?api=1&query=x&query_place_id=ChIJm7txFYkhNTERVuKvkINkjo0"));
        Assert.assertEquals("0x0:0x8d8e648390afe256", GoogleMapsLink.extractFeatureId("https://maps.google.com/?cid=10200200722271691350"));
        Assert.assertEquals("", GoogleMapsLink.extractFeatureId("https://maps.google.com/?q=abc&ftid=0x0:0x0"));
        Assert.assertEquals("", GoogleMapsLink.extractFeatureId("https://www.google.com/maps/@21.5,105.8,15z"));
        Assert.assertEquals("", GoogleMapsLink.extractFeatureId(null));
    }

    @Test
    public void areaOfAFeatureIdIsARegionHint() {
        // measured offsets: 35 m, 94 m, 231 m, 6.8 km
        assertAreaWithin("0x3135ab953357c995:0x1babf6bb4f9a20e", 21.0286669, 105.8521484, 40.0);
        assertAreaWithin("0x3e45c4c1f05884fd:0x3b522196a47804ad", 25.3201382, 51.5343475, 100.0);
        assertAreaWithin("0x14cab996a54299cb:0x40acb197d028d115", 41.0101625, 28.9738096, 240.0);
        assertAreaWithin(SHOP_FTID, SHOP_LAT, SHOP_LON, 7000.0);
        Assert.assertNull(GoogleMapsLink.approximateArea("0x0:0x8d8e648390afe256"));
        Assert.assertNull(GoogleMapsLink.approximateArea(""));

        // a bare Plus Code feature points 36 km away: too vague to complete a short code safely
        double[] vague = GoogleMapsLink.approximateArea("0x3134c41872a07a77:0xdc9e2fa4fb4beefe");
        Assert.assertNull(GoogleMapsLink.coordinatesFromPlusCode("HV53+92W Thái Nguyên", vague));
        Assert.assertNull(GoogleMapsLink.coordinatesFromPlusCode("HV53+92W Thái Nguyên", null));
    }

    @Test
    public void nameAndAddressSplit() {
        assertSplit(SHOP_TEXT, SHOP_NAME, "HV53+92W, Đ. Dốc, Tích Lương, Thái Nguyên");
        assertSplit("8G9M+MRR Hotel Park, 1 Al Corniche, Doha", "Hotel Park", "1 Al Corniche, Doha");
        assertSplit("Phở Thìn, 13 Lò Đúc, Hà Nội", "Phở Thìn", "13 Lò Đúc, Hà Nội");
        assertSplit("Số 12, Đường Thống Nhất, Thái Nguyên", "Số 12, Đường Thống Nhất, Thái Nguyên", "");
        assertSplit("QL37, Tích Lương", "QL37, Tích Lương", "");
        assertSplit("HV53+92W Thái Nguyên", "HV53+92W Thái Nguyên", "");
        Assert.assertTrue(GoogleMapsLink.carriesSameName("Rửa xe Mạnh Giáp", "Tiệm rua xe manh giap 2"));
        Assert.assertFalse(GoogleMapsLink.carriesSameName(SHOP_NAME, "Rửa xe Hoàng Gia"));
        Assert.assertFalse(GoogleMapsLink.carriesSameName("", "Rửa xe"));
    }

    // ---------------------------------------------------------------- helpers

    private interface Google {
        /** Page content, "302 <url>" for a redirect, or null for a dead network. */
        String answer(String url);
    }

    private RouteResolver resolver(final Google google) {
        requests.clear();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(new Interceptor() {
            @Override
            public Response intercept(Chain chain) throws IOException {
                Request req = chain.request();
                String url = req.url().toString();
                requests.add(url);
                String answer = google.answer(url);
                if (answer == null) throw new SocketTimeoutException("timeout");
                boolean redirect = answer.startsWith("302 ");
                Response.Builder rb = new Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                        .code(redirect ? 302 : 200).message(redirect ? "Found" : "OK")
                        .body(ResponseBody.create(MediaType.parse("text/html; charset=utf-8"), redirect ? "" : answer));
                if (redirect) rb.header("Location", answer.substring(4));
                return rb.build();
            }
        }).build();
        return new RouteResolver(null, client);
    }

    private static boolean isEmbed(String url) {
        return url.startsWith("https://www.google.com/maps/embed?pb=");
    }

    /** What Google serves for any link without coordinates: titled "Google Maps", centred on the caller's IP address. */
    private static String genericMapsShell() {
        String staticMap = "https://maps.google.com/maps/api/staticmap?center=" + IP_LAT + "%2C" + IP_LON
                + "&amp;zoom=10&amp;size=900x900&amp;language=en&amp;sensor=false&amp;key=k&amp;signature=s";
        return "<!DOCTYPE html><html><head><title> Google Maps </title>"
                + "<meta content=\"Google Maps\" itemprop=\"name\"><meta content=\"Google Maps\" property=\"og:title\">"
                + "<meta content=\"" + staticMap + "\" itemprop=\"image\"><meta content=\"" + staticMap + "\" property=\"og:image\">"
                + "</head><body><script>window.APP_INITIALIZATION_STATE=[[[476353.2970580535," + IP_LON + "," + IP_LAT
                + "],[0,0,0],[1024,768],13.1],[[[\"m\",[10,813,450],13,[807575162]]]]];</script></body></html>";
    }

    private static String photonHit(String name, double lat, double lon) {
        return "{\"features\":[{\"geometry\":{\"coordinates\":[" + lon + "," + lat + "]},\"properties\":{\"name\":\"" + name + "\"}}]}";
    }

    private static void assertIsShop(RouteResolver.PlaceResult p, double withinMeters) {
        Assert.assertNotNull(p);
        double off = RouteResolver.distanceMeters(p.lat, p.lon, SHOP_LAT, SHOP_LON);
        Assert.assertTrue(p.name + " lệch " + off + " m", off <= withinMeters);
    }

    private static void assertAreaWithin(String featureId, double lat, double lon, double meters) {
        double[] a = GoogleMapsLink.approximateArea(featureId);
        Assert.assertNotNull(a);
        double off = RouteResolver.distanceMeters(a[0], a[1], lat, lon);
        Assert.assertTrue(featureId + " lệch " + off + " m", off <= meters);
    }

    private static void assertSplit(String text, String name, String address) {
        String[] s = GoogleMapsLink.splitNameAndAddress(text);
        Assert.assertEquals(name, s[0]);
        Assert.assertEquals(address, s[1]);
    }

    private static String enc(String s) {
        try {
            String e = URLEncoder.encode(s, "UTF-8");
            Assert.assertEquals(s, URLDecoder.decode(e, "UTF-8"));
            return e;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
