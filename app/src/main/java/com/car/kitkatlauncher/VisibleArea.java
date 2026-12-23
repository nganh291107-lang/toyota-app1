package com.car.kitkatlauncher;

/**
 * Phần mặt bản đồ đang nhìn thấy: một tứ giác lồi, vì màn hình chữ nhật chiếu lên mặt đất nghiêng và xoay. Ô ảnh nền nằm
 * ngoài tứ giác thì khỏi tải và khỏi vẽ.
 */
final class VisibleArea {

    double minX;
    double maxX;
    double minY;
    double maxY;
    /** Bốn góc theo vòng: trên trái, trên phải, dưới phải, dưới trái. */
    private final double[] xs = new double[4];
    private final double[] ys = new double[4];
    private double turn;

    /** @param corner 0 trên trái, 1 trên phải, 2 dưới trái, 3 dưới phải */
    void setCorner(int corner, double x, double y) {
        int at = corner == 2 ? 3 : (corner == 3 ? 2 : corner);
        xs[at] = x;
        ys[at] = y;
    }

    /** Gọi sau khi đặt đủ bốn góc. */
    void close() {
        minX = Math.min(Math.min(xs[0], xs[1]), Math.min(xs[2], xs[3]));
        maxX = Math.max(Math.max(xs[0], xs[1]), Math.max(xs[2], xs[3]));
        minY = Math.min(Math.min(ys[0], ys[1]), Math.min(ys[2], ys[3]));
        maxY = Math.max(Math.max(ys[0], ys[1]), Math.max(ys[2], ys[3]));
        double area = 0.0;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            area += xs[i] * ys[j] - xs[j] * ys[i];
        }
        turn = area >= 0.0 ? 1.0 : -1.0;
    }

    /** Hình chữ nhật này chắc chắn không chạm vào vùng nhìn thấy. */
    boolean misses(double left, double top, double right, double bottom) {
        if (right < minX || left > maxX || bottom < minY || top > maxY) return true;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            double nx = -(ys[j] - ys[i]) * turn;
            double ny = (xs[j] - xs[i]) * turn; // hướng vào trong tứ giác
            double farthest = nx * ((nx > 0 ? right : left) - xs[i]) + ny * ((ny > 0 ? bottom : top) - ys[i]);
            if (farthest < 0.0) return true;
        }
        return false;
    }
}
