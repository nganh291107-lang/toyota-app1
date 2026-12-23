package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TripTelemetryTrackerTest {

    @Test
    public void initialFormattedStringsMatchVietnameseCommaStyle() {
        TripTelemetryTracker tracker = new TripTelemetryTracker();
        assertEquals("0,0 km", tracker.getFormattedTripDistance());
        assertEquals("0,0 km", tracker.getFormattedTodayDistance());
        assertEquals("0:00", tracker.getFormattedDriveTime());
        assertEquals("—", tracker.getFormattedAverageSpeed());
    }

    @Test
    public void accumulatesDistanceTimeAverageSpeedAndRollsOverDay() {
        TripTelemetryTracker tracker = new TripTelemetryTracker();
        double lat = 21.028500;
        double lon = 105.854200;

        // ~15 m/s northbound (~54 km/h): 0.000135 deg latitude per second ~= 15.0 m
        long t = 1_000_000L;
        tracker.onGpsSample(lat, lon, 54, t, "2026-12-14");
        for (int i = 1; i <= 65; i++) {
            lat += 0.000135;
            t += 1_000L;
            tracker.onGpsSample(lat, lon, 54, t, "2026-12-14");
        }

        assertEquals(65L, tracker.getDriveSeconds());
        assertEquals("0:01", tracker.getFormattedDriveTime());
        assertTrue(tracker.getTripDistanceMeters() > 950.0 && tracker.getTripDistanceMeters() < 1020.0);
        assertEquals("1,0 km", tracker.getFormattedTripDistance());
        assertEquals("1,0 km", tracker.getFormattedTodayDistance());
        int avg = tracker.getAverageSpeedKmh();
        assertTrue("Expected ~54 km/h, got " + avg, avg >= 50 && avg <= 58);

        // Next calendar day resets HÔM NAY without wiping CHUYẾN ĐI or LÁI XE
        lat += 0.000135;
        t += 1_000L;
        tracker.onGpsSample(lat, lon, 54, t, "2026-12-15");
        assertTrue(tracker.getTodayDistanceMeters() < 30.0);
        assertTrue(tracker.getTripDistanceMeters() > 950.0);
    }

    @Test
    public void ignoresStationaryJitterAndResetButtonsAreIndependent() {
        TripTelemetryTracker tracker = new TripTelemetryTracker();
        long t = 5_000_000L;
        tracker.onGpsSample(10.7769, 106.7009, 0, t, "2026-12-14");
        // Small 1m stationary GPS jitter at speed 0 should be ignored
        tracker.onGpsSample(10.776909, 106.7009, 0, t + 1000L, "2026-12-14");
        assertEquals(0L, tracker.getDriveSeconds());
        assertEquals(0.0, tracker.getTripDistanceMeters(), 0.001);

        // Drive ~500m over 40s
        double simLat = 10.7769;
        for (int i = 1; i <= 40; i++) {
            simLat += 0.0001125; // ~12.5m/s = 45 km/h
            tracker.onSimulatedSample(simLat, 106.7009, 45, t + i * 1000L, "2026-12-14");
        }
        assertEquals("0,5 km", tracker.getFormattedTripDistance());

        tracker.resetAverageSpeed();
        assertEquals("—", tracker.getFormattedAverageSpeed());
        assertEquals("0,5 km", tracker.getFormattedTripDistance());

        tracker.resetTripDistance();
        assertEquals("0,0 km", tracker.getFormattedTripDistance());
        assertEquals("0,5 km", tracker.getFormattedTodayDistance());

        tracker.resetTodayDistance();
        assertEquals("0,0 km", tracker.getFormattedTodayDistance());

        tracker.resetDriveTime();
        assertEquals("0:00", tracker.getFormattedDriveTime());
    }

    @Test
    public void gpsSpeedOffsetPreservesZeroStopAndClampsMovingValues() {
        assertEquals(0, TripTelemetryTracker.adjustSpeedWithOffset(0, 8));
        assertEquals(0, TripTelemetryTracker.adjustSpeedWithOffset(0, -5));
        assertEquals(50, TripTelemetryTracker.adjustSpeedWithOffset(47, 3));
        assertEquals(42, TripTelemetryTracker.adjustSpeedWithOffset(47, -5));
        assertEquals(0, TripTelemetryTracker.adjustSpeedWithOffset(3, -10));
        assertEquals(30, TripTelemetryTracker.clampGpsSpeedOffset(99));
        assertEquals(-30, TripTelemetryTracker.clampGpsSpeedOffset(-99));
        assertEquals("+4 km/h", TripTelemetryTracker.formatSpeedOffset(4));
        assertEquals("0 km/h", TripTelemetryTracker.formatSpeedOffset(0));
        assertEquals("-3 km/h", TripTelemetryTracker.formatSpeedOffset(-3));
    }
}
