package com.car.kitkatlauncher;

/**
 * Các ô bản đồ đang giữ trong RAM. Mỗi khung hình phải tra vài chục ô, nên tra bằng số chứ không ghép chuỗi: ghép chuỗi
 * hàng trăm lần mỗi giây sinh rác liên tục và đầu xe phải dừng lại để dọn.
 *
 * Chỉ giữ tối đa chừng trăm ô nên dò lần lượt trong mảng còn nhanh hơn bảng băm.
 */
final class TileCache<T> {

    private final long[] keys;
    private final Object[] tiles;
    private final long[] usedAt;
    private int limit;
    private int size;
    private long clock;

    TileCache(int maxLimit) {
        keys = new long[maxLimit];
        tiles = new Object[maxLimit];
        usedAt = new long[maxLimit];
        limit = maxLimit;
    }

    /** Gộp kiểu bản đồ, độ phóng và vị trí ô vào một số; mỗi ô của mỗi kiểu có đúng một số. */
    static long key(int style, int zoom, int x, int y) {
        return ((long) style << 49) | ((long) zoom << 44) | ((long) x << 22) | y;
    }

    @SuppressWarnings("unchecked")
    synchronized T get(long key) {
        for (int i = 0; i < size; i++) {
            if (keys[i] == key) {
                usedAt[i] = ++clock;
                return (T) tiles[i];
            }
        }
        return null;
    }

    synchronized void put(long key, T tile) {
        int slot = -1;
        for (int i = 0; i < size; i++) {
            if (keys[i] == key) slot = i;
        }
        if (slot < 0) {
            while (size >= limit) removeOldest();
            slot = size++;
        }
        keys[slot] = key;
        tiles[slot] = tile;
        usedAt[slot] = ++clock;
    }

    /** Đổi số ô được giữ, trong khoảng cho phép lúc tạo. */
    synchronized void setLimit(int newLimit) {
        limit = Math.max(1, Math.min(keys.length, newLimit));
        trimTo(limit);
    }

    synchronized int limit() {
        return limit;
    }

    synchronized int size() {
        return size;
    }

    /** Bỏ bớt ô lâu không dùng nhất cho tới khi còn chừng này. */
    synchronized void trimTo(int count) {
        while (size > Math.max(0, count)) removeOldest();
    }

    private void removeOldest() {
        int oldest = 0;
        for (int i = 1; i < size; i++) {
            if (usedAt[i] < usedAt[oldest]) oldest = i;
        }
        size--;
        keys[oldest] = keys[size];
        tiles[oldest] = tiles[size];
        usedAt[oldest] = usedAt[size];
        tiles[size] = null;
    }
}
