package com.car.kitkatlauncher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Nhớ những vùng đã tải dữ liệu, để đi lại trên đường quen thì không tải lại mỗi ngày. */
final class SyncedRegions {

    private static final int MAX_REGIONS = 80;
    private static final long FRESH_DAYS = 30;

    private static final class Region {
        final double lat;
        final double lon;
        final double radiusM;
        final long day;

        Region(double lat, double lon, double radiusM, long day) {
            this.lat = lat;
            this.lon = lon;
            this.radiusM = radiusM;
            this.day = day;
        }
    }

    private final List<Region> regions = new ArrayList<>();

    /** @param saved chuỗi từ {@link #save()}; chỗ nào hỏng thì bỏ qua */
    SyncedRegions(String saved) {
        if (saved == null) return;
        for (String entry : saved.split(";")) {
            String[] f = entry.split(",");
            if (f.length != 4) continue;
            try {
                regions.add(new Region(Double.parseDouble(f[0]), Double.parseDouble(f[1]),
                        Double.parseDouble(f[2]), Long.parseLong(f[3])));
            } catch (NumberFormatException skip) {
                // mục này bị ghi dở
            }
        }
    }

    /** Khoảng {@code needM} mét quanh vị trí này đã nằm trọn trong một vùng tải chưa lâu. */
    synchronized boolean covers(double lat, double lon, double needM, long today) {
        for (Region r : regions) {
            if (Math.abs(today - r.day) <= FRESH_DAYS
                    && RouteResolver.distanceMeters(lat, lon, r.lat, r.lon) + needM <= r.radiusM) {
                return true;
            }
        }
        return false;
    }

    synchronized void add(double lat, double lon, double radiusM, long today) {
        regions.add(new Region(lat, lon, radiusM, today));
        while (regions.size() > MAX_REGIONS) regions.remove(0);
    }

    synchronized String save() {
        StringBuilder out = new StringBuilder(regions.size() * 32);
        for (Region r : regions) {
            if (out.length() > 0) out.append(';');
            out.append(String.format(Locale.US, "%.4f,%.4f,%.0f,%d", r.lat, r.lon, r.radiusM, r.day));
        }
        return out.toString();
    }
}
