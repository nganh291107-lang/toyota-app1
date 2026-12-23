package com.car.kitkatlauncher;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SyncedRegionsTest {

    private static final double LAT = 21.0285;
    private static final double LON = 105.8542;

    @Test
    public void aFamiliarAreaIsNotDownloadedAgainForAMonth() {
        SyncedRegions regions = new SyncedRegions("");
        assertFalse(regions.covers(LAT, LON, 4500.0, 20_000));
        regions.add(LAT, LON, 10_000.0, 20_000);
        assertTrue(regions.covers(LAT, LON, 4500.0, 20_000));
        assertTrue("đi thêm 5 km", regions.covers(LAT + 0.045, LON, 4500.0, 20_010));
        assertFalse("đi thêm 6 km", regions.covers(LAT + 0.055, LON, 4500.0, 20_010));
        assertFalse("đã quá một tháng", regions.covers(LAT, LON, 4500.0, 20_031));
        assertFalse("đồng hồ xe bị về năm cũ", regions.covers(LAT, LON, 4500.0, 15_000));
    }

    @Test
    public void survivesRestartAndIgnoresDamage() {
        SyncedRegions regions = new SyncedRegions(null);
        for (int i = 0; i < 100; i++) regions.add(10.0 + i * 0.1, 106.0, 10_000.0, 20_000 + i);
        SyncedRegions restored = new SyncedRegions(regions.save() + ";1,2;x,y,z,t;;");
        assertEquals(regions.save(), restored.save());
        assertFalse("chỉ giữ những vùng gần đây", restored.covers(10.0, 106.0, 1000.0, 20_000));
        assertTrue(restored.covers(19.9, 106.0, 1000.0, 20_099));
    }
}
