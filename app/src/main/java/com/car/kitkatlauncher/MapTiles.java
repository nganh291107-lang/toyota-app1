package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Các ô ảnh nền của bản đồ: giữ những ô mới dùng trong RAM, ô nào thiếu thì đọc từ bộ nhớ máy, tải về hoặc tự vẽ từ
 * tệp bản đồ offline. Ô được chỉnh màu (đêm, ngày dịu mắt) ngay khi nạp nên lúc vẽ chỉ việc dán ảnh.
 */
final class MapTiles {

    static final int SIZE = MapProjection.TILE_SIZE;

    private static final int MIN_IN_RAM = 24;
    private static final int MAX_IN_RAM = 96;
    /** Ô còn trong hàng chờ mà quá chừng này không ai cần nữa thì thôi, khỏi tải. */
    private static final long STALE_REQUEST_MS = 6_000L;
    private static final long DISK_MAX_AGE_MS = 30L * 24L * 60L * 60_000L;
    private static final long TRAFFIC_MAX_AGE_MS = 5L * 60_000L;

    private static final TileCache<Bitmap> IN_RAM = new TileCache<>(MAX_IN_RAM);

    static {
        IN_RAM.setLimit(48);
    }

    private static final Set<Long> LOADING = Collections.synchronizedSet(new HashSet<Long>());
    /** Lần cuối bản đồ cần một ô mà chưa có. */
    private static final Map<Long, Long> WANTED = new ConcurrentHashMap<>();
    /** Ô xin sau cùng được làm trước: xe đang chạy thì ô vừa hiện ra không phải chờ các ô đã trôi qua. */
    private static final ExecutorService LOADERS = CarThreads.newestFirstPool("map-tile", 4, CarThreads.CAN_WAIT);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile OkHttpClient client;
    private static volatile OfflineMapStore disk;
    private static volatile OfflineVectorTileProvider vector;
    private static volatile Context appContext;
    private static volatile Runnable changeListener;
    private static volatile boolean changePosted;
    private static final Runnable REPORT_CHANGE = new Runnable() {
        @Override
        public void run() {
            changePosted = false;
            Runnable listener = changeListener;
            if (listener != null) listener.run();
        }
    };

    private MapTiles() {
    }

    static void setClient(OkHttpClient shared) {
        client = NetHealthChecker.deriveFastClient(shared, 2200L, 3500L);
    }

    static OkHttpClient client() {
        return client;
    }

    static void setOfflineSources(Context context, OfflineMapStore store, OfflineVectorTileProvider provider) {
        if (context != null) appContext = context.getApplicationContext();
        disk = store;
        vector = provider;
        reportChange(); // giờ mới có chỗ lấy những ô còn thiếu
    }

    static OfflineVectorTileProvider vectorMap() {
        OfflineVectorTileProvider provider = vector;
        return provider != null && provider.isAvailable() ? provider : null;
    }

    static boolean mayUseNetwork() {
        return client != null && NetHealthChecker.shouldAttemptOnline(appContext);
    }

    /** Được gọi trên luồng giao diện sau khi có thêm ô mới; nhiều ô về cùng lúc chỉ gọi một lần. */
    static void setChangeListener(Runnable listener) {
        changeListener = listener;
    }

    static void reportChange() {
        if (changePosted) return;
        changePosted = true;
        MAIN.postDelayed(REPORT_CHANGE, 60L);
    }

    /**
     * Một bức nền cần chừng này ô: giữ trong RAM khoảng hai bức là đủ để xe chạy tiếp hay quay lại đều có sẵn, giữ thêm
     * chỉ tốn chỗ (mỗi ô 128 KB).
     */
    static void keepEnoughFor(int tilesPerScene) {
        int wanted = Math.max(MIN_IN_RAM, tilesPerScene * 2 + 6);
        if (wanted > IN_RAM.limit() || wanted < IN_RAM.limit() - 8) IN_RAM.setLimit(wanted);
    }

    static long bytesInRam() {
        return (long) IN_RAM.size() * SIZE * SIZE * 2L;
    }

    static void halve() {
        IN_RAM.trimTo(IN_RAM.limit() / 2);
    }

    static void clear() {
        IN_RAM.trimTo(0);
        LOADING.clear();
        WANTED.clear();
    }

    /** @return ô đang có trong RAM, hoặc null */
    static Bitmap find(int style, int zoom, int x, int y) {
        Bitmap tile = IN_RAM.get(TileCache.key(style, zoom, x, y));
        return tile != null && !tile.isRecycled() ? tile : null;
    }

    /** Ô này chưa có trong RAM: nạp nó rồi báo cho bản đồ. */
    static void request(final int style, final int zoom, final int x, final int y) {
        if (client == null && disk == null && vectorMap() == null) return;
        final long key = TileCache.key(style, zoom, x, y);
        WANTED.put(key, SystemClock.uptimeMillis());
        if (!LOADING.add(key)) return;
        LOADERS.execute(() -> {
            try {
                Long wantedAt = WANTED.remove(key);
                if (wantedAt == null || SystemClock.uptimeMillis() - wantedAt > STALE_REQUEST_MS) {
                    reportChange(); // nếu vẫn còn trên màn hình thì lần vẽ tới sẽ xin lại
                    return;
                }
                Bitmap tile = load(style, zoom, x, y);
                if (tile != null) {
                    IN_RAM.put(key, tile);
                    reportChange();
                }
            } catch (OutOfMemoryError lowMemory) {
                halve();
            } finally {
                LOADING.remove(key);
                WANTED.remove(key);
            }
        });
    }

    private static Bitmap load(int style, int zoom, int x, int y) {
        final String diskKey = TileSources.diskKey(style, zoom, x, y);
        final OfflineMapStore store = disk;
        long maxAgeMs = TileSources.isTraffic(style) ? TRAFFIC_MAX_AGE_MS : DISK_MAX_AGE_MS;
        if (store != null && store.isDiskTileFresh(diskKey, maxAgeMs)) {
            Bitmap saved = store.loadDiskTileBitmap(diskKey);
            if (saved != null) return tint(saved, style);
        }
        if (mayUseNetwork()) {
            Bitmap fresh = download(style, zoom, x, y, store, diskKey);
            if (fresh != null) return tint(fresh, style);
        }
        OfflineVectorTileProvider provider = vectorMap();
        if (provider != null) {
            Bitmap drawn = provider.renderTile(zoom, x, y, TileSources.isWithoutLabels(style), TileSources.isNight(style));
            if (drawn != null) return drawn;
        }
        Bitmap old = store != null ? store.loadDiskTileBitmap(diskKey) : null;
        return old != null ? tint(old, style) : null;
    }

    private static Bitmap download(int style, int zoom, int x, int y, OfflineMapStore store, String diskKey) {
        for (String pattern : TileSources.urlPatterns(style, vectorMap() != null)) {
            if (!mayUseNetwork()) return null;
            Request request = new Request.Builder()
                    .url(String.format(Locale.US, pattern, x, y, zoom))
                    .header("User-Agent", "CarKitKatLauncher/1.50 (AndroidCarNav)")
                    .build();
            try (Response response = client.newCall(request).execute()) {
                ResponseBody body = response.body();
                if (!response.isSuccessful() || body == null) continue;
                byte[] raw = body.bytes();
                if (raw.length < 64) continue;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                Bitmap decoded = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
                if (decoded == null) continue;
                NetHealthChecker.markOnlineSuccess();
                if (store != null) store.saveDiskTileBytes(diskKey, raw);
                return decoded;
            } catch (Exception e) {
                if (NetHealthChecker.isLikelyConnectivityFailure(e)) {
                    NetHealthChecker.markOnlineFailure(e);
                    return null;
                }
            }
        }
        return null;
    }

    private static final class Tints {
        /** Bản đồ thường thành bản đồ đêm. */
        static final ColorMatrixColorFilter NIGHT_LOOK = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                -0.445f, -0.475f,  0.088f, 0f, 214f,
                -0.365f, -0.405f, -0.095f, 0f, 224f,
                -0.285f, -0.680f,  0.045f, 0f, 256f,
                 0f,      0f,      0f,     1f,   0f
        }));
        /** Dịu bớt chỗ quá sáng của bản đồ ngày để màn hình xe không bị chói. */
        static final ColorMatrixColorFilter SOFT_DAY = new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                0.88f, 0f,    0f,    0f, -24f,
                0f,    0.88f, 0f,    0f, -22f,
                0f,    0f,    0.88f, 0f, -18f,
                0f,    0f,    0f,    1f,   0f
        }));
    }

    private static Bitmap tint(Bitmap src, int style) {
        if (TileSources.isSatellite(style)) return src;
        try {
            Bitmap.Config config = src.getConfig() != null ? src.getConfig() : Bitmap.Config.RGB_565;
            Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), config);
            Paint paint = new Paint();
            paint.setColorFilter(TileSources.isNight(style) ? Tints.NIGHT_LOOK : Tints.SOFT_DAY);
            new Canvas(out).drawBitmap(src, 0f, 0f, paint);
            src.recycle();
            return out;
        } catch (OutOfMemoryError lowMemory) {
            return src;
        }
    }
}
