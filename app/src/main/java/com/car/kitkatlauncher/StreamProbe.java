package com.car.kitkatlauncher;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Đọc thử một luồng nhạc trước khi giao cho trình phát, để biết chắc nghe được trọn bài. */
final class StreamProbe {

    /** Kết quả đọc thử: dùng được (finalUrl khác null), bị từ chối, hoặc chưa rõ vì rớt mạng lúc thử. */
    static final class Outcome {
        private static final Outcome REJECTED = new Outcome(null, false);
        private static final Outcome NETWORK_FAILED = new Outcome(null, true);
        /** Địa chỉ sau khi máy chủ chuyển hướng, để trình phát khỏi phải chuyển lần nữa. */
        final String finalUrl;
        final boolean networkFailed;

        private Outcome(String finalUrl, boolean networkFailed) {
            this.finalUrl = finalUrl;
            this.networkFailed = networkFailed;
        }
    }

    private static final long MIDDLE = 1_048_576L;

    private StreamProbe() {
    }

    /**
     * Đọc hai byte cuối của luồng. Luồng bị hạn chế vẫn mở được bài và tải được phút đầu, tới phần sau mới bị 403, nên
     * chỉ hỏi ở cuối bài mới biết chắc.
     *
     * @param length độ dài YouTube báo, hoặc 0 nếu không biết
     */
    static Outcome end(OkHttpClient http, String url, long length) {
        if (length < 2L) return startAndMiddle(http, url);
        final long startNs = System.nanoTime();
        try (Response response = read(http, url, (length - 2L) + "-" + (length - 1L))) {
            NetTrace.add("Tải thử cuối bài: " + response.code() + ", "
                    + (System.nanoTime() - startNs) / 1_000_000L + " ms");
            if (response.code() == 416) return startAndMiddle(http, url); // độ dài YouTube báo không đúng
            return outcomeOf(response);
        } catch (Exception e) {
            NetTrace.add("Tải thử cuối bài: " + AudioErrorText.describe(e));
            return failed(e);
        }
    }

    /** Không biết độ dài: thử mở từ đầu như trình phát, rồi thử thêm ở mốc 1 MB là chỗ luồng bị hạn chế hay bị cắt. */
    private static Outcome startAndMiddle(OkHttpClient http, String url) {
        Outcome start;
        long total;
        try (Response response = read(http, url, "0-")) {
            total = totalLength(response);
            start = outcomeOf(response);
        } catch (Exception e) {
            return failed(e);
        }
        if (start.finalUrl == null || (total >= 0L && total <= MIDDLE)) return start;
        try (Response response = read(http, start.finalUrl, MIDDLE + "-" + (MIDDLE + 1L))) {
            return outcomeOf(response);
        } catch (Exception e) {
            return failed(e);
        }
    }

    /**
     * Mỗi link nhạc ghi kèm tên máy chủ thứ hai chứa cùng bài đó. Máy chủ đầu không nối được (quá tải, bị nhà mạng chặn)
     * thì đổi sang máy chủ này, đúng như ứng dụng YouTube vẫn làm.
     *
     * @return cùng link nhưng trỏ sang máy chủ kia, hoặc null nếu link không ghi
     */
    static String otherHost(String url) {
        HttpUrl link = HttpUrl.parse(url);
        String names = link != null ? link.queryParameter("mn") : null;
        String number = link != null ? link.queryParameter("fvip") : null;
        if (names == null || number == null || !number.matches("\\d{1,3}")) return null;
        String[] each = names.split(",");
        if (each.length < 2 || !each[1].matches("[a-z0-9-]+")) return null;
        String host = "rr" + number + "---" + each[1] + ".googlevideo.com";
        return host.equals(link.host()) ? null : link.newBuilder().host(host).build().toString();
    }

    private static Response read(OkHttpClient http, String url, String range) throws Exception {
        return http.newCall(new Request.Builder()
                .url(url)
                .header("User-Agent", YouTubeResolver.STREAM_USER_AGENT)
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=" + range)
                .build()).execute();
    }

    private static Outcome outcomeOf(Response response) throws Exception {
        if (!response.isSuccessful() || response.body() == null || response.body().byteStream().read() == -1) {
            return Outcome.REJECTED;
        }
        return new Outcome(response.request().url().toString(), false);
    }

    private static Outcome failed(Exception e) {
        return AudioErrorText.isWorthRetrying(e) || AudioErrorText.isCertificateFailure(e)
                ? Outcome.NETWORK_FAILED : Outcome.REJECTED;
    }

    private static long totalLength(Response response) {
        String range = response.header("Content-Range", "");
        int slash = range.lastIndexOf('/');
        try {
            return slash > 0 ? Long.parseLong(range.substring(slash + 1).trim()) : response.body().contentLength();
        } catch (NumberFormatException unknown) {
            return -1L;
        }
    }
}
