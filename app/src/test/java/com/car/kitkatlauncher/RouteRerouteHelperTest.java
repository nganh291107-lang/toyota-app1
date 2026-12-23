package com.car.kitkatlauncher;

import org.junit.Assert;
import org.junit.Test;

import java.util.Collections;

public class RouteRerouteHelperTest {

    @Test
    public void testProjectOntoLongSegmentAvoidsVertexFalseOffRoute() {
        // 5km North-South straight segment (approx 21.000 to 21.045 at lon 105.850)
        double[] lats = new double[]{21.000, 21.045};
        double[] lons = new double[]{105.850, 105.850};

        // Car strictly centered on middle of the 5km highway segment (2.5km from each vertex)
        RouteResolver.PolylineProjection onRoad =
                RouteResolver.projectOntoPolyline(21.0225, 105.850, lats, lons, 0, 1);
        Assert.assertEquals(0, onRoad.segIndex);
        Assert.assertTrue("Center of straight segment must be < 2m off", onRoad.distanceMeters < 2.0);
        Assert.assertTrue("Remaining dist should be ~2500m", onRoad.remainingAlongRouteMeters > 2300.0);

        // Car turns 90m east onto a parallel street
        double eastDeg = 90.0 / (111320.0 * Math.cos(Math.toRadians(21.0225)));
        RouteResolver.PolylineProjection offRoad =
                RouteResolver.projectOntoPolyline(21.0225, 105.850 + eastDeg, lats, lons, 0, 1);
        Assert.assertTrue("Expected ~90m off-route, got " + offRoad.distanceMeters,
                offRoad.distanceMeters > 82.0 && offRoad.distanceMeters < 98.0);
    }

    @Test
    public void testPickRejoinAnchorAheadOnLongAndShortRoutes() {
        double[] longLats = new double[]{21.000, 21.025, 21.060};
        double[] longLons = new double[]{105.850, 105.850, 105.850};
        RouteResolver.RouteData longRoute = new RouteResolver.RouteData(
                "A", "B", "", "CT07",
                21.000, 105.850, Double.NaN, Double.NaN, false, 21.060, 105.850,
                6600.0, 360.0, longLats, longLons, Collections.emptyList());

        double[] anchor = RouteResolver.pickRejoinAnchorOnRoute(longRoute, 0, 180.0);
        Assert.assertNotNull("Long route should yield forward rejoin anchor", anchor);
        double distFromStart = RouteResolver.distanceMeters(21.000, 105.850, anchor[0], anchor[1]);
        Assert.assertTrue("Rejoin anchor should be ~950m ahead, got " + distFromStart,
                distFromStart >= 900.0 && distFromStart <= 1100.0);

        // Near destination (< 1100m remaining) should return null so reroute goes direct to dest
        double[] shortLats = new double[]{21.055, 21.060};
        double[] shortLons = new double[]{105.850, 105.850};
        RouteResolver.RouteData shortRoute = new RouteResolver.RouteData(
                "A", "B", "", "",
                21.055, 105.850, Double.NaN, Double.NaN, false, 21.060, 105.850,
                555.0, 45.0, shortLats, shortLons, Collections.emptyList());
        Assert.assertNull(RouteResolver.pickRejoinAnchorOnRoute(shortRoute, 0, 120.0));
    }

    @Test
    public void testFastTurnOffRouteDetectionAndSlidingProjection() {
        double[] lats = new double[100];
        double[] lons = new double[100];
        for (int i = 0; i < 100; i++) {
            lats[i] = 21.000 + i * 0.001;
            lons[i] = 105.850;
        }
        // Moving along middle of route near idx=50
        RouteResolver.PolylineProjection hintProj =
                RouteResolver.projectOntoPolylineFast(21.0504, 105.850, lats, lons, 48);
        Assert.assertEquals(50, hintProj.segIndex);
        Assert.assertTrue(hintProj.distanceMeters < 5.0);

        // Moving far east (off-route > 45m) automatically falls back and measures true perpendicular distance
        double east120m = 120.0 / (111320.0 * Math.cos(Math.toRadians(21.050)));
        RouteResolver.PolylineProjection offProj =
                RouteResolver.projectOntoPolylineFast(21.050, 105.850 + east120m, lats, lons, 10);
        Assert.assertTrue(offProj.distanceMeters > 110.0 && offProj.distanceMeters < 130.0);

        // Turning 90 degrees onto cross street C tightens threshold vs parallel jitter
        float turnAngle = RouteResolver.angularDiffDeg(90f, 0f);
        Assert.assertEquals(90f, turnAngle, 0.01f);
        double tight = RouteResolver.computeEffectiveOffRouteThresholdMeters(44.0, 20, turnAngle);
        double parallel = RouteResolver.computeEffectiveOffRouteThresholdMeters(44.0, 20, 8f);
        Assert.assertEquals(32.0, tight, 0.01);
        Assert.assertEquals(44.0, parallel, 0.01);

        // Diverging 36m for 1.6s onto cross street C triggers immediate auto-reroute
        Assert.assertTrue(RouteResolver.shouldTriggerAutoReroute(
                true, false, 36.0, tight, 44.0, 22.0, 1600L, 2, 20, 6000L, 5500L, 900.0, false));
        // Brief GPS spike (< 1500ms, 1 fix) does NOT false-trigger reroute
        Assert.assertFalse(RouteResolver.shouldTriggerAutoReroute(
                true, false, 36.0, tight, 44.0, 22.0, 400L, 1, 20, 6000L, 5500L, 900.0, false));
        // Failed previous attempt recovers faster via 2.8s cooldown
        Assert.assertTrue(RouteResolver.shouldTriggerAutoReroute(
                true, false, 52.0, 44.0, 44.0, 30.0, 1800L, 3, 25, 3000L, 2800L, 900.0, false));
    }

    @Test
    public void testSmoothMapGlideAngleAndDurationHelpers() {
        // Shortest wrap-around across 350 -> 10 passes through 0 degrees, not 180 degrees
        Assert.assertEquals(0f, RouteResolver.lerpAngleDeg(350f, 10f, 0.5f), 0.1f);
        Assert.assertEquals(350f, RouteResolver.lerpAngleDeg(10f, 330f, 0.5f), 0.1f);
        // 1Hz GPS (1000ms interval) glides smoothly (~960ms) while huge jumps snap immediately (0ms)
        long dur1Hz = RouteResolver.computeGlideDurationMs(1000L, 14.0, 50f);
        Assert.assertTrue("Expected ~960ms glide for 1Hz GPS, got " + dur1Hz, dur1Hz >= 900L && dur1Hz <= 1050L);
        Assert.assertEquals(0L, RouteResolver.computeGlideDurationMs(1000L, 500.0, 50f));
    }
}
