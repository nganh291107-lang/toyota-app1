package com.car.kitkatlauncher;

import org.junit.Test;

import java.util.Collections;
import java.util.Locale;
import java.util.Random;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Chạy thử cả chuyến đi trên máy tính và đếm xem đầu xe phải vẽ lại bức nền bản đồ bao nhiêu lần. */
public class GroundPlannerTest {

    /** Khung bản đồ trên màn hình xe 1024x600 khi chia đôi với nhạc. */
    private static final int W = 470;
    private static final int H = 540;

    /** Xe chạy theo từng khúc: độ dài (m), góc rẽ (độ) và tốc độ (km/h). */
    static final class Drive {
        double x = 105.83 / 360 + 0.5;
        double y = RouteGeometry.mercatorY(21.02);
        double bearing;
        double speed = 40;
        double leftM = 300;
        double turnLeftDeg;
        double turnRadiusM = 12;
        final Random random;
        final boolean city;

        Drive(boolean city, long seed) {
            this.city = city;
            random = new Random(seed);
        }

        void advance(double seconds) {
            double v = speed / 3.6 * seconds;
            if (turnLeftDeg != 0) {
                double step = Math.toDegrees(v / turnRadiusM) * Math.signum(turnLeftDeg);
                if (Math.abs(step) >= Math.abs(turnLeftDeg)) step = turnLeftDeg;
                turnLeftDeg -= step;
                bearing += step;
                if (turnLeftDeg == 0) {
                    leftM = city ? 150 + random.nextInt(400) : 500 + random.nextInt(2500);
                    speed = city ? 35 + random.nextInt(20) : 70 + random.nextInt(20);
                }
            } else {
                leftM -= v;
                if (leftM <= 0) {
                    turnLeftDeg = city ? (random.nextBoolean() ? 90 : -90) : random.nextInt(80) - 40;
                    turnRadiusM = city ? 12 : 250;
                    if (city) speed = 20;
                    if (turnLeftDeg == 0) turnLeftDeg = 1;
                }
            }
            double u = v / RouteGeometry.metersPerUnit(MapProjection.latOf(y));
            x += Math.sin(Math.toRadians(bearing)) * u;
            y -= Math.cos(Math.toRadians(bearing)) * u;
        }

        /** Sắp rẽ hoặc vừa rẽ xong thì bản đồ phóng to. */
        boolean nearTurn() {
            return turnLeftDeg != 0 || leftM < 220;
        }
    }

    static final class Result {
        final int[] renders = new int[GroundPlanner.REASONS.length];
        int total;
        int frames;
        int exposed;
        float worstGap;
        double seconds;

        double perSecond() {
            return total / seconds;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder(String.format(Locale.US, "%.2f lần/giây, hở mép %.2f%% khung hình (nặng nhất %.0f px):",
                    perSecond(), exposed * 100.0 / frames, -worstGap));
            for (int i = 0; i < renders.length; i++) sb.append(' ').append(GroundPlanner.REASONS[i]).append(' ').append(renders[i]);
            return sb.toString();
        }
    }

    static Result drive(boolean city, long seed, int seconds, long frameMs, long costMs) {
        Drive car = new Drive(city, seed);
        Random random = new Random(seed + 100);
        GroundPlanner planner = new GroundPlanner();
        MapScene scene = null;
        MapScene rendering = null;
        long readyAt = 0;
        double fromX = car.x, fromY = car.y, toX = car.x, toY = car.y;
        float fromB = 0, toB = 0;
        long glideStart = 0, glideLength = 0, lastFix = 0, nextFix = 1000;
        float zoom = 16.9f;
        MapProjection shown = new MapProjection();
        Result out = new Result();
        out.seconds = seconds;
        double[] world = new double[2];
        float[] point = new float[2];
        for (long now = 1000; now < 1000 + seconds * 1000L; now += frameMs) {
            car.advance(frameMs / 1000.0);
            float t = glideLength == 0 ? 1f : Math.min(1f, (now - glideStart) / (float) glideLength);
            double x = fromX + (toX - fromX) * t;
            double y = fromY + (toY - fromY) * t;
            float b = RouteResolver.lerpAngleDeg(fromB, toB, t * t * (3 - 2 * t));
            if (now >= nextFix) {
                glideLength = RouteResolver.computeGlideDurationMs(now - lastFix, 10, (float) car.speed);
                lastFix = now;
                fromX = x;
                fromY = y;
                fromB = b;
                toX = car.x;
                toY = car.y;
                toB = RouteResolver.normalizeDeg((float) car.bearing);
                glideStart = now;
                nextFix = now + 1000 + random.nextInt(120) - 40;
                t = 0;
            }
            float target = car.nearTurn() ? 18.2f : 16.9f;
            boolean easing = Math.abs(target - zoom) > 0.025f;
            float before = zoom;
            zoom = easing ? zoom + (target - zoom) * (1f - (float) Math.exp(-frameMs / 260.0)) : target;
            if (target < before) zoom = Math.min(before, GroundPlanner.holdZoom(zoom, scene));
            aim(shown, x, y, zoom, b);
            if (rendering != null && now >= readyAt) {
                scene = rendering;
                rendering = null;
                planner.finished(scene, costMs, now);
            }
            boolean moving = t < 1f || easing;
            if (rendering == null) {
                long due = planner.due(scene, shown, W, H, 1, moving, false, false, false, now);
                if (now >= due) {
                    out.total++;
                    out.renders[planner.reason]++;
                    planner.started(now);
                    MapScene.Request q = new MapScene.Request();
                    q.width = W;
                    q.height = H;
                    q.marginX = GroundPlanner.marginX(W);
                    q.marginY = GroundPlanner.marginY(H);
                    q.contentVersion = 1;
                    long ahead = now + planner.untilVisible();
                    float ta = glideLength == 0 ? 1f : Math.min(1f, (ahead - glideStart) / (float) glideLength);
                    aim(q.view, fromX + (toX - fromX) * ta, fromY + (toY - fromY) * ta,
                            GroundPlanner.zoomToDraw(zoom, target, planner.untilVisible()),
                            RouteResolver.lerpAngleDeg(fromB, toB, ta * ta * (3 - 2 * ta)));
                    rendering = new MapScene(q, null, Collections.<MapScene.Marker>emptyList(), 0, false);
                    readyAt = now + costMs + 20;
                }
            }
            if (scene != null) {
                float spare = scene.spareEdge(shown, W, H, world, point);
                out.frames++;
                if (spare < 0) out.exposed++;
                out.worstGap = Math.min(out.worstGap, spare);
            }
        }
        return out;
    }

    private static void aim(MapProjection p, double x, double y, float zoom, float bearing) {
        p.set(MapProjection.latOf(y), MapProjection.lonOf(x), zoom, bearing, 38f, W * 0.5f, H * 0.67f, H);
    }

    /** Bản 2.11 vẽ lại nền ở mọi khung hình, 18 lần mỗi giây. */
    @Test
    public void drivingNeedsFewBackgroundRedraws() {
        for (long costMs : new long[]{20, 150, 250}) {
            Result city = drive(true, 3, 600, 45, costMs);
            Result highway = drive(false, 4, 600, 45, costMs);
            String all = "mỗi lần vẽ " + costMs + " ms\nphố: " + city + "\nđường lớn: " + highway;
            assertTrue(all, city.perSecond() < 0.7 && highway.perSecond() < 0.3);
            assertTrue(all, city.exposed < city.frames * 0.012 && highway.exposed < highway.frames * 0.004);
        }
    }

    private static MapScene still(MapProjection view, long content, boolean missing) {
        MapScene.Request q = new MapScene.Request();
        q.width = W;
        q.height = H;
        q.marginX = GroundPlanner.marginX(W);
        q.marginY = GroundPlanner.marginY(H);
        q.contentVersion = content;
        q.view.copyFrom(view);
        return new MapScene(q, null, Collections.<MapScene.Marker>emptyList(), 0, missing);
    }

    @Test
    public void aParkedCarCostsNothing() {
        MapProjection view = new MapProjection();
        aim(view, 0.79, 0.44, 16.9f, 30f);
        GroundPlanner planner = new GroundPlanner();
        MapScene scene = still(view, 1, false);
        planner.started(1000);
        planner.finished(scene, 150, 1150);
        for (long now = 1150; now < 600_000; now += 500) {
            assertEquals(GroundPlanner.NEVER, planner.due(scene, view, W, H, 1, false, false, false, false, now));
        }
        long due = planner.due(scene, view, W, H, 2, false, false, false, false, 600_000);
        assertEquals(GroundPlanner.CONTENT, planner.reason);
        assertTrue("có dữ liệu mới thì vẽ ngay", due <= 600_000);
    }

    @Test
    public void missingTilesAreRetriedLessAndLessOften() {
        MapProjection view = new MapProjection();
        aim(view, 0.79, 0.44, 16.9f, 30f);
        GroundPlanner planner = new GroundPlanner();
        MapScene scene = still(view, 1, true);
        long now = 0;
        long[] waits = new long[5];
        for (int i = 0; i < waits.length; i++) {
            planner.started(now);
            now += 150;
            planner.finished(scene, 150, now);
            long due = planner.due(scene, view, W, H, 1, false, false, false, false, now);
            assertEquals(GroundPlanner.RETRY, planner.reason);
            waits[i] = due - now;
            now = due;
        }
        assertArrayEquals(new long[]{3_000, 6_000, 12_000, 24_000, 24_000}, waits);
    }

    /** Buông tay sau khi kéo: nhãn bị bỏ bớt lúc kéo phải hiện lại gần như ngay. */
    @Test
    public void detailsComeBackRightAfterTheFingerLifts() {
        MapProjection view = new MapProjection();
        aim(view, 0.79, 0.44, 15f, 0f);
        GroundPlanner planner = new GroundPlanner();
        MapScene scene = still(view, 1, false);
        scene.request.moving = true;
        planner.started(0);
        planner.finished(scene, 30, 30);
        assertTrue("còn đang kéo thì chưa vẽ nhãn", planner.due(scene, view, W, H, 1, true, true, false, false, 1000) > 1000);
        long due = planner.due(scene, view, W, H, 1, false, true, false, false, 1020);
        assertEquals(GroundPlanner.SETTLE, planner.reason);
        assertTrue(due > 1000 && due <= 1100);
    }
}
