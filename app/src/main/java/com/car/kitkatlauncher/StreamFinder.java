package com.car.kitkatlauncher;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Tìm luồng nhạc của một bài trên YouTube.
 *
 * Có vài cách độc lập (xem {@link WayMemory.Way}); thử lần lượt cho tới khi chắc chắn nghe được trọn bài. "Chắc chắn"
 * nghĩa là đã đọc thử được đoạn cuối, vì khi hạn chế YouTube vẫn đưa link nhưng chỉ cho tải phần đầu.
 */
final class StreamFinder {

    interface Clock {
        /** Mili giây chỉ tăng, không nhảy khi xe chỉnh lại ngày giờ. */
        long nowMs();
    }

    /** Riêng bài này không nghe được: xóa, riêng tư, giới hạn tuổi... Thử lại hay đổi cách cũng vậy. */
    static final class SongUnavailableException extends Exception {
        SongUnavailableException(String reason) {
            super(reason);
        }
    }

    /** YouTube có trả lời nhưng lúc này không cho nghe. Bài thì vẫn bình thường, chờ một chút có thể được. */
    static final class StreamRefusedException extends Exception {
        final int httpCode;

        StreamRefusedException(String reason, int httpCode) {
            super(reason);
            this.httpCode = httpCode;
        }
    }

    /**
     * Nơi gọi dịch vụ của YouTube, theo thứ tự lần thử. Dùng www.youtube.com vì đó là máy chủ các bộ chặn DNS ít đụng
     * tới nhất và kết nối tới đó đã mở sẵn; youtubei.googleapis.com chỉ dùng khi www hỏng hai lần liền.
     */
    static final String[] API_HOSTS = {"www.youtube.com", "www.youtube.com", "youtubei.googleapis.com"};
    /** Chỉ xin đúng các phần cần dùng: phản hồi nhẹ hơn một nửa, đỡ 4G và đỡ RAM. */
    private static final String PLAYER_FIELDS = "playabilityStatus(status,reason),videoDetails(title,isLive),"
            + "streamingData(expiresInSeconds,hlsManifestUrl,serverAbrStreamingUrl,formats(url,mimeType),"
            + "adaptiveFormats(itag,url,mimeType,contentLength,lastModified,xtags,audioChannels,isDrc,audioTrack,indexRange)),"
            + "playerConfig(mediaCommonConfig(mediaUstreamerRequestConfig(videoPlaybackUstreamerConfig)))";
    private static final String CUT_SHORT = "YouTube chỉ cho nghe phút đầu của bài";
    /** YouTube quyết định cho nghe trọn bài hay không ở từng lần hỏi, nên bị từ chối hết thì đáng hỏi lại một vòng. */
    private static final int ROUNDS = 2;

    private final OkHttpClient api;
    private final OkHttpClient probes;
    private final OkHttpClient segments;
    private final VisitorMemory visitors;
    private final WayMemory ways;
    private final NewestAppVersion versions;
    private final Clock clock;
    /** false nếu YouTube không còn cho lọc phản hồi bằng $fields. */
    private volatile boolean canFilterFields = true;

    /**
     * @param api      gọi dịch vụ của YouTube
     * @param probes   đọc thử vài byte, nên chỉ chờ ngắn
     * @param segments nhận từng đoạn nhạc
     */
    StreamFinder(OkHttpClient api, OkHttpClient probes, OkHttpClient segments, VisitorMemory visitors, WayMemory ways,
            NewestAppVersion versions, Clock clock) {
        this.api = api;
        this.probes = probes;
        this.segments = segments;
        this.visitors = visitors;
        this.ways = ways;
        this.versions = versions;
        this.clock = clock;
    }

    YouTubeResolver.StreamResult find(String videoId, YouTubeResolver.StopCheck stop) throws Exception {
        Search search = new Search(videoId, stop, ways);
        try {
            return search.run();
        } catch (StreamRefusedException refused) {
            if (!search.appLooksTooOld || stop.shouldStop() || !versions.refresh(clock.nowMs())) throw refused;
            ways.forgetRefusals();
            return new Search(videoId, stop, ways).run();
        }
    }

    /** Thử lần lượt từng cách với một bài, cho bảng "Chẩn đoán". Không làm đổi cách app đang dùng. */
    String describeWays(String videoId) {
        WayMemory.Way inUse = ways.favourite();
        StringBuilder out = new StringBuilder("Lấy nhạc YouTube, đang dùng cách ")
                .append(inUse != null ? inUse.label : "chưa có").append(':');
        Search search = new Search(videoId, () -> false, new WayMemory(new WayMemory.Store() {
            @Override
            public String load() {
                return null;
            }

            @Override
            public void save(String way) {
                // Chỉ là thử, không ghi nhớ.
            }
        }));
        for (WayMemory.Way way : WayMemory.Way.values()) {
            final long startNs = System.nanoTime();
            String result;
            try {
                YouTubeResolver.StreamResult found = search.attempt(way);
                result = found == null ? "KHÔNG ĐƯỢC, " + search.refusal
                        : found.confirmed ? "nghe được trọn bài" : "chưa rõ, mạng yếu lúc thử";
            } catch (Exception e) {
                result = "lỗi, " + AudioErrorText.describe(e);
            }
            out.append("\n    ").append(way.label).append(": ").append(result).append(", ")
                    .append((System.nanoTime() - startNs) / 1_000_000L).append(" ms");
        }
        return out.append('\n').toString();
    }

    /** Link đang phát bị từ chối giữa bài: lần tìm kế tiếp dùng cách khác. */
    void onStreamRejected(WayMemory.Way way) {
        ways.refused(way, clock.nowMs());
        if (clientOf(way).needsVisitor) {
            String visitor = visitors.current(System.currentTimeMillis());
            if (visitor != null) visitors.reject(visitor);
        }
    }

    void onNetworkChanged() {
        ways.forgetRefusals();
    }

    private YouTubeClient clientOf(WayMemory.Way way) {
        switch (way) {
            case VISIONOS:
                return YouTubeClient.VISIONOS;
            case IOS:
            case IOS_SEGMENTS:
                return YouTubeClient.IOS.withVersion(versions.newerThan(YouTubeClient.IOS.version));
            default:
                return YouTubeClient.ANDROID.withVersion(versions.newerThan(YouTubeClient.ANDROID.version));
        }
    }

    /** Một lần tìm luồng cho một bài. */
    private final class Search {
        private final String videoId;
        private final YouTubeResolver.StopCheck stop;
        private final WayMemory memory;
        private final Map<String, PlayerAnswer> answers = new HashMap<>();
        private final Map<String, String> visitorsUsed = new HashMap<>();
        /** Ứng dụng bị từ chối hẳn bằng mã lỗi HTTP: hỏi lại ngay cũng vậy. */
        private final Set<String> closed = new HashSet<>();
        private PlayerAnswer problem;
        private String refusal = "YouTube từ chối";
        private int refusalCode;
        private boolean cutShort;
        private int tooManyRequests;
        boolean appLooksTooOld;

        Search(String videoId, YouTubeResolver.StopCheck stop, WayMemory memory) {
            this.videoId = videoId;
            this.stop = stop;
            this.memory = memory;
        }

        YouTubeResolver.StreamResult run() throws Exception {
            for (int round = 0; round < ROUNDS; round++) {
                answers.clear();
                cutShort = false;
                for (WayMemory.Way way : memory.order(clock.nowMs())) {
                    YouTubeResolver.StreamResult found = attempt(way);
                    if (found != null) return found;
                    if (tooManyRequests > 1 || stop.shouldStop()) break;
                }
                if (!cutShort || stop.shouldStop()) break;
            }
            if (problem != null) throw new SongUnavailableException(problem.reason);
            throw new StreamRefusedException(refusal, refusalCode);
        }

        /** @return null nếu cách này không được */
        private YouTubeResolver.StreamResult attempt(WayMemory.Way way) throws Exception {
            final YouTubeClient client = clientOf(way);
            if (closed.contains(client.name)) return null;
            PlayerAnswer answer = answers.get(client.name);
            if (answer == null) {
                try {
                    answer = ask(client);
                } catch (StreamRefusedException refused) {
                    onHttpRefusal(way, client, refused);
                    return null;
                }
                answers.put(client.name, answer);
                if (answer.kind == PlayerAnswer.Kind.SONG_PROBLEM) onProblem(client, answer);
            }
            YouTubeResolver.StreamResult found = null;
            switch (answer.kind) {
                case SONG:
                    found = way.bySegments ? bySegments(way, client, answer) : direct(way, client, answer);
                    break;
                case LIVE:
                    if (!way.bySegments) found = live(way, client, answer);
                    break;
                case REFUSED:
                    refuse(way, client, answer.reason, 0);
                    break;
                default:
                    break;
            }
            if (found != null && found.confirmed) {
                memory.worked(way);
                String visitor = visitorsUsed.get(client.name);
                if (visitor != null) visitors.accept(visitor, System.currentTimeMillis());
            }
            return found;
        }

        /**
         * Có ứng dụng không mở được loại bài mà ứng dụng khác mở bình thường (VISIONOS với nhạc thiếu nhi), nên chỉ
         * kết luận bài hỏng khi hai ứng dụng cùng nói vậy và ít nhất một bên nói rõ lý do.
         */
        private void onProblem(YouTubeClient client, PlayerAnswer answer) throws SongUnavailableException {
            NetTrace.add(client.name + ": " + answer.reason);
            PlayerAnswer before = problem;
            if (before == null || answer.certain) problem = answer;
            if (before != null && (before.certain || answer.certain)) {
                throw new SongUnavailableException(problem.reason);
            }
        }

        private void onHttpRefusal(WayMemory.Way way, YouTubeClient client, StreamRefusedException refused) {
            refuse(way, client, refused.getMessage(), refused.httpCode);
            closed.add(client.name);
            if (refused.httpCode == 429) tooManyRequests++;
            // 400 "Precondition check failed" là phiên bản quá cũ, 404 là phiên bản không còn tồn tại.
            if (refused.httpCode == 400 || refused.httpCode == 404) appLooksTooOld = true;
        }

        private void refuse(WayMemory.Way way, YouTubeClient client, String reason, int httpCode) {
            NetTrace.add("Cách " + way.label + ": " + reason);
            refusal = reason;
            refusalCode = httpCode;
            memory.refused(way, clock.nowMs());
            String visitor = visitorsUsed.remove(client.name);
            if (visitor != null) visitors.reject(visitor);
        }

        private YouTubeResolver.StreamResult direct(WayMemory.Way way, YouTubeClient client, PlayerAnswer answer) {
            String url;
            long length = 0L;
            if (answer.direct != null) {
                url = answer.direct.url;
                length = answer.direct.length;
            } else if (answer.best == null && !answer.mixedUrl.isEmpty()) {
                url = answer.mixedUrl; // bài cũ không có luồng nhạc riêng
            } else {
                refuse(way, client, "YouTube từ chối (chỉ cho nhận từng đoạn)", 0);
                return null;
            }
            StreamProbe.Outcome outcome = StreamProbe.end(probes, url, length);
            if (outcome.networkFailed) {
                String other = StreamProbe.otherHost(url);
                StreamProbe.Outcome second = other != null ? StreamProbe.end(probes, other, length) : outcome;
                if (second.finalUrl != null) outcome = second;
            }
            if (outcome.finalUrl == null && !outcome.networkFailed) {
                cutShort = true;
                refuse(way, client, CUT_SHORT, 0);
                return null;
            }
            // Chỉ rớt mạng lúc đọc thử thì vẫn đưa link cho trình phát: nó tự thử lại lâu hơn, khỏi xin link từ đầu.
            boolean confirmed = outcome.finalUrl != null;
            return YouTubeResolver.StreamResult.song(
                    videoId, answer.title, confirmed ? outcome.finalUrl : url, way, answer.lifetimeMs, confirmed);
        }

        private YouTubeResolver.StreamResult bySegments(
                WayMemory.Way way, YouTubeClient client, PlayerAnswer answer) throws Exception {
            if (!answer.canPlayBySegments()) {
                refuse(way, client, "YouTube từ chối (không nhận được từng đoạn)", 0);
                return null;
            }
            SabrAudio audio = new SabrAudio(segments, new SabrAudio.Song(client, answer.segmentsUrl,
                    answer.segmentsConfig, answer.best.itag, answer.best.lastModified, answer.best.xtags,
                    answer.best.length, answer.best.headerLength));
            try {
                audio.checkWholeSong();
            } catch (SabrAudio.RejectedException rejected) {
                cutShort = true;
                refuse(way, client, rejected.getMessage(), 0);
                return null;
            } catch (java.io.IOException network) {
                throw new AudioErrorText.HostException(HttpUrl.parse(answer.segmentsUrl).host(), network);
            }
            return YouTubeResolver.StreamResult.segments(videoId, answer.title, audio, way, answer.lifetimeMs);
        }

        private YouTubeResolver.StreamResult live(
                WayMemory.Way way, YouTubeClient client, PlayerAnswer answer) throws Exception {
            final Request request = new Request.Builder().url(answer.hlsUrl)
                    .header("User-Agent", YouTubeResolver.STREAM_USER_AGENT).build();
            String master = YouTubeResolver.retryOnConnectionDrop(api, stop, attempt ->
                    YouTubeResolver.fetch(api, request, response ->
                            response.isSuccessful() && response.body() != null ? response.body().string() : ""));
            if (!master.startsWith("#EXTM3U")) {
                refuse(way, client, "YouTube từ chối buổi phát trực tiếp", 0);
                return null;
            }
            return YouTubeResolver.StreamResult.live(
                    videoId, answer.title, LivePlaylist.lightestWithSound(master, answer.hlsUrl), way);
        }

        private PlayerAnswer ask(YouTubeClient client) throws Exception {
            String visitor = null;
            if (client.needsVisitor) {
                visitor = YouTubeResolver.retryOnConnectionDrop(api, stop, attempt -> obtainVisitor(client, attempt));
                visitorsUsed.put(client.name, visitor);
            }
            final String withVisitor = visitor;
            JSONObject root = YouTubeResolver.retryOnConnectionDrop(api, stop,
                    attempt -> requestPlayer(client, videoId, withVisitor, attempt));
            return PlayerAnswer.read(root);
        }
    }

    /** Mã khách đang dùng tốt nếu có, không thì xin YouTube mã mới. */
    private String obtainVisitor(YouTubeClient client, int attempt) throws Exception {
        String known = visitors.current(System.currentTimeMillis());
        if (known != null) return known;
        Request request = apiRequest(client, "visitor_id", "", attempt, new JSONObject().put("context", client.context(null)));
        String fresh = YouTubeResolver.fetch(api, request, response -> {
            if (!response.isSuccessful() || response.body() == null) {
                throw new StreamRefusedException("YouTube từ chối cấp mã khách, HTTP " + response.code(), response.code());
            }
            JSONObject context = parse(response).optJSONObject("responseContext");
            return context != null ? context.optString("visitorData", "") : "";
        });
        if (fresh.isEmpty()) throw new StreamRefusedException("YouTube từ chối cấp mã khách", 0);
        visitors.offer(fresh, System.currentTimeMillis());
        return fresh;
    }

    private JSONObject requestPlayer(YouTubeClient client, String videoId, String visitor, int attempt)
            throws Exception {
        JSONObject payload = new JSONObject()
                .put("context", client.context(visitor))
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true);
        if (!client.params.isEmpty()) payload.put("params", client.params);
        final boolean filtered = canFilterFields;
        Request request = apiRequest(client, "player", filtered ? "&$fields=" + PLAYER_FIELDS : "", attempt, payload);
        final int[] httpCode = new int[1];
        JSONObject answer = YouTubeResolver.fetch(api, request, response -> {
            httpCode[0] = response.code();
            return response.isSuccessful() && response.body() != null ? parse(response) : null;
        });
        if (answer != null) return answer;
        if (filtered && httpCode[0] == 400) {
            // Hoặc YouTube bỏ hỗ trợ lọc phản hồi, hoặc chê phiên bản: xin nguyên bản thì biết ngay.
            canFilterFields = false;
            try {
                return requestPlayer(client, videoId, visitor, attempt);
            } catch (StreamRefusedException stillRefused) {
                canFilterFields = true;
                throw stillRefused;
            }
        }
        throw new StreamRefusedException("YouTube từ chối, HTTP " + httpCode[0], httpCode[0]);
    }

    private static Request apiRequest(
            YouTubeClient client, String method, String extraQuery, int attempt, JSONObject payload) {
        String host = API_HOSTS[Math.min(attempt, API_HOSTS.length - 1)];
        return YouTubeResolver.jsonPost("https://" + host + "/youtubei/v1/" + method + "?prettyPrint=false" + extraQuery,
                        client.userAgent, payload)
                .newBuilder()
                .header("X-Goog-Api-Format-Version", "2")
                .header("X-YouTube-Client-Name", String.valueOf(client.id))
                .header("X-YouTube-Client-Version", client.version)
                .build();
    }

    /** Trả lời không phải JSON (trang xác nhận, trang báo lỗi) là YouTube đang từ chối, không phải bài hỏng. */
    private static JSONObject parse(Response response) throws Exception {
        String body = response.body().string();
        try {
            return new JSONObject(body);
        } catch (JSONException notJson) {
            throw new StreamRefusedException("YouTube từ chối (trả lời lạ)", response.code());
        }
    }
}
