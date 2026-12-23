package com.car.kitkatlauncher;

import org.junit.Test;
import org.mapsforge.core.model.LatLong;
import org.mapsforge.core.model.Tag;
import org.mapsforge.map.datastore.MapReadResult;
import org.mapsforge.map.datastore.PointOfInterest;
import org.mapsforge.map.datastore.Way;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Tra tên đường, điểm dời ra mặt đường và nhãn trên bản đồ rút gọn, với vài con đường dựng tay. */
public class RoadSheetTest {

    private static final double LAT = 21.5850;
    private static final double LON = 105.8300;
    /** Khoảng 10 m theo vĩ độ. */
    private static final double TEN_M = 0.00009;

    private static List<Tag> tags(String... keyValues) {
        List<Tag> out = new ArrayList<>();
        for (int i = 0; i < keyValues.length; i += 2) out.add(new Tag(keyValues[i], keyValues[i + 1]));
        return out;
    }

    /** Đường chạy theo hướng đông tây, cách điểm gốc {@code tens} chục mét về phía bắc. */
    private static Way eastWest(double tens, String... keyValues) {
        double lat = LAT + tens * TEN_M;
        return new Way((byte) 0, tags(keyValues), new LatLong[][]{{
                new LatLong(lat, LON - 0.004), new LatLong(lat, LON), new LatLong(lat, LON + 0.004)}}, null);
    }

    private static RoadSheet sheet(MapReadResult data) {
        int tx = RoadSheet.lonToTileX(LON);
        int ty = RoadSheet.latToTileY(LAT);
        return new RoadSheet(tx - 1, ty - 1, tx + 1, ty + 1, data);
    }

    @Test
    public void picksTheRoadUnderTheCar() {
        MapReadResult data = new MapReadResult();
        data.ways.add(eastWest(1, "highway", "tertiary", "name", "Đường Bắc Sơn"));
        data.ways.add(eastWest(6, "highway", "primary", "name", "Đường Hoàng Văn Thụ", "maxspeed", "60"));
        data.ways.add(eastWest(0.2, "highway", "footway", "name", "Lối đi bộ"));
        RoadSheet sheet = sheet(data);

        OfflineVectorTileProvider.RoadWayMatch here = sheet.match(LAT, LON, 160.0);
        assertEquals("Đường Bắc Sơn", here.roadName);
        assertEquals(10.0, here.distanceMeters, 0.2);
        assertFalse(here.hasExplicitMaxSpeed);

        OfflineVectorTileProvider.RoadWayMatch north = sheet.match(LAT + 6 * TEN_M, LON + 0.001, 160.0);
        assertEquals("Đường Hoàng Văn Thụ", north.roadName);
        assertEquals(60, north.explicitMaxSpeedKmh);
        assertNull(sheet.match(LAT + 0.01, LON, 160.0));
    }

    @Test
    public void prefersTheStreetOverAnAlleyUnlessTheCarIsReallyInTheAlley() {
        MapReadResult data = new MapReadResult();
        data.ways.add(eastWest(-3, "highway", "residential", "name", "Ngõ 12"));
        data.ways.add(eastWest(1.5, "highway", "secondary", "name", "Đường Quang Trung", "oneway", "yes"));
        RoadSheet sheet = sheet(data);
        assertEquals("Đường Quang Trung", sheet.match(LAT, LON, 160.0).roadName);
        assertTrue(sheet.match(LAT, LON, 160.0).oneWay);
        assertEquals("Ngõ 12", sheet.match(LAT - 3 * TEN_M, LON, 160.0).roadName);
    }

    @Test
    public void movesADestinationInsideAYardToTheStreet() {
        MapReadResult data = new MapReadResult();
        data.ways.add(eastWest(1, "highway", "service"));
        data.ways.add(eastWest(9, "highway", "residential", "name", "Phố Cột Cờ"));
        data.ways.add(eastWest(12, "highway", "secondary", "name", "Đường Cách Mạng Tháng Tám"));
        data.ways.add(eastWest(4, "highway", "primary", "access", "private"));
        RoadSheet sheet = sheet(data);
        double[] arterial = sheet.nearestMainRoadPoint(LAT, LON, 600.0, true);
        assertEquals(LAT + 12 * TEN_M, arterial[0], 1e-6);
        assertEquals(LON, arterial[1], 1e-6);
        assertEquals("chỉ xa hơn 30 m thì vẫn chọn đường lớn",
                LAT + 12 * TEN_M, sheet.nearestMainRoadPoint(LAT, LON, 600.0, false)[0], 1e-6);
        assertEquals(LAT + TEN_M, sheet.nearestMainRoadPoint(LAT, LON, 50.0, false)[0], 1e-6);
        assertNull(sheet.nearestMainRoadPoint(LAT, LON, 5.0, false));
    }

    @Test
    public void labelsAreUniqueAndSortedByImportance() {
        MapReadResult data = new MapReadResult();
        data.ways.add(eastWest(3, "highway", "residential", "name", "Phố Nhỏ"));
        data.ways.add(eastWest(8, "highway", "primary", "name", "Quốc lộ 3"));
        data.ways.add(eastWest(9, "highway", "primary", "name", "Quốc lộ 3"));
        data.pointOfInterests.add(new PointOfInterest((byte) 0,
                tags("name", "Bệnh viện A", "amenity", "hospital"), new LatLong(LAT, LON + 0.001)));
        List<OfflineVectorTileProvider.OfflineLabelItem> labels = sheet(data).labelsAround(LAT, LON, 68);
        assertEquals(3, labels.size());
        assertEquals("Quốc lộ 3", labels.get(0).text);
        assertEquals("Phố Nhỏ", labels.get(1).text);
        assertEquals("Bệnh viện A", labels.get(2).text);
        assertEquals(1, sheet(data).labelsAround(LAT, LON, 1).size());
    }

    @Test
    public void knowsWhichAreaItCovers() {
        RoadSheet sheet = sheet(new MapReadResult());
        assertTrue(sheet.isCentredOn(LAT, LON));
        assertTrue(sheet.covers(LAT, LON, 300.0));
        assertFalse(sheet.covers(LAT, LON, 5000.0));
        assertFalse(sheet.covers(LAT + 0.05, LON, 50.0));
        assertNull(sheet.match(LAT, LON, 160.0));
    }

    @Test
    public void nearbyPlacesFindStreetsWithoutAccents() {
        MapReadResult data = new MapReadResult();
        data.ways.add(eastWest(3, "highway", "secondary", "name", "Đường Lương Ngọc Quyến"));
        data.ways.add(eastWest(4, "highway", "secondary", "name", "Đường Lương Ngọc Quyến"));
        data.ways.add(eastWest(200, "highway", "secondary", "name", "Đường Ngọc Hồi"));
        data.ways.add(eastWest(5, "landuse", "residential", "name", "Khu tập thể Ngọc"));
        data.pointOfInterests.add(new PointOfInterest((byte) 0,
                tags("name", "Bệnh viện Lương Ngọc", "amenity", "hospital"), new LatLong(LAT, LON)));
        NearbyPlaces places = NearbyPlaces.of(LAT, LON, data);
        List<RouteResolver.PlaceResult> hits = places.search("luong ngoc quyen", LAT, LON, 10);
        assertEquals("Đường Lương Ngọc Quyến", hits.get(0).name);
        assertEquals("Bệnh viện Lương Ngọc", hits.get(1).name);
        assertEquals("một khúc của cùng con đường không hiện hai lần", 2, hits.size());
        assertEquals(1, places.search("Lương Ngọc Quyến", LAT, LON, 1).size());
        assertTrue(places.search("x", LAT, LON, 5).isEmpty());
    }

    @Test
    public void searchTextIsNormalised() {
        assertEquals("tl 261 thai nguyen", NearbyPlaces.foldForSearch(" TL.261 - Thái Nguyên) "));
        assertEquals("", NearbyPlaces.foldForSearch(" -- "));
    }
}
