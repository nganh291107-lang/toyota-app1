package com.car.kitkatlauncher;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class YouTubeItemScannerTest {

    private static JSONObject text(String s) {
        return new JSONObject().put("runs", new JSONArray().put(new JSONObject().put("text", s)));
    }

    private static JSONObject simple(String s) {
        return new JSONObject().put("simpleText", s);
    }

    /** Một mục kết quả tìm kiếm theo đúng cấu trúc youtubei/v1/search ngày 22/12/2026 (WEB client). */
    private static JSONObject videoRenderer(String id, String title) {
        JSONObject channel = new JSONObject().put("browseEndpoint",
                new JSONObject().put("browseId", "UC" + id + "chan"));
        JSONObject owner = new JSONObject().put("runs", new JSONArray().put(
                new JSONObject().put("text", "Kênh " + id).put("navigationEndpoint", channel)));
        return new JSONObject()
                .put("videoId", id)
                .put("thumbnail", new JSONObject().put("thumbnails", new JSONArray()
                        .put(new JSONObject().put("url", "https://i.ytimg.com/vi/" + id + "/hq720.jpg"))))
                .put("title", text(title))
                .put("lengthText", simple("1:02:03"))
                .put("publishedTimeText", simple("3 ngày trước"))
                .put("shortViewCountText", simple("1,2 Tr lượt xem"))
                .put("ownerText", owner)
                .put("trackingParams", "CAEQ{\"}[")
                .put("menu", new JSONObject().put("menuRenderer", new JSONObject()
                        .put("videoRenderer", new JSONObject().put("videoId", "KHONGPHAI01"))))
                .put("expandableMetadata", new JSONObject().put("big", new JSONArray().put(1).put("}{\"").put(true)))
                .put("navigationEndpoint", new JSONObject().put("commandMetadata", new JSONObject()
                        .put("webCommandMetadata", new JSONObject().put("url", "/watch?v=" + id))));
    }

    private static JSONObject lockup(String id, String title) {
        JSONObject rows = new JSONObject().put("metadataRows", new JSONArray()
                .put(new JSONObject().put("metadataParts", new JSONArray()
                        .put(new JSONObject().put("text", new JSONObject().put("content", "Kênh " + id)))))
                .put(new JSONObject().put("metadataParts", new JSONArray()
                        .put(new JSONObject().put("text", new JSONObject().put("content", "5 N lượt xem")))
                        .put(new JSONObject().put("text", new JSONObject().put("content", "1 tuần trước"))))));
        return new JSONObject()
                .put("contentId", id)
                .put("contentType", "LOCKUP_CONTENT_TYPE_VIDEO")
                .put("themedPalette", new JSONObject().put("darkThemePalette", new JSONObject().put("primary", 1)))
                .put("metadata", new JSONObject().put("lockupMetadataViewModel", new JSONObject()
                        .put("title", new JSONObject().put("content", title))
                        .put("menuButton", new JSONObject().put("x", "y"))
                        .put("metadata", new JSONObject().put("contentMetadataViewModel", rows))));
    }

    private static String searchResponse(int count) {
        JSONArray contents = new JSONArray();
        for (int i = 0; i < count; i++) {
            contents.put(new JSONObject().put("videoRenderer",
                    videoRenderer(String.format("video%06d", i), "Bài \"số\" " + i + " \\ {remix} é ✓")));
        }
        contents.put(new JSONObject().put("lockupViewModel", lockup("lockup00001", "Bài dạng mới")));
        contents.put(new JSONObject().put("shortsLockupViewModel", new JSONObject().put("entityId", "short")));
        return new JSONObject()
                .put("estimatedResults", "123")
                .put("text", "\"videoRenderer\":{giả}")
                .put("contents", contents)
                .toString();
    }

    private static List<YouTubeResolver.SearchItem> scan(Reader in, String marker, int max) throws Exception {
        List<YouTubeResolver.SearchItem> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        YouTubeItemScanner.scan(in, marker, (kind, json) -> {
            YouTubeResolver.collectVideoRenderers(
                    new JSONObject().put(kind, new JSONObject(json)), out, seen, max);
            return out.size() < max;
        });
        return out;
    }

    /** Đọc theo từng mẩu nhỏ ngẫu nhiên để chắc chắn ranh giới bộ đệm không làm sai kết quả. */
    private static Reader dribble(final String s, final long seed) {
        final StringReader inner = new StringReader(s);
        final Random rnd = new Random(seed);
        return new Reader() {
            @Override
            public int read(char[] cbuf, int off, int len) throws IOException {
                return inner.read(cbuf, off, Math.min(len, 1 + rnd.nextInt(7)));
            }

            @Override
            public void close() {
                inner.close();
            }
        };
    }

    @Test
    public void findsTheSameVideosAsParsingTheWholeResponse() throws Exception {
        String body = searchResponse(12);
        List<YouTubeResolver.SearchItem> whole = new ArrayList<>();
        YouTubeResolver.collectVideoRenderers(new JSONObject(body), whole, new ArrayList<String>(), 60);
        assertEquals(13, whole.size());
        for (Reader in : new Reader[]{new StringReader(body), dribble(body, 1), dribble(body, 2)}) {
            List<YouTubeResolver.SearchItem> scanned = scan(in, null, 60);
            assertEquals(13, scanned.size());
            for (int i = 0; i < 12; i++) {
                YouTubeResolver.SearchItem it = scanned.get(i);
                assertEquals(String.format("video%06d", i), it.videoId);
                assertEquals("Bài \"số\" " + i + " \\ {remix} é ✓", it.title);
                assertEquals("Kênh " + it.videoId, it.author);
                assertEquals("UC" + it.videoId + "chan", it.channelId);
                assertEquals("1:02:03", it.durationText);
                assertEquals("3 ngày trước", it.publishedText);
                assertEquals("1.2M", it.viewCountText);
            }
            assertEquals("lockup00001", scanned.get(12).videoId);
            assertEquals("Bài dạng mới", scanned.get(12).title);
            assertEquals("Kênh lockup00001", scanned.get(12).author);
        }
    }

    @Test
    public void readsHtmlPageOnlyFromTheDataVariable() throws Exception {
        String html = "<html><script>var a = '\"'; if (x) { y(\"videoRenderer\") }</script>"
                + "<script nonce=\"q\">window[\"ytInitialData\"] = " + searchResponse(3) + ";</script></html>";
        assertEquals(4, scan(new StringReader(html), "ytInitialData", 60).size());
        assertEquals(4, scan(dribble(html, 3), "ytInitialData", 60).size());
        assertEquals(0, scan(new StringReader("<html>không có dữ liệu</html>"), "ytInitialData", 60).size());
    }

    @Test
    public void stopsReadingOnceEnoughVideosAreFound() throws Exception {
        String body = searchResponse(200);
        final int[] charsRead = new int[1];
        final StringReader inner = new StringReader(body);
        Reader counting = new Reader() {
            @Override
            public int read(char[] cbuf, int off, int len) throws IOException {
                int n = inner.read(cbuf, off, len);
                if (n > 0) charsRead[0] += n;
                return n;
            }

            @Override
            public void close() {
                inner.close();
            }
        };
        assertEquals(5, scan(counting, null, 5).size());
        assertTrue(charsRead[0] + "/" + body.length(), charsRead[0] < body.length() / 4);
    }

    @Test
    public void truncatedOrBrokenInputNeverHangsOrThrows() throws Exception {
        String body = searchResponse(4);
        for (int cut = 0; cut < body.length(); cut += 37) {
            assertTrue(scan(new StringReader(body.substring(0, cut)), null, 60).size() <= 5);
        }
        assertEquals(0, scan(new StringReader("{\"videoRenderer\":null,\"x\":[\"videoRenderer\"]}"), null, 9).size());
    }

    private static Response response(int code, final Reader reader) {
        ResponseBody body = new ResponseBody() {
            @Override
            public MediaType contentType() {
                return MediaType.parse("application/json; charset=utf-8");
            }

            @Override
            public long contentLength() {
                return -1L;
            }

            @Override
            public okio.BufferedSource source() {
                return okio.Okio.buffer(okio.Okio.source(new java.io.InputStream() {
                    private byte[] pending = new byte[0];
                    private int at;

                    @Override
                    public int read() throws IOException {
                        while (at >= pending.length) {
                            char[] c = new char[512];
                            int n = reader.read(c, 0, c.length);
                            if (n < 0) return -1;
                            pending = new String(c, 0, n).getBytes("UTF-8");
                            at = 0;
                        }
                        return pending[at++] & 0xFF;
                    }
                }));
            }
        };
        return new Response.Builder()
                .request(new Request.Builder().url("https://www.youtube.com/").build())
                .protocol(Protocol.HTTP_1_1).code(code).message("x").body(body).build();
    }

    /** Đứt mạng giữa chừng: có vài bài thì dùng luôn, chưa có gì thì báo lỗi để thử lại. */
    @Test
    public void connectionLostHalfwayKeepsWhatWasAlreadyRead() throws Exception {
        final String body = searchResponse(40);
        for (final int keep : new int[]{body.length() / 2, 100}) {
            final StringReader inner = new StringReader(body.substring(0, keep));
            Reader broken = new Reader() {
                @Override
                public int read(char[] cbuf, int off, int len) throws IOException {
                    int n = inner.read(cbuf, off, len);
                    if (n < 0) throw new java.net.SocketException("Connection reset");
                    return n;
                }

                @Override
                public void close() {
                    inner.close();
                }
            };
            if (keep == 100) {
                try {
                    YouTubeResolver.scanItems(response(200, broken), null, 60);
                    fail("phải báo lỗi mạng");
                } catch (IOException expected) {
                    assertTrue(AudioErrorText.isConnectionDrop(expected));
                }
            } else {
                assertTrue(YouTubeResolver.scanItems(response(200, broken), null, 60).size() >= 5);
            }
        }
        try {
            YouTubeResolver.scanItems(response(429, new StringReader("")), null, 60);
            fail("HTTP 429 phải báo lỗi");
        } catch (Exception e) {
            assertEquals("HTTP 429", e.getMessage());
            assertFalse(AudioErrorText.isWorthRetrying(e));
        }
    }
}
