package com.car.kitkatlauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class RouteGeometryTest {

    private static final class Pen implements RouteGeometry.PathSink {
        final List<double[]> strokes = new ArrayList<>(); // x0, y0, x1, y1
        double x;
        double y;

        @Override
        public void moveTo(float px, float py) {
            x = px;
            y = py;
        }

        @Override
        public void lineTo(float px, float py) {
            strokes.add(new double[]{x, y, px, py});
            x = px;
            y = py;
        }

        double length() {
            double sum = 0.0;
            for (double[] s : strokes) sum += Math.hypot(s[2] - s[0], s[3] - s[1]);
            return sum;
        }
    }

    /** Đường ngoằn ngoèo từ Hà Nội về phía nam, {@code n} điểm cách nhau vài chục mét. */
    private static double[][] windingRoad(int n, long seed) {
        Random random = new Random(seed);
        double[] lats = new double[n];
        double[] lons = new double[n];
        double lat = 21.0285;
        double lon = 105.8542;
        double heading = Math.PI;
        for (int i = 0; i < n; i++) {
            lats[i] = lat;
            lons[i] = lon;
            heading += (random.nextDouble() - 0.5) * 0.6;
            double step = 0.0002 + random.nextDouble() * 0.0006;
            lat += Math.cos(heading) * step;
            lon += Math.sin(heading) * step;
        }
        return new double[][]{lats, lons};
    }

    private static double haversine(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * 6371000.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    @Test
    public void shortDistanceFormulaAgreesWithTheSphere() {
        Random random = new Random(3);
        for (int i = 0; i < 20_000; i++) {
            double lat = 8.0 + random.nextDouble() * 16.0;
            double lon = 102.0 + random.nextDouble() * 8.0;
            double scale = Math.pow(10, -6 + random.nextDouble() * 5.6);
            double lat2 = lat + (random.nextDouble() - 0.5) * scale;
            double lon2 = lon + (random.nextDouble() - 0.5) * scale;
            double exact = haversine(lat, lon, lat2, lon2);
            assertEquals(exact, RouteResolver.distanceMeters(lat, lon, lat2, lon2), exact * 1e-5 + 1e-4);
        }
    }

    @Test
    public void remainingDistanceMatchesTheSumOfAllSegments() {
        double[][] road = windingRoad(5000, 1);
        RouteGeometry g = new RouteGeometry(road[0], road[1]);
        double sum = 0.0;
        for (int i = road[0].length - 2; i >= 0; i--) {
            sum += haversine(road[0][i], road[1][i], road[0][i + 1], road[1][i + 1]);
            assertEquals(sum, g.remainingM[i], sum * 1e-4 + 0.01);
        }
    }

    @Test
    public void carPositionIsTheSameWithAndWithoutThePreparedTable() {
        double[][] road = windingRoad(3000, 2);
        RouteResolver.RouteData route = new RouteResolver.RouteData(
                "", "", "", "", road[0][0], road[1][0], Double.NaN, Double.NaN, false,
                road[0][2999], road[1][2999], 1000, 100, road[0], road[1], new ArrayList<>());
        Random random = new Random(5);
        for (int i = 0; i < 200; i++) {
            int at = random.nextInt(2999);
            double lat = road[0][at] + (random.nextDouble() - 0.5) * 0.0004;
            double lon = road[1][at] + (random.nextDouble() - 0.5) * 0.0004;
            RouteResolver.PolylineProjection slow = RouteResolver.projectOntoPolylineFast(lat, lon, road[0], road[1], at);
            RouteResolver.PolylineProjection fast = RouteResolver.projectOntoRoute(route, lat, lon, at);
            assertEquals(slow.segIndex, fast.segIndex);
            assertEquals(slow.distanceMeters, fast.distanceMeters, 1e-9);
            assertEquals(slow.remainingAlongRouteMeters, fast.remainingAlongRouteMeters,
                    slow.remainingAlongRouteMeters * 1e-4 + 0.05);
        }
    }

    @Test
    public void nearestSegmentAgreesWithTheProjection() {
        double[][] road = windingRoad(2000, 4);
        RouteGeometry g = new RouteGeometry(road[0], road[1]);
        Random random = new Random(6);
        double[] dist = new double[1];
        for (int i = 0; i < 200; i++) {
            double lat = road[0][random.nextInt(2000)] + (random.nextDouble() - 0.5) * 0.02;
            double lon = road[1][random.nextInt(2000)] + (random.nextDouble() - 0.5) * 0.02;
            RouteResolver.PolylineProjection expected =
                    RouteResolver.projectOntoPolyline(lat, lon, road[0], road[1], 0, 1999);
            g.nearestSegment(lat, lon, 0, 1998, dist);
            assertEquals(expected.distanceMeters, dist[0], expected.distanceMeters * 0.004 + 0.5);
            assertEquals(dist[0], g.distanceMetersTo(lat, lon), 1e-9);
            double rough = g.roughDistanceMetersTo(lat, lon, 2000);
            assertTrue(rough >= dist[0] - 1e-6 && rough <= dist[0] + 90.0);
        }
    }

    @Test
    public void clippedRouteKeepsExactlyTheVisiblePart() {
        double[][] road = windingRoad(4000, 7);
        RouteGeometry g = new RouteGeometry(road[0], road[1]);
        Random random = new Random(8);
        int framesWithRoute = 0;
        for (int frame = 0; frame < 60; frame++) {
            int at = random.nextInt(4000);
            double worldSize = 256.0 * Math.pow(2.0, 9.0 + random.nextDouble() * 9.0);
            float rot = random.nextFloat() * 360f;
            RouteGeometry.Viewport view = new RouteGeometry.Viewport();
            view.set(worldSize, g.x[at] * worldSize, g.y[at] * worldSize, rot, -1380f, 1380f, -930f, 390f);
            Pen pen = new Pen();
            g.clipTo(view, 0, 3999, 0.0, pen);

            // Tính lại không chia cụm, không bỏ qua gì: cắt từng đoạn bằng cách lấy mẫu dày.
            double visible = 0.0;
            double rad = Math.toRadians(rot);
            for (int i = 0; i < 3999; i++) {
                double[] a = rotated(g, i, worldSize, view, rad);
                double[] b = rotated(g, i + 1, worldSize, view, rad);
                double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
                int inside = 0;
                for (int k = 0; k < 50; k++) {
                    double t = (k + 0.5) / 50.0;
                    double x = a[0] + (b[0] - a[0]) * t;
                    double y = a[1] + (b[1] - a[1]) * t;
                    if (x >= -1380 && x <= 1380 && y >= -930 && y <= 390) inside++;
                }
                visible += len * inside / 50.0;
            }
            assertEquals(visible, pen.length(), visible * 0.02 + 6.0);
            for (double[] s : pen.strokes) {
                assertTrue(s[0] >= -1380.5 && s[0] <= 1380.5 && s[2] >= -1380.5 && s[2] <= 1380.5);
                assertTrue(s[1] >= -930.5 && s[1] <= 390.5 && s[3] >= -930.5 && s[3] <= 390.5);
            }
            if (!pen.strokes.isEmpty()) framesWithRoute++;
        }
        assertEquals(60, framesWithRoute);
    }

    private static double[] rotated(RouteGeometry g, int i, double worldSize, RouteGeometry.Viewport view, double rad) {
        double wx = g.x[i] * worldSize - view.centerPxX;
        double wy = g.y[i] * worldSize - view.centerPxY;
        return new double[]{wx * Math.cos(rad) + wy * Math.sin(rad), -wx * Math.sin(rad) + wy * Math.cos(rad)};
    }

    @Test
    public void chevronsStayOnTheRoadWhileTheCarMovesAlong() {
        double[][] road = windingRoad(3000, 9);
        RouteGeometry g = new RouteGeometry(road[0], road[1]);
        double worldSize = 256.0 * Math.pow(2.0, 17.0);
        RouteGeometry.Viewport view = new RouteGeometry.Viewport();
        view.set(worldSize, g.x[1500] * worldSize, g.y[1500] * worldSize, 0f, -1380f, 1380f, -930f, 390f);
        Pen before = new Pen();
        Pen after = new Pen();
        g.chevronsTo(view, 1500, 2999, 60.0, 8f, before);
        g.chevronsTo(view, 1502, 2999, 60.0, 8f, after);
        assertTrue(before.strokes.size() >= 4);
        int same = 0;
        for (double[] s : after.strokes) {
            for (double[] t : before.strokes) {
                if (Math.hypot(s[0] - t[0], s[1] - t[1]) < 0.01) {
                    same++;
                    break;
                }
            }
        }
        assertEquals(after.strokes.size(), same);
        for (double[] s : before.strokes) {
            assertTrue(Math.abs(s[0]) <= 1380.0 && s[1] >= -930.0 && s[1] <= 390.0);
        }
    }

    @Test
    public void emptyAndTinyRoutesAreHarmless() {
        RouteGeometry none = new RouteGeometry(null, null);
        RouteGeometry one = new RouteGeometry(new double[]{21.0}, new double[]{105.0});
        RouteGeometry.Viewport view = new RouteGeometry.Viewport();
        view.set(1 << 20, 0, 0, 30f, -100f, 100f, -100f, 100f);
        Pen pen = new Pen();
        none.clipTo(view, 0, -1, 2.0, pen);
        one.clipTo(view, 0, 0, 2.0, pen);
        one.chevronsTo(view, 0, 0, 10.0, 4f, pen);
        assertTrue(pen.strokes.isEmpty());
        assertEquals(Double.MAX_VALUE, none.distanceMetersTo(21.0, 105.0), 0.0);
        assertEquals(0.0, one.distanceMetersTo(21.0, 105.0), 0.01);
    }

    /** Xem cả lộ trình dài: bỏ bớt điểm chen chúc nhưng nét vẽ không lệch quá vài điểm ảnh và không đứt đoạn. */
    @Test
    public void crowdedPointsAreSkippedWithoutMovingTheLine() {
        double[][] road = windingRoad(4000, 11);
        RouteGeometry g = new RouteGeometry(road[0], road[1]);
        double worldSize = 256.0 * Math.pow(2.0, 9.5);
        RouteGeometry.Viewport view = new RouteGeometry.Viewport();
        view.set(worldSize, g.x[2000] * worldSize, g.y[2000] * worldSize, 25f, -600f, 600f, -600f, 600f);
        Pen all = new Pen();
        g.clipTo(view, 0, 3999, 0.0, all);
        Pen few = new Pen();
        g.clipTo(view, 0, 3999, 2.2, few);
        assertTrue("còn " + few.strokes.size() + " trên " + all.strokes.size(),
                few.strokes.size() * 3 < all.strokes.size());

        double[] first = all.strokes.get(0);
        double[] last = all.strokes.get(all.strokes.size() - 1);
        assertEquals(first[0], few.strokes.get(0)[0], 1e-3);
        assertEquals(last[2], few.strokes.get(few.strokes.size() - 1)[2], 1e-3);
        assertEquals(last[3], few.strokes.get(few.strokes.size() - 1)[3], 1e-3);
        for (int i = 1; i < few.strokes.size(); i++) {
            assertEquals(few.strokes.get(i - 1)[2], few.strokes.get(i)[0], 1e-3);
            assertEquals(few.strokes.get(i - 1)[3], few.strokes.get(i)[1], 1e-3);
        }
        for (double[] s : all.strokes) {
            double nearest = Double.MAX_VALUE;
            for (double[] f : few.strokes) nearest = Math.min(nearest, distanceToStroke(s[2], s[3], f));
            assertTrue("lệch " + nearest, nearest < 2.3);
        }
    }

    private static double distanceToStroke(double px, double py, double[] s) {
        double dx = s[2] - s[0];
        double dy = s[3] - s[1];
        double len2 = dx * dx + dy * dy;
        double t = len2 > 0 ? Math.max(0, Math.min(1, ((px - s[0]) * dx + (py - s[1]) * dy) / len2)) : 0;
        return Math.hypot(px - s[0] - dx * t, py - s[1] - dy * t);
    }
}
