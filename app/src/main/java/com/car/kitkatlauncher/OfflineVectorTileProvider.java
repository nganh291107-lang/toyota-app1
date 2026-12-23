package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Bitmap;

import org.mapsforge.core.graphics.TileBitmap;
import org.mapsforge.core.model.Tag;
import org.mapsforge.core.model.Tile;
import org.mapsforge.map.android.graphics.AndroidGraphicFactory;
import org.mapsforge.map.android.rendertheme.AssetsRenderTheme;
import org.mapsforge.map.datastore.MapReadResult;
import org.mapsforge.map.datastore.PointOfInterest;
import org.mapsforge.map.datastore.Way;
import org.mapsforge.map.layer.cache.InMemoryTileCache;
import org.mapsforge.map.layer.renderer.DatabaseRenderer;
import org.mapsforge.map.layer.renderer.RendererJob;
import org.mapsforge.map.model.DisplayModel;
import org.mapsforge.map.reader.MapFile;
import org.mapsforge.map.rendertheme.InternalRenderTheme;
import org.mapsforge.map.rendertheme.rule.RenderThemeFuture;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Renders crisp 256x256 slippy Bitmap tiles and queries offline street/POI labels directly from
 * downloaded Mapsforge .map vector files (e.g. vietnam.map) with zero internet (API 16+).
 */
public final class OfflineVectorTileProvider {

    public static final class RoadWayMatch {
        public final String roadName;
        public final String highwayTag;
        public final int explicitMaxSpeedKmh;
        public final int inferredSpeedKmh;
        public final double distanceMeters;
        public final boolean hasExplicitMaxSpeed;
        public final boolean oneWay;
        public final String roadRef;
        public final boolean urbanZone;

        public RoadWayMatch(
                String roadName,
                String highwayTag,
                int explicitMaxSpeedKmh,
                int inferredSpeedKmh,
                double distanceMeters) {
            this(roadName, highwayTag, explicitMaxSpeedKmh, inferredSpeedKmh, distanceMeters,
                    false, "", true);
        }

        public RoadWayMatch(
                String roadName,
                String highwayTag,
                int explicitMaxSpeedKmh,
                int inferredSpeedKmh,
                double distanceMeters,
                boolean oneWay,
                String roadRef,
                boolean urbanZone) {
            this.roadName = roadName != null ? roadName : "";
            this.highwayTag = highwayTag != null ? highwayTag : "";
            this.explicitMaxSpeedKmh = explicitMaxSpeedKmh;
            this.inferredSpeedKmh = inferredSpeedKmh;
            this.distanceMeters = distanceMeters;
            this.hasExplicitMaxSpeed = explicitMaxSpeedKmh >= 20;
            this.oneWay = oneWay;
            this.roadRef = roadRef != null ? roadRef : "";
            this.urbanZone = urbanZone;
        }
    }

    public static final class OfflineLabelItem {
        public final double lat;
        public final double lon;
        public final String text;
        public final int priority;

        public OfflineLabelItem(double lat, double lon, String text, int priority) {
            this.lat = lat;
            this.lon = lon;
            this.text = text;
            this.priority = priority;
        }
    }

    private static volatile boolean graphicFactoryReady = false;
    /** Giữ khi vẽ ô bản đồ. Vẽ một ô mất vài trăm mili giây nên việc tra cứu có tệp và khóa riêng bên dưới. */
    private final Object lock = new Object();
    /** Giữ khi đọc {@link #queryFile}. Cần cả hai khóa thì luôn lấy {@link #lock} trước. */
    private final Object queryLock = new Object();
    private MapFile queryFile;
    /** Vài khu vừa tra gần đây nhất, mới nhất nằm đầu. */
    private final java.util.LinkedList<RoadSheet> recentSheets = new java.util.LinkedList<>();
    private static final int MAX_RECENT_SHEETS = 3;
    private NearbyPlaces nearbyPlaces;
    /** Đọc được ngay từ luồng giao diện, không phải chờ khóa trong lúc luồng nền đang vẽ ô bản đồ. */
    private volatile boolean available = false;
    private Context appContext;
    private MapFile mapFile;
    private File currentSourceFile;
    private DisplayModel displayModel;
    /** Kiểu vẽ ngày và đêm, chỉ dựng khi thật sự phải tự vẽ ô bản đồ: có mạng thì cả chuyến đi có thể không cần. */
    private final RenderThemeFuture[] renderThemes = new RenderThemeFuture[2];
    private DatabaseRenderer rendererLabeled;
    private int labeledTilesDrawn;
    private DatabaseRenderer rendererLabelFree;

    public OfflineVectorTileProvider(Context context) {
        this.appContext = context.getApplicationContext();
        ensureGraphicFactoryInitialized(this.appContext);
    }

    private static synchronized void ensureGraphicFactoryInitialized(Context ctx) {
        if (!graphicFactoryReady) {
            AndroidGraphicFactory.createInstance(ctx);
            graphicFactoryReady = true;
        }
    }

    public boolean reloadFromStore(OfflineMapStore store) {
        if (store == null) return false;
        File target = store.findVectorMapFile();
        synchronized (lock) {
            if (target == null || !target.isFile()) {
                closeLocked();
                return false;
            }
            if (mapFile != null && currentSourceFile != null
                    && currentSourceFile.getAbsolutePath().equals(target.getAbsolutePath())
                    && currentSourceFile.length() == target.length()) {
                return true;
            }
            closeLocked();
            try {
                mapFile = new MapFile(target);
                synchronized (queryLock) {
                    queryFile = new MapFile(target);
                }
                currentSourceFile = target;
                displayModel = new DisplayModel();
                displayModel.setFixedTileSize(256);
                displayModel.setUserScaleFactor(1.0f);
                rendererLabeled = null;
                rendererLabelFree = new DatabaseRenderer(
                        mapFile, AndroidGraphicFactory.INSTANCE,
                        null, null, false, false, null);
                available = true;
                return true;
            } catch (Throwable ignored) {
                closeLocked();
                return false;
            }
        }
    }

    private RenderThemeFuture buildRenderThemeFuture(String assetFileName, DisplayModel dm) {
        if (appContext != null) {
            try {
                AssetsRenderTheme xmlTheme = new AssetsRenderTheme(
                        appContext.getAssets(), "", assetFileName);
                RenderThemeFuture custom = new RenderThemeFuture(
                        AndroidGraphicFactory.INSTANCE, xmlTheme, dm);
                custom.run();
                if (custom.get() != null) {
                    return custom;
                }
            } catch (Throwable ignored) {
            }
        }
        RenderThemeFuture fallback = new RenderThemeFuture(
                AndroidGraphicFactory.INSTANCE, InternalRenderTheme.DEFAULT, dm);
        fallback.run();
        return fallback;
    }

    public boolean isAvailable() {
        return available;
    }

    /** Nhận dạng tệp bản đồ đang mở (đường dẫn, dung lượng, ngày sửa); rỗng nếu chưa mở tệp nào. */
    public String getMapSignature() {
        synchronized (lock) {
            File f = currentSourceFile;
            return f == null ? "" : f.getAbsolutePath() + "|" + f.length() + "|" + f.lastModified();
        }
    }

    public Bitmap renderTile(int z, int x, int y, boolean labelFree) {
        return renderTile(z, x, y, labelFree, false);
    }

    public Bitmap renderTile(int z, int x, int y, boolean labelFree, boolean nightTheme) {
        if (z < 3 || z > 19) return null;
        synchronized (lock) {
            if (mapFile == null) return null;
            try {
                Tile tile = new Tile(x, y, (byte) z, 256);
                if (!mapFile.supportsTile(tile)) return null;
                RendererJob job = new RendererJob(
                        tile, mapFile, themeLocked(nightTheme), displayModel,
                        1.0f, false, false);
                DatabaseRenderer renderer = labelFree ? rendererLabelFree : labeledRendererLocked();
                TileBitmap tb = renderer.executeJob(job);
                if (tb == null) return null;
                try {
                    Bitmap raw = AndroidGraphicFactory.getBitmap(tb);
                    if (raw == null || raw.isRecycled()) return null;
                    return raw.copy(Bitmap.Config.RGB_565, false);
                } finally {
                    tb.decrementRefCount();
                }
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    private RenderThemeFuture themeLocked(boolean night) {
        int at = night ? 1 : 0;
        if (renderThemes[at] == null) {
            renderThemes[at] = buildRenderThemeFuture(night ? "navitel_night.xml" : "navitel_day.xml", displayModel);
        }
        return renderThemes[at];
    }

    /**
     * Bộ vẽ này nhớ mọi nhãn vắt qua ranh giới của mọi ô từng vẽ để nhãn không bị cắt đôi, và không bao giờ quên. Đi cả
     * ngày không có mạng thì nó phình mãi, nên lâu lâu thay cái mới.
     */
    private DatabaseRenderer labeledRendererLocked() {
        if (rendererLabeled == null || ++labeledTilesDrawn > 200) {
            labeledTilesDrawn = 0;
            rendererLabeled = new DatabaseRenderer(
                    mapFile, AndroidGraphicFactory.INSTANCE,
                    new InMemoryTileCache(1), null, true, false, null);
        }
        return rendererLabeled;
    }

    /** Tên đường và địa danh trong vòng khoảng 2 km quanh vị trí này. */
    public List<OfflineLabelItem> queryNearbyLabels(double lat, double lon) {
        RoadSheet sheet = sheetAround(lat, lon);
        return sheet != null ? sheet.labelsAround(lat, lon, 68) : new ArrayList<OfflineLabelItem>();
    }

    /** Đường sá quanh vị trí này, lấy lại bản đã đọc nếu xe vẫn ở trong khu đó. @return null nếu không có bản đồ */
    private RoadSheet sheetAround(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
        synchronized (queryLock) {
            for (RoadSheet sheet : recentSheets) {
                if (sheet.isCentredOn(lat, lon)) return remember(sheet);
            }
            return queryFile == null ? null : remember(readSheet(lat, lon, 0.0));
        }
    }

    /** Đường sá trong bán kính này; với điểm ở xa xe thì chỉ đọc đúng vài ô cần thiết. */
    private RoadSheet sheetCovering(double lat, double lon, double radiusM) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
        synchronized (queryLock) {
            for (RoadSheet sheet : recentSheets) {
                if (sheet.covers(lat, lon, radiusM)) return sheet;
            }
            return queryFile == null ? null : readSheet(lat, lon, radiusM);
        }
    }

    private RoadSheet readSheet(double lat, double lon, double radiusM) {
        try {
            return radiusM > 0.0 ? RoadSheet.readCircle(queryFile, lat, lon, radiusM)
                    : RoadSheet.readAround(queryFile, lat, lon, 1);
        } catch (Throwable unreadable) {
            return null; // USB vừa bị rút hoặc tệp hỏng một đoạn
        }
    }

    private RoadSheet remember(RoadSheet sheet) {
        if (sheet == null) return null;
        recentSheets.remove(sheet);
        recentSheets.addFirst(sheet);
        while (recentSheets.size() > MAX_RECENT_SHEETS) recentSheets.removeLast();
        return sheet;
    }

    /**
     * Queries offline POIs and road maxspeed nodes directly from Mapsforge .map around (lat, lon).
     */
    public List<TrafficAlertStore.TrafficItem> queryNearbyTrafficPois(double lat, double lon) {
        List<TrafficAlertStore.TrafficItem> out = new ArrayList<>();
        if (Double.isNaN(lat) || Double.isNaN(lon)) return out;
        synchronized (queryLock) {
            if (queryFile == null) return out;
            try {
                int z = 14;
                int tx = lonToTileX(lon, z);
                int ty = latToTileY(lat, z);
                int maxIdx = (1 << z) - 1;
                Tile ul = new Tile(Math.max(0, tx - 1), Math.max(0, ty - 1), (byte) z, 256);
                Tile lr = new Tile(Math.min(maxIdx, tx + 1), Math.min(maxIdx, ty + 1), (byte) z, 256);
                MapReadResult res = queryFile.readMapData(ul, lr);
                if (res == null) return out;

                if (res.pointOfInterests != null) {
                    for (PointOfInterest poi : res.pointOfInterests) {
                        if (poi == null || poi.position == null || poi.tags == null) continue;
                        TrafficAlertStore.TrafficItem item = classifyMapTags(
                                poi.position.latitude, poi.position.longitude, poi.tags);
                        if (item != null) {
                            out.add(item);
                            if (out.size() >= 140) break;
                        }
                    }
                }
                if (res.ways != null && out.size() < 180) {
                    Set<String> seenWayLimits = new HashSet<>();
                    for (Way w : res.ways) {
                        if (w == null || w.tags == null || w.latLongs == null
                                || w.latLongs.length == 0 || w.latLongs[0].length == 0) {
                            continue;
                        }
                        int spd = extractExplicitMaxSpeed(w.tags);
                        if (spd >= 20 && spd <= 160) {
                            int mid = w.latLongs[0].length / 2;
                            double wLat = w.latLongs[0][mid].latitude;
                            double wLon = w.latLongs[0][mid].longitude;
                            String name = findTag(w.tags, "name");
                            String key = spd + "|" + Math.round(wLat * 200.0) + "|" + Math.round(wLon * 200.0);
                            if (seenWayLimits.add(key)) {
                                out.add(new TrafficAlertStore.TrafficItem(
                                        TrafficAlertStore.KIND_SPEED_LIMIT, wLat, wLon, spd,
                                        name.isEmpty() ? ("Tối đa " + spd + " km/h") : name, "map"));
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    /**
     * Finds the closest point on a main drivable road (excluding internal service/track aisles when
     * a real street exists within {@code maxRadiusM}) for snapping off-road POIs in BRouter.
     */
    public double[] findNearestMainRoadPoint(double lat, double lon, double maxRadiusM) {
        return findNearestMainRoadPoint(lat, lon, maxRadiusM, false);
    }

    public double[] findNearestMainRoadPoint(double lat, double lon, double maxRadiusM, boolean preferArterial) {
        RoadSheet sheet = sheetCovering(lat, lon, maxRadiusM);
        return sheet != null ? sheet.nearestMainRoadPoint(lat, lon, maxRadiusM, preferArterial) : null;
    }

    static double[] findNearestMainRoadPointOnMapFile(
            MapFile mapFile, double lat, double lon, double maxRadiusM, boolean preferArterial) {
        RoadSheet sheet = RoadSheet.readCircle(mapFile, lat, lon, maxRadiusM);
        return sheet != null ? sheet.nearestMainRoadPoint(lat, lon, maxRadiusM, preferArterial) : null;
    }

    /** Tìm tên đường, địa danh quanh xe trong bản đồ trên máy. */
    public List<RouteResolver.PlaceResult> searchOfflinePlaces(
            String query, double biasLat, double biasLon, boolean hasBias, int maxResults) {
        NearbyPlaces places = hasBias ? placesAround(biasLat, biasLon) : null;
        return places != null ? places.search(query, biasLat, biasLon, maxResults)
                : new ArrayList<RouteResolver.PlaceResult>();
    }

    /** Lần đầu trong mỗi vùng phải đọc bản đồ mất một hai giây, nên màn hình tìm đường gọi trước lúc vừa mở. */
    NearbyPlaces placesAround(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return null;
        synchronized (queryLock) {
            if (nearbyPlaces != null && nearbyPlaces.isCentredOn(lat, lon)) return nearbyPlaces;
            if (queryFile == null) return null;
            try {
                nearbyPlaces = NearbyPlaces.read(queryFile, lat, lon);
            } catch (Throwable unreadable) {
                nearbyPlaces = null;
            }
            return nearbyPlaces;
        }
    }

    static List<RouteResolver.PlaceResult> searchOfflinePlacesOnMapFile(
            MapFile mapFile, String query, double biasLat, double biasLon, int maxResults) {
        return NearbyPlaces.read(mapFile, biasLat, biasLon).search(query, biasLat, biasLon, maxResults);
    }

    /**
     * Resolves active speed limit (km/h) on the nearest road segment in offline .map.
     */
    public int queryRoadSpeedLimitAt(double lat, double lon) {
        RoadWayMatch match = queryNearestRoadMatch(lat, lon);
        if (match == null) return 0;
        return match.hasExplicitMaxSpeed ? match.explicitMaxSpeedKmh : match.inferredSpeedKmh;
    }

    /**
     * Returns {nearestStreetNameOrRef, highwayTag, speedLimitStr} from offline .map.
     */
    public String[] queryRoadInfoAt(double lat, double lon) {
        RoadWayMatch match = queryNearestRoadMatch(lat, lon);
        if (match == null) return null;
        int spd = match.hasExplicitMaxSpeed ? match.explicitMaxSpeedKmh : match.inferredSpeedKmh;
        return new String[]{match.roadName, match.highwayTag, String.valueOf(spd)};
    }

    /**
     * Con đường gần nhất ô tô đi được, tách rõ giới hạn tốc độ ghi trên bản đồ với mức chỉ suy ra từ loại đường.
     */
    public RoadWayMatch queryNearestRoadMatch(double lat, double lon) {
        RoadSheet sheet = sheetAround(lat, lon);
        return sheet != null ? sheet.match(lat, lon, 160.0) : null;
    }

    /**
     * Tên con đường xe sẽ đi vào sau chỗ rẽ. Dò ở phía trước chỗ rẽ chứ không ở ngay giao lộ, để không lấy nhầm tên
     * đường cắt ngang.
     */
    public String queryOutgoingStreetName(double turnLat, double turnLon, double aheadLat, double aheadLon) {
        if (Double.isNaN(turnLat) || Double.isNaN(turnLon)) return "";
        boolean hasAhead = !Double.isNaN(aheadLat) && !Double.isNaN(aheadLon);
        double reach = 220.0 + (hasAhead ? RouteResolver.distanceMeters(turnLat, turnLon, aheadLat, aheadLon) : 0.0);
        RoadSheet sheet = sheetCovering(turnLat, turnLon, reach);
        if (sheet == null) return "";
        if (hasAhead) {
            RoadWayMatch halfway = sheet.match(turnLat + (aheadLat - turnLat) * 0.55,
                    turnLon + (aheadLon - turnLon) * 0.55, 55.0);
            if (halfway != null && !halfway.roadName.isEmpty()) return halfway.roadName;
            RoadWayMatch ahead = sheet.match(aheadLat, aheadLon, 85.0);
            if (ahead != null && !ahead.roadName.isEmpty()) return ahead.roadName;
        }
        RoadWayMatch atTurn = sheet.match(turnLat, turnLon, 95.0);
        return atTurn != null ? atTurn.roadName : "";
    }

    static RoadWayMatch queryWayMatchOnMapFile(MapFile mapFile, double lat, double lon) {
        RoadSheet sheet = RoadSheet.readAround(mapFile, lat, lon, 1);
        return sheet != null ? sheet.match(lat, lon, 160.0) : null;
    }

    static boolean isUrbanStreetName(String nm) {
        if (nm == null || nm.length() < 4) return false;
        String folded = RouteResolver.foldVietnamese(nm);
        if (folded.startsWith("quoc lo") || folded.startsWith("tinh lo")
                || folded.startsWith("cao toc") || folded.startsWith("duong cao toc")
                || folded.startsWith("duong tinh") || folded.startsWith("duong tranh")
                || folded.startsWith("duong bo ven bien") || folded.startsWith("duong ven bien")
                || folded.startsWith("ql.") || folded.startsWith("ct.") || folded.startsWith("dt.")) {
            return false;
        }
        return folded.startsWith("duong ") || folded.startsWith("pho ")
                || folded.startsWith("ngo ") || folded.startsWith("hem ")
                || folded.startsWith("ngach ") || folded.startsWith("dai lo ");
    }

    static int highwayMatchRank(String hw) {
        if (hw == null || hw.isEmpty()) return 0;
        switch (hw.toLowerCase(Locale.ROOT)) {
            case "motorway":
                return 7;
            case "trunk":
                return 6;
            case "motorway_link":
            case "trunk_link":
            case "primary":
                return 5;
            case "secondary":
                return 4;
            case "primary_link":
            case "secondary_link":
            case "tertiary":
                return 3;
            case "tertiary_link":
            case "unclassified":
                return 2;
            case "residential":
            case "living_street":
                return 1;
            default:
                return 0;
        }
    }

    public static int extractExplicitMaxSpeed(List<Tag> tags) {
        if (tags == null || tags.isEmpty()) return 0;
        int spd = TrafficAlertStore.parseSpeedLimitValue(findTag(tags, "maxspeed"));
        if (spd >= 20) return spd;
        spd = TrafficAlertStore.parseSpeedLimitValue(findTag(tags, "maxspeed:forward"));
        if (spd >= 20) return spd;
        spd = TrafficAlertStore.parseSpeedLimitValue(findTag(tags, "maxspeed:backward"));
        if (spd >= 20) return spd;
        spd = TrafficAlertStore.parseSpeedLimitValue(findTag(tags, "zone:maxspeed"));
        if (spd >= 20) return spd;
        String sign = findTag(tags, "traffic_sign");
        if (!sign.isEmpty()) {
            spd = TrafficAlertStore.parseTrafficSignSpeedLimit(sign);
            if (spd >= 20) return spd;
        }
        return 0;
    }

    public static boolean isDrivableCarHighway(String hw) {
        if (hw == null || hw.isEmpty()) return false;
        String low = hw.toLowerCase(Locale.ROOT);
        return !"footway".equals(low)
                && !"path".equals(low)
                && !"steps".equals(low)
                && !"pedestrian".equals(low)
                && !"cycleway".equals(low)
                && !"bridleway".equals(low)
                && !"corridor".equals(low)
                && !"proposed".equals(low)
                && !"construction".equals(low)
                && !"platform".equals(low)
                && !"via_ferrata".equals(low)
                && !"raceway".equals(low);
    }

    static boolean isMinorAccessHighway(String hw) {
        if (hw == null) return false;
        String low = hw.toLowerCase(Locale.ROOT);
        return "service".equals(low) || "track".equals(low);
    }

    private static TrafficAlertStore.TrafficItem classifyMapTags(double lat, double lon, List<Tag> tags) {
        String hw = findTag(tags, "highway");
        String barrier = findTag(tags, "barrier");
        String amenity = findTag(tags, "amenity");
        String manMade = findTag(tags, "man_made");
        String survZone = findTag(tags, "surveillance:zone");
        String survType = findTag(tags, "surveillance:type");
        String surv = findTag(tags, "surveillance");
        String enforcement = findTag(tags, "enforcement");
        String name = findTag(tags, "name");
        int spd = extractExplicitMaxSpeed(tags);

        boolean isCam = "speed_camera".equals(hw)
                || "maxspeed".equals(enforcement)
                || ("surveillance".equals(manMade)
                && ("traffic".equalsIgnoreCase(survZone)
                || "ALPR".equalsIgnoreCase(survType)
                || "traffic".equalsIgnoreCase(surv)));
        if (isCam) {
            return new TrafficAlertStore.TrafficItem(TrafficAlertStore.KIND_CAMERA, lat, lon, spd,
                    name.isEmpty() ? "Camera tốc độ" : name, "map");
        }
        if ("toll_booth".equals(barrier)) {
            return new TrafficAlertStore.TrafficItem(TrafficAlertStore.KIND_TOLL, lat, lon, spd,
                    name.isEmpty() ? "Trạm thu phí" : name, "map");
        }
        if ("traffic_signals".equals(hw)) {
            return new TrafficAlertStore.TrafficItem(TrafficAlertStore.KIND_TRAFFIC_LIGHT, lat, lon, 0,
                    name.isEmpty() ? "Đèn giao thông" : name, "map");
        }
        if ("rest_area".equals(hw) || "services".equals(hw)) {
            return new TrafficAlertStore.TrafficItem(TrafficAlertStore.KIND_REST_AREA, lat, lon, 0,
                    name.isEmpty() ? "Trạm dừng nghỉ" : name, "map");
        }
        if ("fuel".equals(amenity)) {
            return new TrafficAlertStore.TrafficItem(TrafficAlertStore.KIND_FUEL, lat, lon, 0,
                    name.isEmpty() ? "Trạm xăng" : name, "map");
        }
        if ("parking".equals(amenity)) {
            return new TrafficAlertStore.TrafficItem(TrafficAlertStore.KIND_PARKING, lat, lon, 0,
                    name.isEmpty() ? "Bãi đỗ xe" : name, "map");
        }
        if (spd >= 20 && spd <= 160) {
            return new TrafficAlertStore.TrafficItem(TrafficAlertStore.KIND_SPEED_LIMIT, lat, lon, spd,
                    name.isEmpty() ? ("Tối đa " + spd + " km/h") : name, "map");
        }
        return null;
    }

    /**
     * Scans Vietnam overview tiles (z=10..12) in downloaded .map into OfflinePlaceIndex (~few seconds).
     */
    public int indexOverviewPlacesInto(OfflinePlaceIndex index) {
        if (index == null) return 0;
        final MapFile source;
        synchronized (queryLock) {
            source = queryFile;
        }
        if (source == null) return 0;
        List<OfflinePlaceIndex.PlaceEntry> batch = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try {
            // Scan Vietnam bbox at z=10 for cities/towns/highways/major POIs
            int z = 10;
            int minX = lonToTileX(102.1, z);
            int maxX = lonToTileX(109.6, z);
            int minY = latToTileY(23.4, z);
            int maxY = latToTileY(8.4, z);
            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    Tile t = new Tile(x, y, (byte) z, 256);
                    MapReadResult res;
                    // Giữ khóa từng ô một, để việc tra tên đường quanh xe vẫn chen vào được trong lúc quét cả nước.
                    synchronized (queryLock) {
                        if (queryFile != source) return 0;
                        if (!source.supportsTile(t)) continue;
                        res = source.readPoiData(t);
                    }
                    if (res == null || res.pointOfInterests == null) continue;
                    for (PointOfInterest poi : res.pointOfInterests) {
                        if (poi == null || poi.position == null || poi.tags == null) continue;
                        String name = findTag(poi.tags, "name");
                        if (name.length() < 2) continue;
                        String kind = inferPoiSubtitle(poi.tags);
                        if (kind.isEmpty()) continue;
                        String key = RouteResolver.foldVietnamese(name) + "|"
                                + Math.round(poi.position.latitude * 50.0) + "|"
                                + Math.round(poi.position.longitude * 50.0);
                        if (seen.add(key)) {
                            batch.add(new OfflinePlaceIndex.PlaceEntry(
                                    name, kind, poi.position.latitude, poi.position.longitude, 2));
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (!batch.isEmpty()) {
            index.upsertPlacesBatch(batch);
        }
        return batch.size();
    }

    static String inferPoiSubtitle(List<Tag> tags) {
        String place = findTag(tags, "place");
        if ("city".equals(place)) return "Thành phố (Offline)";
        if ("town".equals(place)) return "Thị xã / Đô thị (Offline)";
        if ("village".equals(place) || "suburb".equals(place) || "quarter".equals(place)) {
            return "Khu vực / Xã / Phường";
        }
        String am = findTag(tags, "amenity");
        if ("hospital".equals(am)) return "Bệnh viện (Offline)";
        if ("bus_station".equals(am)) return "Bến xe (Offline)";
        if ("fuel".equals(am)) return "Trạm xăng (Offline)";
        if ("school".equals(am) || "university".equals(am)) return "Trường học (Offline)";
        if ("aeroway".equals(findTagKeyPresent(tags, "aeroway"))) return "Sân bay (Offline)";
        return "";
    }

    private static String findTagKeyPresent(List<Tag> tags, String key) {
        for (Tag t : tags) {
            if (t != null && key.equals(t.key)) return t.key;
        }
        return "";
    }

    static String findTag(List<Tag> tags, String key) {
        for (Tag t : tags) {
            if (t != null && key.equals(t.key) && t.value != null) {
                return t.value.trim();
            }
        }
        return "";
    }

    public void close() {
        synchronized (lock) {
            closeLocked();
        }
    }

    private void closeLocked() {
        available = false;
        for (int i = 0; i < renderThemes.length; i++) {
            if (renderThemes[i] == null) continue;
            try {
                renderThemes[i].decrementRefCount();
            } catch (Throwable ignored) {
            }
            renderThemes[i] = null;
        }
        if (mapFile != null) {
            try {
                mapFile.close();
            } catch (Throwable ignored) {
            }
            mapFile = null;
        }
        synchronized (queryLock) {
            recentSheets.clear();
            nearbyPlaces = null;
            if (queryFile != null) {
                try {
                    queryFile.close();
                } catch (Throwable ignored) {
                }
                queryFile = null;
            }
        }
        currentSourceFile = null;
        rendererLabeled = null;
        rendererLabelFree = null;
    }

    private static int lonToTileX(double lon, int z) {
        return (int) Math.floor((lon + 180.0) / 360.0 * (1 << z));
    }

    private static int latToTileY(double lat, int z) {
        double rad = Math.toRadians(lat);
        return (int) Math.floor((1.0 - Math.log(Math.tan(rad) + 1.0 / Math.cos(rad)) / Math.PI) / 2.0 * (1 << z));
    }
}
