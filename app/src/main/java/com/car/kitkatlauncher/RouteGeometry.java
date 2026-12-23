package com.car.kitkatlauncher;

/**
 * Số liệu hình học của một lộ trình, tính một lần rồi dùng lại cho mọi khung hình và mọi lần GPS báo vị trí.
 *
 * Lộ trình liên tỉnh có vài nghìn điểm. Đổi từng điểm sang tọa độ bản đồ và cộng quãng đường còn lại (sin, log, atan2)
 * mất hàng chục mili giây trên đầu xe, trong khi các con số đó không bao giờ đổi.
 */
final class RouteGeometry {
    /** Điểm được chia thành từng cụm có khung bao riêng, cụm nằm ngoài màn hình thì bỏ qua cả cụm. */
    static final int CHUNK = 64;
    private static final double EARTH_CIRCUMFERENCE_M = 2.0 * Math.PI * 6371000.0;

    /** Nơi nhận nét vẽ, là android.graphics.Path khi chạy thật. */
    interface PathSink {
        void moveTo(float px, float py);

        void lineTo(float px, float py);
    }

    /** Khung nhìn của một khung hình: tâm, độ phóng, góc xoay và vùng còn nhìn thấy (điểm ảnh, tính từ tâm). */
    static final class Viewport {
        double worldSize;
        double centerPxX;
        double centerPxY;
        double cos = 1.0;
        double sin = 0.0;
        double minX;
        double maxX;
        double minY;
        double maxY;
        private double boundMinX;
        private double boundMaxX;
        private double boundMinY;
        private double boundMaxY;

        void set(double worldSize, double centerPxX, double centerPxY, float rotDeg,
                 float minX, float maxX, float minY, float maxY) {
            this.worldSize = worldSize;
            this.centerPxX = centerPxX;
            this.centerPxY = centerPxY;
            this.minX = minX;
            this.maxX = maxX;
            this.minY = minY;
            this.maxY = maxY;
            double rad = Math.toRadians(rotDeg);
            cos = Math.cos(rad);
            sin = Math.sin(rad);
            // Khung chữ nhật thẳng (tọa độ 0..1) bao quanh vùng nhìn đã xoay.
            boundMinX = boundMinY = Double.MAX_VALUE;
            boundMaxX = boundMaxY = -Double.MAX_VALUE;
            for (int corner = 0; corner < 4; corner++) {
                double rx = (corner & 1) == 0 ? minX : maxX;
                double ry = (corner & 2) == 0 ? minY : maxY;
                double wx = (rx * cos - ry * sin + centerPxX) / worldSize;
                double wy = (rx * sin + ry * cos + centerPxY) / worldSize;
                boundMinX = Math.min(boundMinX, wx);
                boundMaxX = Math.max(boundMaxX, wx);
                boundMinY = Math.min(boundMinY, wy);
                boundMaxY = Math.max(boundMaxY, wy);
            }
        }
    }

    /** Số điểm của lộ trình. */
    final int size;
    /** Tọa độ Mercator trong khoảng 0..1; nhân với bề rộng bản đồ (điểm ảnh) là ra vị trí trên bản đồ. */
    final double[] x;
    final double[] y;
    /** Quãng đường (m) đi dọc lộ trình từ từng điểm tới đích. */
    final double[] remainingM;
    private final double[] chunkMinX;
    private final double[] chunkMaxX;
    private final double[] chunkMinY;
    private final double[] chunkMaxY;

    RouteGeometry(double[] lats, double[] lons) {
        size = lats != null && lons != null ? Math.min(lats.length, lons.length) : 0;
        x = new double[size];
        y = new double[size];
        remainingM = new double[size];
        double[] cosLat = new double[size];
        for (int i = 0; i < size; i++) {
            double sinLat = Math.sin(Math.toRadians(clampLatitude(lats[i])));
            x[i] = mercatorX(lons[i]);
            y[i] = mercatorYFromSin(sinLat);
            cosLat[i] = Math.sqrt(1.0 - sinLat * sinLat);
        }
        for (int i = size - 2; i >= 0; i--) {
            double dx = x[i + 1] - x[i];
            double dy = y[i + 1] - y[i];
            double metersPerUnit = EARTH_CIRCUMFERENCE_M * 0.5 * (cosLat[i] + cosLat[i + 1]);
            remainingM[i] = remainingM[i + 1] + metersPerUnit * Math.sqrt(dx * dx + dy * dy);
        }

        int chunks = (size + CHUNK - 1) / CHUNK;
        chunkMinX = new double[chunks];
        chunkMaxX = new double[chunks];
        chunkMinY = new double[chunks];
        chunkMaxY = new double[chunks];
        for (int c = 0; c < chunks; c++) {
            int first = c * CHUNK;
            int last = Math.min(size - 1, first + CHUNK); // gồm cả điểm đầu cụm sau, vì đoạn nối thuộc cụm này
            double loX = Double.MAX_VALUE;
            double hiX = -Double.MAX_VALUE;
            double loY = Double.MAX_VALUE;
            double hiY = -Double.MAX_VALUE;
            for (int i = first; i <= last; i++) {
                loX = Math.min(loX, x[i]);
                hiX = Math.max(hiX, x[i]);
                loY = Math.min(loY, y[i]);
                hiY = Math.max(hiY, y[i]);
            }
            chunkMinX[c] = loX;
            chunkMaxX[c] = hiX;
            chunkMinY[c] = loY;
            chunkMaxY[c] = hiY;
        }
    }

    static double mercatorX(double lon) {
        return (lon + 180.0) / 360.0;
    }

    static double mercatorY(double lat) {
        return mercatorYFromSin(Math.sin(Math.toRadians(clampLatitude(lat))));
    }

    private static double mercatorYFromSin(double sinLat) {
        return 0.5 - Math.log((1.0 + sinLat) / (1.0 - sinLat)) / (4.0 * Math.PI);
    }

    private static double clampLatitude(double lat) {
        return Math.max(-85.0511, Math.min(85.0511, lat));
    }

    /** Một đơn vị Mercator (cả vòng trái đất) dài bao nhiêu mét ở vĩ độ này. */
    static double metersPerUnit(double lat) {
        return EARTH_CIRCUMFERENCE_M * Math.cos(Math.toRadians(clampLatitude(lat)));
    }

    /**
     * Tìm đoạn (từ điểm i tới i+1) nằm gần một vị trí nhất.
     *
     * @param from,to  chỉ tìm trong các đoạn này; tự co về phạm vi hợp lệ
     * @param outDistM nhận khoảng cách (m) tới đoạn tìm được
     * @return chỉ số đoạn, hoặc -1 nếu lộ trình rỗng
     */
    int nearestSegment(double lat, double lon, int from, int to, double[] outDistM) {
        outDistM[0] = Double.MAX_VALUE;
        if (size == 0) return -1;
        double px = mercatorX(lon);
        double py = mercatorY(lat);
        double metersPerUnit = metersPerUnit(lat);
        if (size == 1) {
            outDistM[0] = metersPerUnit * Math.sqrt(square(px - x[0]) + square(py - y[0]));
            return 0;
        }
        int lo = Math.max(0, Math.min(size - 2, from));
        int hi = Math.max(lo, Math.min(size - 2, to));
        int best = lo;
        double bestSq = Double.MAX_VALUE;
        for (int i = lo; i <= hi; i++) {
            double ax = x[i];
            double ay = y[i];
            double abX = x[i + 1] - ax;
            double abY = y[i + 1] - ay;
            double apX = px - ax;
            double apY = py - ay;
            double len2 = abX * abX + abY * abY;
            double t = len2 > 0.0 ? (apX * abX + apY * abY) / len2 : 0.0;
            if (t < 0.0) t = 0.0;
            else if (t > 1.0) t = 1.0;
            double dx = apX - abX * t;
            double dy = apY - abY * t;
            double sq = dx * dx + dy * dy;
            if (sq < bestSq) {
                bestSq = sq;
                best = i;
            }
        }
        outDistM[0] = metersPerUnit * Math.sqrt(bestSq);
        return best;
    }

    /** Khoảng cách (m) từ một vị trí tới chỗ gần nhất trên lộ trình. */
    double distanceMetersTo(double lat, double lon) {
        double[] out = new double[1];
        nearestSegment(lat, lon, 0, size - 2, out);
        return out[0];
    }

    /** Ước lượng khoảng cách (m) tới lộ trình bằng tối đa chừng {@code samples} điểm; đủ để biết gần hay xa. */
    double roughDistanceMetersTo(double lat, double lon, int samples) {
        if (size == 0) return Double.MAX_VALUE;
        double px = mercatorX(lon);
        double py = mercatorY(lat);
        int stride = Math.max(1, size / Math.max(1, samples));
        double bestSq = square(px - x[size - 1]) + square(py - y[size - 1]);
        for (int i = 0; i < size; i += stride) {
            bestSq = Math.min(bestSq, square(px - x[i]) + square(py - y[i]));
        }
        return metersPerUnit(lat) * Math.sqrt(bestSq);
    }

    /**
     * Vẽ phần lộ trình từ điểm {@code start} tới {@code end} nằm trong khung nhìn. Đoạn nào thò ra ngoài thì cắt đúng
     * mép, để không có điểm nào nằm sau lưng máy quay 3D làm nét vẽ bắn ngang màn hình.
     *
     * @param minStepPx bỏ bớt những điểm cách điểm vừa vẽ gần hơn chừng này. Xem cả lộ trình 100 km thì vài nghìn điểm
     *                  dồn trong vài trăm điểm ảnh; mắt không thấy khác mà nét vẽ dày nhanh hơn nhiều lần
     */
    void clipTo(Viewport view, int start, int end, double minStepPx, PathSink sink) {
        int first = Math.max(0, start);
        int last = Math.min(size - 1, end);
        boolean havePrev = false;
        double prevX = 0.0;
        double prevY = 0.0;
        boolean connected = false;
        double lastEndX = 0.0;
        double lastEndY = 0.0;
        double drawnX = 0.0;
        double drawnY = 0.0;
        boolean skipped = false; // điểm cuối vừa rồi chưa vẽ vì quá gần điểm trước

        for (int i = first; i < last; i++) {
            if ((i % CHUNK == 0 || i == first) && isChunkOutside(view, i / CHUNK)) {
                i += CHUNK - 1 - i % CHUNK;
                havePrev = false;
                connected = false;
                continue;
            }
            if (!havePrev) {
                double wx = x[i] * view.worldSize - view.centerPxX;
                double wy = y[i] * view.worldSize - view.centerPxY;
                prevX = wx * view.cos + wy * view.sin;
                prevY = -wx * view.sin + wy * view.cos;
            }
            double wx = x[i + 1] * view.worldSize - view.centerPxX;
            double wy = y[i + 1] * view.worldSize - view.centerPxY;
            double x0 = prevX;
            double y0 = prevY;
            double x1 = wx * view.cos + wy * view.sin;
            double y1 = -wx * view.sin + wy * view.cos;
            prevX = x1;
            prevY = y1;
            havePrev = true;

            if ((x0 < view.minX && x1 < view.minX) || (x0 > view.maxX && x1 > view.maxX)
                    || (y0 < view.minY && y1 < view.minY) || (y0 > view.maxY && y1 > view.maxY)) {
                connected = false;
                continue;
            }

            double t0 = 0.0;
            double t1 = 1.0;
            double dx = x1 - x0;
            double dy = y1 - y0;
            if (x0 < view.minX) t0 = Math.max(t0, (view.minX - x0) / dx);
            else if (x0 > view.maxX) t0 = Math.max(t0, (view.maxX - x0) / dx);
            if (y0 < view.minY) t0 = Math.max(t0, (view.minY - y0) / dy);
            else if (y0 > view.maxY) t0 = Math.max(t0, (view.maxY - y0) / dy);
            if (x1 < view.minX) t1 = Math.min(t1, (view.minX - x0) / dx);
            else if (x1 > view.maxX) t1 = Math.min(t1, (view.maxX - x0) / dx);
            if (y1 < view.minY) t1 = Math.min(t1, (view.minY - y0) / dy);
            else if (y1 > view.maxY) t1 = Math.min(t1, (view.maxY - y0) / dy);
            if (t0 > t1) { // đi chéo qua góc màn hình mà không vào trong
                connected = false;
                continue;
            }

            double sx = x0 + t0 * dx;
            double sy = y0 + t0 * dy;
            double ex = x0 + t1 * dx;
            double ey = y0 + t1 * dy;
            if (!connected || Math.abs(sx - lastEndX) > 1.5 || Math.abs(sy - lastEndY) > 1.5) {
                if (skipped) sink.lineTo((float) lastEndX, (float) lastEndY);
                sink.moveTo((float) sx, (float) sy);
                drawnX = sx;
                drawnY = sy;
            }
            skipped = t1 == 1.0 && square(ex - drawnX) + square(ey - drawnY) < minStepPx * minStepPx;
            if (!skipped) {
                sink.lineTo((float) ex, (float) ey);
                drawnX = ex;
                drawnY = ey;
            }
            lastEndX = ex;
            lastEndY = ey;
            connected = true;
        }
        if (skipped) sink.lineTo((float) lastEndX, (float) lastEndY);
    }

    /**
     * Vẽ các mũi nhọn chỉ chiều đi, cách đều nhau. Vị trí tính từ đích ngược lại nên mũi tên đứng yên trên mặt đường khi
     * xe tiến lên.
     *
     * @param spacingM khoảng cách giữa hai mũi tên, tính bằng mét ngoài đời
     * @param arm      cỡ mũi tên (điểm ảnh)
     */
    void chevronsTo(Viewport view, int start, int end, double spacingM, float arm, PathSink sink) {
        int first = Math.max(0, start);
        int last = Math.min(size - 1, end);
        if (!(spacingM > 0.0)) return;
        for (int i = first; i < last; i++) {
            if ((i % CHUNK == 0 || i == first) && isChunkOutside(view, i / CHUNK)) {
                i += CHUNK - 1 - i % CHUNK;
                continue;
            }
            double from = remainingM[i];
            double to = remainingM[i + 1];
            double mark = Math.floor(from / spacingM) * spacingM;
            if (mark <= to) continue;

            double wx0 = x[i] * view.worldSize - view.centerPxX;
            double wy0 = y[i] * view.worldSize - view.centerPxY;
            double wx1 = x[i + 1] * view.worldSize - view.centerPxX;
            double wy1 = y[i + 1] * view.worldSize - view.centerPxY;
            double x0 = wx0 * view.cos + wy0 * view.sin;
            double y0 = -wx0 * view.sin + wy0 * view.cos;
            double dx = wx1 * view.cos + wy1 * view.sin - x0;
            double dy = -wx1 * view.sin + wy1 * view.cos - y0;
            double len = Math.sqrt(dx * dx + dy * dy);
            if (len < 0.5) continue;
            double ux = dx / len * arm;
            double uy = dy / len * arm;
            for (; mark > to; mark -= spacingM) {
                double t = (from - mark) / (from - to);
                double cx = x0 + dx * t;
                double cy = y0 + dy * t;
                if (cx < view.minX + arm || cx > view.maxX - arm || cy < view.minY + arm || cy > view.maxY - arm) {
                    continue;
                }
                double backX = cx - ux * 0.55;
                double backY = cy - uy * 0.55;
                sink.moveTo((float) (backX - uy * 0.95), (float) (backY + ux * 0.95));
                sink.lineTo((float) (cx + ux * 0.55), (float) (cy + uy * 0.55));
                sink.lineTo((float) (backX + uy * 0.95), (float) (backY - ux * 0.95));
            }
        }
    }

    private boolean isChunkOutside(Viewport view, int chunk) {
        return chunkMaxX[chunk] < view.boundMinX || chunkMinX[chunk] > view.boundMaxX
                || chunkMaxY[chunk] < view.boundMinY || chunkMinY[chunk] > view.boundMaxY;
    }

    private static double square(double v) {
        return v * v;
    }
}
