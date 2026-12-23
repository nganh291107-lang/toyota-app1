package com.car.kitkatlauncher;

/**
 * Góc nhìn bản đồ của một khung hình: tâm, độ phóng, hướng xoay, độ nghiêng 3D. Đổi qua lại giữa vị trí trên bản đồ thế
 * giới (tọa độ Mercator từ 0 tới 1) và điểm trên màn hình.
 *
 * Java thuần để chạy được unit test, và để luồng giao diện tính lại vị trí mọi nhãn ở mỗi khung hình mà không tốn gì.
 */
final class MapProjection {

    static final int TILE_SIZE = 256;
    /** Mắt nhìn đặt cách mặt bản đồ ít nhất chừng này điểm ảnh, để hình không bị bẻ quá mức ở khung nhỏ. */
    private static final double MIN_EYE_PX = 1152.0;
    private static final double EYE_PER_HEIGHT = 1.9;

    double centerX;
    double centerY;
    float zoom;
    float rotDeg;
    float tiltDeg;
    float pivotX;
    float pivotY;
    /** Bề rộng cả bản đồ thế giới ở độ phóng này, tính bằng điểm ảnh. */
    double worldSize;

    private double cos = 1.0;
    private double sin;
    private double tiltCos = 1.0;
    /** Mỗi điểm ảnh đi về phía người nhìn làm hình to thêm chừng này lần. */
    private double nearer;

    /**
     * @param pivotX,pivotY điểm trên màn hình ứng với tâm; bản đồ xoay và nghiêng quanh điểm này
     * @param viewHeight    chiều cao khung bản đồ, quyết định mắt nhìn đứng xa bao nhiêu
     */
    void set(double centerLat, double centerLon, float zoom, float rotDeg, float tiltDeg,
             float pivotX, float pivotY, int viewHeight) {
        centerX = RouteGeometry.mercatorX(centerLon);
        centerY = RouteGeometry.mercatorY(centerLat);
        this.zoom = zoom;
        this.rotDeg = rotDeg;
        this.tiltDeg = tiltDeg;
        this.pivotX = pivotX;
        this.pivotY = pivotY;
        worldSize = TILE_SIZE * Math.pow(2.0, zoom);
        double rot = Math.toRadians(rotDeg);
        cos = Math.cos(rot);
        sin = Math.sin(rot);
        double tilt = Math.toRadians(tiltDeg);
        tiltCos = Math.cos(tilt);
        nearer = Math.sin(tilt) / Math.max(MIN_EYE_PX, EYE_PER_HEIGHT * viewHeight);
    }

    void copyFrom(MapProjection other) {
        centerX = other.centerX;
        centerY = other.centerY;
        zoom = other.zoom;
        rotDeg = other.rotDeg;
        tiltDeg = other.tiltDeg;
        pivotX = other.pivotX;
        pivotY = other.pivotY;
        worldSize = other.worldSize;
        cos = other.cos;
        sin = other.sin;
        tiltCos = other.tiltCos;
        nearer = other.nearer;
    }

    /** Hai góc nhìn giống nhau tới mức mắt không thấy khác. */
    boolean looksLike(MapProjection other) {
        return Math.abs(centerX - other.centerX) * worldSize < 0.15
                && Math.abs(centerY - other.centerY) * worldSize < 0.15
                && Math.abs(zoom - other.zoom) < 0.002f
                && Math.abs(RouteResolver.shortestAngleDeltaDeg(rotDeg, other.rotDeg)) < 0.05f
                && Math.abs(tiltDeg - other.tiltDeg) < 0.05f
                && Math.abs(pivotX - other.pivotX) < 0.5f
                && Math.abs(pivotY - other.pivotY) < 0.5f;
    }

    /** Vị trí trên bản đồ (0..1) thành điểm trên màn hình, ghi vào out[at] và out[at + 1]. */
    void toScreen(double worldX, double worldY, float[] out, int at) {
        double dx = (worldX - centerX) * worldSize;
        double dy = (worldY - centerY) * worldSize;
        double rx = dx * cos + dy * sin;
        double ry = -dx * sin + dy * cos;
        double depth = Math.max(0.05, 1.0 - ry * nearer); // sau lưng người nhìn thì kẹp lại, không để đổi dấu
        out[at] = (float) (pivotX + rx / depth);
        out[at + 1] = (float) (pivotY + ry * tiltCos / depth);
    }

    /** Hình ở chỗ này to gấp mấy lần so với ở tâm (1 = bằng, nhỏ hơn 1 = ở xa hơn). */
    float scaleAt(double worldX, double worldY) {
        double dx = (worldX - centerX) * worldSize;
        double dy = (worldY - centerY) * worldSize;
        double ry = -dx * sin + dy * cos;
        return (float) (1.0 / Math.max(0.05, 1.0 - ry * nearer));
    }

    /** Điểm trên màn hình thành vị trí trên bản đồ (0..1), ghi vào out[at] và out[at + 1]. */
    void toWorld(double screenX, double screenY, double[] out, int at) {
        double ry = localY(screenY);
        double rx = (screenX - pivotX) * (1.0 - ry * nearer);
        out[at] = centerX + (rx * cos - ry * sin) / worldSize;
        out[at + 1] = centerY + (rx * sin + ry * cos) / worldSize;
    }

    /** Hàng ngang này của màn hình cách tâm bao nhiêu điểm ảnh trên mặt bản đồ chưa nghiêng (âm = phía trước xe). */
    double localY(double screenY) {
        double b = screenY - pivotY;
        return b / Math.max(0.05, tiltCos + b * nearer);
    }

    /** Bề rộng 1 điểm ảnh màn hình ở hàng ngang này ứng với bao nhiêu điểm ảnh trên mặt bản đồ chưa nghiêng. */
    double localWidthAt(double screenY) {
        return 1.0 - localY(screenY) * nearer;
    }

    /**
     * Ma trận 3x3 (theo thứ tự của android.graphics.Matrix) đưa mặt bản đồ đã xoay, gốc ở tâm, lên màn hình.
     *
     * @param shiftX,shiftY cộng thêm vào vị trí tâm, dùng khi vẽ vào ảnh rộng hơn màn hình
     */
    void fillTiltMatrix(float shiftX, float shiftY, float[] m) {
        double px = pivotX + shiftX;
        double py = pivotY + shiftY;
        m[0] = 1f;
        m[1] = (float) (-px * nearer);
        m[2] = (float) px;
        m[3] = 0f;
        m[4] = (float) (tiltCos - py * nearer);
        m[5] = (float) py;
        m[6] = 0f;
        m[7] = (float) -nearer;
        m[8] = 1f;
    }

    /** Chênh lệch trên màn hình (điểm ảnh) thành chênh lệch trên bản đồ (0..1), ở độ phóng đang có. */
    double centerDeltaX(double localDx, double localDy) {
        return (localDx * cos - localDy * sin) / worldSize;
    }

    double centerDeltaY(double localDx, double localDy) {
        return (localDx * sin + localDy * cos) / worldSize;
    }

    static double lonOf(double worldX) {
        return Math.max(-180.0, Math.min(180.0, worldX * 360.0 - 180.0));
    }

    static double latOf(double worldY) {
        double n = Math.PI * (1.0 - 2.0 * worldY);
        return Math.max(-84.0, Math.min(84.0, Math.toDegrees(Math.atan(Math.sinh(n)))));
    }
}
