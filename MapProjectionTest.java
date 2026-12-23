package com.car.kitkatlauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

public class MapProjectionTest {

    private static final int W = 480;
    private static final int H = 540;

    /** Góc nhìn dẫn đường trên xe: nghiêng 38 độ, xe ở hai phần ba chiều cao màn hình. */
    private static MapProjection driving(double lat, double lon, float zoom, float bearing) {
        MapProjection p = new MapProjection();
        p.set(lat, lon, zoom, bearing, 38f, W * 0.5f, H * 0.67f, H);
        return p;
    }

    @Test
    public void screenAndWorldAreInverse() {
        Random random = new Random(1);
        double[] world = new double[2];
        float[] screen = new float[2];
        for (int i = 0; i < 5000; i++) {
            MapProjection p = new MapProjection();
            p.set(9 + random.nextDouble() * 14, 103 + random.nextDouble() * 6, 8 + random.nextFloat() * 11,
                    random.nextFloat() * 360, random.nextInt(3) * 19f, W * 0.5f, H * (0.5f + random.nextFloat() * 0.17f), H);
            double x = -80 + random.nextDouble() * (W + 160);
            double y = -80 + random.nextDouble() * (H + 160);
            p.toWorld(x, y, world, 0);
            p.toScreen(world[0], world[1], screen, 0);
            assertEquals(x, screen[0], 0.02);
            assertEquals(y, screen[1], 0.02);
        }
    }

    @Test
    public void theCarStaysAtThePivotAndTheRoadAheadIsUp() {
        MapProjection p = driving(21.0, 105.8, 16.9f, 90f); // đang chạy về hướng đông
        float[] s = new float[2];
        p.toScreen(RouteGeometry.mercatorX(105.8), RouteGeometry.mercatorY(21.0), s, 0);
        assertEquals(W * 0.5f, s[0], 0.01f);
        assertEquals(H * 0.67f, s[1], 0.01f);
        p.toScreen(RouteGeometry.mercatorX(105.803), RouteGeometry.mercatorY(21.0), s, 0);
        assertEquals(W * 0.5f, s[0], 0.5f);
        assertTrue(s[1] < H * 0.67f - 50f);
        assertTrue(p.scaleAt(RouteGeometry.mercatorX(105.803), RouteGeometry.mercatorY(21.0)) < 0.95f);
        p.toScreen(RouteGeometry.mercatorX(105.8), RouteGeometry.mercatorY(20.999), s, 0);
        assertTrue("phía nam nằm bên phải", s[0] > W * 0.5f + 20f);
    }

    /** Ma trận dùng để vẽ ảnh nền phải cho đúng những điểm mà toScreen cho. */
    @Test
    public void theDrawingMatrixAgreesWithToScreen() {
        Random random = new Random(2);
        MapProjection p = driving(16.05, 108.2, 17.3f, 212f);
        float[] m = new float[9];
        p.fillTiltMatrix(58f, 54f, m);
        double rot = Math.toRadians(212);
        float[] s = new float[2];
        for (int i = 0; i < 500; i++) {
            double dx = (random.nextDouble() - 0.5) * 800;
            double dy = (random.nextDouble() - 0.5) * 800;
            double rx = dx * Math.cos(rot) + dy * Math.sin(rot);
            double ry = -dx * Math.sin(rot) + dy * Math.cos(rot);
            double w = m[6] * rx + m[7] * ry + m[8];
            double x = (m[0] * rx + m[1] * ry + m[2]) / w;
            double y = (m[3] * rx + m[4] * ry + m[5]) / w;
            p.toScreen(p.centerX + dx / p.worldSize, p.centerY + dy / p.worldSize, s, 0);
            assertEquals(x - 58, s[0], 0.05);
            assertEquals(y - 54, s[1], 0.05);
        }
    }

    /** Bẻ cong giống hệt android.graphics.Camera mà bản trước dùng: mắt cách max(16 inch, 1,9 lần chiều cao). */
    @Test
    public void tiltLooksTheSameAsBefore() {
        for (int height : new int[]{540, 700, 990}) {
            MapProjection p = new MapProjection();
            p.set(21.0, 105.8, 16f, 0f, 38f, 0f, 0f, height);
            float[] m = new float[9];
            p.fillTiltMatrix(0f, 0f, m);
            double eyePx = Math.max(16.0, height * 1.9 / 72.0) * 72.0;
            assertEquals(Math.cos(Math.toRadians(38)), m[4], 1e-6);
            assertEquals(-Math.sin(Math.toRadians(38)) / eyePx, m[7], 1e-9);
        }
    }

    @Test
    public void latitudeAndLongitudeSurviveTheRoundTrip() {
        for (double lat = 8.5; lat < 23.5; lat += 0.7) {
            assertEquals(lat, MapProjection.latOf(RouteGeometry.mercatorY(lat)), 1e-9);
            assertEquals(105.0 + lat / 10, MapProjection.lonOf(RouteGeometry.mercatorX(105.0 + lat / 10)), 1e-9);
        }
    }

    private static MapScene sceneSeenFrom(MapProjection view) {
        MapScene.Request q = new MapScene.Request();
        q.width = W;
        q.height = H;
        q.marginX = 58;
        q.marginY = 54;
        q.view.copyFrom(view);
        return new MapScene(q, null, java.util.Collections.<MapScene.Marker>emptyList(), 0, false);
    }

    /** Lưới kéo hình phải đặt mọi điểm của bức nền gần đúng chỗ thật, nếu không bản đồ sẽ giật mỗi lần đổi bức nền. */
    @Test
    public void stretchedBackgroundLandsWhereTheRealOneWould() {
        MapScene scene = sceneSeenFrom(driving(21.0, 105.8, 16.9f, 30f));
        MapProjection[] later = {
                driving(21.0003, 105.8002, 16.9f, 30f),  // đi tới chừng 40 m
                driving(21.0001, 105.8, 16.9f, 36f),     // đang cua
                driving(21.0, 105.8, 17.15f, 30f),       // đang phóng to dần
        };
        float[] mesh = MapScene.newMesh();
        double[] world = new double[2];
        float[] real = new float[2];
        for (MapProjection view : later) {
            scene.placeMesh(view, mesh);
            double worst = 0;
            for (int px = 0; px <= W; px += 7) {
                for (int py = 0; py <= H; py += 7) {
                    scene.request.view.toWorld(px, py, world, 0);
                    view.toScreen(world[0], world[1], real, 0);
                    double[] drawn = onMesh(mesh, px + 58, py + 54, scene.request);
                    worst = Math.max(worst, Math.hypot(drawn[0] - real[0], drawn[1] - real[1]));
                }
            }
            assertTrue("lệch " + worst, worst < 0.8);
        }
    }

    /** Chip đồ họa chia mỗi ô lưới thành hai tam giác rồi nội suy thẳng trong từng tam giác. */
    private static double[] onMesh(float[] mesh, double u, double v, MapScene.Request q) {
        double gx = u / q.groundWidth() * MapScene.MESH_COLS;
        double gy = v / q.groundHeight() * MapScene.MESH_ROWS;
        int cx = Math.min(MapScene.MESH_COLS - 1, (int) gx);
        int cy = Math.min(MapScene.MESH_ROWS - 1, (int) gy);
        double fx = gx - cx;
        double fy = gy - cy;
        int a = (cy * (MapScene.MESH_COLS + 1) + cx) * 2;
        int b = a + 2;
        int d = a + (MapScene.MESH_COLS + 1) * 2;
        int c = d + 2;
        double[] out = new double[2];
        for (int k = 0; k < 2; k++) {
            out[k] = fx + fy <= 1.0
                    ? mesh[a + k] + (mesh[b + k] - mesh[a + k]) * fx + (mesh[d + k] - mesh[a + k]) * fy
                    : mesh[c + k] + (mesh[d + k] - mesh[c + k]) * (1 - fx) + (mesh[b + k] - mesh[c + k]) * (1 - fy);
        }
        return out;
    }

    @Test
    public void backgroundKnowsHowMuchRoomIsLeft() {
        MapProjection start = driving(21.0, 105.8, 16.9f, 0f);
        MapScene scene = sceneSeenFrom(start);
        double[] w = new double[2];
        float[] s = new float[2];
        assertEquals(54f, scene.spareEdge(start, W, H, w, s), 0.05f);
        float driven = scene.spareEdge(driving(21.0004, 105.8, 16.9f, 0f), W, H, w, s);
        assertTrue(driven > 0f && driven < 40f);
        assertTrue(scene.spareEdge(driving(21.003, 105.8, 16.9f, 0f), W, H, w, s) < 0f);
        assertTrue(scene.spareEdge(driving(21.0, 105.8, 16.9f, 40f), W, H, w, s) < 0f);
        assertTrue(start.looksLike(driving(21.0, 105.8, 16.9f, 0f)));
        assertFalse(start.looksLike(driving(21.0, 105.8, 16.9f, 1f)));
        assertTrue(driving(21.0, 105.8, 16.9f, 359.99f).looksLike(driving(21.0, 105.8, 16.9f, 0.01f)));
    }

    @Test
    public void tilesOutsideTheViewAreSkippedAndNoneInsideAre() {
        Random random = new Random(4);
        double[] world = new double[2];
        int skipped = 0;
        int total = 0;
        for (int round = 0; round < 60; round++) {
            MapProjection p = driving(21.0, 105.8, 16.9f, random.nextFloat() * 360f);
            VisibleArea area = new VisibleArea();
            for (int corner = 0; corner < 4; corner++) {
                p.toWorld((corner & 1) == 0 ? 0 : W, (corner & 2) == 0 ? 0 : H, world, 0);
                area.setCorner(corner, (world[0] - p.centerX) * p.worldSize, (world[1] - p.centerY) * p.worldSize);
            }
            area.close();
            double size = 200;
            for (double x = Math.floor(area.minX / size) * size; x <= area.maxX; x += size) {
                for (double y = Math.floor(area.minY / size) * size; y <= area.maxY; y += size) {
                    total++;
                    boolean misses = area.misses(x, y, x + size, y + size);
                    if (misses) skipped++;
                    if (misses) assertFalse("bỏ nhầm ô đang thấy", hasVisiblePoint(p, x, y, size));
                }
            }
        }
        assertTrue("bỏ được " + skipped + "/" + total, skipped > total / 6);
    }

    private static boolean hasVisiblePoint(MapProjection p, double x, double y, double size) {
        float[] s = new float[2];
        for (int i = 0; i <= 10; i++) {
            for (int j = 0; j <= 10; j++) {
                p.toScreen(p.centerX + (x + size * i / 10) / p.worldSize, p.centerY + (y + size * j / 10) / p.worldSize, s, 0);
                if (s[0] > 0.5f && s[0] < W - 0.5f && s[1] > 0.5f && s[1] < H - 0.5f) return true;
            }
        }
        return false;
    }

    @Test
    public void movingThingsShareOneBeat() {
        assertEquals(45L, FramePacer.delayFrom(900L, 45L));
        assertEquals(1L, FramePacer.delayFrom(944L, 45L));
        assertEquals(FramePacer.delayFrom(1003L, 45L) - 7L, FramePacer.delayFrom(1010L, 45L));
    }
}
