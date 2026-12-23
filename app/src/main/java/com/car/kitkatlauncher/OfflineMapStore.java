package com.car.kitkatlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Manages offline map storage, resumable region pack downloads (.map vector maps + .rd5 BRouter routing),
 * and persistent LRU disk caching for slippy map tiles (API 16+).
 */
public final class OfflineMapStore {

    public static final String VECTOR_MAP_URL =
            "https://download.mapsforge.org/maps/v5/asia/vietnam.map";
    public static final String VECTOR_MAP_FILENAME = "vietnam.map";
    public static final String BROUTER_SEG_BASE_URL =
            "https://brouter.de/brouter/segments4/";

    public static final String REGION_NORTH = "north";
    public static final String REGION_CENTRAL = "central";
    public static final String REGION_SOUTH = "south";
    public static final String REGION_FULL_VN = "full_vn";

    private static final String PREFS_NAME = "car_offline_maps_prefs";
    private static final String KEY_CUSTOM_ROOT = "offline_root_path";
    private static final long MAX_DISK_TILE_BYTES = 140L * 1024L * 1024L;
    private static final long TRIM_DISK_TILE_BYTES = 110L * 1024L * 1024L;

    public static final class RegionPack {
        public final String id;
        public final String title;
        public final String description;
        public final boolean includeVectorMap;
        public final String[] rd5Files;

        public RegionPack(String id, String title, String description, boolean includeVectorMap, String[] rd5Files) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.includeVectorMap = includeVectorMap;
            this.rd5Files = rd5Files != null ? rd5Files : new String[0];
        }
    }

    public static final class StorageOption {
        public final String label;
        public final File rootDir;
        public final long freeMb;

        public StorageOption(String label, File rootDir, long freeMb) {
            this.label = label;
            this.rootDir = rootDir;
            this.freeMb = freeMb;
        }
    }

    public interface DownloadProgressListener {
        void onProgress(String phaseLabel, int overallPercent, long downloadedBytes, long totalBytes);
        void onCompleted(boolean success, String message);
    }

    private final Context appContext;
    private final OkHttpClient sharedClient;
    private volatile File activeRootDir;
    private volatile long lastTrimAtMs = 0L;

    public OfflineMapStore(Context context, OkHttpClient sharedClient) {
        this.appContext = context.getApplicationContext();
        this.sharedClient = sharedClient;
        // Defer USB/SD storage probing off UI thread to prevent boot hang on slow head units
    }

    /** Chỉ dựng client khi thật sự tải bản đồ: dựng TLS mất hơn một giây trên đầu xe, không làm trong constructor. */
    private OkHttpClient http() {
        return sharedClient != null ? sharedClient : TlsHelper.createOkHttpClient(appContext);
    }

    public void initStorageAsync() {
        if (activeRootDir != null) return;
        CarThreads.start("offline-map-storage-init", CarThreads.CAN_WAIT, () -> {
            try {
                resolveOrInitRootDir();
            } catch (Throwable ignored) {
            }
        });
    }

    public static List<RegionPack> getAvailablePacks() {
        List<RegionPack> packs = new ArrayList<>();
        packs.add(new RegionPack(
                REGION_NORTH,
                "Miền Bắc + Bản đồ Việt Nam",
                "Hà Nội, Hải Phòng, Quảng Ninh, Thanh Hóa, Tây Bắc (~72 MB định tuyến + ~278 MB nền đường nếu chưa tải)",
                true,
                new String[]{"E105_N20.rd5", "E100_N20.rd5"}));
        packs.add(new RegionPack(
                REGION_CENTRAL,
                "Miền Trung + Bản đồ Việt Nam",
                "Vinh, Huế, Đà Nẵng, Quy Nhơn, Tây Nguyên Bắc (~55 MB định tuyến + nền đường VN)",
                true,
                new String[]{"E105_N15.rd5", "E100_N15.rd5"}));
        packs.add(new RegionPack(
                REGION_SOUTH,
                "Miền Nam & Miền Tây + Bản đồ VN",
                "TP.HCM, Đà Lạt, Nha Trang, Vũng Tàu, Cần Thơ, Phú Quốc (~69 MB định tuyến + nền đường VN)",
                true,
                new String[]{"E105_N10.rd5", "E100_N10.rd5"}));
        packs.add(new RegionPack(
                REGION_FULL_VN,
                "Trọn bộ Toàn Việt Nam (63 tỉnh thành)",
                "Xem đường chi tiết, tìm địa điểm & tự tính/đổi hướng 100% không cần mạng (~473 MB)",
                true,
                new String[]{"E105_N20.rd5", "E100_N20.rd5", "E105_N15.rd5", "E100_N15.rd5", "E105_N10.rd5", "E100_N10.rd5"}));
        return packs;
    }

    public static RegionPack findPackById(String id) {
        for (RegionPack p : getAvailablePacks()) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    public synchronized File resolveOrInitRootDir() {
        SharedPreferences prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_CUSTOM_ROOT, "");
        if (saved != null && !saved.trim().isEmpty()) {
            File f = new File(saved.trim());
            if (ensureWritableDir(f)) {
                activeRootDir = f;
                return f;
            }
        }
        for (StorageOption opt : listWritableStorageOptions()) {
            if (ensureWritableDir(opt.rootDir)) {
                activeRootDir = opt.rootDir;
                return activeRootDir;
            }
        }
        File fallback = new File(appContext.getFilesDir(), "offline_maps");
        fallback.mkdirs();
        activeRootDir = fallback;
        return fallback;
    }

    public synchronized boolean setRootDir(File dir) {
        if (dir == null || !ensureWritableDir(dir)) return false;
        activeRootDir = dir;
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CUSTOM_ROOT, dir.getAbsolutePath())
                .apply();
        return true;
    }

    public List<StorageOption> listWritableStorageOptions() {
        Map<String, StorageOption> map = new LinkedHashMap<>();
        try {
            File extFiles = appContext.getExternalFilesDir("offline_maps");
            if (extFiles != null && ensureWritableDir(extFiles)) {
                map.put(extFiles.getAbsolutePath(),
                        new StorageOption("Bộ nhớ ứng dụng (Ổn định nhất)", extFiles, getAvailableMb(extFiles)));
            }
        } catch (Throwable ignored) {
        }
        try {
            File extPub = Environment.getExternalStorageDirectory();
            if (extPub != null && extPub.exists()) {
                File pubDir = new File(extPub, "CarKitKatMaps");
                if (ensureWritableDir(pubDir)) {
                    map.put(pubDir.getAbsolutePath(),
                            new StorageOption("Bộ nhớ chung (/CarKitKatMaps — dễ chép USB)", pubDir, getAvailableMb(pubDir)));
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            File[] mediaDirs = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                mediaDirs = appContext.getExternalFilesDirs("offline_maps");
            }
            if (mediaDirs != null) {
                int idx = 1;
                for (File md : mediaDirs) {
                    if (md == null) continue;
                    String path = md.getAbsolutePath();
                    if (!map.containsKey(path) && ensureWritableDir(md)) {
                        map.put(path, new StorageOption("Thẻ nhớ / USB #" + idx++, md, getAvailableMb(md)));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            int usbIdx = 1;
            for (File usbMount : UsbStorageHelper.collectExternalMountRoots()) {
                File usbMapsDir = new File(usbMount, "CarKitKatMaps");
                String usbPath = usbMapsDir.getAbsolutePath();
                if (!map.containsKey(usbPath) && ensureWritableDir(usbMapsDir)) {
                    map.put(usbPath, new StorageOption(
                            "USB rời (" + usbMount.getName() + ") /CarKitKatMaps #" + usbIdx++,
                            usbMapsDir,
                            getAvailableMb(usbMapsDir)));
                }
            }
        } catch (Throwable ignored) {
        }
        if (map.isEmpty()) {
            File internal = new File(appContext.getFilesDir(), "offline_maps");
            internal.mkdirs();
            map.put(internal.getAbsolutePath(),
                    new StorageOption("Bộ nhớ trong ứng dụng", internal, getAvailableMb(internal)));
        }
        return new ArrayList<>(map.values());
    }

    public File getRootDir() {
        return activeRootDir != null ? activeRootDir : resolveOrInitRootDir();
    }

    public File getSegmentsDir() {
        File dir = new File(getRootDir(), "segments4");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public File getTileDiskCacheDir() {
        File cacheBase = appContext.getExternalCacheDir();
        if (cacheBase == null) cacheBase = appContext.getCacheDir();
        File dir = new File(cacheBase, "map_tiles_v1");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    /**
     * Searches active root AND shared USB/SD CarKitKatMaps directories for any installed .map file.
     */
    public File findVectorMapFile() {
        List<File> candidates = collectSearchDirs();
        File best = null;
        for (File dir : candidates) {
            if (dir == null || !dir.isDirectory()) continue;
            File pref = new File(dir, VECTOR_MAP_FILENAME);
            if (pref.isFile() && pref.length() > 1024L * 1024L) {
                return pref;
            }
            File[] files = dir.listFiles();
            if (files == null) continue;
            for (File f : files) {
                if (f != null && f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".map")
                        && f.length() > 512L * 1024L) {
                    if (best == null || f.length() > best.length()) {
                        best = f;
                    }
                }
            }
        }
        return best;
    }

    /**
     * Resolves directory holding .rd5 routing segments across active root and external CarKitKatMaps.
     */
    public File findActiveSegmentsDir() {
        File primary = getSegmentsDir();
        if (countRd5Files(primary) > 0) return primary;
        for (File dir : collectSearchDirs()) {
            if (dir == null) continue;
            File sub = new File(dir, "segments4");
            if (countRd5Files(sub) > 0) return sub;
            if (countRd5Files(dir) > 0) return dir;
        }
        return primary;
    }

    public int countInstalledRd5Files() {
        return countRd5Files(findActiveSegmentsDir());
    }

    public boolean hasVectorMap() {
        return findVectorMapFile() != null;
    }

    public boolean hasRoutingSegments() {
        return countInstalledRd5Files() > 0;
    }

    public boolean isFullyReadyOffline() {
        return hasVectorMap() && hasRoutingSegments();
    }

    public String getRegionCoverageSummary() {
        File segDir = findActiveSegmentsDir();
        List<String> regions = new ArrayList<>();
        if (hasSeg(segDir, "E105_N20.rd5") || hasSeg(segDir, "E100_N20.rd5")) regions.add("Bắc");
        if (hasSeg(segDir, "E105_N15.rd5") || hasSeg(segDir, "E100_N15.rd5")) regions.add("Trung");
        if (hasSeg(segDir, "E105_N10.rd5") || hasSeg(segDir, "E100_N10.rd5")) regions.add("Nam");
        File mapFile = findVectorMapFile();
        StringBuilder sb = new StringBuilder();
        if (mapFile != null) {
            sb.append("Nền đường: ").append(mapFile.getName())
                    .append(" (").append(mapFile.length() / (1024L * 1024L)).append(" MB)");
        } else {
            sb.append("Nền đường: Chưa tải file .map");
        }
        sb.append("\nĐịnh tuyến rẽ offline: ");
        if (regions.isEmpty()) {
            sb.append("Chưa tải dữ liệu .rd5");
        } else {
            sb.append("Miền ").append(android.text.TextUtils.join(" + ", regions))
                    .append(" (").append(countRd5Files(segDir)).append(" gói)");
        }
        return sb.toString();
    }

    public Bitmap loadDiskTileBitmap(String key) {
        if (key == null || key.isEmpty()) return null;
        File f = tileKeyToFile(key);
        if (!f.isFile() || f.length() < 64L) return null;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Ô bản đồ này đã tải về và chưa quá cũ, dùng luôn không cần hỏi mạng. */
    public boolean isDiskTileFresh(String key, long maxAgeMs) {
        if (key == null || key.isEmpty()) return false;
        File f = tileKeyToFile(key);
        return f.length() >= 64L && System.currentTimeMillis() - f.lastModified() < maxAgeMs;
    }

    public void saveDiskTileBytes(String key, byte[] bytes) {
        if (key == null || bytes == null || bytes.length < 64) return;
        File f = tileKeyToFile(key);
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(f.getAbsolutePath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(bytes);
            fos.flush();
        } catch (Throwable ignored) {
            tmp.delete();
            return;
        }
        if (f.exists()) f.delete();
        tmp.renameTo(f);
        maybeTrimDiskTileCache();
    }

    public long getDiskTileCacheSizeMb() {
        File dir = getTileDiskCacheDir();
        long total = sumDirBytes(dir);
        return Math.max(0L, total / (1024L * 1024L));
    }

    public void clearDiskTileCache() {
        deleteRecursive(getTileDiskCacheDir());
    }

    /**
     * Downloads a RegionPack synchronously (call on background thread). Supports resume via HTTP Range.
     */
    public void downloadPackBlocking(RegionPack pack, AtomicBoolean cancelFlag, DownloadProgressListener listener) {
        if (pack == null) {
            if (listener != null) listener.onCompleted(false, "Gói bản đồ không hợp lệ");
            return;
        }
        List<String[]> items = new ArrayList<>();
        if (pack.includeVectorMap && findVectorMapFile() == null) {
            File targetMap = new File(getRootDir(), VECTOR_MAP_FILENAME);
            items.add(new String[]{"Bản đồ nền Việt Nam (.map)", VECTOR_MAP_URL, targetMap.getAbsolutePath()});
        }
        File segDir = getSegmentsDir();
        for (String rd5 : pack.rd5Files) {
            File dst = new File(segDir, rd5);
            if (!dst.isFile() || dst.length() < 1024L * 1024L) {
                items.add(new String[]{"Định tuyến " + rd5, BROUTER_SEG_BASE_URL + rd5, dst.getAbsolutePath()});
            }
        }
        if (items.isEmpty()) {
            if (listener != null) listener.onCompleted(true, "Gói bản đồ này đã có đầy đủ trên xe!");
            return;
        }

        int totalSteps = items.size();
        for (int i = 0; i < totalSteps; i++) {
            if (cancelFlag != null && cancelFlag.get()) {
                if (listener != null) listener.onCompleted(false, "Đã tạm dừng tải (dữ liệu đã lưu lại để tải tiếp sau)");
                return;
            }
            String label = items.get(i)[0];
            String url = items.get(i)[1];
            File target = new File(items.get(i)[2]);
            final int stepIdx = i;
            try {
                downloadFileResumable(url, target, cancelFlag, (done, total) -> {
                    if (listener != null) {
                        int filePct = total > 0L ? (int) Math.min(100L, (done * 100L) / total) : 0;
                        int overall = ((stepIdx * 100) + filePct) / totalSteps;
                        String fullLabel = "(" + (stepIdx + 1) + "/" + totalSteps + ") " + label;
                        listener.onProgress(fullLabel, overall, done, total);
                    }
                });
            } catch (Exception e) {
                String msg = (cancelFlag != null && cancelFlag.get())
                        ? "Đã tạm dừng tải (có thể bấm tải tiếp sau)"
                        : ("Lỗi tải " + label + ": " + (e.getMessage() != null ? e.getMessage() : "mất kết nối"));
                if (listener != null) listener.onCompleted(false, msg);
                return;
            }
        }
        if (listener != null) {
            listener.onCompleted(true, "Tải xong gói " + pack.title + "!");
        }
    }

    /**
     * Quick pre-caches raster slippy tiles around a center point (zoom 11..15) into disk cache.
     */
    public void cacheAreaRasterTilesBlocking(
            double centerLat,
            double centerLon,
            AtomicBoolean cancelFlag,
            DownloadProgressListener listener) {
        List<int[]> jobs = new ArrayList<>();
        // ~12km radius at zoom 12..15 (compact ~250-350 tiles)
        int[] zooms = new int[]{11, 12, 13, 14, 15};
        int[] radii = new int[]{1, 2, 3, 4, 5};
        for (int zi = 0; zi < zooms.length; zi++) {
            int z = zooms[zi];
            int rad = radii[zi];
            int cx = lonToTileX(centerLon, z);
            int cy = latToTileY(centerLat, z);
            int maxIdx = (1 << z) - 1;
            for (int dx = -rad; dx <= rad; dx++) {
                for (int dy = -rad; dy <= rad; dy++) {
                    int tx = ((cx + dx) & maxIdx);
                    int ty = Math.max(0, Math.min(maxIdx, cy + dy));
                    jobs.add(new int[]{z, tx, ty});
                }
            }
        }
        int total = jobs.size();
        int ok = 0;
        for (int i = 0; i < total; i++) {
            if (cancelFlag != null && cancelFlag.get()) {
                if (listener != null) listener.onCompleted(false, "Đã dừng tải vùng quanh xe");
                return;
            }
            int z = jobs.get(i)[0];
            int tx = jobs.get(i)[1];
            int ty = jobs.get(i)[2];
            String key = "t/" + z + "/" + tx + "/" + ty;
            if (tileKeyToFile(key).isFile()) {
                ok++;
            } else if (downloadTileToDisk(z, tx, ty, key)) {
                ok++;
            }
            if (listener != null && (i % 5 == 0 || i == total - 1)) {
                int pct = ((i + 1) * 100) / total;
                listener.onProgress("Đang lưu ảnh bản đồ quanh xe (" + (i + 1) + "/" + total + ")", pct, ok, total);
            }
        }
        if (listener != null) {
            listener.onCompleted(ok > 0, "Đã lưu ngoại tuyến " + ok + " mảnh bản đồ quanh vị trí xe!");
        }
    }

    private boolean downloadTileToDisk(int z, int tx, int ty, String key) {
        String[] urls = new String[]{
                String.format(Locale.US, "https://mt1.google.com/vt/lyrs=m&x=%d&y=%d&z=%d&hl=vi", tx, ty, z),
                String.format(Locale.US, "https://tile.openstreetmap.org/%d/%d/%d.png", z, tx, ty)
        };
        for (String url : urls) {
            Request req = new Request.Builder()
                    .url(url)
                    .header("User-Agent", "CarKitKatLauncher/1.50 (AndroidCarNav)")
                    .build();
            try (Response resp = http().newCall(req).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) continue;
                byte[] bytes = resp.body().bytes();
                if (bytes.length > 64) {
                    saveDiskTileBytes(key, bytes);
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    private interface ByteProgress {
        void onBytes(long done, long total);
    }

    private void downloadFileResumable(
            String url, File finalFile, AtomicBoolean cancelFlag, ByteProgress progress) throws Exception {
        File parent = finalFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File partFile = new File(finalFile.getAbsolutePath() + ".part");
        long existing = partFile.isFile() ? partFile.length() : 0L;

        Request.Builder rb = new Request.Builder()
                .url(url)
                .header("User-Agent", "CarKitKatLauncher/1.50 (AndroidCarNav)");
        if (existing > 0L) {
            rb.header("Range", "bytes=" + existing + "-");
        }

        try (Response resp = http().newCall(rb.build()).execute()) {
            int code = resp.code();
            if (code == 416 && existing > 0L) {
                partFile.delete();
                existing = 0L;
                rb = new Request.Builder().url(url).header("User-Agent", "CarKitKatLauncher/1.50");
                try (Response resp2 = http().newCall(rb.build()).execute()) {
                    streamBodyToFile(resp2, partFile, finalFile, 0L, cancelFlag, progress);
                    return;
                }
            }
            if (!resp.isSuccessful()) {
                throw new Exception("HTTP " + code);
            }
            boolean append = (code == 206 && existing > 0L);
            streamBodyToFile(resp, partFile, finalFile, append ? existing : 0L, cancelFlag, progress);
        }
    }

    private static void streamBodyToFile(
            Response resp,
            File partFile,
            File finalFile,
            long existingOffset,
            AtomicBoolean cancelFlag,
            ByteProgress progress) throws Exception {
        ResponseBody body = resp.body();
        if (body == null) throw new Exception("Phản hồi rỗng");
        long contentLen = body.contentLength();
        long total = contentLen > 0L ? (existingOffset + contentLen) : -1L;
        long written = existingOffset;

        byte[] buf = new byte[32768];
        long lastNotify = 0L;
        try (InputStream is = body.byteStream();
             FileOutputStream fos = new FileOutputStream(partFile, existingOffset > 0L)) {
            int n;
            while ((n = is.read(buf)) != -1) {
                if (cancelFlag != null && cancelFlag.get()) {
                    fos.flush();
                    throw new Exception("Đã hủy");
                }
                fos.write(buf, 0, n);
                written += n;
                long now = System.currentTimeMillis();
                if (progress != null && (now - lastNotify >= 220L || written == total)) {
                    lastNotify = now;
                    progress.onBytes(written, total);
                }
            }
            fos.flush();
        }
        if (finalFile.exists()) finalFile.delete();
        if (!partFile.renameTo(finalFile)) {
            throw new Exception("Không lưu được file vào bộ nhớ");
        }
    }

    private List<File> collectSearchDirs() {
        List<File> dirs = new ArrayList<>();
        addUniqueDir(dirs, getRootDir());
        try {
            File extFiles = appContext.getExternalFilesDir("offline_maps");
            addUniqueDir(dirs, extFiles);
            File ext = Environment.getExternalStorageDirectory();
            if (ext != null) addUniqueDir(dirs, new File(ext, "CarKitKatMaps"));
            for (File mount : UsbStorageHelper.collectExternalMountRoots()) {
                addUniqueDir(dirs, new File(mount, "CarKitKatMaps"));
                addUniqueDir(dirs, new File(mount, "offline_maps"));
                addUniqueDir(dirs, mount);
            }
        } catch (Throwable ignored) {
        }
        return dirs;
    }

    private static void addUniqueDir(List<File> dirs, File dir) {
        if (dir == null || !dir.isDirectory()) return;
        String path = dir.getAbsolutePath();
        for (File existing : dirs) {
            if (existing != null && path.equals(existing.getAbsolutePath())) return;
        }
        dirs.add(dir);
    }

    private static boolean hasSeg(File segDir, String name) {
        if (segDir == null || !segDir.isDirectory()) return false;
        File f = new File(segDir, name);
        return f.isFile() && f.length() > 1024L * 1024L;
    }

    private static int countRd5Files(File dir) {
        if (dir == null || !dir.isDirectory()) return 0;
        File[] list = dir.listFiles();
        if (list == null) return 0;
        int c = 0;
        for (File f : list) {
            if (f != null && f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".rd5")
                    && f.length() > 1024L * 1024L) {
                c++;
            }
        }
        return c;
    }

    private File tileKeyToFile(String key) {
        String safe = key.replace('/', '_').replaceAll("[^a-zA-Z0-9._-]", "_");
        return new File(getTileDiskCacheDir(), safe + ".tile");
    }

    private void maybeTrimDiskTileCache() {
        long now = System.currentTimeMillis();
        if (now - lastTrimAtMs < 10L * 60_000L) return; // phải đọc cả nghìn tệp, đừng làm mỗi phút
        lastTrimAtMs = now;
        try {
            File dir = getTileDiskCacheDir();
            File[] files = dir.listFiles();
            if (files == null) return;
            long total = 0L;
            for (File f : files) total += f.length();
            if (total <= MAX_DISK_TILE_BYTES) return;
            Arrays.sort(files, new Comparator<File>() {
                @Override
                public int compare(File a, File b) {
                    return Long.compare(a.lastModified(), b.lastModified());
                }
            });
            for (File f : files) {
                if (total <= TRIM_DISK_TILE_BYTES) break;
                long len = f.length();
                if (f.delete()) total -= len;
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean ensureWritableDir(File dir) {
        if (dir == null) return false;
        try {
            if (!dir.exists() && !dir.mkdirs()) return false;
            File probe = new File(dir, ".ckl_write_test");
            try (FileOutputStream fos = new FileOutputStream(probe)) {
                fos.write(1);
            }
            probe.delete();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    public static long getAvailableMb(File dir) {
        if (dir == null) return 0L;
        try {
            StatFs sf = new StatFs(dir.getAbsolutePath());
            long bytes;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                bytes = sf.getAvailableBytes();
            } else {
                bytes = (long) sf.getAvailableBlocks() * (long) sf.getBlockSize();
            }
            return bytes / (1024L * 1024L);
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static long sumDirBytes(File dir) {
        if (dir == null || !dir.isDirectory()) return 0L;
        File[] list = dir.listFiles();
        if (list == null) return 0L;
        long total = 0L;
        for (File f : list) {
            total += f.isDirectory() ? sumDirBytes(f) : f.length();
        }
        return total;
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) {
                for (File c : list) deleteRecursive(c);
            }
        }
        f.delete();
    }

    public static byte[] readAllBytes(File file) {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) != -1) baos.write(buf, 0, n);
            return baos.toByteArray();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int lonToTileX(double lon, int z) {
        return (int) Math.floor((lon + 180.0) / 360.0 * (1 << z));
    }

    private static int latToTileY(double lat, int z) {
        double rad = Math.toRadians(lat);
        return (int) Math.floor((1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI) / 2.0 * (1 << z));
    }
}
