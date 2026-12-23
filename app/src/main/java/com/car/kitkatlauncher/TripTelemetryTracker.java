package com.car.kitkatlauncher;

import android.content.SharedPreferences;

import java.util.Locale;

/**
 * Tracks trip distance, today's odometer, active driving duration, and average speed.
 * Pure calculation/persistence logic separated from MainActivity for deterministic testing.
 */
public class TripTelemetryTracker {

    /** Tệp lưu riêng, chỉ vài con số nên ghi rất nhanh. */
    static final String PREFS_FILE = "car_trip";
    public static final String KEY_TRIP_DIST_M = "telemetry_trip_dist_m";
    public static final String KEY_TODAY_DIST_M = "telemetry_today_dist_m";
    public static final String KEY_TODAY_DAY = "telemetry_today_day";
    public static final String KEY_DRIVE_SEC = "telemetry_drive_sec";
    public static final String KEY_AVG_DIST_M = "telemetry_avg_dist_m";
    public static final String KEY_AVG_SEC = "telemetry_avg_sec";
    public static final int MIN_GPS_OFFSET_KMH = -30;
    public static final int MAX_GPS_OFFSET_KMH = 30;

    private static final long MAX_DT_MS = 15_000L;
    private static final double MIN_JITTER_METERS = 3.0;
    private static final int MIN_MOVING_SPEED_KMH = 3;
    private static final double MAX_IMPLIED_MPS = 85.0; // ~306 km/h physical sanity guard

    private double tripDistanceMeters = 0.0;
    private double todayDistanceMeters = 0.0;
    private long driveSeconds = 0L;
    private double avgSpeedDistanceMeters = 0.0;
    private long avgSpeedSeconds = 0L;
    private String currentDayKey = "";

    private boolean hasPrevGps = false;
    private double prevGpsLat = 0.0;
    private double prevGpsLon = 0.0;
    private long prevGpsMs = 0L;
    private long gpsMovingMsRemainder = 0L;

    private boolean hasPrevSim = false;
    private double prevSimLat = 0.0;
    private double prevSimLon = 0.0;
    private long prevSimMs = 0L;
    private long simMovingMsRemainder = 0L;

    static boolean hasSavedTrip(SharedPreferences prefs) {
        return prefs != null && prefs.contains(KEY_TODAY_DAY);
    }

    public void loadFromPrefs(SharedPreferences prefs, String todayKey) {
        String safeDay = todayKey != null ? todayKey : "";
        if (prefs == null) {
            currentDayKey = safeDay;
            return;
        }
        tripDistanceMeters = Math.max(0.0, prefs.getFloat(KEY_TRIP_DIST_M, 0f));
        driveSeconds = Math.max(0L, prefs.getLong(KEY_DRIVE_SEC, 0L));
        avgSpeedDistanceMeters = Math.max(0.0, prefs.getFloat(KEY_AVG_DIST_M, 0f));
        avgSpeedSeconds = Math.max(0L, prefs.getLong(KEY_AVG_SEC, 0L));
        String savedDay = prefs.getString(KEY_TODAY_DAY, safeDay);
        currentDayKey = safeDay;
        if (!safeDay.isEmpty() && !safeDay.equals(savedDay)) {
            todayDistanceMeters = 0.0;
        } else {
            todayDistanceMeters = Math.max(0.0, prefs.getFloat(KEY_TODAY_DIST_M, 0f));
        }
    }

    public void saveToPrefs(SharedPreferences prefs) {
        if (prefs == null) return;
        prefs.edit()
                .putFloat(KEY_TRIP_DIST_M, (float) tripDistanceMeters)
                .putFloat(KEY_TODAY_DIST_M, (float) todayDistanceMeters)
                .putString(KEY_TODAY_DAY, currentDayKey)
                .putLong(KEY_DRIVE_SEC, driveSeconds)
                .putFloat(KEY_AVG_DIST_M, (float) avgSpeedDistanceMeters)
                .putLong(KEY_AVG_SEC, avgSpeedSeconds)
                .apply();
    }

    public void seedInitialGps(double lat, double lon, long nowMs, String dayKey) {
        syncDayRollover(dayKey);
        if (!hasPrevGps && nowMs > 0L) {
            hasPrevGps = true;
            prevGpsLat = lat;
            prevGpsLon = lon;
            prevGpsMs = nowMs;
        }
    }

    public void onGpsSample(double lat, double lon, int speedKmh, long nowMs, String dayKey) {
        onMovementSample(false, lat, lon, speedKmh, nowMs, dayKey);
    }

    public void onSimulatedSample(double lat, double lon, int speedKmh, long nowMs, String dayKey) {
        onMovementSample(true, lat, lon, speedKmh, nowMs, dayKey);
    }

    public void resetSimulationAnchor() {
        hasPrevSim = false;
        prevSimMs = 0L;
        simMovingMsRemainder = 0L;
    }

    public void resetTripDistance() {
        tripDistanceMeters = 0.0;
    }

    public void resetTodayDistance() {
        todayDistanceMeters = 0.0;
    }

    public void resetDriveTime() {
        driveSeconds = 0L;
        gpsMovingMsRemainder = 0L;
        simMovingMsRemainder = 0L;
    }

    public void resetAverageSpeed() {
        avgSpeedDistanceMeters = 0.0;
        avgSpeedSeconds = 0L;
    }

    public double getTripDistanceMeters() {
        return tripDistanceMeters;
    }

    public double getTodayDistanceMeters() {
        return todayDistanceMeters;
    }

    public long getDriveSeconds() {
        return driveSeconds;
    }

    /**
     * Returns average speed in km/h, or -1 if no active driving time has been recorded yet.
     */
    public int getAverageSpeedKmh() {
        if (avgSpeedSeconds <= 0L) {
            return -1;
        }
        double km = avgSpeedDistanceMeters / 1000.0;
        double hours = avgSpeedSeconds / 3600.0;
        if (hours <= 0.0) {
            return -1;
        }
        int kmh = (int) Math.round(km / hours);
        return Math.max(0, Math.min(260, kmh));
    }

    public String getFormattedTripDistance() {
        return formatDistanceKm(tripDistanceMeters);
    }

    public String getFormattedTodayDistance() {
        return formatDistanceKm(todayDistanceMeters);
    }

    public String getFormattedDriveTime() {
        return formatDurationHm(driveSeconds);
    }

    public String getFormattedAverageSpeed() {
        int avg = getAverageSpeedKmh();
        return avg < 0 ? "—" : (avg + " km/h");
    }

    public static String formatDistanceKm(double meters) {
        double safeKm = Math.max(0.0, meters) / 1000.0;
        double roundedTenths = Math.round(safeKm * 10.0) / 10.0;
        return String.format(Locale.US, "%.1f", roundedTenths).replace('.', ',') + " km";
    }

    public static String formatDurationHm(long totalSeconds) {
        long totalMinutes = Math.max(0L, totalSeconds) / 60L;
        long hours = totalMinutes / 60L;
        long mins = totalMinutes % 60L;
        return hours + ":" + (mins < 10 ? "0" : "") + mins;
    }

    public static int clampGpsSpeedOffset(int offsetKmh) {
        return Math.max(MIN_GPS_OFFSET_KMH, Math.min(MAX_GPS_OFFSET_KMH, offsetKmh));
    }

    /**
     * Applies user GPS speedometer calibration offset when the vehicle is moving.
     * Always keeps raw stopped GPS (<= 0 km/h) at 0 so a parked car never shows phantom speed.
     */
    public static int adjustSpeedWithOffset(int rawSpeedKmh, int offsetKmh) {
        if (rawSpeedKmh <= 0) {
            return 0;
        }
        int clampedOffset = clampGpsSpeedOffset(offsetKmh);
        return Math.max(0, Math.min(260, rawSpeedKmh + clampedOffset));
    }

    public static String formatSpeedOffset(int offsetKmh) {
        int clamped = clampGpsSpeedOffset(offsetKmh);
        if (clamped > 0) return "+" + clamped + " km/h";
        return clamped + " km/h";
    }

    private void syncDayRollover(String dayKey) {
        if (dayKey == null || dayKey.isEmpty()) return;
        if (currentDayKey.isEmpty()) {
            currentDayKey = dayKey;
            return;
        }
        if (!currentDayKey.equals(dayKey)) {
            currentDayKey = dayKey;
            todayDistanceMeters = 0.0;
        }
    }

    private void onMovementSample(boolean simulated,
                                  double lat, double lon, int speedKmh, long nowMs, String dayKey) {
        syncDayRollover(dayKey);
        if (nowMs <= 0L) return;

        boolean hasPrev = simulated ? hasPrevSim : hasPrevGps;
        double prevLat = simulated ? prevSimLat : prevGpsLat;
        double prevLon = simulated ? prevSimLon : prevGpsLon;
        long prevMs = simulated ? prevSimMs : prevGpsMs;
        long remainderMs = simulated ? simMovingMsRemainder : gpsMovingMsRemainder;

        if (hasPrev) {
            long dtMs = nowMs - prevMs;
            if (dtMs > 0L && dtMs <= MAX_DT_MS) {
                double distM = RouteResolver.distanceMeters(prevLat, prevLon, lat, lon);
                double dtSec = dtMs / 1000.0;
                double impliedMps = distM / Math.max(0.1, dtSec);
                if (impliedMps <= MAX_IMPLIED_MPS) {
                    boolean isMoving = speedKmh >= MIN_MOVING_SPEED_KMH || distM >= MIN_JITTER_METERS;
                    if (isMoving) {
                        if (distM >= 0.5) {
                            tripDistanceMeters += distM;
                            todayDistanceMeters += distM;
                            avgSpeedDistanceMeters += distM;
                        }
                        remainderMs += dtMs;
                        if (remainderMs >= 1000L) {
                            long wholeSecs = remainderMs / 1000L;
                            driveSeconds += wholeSecs;
                            avgSpeedSeconds += wholeSecs;
                            remainderMs %= 1000L;
                        }
                    }
                }
            }
        }

        if (simulated) {
            hasPrevSim = true;
            prevSimLat = lat;
            prevSimLon = lon;
            prevSimMs = nowMs;
            simMovingMsRemainder = remainderMs;
        } else {
            hasPrevGps = true;
            prevGpsLat = lat;
            prevGpsLon = lon;
            prevGpsMs = nowMs;
            gpsMovingMsRemainder = remainderMs;
        }
    }
}
