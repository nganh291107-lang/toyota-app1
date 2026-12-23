package com.car.kitkatlauncher;

/**
 * Nhớ "mã khách" (visitorData) mà YouTube đang cho phát trọn bài.
 *
 * YouTube cấp mã khách ngẫu nhiên, và khoảng một phần ba số mã đó chỉ được tải phút đầu của mỗi bài rồi bị trả 403.
 * Mã nào tốt thì tốt với mọi bài, mã nào bị hạn chế thì bị với mọi bài. Vì vậy đã gặp mã tốt thì giữ dùng mãi, kể
 * cả sau khi tắt máy, tới khi chính nó bị từ chối.
 */
final class VisitorMemory {

    interface Store {
        /** @return chuỗi đã lưu, hoặc null */
        String load();

        void save(String value);
    }

    /** Để lâu quá thì YouTube cũng từ chối, nên xin mã mới luôn cho đỡ một lần gọi hỏng. */
    static final long MAX_AGE_MS = 24L * 60L * 60_000L;

    private final Store store;
    private boolean loaded;
    private String visitor = "";
    private long sinceMs;
    private boolean proven;

    VisitorMemory(Store store) {
        this.store = store;
    }

    /** @return mã đang dùng, hoặc null nếu phải xin mã mới */
    synchronized String current(long nowMs) {
        if (!loaded) {
            loaded = true;
            readSaved();
        }
        long age = nowMs - sinceMs;
        if (!visitor.isEmpty() && (age < 0L || age > MAX_AGE_MS)) visitor = "";
        return visitor.isEmpty() ? null : visitor;
    }

    /** Vừa xin được mã mới, chưa biết có phát trọn bài được không. */
    synchronized void offer(String fresh, long nowMs) {
        loaded = true;
        visitor = fresh;
        sinceMs = nowMs;
        proven = false;
    }

    /** Mã này vừa lấy được trọn một bài: lưu lại cho cả lần mở máy sau. */
    synchronized void accept(String good, long nowMs) {
        if (!good.equals(visitor)) {
            visitor = good;
            sinceMs = nowMs;
            proven = false;
        }
        if (!proven) {
            proven = true;
            store.save(sinceMs + "|" + visitor);
        }
    }

    /** Mã này bị YouTube từ chối hoặc chỉ cho tải một đoạn. */
    synchronized void reject(String bad) {
        if (!bad.equals(visitor)) return; // yêu cầu khác đã thay mã mới rồi
        visitor = "";
        proven = false;
        store.save("");
    }

    private void readSaved() {
        String saved = store.load();
        int bar = saved != null ? saved.indexOf('|') : -1;
        if (bar <= 0) return;
        try {
            sinceMs = Long.parseLong(saved.substring(0, bar));
            visitor = saved.substring(bar + 1);
            proven = true;
        } catch (NumberFormatException damaged) {
            visitor = "";
        }
    }
}
