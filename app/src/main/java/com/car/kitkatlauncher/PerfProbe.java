package com.car.kitkatlauncher;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Printer;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Đo máy trong vài giây rồi viết ra một bảng ngắn: luồng nào tốn CPU, giao diện bận vì việc gì, bản đồ vẽ mấy hình mỗi
 * giây, dùng bao nhiêu RAM. Đầu xe không cắm được công cụ của Android Studio, nên đây là cách duy nhất để sửa đúng chỗ
 * chậm thay vì đoán: chụp ảnh bảng này là đủ.
 */
final class PerfProbe {

    static final int SECONDS = 10;
    private static final long SAMPLE_EVERY_MS = 25L;
    /** Nhân Linux của Android đếm thời gian CPU của mỗi luồng theo nấc 10 ms. */
    private static final long TICK_MS = 10L;

    /** Đếm khung hình của một phần giao diện. Chỉ là vài phép cộng nên để luôn trong bản phát hành. */
    static final class FrameClock {
        private int frames;
        private long busyUs;
        private long worstUs;

        synchronized void add(long costUs) {
            frames++;
            busyUs += costUs;
            if (costUs > worstUs) worstUs = costUs;
        }

        /** @return câu tóm tắt từ lần gọi trước, rồi đếm lại từ đầu */
        synchronized String drain(long elapsedMs) {
            String text = frames == 0 ? "không vẽ"
                    : String.format(Locale.US, "%.1f hình/giây, %.1f ms/hình, lâu nhất %d ms",
                    frames * 1000.0 / Math.max(1L, elapsedMs), busyUs / 1000.0 / frames, worstUs / 1000L);
            frames = 0;
            busyUs = 0L;
            worstUs = 0L;
            return text;
        }
    }

    /** Một khung hình gồm nhiều phần nối tiếp nhau; đo xem phần nào lâu nhất. Chỉ một luồng được ghi. */
    static final class PartsClock {
        private final String[] names;
        private final long[] totalNs;
        private int frames;
        private long lastNs;

        PartsClock(String... names) {
            this.names = names;
            totalNs = new long[names.length];
        }

        synchronized void start() {
            frames++;
            lastNs = System.nanoTime();
        }

        /** Phần này vừa xong. */
        synchronized void done(int part) {
            long now = System.nanoTime();
            totalNs[part] += now - lastNs;
            lastNs = now;
        }

        synchronized String drain() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < names.length; i++) {
                if (frames > 0) {
                    sb.append(sb.length() == 0 ? "" : " • ").append(names[i])
                            .append(String.format(Locale.US, " %.1f", totalNs[i] / 1e6 / frames));
                }
                totalNs[i] = 0L;
            }
            frames = 0;
            return sb.toString();
        }
    }

    /** Đếm số lần xảy ra của từng lý do. */
    static final class ReasonClock {
        private final String[] names;
        private final int[] counts;

        ReasonClock(String[] names) {
            this.names = names;
            counts = new int[names.length];
        }

        synchronized void add(int reason) {
            counts[reason]++;
        }

        synchronized String drain() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < names.length; i++) {
                if (counts[i] > 0) sb.append(sb.length() == 0 ? "" : " • ").append(names[i]).append(' ').append(counts[i]);
                counts[i] = 0;
            }
            return sb.toString();
        }
    }

    static final int MAP_SETUP = 0;
    static final int MAP_TILES = 1;
    static final int MAP_ROUTES = 2;
    static final int MAP_TAGS = 3;
    static final int MAP_CAMERAS = 4;
    static final int MAP_NAMES = 5;
    /** Các phần của một lần vẽ bức nền bản đồ. */
    static final PartsClock MAP_PARTS = new PartsClock(
            "chuẩn bị", "ảnh nền", "tuyến đường", "thẻ đường", "camera", "tên đường");
    static final FrameClock MAP_GROUNDS = new FrameClock();
    /** Vì sao phải vẽ lại bức nền, xem {@link GroundPlanner}. */
    static final ReasonClock MAP_REASONS = new ReasonClock(GroundPlanner.REASONS);

    /** Khung hình bản đồ trên luồng giao diện, chỉ dán ảnh. */
    static final FrameClock MAP_FRAMES = new FrameClock();
    static final FrameClock DISC_FRAMES = new FrameClock();

    interface Listener {
        /** Gọi trên luồng giao diện. */
        void onMeasured(String report);
    }

    static final class ThreadUse {
        final String name;
        final long ticks;

        ThreadUse(String name, long ticks) {
            this.name = name;
            this.ticks = ticks;
        }
    }

    private static volatile boolean running;

    private PerfProbe() {
    }

    /** Đo trong lúc người lái cứ dùng app như bình thường. */
    static void measure(Context context, final Listener listener) {
        if (running) return;
        running = true;
        final Context app = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        CarThreads.start("perf-probe", CarThreads.WAITED_FOR, () -> {
            String report;
            try {
                report = measureBlocking(app, main);
            } catch (Throwable broken) {
                report = "Đo không được: " + broken;
            }
            final String text = report;
            running = false;
            main.post(() -> listener.onMeasured(text));
        });
    }

    private static String measureBlocking(Context app, Handler main) {
        final MainWork work = new MainWork();
        main.post(() -> Looper.getMainLooper().setMessageLogging(work));
        StackTally mainSpots = new StackTally(Looper.getMainLooper().getThread());
        Thread mapThread = findThread("map-render");
        StackTally mapSpots = mapThread != null ? new StackTally(mapThread) : null;
        MAP_FRAMES.drain(1L);
        MAP_GROUNDS.drain(1L);
        MAP_PARTS.drain();
        MAP_REASONS.drain();
        DISC_FRAMES.drain(1L);
        countAllocations(true);
        long[] gcBefore = readGc();
        Map<Integer, ThreadUse> before = readThreads(new File("/proc/self/task"));
        long startMs = SystemClock.elapsedRealtime();
        long endMs = startMs + SECONDS * 1000L;
        while (SystemClock.elapsedRealtime() < endMs) {
            SystemClock.sleep(SAMPLE_EVERY_MS);
            mainSpots.sample();
            if (mapSpots != null) mapSpots.sample();
        }
        long elapsedMs = SystemClock.elapsedRealtime() - startMs;
        Map<Integer, ThreadUse> after = readThreads(new File("/proc/self/task"));
        long[] gcAfter = readGc();
        countAllocations(false);
        main.post(() -> Looper.getMainLooper().setMessageLogging(null));

        StringBuilder out = new StringBuilder();
        out.append("ĐO ").append(elapsedMs / 1000L).append(" GIÂY (100% = 1 nhân, máy có ")
                .append(Runtime.getRuntime().availableProcessors()).append(" nhân)\n");
        out.append(describeThreads(before, after, elapsedMs, 9)).append('\n');
        out.append("Bản đồ: ").append(MAP_FRAMES.drain(elapsedMs)).append('\n');
        out.append("Vẽ nền bản đồ: ").append(MAP_GROUNDS.drain(elapsedMs)).append('\n');
        String parts = MAP_PARTS.drain();
        String reasons = MAP_REASONS.drain();
        if (!reasons.isEmpty()) out.append("    vì: ").append(reasons).append('\n');
        if (!parts.isEmpty()) out.append("    (ms mỗi lần) ").append(parts).append('\n');
        out.append("Đĩa nhạc: ").append(DISC_FRAMES.drain(elapsedMs)).append('\n');
        out.append(work.describe(elapsedMs, 5)).append('\n');
        out.append(describeMemory(app)).append('\n');
        out.append(describeGc(gcBefore, gcAfter, elapsedMs)).append('\n');
        out.append("Giao diện hay ở: ").append(mainSpots.describe(5));
        if (mapSpots != null) out.append("\nVẽ bản đồ hay ở: ").append(mapSpots.describe(6));
        return out.toString();
    }

    // --- CPU của từng luồng ------------------------------------------------------------------------------------

    static Map<Integer, ThreadUse> readThreads(File taskDir) {
        Map<Integer, ThreadUse> out = new HashMap<>();
        String[] ids = taskDir.list();
        if (ids == null) return out;
        for (String id : ids) {
            try {
                ThreadUse use = parseStat(readLine(new File(new File(taskDir, id), "stat")));
                if (use != null) out.put(Integer.parseInt(id), use);
            } catch (IOException | NumberFormatException threadJustEnded) {
                // Luồng vừa kết thúc trong lúc đọc.
            }
        }
        return out;
    }

    /** Dòng "stat" của một luồng. Tên nằm trong ngoặc và có thể chứa cả dấu cách lẫn dấu ngoặc. */
    static ThreadUse parseStat(String line) {
        if (line == null) return null;
        int open = line.indexOf('(');
        int close = line.lastIndexOf(')');
        if (open < 0 || close < open) return null;
        String[] rest = line.substring(close + 1).trim().split(" +");
        if (rest.length < 13) return null;
        return new ThreadUse(line.substring(open + 1, close), Long.parseLong(rest[11]) + Long.parseLong(rest[12]));
    }

    static String describeThreads(
            Map<Integer, ThreadUse> before, Map<Integer, ThreadUse> after, long elapsedMs, int shown) {
        final Map<String, Long> byName = new HashMap<>();
        long total = 0L;
        for (Map.Entry<Integer, ThreadUse> e : after.entrySet()) {
            ThreadUse old = before.get(e.getKey());
            long used = e.getValue().ticks - (old != null ? old.ticks : 0L);
            if (used <= 0L) continue;
            total += used;
            String name = groupName(e.getValue().name);
            Long sum = byName.get(name);
            byName.put(name, (sum != null ? sum : 0L) + used);
        }
        StringBuilder sb = new StringBuilder("CPU cả app: ").append(percent(total * TICK_MS, elapsedMs));
        List<String> names = topKeys(byName, shown);
        for (int i = 0; i < names.size(); i++) {
            sb.append(i == 0 ? "\n    " : " • ").append(names.get(i)).append(' ')
                    .append(percent(byName.get(names.get(i)) * TICK_MS, elapsedMs));
        }
        return sb.toString();
    }

    /** Gộp các luồng cùng nhóm ("OkHttp a", "OkHttp b", "Binder:12_1") vào một tên. */
    static String groupName(String name) {
        if (name.startsWith("OkHttp")) return "OkHttp";
        if (name.startsWith("Binder")) return "Binder";
        if (name.startsWith("ExoPlayer")) return "ExoPlayer";
        if (name.startsWith("com.car.")) return "Giao diện";
        if (name.endsWith("kitkatlauncher")) return "Giao diện";
        return name.replaceAll("[-_ #:]?\\d+$", "");
    }

    private static List<String> topKeys(final Map<String, Long> values, int count) {
        List<String> keys = new ArrayList<>(values.keySet());
        Collections.sort(keys, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return values.get(b).compareTo(values.get(a));
            }
        });
        return keys.subList(0, Math.min(count, keys.size()));
    }

    private static String percent(long partMs, long wholeMs) {
        return Math.round(partMs * 100.0 / Math.max(1L, wholeMs)) + "%";
    }

    /** Từ lúc Android tạo tiến trình của app đến bây giờ, -1 nếu không đọc được. */
    static long msSinceProcessStart() {
        try {
            String line = readLine(new File("/proc/self/stat"));
            String[] rest = line.substring(line.lastIndexOf(')') + 1).trim().split(" +");
            return SystemClock.elapsedRealtime() - Long.parseLong(rest[19]) * TICK_MS;
        } catch (IOException | RuntimeException unreadable) {
            return -1L;
        }
    }

    private static StringBuilder startupSteps;
    private static long stepStartedNs;

    /** Vừa xong một bước dựng màn hình; ghi lại bước đó mất bao lâu. Chỉ gọi trên luồng giao diện. */
    static void startupStep(String what) {
        long now = System.nanoTime();
        if (startupSteps == null) startupSteps = new StringBuilder("Dựng màn hình (ms):");
        if (stepStartedNs != 0L) startupSteps.append(' ').append(what).append(' ').append((now - stepStartedNs) / 1_000_000L);
        stepStartedNs = now;
    }

    static void startupStepsDone() {
        if (startupSteps != null) NetTrace.add(startupSteps.toString());
        startupSteps = null;
        stepStartedNs = 0L;
    }

    /** Ghi một mốc khởi động vào nhật ký chẩn đoán. */
    static void markStartup(String what) {
        long ms = msSinceProcessStart();
        if (ms >= 0L && ms < 10L * 60_000L) {
            NetTrace.add(String.format(Locale.US, "Mở app: %s sau %.1f giây", what, ms / 1000.0));
        }
    }

    private static Thread findThread(String name) {
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if (name.equals(t.getName())) return t;
        }
        return null;
    }

    private static String readLine(File file) throws IOException {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"), 512)) {
            return in.readLine();
        }
    }

    // --- Việc chạy trên luồng giao diện ------------------------------------------------------------------------

    /** Android gọi vào đây ngay trước và ngay sau mỗi việc của luồng giao diện. */
    static final class MainWork implements Printer {
        private final Map<String, Long> totalUs = new HashMap<>();
        private final Map<String, Integer> times = new HashMap<>();
        private long busyUs;
        private long worstUs;
        private String worst = "";
        private String current;
        private long startNs;

        @Override
        public synchronized void println(String line) {
            if (line.startsWith(">>>>>")) {
                current = line;
                startNs = System.nanoTime();
            } else if (current != null) {
                record(nameOf(current), (System.nanoTime() - startNs) / 1000L);
                current = null;
            }
        }

        synchronized void record(String name, long costUs) {
            busyUs += costUs;
            if (costUs > worstUs) {
                worstUs = costUs;
                worst = name;
            }
            Long sum = totalUs.get(name);
            totalUs.put(name, (sum != null ? sum : 0L) + costUs);
            Integer n = times.get(name);
            times.put(name, (n != null ? n : 0) + 1);
        }

        synchronized String describe(long elapsedMs, int shown) {
            StringBuilder sb = new StringBuilder("Giao diện bận ").append(percent(busyUs / 1000L, elapsedMs))
                    .append(", lâu nhất ").append(worstUs / 1000L).append(" ms (").append(worst).append(')');
            for (String name : topKeys(totalUs, shown)) {
                sb.append("\n    ").append(name).append(": ").append(totalUs.get(name) / 1000L).append(" ms / ")
                        .append(times.get(name)).append(" lần");
            }
            return sb.toString();
        }

        /** ">>>>> Dispatching to Handler (lớp) {mã} việc@mã: số" thành tên ngắn của việc đó. */
        static String nameOf(String line) {
            int colon = line.lastIndexOf(": ");
            String what = colon > 0 ? line.substring(colon + 2).trim() : "";
            int brace = line.indexOf("} ");
            String task = brace > 0 && colon > brace ? line.substring(brace + 2, colon).trim() : "";
            if (!task.isEmpty() && !"null".equals(task)) return shortClass(task);
            int open = line.indexOf('(');
            int close = line.indexOf(')');
            return (open > 0 && close > open ? shortClass(line.substring(open + 1, close)) : "?") + "#" + what;
        }

        private static String shortClass(String name) {
            int at = name.indexOf('@');
            String cls = at > 0 ? name.substring(0, at) : name;
            return cls.substring(cls.lastIndexOf('.') + 1);
        }
    }

    // --- Đoạn mã hay gặp nhất ----------------------------------------------------------------------------------

    private static final class StackTally {
        private final Thread thread;
        private final Map<String, Long> seen = new HashMap<>();
        private int samples;
        private int idle;

        StackTally(Thread thread) {
            this.thread = thread;
        }

        void sample() {
            StackTraceElement[] stack = thread.getStackTrace();
            samples++;
            if (stack.length == 0 || isWaiting(stack[0])) {
                idle++;
                return;
            }
            String where = UiStallMonitor.describe(stack);
            Long n = seen.get(where);
            seen.put(where, (n != null ? n : 0L) + 1L);
        }

        private static boolean isWaiting(StackTraceElement top) {
            String method = top.getMethodName();
            return "nativePollOnce".equals(method) || "epollWait".equals(method) || "wait".equals(method)
                    || "park".equals(method) || "parkFor$".equals(method);
        }

        String describe(int shown) {
            StringBuilder sb = new StringBuilder("rảnh ").append(percent(idle, samples));
            for (String where : topKeys(seen, shown)) {
                sb.append("\n    ").append(percent(seen.get(where), samples)).append(' ').append(where);
            }
            return sb.toString();
        }
    }

    // --- Bộ nhớ ------------------------------------------------------------------------------------------------

    private static String describeMemory(Context app) {
        StringBuilder sb = new StringBuilder("RAM app: ");
        ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
        Debug.MemoryInfo[] info = am != null
                ? am.getProcessMemoryInfo(new int[]{android.os.Process.myPid()}) : null;
        if (info != null && info.length > 0) {
            sb.append(info[0].getTotalPss() >> 10).append(" MB (Java ").append(info[0].dalvikPss >> 10)
                    .append(", native ").append(info[0].nativePss >> 10)
                    .append(", khác ").append(info[0].otherPss >> 10).append(')');
        }
        Runtime rt = Runtime.getRuntime();
        sb.append(" • vùng Java ").append((rt.totalMemory() - rt.freeMemory()) >> 20).append('/')
                .append(rt.totalMemory() >> 20).append(" MB");
        if (am != null) {
            ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mem);
            sb.append(" • máy trống ").append(mem.availMem >> 20).append(" MB");
        }
        sb.append("\n    Ảnh giữ trong RAM: ô bản đồ ").append(kb(MapTiles.bytesInRam()))
                .append(" • ảnh bìa ").append(kb(MainActivity.coverBytesInRam()))
                .append(" • biểu tượng ").append(kb(CarPlayIcons.glyphBytesInRam()));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && info != null && info.length > 0) {
            sb.append("\n    ");
            for (String part : new String[]{"java-heap", "native-heap", "code", "stack", "graphics", "private-other", "system"}) {
                sb.append(part).append(' ').append(kb(Long.parseLong(info[0].getMemoryStat("summary." + part)) << 10)).append("  ");
            }
        }
        return sb.toString();
    }

    private static String kb(long bytes) {
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }

    /** {số lần dọn rác, số byte đã cấp phát}, -1 nếu máy không cho biết. */
    @SuppressWarnings("deprecation")
    private static long[] readGc() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return new long[]{runtimeStat("art.gc.gc-count"), runtimeStat("art.gc.bytes-allocated")};
        }
        // Android 4.x chỉ đếm từ lúc được yêu cầu (startAllocCounting), và đếm bằng số int.
        return new long[]{Debug.getGlobalGcInvocationCount(), Debug.getGlobalAllocSize() & 0xFFFFFFFFL};
    }

    @SuppressWarnings("deprecation")
    private static void countAllocations(boolean on) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) return;
        if (on) {
            Debug.resetAllCounts();
            Debug.startAllocCounting();
        } else {
            Debug.stopAllocCounting();
        }
    }

    private static long runtimeStat(String name) {
        try {
            return Long.parseLong(Debug.getRuntimeStat(name));
        } catch (RuntimeException unknown) {
            return -1L;
        }
    }

    private static String describeGc(long[] before, long[] after, long elapsedMs) {
        if (before[0] < 0L || after[0] < 0L) return "Dọn rác: máy không cho biết";
        return String.format(Locale.US, "Dọn rác: %d lần • cấp phát %.1f MB mỗi giây",
                after[0] - before[0], (after[1] - before[1]) / 1048.576 / Math.max(1L, elapsedMs));
    }
}
