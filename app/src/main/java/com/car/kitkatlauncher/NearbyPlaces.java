package com.car.kitkatlauncher;

import org.mapsforge.core.model.LatLong;
import org.mapsforge.core.model.Tile;
import org.mapsforge.map.datastore.MapReadResult;
import org.mapsforge.map.datastore.PointOfInterest;
import org.mapsforge.map.datastore.Way;
import org.mapsforge.map.reader.MapFile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tên đường và địa danh trong vùng khoảng 14 km quanh xe, đọc một lần từ bản đồ trên máy và bỏ dấu sẵn. Nhờ vậy mỗi chữ
 * gõ thêm vào ô tìm kiếm chỉ phải so chữ, không phải đọc lại tệp bản đồ.
 */
final class NearbyPlaces {

    private static final int ZOOM = 13;
    /** Cùng một tên trong khoảng này coi là một nơi. */
    private static final double SAME_PLACE_M = 400.0;

    private static final class Place {
        final RouteResolver.PlaceResult result;
        final String folded;
        final boolean street;

        Place(String name, String subtitle, double lat, double lon, boolean street) {
            this.result = new RouteResolver.PlaceResult(name, subtitle, lat, lon);
            this.folded = foldForSearch(name);
            this.street = street;
        }
    }

    private final int tileX;
    private final int tileY;
    private final List<Place> places = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();

    private NearbyPlaces(int tileX, int tileY) {
        this.tileX = tileX;
        this.tileY = tileY;
    }

    /** Đọc từng ô một rồi chỉ giữ tên và tọa độ, để không lúc nào phải chứa cả vùng trong RAM. */
    static NearbyPlaces read(MapFile file, double lat, double lon) {
        int tx = tileX(lon);
        int ty = tileY(lat);
        NearbyPlaces out = new NearbyPlaces(tx, ty);
        if (!file.supportsTile(new Tile(tx, ty, (byte) ZOOM, 256))) return out;
        int last = (1 << ZOOM) - 1;
        for (int x = Math.max(0, tx - 1); x <= Math.min(last, tx + 1); x++) {
            for (int y = Math.max(0, ty - 1); y <= Math.min(last, ty + 1); y++) {
                Tile tile = new Tile(x, y, (byte) ZOOM, 256);
                if (file.supportsTile(tile)) out.add(file.readLabels(tile));
            }
        }
        out.seen.clear();
        return out;
    }

    static NearbyPlaces of(double lat, double lon, MapReadResult data) {
        NearbyPlaces out = new NearbyPlaces(tileX(lon), tileY(lat));
        out.add(data);
        return out;
    }

    boolean isCentredOn(double lat, double lon) {
        return tileX(lon) == tileX && tileY(lat) == tileY;
    }

    private void add(MapReadResult data) {
        if (data == null) return;
        if (data.pointOfInterests != null) {
            for (PointOfInterest poi : data.pointOfInterests) {
                if (poi == null || poi.position == null || poi.tags == null) continue;
                String subtitle = OfflineVectorTileProvider.inferPoiSubtitle(poi.tags);
                add(OfflineVectorTileProvider.findTag(poi.tags, "name"),
                        subtitle.isEmpty() ? "Địa điểm trên bản đồ (Offline)" : subtitle,
                        poi.position.latitude, poi.position.longitude, false);
            }
        }
        if (data.ways != null) {
            for (Way way : data.ways) {
                if (way == null || way.tags == null || way.latLongs == null
                        || way.latLongs.length == 0 || way.latLongs[0].length == 0) {
                    continue;
                }
                boolean street = !OfflineVectorTileProvider.findTag(way.tags, "highway").isEmpty();
                boolean amenity = !OfflineVectorTileProvider.findTag(way.tags, "amenity").isEmpty();
                if (!street && !amenity && OfflineVectorTileProvider.findTag(way.tags, "place").isEmpty()) continue;
                LatLong middle = way.latLongs[0][way.latLongs[0].length / 2];
                add(OfflineVectorTileProvider.findTag(way.tags, "name"),
                        street ? "Đường phố (Offline)" : amenity ? "Địa điểm (Offline)" : "Khu vực (Offline)",
                        middle.latitude, middle.longitude, street);
            }
        }
    }

    private void add(String name, String subtitle, double lat, double lon, boolean street) {
        if (name.length() < 2) return;
        // Một con phố bị cắt thành hàng chục khúc: mỗi ô khoảng 400 m chỉ giữ một.
        if (!seen.add(name + '|' + Math.round(lat * 250.0) + '|' + Math.round(lon * 250.0))) return;
        places.add(new Place(name, subtitle, lat, lon, street));
    }

    List<RouteResolver.PlaceResult> search(String query, double carLat, double carLon, int maxResults) {
        List<RouteResolver.PlaceResult> out = new ArrayList<>();
        String folded = foldForSearch(query);
        if (folded.length() < 2 || maxResults <= 0) return out;
        List<String> words = new ArrayList<>();
        for (String word : folded.split(" ")) {
            if (word.length() >= 2) words.add(word);
        }
        if (words.isEmpty()) return out;

        List<Hit> hits = new ArrayList<>();
        for (Place place : places) {
            int score = score(place, folded, words, carLat, carLon);
            if (score > 0) hits.add(new Hit(place, score));
        }
        Collections.sort(hits, (a, b) -> Integer.compare(b.score, a.score));
        List<Place> chosen = new ArrayList<>();
        for (Hit hit : hits) {
            if (out.size() >= maxResults) break;
            boolean repeated = false;
            for (Place other : chosen) {
                if (other.folded.equals(hit.place.folded) && RouteResolver.distanceMeters(
                        other.result.lat, other.result.lon, hit.place.result.lat, hit.place.result.lon) < SAME_PLACE_M) {
                    repeated = true;
                    break;
                }
            }
            if (repeated) continue;
            chosen.add(hit.place);
            out.add(hit.place.result);
        }
        return out;
    }

    private static int score(Place place, String query, List<String> words, double carLat, double carLon) {
        int matched = 0;
        for (String word : words) {
            if (place.folded.contains(word)) matched++;
        }
        if (matched == 0) return 0;
        // Gõ nhiều từ thì phải khớp quá nửa, và ít nhất hai từ
        if (matched < words.size() && matched < Math.max(2, (words.size() + 1) / 2)) return 0;
        int score = matched * 40;
        if (place.folded.equals(query)) score += 260;
        else if (place.folded.startsWith(query)) score += 160;
        else if (place.folded.contains(query)) score += 110;
        if (!place.street) score += 18;
        double km = RouteResolver.distanceMeters(carLat, carLon, place.result.lat, place.result.lon) / 1000.0;
        if (km < 3.0) score += 55;
        else if (km < 10.0) score += 35;
        else if (km < 25.0) score += 15;
        return score;
    }

    private static final class Hit {
        final Place place;
        final int score;

        Hit(Place place, int score) {
            this.place = place;
            this.score = score;
        }
    }

    /** Bỏ dấu, viết thường, dấu câu thành khoảng trắng, mỗi chỗ cách một dấu cách. */
    static String foldForSearch(String text) {
        String folded = RouteResolver.foldVietnamese(text);
        StringBuilder out = new StringBuilder(folded.length());
        for (int i = 0; i < folded.length(); i++) {
            char c = folded.charAt(i);
            boolean gap = c <= ' ' || c == '.' || c == ',' || c == '/' || c == '\\' || c == '-' || c == '(' || c == ')';
            if (!gap) out.append(c);
            else if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') out.append(' ');
        }
        if (out.length() > 0 && out.charAt(out.length() - 1) == ' ') out.setLength(out.length() - 1);
        return out.toString();
    }

    private static int tileX(double lon) {
        return (int) Math.floor((lon + 180.0) / 360.0 * (1 << ZOOM));
    }

    private static int tileY(double lat) {
        return (int) Math.floor(RouteGeometry.mercatorY(lat) * (1 << ZOOM));
    }
}
