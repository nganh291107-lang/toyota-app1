package com.car.kitkatlauncher;

import android.graphics.Bitmap;
import android.graphics.RectF;

import java.util.Collections;
import java.util.List;

/**
 * Bức nền bản đồ đã vẽ xong (ảnh nền, đường đi) cùng các nhãn đặt trên đó, vẽ cho một góc nhìn nhất định.
 *
 * Mặt đất là mặt phẳng, nên từ bức nền này suy ra được đúng hình của nó ở góc nhìn khác: chỉ cần kéo các đỉnh của một
 * tấm lưới tới chỗ mới. Nhờ vậy xe chạy hoặc ngón tay kéo thì khung hình mới gần như không tốn CPU, và lâu lâu mới phải
 * vẽ lại bức nền.
 */
final class MapScene {

    static final int MESH_COLS = 4;
    static final int MESH_ROWS = 10;

    /** Nhãn gắn vào một điểm trên bản đồ. */
    static final class Marker {
        final double worldX;
        final double worldY;
        final MapSprite sprite;
        /** Vùng bấm được, tính từ điểm gắn. null nếu bấm vào không có gì xảy ra. */
        final RectF touchArea;
        /** Camera hoặc số thứ tự lộ trình được chọn khi bấm. */
        final Object target;

        Marker(double worldX, double worldY, MapSprite sprite, RectF touchArea, Object target) {
            this.worldX = worldX;
            this.worldY = worldY;
            this.sprite = sprite;
            this.touchArea = touchArea;
            this.target = target;
        }
    }

    /** Mọi thứ cần để vẽ một bức nền, chụp lại trên luồng giao diện nên lúc vẽ không ai đổi được. */
    static final class Request {
        final MapProjection view = new MapProjection();
        int width;
        int height;
        /** Bức nền rộng hơn màn hình chừng này về mỗi phía, để dịch chuyển một đoạn vẫn chưa hở mép. */
        int marginX;
        int marginY;
        float density;
        boolean interactive;
        boolean dark;
        boolean preview;
        boolean pickerVisible;
        /** Đang kéo tay: bỏ bớt chi tiết cho kịp. */
        boolean moving;
        boolean hasCar;
        double carLat;
        double carLon;
        MapDisplaySettings settings;
        RouteResolver.RouteData route;
        List<RouteResolver.RouteData> routes = Collections.emptyList();
        int selected;
        int step;
        int progressIndex;
        long contentVersion;

        int groundWidth() {
            return width + 2 * marginX;
        }

        int groundHeight() {
            return height + 2 * marginY;
        }

        /** Phần bên trái bị bảng chọn đường che mất. */
        float coveredLeft() {
            return preview && interactive && pickerVisible && width >= 420f * density
                    ? Math.min(width * 0.36f, 280f * density) : 0f;
        }
    }

    final Request request;
    final Bitmap ground;
    final List<Marker> markers;
    /** Xe đang ở đoạn thứ mấy của lộ trình; phần trước đó vẽ nhạt đi. */
    final int progressIndex;
    /** Có ô ảnh nền chưa nạp được nằm ngay trong phần màn hình đang nhìn thấy. */
    final boolean missingInView;
    private final double[] meshWorld = new double[(MESH_COLS + 1) * (MESH_ROWS + 1) * 2];

    MapScene(Request request, Bitmap ground, List<Marker> markers, int progressIndex, boolean missingInView) {
        this.request = request;
        this.ground = ground;
        this.markers = markers;
        this.progressIndex = progressIndex;
        this.missingInView = missingInView;
        int at = 0;
        for (int row = 0; row <= MESH_ROWS; row++) {
            double y = request.groundHeight() * row / (double) MESH_ROWS - request.marginY;
            for (int col = 0; col <= MESH_COLS; col++) {
                double x = request.groundWidth() * col / (double) MESH_COLS - request.marginX;
                request.view.toWorld(x, y, meshWorld, at);
                at += 2;
            }
        }
    }

    /** Vị trí các đỉnh lưới khi nhìn từ góc khác, theo thứ tự Canvas.drawBitmapMesh cần. */
    void placeMesh(MapProjection view, float[] out) {
        for (int i = 0; i < meshWorld.length; i += 2) {
            view.toScreen(meshWorld[i], meshWorld[i + 1], out, i);
        }
    }

    static float[] newMesh() {
        return new float[(MESH_COLS + 1) * (MESH_ROWS + 1) * 2];
    }

    /**
     * Nhìn từ góc này thì bức nền còn thừa bao nhiêu điểm ảnh ở mép sát nhất; âm là đã hở mép.
     *
     * @param scratch hai mảng nháp, mỗi mảng 2 phần tử
     */
    float spareEdge(MapProjection view, int width, int height, double[] scratchWorld, float[] scratchPoint) {
        float spare = Float.MAX_VALUE;
        for (int corner = 0; corner < 4; corner++) {
            view.toWorld((corner & 1) == 0 ? 0 : width, (corner & 2) == 0 ? 0 : height, scratchWorld, 0);
            request.view.toScreen(scratchWorld[0], scratchWorld[1], scratchPoint, 0);
            float x = scratchPoint[0] + request.marginX;
            float y = scratchPoint[1] + request.marginY;
            spare = Math.min(spare, Math.min(Math.min(x, request.groundWidth() - x),
                    Math.min(y, request.groundHeight() - y)));
        }
        return spare;
    }
}
