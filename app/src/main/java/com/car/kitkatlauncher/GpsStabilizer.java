package com.car.kitkatlauncher;

import android.location.Location;

/**
 * Shared automotive GPS signal stabilizer for low-cost car head units (API 16+).
 * Filters (0,0) spikes & coarse accuracy jumps, applies 0-3 km/h stop deadband,
 * prevents red-light heading-up spin, calculates fallback speed/bearing if HAL omits them,
 * and tracks signal timeout for tunnel / weak reception detection.
 */
public final class GpsStabilizer {

    public volatile boolean hasFix = false;
    public volatile double lat = 0.0;
    public volatile double lon = 0.0;
    public volatile float bearingDeg = 0f;
    public volatile int speedKmh = 0;
    public volatile float accuracyMeters = 999f;
    public volatile long lastFixWallMs = 0L;
    public volatile String lastProviderName = "";
    public volatile boolean lagReductionEnabled = true;
    public volatile boolean denoiseEnabled = true;

    private double smoothedSpeedKmh = 0.0;

    public void setFilterOptions(boolean lagReduction, boolean denoise) {
        this.lagReductionEnabled = lagReduction;
        this.denoiseEnabled = denoise;
    }

    public boolean acceptSeed(Location loc) {
        if (loc == null) return false;
        double nLat = loc.getLatitude();
        double nLon = loc.getLongitude();
        if (!isValidCoord(nLat, nLon)) return false;
        lat = nLat;
        lon = nLon;
        if (loc.hasBearing()) bearingDeg = loc.getBearing();
        if (loc.hasAccuracy()) accuracyMeters = loc.getAccuracy();
        if (loc.getProvider() != null) lastProviderName = loc.getProvider();
        hasFix = true;
        // Mark timestamp slightly stale so live indicator waits for an active satellite tick
        lastFixWallMs = System.currentTimeMillis() - 3000L;
        return true;
    }

    public boolean acceptLiveFix(Location loc) {
        if (loc == null) return false;
        return acceptRawSample(
                loc.getLatitude(),
                loc.getLongitude(),
                loc.hasAccuracy() ? loc.getAccuracy() : 25f,
                loc.hasSpeed() ? loc.getSpeed() : -1f,
                loc.hasBearing(),
                loc.getBearing(),
                loc.getProvider(),
                System.currentTimeMillis());
    }

    boolean acceptRawSample(
            double nLat,
            double nLon,
            float acc,
            float speedMps,
            boolean hasBearing,
            float bearingVal,
            String provider,
            long now) {
        if (!isValidCoord(nLat, nLon)) return false;

        if (denoiseEnabled && acc > 100f && hasFix && accuracyMeters < 50f && (now - lastFixWallMs) < 15000L) {
            // Reject sudden coarse cell/reflection spike while crisp GPS is active
            return false;
        }

        double distM = hasFix ? RouteResolver.distanceMeters(lat, lon, nLat, nLon) : 0.0;
        double dtSec = (lastFixWallMs > 0L) ? ((now - lastFixWallMs) / 1000.0) : 0.0;

        double instSpeedKmh = 0.0;
        if (speedMps >= 0f) {
            instSpeedKmh = speedMps * 3.6;
        } else if (hasFix && dtSec >= 0.5 && dtSec <= 8.0 && distM >= 2.0 && distM <= 450.0) {
            instSpeedKmh = (distM / dtSec) * 3.6;
        }

        // Clamp unrealistic instant velocity spike (> 220 km/h) when noise filter is enabled
        if (denoiseEnabled && instSpeedKmh > 220.0) {
            instSpeedKmh = smoothedSpeedKmh;
        }
        double deadbandKmh = denoiseEnabled ? 3.0 : 0.8;
        if (instSpeedKmh < deadbandKmh) {
            smoothedSpeedKmh = 0.0;
            speedKmh = 0;
        } else {
            if (!lagReductionEnabled || smoothedSpeedKmh <= 0.1) {
                smoothedSpeedKmh = instSpeedKmh;
            } else {
                smoothedSpeedKmh = smoothedSpeedKmh * 0.45 + instSpeedKmh * 0.55;
            }
            speedKmh = (int) Math.round(smoothedSpeedKmh);
        }

        // Freeze heading when stopped / crawling (< 4 km/h) so Heading-Up map never spins at red lights
        int minMoveHeading = denoiseEnabled ? 4 : 2;
        if (speedKmh >= minMoveHeading) {
            float targetBearing = Float.NaN;
            if (hasBearing && bearingVal != 0f) {
                targetBearing = bearingVal;
            } else if (hasFix && distM >= 4.0 && distM <= 450.0) {
                targetBearing = RouteResolver.bearingDeg(lat, lon, nLat, nLon);
            }
            if (!Float.isNaN(targetBearing)) {
                if (!lagReductionEnabled || (bearingDeg == 0f && !hasFix)) {
                    bearingDeg = targetBearing;
                } else {
                    float diff = ((targetBearing - bearingDeg + 540f) % 360f) - 180f;
                    bearingDeg = (bearingDeg + diff * 0.45f + 360f) % 360f;
                }
            }
        }

        lat = nLat;
        lon = nLon;
        accuracyMeters = acc;
        if (provider != null) lastProviderName = provider;
        lastFixWallMs = now;
        hasFix = true;
        return true;
    }

    public boolean isSignalStale(long timeoutMs) {
        return hasFix && lastFixWallMs > 0L && (System.currentTimeMillis() - lastFixWallMs) > timeoutMs;
    }

    private static boolean isValidCoord(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return false;
        if (Math.abs(lat) < 0.0001 && Math.abs(lon) < 0.0001) return false;
        return lat >= -85.5 && lat <= 85.5 && lon >= -180.0 && lon <= 180.0;
    }
}
