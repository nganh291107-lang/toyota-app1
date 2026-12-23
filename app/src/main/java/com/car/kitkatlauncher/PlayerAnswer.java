package com.car.kitkatlauncher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.regex.Pattern;

import okio.ByteString;

/**
 * Câu trả lời của YouTube khi app hỏi cách phát một bài. Lớp này chỉ đọc và phân loại: nghe được thì chọn luồng nhạc hợp
 * nhất, không nghe được thì cho biết lỗi của riêng bài đó hay YouTube đang từ chối ứng dụng mà app đóng vai.
 */
final class PlayerAnswer {

    enum Kind {
        /** Có luồng nhạc. */
        SONG,
        /** Buổi phát trực tiếp, nghe qua danh sách HLS. */
        LIVE,
        /** Riêng bài này không nghe được. */
        SONG_PROBLEM,
        /** YouTube không trả lời cho ứng dụng này; bài thì có thể vẫn bình thường. */
        REFUSED
    }

    /** Một luồng chỉ có tiếng. */
    static final class Track {
        /** Rỗng nếu YouTube không cho tải thẳng luồng này. */
        final String url;
        final long length;
        final int itag;
        final long lastModified;
        final String xtags;
        final int headerLength;
        final int score;

        private Track(JSONObject format, int score) {
            this.score = score;
            url = text(format, "url");
            length = format.optLong("contentLength", 0L);
            itag = format.optInt("itag", 0);
            lastModified = format.optLong("lastModified", 0L);
            xtags = text(format, "xtags");
            JSONObject index = format.optJSONObject("indexRange");
            headerLength = index != null ? (int) index.optLong("end", -1L) + 1 : 0;
        }
    }

    /** Lỗi do ứng dụng mà app đóng vai, không phải do bài. */
    private static final Pattern ABOUT_THE_APP = Pattern.compile(
            "tải lại trang|không còn được hỗ trợ|ứng dụng này|cập nhật|reload|no longer supported|not supported|this app|update");
    private static final Pattern AGE = Pattern.compile("tuổi|không phù hợp|inappropriate|(^|\\W)age(\\W|$)");
    private static final Pattern PRIVATE = Pattern.compile("riêng tư|private");
    private static final Pattern COUNTRY = Pattern.compile("quốc gia|khu vực|country|region");
    private static final Pattern PAID = Pattern.compile(
            "hội viên|thanh toán|premium|trả phí|member|payment|purchase|(^|\\s)(mua|thuê)(\\s|$)");

    private static final long LONGEST_LIFETIME_MS = 5L * 60L * 60_000L;

    final Kind kind;
    final String title;
    /** Vì sao không nghe được. Rỗng nếu nghe được. */
    final String reason;
    /** Lý do nói rõ là của riêng bài (đã xóa, để riêng tư...). false thì phải hỏi thêm cách khác mới biết. */
    final boolean certain;
    /** Luồng tốt nhất tải thẳng được, hoặc null. */
    final Track direct;
    /** Luồng tốt nhất kể cả khi chỉ nhận được theo từng đoạn, hoặc null. */
    final Track best;
    /** Luồng gộp cả hình lẫn tiếng, chỉ dùng khi bài không có luồng nhạc riêng. */
    final String mixedUrl;
    final String hlsUrl;
    final String segmentsUrl;
    final byte[] segmentsConfig;
    /** Link còn dùng được trong bao lâu. */
    final long lifetimeMs;

    private PlayerAnswer(Kind kind, String reason, boolean certain, JSONObject root) {
        this.kind = kind;
        this.reason = reason;
        this.certain = certain;
        JSONObject details = root.optJSONObject("videoDetails");
        title = details != null ? text(details, "title") : "";
        JSONObject streams = root.optJSONObject("streamingData");
        if (streams == null) streams = new JSONObject();
        JSONArray formats = streams.optJSONArray("adaptiveFormats");
        direct = bestTrack(formats, true);
        best = bestTrack(formats, false);
        mixedUrl = firstMixedMp4(streams.optJSONArray("formats"));
        hlsUrl = text(streams, "hlsManifestUrl");
        segmentsUrl = text(streams, "serverAbrStreamingUrl");
        segmentsConfig = segmentsConfig(root);
        long seconds = streams.optLong("expiresInSeconds", 0L);
        lifetimeMs = Math.max(0L, Math.min(LONGEST_LIFETIME_MS, (seconds - 600L) * 1000L));
    }

    static PlayerAnswer read(JSONObject root) {
        JSONObject streams = root.optJSONObject("streamingData");
        if (streams == null) return whyNot(root);
        PlayerAnswer answer = new PlayerAnswer(Kind.SONG, "", true, root);
        JSONObject details = root.optJSONObject("videoDetails");
        boolean live = details != null && details.optBoolean("isLive", false);
        // Vừa phát trực tiếp xong thì từng luồng riêng cũng chưa có độ dài, tải thẳng chỉ được vài giây.
        boolean unfinished = answer.best != null && answer.best.length <= 0L;
        boolean noTrack = answer.best == null && answer.mixedUrl.isEmpty();
        if (!answer.hlsUrl.isEmpty() && (live || unfinished || noTrack)) {
            return new PlayerAnswer(Kind.LIVE, "", true, root);
        }
        if (noTrack || live) return new PlayerAnswer(Kind.REFUSED, "YouTube từ chối (không gửi luồng nhạc)", false, root);
        return answer;
    }

    private static PlayerAnswer whyNot(JSONObject root) {
        JSONObject playability = root.optJSONObject("playabilityStatus");
        String status = playability != null ? text(playability, "status") : "";
        String said = playability != null ? text(playability, "reason") : "";
        String low = said.toLowerCase(Locale.ROOT);
        if (status.isEmpty() || "OK".equals(status) || ABOUT_THE_APP.matcher(low).find()
                || AudioErrorText.asksIfRobot(low)) {
            return new PlayerAnswer(Kind.REFUSED,
                    "YouTube từ chối (" + (said.isEmpty() ? "không gửi luồng nhạc" : said) + ")", false, root);
        }
        if (PRIVATE.matcher(low).find()) return problem("Bài này đang để riêng tư", true, root);
        if (AGE.matcher(low).find() || status.startsWith("AGE_")) {
            return problem("Bài này giới hạn tuổi, YouTube bắt đăng nhập", true, root);
        }
        if (COUNTRY.matcher(low).find()) return problem("Bài này không cho nghe ở Việt Nam", true, root);
        if (PAID.matcher(low).find()) return problem("Bài này phải trả phí mới nghe được", true, root);
        if ("LIVE_STREAM_OFFLINE".equals(status)) return problem("Buổi phát này chưa bắt đầu", true, root);
        if ("ERROR".equals(status)) return problem("Bài này đã bị xóa hoặc bị ẩn", true, root);
        // "Hiện không có video này", "Vui lòng đăng nhập": có khi chỉ ứng dụng đang đóng vai không mở được.
        return problem("Bài này YouTube không cho nghe", false, root);
    }

    private static PlayerAnswer problem(String reason, boolean certain, JSONObject root) {
        return new PlayerAnswer(Kind.SONG_PROBLEM, reason, certain, root);
    }

    /** Chỉ lấy AAC: Android 4.x không giải mã được Opus. */
    private static Track bestTrack(JSONArray formats, boolean mustHaveUrl) {
        Track best = null;
        for (int i = 0; formats != null && i < formats.length(); i++) {
            JSONObject f = formats.optJSONObject(i);
            if (f == null || f.optInt("audioChannels", 2) > 2) continue;
            String mime = text(f, "mimeType").toLowerCase(Locale.ROOT);
            if (!mime.startsWith("audio/mp4")) continue;
            Track track = new Track(f, score(f, mime));
            if (mustHaveUrl && !track.url.startsWith("http")) continue;
            if (best == null || track.score > best.score) best = track;
        }
        return best;
    }

    /** Ưu tiên tiếng gốc hơn tiếng lồng, âm thanh thường hơn bản ép đều âm lượng, AAC thường (128k) hơn bản nén mạnh. */
    private static int score(JSONObject format, String mime) {
        int score = format.optBoolean("isDrc", false) ? 0 : 100;
        JSONObject language = format.optJSONObject("audioTrack");
        if (language == null) {
            score += 400;
        } else {
            if (language.optBoolean("audioIsDefault", false)) score += 1000;
            if (!language.optBoolean("isAutoDubbed", false)) score += 500;
        }
        if (mime.contains("mp4a.40.2")) score += 200;
        else if (mime.contains("mp4a.40.5")) score -= 100;
        return score;
    }

    private static String firstMixedMp4(JSONArray formats) {
        for (int i = 0; formats != null && i < formats.length(); i++) {
            JSONObject f = formats.optJSONObject(i);
            if (f == null || !text(f, "mimeType").contains("mp4")) continue;
            if (text(f, "url").startsWith("http")) return text(f, "url");
        }
        return "";
    }

    private static byte[] segmentsConfig(JSONObject root) {
        JSONObject at = root;
        for (String step : new String[]{"playerConfig", "mediaCommonConfig", "mediaUstreamerRequestConfig"}) {
            at = at.optJSONObject(step);
            if (at == null) return new byte[0];
        }
        ByteString config = ByteString.decodeBase64(text(at, "videoPlaybackUstreamerConfig"));
        return config != null ? config.toByteArray() : new byte[0];
    }

    boolean canPlayBySegments() {
        return best != null && best.length > 0L && best.headerLength > 0
                && segmentsUrl.startsWith("https://") && segmentsConfig.length > 0;
    }

    private static String text(JSONObject from, String key) {
        return from.isNull(key) ? "" : from.optString(key, "");
    }
}
