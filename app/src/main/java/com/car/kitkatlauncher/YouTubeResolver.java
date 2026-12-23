package com.car.kitkatlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class YouTubeResolver {

    public static final class SearchItem {
        public final String videoId;
        public final String title;
        public final String author;
        public final String durationText;
        public final String publishedText;
        public final String channelId;
        public final String viewCountText;

        public SearchItem(String videoId, String title, String author, String durationText, String publishedText) {
            this(videoId, title, author, durationText, publishedText, "", "");
        }

        public SearchItem(String videoId, String title, String author, String durationText, String publishedText, String channelId) {
            this(videoId, title, author, durationText, publishedText, channelId, "");
        }

        public SearchItem(
                String videoId,
                String title,
                String author,
                String durationText,
                String publishedText,
                String channelId,
                String viewCountText) {
            this.videoId = videoId;
            this.title = title;
            this.author = author;
            this.durationText = durationText;
            this.publishedText = publishedText;
            this.channelId = channelId != null ? channelId : "";
            this.viewCountText = viewCountText != null ? viewCountText.trim() : "";
        }
    }

    public static final class QualityOption {
        public final int height;
        public final int bitrate;
        public final String label;
        public final String videoUrl;

        public QualityOption(int height, int bitrate, String label, String videoUrl) {
            this.height = height;
            this.bitrate = bitrate;
            this.label = label;
            this.videoUrl = videoUrl;
        }
    }

    public static final class StreamResult {
        public final String title;
        public final String videoUrl;
        public final String audioUrl;
        public final boolean isHls;
        public final List<QualityOption> qualities;
        public final String hlsFallbackUrl;
        /** Mã video YouTube; rỗng nếu là link nhạc nơi khác hoặc tệp trên xe. */
        final String videoId;
        /** Cách đã lấy được luồng này; null nếu không phải nhạc YouTube. */
        final WayMemory.Way way;
        /** Khác null thì nhận nhạc theo từng đoạn thay vì tải từ audioUrl. */
        final SabrAudio segments;
        final boolean isLive;
        /** Luồng còn dùng được trong bao lâu kể từ lúc lấy. */
        final long lifetimeMs;
        /** Đã đọc thử được tới cuối bài. */
        final boolean confirmed;

        public StreamResult(String title, String videoUrl, String audioUrl, boolean isHls) {
            this(title, videoUrl, audioUrl, isHls, Collections.<QualityOption>emptyList(), null);
        }

        public StreamResult(
                String title,
                String videoUrl,
                String audioUrl,
                boolean isHls,
                List<QualityOption> qualities,
                String hlsFallbackUrl) {
            this("", title, videoUrl, audioUrl, isHls, qualities, hlsFallbackUrl, null, null, false, 0L, false);
        }

        private StreamResult(
                String videoId,
                String title,
                String videoUrl,
                String audioUrl,
                boolean isHls,
                List<QualityOption> qualities,
                String hlsFallbackUrl,
                WayMemory.Way way,
                SabrAudio segments,
                boolean isLive,
                long lifetimeMs,
                boolean confirmed) {
            this.videoId = videoId;
            this.title = title;
            this.videoUrl = videoUrl;
            this.audioUrl = audioUrl;
            this.isHls = isHls;
            this.qualities = qualities != null ? qualities : Collections.<QualityOption>emptyList();
            this.hlsFallbackUrl = hlsFallbackUrl;
            this.way = way;
            this.segments = segments;
            this.isLive = isLive;
            this.lifetimeMs = lifetimeMs;
            this.confirmed = confirmed;
        }

        static StreamResult song(
                String videoId, String title, String url, WayMemory.Way way, long lifetimeMs, boolean confirmed) {
            return new StreamResult(videoId, title, url, url, false, null, null, way, null, false, lifetimeMs, confirmed);
        }

        static StreamResult segments(
                String videoId, String title, SabrAudio audio, WayMemory.Way way, long lifetimeMs) {
            return new StreamResult(videoId, title, "", "", false, null, null, way, audio, false, lifetimeMs, true);
        }

        static StreamResult live(String videoId, String title, String playlistUrl, WayMemory.Way way) {
            return new StreamResult(videoId, title, playlistUrl, null, true, null, null, way, null, true, 0L, true);
        }

        public QualityOption findBestForMaxHeight(int maxHeight) {
            if (qualities.isEmpty()) return null;
            int cap = maxHeight > 0 ? maxHeight : 480;
            QualityOption bestUnderCap = null;
            for (QualityOption q : qualities) {
                if (q.height <= cap && (bestUnderCap == null || q.height > bestUnderCap.height)) {
                    bestUnderCap = q;
                }
            }
            if (bestUnderCap != null) return bestUnderCap;
            QualityOption lowest = qualities.get(0);
            for (QualityOption q : qualities) {
                if (q.height < lowest.height) lowest = q;
            }
            return lowest;
        }
    }

    public interface SearchCallback {
        void onSuccess(List<SearchItem> items);
        void onError(String message);
    }

    public interface SuggestCallback {
        void onResult(List<String> suggestions);
    }

    public interface ResolveCallback {
        void onSuccess(StreamResult result);
        void onError(String message);
    }

    public interface DownloadCallback {
        void onStarted(String title);
        void onProgress(int percent, long downloadedBytes, long totalBytes);
        void onSuccess(File savedFile, String title, UsbStorageHelper.SaveLocation location);
        void onError(String message);
    }

    static final class DownloadCandidate {
        /** Rỗng nếu nhận nhạc theo từng đoạn. */
        final String url;
        final SabrAudio segments;
        final String extension;
        final String streamTitle;

        DownloadCandidate(String url, SabrAudio segments, String extension, String streamTitle) {
            this.url = url;
            this.segments = segments;
            this.extension = extension;
            this.streamTitle = streamTitle;
        }
    }

    private static final Pattern VIDEO_ID_PATTERN = Pattern.compile(
            "(?:v=|youtu\\.be/|shorts/|embed/|live/)([a-zA-Z0-9_-]{11})"
    );

    private static final String WEB_SEARCH_URL =
            "https://www.youtube.com/youtubei/v1/search?prettyPrint=false";
    private static final String WEB_NEXT_URL =
            "https://www.youtube.com/youtubei/v1/next?prettyPrint=false";
    private static final String WEB_TEXT = "(runs(text,navigationEndpoint(browseEndpoint(browseId))),simpleText)";
    /** Đúng những phần app hiện lên cho mỗi bài. Phản hồi từ khoảng 400 KB còn khoảng 20 KB. */
    private static final String WEB_SEARCH_FIELDS = "contents(twoColumnSearchResultsRenderer(primaryContents("
            + "sectionListRenderer(contents(itemSectionRenderer(contents(videoRenderer(videoId,title" + WEB_TEXT
            + ",ownerText" + WEB_TEXT + ",shortBylineText" + WEB_TEXT + ",longBylineText" + WEB_TEXT
            + ",lengthText(simpleText),publishedTimeText(simpleText),shortViewCountText" + WEB_TEXT
            + ",viewCountText" + WEB_TEXT + ",badges(metadataBadgeRenderer(style)),"
            + "navigationEndpoint(commandMetadata(webCommandMetadata(url)))))))))))";
    private static final String WEB_NEXT_FIELDS = "contents(twoColumnWatchNextResults(secondaryResults(secondaryResults("
            + "results(lockupViewModel(contentId,metadata(lockupMetadataViewModel(title(content),"
            + "image(decoratedAvatarViewModel(rendererContext(commandContext(onTap(innertubeCommand("
            + "browseEndpoint(browseId))))))),metadata(contentMetadataViewModel(metadataRows(metadataParts(text(content))))))),"
            + "contentImage(thumbnailViewModel(overlays),collectionThumbnailViewModel(primaryThumbnail("
            + "thumbnailViewModel(overlays))))),compactVideoRenderer)))))";
    private static final String DEFAULT_HOME_QUERY = "liên khúc nhạc trẻ remix bolero hay nhất";
    /** Bộ lọc "Loại: Video" của trang tìm kiếm YouTube; bản thứ hai kèm sắp xếp theo ngày tải lên. */
    private static final String SEARCH_FILTER_VIDEOS = "EgIQAQ==";
    private static final String SEARCH_FILTER_VIDEOS_NEWEST = "CAISAhAB";
    private static final String DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final int MAX_STREAM_CACHE_ENTRIES = 24;
    private static final int MAX_DOWNLOAD_FAILURES = 7;
    private static final String WEAK_NETWORK_DOWNLOAD_ERROR =
            "Mạng yếu, chưa tải được bài này. Hãy thử lại khi mạng ổn định";
    /** Thời gian nghỉ trước mỗi lần gọi YouTube. Quá 20 giây thì báo lên màn hình, bên đó sẽ tự nối lại. */
    private static final long[] YOUTUBE_ATTEMPT_DELAYS_MS = new long[]{0L, 300L, 1200L};
    private static final long YOUTUBE_RETRY_BUDGET_MS = 20_000L;
    static final String STREAM_USER_AGENT = "Mozilla/5.0 (Linux; Android 4.4.4)";

    private static final class CachedStreamEntry {
        final StreamResult result;
        final long untilMs;

        CachedStreamEntry(StreamResult result, long untilMs) {
            this.result = result;
            this.untilMs = untilMs;
        }
    }

    private final Context appContext;
    private final StreamFinder.Clock clock;
    private final OkHttpClient client;
    /** Gọi chính YouTube: chờ đủ lâu cho 4G yếu, nhưng luôn có giới hạn tổng để không treo. */
    private final OkHttpClient youtubeClient;
    /** Gợi ý từ khóa: chỉ thử nhanh rồi bỏ. */
    private final OkHttpClient suggestClient;
    private final OkHttpClient downloadClient;
    /** Mạng yếu mà bấm liên tục thì các yêu cầu cũ còn kẹt chờ hết giờ; yêu cầu mới không được phải xếp hàng sau chúng. */
    private final ExecutorService executor = CarThreads.growingPool("yt-search", CarThreads.WAITED_FOR);
    /** Trang chủ chạy riêng để không bắt bài hát người dùng vừa bấm phải chờ. */
    private final ExecutorService feedExecutor = CarThreads.pool("yt-feed", 1, CarThreads.CAN_WAIT);
    private final ExecutorService feedPartExecutor = CarThreads.pool("yt-feed-part", 2, CarThreads.CAN_WAIT);
    private final ExecutorService resolveExecutor = CarThreads.growingPool("yt-resolve", CarThreads.WAITED_FOR);
    private final ExecutorService downloadExecutor = CarThreads.pool("yt-download", 1, CarThreads.CAN_WAIT);
    private final ExecutorService suggestExecutor = CarThreads.pool("yt-suggest", 1, CarThreads.WAITED_FOR);
    private final Handler mainHandler;
    /** Số của yêu cầu phát mới nhất. Mạng yếu mà bấm chuyển bài liên tục thì các yêu cầu cũ tự dừng, nhường mạng. */
    private final AtomicInteger latestRequest = new AtomicInteger();
    private final StreamFinder finder;
    private final Map<String, CachedStreamEntry> resolvedStreamCache = new LinkedHashMap<String, CachedStreamEntry>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CachedStreamEntry> eldest) {
            return size() > MAX_STREAM_CACHE_ENTRIES;
        }
    };

    /** @param youtubeOnlyClient client của {@link TlsHelper#createYouTubeClient}: kết nối của nó có thể bị đóng hết để mở lại */
    public YouTubeResolver(Context context, OkHttpClient youtubeOnlyClient) {
        this(context, youtubeOnlyClient, new Handler(Looper.getMainLooper()), SystemClock::elapsedRealtime);
    }

    YouTubeResolver(Context context, OkHttpClient youtubeOnlyClient, Handler mainHandler, StreamFinder.Clock clock) {
        this.mainHandler = mainHandler;
        this.clock = clock;
        this.appContext = context != null ? context.getApplicationContext() : null;
        this.client = youtubeOnlyClient != null ? youtubeOnlyClient : TlsHelper.createYouTubeClient(context);
        this.youtubeClient = this.client.newBuilder()
                .connectTimeout(7000L, TimeUnit.MILLISECONDS)
                .readTimeout(12_000L, TimeUnit.MILLISECONDS)
                .callTimeout(20_000L, TimeUnit.MILLISECONDS)
                .build();
        final OkHttpClient probeClient = this.client.newBuilder()
                .connectTimeout(5000L, TimeUnit.MILLISECONDS)
                .readTimeout(6000L, TimeUnit.MILLISECONDS)
                .callTimeout(9000L, TimeUnit.MILLISECONDS)
                .build();
        final OkHttpClient segmentClient = this.client.newBuilder()
                .connectTimeout(8000L, TimeUnit.MILLISECONDS)
                .readTimeout(12_000L, TimeUnit.MILLISECONDS)
                .build();
        final SavedText visitor = new SavedText(appContext, "yt_visitor");
        final SavedText way = new SavedText(appContext, "yt_way");
        final SavedText version = new SavedText(appContext, "yt_app_version");
        this.finder = new StreamFinder(youtubeClient, probeClient, segmentClient, new VisitorMemory(visitor),
                new WayMemory(way), new NewestAppVersion(version, () -> readPage(NewestAppVersion.LOOKUP_URL)), clock);
        this.suggestClient = this.client.newBuilder()
                .connectTimeout(2200L, TimeUnit.MILLISECONDS)
                .readTimeout(2500L, TimeUnit.MILLISECONDS)
                .callTimeout(6000L, TimeUnit.MILLISECONDS)
                .build();
        this.downloadClient = this.client.newBuilder()
                .connectTimeout(15000L, TimeUnit.MILLISECONDS)
                .readTimeout(30000L, TimeUnit.MILLISECONDS)
                .build();
    }

    /** Một dòng chữ nhớ qua các lần tắt máy, để lần sau phát được ngay bài đầu tiên. */
    private static final class SavedText implements VisitorMemory.Store, WayMemory.Store, NewestAppVersion.Store {
        private final Context context;
        private final String key;

        SavedText(Context context, String key) {
            this.context = context;
            this.key = key;
        }

        private SharedPreferences prefs() {
            return context == null ? null : context.getSharedPreferences("yt_session", Context.MODE_PRIVATE);
        }

        @Override
        public String load() {
            SharedPreferences p = prefs();
            return p != null ? p.getString(key, null) : null;
        }

        @Override
        public void save(String value) {
            SharedPreferences p = prefs();
            if (p != null) p.edit().putString(key, value).apply();
        }
    }

    private String readPage(String url) throws Exception {
        return fetch(youtubeClient, new Request.Builder().url(url).build(), response -> {
            if (!response.isSuccessful() || response.body() == null) throw new Exception("HTTP " + response.code());
            return response.body().string();
        });
    }

    /** Mở sẵn kết nối tới YouTube để bấm phát bài đầu tiên nhanh nhất. */
    public void prewarmAsync() {
        resolveExecutor.execute(() -> {
            if (isDeviceOfflineFast()) return;
            try {
                fetch(youtubeClient, new Request.Builder()
                        .url("https://" + StreamFinder.API_HOSTS[0] + "/generate_204").build(), Response::code);
                NetHealthChecker.markOnlineSuccess();
            } catch (Exception ignored) {
                // Chưa có mạng: khi bấm phát sẽ nối lại.
            }
        });
    }

    public void invalidateCachedStream(String videoId) {
        String vid = extractVideoId(videoId);
        if (vid == null) return;
        synchronized (resolvedStreamCache) {
            resolvedStreamCache.remove(vid);
        }
    }

    /** Đổi mạng: link nhạc gắn với địa chỉ mạng lúc lấy nên các link lấy sẵn không còn dùng được. */
    public void onNetworkChanged() {
        finder.onNetworkChanged();
        synchronized (resolvedStreamCache) {
            resolvedStreamCache.clear();
        }
    }

    /** Máy chủ nhạc từ chối luồng đang phát: bỏ link cũ, lần lấy sau dùng cách khác. */
    public void markStreamRejected(String videoId, StreamResult rejected) {
        invalidateCachedStream(videoId);
        if (rejected != null && rejected.way != null) finder.onStreamRejected(rejected.way);
    }

    /** Gọi trên luồng nền. @return mỗi cách lấy nhạc một dòng, cho biết cách nào đang chạy được */
    String describeWays() {
        return finder.describeWays("kJQP7kiw5Fk");
    }

    /** Lấy sẵn link của bài sắp phát, để hết bài này là nghe được bài kia ngay cả khi mạng đang yếu. */
    public void preloadStreamAsync(final String inputOrVideoId) {
        final String vid = extractVideoId(inputOrVideoId);
        if (vid == null || isDeviceOfflineFast()) return;
        if (getCachedStream(vid) != null) return;
        resolveExecutor.execute(() -> {
            if (isDeviceOfflineFast() || getCachedStream(vid) != null) return;
            try {
                putCachedStream(vid, finder.find(vid, this::isDeviceOfflineFast));
            } catch (Exception notNow) {
                // Tới lúc phát sẽ lấy lại và báo lỗi nếu có.
            }
        });
    }

    private StreamResult getCachedStream(String videoId) {
        if (videoId == null) return null;
        synchronized (resolvedStreamCache) {
            CachedStreamEntry e = resolvedStreamCache.get(videoId);
            if (e == null) return null;
            if (clock.nowMs() >= e.untilMs) {
                resolvedStreamCache.remove(videoId);
                return null;
            }
            return e.result;
        }
    }

    private void putCachedStream(String videoId, StreamResult result) {
        // Link chưa đọc thử được vì rớt mạng thì không giữ: lần nối lại sau xin link mới, có thể được máy chủ khác.
        if (videoId == null || result == null || !result.confirmed || result.lifetimeMs <= 0L) return;
        synchronized (resolvedStreamCache) {
            resolvedStreamCache.put(videoId, new CachedStreamEntry(result, clock.nowMs() + result.lifetimeMs));
        }
    }

    private boolean isDeviceOfflineFast() {
        return appContext != null && !NetHealthChecker.isTransportConnected(appContext);
    }

    interface YouTubeCall<T> {
        /** @param attempt 0 cho lần đầu, tăng dần khi gọi lại */
        T run(int attempt) throws Exception;
    }

    interface StopCheck {
        /** true nếu gọi lại không còn ích gì: máy mất mạng, hoặc người dùng đã chọn bài khác. */
        boolean shouldStop();
    }

    private <T> T callYouTube(YouTubeCall<T> call) throws Exception {
        return retryOnConnectionDrop(client, this::isDeviceOfflineFast, call);
    }

    static <T> T retryOnConnectionDrop(OkHttpClient http, StopCheck stopCheck, YouTubeCall<T> call) throws Exception {
        return retryOnConnectionDrop(http, YOUTUBE_ATTEMPT_DELAYS_MS, YOUTUBE_RETRY_BUDGET_MS, stopCheck, call);
    }

    /**
     * Gọi lại khi rớt mạng, hết giờ chờ, đứt giữa lúc bắt tay TLS hoặc gặp chứng chỉ giả (lần sau đổi máy chủ).
     * Lỗi do YouTube trả lời (HTTP 4xx, video bị ẩn...) thì gọi lại cũng vậy nên trả về ngay.
     */
    static <T> T retryOnConnectionDrop(
            OkHttpClient http,
            long[] attemptDelaysMs,
            long budgetMs,
            StopCheck stopCheck,
            YouTubeCall<T> call) throws Exception {
        final long startNs = System.nanoTime();
        Exception last = null;
        for (int attempt = 0; attempt < attemptDelaysMs.length; attempt++) {
            if (attempt > 0) {
                long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
                if (elapsedMs + attemptDelaysMs[attempt] >= budgetMs || stopCheck.shouldStop()) break;
                // Kết nối giữ sẵn qua 4G có thể đã chết mà máy không biết: bỏ hết để mở kết nối mới.
                http.connectionPool().evictAll();
                Thread.sleep(attemptDelaysMs[attempt]);
            }
            try {
                return call.run(attempt);
            } catch (Exception e) {
                if (!AudioErrorText.isWorthRetrying(e) && !AudioErrorText.isCertificateFailure(e)) throw e;
                last = e;
            }
        }
        throw last;
    }

    interface ResponseReader<T> {
        T read(Response response) throws Exception;
    }

    /** Gọi mạng và đọc phản hồi; lỗi mạng được gắn tên máy chủ để biết hỏng ở bước nào. */
    static <T> T fetch(OkHttpClient http, Request request, ResponseReader<T> reader) throws Exception {
        final long startNs = System.nanoTime();
        final List<String> path = request.url().pathSegments();
        final String what = request.url().host() + " " + path.get(path.size() - 1);
        try (Response response = http.newCall(request).execute()) {
            T value = reader.read(response);
            NetTrace.add(what + ": " + response.code() + ", " + (System.nanoTime() - startNs) / 1_000_000L + " ms");
            return value;
        } catch (IOException e) {
            NetTrace.add(what + ": " + AudioErrorText.describe(e));
            throw new AudioErrorText.HostException(request.url().host(), e);
        }
    }

    public static String extractVideoId(String input) {
        if (input == null) return null;
        String trimmed = input.trim();
        if (trimmed.matches("^[a-zA-Z0-9_-]{11}$")) {
            return trimmed;
        }
        Matcher matcher = VIDEO_ID_PATTERN.matcher(trimmed);
        return matcher.find() ? matcher.group(1) : null;
    }

    /**
     * Từ khóa gõ liền đúng 11 chữ ("nhactre2026") trông giống hệt mã video. Mã thật hầu như luôn có chữ hoa, nên toàn
     * chữ thường thì hiểu là từ khóa.
     */
    static boolean looksLikeAWord(String input) {
        return input.trim().matches("[a-z0-9_-]{11}");
    }

    public static boolean isDirectMediaUrl(String input) {
        if (input == null) return false;
        String lower = input.trim().toLowerCase(Locale.ROOT);
        return (lower.startsWith("http://") || lower.startsWith("https://"))
                && !lower.contains("youtube.com")
                && !lower.contains("youtu.be");
    }

    public void search(final String query, final boolean newestFirst, final SearchCallback callback) {
        executor.execute(() -> {
            try {
                List<SearchItem> list = searchBlocking(query, newestFirst);
                postSearchSuccess(callback, list);
            } catch (Exception e) {
                postSearchError(callback, e.getMessage());
            }
        });
    }

    public void fetchHomeFeed(final String topicQuery, final SearchCallback callback) {
        feedExecutor.execute(() -> {
            try {
                List<SearchItem> list = fetchHomeFeedBlocking(topicQuery);
                postSearchSuccess(callback, list);
            } catch (Exception e) {
                postSearchError(callback, shorten(AudioErrorText.describe(e)));
            }
        });
    }

    public void fetchPersonalizedHomeFeed(
            final List<SearchItem> playedHistory,
            final List<String> searchHistory,
            final List<SearchItem> favorites,
            final SearchCallback callback) {
        final List<SearchItem> playedCopy = playedHistory != null ? new ArrayList<>(playedHistory) : Collections.<SearchItem>emptyList();
        final List<String> searchCopy = searchHistory != null ? new ArrayList<>(searchHistory) : Collections.<String>emptyList();
        final List<SearchItem> favCopy = favorites != null ? new ArrayList<>(favorites) : Collections.<SearchItem>emptyList();
        feedExecutor.execute(() -> {
            try {
                List<SearchItem> list = fetchPersonalizedHomeFeedBlocking(playedCopy, searchCopy, favCopy);
                postSearchSuccess(callback, list);
            } catch (Exception e) {
                postSearchError(callback, shorten(AudioErrorText.describe(e)));
            }
        });
    }

    public List<SearchItem> fetchPersonalizedHomeFeedBlocking(
            List<SearchItem> playedHistory,
            List<String> searchHistory,
            List<SearchItem> favorites) throws Exception {
        final SearchItem latestPlayed = pickLatestPlayableSeed(playedHistory, favorites);
        final List<String> queries = extractDistinctPersonalizedQueries(playedHistory, searchHistory, favorites);
        if (latestPlayed == null && queries.isEmpty()) {
            return fetchHomeFeedBlocking("");
        }

        final List<List<SearchItem>> buckets = new ArrayList<>();
        final int bucketSlots = (latestPlayed != null ? 1 : 0) + Math.min(2, queries.size());
        for (int i = 0; i < bucketSlots; i++) {
            buckets.add(Collections.<SearchItem>emptyList());
        }

        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(bucketSlots);
        final java.util.concurrent.atomic.AtomicReference<Exception> failure =
                new java.util.concurrent.atomic.AtomicReference<>();
        int slotIdx = 0;
        if (latestPlayed != null) {
            final int targetSlot = slotIdx++;
            feedPartExecutor.execute(() -> {
                try {
                    List<SearchItem> rel = fetchRelatedTracksBlocking(latestPlayed.videoId, latestPlayed.title);
                    if (rel != null) buckets.set(targetSlot, rel);
                } catch (Exception e) {
                    failure.compareAndSet(null, e);
                } finally {
                    latch.countDown();
                }
            });
        }
        for (int i = 0; i < Math.min(2, queries.size()); i++) {
            final String q = queries.get(i);
            final int targetSlot = slotIdx++;
            feedPartExecutor.execute(() -> {
                try {
                    List<SearchItem> found = searchBlocking(q, false);
                    if (found != null) buckets.set(targetSlot, found);
                } catch (Exception e) {
                    failure.compareAndSet(null, e);
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            // Màn hình đang hiện danh sách lưu từ lần trước nên cứ chờ cho đủ, không vội tải thêm nguồn khác.
            latch.await(25_000L, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }

        List<SearchItem> merged = interleavePersonalizedBuckets(new ArrayList<>(buckets), 30);
        if (!merged.isEmpty()) {
            return merged;
        }
        if (latch.getCount() > 0L || failure.get() != null) {
            throw failure.get() != null ? failure.get() : new IOException("Lỗi mạng www.youtube.com: timeout");
        }
        return fetchHomeFeedBlocking("");
    }

    static SearchItem pickLatestPlayableSeed(List<SearchItem> playedHistory, List<SearchItem> favorites) {
        if (playedHistory != null) {
            for (int i = playedHistory.size() - 1; i >= 0; i--) {
                SearchItem it = playedHistory.get(i);
                String vid = it != null ? extractVideoId(it.videoId) : null;
                if (vid != null && !vid.isEmpty()) return it;
            }
        }
        if (favorites != null) {
            for (SearchItem it : favorites) {
                String vid = it != null ? extractVideoId(it.videoId) : null;
                if (vid != null && !vid.isEmpty()) return it;
            }
        }
        return null;
    }

    static List<String> extractDistinctPersonalizedQueries(
            List<SearchItem> playedHistory,
            List<String> searchHistory,
            List<SearchItem> favorites) {
        List<String> out = new ArrayList<>();
        List<String> seenLow = new ArrayList<>();
        if (searchHistory != null) {
            for (String kw : searchHistory) {
                addUniqueQuery(kw, out, seenLow, 3);
            }
        }
        if (playedHistory != null && out.size() < 3) {
            for (int i = playedHistory.size() - 1; i >= 0 && out.size() < 3; i--) {
                SearchItem it = playedHistory.get(i);
                if (it == null) continue;
                String ch = YouTubeLibraryStore.sanitizeChannelName(it.author);
                if (!ch.isEmpty()) {
                    addUniqueQuery(ch, out, seenLow, 3);
                }
                if (out.size() < 3 && it.title != null && !it.title.isEmpty()) {
                    addUniqueQuery(cleanRelatedSearchQuery(it.title), out, seenLow, 3);
                }
            }
        }
        if (favorites != null && out.size() < 3) {
            for (SearchItem it : favorites) {
                if (it == null) continue;
                String ch = YouTubeLibraryStore.sanitizeChannelName(it.author);
                if (!ch.isEmpty()) addUniqueQuery(ch, out, seenLow, 3);
            }
        }
        return out;
    }

    private static void addUniqueQuery(String raw, List<String> out, List<String> seenLow, int limit) {
        if (raw == null || out.size() >= limit) return;
        String clean = raw.trim();
        if (clean.length() < 2) return;
        if (extractVideoId(clean) != null || isDirectMediaUrl(clean)) return;
        String low = clean.toLowerCase(Locale.ROOT);
        if (!seenLow.contains(low)) {
            seenLow.add(low);
            out.add(clean);
        }
    }

    static List<SearchItem> interleavePersonalizedBuckets(List<List<SearchItem>> buckets, int maxCount) {
        List<SearchItem> out = new ArrayList<>();
        List<String> seenIds = new ArrayList<>();
        if (buckets == null || buckets.isEmpty()) return out;
        int maxLen = 0;
        for (List<SearchItem> b : buckets) {
            if (b != null && b.size() > maxLen) maxLen = b.size();
        }
        for (int idx = 0; idx < maxLen && out.size() < maxCount; idx++) {
            for (int bIdx = 0; bIdx < buckets.size() && out.size() < maxCount; bIdx++) {
                List<SearchItem> b = buckets.get(bIdx);
                if (b == null || idx >= b.size()) continue;
                SearchItem it = b.get(idx);
                if (it == null) continue;
                String vid = extractVideoId(it.videoId);
                if (vid == null || vid.isEmpty() || seenIds.contains(vid)) continue;
                seenIds.add(vid);
                out.add(it);
            }
        }
        return out;
    }

    public List<SearchItem> fetchHomeFeedBlocking(String topicQuery) throws Exception {
        if (isDeviceOfflineFast()) {
            throw new Exception("Mất mạng");
        }
        String cleanTopic = topicQuery == null ? "" : topicQuery.trim();
        // Trang chủ và trang thịnh hành của YouTube không còn trả video cho khách chưa đăng nhập, nên tìm
        // thẳng một chủ đề mặc định thay vì tải hai trang đó (khoảng 1 MB) rồi bỏ.
        return searchBlocking(cleanTopic.isEmpty() ? DEFAULT_HOME_QUERY : cleanTopic, false);
    }

    public void fetchChannelVideos(final String channelId, final String channelName, final SearchCallback callback) {
        executor.execute(() -> {
            try {
                List<SearchItem> list = fetchChannelVideosBlocking(channelId, channelName);
                postSearchSuccess(callback, list);
            } catch (Exception e) {
                postSearchError(callback, shorten(AudioErrorText.describe(e)));
            }
        });
    }

    public List<SearchItem> fetchChannelVideosBlocking(String channelId, String channelName) throws Exception {
        String cleanId = channelId == null ? "" : channelId.trim();
        String cleanName = channelName == null ? "" : channelName.trim();
        if (cleanId.startsWith("UC") && cleanId.length() >= 10) {
            try {
                List<SearchItem> direct = fetchYouTubePageVideos(
                        "https://www.youtube.com/channel/" + cleanId + "/videos?gl=VN&hl=vi", 36);
                if (!direct.isEmpty()) {
                    List<SearchItem> normalized = new ArrayList<>(direct.size());
                    for (SearchItem it : direct) {
                        String fallbackAuthor = cleanName.isEmpty() ? "Kênh YouTube" : cleanName;
                        String a = fallbackAuthor;
                        String pub = it.publishedText;
                        if (cleanName.isEmpty() && it.author != null && !it.author.isEmpty()
                                && !"YouTube".equals(it.author) && !looksLikeStatsText(it.author)) {
                            a = it.author;
                        } else if ((pub == null || pub.isEmpty()) && looksLikeStatsText(it.author)) {
                            pub = it.author;
                        }
                        String cid = !it.channelId.isEmpty() ? it.channelId : cleanId;
                        normalized.add(new SearchItem(it.videoId, it.title, a, it.durationText, pub, cid, it.viewCountText));
                    }
                    return normalized;
                }
            } catch (Exception ignored) {
            }
        }
        if (cleanName.isEmpty()) {
            throw new Exception("Không có tên kênh");
        }
        List<SearchItem> searched = searchBlocking(cleanName, false);
        String needle = cleanName.toLowerCase(Locale.ROOT);
        List<SearchItem> exact = new ArrayList<>();
        List<SearchItem> related = new ArrayList<>();
        for (SearchItem it : searched) {
            String authorLow = it.author != null ? it.author.toLowerCase(Locale.ROOT) : "";
            if (authorLow.contains(needle) || needle.contains(authorLow)) {
                exact.add(it);
            } else {
                related.add(it);
            }
        }
        exact.addAll(related);
        return exact;
    }

    public void suggestKeywords(final String query, final SuggestCallback callback) {
        if (callback == null) return;
        final String trimmed = query == null ? "" : query.trim();
        if (trimmed.isEmpty()) {
            mainHandler.post(() -> callback.onResult(Collections.<String>emptyList()));
            return;
        }
        suggestExecutor.execute(() -> {
            List<String> out = fetchSuggestKeywordsBlocking(trimmed);
            mainHandler.post(() -> callback.onResult(out));
        });
    }

    private List<String> fetchSuggestKeywordsBlocking(String query) {
        List<String> out = new ArrayList<>();
        try {
            String encoded = URLEncoder.encode(query, "UTF-8");
            String url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=vi&gl=VN&q=" + encoded;
            Request req = new Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                    .build();
            try (Response resp = suggestClient.newCall(req).execute()) {
                if (resp.isSuccessful() && resp.body() != null) {
                    JSONArray root = new JSONArray(resp.body().string());
                    JSONArray arr = root.optJSONArray(1);
                    if (arr != null) {
                        for (int i = 0; i < arr.length() && out.size() < 10; i++) {
                            String item = arr.optString(i, "").trim();
                            if (!item.isEmpty() && !out.contains(item)) {
                                out.add(item);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (!out.isEmpty()) return out;

        try {
            String encoded = URLEncoder.encode(query, "UTF-8");
            String url = "https://clients1.google.com/complete/search?client=youtube&ds=yt&hl=vi&gl=VN&q=" + encoded;
            Request req = new Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                    .build();
            try (Response resp = suggestClient.newCall(req).execute()) {
                if (resp.isSuccessful() && resp.body() != null) {
                    String raw = resp.body().string();
                    int firstBracket = raw.indexOf('[');
                    int lastBracket = raw.lastIndexOf(']');
                    if (firstBracket >= 0 && lastBracket > firstBracket) {
                        JSONArray root = new JSONArray(raw.substring(firstBracket, lastBracket + 1));
                        JSONArray arr = root.optJSONArray(1);
                        if (arr != null) {
                            for (int i = 0; i < arr.length() && out.size() < 10; i++) {
                                JSONArray entry = arr.optJSONArray(i);
                                String item = entry != null ? entry.optString(0, "").trim() : arr.optString(i, "").trim();
                                if (!item.isEmpty() && !out.contains(item)) {
                                    out.add(item);
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public void fetchRelatedTracks(final String videoId, final String fallbackTitle, final SearchCallback callback) {
        latestRequest.incrementAndGet();
        executor.execute(() -> {
            try {
                List<SearchItem> list = fetchRelatedTracksBlocking(videoId, fallbackTitle);
                postSearchSuccess(callback, list);
            } catch (Exception e) {
                postSearchError(callback, shorten(AudioErrorText.describe(e)));
            }
        });
    }

    public List<SearchItem> fetchRelatedTracksBlocking(String videoId, String fallbackTitle) throws Exception {
        List<SearchItem> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        if (videoId != null && !videoId.isEmpty()) {
            seen.add(videoId);
            JSONObject payload = buildWebPayload();
            payload.put("videoId", videoId);
            for (SearchItem item : askWebApi(WEB_NEXT_URL, WEB_NEXT_FIELDS, payload, 21)) {
                if (out.size() < 20 && !seen.contains(item.videoId)) {
                    seen.add(item.videoId);
                    out.add(item);
                }
            }
        }
        if (out.isEmpty()) {
            String q = cleanRelatedSearchQuery(fallbackTitle);
            List<SearchItem> searched = searchBlocking(q, false);
            for (SearchItem item : searched) {
                if (item.videoId != null && !seen.contains(item.videoId)) {
                    seen.add(item.videoId);
                    out.add(item);
                }
            }
        }
        return out;
    }

    private static String cleanRelatedSearchQuery(String title) {
        if (title == null) return "nhac tre hay nhat 2026";
        String cleaned = title.replaceAll("\\[Audio\\]", "")
                .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleaned.isEmpty()) return "nhac tre hay nhat 2026";
        String[] words = cleaned.split("\\s+");
        if (words.length <= 4) return cleaned + " nhac";
        return words[0] + " " + words[1] + " " + words[2] + " " + words[3];
    }

    public List<SearchItem> searchBlocking(String query, boolean newestFirst) throws Exception {
        String trimmed = query == null ? "" : query.trim();
        if (trimmed.isEmpty()) {
            throw new Exception("Chưa nhập từ khóa tìm kiếm");
        }
        if (isDeviceOfflineFast()) {
            throw new Exception("Mất mạng");
        }

        try {
            List<SearchItem> list = searchYouTubeDirect(trimmed, newestFirst);
            NetHealthChecker.markOnlineSuccess();
            return list;
        } catch (Exception e) {
            if (isDeviceOfflineFast()) throw new Exception("Mất mạng");
            throw new Exception("Lỗi tìm kiếm (" + shorten(AudioErrorText.describe(e)) + ")", e);
        }
    }

    /** Chỉ yêu cầu mới nhất được trả kết quả; yêu cầu đã bị thay bằng bài khác thì dừng và không gọi callback. */
    public void resolve(final String inputOrVideoId, final ResolveCallback callback) {
        final int ticket = latestRequest.incrementAndGet();
        resolveExecutor.execute(() -> {
            if (ticket != latestRequest.get()) return;
            String trimmed = inputOrVideoId == null ? "" : inputOrVideoId.trim();
            if (trimmed.isEmpty()) {
                postResolveError(callback, "Chưa nhập từ khóa hoặc link");
                return;
            }

            if (isDirectMediaUrl(trimmed)) {
                boolean hls = trimmed.toLowerCase(Locale.ROOT).contains(".m3u8");
                postResolveSuccess(callback, new StreamResult("Luồng trực tiếp", trimmed, null, hls));
                return;
            }

            if (isDeviceOfflineFast()) {
                postResolveError(callback, "Mất mạng");
                return;
            }

            String videoId = extractVideoId(trimmed);
            if (videoId == null) {
                try {
                    videoId = findFirstVideoIdBlocking(trimmed);
                } catch (Exception e) {
                    postResolveError(callback, isDeviceOfflineFast() ? "Mất mạng"
                            : "Lỗi lấy luồng YouTube: " + shorten(AudioErrorText.describe(e)));
                    return;
                }
            }
            if (videoId == null) {
                postResolveError(callback, isDeviceOfflineFast() ? "Mất mạng" : "Không tìm thấy video phù hợp");
                return;
            }

            StreamResult cached = getCachedStream(videoId);
            if (cached != null) {
                postResolveSuccess(callback, cached);
                return;
            }

            final String vid = videoId;
            try {
                StreamResult found = finder.find(vid, () -> ticket != latestRequest.get() || isDeviceOfflineFast());
                if (ticket != latestRequest.get()) return;
                NetHealthChecker.markOnlineSuccess();
                putCachedStream(vid, found);
                postResolveSuccess(callback, found);
            } catch (StreamFinder.SongUnavailableException e) {
                if (ticket != latestRequest.get()) return;
                postResolveError(callback, e.getMessage());
            } catch (Exception e) {
                if (ticket != latestRequest.get()) return;
                postResolveError(callback, isDeviceOfflineFast() ? "Mất mạng"
                        : "Lỗi lấy luồng YouTube: " + shorten(AudioErrorText.describe(e)));
            }
        });
    }

    /**
     * Resolves a progressive downloadable audio (preferred .m4a) or muxed .mp4 stream for the given
     * YouTube video ID/query and downloads it onto the target storage folder via a .part temp file.
     */
    public void downloadAudioToStorage(
            final String inputOrVideoId,
            final String titleHint,
            final String authorHint,
            final UsbStorageHelper.SaveLocation destination,
            final DownloadCallback callback) {
        downloadExecutor.execute(() -> {
            if (destination == null || destination.directory == null) {
                postDownloadError(callback, "Không tìm thấy thư mục lưu trữ hợp lệ");
                return;
            }
            if (!UsbStorageHelper.prepareWritableDir(destination.directory)) {
                postDownloadError(callback, "Không có quyền ghi vào " + destination.displayLabel);
                return;
            }

            String trimmed = inputOrVideoId == null ? "" : inputOrVideoId.trim();
            if (trimmed.isEmpty()) {
                postDownloadError(callback, "Chưa chọn bài hát/video để tải");
                return;
            }

            String initialTitle = (titleHint != null && !titleHint.trim().isEmpty()) ? titleHint.trim() : "Nhạc YouTube";
            postDownloadStarted(callback, initialTitle);

            String videoId = extractVideoId(trimmed);
            if (videoId == null) {
                try {
                    videoId = findFirstVideoIdBlocking(trimmed);
                } catch (Exception e) {
                    postDownloadError(callback, WEAK_NETWORK_DOWNLOAD_ERROR);
                    return;
                }
            }
            if (videoId == null) {
                postDownloadError(callback, "Không tìm thấy video YouTube phù hợp để tải");
                return;
            }

            ResolveProgressiveOutcome resolved = resolveProgressiveDownloadBlocking(videoId);
            if (resolved.candidate == null) {
                postDownloadError(callback, resolved.errorMessage);
                return;
            }

            DownloadCandidate cand = resolved.candidate;
            String finalTitle = initialTitle;
            if ((titleHint == null || titleHint.trim().isEmpty() || titleHint.startsWith("YouTube • "))
                    && cand.streamTitle != null && !cand.streamTitle.trim().isEmpty()) {
                finalTitle = cand.streamTitle.trim();
            }

            String fileName = UsbStorageHelper.sanitizeDownloadFilename(finalTitle, authorHint, cand.extension);
            File targetFile = UsbStorageHelper.resolveUniqueTargetFile(destination.directory, fileName);
            if (targetFile == null) {
                postDownloadError(callback, "Không thể tạo tệp trên " + destination.displayLabel);
                return;
            }
            File partFile = new File(destination.directory, "." + targetFile.getName() + ".part");

            try {
                if (cand.segments != null) {
                    downloadSegments(cand.segments, partFile, callback);
                } else {
                    downloadUrlWithResume(cand.url, partFile, callback);
                }
                if (!partFile.exists() || partFile.length() < 32 * 1024L) {
                    //noinspection ResultOfMethodCallIgnored
                    partFile.delete();
                    postDownloadError(callback, "Tệp tải về quá nhỏ hoặc chưa hoàn chỉnh");
                    return;
                }
                if (targetFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    targetFile.delete();
                }
                if (!partFile.renameTo(targetFile)) {
                    // Fallback copy when cross-FS / odd FUSE mount denies File.renameTo
                    copyFileFallback(partFile, targetFile);
                    //noinspection ResultOfMethodCallIgnored
                    partFile.delete();
                }
                LocalMediaRepository.notifyMediaFileSaved(appContext, targetFile);
                postDownloadSuccess(callback, targetFile, finalTitle, destination);
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                partFile.delete();
                postDownloadError(callback, isStorageProblem(e)
                        ? "Không ghi được vào " + destination.displayLabel + ": hết chỗ hoặc USB đã bị rút"
                        : "Tải nhạc lỗi: " + shorten(AudioErrorText.describe(e)));
            }
        });
    }

    private static final class ResolveProgressiveOutcome {
        final DownloadCandidate candidate;
        final String errorMessage;

        ResolveProgressiveOutcome(DownloadCandidate candidate, String errorMessage) {
            this.candidate = candidate;
            this.errorMessage = errorMessage;
        }
    }

    private ResolveProgressiveOutcome resolveProgressiveDownloadBlocking(String videoId) {
        try {
            StreamResult found = finder.find(videoId, this::isDeviceOfflineFast);
            DownloadCandidate c = pickProgressiveDownloadCandidate(found);
            if (c != null) return new ResolveProgressiveOutcome(c, "");
            return new ResolveProgressiveOutcome(null,
                    "Video chỉ có luồng phát trực tiếp (HLS), chưa thể tải thành tệp âm thanh");
        } catch (Exception e) {
            if (AudioErrorText.isConnectionDrop(e)) {
                return new ResolveProgressiveOutcome(null, WEAK_NETWORK_DOWNLOAD_ERROR);
            }
            return new ResolveProgressiveOutcome(null, "Không tải được từ YouTube: "
                    + shorten(AudioErrorText.describe(e)));
        }
    }

    static DownloadCandidate pickProgressiveDownloadCandidate(StreamResult res) {
        if (res == null) return null;
        if (res.segments != null) return new DownloadCandidate("", res.segments, ".m4a", res.title);
        if (isProgressiveHttpUrl(res.audioUrl)) {
            return new DownloadCandidate(
                    res.audioUrl,
                    null,
                    inferProgressiveExtension(res.audioUrl, ".m4a"),
                    res.title);
        }
        if (!res.isHls && isProgressiveHttpUrl(res.videoUrl)) {
            return new DownloadCandidate(
                    res.videoUrl,
                    null,
                    inferProgressiveExtension(res.videoUrl, ".mp4"),
                    res.title);
        }
        return null;
    }

    private static boolean isProgressiveHttpUrl(String url) {
        if (url == null) return false;
        String low = url.trim().toLowerCase(Locale.ROOT);
        if (!low.startsWith("http://") && !low.startsWith("https://")) {
            return false;
        }
        return !low.contains(".m3u8");
    }

    static String inferProgressiveExtension(String url, String defaultExt) {
        if (url == null) return defaultExt;
        String low = url.toLowerCase(Locale.ROOT);
        if (low.contains("mime=audio%2fmp4") || low.contains("mime=audio/mp4")
                || low.contains("itag=140") || low.contains("itag=139") || low.contains("itag=141")
                || low.contains(".m4a")) {
            return ".m4a";
        }
        if (low.contains("mime=audio%2fwebm") || low.contains("mime=audio/webm")
                || low.contains("itag=251") || low.contains("itag=250") || low.contains("itag=249")
                || low.contains(".webm")) {
            return ".webm";
        }
        if (low.contains("mime=audio%2fmpeg") || low.contains("mime=audio/mpeg") || low.contains(".mp3")) {
            return ".mp3";
        }
        if (low.contains("mime=video%2fmp4") || low.contains("mime=video/mp4")
                || low.contains("itag=18") || low.contains("itag=22") || low.contains(".mp4")) {
            return ".mp4";
        }
        return defaultExt;
    }

    private void downloadSegments(SabrAudio audio, File partFile, DownloadCallback callback) throws Exception {
        byte[] buffer = new byte[16 * 1024];
        long done = 0L;
        int failuresInARow = 0;
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(partFile))) {
            while (done < audio.length()) {
                int n;
                try {
                    n = audio.read(done, buffer, 0, buffer.length);
                } catch (SabrAudio.RejectedException refused) {
                    throw refused;
                } catch (IOException weakNetwork) {
                    waitBeforeDownloadingAgain(++failuresInARow, weakNetwork);
                    continue;
                }
                if (n < 0) break;
                out.write(buffer, 0, n);
                int before = (int) (done * 50L / audio.length());
                done += n;
                failuresInARow = 0;
                if (done * 50L / audio.length() != before) {
                    postDownloadProgress(callback, (int) (done * 100L / audio.length()), done, audio.length());
                }
            }
        }
    }

    /** Sóng yếu lúc xe chạy: chờ lâu dần, chỉ bỏ cuộc khi khoảng một phút rưỡi liền không tải thêm được chút nào. */
    private static void waitBeforeDownloadingAgain(int failuresInARow, IOException reason) throws Exception {
        if (failuresInARow > MAX_DOWNLOAD_FAILURES || isStorageProblem(reason)) throw reason;
        Thread.sleep(Math.min(30_000L, 500L << failuresInARow));
    }

    /** Lỗi khi ghi ra USB (đầy, bị rút, khóa ghi), không phải lỗi mạng. */
    static boolean isStorageProblem(Exception e) {
        String message = String.valueOf(e.getMessage());
        return e instanceof java.io.FileNotFoundException
                || message.startsWith("write failed") || message.startsWith("open failed");
    }

    private void downloadUrlWithResume(String url, File partFile, DownloadCallback callback) throws Exception {
        downloadUrlWithResume(downloadClient, mainHandler, url, partFile, callback);
    }

    static void downloadUrlWithResume(
            OkHttpClient httpClient,
            Handler uiHandler,
            String url,
            File partFile,
            DownloadCallback callback) throws Exception {
        //noinspection ResultOfMethodCallIgnored
        if (partFile.exists()) partFile.delete();
        long downloaded = 0L;
        long totalBytes = -1L;
        int lastPct = -1;
        long lastProgressPostMs = 0L;
        byte[] buffer = new byte[16 * 1024];

        for (int failuresInARow = 0; ; ) {
            final long before = downloaded;
            Request.Builder reqBuilder = new Request.Builder()
                    .url(url)
                    .header("User-Agent", STREAM_USER_AGENT)
                    .header("Accept-Encoding", "identity");
            boolean resuming = downloaded > 0L;
            if (resuming) {
                reqBuilder.header("Range", "bytes=" + downloaded + "-");
            }
            try (Response resp = httpClient.newCall(reqBuilder.build()).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) {
                    throw new IllegalStateException("HTTP " + resp.code());
                }
                if (resuming && resp.code() == 200) {
                    // Server ignored Range and restarted from 0
                    downloaded = 0L;
                }
                if (totalBytes <= 0L) {
                    totalBytes = parseTotalBytesFromResponse(resp, downloaded);
                }
                try (InputStream in = resp.body().byteStream();
                     OutputStream out = new BufferedOutputStream(new FileOutputStream(partFile, downloaded > 0L))) {
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        out.write(buffer, 0, n);
                        downloaded += n;
                        long now = System.currentTimeMillis();
                        int pct = totalBytes > 0L ? (int) Math.min(99L, (downloaded * 100L) / totalBytes) : -1;
                        if (now - lastProgressPostMs >= 250L || (pct >= 0 && pct - lastPct >= 2)) {
                            lastProgressPostMs = now;
                            lastPct = pct;
                            dispatchDownloadProgress(uiHandler, callback, pct, downloaded, totalBytes);
                        }
                    }
                    out.flush();
                }
                if (totalBytes <= 0L || downloaded >= totalBytes) {
                    dispatchDownloadProgress(uiHandler, callback, 100, downloaded, totalBytes > 0L ? totalBytes : downloaded);
                    return;
                }
                throw new IOException("Đứt kết nối giữa chừng (" + downloaded + "/" + totalBytes + " bytes)");
            } catch (IOException weakNetwork) {
                downloaded = partFile.length(); // chỉ tính phần đã thật sự nằm trên USB
                failuresInARow = downloaded > before ? 1 : failuresInARow + 1;
                waitBeforeDownloadingAgain(failuresInARow, weakNetwork);
            }
        }
    }

    private static void dispatchDownloadProgress(
            Handler uiHandler,
            final DownloadCallback cb,
            final int pct,
            final long downloaded,
            final long total) {
        if (cb == null) return;
        if (uiHandler != null) {
            uiHandler.post(() -> cb.onProgress(pct, downloaded, total));
        } else {
            cb.onProgress(pct, downloaded, total);
        }
    }

    private static long parseTotalBytesFromResponse(Response resp, long startOffset) {
        String contentRange = resp.header("Content-Range", "");
        if (contentRange != null) {
            int slash = contentRange.lastIndexOf('/');
            if (slash > 0 && slash + 1 < contentRange.length()) {
                try {
                    long parsed = Long.parseLong(contentRange.substring(slash + 1).trim());
                    if (parsed > 0L) return parsed;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        long len = resp.body() != null ? resp.body().contentLength() : -1L;
        return len > 0L ? startOffset + len : -1L;
    }

    private static void copyFileFallback(File src, File dst) throws Exception {
        byte[] buf = new byte[16 * 1024];
        try (InputStream in = new java.io.FileInputStream(src);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(dst))) {
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            out.flush();
        }
    }

    private void postDownloadStarted(final DownloadCallback cb, final String title) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onStarted(title));
    }

    private void postDownloadProgress(final DownloadCallback cb, final int pct, final long downloaded, final long total) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onProgress(pct, downloaded, total));
    }

    private void postDownloadSuccess(
            final DownloadCallback cb,
            final File file,
            final String title,
            final UsbStorageHelper.SaveLocation loc) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onSuccess(file, title, loc));
    }

    private void postDownloadError(final DownloadCallback cb, final String msg) {
        if (cb == null) return;
        mainHandler.post(() -> cb.onError(msg != null ? msg : "Tải thất bại"));
    }

    /** @return null nếu không tìm thấy bài nào */
    private String findFirstVideoIdBlocking(String keyword) throws Exception {
        List<SearchItem> list = searchYouTubeDirect(keyword, false);
        return list.isEmpty() ? null : list.get(0).videoId;
    }

    private List<SearchItem> searchYouTubeDirect(String keyword, boolean newestFirst) throws Exception {
        JSONObject payload = buildWebPayload();
        payload.put("query", keyword);
        payload.put("params", newestFirst ? SEARCH_FILTER_VIDEOS_NEWEST : SEARCH_FILTER_VIDEOS);
        List<SearchItem> items = askWebApi(WEB_SEARCH_URL, WEB_SEARCH_FIELDS, payload, 60);
        if (!items.isEmpty()) return items;
        // API không trả kết quả: đọc trang tìm kiếm thường, nặng nhưng cùng dữ liệu.
        String url = "https://www.youtube.com/results?search_query=" + URLEncoder.encode(keyword, "UTF-8") + "&gl=VN&hl=vi";
        if (newestFirst) {
            url += "&sp=CAI%3D";
        }
        return fetchYouTubePageVideos(url, 60);
    }

    /**
     * Hỏi API của trang web YouTube. Xin bản rút gọn trước; nếu YouTube đổi cấu trúc làm bản đó không còn bài nào thì xin
     * bản đầy đủ.
     *
     * @return danh sách rỗng nếu cả hai lần đều không có bài nào
     */
    private List<SearchItem> askWebApi(String url, String fields, JSONObject payload, final int maxCount)
            throws Exception {
        for (String filter : new String[]{"&$fields=" + fields, ""}) {
            final Request request = jsonPost(url + filter, DESKTOP_USER_AGENT, payload);
            try {
                List<SearchItem> items = callYouTube(attempt ->
                        fetch(youtubeClient, request, resp -> scanItems(resp, null, maxCount)));
                if (!items.isEmpty()) return items;
            } catch (Exception e) {
                // Rớt mạng, hoặc YouTube bảo đang hỏi quá nhiều: hỏi thêm ngay chỉ tệ hơn.
                if (AudioErrorText.isWorthRetrying(e) || "HTTP 429".equals(e.getMessage())) throw e;
            }
        }
        return Collections.emptyList();
    }

    private List<SearchItem> fetchYouTubePageVideos(String url, final int maxCount) throws Exception {
        final Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_USER_AGENT)
                .header("Accept-Language", "vi-VN,vi;q=0.9,en;q=0.5")
                .build();
        return callYouTube(attempt ->
                fetch(youtubeClient, request, resp -> scanItems(resp, "ytInitialData", maxCount)));
    }

    private static JSONObject buildWebPayload() throws Exception {
        JSONObject clientObj = new JSONObject();
        clientObj.put("clientName", "WEB");
        clientObj.put("clientVersion", "2.20261222.00.00");
        clientObj.put("hl", "vi");
        clientObj.put("gl", "VN");
        JSONObject payload = new JSONObject();
        payload.put("context", new JSONObject().put("client", clientObj));
        return payload;
    }

    static Request jsonPost(String url, String userAgent, JSONObject payload) {
        return new Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .post(RequestBody.create(MediaType.parse("application/json; charset=utf-8"), payload.toString()))
                .build();
    }

    /** Đọc phản hồi tới đâu nhặt video tới đó, không giữ cả trang trong RAM. */
    static List<SearchItem> scanItems(Response response, String startMarker, final int maxCount) throws Exception {
        if (!response.isSuccessful() || response.body() == null) {
            throw new Exception("HTTP " + response.code());
        }
        final List<SearchItem> out = new ArrayList<>();
        final List<String> seen = new ArrayList<>();
        try {
            YouTubeItemScanner.scan(response.body().charStream(), startMarker, (kind, json) -> {
                try {
                    collectVideoRenderers(new JSONObject().put(kind, new JSONObject(json)), out, seen, maxCount);
                } catch (JSONException ignored) {
                    // Mục hỏng thì bỏ qua, đọc mục kế tiếp.
                }
                return out.size() < maxCount;
            });
        } catch (IOException e) {
            // Đứt mạng giữa chừng nhưng đã có vài bài thì hiện luôn các bài đó.
            if (out.size() < 5) throw e;
        }
        return out;
    }

    static void collectVideoRenderers(Object node, List<SearchItem> out, List<String> seen, int maxCount) {
        if (node == null || out.size() >= maxCount) return;
        if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            JSONObject vr = obj.has("videoRenderer") ? obj.optJSONObject("videoRenderer")
                    : (obj.has("compactVideoRenderer") ? obj.optJSONObject("compactVideoRenderer")
                    : (obj.has("gridVideoRenderer") ? obj.optJSONObject("gridVideoRenderer")
                    : (obj.has("richItemRenderer") ? extractContentRenderer(obj.optJSONObject("richItemRenderer")) : null)));
            if (vr != null) {
                String vid = optStr(vr, "videoId", "");
                if (!vid.isEmpty() && !seen.contains(vid)) {
                    String webUrl = "";
                    JSONObject nav = vr.optJSONObject("navigationEndpoint");
                    if (nav != null) {
                        JSONObject meta = nav.optJSONObject("commandMetadata");
                        if (meta != null) {
                            JSONObject webMeta = meta.optJSONObject("webCommandMetadata");
                            if (webMeta != null) {
                                webUrl = optStr(webMeta, "url", "");
                            }
                        }
                    }
                    if (!webUrl.contains("/shorts/")) {
                        String title = readTextField(vr.optJSONObject("title"), "Video " + vid);
                        JSONObject ownerObj = vr.optJSONObject("ownerText");
                        JSONObject shortByline = vr.optJSONObject("shortBylineText");
                        JSONObject longByline = vr.optJSONObject("longBylineText");
                        String author = readTextField(ownerObj,
                                readTextField(shortByline, readTextField(longByline, "YouTube")));
                        String channelId = extractBrowseIdFromRuns(ownerObj);
                        if (channelId.isEmpty()) channelId = extractBrowseIdFromRuns(shortByline);
                        if (channelId.isEmpty()) channelId = extractBrowseIdFromRuns(longByline);
                        String dur = readTextField(vr.optJSONObject("lengthText"), isLiveNow(vr) ? "Trực tiếp" : "YouTube");
                        String pub = readTextField(vr.optJSONObject("publishedTimeText"), "");
                        String rawViews = readTextField(vr.optJSONObject("shortViewCountText"),
                                readTextField(vr.optJSONObject("viewCountText"), ""));
                        String views = normalizeViewCountText(rawViews);
                        seen.add(vid);
                        out.add(new SearchItem(vid, title, author, dur, pub, channelId, views));
                    }
                }
                return;
            }
            if (obj.has("lockupViewModel")) {
                JSONObject lvm = obj.optJSONObject("lockupViewModel");
                if (lvm != null) {
                    String vid = optStr(lvm, "contentId", "");
                    if (vid.matches("^[a-zA-Z0-9_-]{11}$") && !seen.contains(vid)) {
                        JSONObject metaWrap = lvm.optJSONObject("metadata");
                        JSONObject lmd = metaWrap != null ? metaWrap.optJSONObject("lockupMetadataViewModel") : null;
                        JSONObject titleObj = lmd != null ? lmd.optJSONObject("title") : null;
                        String title = titleObj != null ? optStr(titleObj, "content", "") : "";
                        if (!title.isEmpty()) {
                            String[] lockupMeta = readLockupMeta(lmd);
                            String author = lockupMeta[0];
                            String[] viewsAndDate = splitLockupViewsAndDate(lockupMeta[1]);
                            String views = viewsAndDate[0];
                            String pub = viewsAndDate[1];
                            String dur = readLockupDuration(lvm);
                            String channelId = readLockupChannelId(lmd);
                            seen.add(vid);
                            out.add(new SearchItem(vid, title, author, dur, pub, channelId, views));
                        }
                    }
                }
            }
            JSONArray names = obj.names();
            if (names != null) {
                for (int i = 0; i < names.length() && out.size() < maxCount; i++) {
                    String key = names.optString(i);
                    collectVideoRenderers(obj.opt(key), out, seen, maxCount);
                }
            }
        } else if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length() && out.size() < maxCount; i++) {
                collectVideoRenderers(arr.opt(i), out, seen, maxCount);
            }
        }
    }

    private static boolean isLiveNow(JSONObject videoRenderer) {
        JSONArray badges = videoRenderer.optJSONArray("badges");
        for (int i = 0; badges != null && i < badges.length(); i++) {
            JSONObject badge = badges.optJSONObject(i);
            JSONObject renderer = badge != null ? badge.optJSONObject("metadataBadgeRenderer") : null;
            if (renderer != null && "BADGE_STYLE_TYPE_LIVE_NOW".equals(optStr(renderer, "style", ""))) return true;
        }
        return false;
    }

    private static JSONObject extractContentRenderer(JSONObject richItem) {
        if (richItem == null) return null;
        JSONObject content = richItem.optJSONObject("content");
        if (content == null) return null;
        if (content.has("videoRenderer")) return content.optJSONObject("videoRenderer");
        if (content.has("gridVideoRenderer")) return content.optJSONObject("gridVideoRenderer");
        return null;
    }

    private static String extractBrowseIdFromRuns(JSONObject textObj) {
        if (textObj == null) return "";
        JSONArray runs = textObj.optJSONArray("runs");
        if (runs == null || runs.length() == 0) return "";
        for (int i = 0; i < runs.length(); i++) {
            JSONObject r = runs.optJSONObject(i);
            if (r == null) continue;
            JSONObject nav = r.optJSONObject("navigationEndpoint");
            JSONObject be = nav != null ? nav.optJSONObject("browseEndpoint") : null;
            String bid = be != null ? optStr(be, "browseId", "") : "";
            if (!bid.isEmpty()) return bid;
        }
        return "";
    }

    private static String readLockupChannelId(JSONObject lmd) {
        if (lmd == null) return "";
        try {
            JSONObject image = lmd.optJSONObject("image");
            JSONObject dec = image != null ? image.optJSONObject("decoratedAvatarViewModel") : null;
            JSONObject rendererCtx = dec != null ? dec.optJSONObject("rendererContext") : null;
            JSONObject cmdCtx = rendererCtx != null ? rendererCtx.optJSONObject("commandContext") : null;
            JSONObject onTap = cmdCtx != null ? cmdCtx.optJSONObject("onTap") : null;
            JSONObject innertube = onTap != null ? onTap.optJSONObject("innertubeCommand") : null;
            JSONObject be = innertube != null ? innertube.optJSONObject("browseEndpoint") : null;
            if (be != null) {
                return optStr(be, "browseId", "");
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private static boolean looksLikeStatsText(String text) {
        if (text == null) return false;
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) return false;
        return Character.isDigit(t.charAt(0))
                || t.contains("lượt xem")
                || t.contains("views")
                || t.contains("trước")
                || t.contains("ago");
    }

    static String readLockupDuration(JSONObject lvm) {
        if (lvm == null) return "YouTube";
        try {
            JSONObject ci = lvm.optJSONObject("contentImage");
            JSONObject tvm = ci != null ? ci.optJSONObject("thumbnailViewModel") : null;
            if (tvm == null && ci != null) {
                JSONObject ctm = ci.optJSONObject("collectionThumbnailViewModel");
                JSONObject pt = ctm != null ? ctm.optJSONObject("primaryThumbnail") : null;
                tvm = pt != null ? pt.optJSONObject("thumbnailViewModel") : null;
            }
            JSONArray overlays = tvm != null ? tvm.optJSONArray("overlays") : null;
            if (overlays != null) {
                for (int i = 0; i < overlays.length(); i++) {
                    JSONObject ov = overlays.optJSONObject(i);
                    if (ov == null) continue;
                    JSONObject bot = ov.optJSONObject("thumbnailBottomOverlayViewModel");
                    JSONArray botBadges = bot != null ? bot.optJSONArray("badges") : null;
                    String found = readBadgeText(botBadges);
                    if (!found.isEmpty()) return found;
                    JSONObject bvm = ov.optJSONObject("thumbnailOverlayBadgeViewModel");
                    JSONArray ovBadges = bvm != null ? bvm.optJSONArray("thumbnailBadges") : null;
                    found = readBadgeText(ovBadges);
                    if (!found.isEmpty()) return found;
                }
            }
        } catch (Exception ignored) {
        }
        return "YouTube";
    }

    private static String readBadgeText(JSONArray badges) {
        if (badges == null) return "";
        for (int i = 0; i < badges.length(); i++) {
            JSONObject b = badges.optJSONObject(i);
            JSONObject tb = b != null ? b.optJSONObject("thumbnailBadgeViewModel") : null;
            String t = tb != null ? optStr(tb, "text", "").trim() : "";
            if (!t.isEmpty()) return t;
        }
        return "";
    }

    static String[] readLockupMeta(JSONObject lmd) {
        String author = "YouTube";
        String pub = "";
        if (lmd == null) return new String[]{author, pub};
        try {
            JSONObject md = lmd.optJSONObject("metadata");
            JSONObject cmd = md != null ? md.optJSONObject("contentMetadataViewModel") : null;
            JSONArray rows = cmd != null ? cmd.optJSONArray("metadataRows") : null;
            if (rows != null && rows.length() > 0) {
                List<String> r0Parts = collectMetadataParts(rows.optJSONObject(0));
                String r1Text = rows.length() > 1 ? joinMetadataParts(rows.optJSONObject(1)) : "";
                StringBuilder pubSb = new StringBuilder();
                if (!r0Parts.isEmpty()) {
                    String first = r0Parts.get(0);
                    int startRest = 0;
                    if (!looksLikeStatsText(first)) {
                        author = first;
                        startRest = 1;
                    }
                    for (int i = startRest; i < r0Parts.size(); i++) {
                        if (pubSb.length() > 0) pubSb.append(" • ");
                        pubSb.append(r0Parts.get(i));
                    }
                }
                if (!r1Text.isEmpty()) {
                    if (pubSb.length() > 0) pubSb.append(" • ");
                    pubSb.append(r1Text);
                }
                pub = pubSb.toString();
            }
        } catch (Exception ignored) {
        }
        return new String[]{author, pub};
    }

    static String[] splitLockupViewsAndDate(String combinedPub) {
        if (combinedPub == null || combinedPub.trim().isEmpty()) {
            return new String[]{"", ""};
        }
        String[] parts = combinedPub.split("\\s*[•·]\\s*");
        String views = "";
        StringBuilder dateSb = new StringBuilder();
        for (String rawPart : parts) {
            String p = rawPart != null ? rawPart.trim() : "";
            if (p.isEmpty()) continue;
            if (views.isEmpty() && looksLikeViewCountPart(p)) {
                String norm = normalizeViewCountText(p);
                if (!norm.isEmpty()) {
                    views = norm;
                    continue;
                }
            }
            if (dateSb.length() > 0) dateSb.append(" • ");
            dateSb.append(p);
        }
        return new String[]{views, dateSb.toString()};
    }

    static boolean looksLikeViewCountPart(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.isEmpty()) return false;
        String low = t.toLowerCase(Locale.ROOT);
        if (low.contains("trước") || low.contains("ago") || low.contains("hôm") || low.contains("ngày")
                || low.contains("tuần") || low.contains("tháng") || low.contains("năm")
                || low.contains("giờ") || low.contains("phút") || low.contains("day")
                || low.contains("week") || low.contains("month") || low.contains("year")
                || low.contains("hour") || low.contains("minute")) {
            return false;
        }
        if (low.contains("lượt xem") || low.contains("view") || low.contains("đang xem") || low.contains("watching")) {
            return true;
        }
        return low.matches("^[0-9][0-9.,\\s]*(n|tr|tỷ|ty|k|m|b)?$");
    }

    static String normalizeViewCountText(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        String low = s.toLowerCase(Locale.ROOT);
        if (low.contains("trước") || low.contains("ago")) return "";
        if (low.contains("đang xem") || low.contains("watching")) {
            s = s.replaceAll("(?i)\\s*(người\\s+)?đang\\s+xem.*$", "").replaceAll("(?i)\\s*watching.*$", "").trim();
            return s.isEmpty() ? "Live" : s;
        }
        s = s.replaceAll("(?i)\\s*lượt\\s+xem", "")
                .replaceAll("(?i)\\s*views?", "")
                .trim();
        if (s.isEmpty()) return "";
        // Convert Vietnamese magnitude suffixes (N = K, Tr = M, Tỷ = B) & decimal commas
        s = s.replaceAll("(?i)([0-9])\\s*tỷ$", "$1B")
                .replaceAll("(?i)([0-9])\\s*tr$", "$1M")
                .replaceAll("(?i)([0-9])\\s*n$", "$1K")
                .replaceAll("(?i)([0-9])\\s*([kmb])$", "$1$2");
        if (s.matches("^[0-9]+,[0-9]+[KMBkmb]$")) {
            s = s.replace(',', '.');
        }
        // Uppercase trailing k/m/b
        int len = s.length();
        if (len >= 2) {
            char last = s.charAt(len - 1);
            if (last == 'k' || last == 'm' || last == 'b') {
                s = s.substring(0, len - 1) + Character.toUpperCase(last);
            }
        }
        return s;
    }

    static String formatCompactViewCount(long count) {
        if (count < 0L) return "";
        if (count < 1000L) return String.valueOf(count);
        if (count < 10_000L) return String.format(Locale.US, "%,d", count);
        if (count < 1_000_000L) return formatScaledViewCount(count, 1000.0, "K");
        if (count < 1_000_000_000L) return formatScaledViewCount(count, 1_000_000.0, "M");
        return formatScaledViewCount(count, 1_000_000_000.0, "B");
    }

    private static String formatScaledViewCount(long count, double unit, String suffix) {
        double v = count / unit;
        if (v >= 100.0 || Math.abs(v - Math.round(v)) < 0.05) {
            return String.format(Locale.US, "%.0f%s", v, suffix);
        }
        return String.format(Locale.US, "%.1f%s", v, suffix);
    }

    private static List<String> collectMetadataParts(JSONObject row) {
        List<String> out = new ArrayList<>();
        if (row == null) return out;
        JSONArray parts = row.optJSONArray("metadataParts");
        if (parts == null) return out;
        for (int i = 0; i < parts.length(); i++) {
            JSONObject p = parts.optJSONObject(i);
            JSONObject txt = p != null ? p.optJSONObject("text") : null;
            String content = txt != null ? optStr(txt, "content", "").trim() : "";
            if (!content.isEmpty()) out.add(content);
        }
        return out;
    }

    private static String joinMetadataParts(JSONObject row) {
        List<String> parts = collectMetadataParts(row);
        StringBuilder sb = new StringBuilder();
        for (String content : parts) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(content);
        }
        return sb.toString();
    }

    private static String readTextField(JSONObject obj, String fallback) {
        if (obj == null) return fallback;
        String simple = optStr(obj, "simpleText", "");
        if (!simple.isEmpty()) return simple;
        JSONArray runs = obj.optJSONArray("runs");
        if (runs != null && runs.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < runs.length(); i++) {
                JSONObject r = runs.optJSONObject(i);
                if (r != null) {
                    sb.append(optStr(r, "text", ""));
                }
            }
            if (sb.length() > 0) return sb.toString();
        }
        return fallback;
    }

    private static String optStr(JSONObject obj, String key, String fallback) {
        if (obj == null || obj.isNull(key)) {
            return fallback;
        }
        String val = obj.optString(key, fallback);
        return (val == null || "null".equals(val)) ? fallback : val;
    }

    private static String shorten(String msg) {
        if (msg == null || msg.isEmpty()) return "Lỗi mạng";
        return msg.length() > 60 ? msg.substring(0, 60) + "..." : msg;
    }

    private void postSearchSuccess(SearchCallback cb, List<SearchItem> items) {
        mainHandler.post(() -> cb.onSuccess(items));
    }

    private void postSearchError(SearchCallback cb, String msg) {
        mainHandler.post(() -> cb.onError(msg));
    }

    private void postResolveSuccess(ResolveCallback cb, StreamResult res) {
        mainHandler.post(() -> cb.onSuccess(res));
    }

    private void postResolveError(ResolveCallback cb, String msg) {
        mainHandler.post(() -> cb.onError(msg));
    }

    public void shutdown() {
        executor.shutdownNow();
        feedExecutor.shutdownNow();
        feedPartExecutor.shutdownNow();
        resolveExecutor.shutdownNow();
        suggestExecutor.shutdownNow();
    }
}
