package com.car.kitkatlauncher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.ByteString;

/**
 * Đóng vai YouTube để thử mọi kiểu trục trặc. Cách trả lời chép theo YouTube thật, đo ngày 23/12/2026 bằng chính các yêu
 * cầu mà app gửi.
 */
final class FakeYouTube implements Interceptor {

    enum Mood {
        /** Đưa link và cho tải trọn bài. */
        GOOD,
        /** Đưa link nhưng chỉ cho tải khoảng 1 MB đầu. */
        CUT_SHORT,
        /** Không đưa link, chỉ cho nhận từng đoạn. */
        SEGMENTS_ONLY,
        LIVE,
        ASKS_IF_ROBOT, PLEASE_SIGN_IN, NOT_FOR_THIS_APP, RELOAD_PAGE, APP_NO_LONGER_SUPPORTED,
        GONE, PRIVATE, AGE, COUNTRY, NOT_STARTED,
        HTTP_400, HTTP_403, HTTP_404, HTTP_429, HTTP_500,
        /** Trả về một trang web thay vì dữ liệu. */
        WEB_PAGE,
        DROPPED
    }

    static final String SONG = "kJQP7kiw5Fk";
    /** Tâm trạng theo tên ứng dụng: ANDROID, IOS, VISIONOS. */
    final Map<String, Mood> moods = new HashMap<>();
    /** Mỗi yêu cầu một dòng, theo thứ tự nhận được. */
    final List<String> log = new ArrayList<>();
    final List<String> visitorsToHand = new ArrayList<>();
    final Set<String> deadHosts = new HashSet<>();
    /** Chừng này yêu cầu đầu tiên bị rớt mạng. */
    int dropFirst;
    boolean fieldFilterSupported = true;
    boolean segmentsAllowed = true;
    String oldestVersionAccepted = "20";
    String appStoreVersion = "21.51.1";
    final byte[] file = makeSongFile(new int[]{160_000, 161_000, 162_000, 90_000});
    private int requests;

    FakeYouTube() {
        for (String client : new String[]{"ANDROID", "IOS", "VISIONOS"}) moods.put(client, Mood.GOOD);
        for (int i = 1; i <= 20; i++) visitorsToHand.add("good" + i);
    }

    FakeYouTube with(String client, Mood mood) {
        moods.put(client, mood);
        return this;
    }

    FakeYouTube everyone(Mood mood) {
        for (String client : new ArrayList<>(moods.keySet())) moods.put(client, mood);
        return this;
    }

    OkHttpClient client() {
        return new OkHttpClient.Builder().addInterceptor(this).build();
    }

    int count(String startsWith) {
        int n = 0;
        for (String line : log) {
            if (line.startsWith(startsWith)) n++;
        }
        return n;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request r = chain.request();
        String host = r.url().host();
        String path = r.url().encodedPath();
        if (requests++ < dropFirst || deadHosts.contains(host)) {
            log.add("rớt " + host);
            throw new SocketTimeoutException("timeout");
        }
        try {
            if (path.endsWith("/visitor_id")) return visitor(r);
            if (path.endsWith("/player")) return player(r);
            if (host.equals("manifest.googlevideo.com")) return livePlaylist(r);
            if (host.equals("itunes.apple.com")) {
                log.add("hỏi App Store");
                return answer(r, 200, "{\"resultCount\":1,\"results\":[{\"version\":\"" + appStoreVersion + "\"}]}");
            }
            if (host.endsWith(".googlevideo.com")) {
                return path.endsWith("/segments") ? segments(r) : media(r);
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        throw new AssertionError("không mong đợi: " + r.url());
    }

    private Response visitor(Request r) throws Exception {
        String v = visitorsToHand.remove(0);
        log.add("mã khách " + v);
        return answer(r, 200, new JSONObject().put("responseContext", new JSONObject().put("visitorData", v)).toString());
    }

    private Response player(Request r) throws Exception {
        Buffer sent = new Buffer();
        r.body().writeTo(sent);
        JSONObject body = new JSONObject(sent.readUtf8());
        JSONObject client = body.getJSONObject("context").getJSONObject("client");
        String name = client.getString("clientName");
        String visitor = client.optString("visitorData", "");
        log.add("hỏi " + name + (visitor.isEmpty() ? "" : " " + visitor));
        if (!fieldFilterSupported && r.url().queryParameter("$fields") != null) return answer(r, 400, "{}");
        if (!name.equals("VISIONOS")
                && client.getString("clientVersion").compareTo(oldestVersionAccepted) < 0) {
            return answer(r, 400, "{\"error\":{\"message\":\"Precondition check failed.\"}}");
        }
        if (name.equals("VISIONOS") && visitor.isEmpty()) {
            return cannotPlay(r, "LOGIN_REQUIRED", "Đăng nhập để xác nhận bạn không phải là bot");
        }
        Mood mood = moods.get(name);
        if (mood == Mood.GOOD && visitor.startsWith("bad")) mood = Mood.CUT_SHORT;
        // Thiếu tham số này thì YouTube chỉ cho ANDROID và IOS tải phút đầu.
        boolean fullLength = name.equals("VISIONOS") || "2AMB".equals(body.optString("params"));
        if (mood == Mood.GOOD && !fullLength) mood = Mood.CUT_SHORT;
        switch (mood) {
            case ASKS_IF_ROBOT:
                return cannotPlay(r, "LOGIN_REQUIRED", "Đăng nhập để xác nhận bạn không phải là bot");
            case PLEASE_SIGN_IN:
                return cannotPlay(r, "LOGIN_REQUIRED", "Vui lòng đăng nhập");
            case NOT_FOR_THIS_APP:
                return cannotPlay(r, "UNPLAYABLE", "Hiện không có video này");
            case RELOAD_PAGE:
                return cannotPlay(r, "UNPLAYABLE", "Cần tải lại trang này.");
            case APP_NO_LONGER_SUPPORTED:
                return cannotPlay(r, "ERROR", "YouTube không còn được hỗ trợ trên thiết bị này");
            case GONE:
                return cannotPlay(r, "ERROR", "Video này không hoạt động");
            case PRIVATE:
                return cannotPlay(r, "LOGIN_REQUIRED", "Đây là video riêng tư");
            case AGE:
                return cannotPlay(r, "LOGIN_REQUIRED", "Đăng nhập để xác nhận tuổi của bạn");
            case COUNTRY:
                return cannotPlay(r, "UNPLAYABLE",
                        "Người tải video lên không cung cấp video này ở quốc gia của bạn");
            case NOT_STARTED:
                return cannotPlay(r, "LIVE_STREAM_OFFLINE", "Công chiếu sau 2 giờ");
            case HTTP_400:
            case HTTP_403:
            case HTTP_404:
            case HTTP_429:
            case HTTP_500:
                return answer(r, Integer.parseInt(mood.name().substring(5)), "{}");
            case WEB_PAGE:
                return answer(r, 200, "<!doctype html><html><body>Trước khi bạn tiếp tục</body></html>");
            case DROPPED:
                throw new SocketTimeoutException("timeout");
            default:
                return answer(r, 200, playable(name, mood).toString());
        }
    }

    private JSONObject playable(String name, Mood mood) throws Exception {
        boolean live = mood == Mood.LIVE;
        JSONArray formats = new JSONArray();
        formats.put(track(139, "mp4a.40.5", 1_100_000L, name, mood));
        formats.put(track(251, "opus", 999_999L, name, mood).put("mimeType", "audio/webm; codecs=\"opus\""));
        formats.put(track(140, "mp4a.40.2", 0L, name, mood));
        formats.put(track(140, "mp4a.40.2", 0L, name, mood).put("isDrc", true));
        formats.put(new JSONObject().put("itag", 134).put("mimeType", "video/mp4; codecs=\"avc1\"")
                .put("url", "https://rr1---sn-a.googlevideo.com/video"));
        JSONObject streams = new JSONObject().put("expiresInSeconds", "21540").put("adaptiveFormats", formats)
                .put("serverAbrStreamingUrl", "https://rr1---sn-a.googlevideo.com/segments?c=" + name);
        if (live || !name.equals("ANDROID")) {
            streams.put("hlsManifestUrl", "https://manifest.googlevideo.com/master/" + name);
        }
        return new JSONObject()
                .put("playabilityStatus", new JSONObject().put("status", "OK"))
                .put("videoDetails", new JSONObject().put("title", "Bài thử").put("isLive", live))
                .put("streamingData", streams)
                .put("playerConfig", new JSONObject().put("mediaCommonConfig",
                        new JSONObject().put("mediaUstreamerRequestConfig", new JSONObject().put(
                                "videoPlaybackUstreamerConfig", ByteString.encodeUtf8("cấu hình?").base64Url()))));
    }

    private JSONObject track(int itag, String codec, long length, String name, Mood mood) throws Exception {
        JSONObject f = new JSONObject().put("itag", itag)
                .put("mimeType", "audio/mp4; codecs=\"" + codec + "\"")
                .put("audioChannels", 2);
        if (mood == Mood.LIVE) {
            return f.put("url", "https://rr1---sn-a.googlevideo.com/live?itag=" + itag);
        }
        f.put("contentLength", String.valueOf(itag == 140 ? file.length : length))
                .put("lastModified", "1739617030447245")
                .put("indexRange", new JSONObject().put("start", "8").put("end", String.valueOf(headerLength(file) - 1)));
        if (mood != Mood.SEGMENTS_ONLY) {
            f.put("url", "https://rr1---sn-a.googlevideo.com/song?itag=" + itag + "&c=" + name
                    + "&cut=" + (mood == Mood.CUT_SHORT) + "&mn=sn-a%2Csn-b&fvip=4");
        }
        return f;
    }

    private Response media(Request r) {
        String range = r.header("Range");
        long from = Long.parseLong(range.substring("bytes=".length(), range.indexOf('-')));
        log.add("đọc " + r.url().queryParameter("c") + " " + r.url().queryParameter("itag") + " từ " + from
                + (r.url().host().equals("rr1---sn-a.googlevideo.com") ? "" : " ở " + r.url().host()));
        boolean cut = "true".equals(r.url().queryParameter("cut"));
        return answer(r, cut && from > 200_000L ? 403 : 206, "xx");
    }

    private Response livePlaylist(Request r) {
        log.add("danh sách trực tiếp " + r.url().pathSegments().get(1));
        return answer(r, 200, "#EXTM3U\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=546239,CODECS=\"mp4a.40.5,avc1.4D4015\",RESOLUTION=426x240\n"
                + "https://manifest.googlevideo.com/240p\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=290288,CODECS=\"mp4a.40.5,avc1.42C00B\",RESOLUTION=256x144\n"
                + "https://manifest.googlevideo.com/144p\n");
    }

    /** Máy chủ gửi từng đoạn: mỗi lần hỏi trả đúng đoạn chứa mốc thời gian được hỏi. */
    private Response segments(Request r) throws Exception {
        Buffer sent = new Buffer();
        r.body().writeTo(sent);
        Proto.Reader body = new Proto.Reader(sent.readByteArray());
        long timeMs = 0L;
        boolean haveHeader = false;
        while (body.next()) {
            if (body.field == 4) timeMs = body.number;
            if (body.field == 2) haveHeader = true;
        }
        int segment = (int) (timeMs / 10_000L);
        log.add("đoạn " + (haveHeader ? "" : "đầu + ") + segment);
        SegmentIndex index = SegmentIndex.fromHeader(head(file));
        Ump out = new Ump().part(58, new Proto.Writer().number(1, segmentsAllowed ? 1 : 2));
        if (!haveHeader) out.media(0, true, 0, 0, head(file));
        if (segment < index.count() && (segmentsAllowed || segment == 0)) {
            byte[] data = new byte[(int) index.size(segment)];
            System.arraycopy(file, (int) index.offset(segment), data, 0, data.length);
            out.media(1, false, segment + 1, index.offset(segment), data);
        }
        return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("x")
                .body(ResponseBody.create(MediaType.parse("application/vnd.yt-ump"), out.bytes())).build();
    }

    private static Response cannotPlay(Request r, String status, String reason) throws Exception {
        return answer(r, 200, new JSONObject().put("playabilityStatus",
                new JSONObject().put("status", status).put("reason", reason)).toString());
    }

    private static Response answer(Request r, int code, String body) {
        return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(ResponseBody.create(MediaType.parse("application/json"), body)).build();
    }

    // ---- tệp nhạc và gói tin giả, theo đúng cấu trúc thật

    /** Tệp gồm hộp "ftyp", bảng "sidx" rồi tới các đoạn, mỗi đoạn dài 10 giây. */
    static byte[] makeSongFile(int[] sizes) {
        Buffer b = new Buffer();
        b.writeInt(8).writeUtf8("ftyp");
        b.writeInt(32 + 12 * sizes.length).writeUtf8("sidx").writeInt(0).writeInt(1).writeInt(1000);
        b.writeInt(0).writeInt(0).writeShort(0).writeShort(sizes.length);
        for (int size : sizes) b.writeInt(size).writeInt(10_000).writeInt(0x90000000);
        Random random = new Random(7);
        for (int size : sizes) {
            byte[] data = new byte[size];
            random.nextBytes(data);
            b.write(data);
        }
        return b.readByteArray();
    }

    static int headerLength(byte[] file) {
        return 8 + ((file[8] & 0xFF) << 24 | (file[9] & 0xFF) << 16 | (file[10] & 0xFF) << 8 | (file[11] & 0xFF));
    }

    static byte[] head(byte[] file) {
        return java.util.Arrays.copyOf(file, headerLength(file));
    }

    /** Ghép câu trả lời kiểu UMP. */
    static final class Ump {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        Ump part(int type, Proto.Writer message) {
            return part(type, message.toByteArray());
        }

        Ump part(int type, byte[] data) {
            varint(type);
            varint(data.length);
            out.write(data, 0, data.length);
            return this;
        }

        Ump media(int id, boolean header, int sequence, long start, byte[] data) {
            part(20, new Proto.Writer().number(1, id).text(2, SONG).number(3, 140).number(4, 1739617030447245L)
                    .number(6, start).number(8, header ? 1 : 0).number(9, sequence).number(14, data.length));
            for (int at = 0; at < data.length; at += 32_768) {
                int n = Math.min(32_768, data.length - at);
                byte[] chunk = new byte[n + 1];
                chunk[0] = (byte) id;
                System.arraycopy(data, at, chunk, 1, n);
                part(21, chunk);
            }
            return part(22, new byte[]{(byte) id});
        }

        private void varint(int v) {
            if (v < 0x80) {
                out.write(v);
            } else if (v < 0x4000) {
                out.write(0x80 | (v & 0x3F));
                out.write(v >> 6);
            } else {
                out.write(0xC0 | (v & 0x1F));
                out.write((v >> 5) & 0xFF);
                out.write(v >> 13);
            }
        }

        byte[] bytes() {
            return out.toByteArray();
        }
    }

    // ---- bộ nhớ giả

    static final class Memory implements VisitorMemory.Store, WayMemory.Store, NewestAppVersion.Store {
        String value;

        @Override
        public String load() {
            return value;
        }

        @Override
        public void save(String v) {
            value = v;
        }
    }
}
