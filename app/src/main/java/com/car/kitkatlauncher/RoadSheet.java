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
import java.util.Locale;
import java.util.Set;

/**
 * Đường sá trong vài ô của bản đồ trên máy, rút gọn thành mảng số.
 *
 * Khi xe chạy, app tra tên đường và giới hạn tốc độ vài giây một lần. Mỗi lần đọc lại tệp bản đồ mất vài trăm mili giây
 * và vài MB rác, máy phải dừng để dọn. Đọc một lần cho cả khu rồi tra trên bản rút gọn này chỉ mất vài mili giây.
 */
final class RoadSheet {

    /** Mức phóng của các ô: đủ mọi con đường nhưng chưa có hình từng ngôi nhà. */
    static final int ZOOM = 15;
    private static final double METERS_PER_RADIAN = 6371000.0;

    private static final class Road {
        String highway = "";
        String name = "";
        String ref = "";
        boolean oneWay;
        int explicitMaxSpeed;
        int rank;
        boolean drivable;
        /** Đường nội bộ, đường vào sân. */
        boolean serviceTrack;
        /** Ngõ, hẻm, đường trong khu ở. */
        boolean alleyOrLiving;
        boolean noCarAccess;
        boolean residentialStreet;
        boolean arterialStreet;
        boolean urbanName;
        boolean residentialLand;
        /** Các đoạn liền nét của con đường nằm ở {@link #lineStart} từ đây... */
        int firstLine;
        /** ...tới trước đây. */
        int endLine;

        String nameOrRef() {
            return !name.isEmpty() ? name : ref;
        }
    }

    private static final class Landmark {
        final double lat;
        final double lon;
        final String name;
        final String place;

        Landmark(double lat, double lon, String name, String place) {
            this.lat = lat;
            this.lon = lon;
            this.name = name;
            this.place = place;
        }
    }

    private final int minTileX;
    private final int minTileY;
    private final int maxTileX;
    private final int maxTileY;
    private final List<Road> roads = new ArrayList<>();
    private final List<Landmark> landmarks = new ArrayList<>();
    /** Vị trí bắt đầu của từng đoạn liền nét trong {@link #lats}; phần tử cuối là tổng số điểm. */
    private int[] lineStart = new int[256];
    private int lineCount = 0;
    private float[] lats = new float[2048];
    private float[] lons = new float[2048];
    private int pointCount = 0;
    /** Tọa độ lưu theo độ lệch so với gốc này để số thực 32 bit vẫn chính xác tới vài xăng-ti-mét. */
    private final double originLat;
    private final double originLon;

    RoadSheet(int minTileX, int minTileY, int maxTileX, int maxTileY, MapReadResult data) {
        this.minTileX = minTileX;
        this.minTileY = minTileY;
        this.maxTileX = maxTileX;
        this.maxTileY = maxTileY;
        this.originLat = tileYToLat((minTileY + maxTileY + 1) * 0.5);
        this.originLon = (minTileX + maxTileX + 1) * 0.5 / (1 << ZOOM) * 360.0 - 180.0;
        if (data != null && data.ways != null) {
            for (Way way : data.ways) addWay(way);
        }
        if (data != null && data.pointOfInterests != null) {
            for (PointOfInterest poi : data.pointOfInterests) addLandmark(poi);
        }
    }

    /** Đọc các ô trong khoảng {@code reach} ô quanh vị trí. @return null nếu bản đồ không phủ tới đây */
    static RoadSheet readAround(MapFile file, double lat, double lon, int reach) {
        int tx = lonToTileX(lon);
        int ty = latToTileY(lat);
        if (!file.supportsTile(new Tile(tx, ty, (byte) ZOOM, 256))) return null;
        return read(file, tx - reach, ty - reach, tx + reach, ty + reach);
    }

    /** Chỉ đọc những ô chứa vòng tròn này; dùng khi cần tên đường ở một điểm xa xe. */
    static RoadSheet readCircle(MapFile file, double lat, double lon, double radiusM) {
        if (!file.supportsTile(new Tile(lonToTileX(lon), latToTileY(lat), (byte) ZOOM, 256))) return null;
        double dLat = Math.toDegrees(radiusM / METERS_PER_RADIAN);
        double dLon = dLat / Math.cos(Math.toRadians(lat));
        return read(file, lonToTileX(lon - dLon), latToTileY(lat + dLat), lonToTileX(lon + dLon), latToTileY(lat - dLat));
    }

    private static RoadSheet read(MapFile file, int minX, int minY, int maxX, int maxY) {
        int last = (1 << ZOOM) - 1;
        int x0 = Math.max(0, minX);
        int y0 = Math.max(0, minY);
        int x1 = Math.min(last, maxX);
        int y1 = Math.min(last, maxY);
        MapReadResult data = file.readMapData(
                new Tile(x0, y0, (byte) ZOOM, 256), new Tile(x1, y1, (byte) ZOOM, 256));
        return data == null ? null : new RoadSheet(x0, y0, x1, y1, data);
    }

    boolean isCentredOn(double lat, double lon) {
        return maxTileX - minTileX == 2 && maxTileY - minTileY == 2
                && lonToTileX(lon) == minTileX + 1 && latToTileY(lat) == minTileY + 1;
    }

    /** Mọi con đường trong bán kính này quanh vị trí đều có trong bản rút gọn. */
    boolean covers(double lat, double lon, double radiusM) {
        double dLat = Math.toDegrees(radiusM / METERS_PER_RADIAN);
        double dLon = dLat / Math.cos(Math.toRadians(lat));
        return lonToTileX(lon - dLon) >= minTileX && lonToTileX(lon + dLon) <= maxTileX
                && latToTileY(lat + dLat) >= minTileY && latToTileY(lat - dLat) <= maxTileY;
    }

    private void addWay(Way way) {
        if (way == null || way.tags == null || way.latLongs == null) return;
        String highway = OfflineVectorTileProvider.findTag(way.tags, "highway");
        boolean residentialLand = "residential".equals(OfflineVectorTileProvider.findTag(way.tags, "landuse"));
        if (highway.isEmpty() && !residentialLand) return;

        Road road = new Road();
        road.highway = highway;
        road.residentialLand = residentialLand;
        road.name = OfflineVectorTileProvider.findTag(way.tags, "name");
        if (!highway.isEmpty()) {
            road.drivable = OfflineVectorTileProvider.isDrivableCarHighway(highway);
            road.residentialStreet = "residential".equals(highway) || "living_street".equals(highway);
            road.arterialStreet =
                    "primary".equals(highway) || "secondary".equals(highway) || "tertiary".equals(highway);
            road.urbanName = OfflineVectorTileProvider.isUrbanStreetName(road.name);
            road.ref = OfflineVectorTileProvider.findTag(way.tags, "ref");
            String oneway = OfflineVectorTileProvider.findTag(way.tags, "oneway").toLowerCase(Locale.ROOT);
            road.oneWay = "yes".equals(oneway) || "1".equals(oneway) || "true".equals(oneway) || "-1".equals(oneway);
            road.explicitMaxSpeed = OfflineVectorTileProvider.extractExplicitMaxSpeed(way.tags);
            road.rank = OfflineVectorTileProvider.highwayMatchRank(highway);
            road.serviceTrack = OfflineVectorTileProvider.isMinorAccessHighway(highway);
            road.alleyOrLiving = !road.serviceTrack && ("living_street".equals(highway)
                    || TrafficAlertStore.isAlleyRoadName(RouteResolver.foldVietnamese(road.nameOrRef())));
            String access = OfflineVectorTileProvider.findTag(way.tags, "access");
            String motorcar = OfflineVectorTileProvider.findTag(way.tags, "motorcar");
            road.noCarAccess = "no".equals(access) || "private".equals(access)
                    || "no".equals(motorcar) || "private".equals(motorcar);
        }
        road.firstLine = lineCount;
        for (LatLong[] line : way.latLongs) addLine(line);
        road.endLine = lineCount;
        if (road.endLine > road.firstLine) roads.add(road);
    }

    private void addLine(LatLong[] line) {
        if (line == null || line.length == 0) return;
        if (lineCount + 2 > lineStart.length) lineStart = java.util.Arrays.copyOf(lineStart, lineStart.length * 2);
        while (pointCount + line.length > lats.length) {
            lats = java.util.Arrays.copyOf(lats, lats.length * 2);
            lons = java.util.Arrays.copyOf(lons, lons.length * 2);
        }
        lineStart[lineCount] = pointCount;
        for (LatLong p : line) {
            lats[pointCount] = (float) (p.latitude - originLat);
            lons[pointCount] = (float) (p.longitude - originLon);
            pointCount++;
        }
        lineCount++;
        lineStart[lineCount] = pointCount;
    }

    private void addLandmark(PointOfInterest poi) {
        if (poi == null || poi.position == null || poi.tags == null) return;
        String name = OfflineVectorTileProvider.findTag(poi.tags, "name");
        String place = OfflineVectorTileProvider.findTag(poi.tags, "place");
        if (name.length() < 2 && place.isEmpty()) return;
        landmarks.add(new Landmark(poi.position.latitude, poi.position.longitude, name, place));
    }

    /** Kết quả đo tới một con đường; dùng lại một đối tượng cho cả vòng lặp để không sinh rác. */
    private static final class Nearest {
        double distanceM;
        double lat;
        double lon;
    }

    /** Khoảng cách tới con đường, kèm điểm gần nhất trên đó. Mặt đất coi như phẳng vì cả tấm chỉ rộng vài km. */
    private void measure(Road road, double lat, double lon, Nearest out) {
        double px = lon - originLon;
        double py = lat - originLat;
        double cosLat = Math.cos(Math.toRadians(lat));
        double best = Double.MAX_VALUE;
        double bestX = px;
        double bestY = py;
        for (int line = road.firstLine; line < road.endLine; line++) {
            int from = lineStart[line];
            int to = lineStart[line + 1];
            double ax = (lons[from] - px) * cosLat;
            double ay = lats[from] - py;
            if (to - from == 1 && ax * ax + ay * ay < best) {
                best = ax * ax + ay * ay;
                bestX = lons[from];
                bestY = lats[from];
            }
            for (int i = from + 1; i < to; i++) {
                double bx = (lons[i] - px) * cosLat;
                double by = lats[i] - py;
                double dx = bx - ax;
                double dy = by - ay;
                double len2 = dx * dx + dy * dy;
                double t = len2 > 1e-18 ? -(ax * dx + ay * dy) / len2 : 0.0;
                if (t < 0.0) t = 0.0;
                else if (t > 1.0) t = 1.0;
                double cx = ax + dx * t;
                double cy = ay + dy * t;
                double d2 = cx * cx + cy * cy;
                if (d2 < best) {
                    best = d2;
                    bestX = px + cx / cosLat;
                    bestY = py + cy;
                }
                ax = bx;
                ay = by;
            }
        }
        out.distanceM = best == Double.MAX_VALUE ? best : Math.toRadians(Math.sqrt(best)) * METERS_PER_RADIAN;
        out.lat = originLat + bestY;
        out.lon = originLon + bestX;
    }

    /**
     * Con đường xe đang đi: tên, loại, giới hạn tốc độ ghi trên bản đồ và mức suy ra theo luật.
     *
     * @param maxNamedDistM chỉ lấy tên con đường trong khoảng này
     */
    OfflineVectorTileProvider.RoadWayMatch match(double lat, double lon, double maxNamedDistM) {
        double maxSearchDist = Math.max(220.0, maxNamedDistM);
        double namedDist = maxNamedDistM;
        String nearestName = "";
        Road primary = null;
        double primaryDist = maxSearchDist;
        Road alley = null;
        double alleyDist = maxSearchDist;
        Road service = null;
        double serviceDist = maxSearchDist;

        // Đếm mật độ phố xá quanh xe để biết đang trong hay ngoài khu dân cư
        int nearRes = 0;
        int nearArt = 0;
        int totArt = 0;
        int nearNamed = 0;
        int totNamed = 0;
        int nearLuRes = 0;
        Set<String> nearUrbanStreets = new HashSet<>();
        Set<String> allUrbanStreets = new HashSet<>();

        Nearest nearest = new Nearest();
        for (Road road : roads) {
            boolean named = !road.highway.isEmpty() && !road.name.isEmpty();
            boolean urbanNamed = named && road.urbanName;
            if (road.arterialStreet) totArt++;
            if (named) totNamed++;
            if (urbanNamed) allUrbanStreets.add(road.name);
            if (!road.drivable && !road.residentialStreet && !road.arterialStreet && !road.residentialLand && !named) {
                continue;
            }
            measure(road, lat, lon, nearest);
            double dist = nearest.distanceM;
            if (dist <= 650.0) {
                if (road.residentialStreet) nearRes++;
                if (road.arterialStreet) nearArt++;
                if (road.residentialLand) nearLuRes++;
                if (named) nearNamed++;
                if (urbanNamed) nearUrbanStreets.add(road.name);
            }
            if (!road.drivable || dist > maxSearchDist) continue;

            if (road.serviceTrack) {
                if (dist < serviceDist) {
                    serviceDist = dist;
                    service = road;
                }
            } else if (road.alleyOrLiving) {
                if (dist < alleyDist) {
                    alleyDist = dist;
                    alley = road;
                }
            } else {
                if (dist < namedDist && !road.nameOrRef().isEmpty()) {
                    namedDist = dist;
                    nearestName = road.nameOrRef();
                }
                if (primary == null || isBetterMatch(road, dist, primary, primaryDist)) {
                    primaryDist = dist;
                    primary = road;
                }
            }
        }

        boolean urbanZone = isUrbanZone(lat, lon, nearRes, nearArt, totArt, nearNamed, totNamed,
                nearLuRes, nearUrbanStreets.size(), allUrbanStreets.size());

        boolean useAlley = alley != null && alleyDist < maxSearchDist
                && (primaryDist >= maxSearchDist || (primaryDist > 22.0 && alleyDist + 14.0 < primaryDist));
        boolean useService = !useAlley && service != null && serviceDist < maxSearchDist
                && (primaryDist >= maxSearchDist
                || (primaryDist > 90.0 && serviceDist < primaryDist
                && (!service.nameOrRef().isEmpty() || service.explicitMaxSpeed >= 20)));

        Road chosen;
        double chosenDist;
        String chosenName;
        if (useAlley) {
            chosen = alley;
            chosenDist = alleyDist;
            chosenName = !alley.nameOrRef().isEmpty() ? alley.nameOrRef() : nearestName;
        } else if (primary != null && primaryDist < maxSearchDist && !useService) {
            chosen = primary;
            chosenDist = primaryDist;
            chosenName = primary.nameOrRef();
            if (chosenName.isEmpty() && !nearestName.isEmpty() && Math.abs(namedDist - primaryDist) <= 20.0) {
                chosenName = nearestName;
            }
        } else if (service != null && serviceDist < maxSearchDist) {
            chosen = service;
            chosenDist = serviceDist;
            chosenName = !service.nameOrRef().isEmpty() ? service.nameOrRef() : nearestName;
        } else {
            return null;
        }

        if (urbanZone && isOuterBypassOrCoastalHighway(chosen.highway, chosenName)
                && !(totArt >= 100 && totNamed >= 200 && nearArt >= 25)) {
            urbanZone = false;
        }
        int inferred = TrafficAlertStore.inferVietnamSpeedLimitTT38(
                chosen.highway, chosen.oneWay, urbanZone, chosenName, chosen.ref).limitKmh;
        if (chosenName.isEmpty() && chosen.explicitMaxSpeed < 20 && inferred <= 0) return null;
        return new OfflineVectorTileProvider.RoadWayMatch(chosenName, chosen.highway, chosen.explicitMaxSpeed,
                inferred, chosenDist, chosen.oneWay, chosen.ref, urbanZone);
    }

    /** Hai con đường gần như chồng lên nhau thì ưu tiên đường có biển tốc độ, đường lớn hơn, rồi tới đường có tên. */
    private static boolean isBetterMatch(Road road, double dist, Road best, double bestDist) {
        if (dist + 8.0 < bestDist) return true;
        if (bestDist + 8.0 < dist) return false;
        if (road.explicitMaxSpeed >= 20 && best.explicitMaxSpeed < 20) return true;
        if (best.explicitMaxSpeed >= 20 && road.explicitMaxSpeed < 20) return false;
        double diff = Math.abs(dist - bestDist);
        if (diff <= 4.0 && road.rank != best.rank) return road.rank > best.rank;
        if (diff <= 6.0) {
            boolean named = !road.nameOrRef().isEmpty();
            boolean bestNamed = !best.nameOrRef().isEmpty();
            if (named != bestNamed) return named;
        }
        if (diff <= 4.0 && road.oneWay != best.oneWay) return road.oneWay;
        return dist + 0.5 < bestDist;
    }

    private boolean isUrbanZone(double lat, double lon,
                                int nearRes, int nearArt, int totArt, int nearNamed, int totNamed,
                                int nearLuRes, int nearUrbanStreets, int allUrbanStreets) {
        boolean cityCentreNear = false;
        for (Landmark mark : landmarks) {
            double reach = "city".equals(mark.place) ? 3200.0
                    : ("suburb".equals(mark.place) || "quarter".equals(mark.place)) ? 1200.0 : 0.0;
            if (reach > 0.0 && RouteResolver.distanceMeters(lat, lon, mark.lat, mark.lon) <= reach) {
                cityCentreNear = true;
                break;
            }
        }
        int nearScore = nearRes + nearArt * 2;
        boolean denseCore = (nearScore >= 90 && totArt >= 25 && totNamed >= 40)
                || (nearScore >= 115 && totArt >= 20 && totNamed >= 45)
                || (totArt >= 100 && totNamed >= 200)
                || (allUrbanStreets >= 12 && nearUrbanStreets >= 4 && totArt >= 25);
        return denseCore || (cityCentreNear
                && (nearScore >= 50 || nearLuRes >= 2 || (nearNamed >= 12 && totNamed >= 35)));
    }

    private static boolean isOuterBypassOrCoastalHighway(String highway, String roadName) {
        if (roadName.isEmpty()
                || (!"trunk".equals(highway) && !"primary".equals(highway) && !"secondary".equals(highway))) {
            return false;
        }
        String folded = RouteResolver.foldVietnamese(roadName);
        return folded.startsWith("duong tranh")
                || folded.startsWith("duong bo ven bien")
                || folded.startsWith("duong ven bien");
    }

    /** Điểm gần nhất trên một con đường ô tô đi được, ưu tiên đường lớn, để dời điểm đến nằm trong sân ra mặt đường. */
    double[] nearestMainRoadPoint(double lat, double lon, double maxRadiusM, boolean preferArterial) {
        double arterialDist = maxRadiusM;
        double[] arterial = null;
        double streetDist = maxRadiusM;
        double[] street = null;
        double anyDist = maxRadiusM;
        double[] any = null;
        Nearest nearest = new Nearest();
        for (Road road : roads) {
            if (!road.drivable || road.noCarAccess) continue;
            measure(road, lat, lon, nearest);
            if (nearest.distanceM > maxRadiusM) continue;
            if (road.rank >= 3) { // cao tốc, quốc lộ, đường chính các cấp
                if (nearest.distanceM < arterialDist) {
                    arterialDist = nearest.distanceM;
                    arterial = new double[]{nearest.lat, nearest.lon};
                }
            } else if (!road.serviceTrack && !"living_street".equals(road.highway)) {
                if (nearest.distanceM < streetDist) {
                    streetDist = nearest.distanceM;
                    street = new double[]{nearest.lat, nearest.lon};
                }
            } else if (nearest.distanceM < anyDist) {
                anyDist = nearest.distanceM;
                any = new double[]{nearest.lat, nearest.lon};
            }
        }
        if (arterial != null && (preferArterial || street == null || arterialDist <= streetDist + 35.0)) {
            return arterial;
        }
        return street != null ? street : any;
    }

    /** Tên đường và địa danh đáng hiện quanh vị trí này, quan trọng và gần xếp trước. */
    List<OfflineVectorTileProvider.OfflineLabelItem> labelsAround(double lat, double lon, int max) {
        List<ScoredLabel> candidates = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Road road : roads) {
            if (road.name.length() < 2 || road.highway.isEmpty()) continue;
            int from = lineStart[road.firstLine];
            int middle = from + (lineStart[road.firstLine + 1] - from) / 2;
            double pLat = originLat + lats[middle];
            double pLon = originLon + lons[middle];
            double distM = RouteResolver.distanceMeters(lat, lon, pLat, pLon);
            if (distM > 2200.0 || !seen.add(road.name.toLowerCase(Locale.ROOT))) continue;
            int priority = "motorway".equals(road.highway) || "trunk".equals(road.highway)
                    || "primary".equals(road.highway) ? 86
                    : "secondary".equals(road.highway) || "tertiary".equals(road.highway) ? 74 : 58;
            candidates.add(new ScoredLabel(pLat, pLon, road.name, priority, distM));
        }
        for (Landmark mark : landmarks) {
            if (mark.name.length() < 2) continue;
            double distM = RouteResolver.distanceMeters(lat, lon, mark.lat, mark.lon);
            if (distM > 1600.0 || !seen.add(mark.name.toLowerCase(Locale.ROOT))) continue;
            candidates.add(new ScoredLabel(mark.lat, mark.lon, mark.name, 60, distM));
        }
        Collections.sort(candidates, (a, b) -> Double.compare(b.score, a.score));
        List<OfflineVectorTileProvider.OfflineLabelItem> out = new ArrayList<>(Math.min(max, candidates.size()));
        for (int i = 0; i < candidates.size() && i < max; i++) out.add(candidates.get(i).item);
        return out;
    }

    private static final class ScoredLabel {
        final OfflineVectorTileProvider.OfflineLabelItem item;
        final double score;

        ScoredLabel(double lat, double lon, String text, int priority, double distM) {
            item = new OfflineVectorTileProvider.OfflineLabelItem(lat, lon, text, priority);
            score = priority * 22.0 - distM;
        }
    }

    static int lonToTileX(double lon) {
        return (int) Math.floor((lon + 180.0) / 360.0 * (1 << ZOOM));
    }

    static int latToTileY(double lat) {
        return (int) Math.floor(RouteGeometry.mercatorY(lat) * (1 << ZOOM));
    }

    private static double tileYToLat(double tileY) {
        double n = Math.PI * (1.0 - 2.0 * tileY / (1 << ZOOM));
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }
}
