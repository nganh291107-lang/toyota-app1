package com.car.kitkatlauncher;

import java.util.ArrayList;
import java.util.List;

/**
 * Nhớ cách lấy nhạc nào đang chạy được, để bài sau dùng luôn cách đó thay vì phải thử lại từ đầu. Cách vừa bị YouTube
 * từ chối thì cho nghỉ một lúc và xếp xuống cuối, nhưng không bao giờ bỏ hẳn. Đang phải dùng một cách kém hơn thì thỉnh
 * thoảng thử lại từ cách tốt nhất, để YouTube nới ra là quay về ngay.
 */
final class WayMemory {

    /** Một cách lấy nhạc: đóng vai ứng dụng nào, và nhận nhạc bằng link tải thẳng hay theo từng đoạn. */
    enum Way {
        ANDROID("Android", false),
        IOS("iPhone", false),
        VISIONOS("Vision", false),
        ANDROID_SEGMENTS("Android từng đoạn", true),
        IOS_SEGMENTS("iPhone từng đoạn", true);

        /** Tên ngắn, hiện trong bảng "Chẩn đoán". */
        final String label;
        final boolean bySegments;

        Way(String label, boolean bySegments) {
            this.label = label;
            this.bySegments = bySegments;
        }
    }

    interface Store {
        /** @return tên cách đã lưu, hoặc null */
        String load();

        void save(String way);
    }

    static final long FIRST_REST_MS = 60_000L;
    static final long LONGEST_REST_MS = 60L * 60_000L;
    static final long LOOK_AGAIN_AFTER_MS = 60L * 60_000L;

    private final Store store;
    private final long[] restUntilMs = new long[Way.values().length];
    private final int[] refusals = new int[Way.values().length];
    private boolean loaded;
    private Way favourite;
    /** Khi nào thử lại từ cách tốt nhất; -1 là app vừa mở, chưa phát bài nào. */
    private long lookAgainAtMs = -1L;

    WayMemory(Store store) {
        this.store = store;
    }

    /** Thứ tự nên thử: cách chạy được gần nhất, rồi các cách còn lại, sau cùng là những cách đang nghỉ. */
    synchronized List<Way> order(long nowMs) {
        load();
        Way first = favourite;
        if (lookAgainAtMs < 0L) {
            lookAgainAtMs = nowMs; // bài đầu tiên cần ra tiếng nhanh nhất, từ bài thứ hai mới thử lại
        } else if (nowMs >= lookAgainAtMs) {
            lookAgainAtMs = nowMs + LOOK_AGAIN_AFTER_MS;
            first = null;
        }
        List<Way> ready = new ArrayList<>();
        List<Way> resting = new ArrayList<>();
        if (first != null) add(first, nowMs, ready, resting);
        for (Way way : Way.values()) {
            if (way != first) add(way, nowMs, ready, resting);
        }
        ready.addAll(resting);
        return ready;
    }

    private void add(Way way, long nowMs, List<Way> ready, List<Way> resting) {
        (nowMs < restUntilMs[way.ordinal()] ? resting : ready).add(way);
    }

    synchronized void worked(Way way) {
        load();
        restUntilMs[way.ordinal()] = 0L;
        refusals[way.ordinal()] = 0;
        if (way == favourite) return;
        favourite = way;
        // Nhận từng đoạn tốn nhiều yêu cầu hơn tải thẳng, nên chỉ dùng tới lúc tắt máy; lần sau lại thử tải thẳng trước.
        if (!way.bySegments) store.save(way.name());
    }

    /** Bị từ chối: lần đầu nghỉ một phút, càng bị liên tiếp càng nghỉ lâu. */
    synchronized void refused(Way way, long nowMs) {
        int before = refusals[way.ordinal()]++;
        restUntilMs[way.ordinal()] = nowMs + Math.min(LONGEST_REST_MS, FIRST_REST_MS << (2 * Math.min(before, 3)));
    }

    /** Hoàn cảnh vừa đổi (sang mạng khác, có phiên bản mới): những lần bị từ chối trước đó không còn ý nghĩa. */
    synchronized void forgetRefusals() {
        for (int i = 0; i < restUntilMs.length; i++) {
            restUntilMs[i] = 0L;
            refusals[i] = 0;
        }
    }

    /** @return cách chạy được gần nhất, hoặc null nếu chưa phát được bài nào */
    synchronized Way favourite() {
        load();
        return favourite;
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        String saved = store.load();
        for (Way way : Way.values()) {
            if (way.name().equals(saved) && !way.bySegments) favourite = way;
        }
    }
}
