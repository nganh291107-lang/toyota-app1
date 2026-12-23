package com.car.kitkatlauncher;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteStatement;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Offline SQLite + Overpass + KML/GeoJSON + .map POI/Speed-Limit/Camera alert store (API 16+).
 * Sources:
 *  1) Offline .map POIs & maxspeed/highway tags (via OfflineVectorTileProvider)
 *  2) OpenStreetMap Overpass open sync (highway=speed_camera, maxspeed, traffic_signals, toll_booth, fuel, parking)
 *  3) Local .kml / .geojson files placed in /CarKitKatMaps or USB + 1-tap driver quick reports.
 */
public final class TrafficAlertStore extends SQLiteOpenHelper {

    public static final int KIND_SPEED_LIMIT = 1;
    public static final int KIND_CAMERA = 2;
    public static final int KIND_TRAFFIC_LIGHT = 3;
    public static final int KIND_TOLL = 4;
    public static final int KIND_FUEL = 5;
    public static final int KIND_PARKING = 6;
    public static final int KIND_REST_AREA = 7;

    public static final String SOURCE_MAP_MAXSPEED = "OSM .map maxspeed";
    public static final String SOURCE_OVERPASS_CACHE = "OSM Overpass cache";
    public static final String SOURCE_BUNDLED_VN_OSM = "OSM Việt Nam offline";
    public static final String SOURCE_USER_REPORT = "Báo cáo tài xế offline";
    public static final String SOURCE_KML_IMPORT = "KML / GeoJSON cảnh báo";
    public static final String SOURCE_TT38_EXPRESSWAY = "tt38_motorway";
    public static final String SOURCE_TT38_LINK = "tt38_link";
    public static final String SOURCE_TT38_ALLEY = "tt38_alley";
    public static final String SOURCE_TT38_RESIDENTIAL = "tt38_residential";
    public static final String SOURCE_TT38_URBAN_DUAL = "tt38_urban_dual";
    public static final String SOURCE_TT38_URBAN_2WAY = "tt38_urban_2way";
    public static final String SOURCE_TT38_RURAL_DUAL = "tt38_rural_dual";
    public static final String SOURCE_TT38_RURAL_2WAY = "tt38_rural_2way";
    public static final String SOURCE_TT38_TERTIARY_URBAN = "tt38_tertiary_urban";
    public static final String SOURCE_TT38_TERTIARY_RURAL = "tt38_tertiary_rural";
    public static final String SOURCE_INFERRED_HIGHWAY = "Suy luận loại đường (OSM chưa gắn maxspeed)";
    public static final String SOURCE_NONE = "Chưa có OSM maxspeed";

    public static final class SpeedLimitInfo {
        public final int limitKmh;
        public final String roadName;
        public final String source;
        public final boolean verifiedOsm;
        public final int cameraLimitKmh;
        public final int nearestCameraDistM;

        public SpeedLimitInfo(
                int limitKmh,
                String roadName,
                String source,
                boolean verifiedOsm,
                int cameraLimitKmh,
                int nearestCameraDistM) {
            this.limitKmh = limitKmh;
            this.roadName = roadName != null ? roadName : "";
            this.source = source != null ? source : "";
            this.verifiedOsm = verifiedOsm;
            this.cameraLimitKmh = cameraLimitKmh;
            this.nearestCameraDistM = nearestCameraDistM;
        }
    }

    public static final class TrafficItem {
        public final int kind;
        public final double lat;
        public final double lon;
        public final int speedLimitKmh;
        public final String label;
        public final String source; // "osm", "map", "kml", "user"

        public TrafficItem(int kind, double lat, double lon, int speedLimitKmh, String label, String source) {
            this.kind = kind;
            this.lat = lat;
            this.lon = lon;
            this.speedLimitKmh = speedLimitKmh;
            this.label = label != null ? label : "";
            this.source = source != null ? source : "";
        }
    }

    private static final String DB_NAME = "traffic_alerts_v1.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE = "traffic_items";
    /**
     * Dựng sẵn từ gói dạng chữ app/speed-data/offline_vn_speed_limits.tsv.gz; BundledSpeedCacheTest bảo đảm hai tệp khớp
     * nhau. Trong gói cài tệp này không được nén (noCompress) thì mới ánh xạ thẳng vào bộ nhớ được.
     */
    static final String BUNDLED_VN_INDEX_ASSET = "vn_speed_index.bin";
    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private static final double BUNDLED_VN_MAX_MATCH_DIST_M = 55.0;
    private static final double BUNDLED_VN_CAMERA_DIST_M = 600.0;
    private static final String[] OVERPASS_ENDPOINTS = new String[]{
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://overpass.openstreetmap.fr/api/interpreter"
    };
    private static final Pattern SPEED_NUM_PATTERN = Pattern.compile("(\\d{2,3})");
    private static final Pattern SIGN_BRACKET_NUM_PATTERN = Pattern.compile("[\\[(](\\d{2,3})[\\])]");
    private static final Pattern SIGN_SUFFIX_NUM_PATTERN = Pattern.compile("-(\\d{2,3})\\s*$");

    /**
     * Giới hạn tốc độ và camera cả nước (hơn 334 nghìn điểm), chia theo ô lưới khoảng 2,2 km.
     *
     * Dữ liệu nằm nguyên trong tệp và được ánh xạ vào bộ nhớ chứ không chép vào vùng nhớ Java: mở là dùng được ngay, và khi
     * máy thiếu RAM thì Android tự bỏ bớt phần không dùng rồi đọc lại sau. Chép hết vào vùng nhớ Java tốn gần 7 MB suốt
     * lúc app chạy.
     */
    public static final class BundledVnSpeedIndex {
        private static final double GRID_SCALE = 50.0;

        public static final class MatchResult {
            public int limitKmh;
            public String roadName = "";
            public int cameraLimitKmh;
            public double nearestCameraDistM = -1.0;
            public double matchDistanceM = -1.0;
        }

        private static final class ConsensusBucket {
            final int limitKmh;
            final String roadKey;
            String bestRoadName = "";
            double bestRoadNameWeight = -1.0;
            double totalWeight = 0.0;
            double minDistM = Double.MAX_VALUE;
            boolean hasAnchorWithinMaxDist = false;

            ConsensusBucket(int limitKmh, String roadKey) {
                this.limitKmh = limitKmh;
                this.roadKey = roadKey;
            }
        }

        /** Tên đường đã đọc ra khỏi tệp, kèm dạng rút gọn dùng để so sánh. */
        private static final class RoadName {
            final int id;
            final String text;
            /** Rỗng nếu chỉ là nhãn chung chung như "Tối đa 50 km/h". */
            final String clean;
            final String key;

            RoadName(int id, String text) {
                this.id = id;
                this.text = text;
                clean = isGenericSpeedLabel(text) ? "" : text.trim();
                key = normalizeConsensusRoadKey(clean);
            }
        }

        /** Các điểm của một ô lưới, chép ra mảng thường để tính cho nhanh. Mỗi luồng có một bộ riêng, dùng lại mãi. */
        private static final class CellPoints {
            static final int BYTES_PER_POINT = 17;
            int size;
            byte[] raw = new byte[0];
            float[] lats;
            float[] lons;
            int[] nameIds;
            short[] limits;
            short[] bearings;
            byte[] kinds;

            void read(ByteBuffer from, int points) {
                size = points;
                if (raw.length < points * BYTES_PER_POINT) {
                    int cap = Math.max(256, points + points / 2);
                    raw = new byte[cap * BYTES_PER_POINT];
                    lats = new float[cap];
                    lons = new float[cap];
                    nameIds = new int[cap];
                    limits = new short[cap];
                    bearings = new short[cap];
                    kinds = new byte[cap];
                }
                from.get(raw, 0, points * BYTES_PER_POINT);
                ByteBuffer in = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
                in.asFloatBuffer().get(lats, 0, points);
                in.position(points * 4);
                in.asFloatBuffer().get(lons, 0, points);
                in.position(points * 8);
                in.asIntBuffer().get(nameIds, 0, points);
                in.position(points * 12);
                in.asShortBuffer().get(limits, 0, points);
                in.position(points * 14);
                in.asShortBuffer().get(bearings, 0, points);
                in.position(points * 16);
                in.get(kinds, 0, points);
            }
        }

        private static final ThreadLocal<CellPoints> POINTS = new ThreadLocal<CellPoints>() {
            @Override
            protected CellPoints initialValue() {
                return new CellPoints();
            }
        };

        private static final int MAGIC = 0x33534E56; // "VNS3"
        private static final int HEADER_BYTES = 24;
        private static final int CACHED_NAMES = 256;

        /*
         * Bố cục tệp, số ghi theo little-endian:
         *   đầu tệp      MAGIC, số điểm, số ô, số tên đường, số byte tên đường, số camera
         *   ô lưới       khóa các ô xếp tăng dần (long), rồi điểm đầu tiên của từng ô (int)
         *   điểm         mỗi ô một khối liền nhau nên chỉ phải đọc một chỗ; khối cuối là bản chép của mọi camera
         *   tên đường    vị trí bắt đầu từng tên (int), rồi chữ UTF-8
         *   cuối tệp     MAGIC
         */
        private final ByteBuffer data;
        private final int count;
        private final int names;
        private final long[] cellKeys;
        private final int[] cellStarts;
        private final int pointsAt;
        private final int nameStartsAt;
        private final int nameBytesAt;
        private final RoadName[] recentNames = new RoadName[CACHED_NAMES];

        private BundledVnSpeedIndex(ByteBuffer data, int count, int cells, int names, int cameras) {
            this.data = data;
            this.count = count;
            this.names = names;
            cellKeys = new long[cells];
            for (int i = 0; i < cells; i++) cellKeys[i] = data.getLong(HEADER_BYTES + i * 8);
            cellStarts = new int[cells + 2];
            for (int i = 0; i < cellStarts.length; i++) cellStarts[i] = data.getInt(HEADER_BYTES + cells * 8 + i * 4);
            pointsAt = HEADER_BYTES + cells * 8 + cellStarts.length * 4;
            nameStartsAt = pointsAt + (count + cameras) * CellPoints.BYTES_PER_POINT;
            nameBytesAt = nameStartsAt + (names + 1) * 4;
        }

        /** @return null nếu dữ liệu hỏng, thiếu hoặc khác định dạng */
        static BundledVnSpeedIndex open(ByteBuffer raw) {
            ByteBuffer data = raw.duplicate().order(ByteOrder.LITTLE_ENDIAN);
            if (data.limit() < HEADER_BYTES || data.getInt(0) != MAGIC) return null;
            int count = data.getInt(4);
            int cells = data.getInt(8);
            int names = data.getInt(12);
            int nameBytes = data.getInt(16);
            int cameras = data.getInt(20);
            if (count < 0 || count > 2_000_000 || cells < 0 || cells > count || cameras < 0 || cameras > count
                    || names <= 0 || names > count + 1 || nameBytes < 0 || nameBytes > (32 << 20)
                    || data.limit() != sizeOf(count, cells, names, nameBytes, cameras)
                    || data.getInt(data.limit() - 4) != MAGIC) {
                return null;
            }
            BundledVnSpeedIndex index = new BundledVnSpeedIndex(data, count, cells, names, cameras);
            int[] starts = index.cellStarts;
            for (int i = 1; i < starts.length; i++) {
                if (starts[i] < starts[i - 1]) return null;
            }
            return starts[0] == 0 && starts[cells] == count && starts[cells + 1] == count + cameras ? index : null;
        }

        private static int sizeOf(int count, int cells, int names, int nameBytes, int cameras) {
            return HEADER_BYTES + cells * 8 + (cells + 2) * 4 + (count + cameras) * CellPoints.BYTES_PER_POINT
                    + (names + 1) * 4 + nameBytes + 4;
        }

        /** Xếp dữ liệu theo đúng định dạng tệp {@link #BUNDLED_VN_INDEX_ASSET}. */
        static ByteBuffer encode(float[] lats, float[] lons, byte[] kinds, short[] limits, short[] bearings,
                                 int[] nameIds, String[] roadNames, long[] cellKeys, int[] cellStarts) {
            int count = lats.length;
            int[] order = new int[count * 2];
            int cameras = 0;
            for (int i = 0; i < count; i++) {
                order[i] = i;
                if (kinds[i] == KIND_CAMERA) order[count + cameras++] = i;
            }
            byte[][] encoded = new byte[roadNames.length][];
            int nameBytes = 0;
            for (int i = 0; i < encoded.length; i++) {
                encoded[i] = roadNames[i].getBytes(UTF_8);
                nameBytes += encoded[i].length;
            }
            ByteBuffer b = ByteBuffer.allocate(
                    sizeOf(count, cellKeys.length, encoded.length, nameBytes, cameras)).order(ByteOrder.LITTLE_ENDIAN);
            b.putInt(MAGIC).putInt(count).putInt(cellKeys.length).putInt(encoded.length).putInt(nameBytes).putInt(cameras);
            for (long v : cellKeys) b.putLong(v);
            for (int v : cellStarts) b.putInt(v);
            b.putInt(count + cameras);
            for (int cell = 0; cell <= cellKeys.length; cell++) {
                int from = cellStarts[cell];
                int to = cell < cellKeys.length ? cellStarts[cell + 1] : count + cameras;
                for (int i = from; i < to; i++) b.putFloat(lats[order[i]]);
                for (int i = from; i < to; i++) b.putFloat(lons[order[i]]);
                for (int i = from; i < to; i++) b.putInt(nameIds[order[i]]);
                for (int i = from; i < to; i++) b.putShort(limits[order[i]]);
                for (int i = from; i < to; i++) b.putShort(bearings[order[i]]);
                for (int i = from; i < to; i++) b.put(kinds[order[i]]);
            }
            int start = 0;
            for (byte[] name : encoded) {
                b.putInt(start);
                start += name.length;
            }
            b.putInt(start);
            for (byte[] name : encoded) b.put(name);
            b.putInt(MAGIC);
            b.rewind();
            return b;
        }

        byte[] toBytes() {
            byte[] out = new byte[data.limit()];
            readerAt(0).get(out);
            return out;
        }

        /** Bản riêng của vùng dữ liệu, đặt sẵn vị trí đọc; mỗi lần gọi một bản nên nhiều luồng cùng đọc được. */
        private ByteBuffer readerAt(int at) {
            ByteBuffer view = data.duplicate().order(ByteOrder.LITTLE_ENDIAN);
            view.position(at);
            return view;
        }

        private CellPoints readCell(int cell) {
            CellPoints points = POINTS.get();
            int from = cellStarts[cell];
            points.read(readerAt(pointsAt + from * CellPoints.BYTES_PER_POINT), cellStarts[cell + 1] - from);
            return points;
        }

        /** Đọc thử ô đầu và ô cuối xem điểm có nằm đúng ô của nó không. */
        boolean readsBackCorrectly() {
            if (count == 0) return true;
            for (int cell : new int[]{0, cellKeys.length - 1}) {
                double latMiddle = (int) (cellKeys[cell] >> 32) + 0.5;
                double lonMiddle = (int) cellKeys[cell] + 0.5;
                CellPoints points = readCell(cell);
                for (int i = 0; i < points.size; i++) {
                    if (Math.abs(points.lats[i] * GRID_SCALE - latMiddle) > 0.51
                            || Math.abs(points.lons[i] * GRID_SCALE - lonMiddle) > 0.51
                            || points.nameIds[i] < 0 || points.nameIds[i] >= names) {
                        return false;
                    }
                }
            }
            return true;
        }

        private CellPoints readCameras() {
            return readCell(cellKeys.length);
        }

        /** @return số thứ tự ô lưới, âm nếu ô này không có dữ liệu */
        private int findCell(int latCell, int lonCell) {
            return Arrays.binarySearch(cellKeys, packCellKey(latCell, lonCell));
        }

        /** Quanh xe chỉ có vài tên đường lặp đi lặp lại, nên nhớ những tên vừa đọc. */
        private RoadName nameOf(int id) {
            int slot = id & (CACHED_NAMES - 1);
            RoadName known = recentNames[slot]; // hai luồng ghi đè lên nhau cũng chỉ mất công đọc lại
            if (known != null && known.id == id) return known;
            int start = data.getInt(nameStartsAt + id * 4);
            byte[] bytes = new byte[data.getInt(nameStartsAt + id * 4 + 4) - start];
            readerAt(nameBytesAt + start).get(bytes);
            RoadName read = new RoadName(id, new String(bytes, UTF_8));
            recentNames[slot] = read;
            return read;
        }

        public int size() {
            return count;
        }

        public int getBundledCameraCount() {
            return cellStarts[cellKeys.length + 1] - count;
        }

        public int getCellCount() {
            return cellKeys.length;
        }

        public int getUniqueRoadNameCount() {
            return names;
        }

        private static long packCellKey(int latCell, int lonCell) {
            return (((long) latCell) << 32) | (lonCell & 0xFFFFFFFFL);
        }

        public MatchResult queryMatch(
                double lat,
                double lon,
                String wayRoadName,
                double maxSpeedDistM,
                double maxCameraDistM) {
            return queryMatch(lat, lon, wayRoadName, "", Float.NaN, maxSpeedDistM, maxCameraDistM);
        }

        public MatchResult queryMatch(
                double lat,
                double lon,
                String wayRoadName,
                float carBearingDeg,
                double maxSpeedDistM,
                double maxCameraDistM) {
            return queryMatch(lat, lon, wayRoadName, "", carBearingDeg, maxSpeedDistM, maxCameraDistM);
        }

        public MatchResult queryMatch(
                double lat,
                double lon,
                String wayRoadName,
                String hintRoadName,
                float carBearingDeg,
                double maxSpeedDistM,
                double maxCameraDistM) {
            MatchResult res = new MatchResult();
            if (count == 0) return res;
            double consensusRadM = Math.max(maxSpeedDistM, 85.0);
            double maxRadM = Math.max(consensusRadM, maxCameraDistM);
            double degWindow = maxRadM / 111000.0 + 0.0015;
            int baseLatCell = (int) Math.floor(lat * GRID_SCALE);
            int baseLonCell = (int) Math.floor(lon * GRID_SCALE);

            String wayHint = wayRoadName != null ? wayRoadName.trim() : "";
            String fallbackHint = hintRoadName != null ? hintRoadName.trim() : "";
            boolean hasCarBearing = !Float.isNaN(carBearingDeg) && !Float.isInfinite(carBearingDeg);

            double bestCamDist = Double.MAX_VALUE;
            int bestCamLimit = 0;

            List<ConsensusBucket> buckets = new ArrayList<>(8);
            RoadName comparedRoad = null; // các điểm kề nhau thường cùng một đường, khỏi so lại tên
            double comparedMult = 1.0;

            for (int dLat = -1; dLat <= 1; dLat++) {
                for (int dLon = -1; dLon <= 1; dLon++) {
                    int cell = findCell(baseLatCell + dLat, baseLonCell + dLon);
                    if (cell < 0) continue;
                    CellPoints points = readCell(cell);
                    for (int i = 0; i < points.size; i++) {
                        double pLat = points.lats[i];
                        double pLon = points.lons[i];
                        if (Math.abs(pLat - lat) > degWindow || Math.abs(pLon - lon) > degWindow) {
                            continue;
                        }
                        double distM = RouteResolver.distanceMeters(lat, lon, pLat, pLon);
                        int kind = points.kinds[i];
                        int limit = points.limits[i] & 0xFFFF;

                        if (kind == KIND_CAMERA && distM <= maxCameraDistM && distM < bestCamDist) {
                            bestCamDist = distM;
                            bestCamLimit = limit >= 20 ? limit : 0;
                        }
                        if (limit < 20 || (kind != KIND_SPEED_LIMIT && kind != KIND_CAMERA)
                                || distM > consensusRadM) {
                            continue;
                        }
                        RoadName road = nameOf(points.nameIds[i]);
                        if (road != comparedRoad) {
                            comparedRoad = road;
                            comparedMult = nameWeight(wayHint, fallbackHint, road);
                        }
                        double nameMult = comparedMult;
                        if (road.clean.isEmpty() && distM > 12.0) {
                            nameMult *= 0.80;
                        }
                        double dirMult = 1.0;
                        short pBrg = points.bearings[i];
                        if (hasCarBearing && pBrg >= 0) {
                            float diff = RouteResolver.angularDiffDeg(carBearingDeg, pBrg);
                            if (diff <= 40f) {
                                dirMult = 1.8;
                            } else if (diff <= 75f) {
                                dirMult = 0.85;
                            } else if (diff <= 115f) {
                                dirMult = 0.20;
                            } else {
                                dirMult = 0.03;
                            }
                        }
                        double w = 1.0 / ((distM + 6.0) * (distM + 6.0)) * nameMult * dirMult;

                        ConsensusBucket bucket = null;
                        for (int bIdx = 0; bIdx < buckets.size(); bIdx++) {
                            ConsensusBucket existing = buckets.get(bIdx);
                            if (existing.limitKmh == limit && existing.roadKey.equals(road.key)) {
                                bucket = existing;
                                break;
                            }
                        }
                        if (bucket == null) {
                            bucket = new ConsensusBucket(limit, road.key);
                            buckets.add(bucket);
                        }
                        bucket.totalWeight += w;
                        if (distM <= maxSpeedDistM) {
                            bucket.hasAnchorWithinMaxDist = true;
                        }
                        if (distM < bucket.minDistM) {
                            bucket.minDistM = distM;
                        }
                        if (!road.clean.isEmpty() && w > bucket.bestRoadNameWeight) {
                            bucket.bestRoadNameWeight = w;
                            bucket.bestRoadName = road.clean;
                        }
                    }
                }
            }
            ConsensusBucket winner = null;
            for (int bIdx = 0; bIdx < buckets.size(); bIdx++) {
                ConsensusBucket b = buckets.get(bIdx);
                if (!b.hasAnchorWithinMaxDist) continue;
                if (winner == null || b.totalWeight > winner.totalWeight) {
                    winner = b;
                }
            }
            if (winner != null) {
                res.limitKmh = winner.limitKmh;
                res.roadName = winner.bestRoadName;
                res.matchDistanceM = winner.minDistM;
            }
            if (bestCamDist < Double.MAX_VALUE) {
                res.nearestCameraDistM = bestCamDist;
                res.cameraLimitKmh = bestCamLimit;
            }
            return res;
        }

        /** Điểm này đáng tin tới đâu xét theo tên đường xe đang đi. */
        private static double nameWeight(String wayHint, String fallbackHint, RoadName road) {
            if (road.clean.isEmpty()) return 1.0;
            if (!wayHint.isEmpty()) {
                if (!roadNamesLooselyMatch(wayHint, road.clean)) return 0.25;
                return normalizeConsensusRoadKey(wayHint).equals(road.key) ? 12.0 : 5.0;
            }
            if (fallbackHint.isEmpty()) return 1.0;
            return roadNamesLooselyMatch(fallbackHint, road.clean) ? 2.2 : 0.85;
        }

        void queryNearbyInto(
                double lat,
                double lon,
                double maxRadiusM,
                int maxSpeedItemsToAdd,
                List<TrafficItem> out) {
            if (count == 0 || out == null) return;
            double degWindow = maxRadiusM / 111000.0 + 0.002;
            int cellRad = Math.max(1, (int) Math.ceil((maxRadiusM / 111000.0) * GRID_SCALE) + 1);
            int baseLatCell = (int) Math.floor(lat * GRID_SCALE);
            int baseLonCell = (int) Math.floor(lon * GRID_SCALE);
            int addedSpeed = 0;

            for (int dLat = -cellRad; dLat <= cellRad; dLat++) {
                for (int dLon = -cellRad; dLon <= cellRad; dLon++) {
                    int cell = findCell(baseLatCell + dLat, baseLonCell + dLon);
                    if (cell < 0) continue;
                    CellPoints points = readCell(cell);
                    for (int i = 0; i < points.size; i++) {
                        int kind = points.kinds[i];
                        if (kind == KIND_SPEED_LIMIT && addedSpeed >= maxSpeedItemsToAdd) {
                            continue;
                        }
                        double pLat = points.lats[i];
                        double pLon = points.lons[i];
                        if (Math.abs(pLat - lat) > degWindow || Math.abs(pLon - lon) > degWindow) {
                            continue;
                        }
                        double distM = RouteResolver.distanceMeters(lat, lon, pLat, pLon);
                        if (distM > maxRadiusM) continue;
                        double dedupDist = (kind == KIND_SPEED_LIMIT) ? 420.0 : 45.0;
                        if (containsNearSameKind(out, kind, pLat, pLon, dedupDist)) {
                            continue;
                        }
                        int limit = points.limits[i] & 0xFFFF;
                        String road = nameOf(points.nameIds[i]).text;
                        String label = road.isEmpty()
                                ? (kind == KIND_CAMERA ? "Camera tốc độ" : ("Tối đa " + limit + " km/h"))
                                : road;
                        out.add(new TrafficItem(kind, pLat, pLon, limit, label, "osm_pack"));
                        if (kind == KIND_SPEED_LIMIT) {
                            addedSpeed++;
                        }
                    }
                }
            }
        }

        void queryNearbyCamerasInto(
                double lat,
                double lon,
                double maxRadiusM,
                List<TrafficItem> out) {
            if (out == null) return;
            double degLatWindow = maxRadiusM / 111000.0 + 0.005;
            double cosLat = Math.max(0.2, Math.cos(Math.toRadians(lat)));
            double degLonWindow = degLatWindow / cosLat;

            CellPoints cameras = readCameras();
            for (int i = 0; i < cameras.size; i++) {
                double pLat = cameras.lats[i];
                double pLon = cameras.lons[i];
                if (Math.abs(pLat - lat) > degLatWindow || Math.abs(pLon - lon) > degLonWindow) {
                    continue;
                }
                double distM = RouteResolver.distanceMeters(lat, lon, pLat, pLon);
                if (distM > maxRadiusM) continue;
                int limit = cameras.limits[i] & 0xFFFF;
                String road = nameOf(cameras.nameIds[i]).text;
                String label = road.isEmpty() ? "Camera tốc độ" : road;
                mergeCameraItemInto(
                        out,
                        new TrafficItem(KIND_CAMERA, pLat, pLon, limit, label, "osm_pack"),
                        12.0);
            }
        }

        private static void sortCellPairs(long[] keys, int[] origIds, int lo, int hi) {
            if (lo >= hi) return;
            long pivot = keys[(lo + hi) >>> 1];
            int i = lo;
            int j = hi;
            while (i <= j) {
                while (keys[i] < pivot) i++;
                while (keys[j] > pivot) j--;
                if (i <= j) {
                    long tk = keys[i];
                    keys[i] = keys[j];
                    keys[j] = tk;
                    int ti = origIds[i];
                    origIds[i] = origIds[j];
                    origIds[j] = ti;
                    i++;
                    j--;
                }
            }
            if (lo < j) sortCellPairs(keys, origIds, lo, j);
            if (i < hi) sortCellPairs(keys, origIds, i, hi);
        }
    }

    private final Context appContext;
    private final List<TrafficItem> cachedOverlayItems = new ArrayList<>();
    private final List<TrafficItem> cachedCameraItems = new ArrayList<>();
    private final Object cacheLock = new Object();
    private final Object bundledLoadLock = new Object();
    private volatile BundledVnSpeedIndex bundledVnIndex = null;
    private volatile boolean bundledLoadAttempted = false;
    private double cachedCenterLat = Double.NaN;
    private double cachedCenterLon = Double.NaN;
    private long cachedAtMs = 0L;
    private double cachedCamCenterLat = Double.NaN;
    private double cachedCamCenterLon = Double.NaN;
    private double cachedCamRadiusM = 0.0;
    private int cachedCamMaxCount = 0;
    private long cachedCamAtMs = 0L;
    private volatile double lastAutoSyncLat = Double.NaN;
    private volatile double lastAutoSyncLon = Double.NaN;
    private volatile long lastAutoSyncMs = 0L;
    private volatile boolean autoSyncInFlight = false;

    private volatile long lastCorridorSyncMs = 0L;
    private volatile boolean corridorSyncInFlight = false;

    private volatile long lastCamOverpassMs = 0L;
    private volatile boolean camOverpassInFlight = false;

    public TrafficAlertStore(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
        this.appContext = context.getApplicationContext();
        // Không nạp gói tốc độ ở đây: lúc mở app máy đang bận nhất. Nơi nào cần (GPS có vị trí, bản đồ) sẽ tự
        // nạp qua ensureBundledVnDataLoaded(), còn MainActivity nạp sẵn sau khi giao diện đã chạy ổn.
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "kind INTEGER NOT NULL,"
                + "lat REAL NOT NULL,"
                + "lon REAL NOT NULL,"
                + "speed_kmh INTEGER NOT NULL DEFAULT 0,"
                + "label TEXT,"
                + "source TEXT,"
                + "UNIQUE(kind, lat, lon) ON CONFLICT REPLACE)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_traffic_coords ON " + TABLE + " (lat, lon)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
    }

    public int getTotalStoredCount() {
        try {
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE, null)) {
                if (c.moveToFirst()) return c.getInt(0);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public void addUserQuickReport(int kind, double lat, double lon, int speedKmh, String label) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) return;
        List<TrafficItem> one = new ArrayList<>(1);
        one.add(new TrafficItem(kind, roundCoord(lat), roundCoord(lon), speedKmh, label, "user"));
        upsertItemsBatch(one);
        invalidateOverlayCache();
    }

    /** Nạp sẵn gói giới hạn tốc độ ở luồng nền; {@code onLoaded} cũng chạy trên luồng đó. */
    public void preloadBundledVietnamDataAsync(final Runnable onLoaded) {
        // Không đụng tới bundledLoadLock ở đây: nơi gọi là luồng giao diện, chờ khóa là đứng cả màn hình.
        CarThreads.start("vn-speed-index", CarThreads.CAN_WAIT, () -> {
            ensureBundledVnDataLoaded(appContext);
            if (onLoaded != null) onLoaded.run();
        });
    }

    public boolean isBundledVietnamDataLoaded() {
        return bundledVnIndex != null;
    }

    public int getBundledVietnamPointCount() {
        BundledVnSpeedIndex idx = bundledVnIndex;
        return idx != null ? idx.size() : 0;
    }

    /**
     * Gói giới hạn tốc độ cả nước, nạp vào RAM ở lần gọi đầu. Chỉ gọi từ luồng nền: lần đầu mất tới một giây.
     */
    public BundledVnSpeedIndex ensureBundledVnDataLoaded(Context context) {
        if (bundledVnIndex != null || bundledLoadAttempted) return bundledVnIndex;
        synchronized (bundledLoadLock) {
            if (bundledVnIndex != null || bundledLoadAttempted) return bundledVnIndex;
            try {
                Context ctx = context != null ? context : appContext;
                if (ctx != null) bundledVnIndex = loadBundledVnIndex(ctx);
            } catch (Throwable e) {
                logBundledInfo("Bundled VN OSM index: " + e);
            } finally {
                bundledLoadAttempted = true;
            }
        }
        if (bundledVnIndex != null) invalidateOverlayCache();
        return bundledVnIndex;
    }

    private static BundledVnSpeedIndex loadBundledVnIndex(Context ctx) throws IOException {
        // Bản 2.10 dựng chỉ mục trên xe rồi lưu vào đây; giờ đã có sẵn trong gói cài nên bỏ đi cho đỡ tốn bộ nhớ.
        //noinspection ResultOfMethodCallIgnored
        new File(ctx.getFilesDir(), "vn_speed_index.bin").delete();
        try {
            BundledVnSpeedIndex mapped = BundledVnSpeedIndex.open(mapAsset(ctx));
            if (mapped != null && mapped.readsBackCorrectly()) return mapped;
        } catch (IOException | RuntimeException cannotMap) {
            logBundledInfo("VN speed index cannot be mapped: " + cannotMap);
        }
        // Gói cài đóng mà quên "noCompress", hoặc máy này ánh xạ tệp không đúng: chép cả tệp ra bộ nhớ ngoài vùng Java.
        BundledVnSpeedIndex copied = BundledVnSpeedIndex.open(readWholeAsset(ctx));
        if (copied == null) logBundledInfo("Bundled VN speed index is unreadable");
        return copied;
    }

    private static ByteBuffer mapAsset(Context ctx) throws IOException {
        AssetFileDescriptor asset = ctx.getAssets().openFd(BUNDLED_VN_INDEX_ASSET);
        try { // không dùng try-with-resources: trước Android 4.4 lớp này chưa phải là Closeable
            return new FileInputStream(asset.getFileDescriptor()).getChannel().map(
                    FileChannel.MapMode.READ_ONLY, asset.getStartOffset(), asset.getLength());
        } finally {
            asset.close();
        }
    }

    private static ByteBuffer readWholeAsset(Context ctx) throws IOException {
        try (InputStream in = ctx.getAssets().open(BUNDLED_VN_INDEX_ASSET)) {
            ByteBuffer out = ByteBuffer.allocateDirect(in.available());
            byte[] chunk = new byte[64 * 1024];
            for (int n = in.read(chunk); n > 0 && out.remaining() >= n; n = in.read(chunk)) out.put(chunk, 0, n);
            out.flip();
            return out;
        }
    }

    private static void logBundledInfo(String msg) {
        try {
            android.util.Log.i("TrafficAlertStore", msg);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Loads the bundled Vietnam OSM spatial grid index from either a gzipped stream (0x1F 0x8B)
     * or an uncompressed UTF-8 TSV stream (when Android {@code aapt2} strips {@code .gz}).
     */
    public static BundledVnSpeedIndex loadBundledVnIndexFromAutoStream(InputStream rawStream) throws IOException {
        if (rawStream == null) return null;
        BufferedInputStream bis = new BufferedInputStream(rawStream, 16384);
        bis.mark(4);
        int b0 = bis.read();
        int b1 = bis.read();
        bis.reset();
        if (b0 == 0x1F && b1 == 0x8B) {
            try (GZIPInputStream gis = new GZIPInputStream(bis, 16384)) {
                return loadBundledVnIndexFromTsvStream(gis);
            }
        }
        return loadBundledVnIndexFromTsvStream(bis);
    }

    /**
     * Loads the bundled Vietnam OSM spatial grid index directly from a gzipped TSV stream
     * (works on Android API 16+ and in pure-JVM unit tests without Context).
     */
    public static BundledVnSpeedIndex loadBundledVnIndexFromGzipStream(InputStream gzipStream) throws IOException {
        if (gzipStream == null) return null;
        try (GZIPInputStream gis = new GZIPInputStream(gzipStream, 16384)) {
            return loadBundledVnIndexFromTsvStream(gis);
        }
    }

    /**
     * Loads the bundled Vietnam OSM spatial grid index directly from an uncompressed UTF-8 TSV stream.
     * Expected format: {@code lat\tlon\tkind(S|C)\tlimitKmh\troadName[\tbearingDeg]}.
     */
    public static BundledVnSpeedIndex loadBundledVnIndexFromTsvStream(InputStream tsvStream) throws IOException {
        if (tsvStream == null) return null;
        int cap = 16384;
        float[] tmpLat = new float[cap];
        float[] tmpLon = new float[cap];
        byte[] tmpKind = new byte[cap];
        short[] tmpLimit = new short[cap];
        short[] tmpBearing = new short[cap];
        int[] tmpNameId = new int[cap];
        int[] tmpCellId = new int[cap];
        int count = 0;

        TsvLineReader.NameTable names = new TsvLineReader.NameTable();
        TsvLineReader.LongIdTable cells = new TsvLineReader.LongIdTable();
        int[] cellCounts = new int[4096];

        TsvLineReader line = new TsvLineReader(tsvStream);
        while (line.next()) {
            if (line.fieldCount < 4) continue;
            int kind;
            double lat;
            double lon;
            int limit;
            try {
                if (line.isSingleChar(2, 'S') || line.isSingleChar(2, 'C')) {
                    lat = line.parseDouble(0);
                    lon = line.parseDouble(1);
                    kind = line.isSingleChar(2, 'C') ? KIND_CAMERA : KIND_SPEED_LIMIT;
                } else {
                    kind = line.parseInt(0);
                    lat = line.parseDouble(1);
                    lon = line.parseDouble(2);
                }
                limit = line.parseInt(3);
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (Double.isNaN(lat) || Double.isNaN(lon)
                    || Math.abs(lat) > 90.0 || Math.abs(lon) > 180.0
                    || (lat == 0.0 && lon == 0.0)) {
                continue;
            }
            if (kind == KIND_SPEED_LIMIT && (limit < 20 || limit > 160)) {
                continue;
            }
            if (kind == KIND_CAMERA && (limit < 0 || limit > 160)) {
                limit = 0;
            }
            short bearing = -1;
            if (line.fieldCount > 5 && !line.isEmpty(5)) {
                try {
                    int deg = line.parseInt(5);
                    if (deg >= 0 && deg < 360) {
                        bearing = (short) deg;
                    } else if (deg == 360) {
                        bearing = 0;
                    }
                } catch (NumberFormatException ignored) {
                }
            }

            int nameIdx = line.fieldCount > 4 ? names.idOf(line.bytes, line.start[4], line.end[4]) : 0;
            int latCell = (int) Math.floor(lat * BundledVnSpeedIndex.GRID_SCALE);
            int lonCell = (int) Math.floor(lon * BundledVnSpeedIndex.GRID_SCALE);
            int cellIdx = cells.idOf(BundledVnSpeedIndex.packCellKey(latCell, lonCell));
            if (cellIdx >= cellCounts.length) {
                cellCounts = Arrays.copyOf(cellCounts, cellCounts.length * 2);
            }
            cellCounts[cellIdx]++;

            if (count >= cap) {
                cap <<= 1;
                tmpLat = Arrays.copyOf(tmpLat, cap);
                tmpLon = Arrays.copyOf(tmpLon, cap);
                tmpKind = Arrays.copyOf(tmpKind, cap);
                tmpLimit = Arrays.copyOf(tmpLimit, cap);
                tmpBearing = Arrays.copyOf(tmpBearing, cap);
                tmpNameId = Arrays.copyOf(tmpNameId, cap);
                tmpCellId = Arrays.copyOf(tmpCellId, cap);
            }
            tmpLat[count] = (float) lat;
            tmpLon[count] = (float) lon;
            tmpKind[count] = (byte) kind;
            tmpLimit[count] = (short) limit;
            tmpBearing[count] = bearing;
            tmpNameId[count] = nameIdx;
            tmpCellId[count] = cellIdx;
            count++;
        }

        String[] roadNamesArr = names.toArray();
        final int numCells = cells.size();
        long[] sortedKeys = cells.keys();
        int[] origIds = new int[numCells];
        for (int c = 0; c < numCells; c++) {
            origIds[c] = c;
        }
        BundledVnSpeedIndex.sortCellPairs(sortedKeys, origIds, 0, numCells - 1);

        int[] origToSorted = new int[numCells];
        int[] cellOffsets = new int[numCells + 1];
        for (int s = 0; s < numCells; s++) {
            int orig = origIds[s];
            origToSorted[orig] = s;
            cellOffsets[s + 1] = cellOffsets[s] + cellCounts[orig];
        }
        int[] writePos = Arrays.copyOf(cellOffsets, numCells);

        float[] outLat = new float[count];
        float[] outLon = new float[count];
        byte[] outKind = new byte[count];
        short[] outLimit = new short[count];
        short[] outBearing = new short[count];
        int[] outNameId = new int[count];
        for (int i = 0; i < count; i++) {
            int sc = origToSorted[tmpCellId[i]];
            int dst = writePos[sc]++;
            outLat[dst] = tmpLat[i];
            outLon[dst] = tmpLon[i];
            outKind[dst] = tmpKind[i];
            outLimit[dst] = tmpLimit[i];
            outBearing[dst] = tmpBearing[i];
            outNameId[dst] = tmpNameId[i];
        }

        return BundledVnSpeedIndex.open(BundledVnSpeedIndex.encode(
                outLat, outLon, outKind, outLimit, outBearing, outNameId, roadNamesArr, sortedKeys, cellOffsets));
    }

    /**
     * Ensures the bundled Vietnam OSM dataset is loaded into the in-memory spatial grid index.
     */
    public int seedBundledVietnamDataIfNeeded() {
        BundledVnSpeedIndex idx = ensureBundledVnDataLoaded(appContext);
        return idx != null ? idx.size() : 0;
    }

    public static TrafficItem parseBundledTsvLine(String line) {
        if (line == null || line.isEmpty() || line.charAt(0) == '#') return null;
        String[] parts = line.split("\t", 6);
        if (parts.length < 4) return null;
        try {
            String p2 = parts[2].trim();
            int kind;
            double lat;
            double lon;
            int speed;
            String label = parts.length >= 5 ? parts[4].trim() : "";
            if ("S".equals(p2) || "C".equals(p2)) {
                lat = Double.parseDouble(parts[0].trim());
                lon = Double.parseDouble(parts[1].trim());
                kind = "C".equals(p2) ? KIND_CAMERA : KIND_SPEED_LIMIT;
                speed = Integer.parseInt(parts[3].trim());
            } else {
                kind = Integer.parseInt(parts[0].trim());
                lat = Double.parseDouble(parts[1].trim());
                lon = Double.parseDouble(p2);
                speed = Integer.parseInt(parts[3].trim());
            }
            if (Double.isNaN(lat) || Double.isNaN(lon) || Math.abs(lat) > 90.0 || Math.abs(lon) > 180.0) {
                return null;
            }
            return new TrafficItem(kind, roundCoord(lat), roundCoord(lon), speed, label, "osm_pack");
        } catch (Throwable ignored) {
            return null;
        }
    }

    public void upsertItemsBatch(List<TrafficItem> items) {
        if (items == null || items.isEmpty()) return;
        try {
            SQLiteDatabase db = getWritableDatabase();
            SQLiteStatement stmt = db.compileStatement(
                    "INSERT OR REPLACE INTO " + TABLE
                            + " (kind, lat, lon, speed_kmh, label, source) VALUES (?, ?, ?, ?, ?, ?)");
            db.beginTransaction();
            try {
                for (TrafficItem item : items) {
                    if (item == null || Double.isNaN(item.lat) || Double.isNaN(item.lon)) continue;
                    stmt.clearBindings();
                    stmt.bindLong(1, item.kind);
                    stmt.bindDouble(2, roundCoord(item.lat));
                    stmt.bindDouble(3, roundCoord(item.lon));
                    stmt.bindLong(4, item.speedLimitKmh);
                    stmt.bindString(5, item.label);
                    stmt.bindString(6, item.source);
                    stmt.executeInsert();
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
                stmt.close();
            }
        } catch (Throwable ignored) {
        }
    }

    public void invalidateOverlayCache() {
        synchronized (cacheLock) {
            cachedAtMs = 0L;
            cachedCamAtMs = 0L;
        }
    }

    /**
     * Queries verified speed / enforcement cameras within 4.5km around (lat, lon) (SQLite + bundled VN pack),
     * sorted nearest-first and capped to 24 icons for zero-lag map rendering.
     */
    public List<TrafficItem> queryNearbyCameras(double lat, double lon) {
        return queryNearbyCameras(lat, lon, 4500.0, 24);
    }

    public List<TrafficItem> queryNearbyCameraPoints(
            double lat, double lon, double radiusMeters, int maxCount) {
        return queryNearbyCameras(lat, lon, radiusMeters, maxCount);
    }

    public List<TrafficItem> queryNearbyCameras(
            final double lat, final double lon, double radiusMeters, int maxCount) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) {
            return Collections.emptyList();
        }
        double safeRadiusM = Math.max(200.0, Math.min(1_200_000.0, radiusMeters > 0 ? radiusMeters : 4500.0));
        int safeCap = Math.max(1, Math.min(120, maxCount > 0 ? maxCount : 24));
        long now = android.os.SystemClock.uptimeMillis();
        synchronized (cacheLock) {
            if (!cachedCameraItems.isEmpty()
                    && !Double.isNaN(cachedCamCenterLat) && !Double.isNaN(cachedCamCenterLon)
                    && (now - cachedCamAtMs) < 10_000L
                    && Math.abs(cachedCamRadiusM - safeRadiusM) <= Math.max(50.0, safeRadiusM * 0.08)
                    && cachedCamMaxCount >= safeCap
                    && RouteResolver.distanceMeters(lat, lon, cachedCamCenterLat, cachedCamCenterLon)
                            < Math.max(350.0, safeRadiusM * 0.05)) {
                int lim = Math.min(safeCap, cachedCameraItems.size());
                return new ArrayList<>(cachedCameraItems.subList(0, lim));
            }
        }

        List<TrafficItem> collected = new ArrayList<>();
        double dLat = safeRadiusM / 111000.0 + 0.005;
        double cosLat = Math.max(0.2, Math.cos(Math.toRadians(lat)));
        double dLon = dLat / cosLat;
        double minLat = Math.max(-85.0, lat - dLat);
        double maxLat = Math.min(85.0, lat + dLat);
        double minLon = Math.max(-180.0, lon - dLon);
        double maxLon = Math.min(180.0, lon + dLon);
        try {
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery(
                    "SELECT kind, lat, lon, speed_kmh, label, source FROM " + TABLE
                            + " WHERE kind = " + KIND_CAMERA
                            + " AND lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?"
                            + " ORDER BY ((lat - ?) * (lat - ?) + (lon - ?) * (lon - ?)) ASC LIMIT 512",
                    new String[]{
                            String.valueOf(minLat), String.valueOf(maxLat),
                            String.valueOf(minLon), String.valueOf(maxLon),
                            String.valueOf(lat), String.valueOf(lat),
                            String.valueOf(lon), String.valueOf(lon)
                    })) {
                while (c.moveToNext()) {
                    TrafficItem item = new TrafficItem(
                            c.getInt(0), c.getDouble(1), c.getDouble(2),
                            c.getInt(3), c.getString(4), c.getString(5));
                    if (RouteResolver.distanceMeters(lat, lon, item.lat, item.lon) <= safeRadiusM) {
                        mergeCameraItemInto(collected, item, 12.0);
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        BundledVnSpeedIndex bundled = ensureBundledVnDataLoaded(appContext);
        if (bundled != null) {
            bundled.queryNearbyCamerasInto(lat, lon, safeRadiusM, collected);
        }

        if (collected.size() > 1) {
            Collections.sort(collected, (a, b) -> Double.compare(
                    RouteResolver.distanceMeters(lat, lon, a.lat, a.lon),
                    RouteResolver.distanceMeters(lat, lon, b.lat, b.lon)));
        }
        List<TrafficItem> capped = collected.size() > safeCap
                ? clusterCamerasSpatially(collected, lat, lon, safeRadiusM, safeCap)
                : collected;

        synchronized (cacheLock) {
            cachedCameraItems.clear();
            cachedCameraItems.addAll(capped);
            cachedCamCenterLat = lat;
            cachedCamCenterLon = lon;
            cachedCamRadiusM = safeRadiusM;
            cachedCamMaxCount = safeCap;
            cachedCamAtMs = android.os.SystemClock.uptimeMillis();
        }
        return new ArrayList<>(capped);
    }

    /**
     * Queries combined nearby POIs / Cameras / Speed signs within ~6km around car (SQLite + .map).
     */
    public List<TrafficItem> queryNearbyForMap(
            double lat, double lon, OfflineVectorTileProvider vectorProvider) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) {
            return Collections.emptyList();
        }
        long now = android.os.SystemClock.uptimeMillis();
        synchronized (cacheLock) {
            if (!cachedOverlayItems.isEmpty()
                    && !Double.isNaN(cachedCenterLat) && !Double.isNaN(cachedCenterLon)
                    && (now - cachedAtMs) < 12_000L
                    && RouteResolver.distanceMeters(lat, lon, cachedCenterLat, cachedCenterLon) < 1_500.0) {
                return new ArrayList<>(cachedOverlayItems);
            }
        }

        List<TrafficItem> combined = new ArrayList<>();
        double dLat = 0.032; // ~3.5 km
        double dLon = 0.032;
        try {
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery(
                    "SELECT kind, lat, lon, speed_kmh, label, source FROM " + TABLE
                            + " WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?"
                            + " ORDER BY ((lat - ?) * (lat - ?) + (lon - ?) * (lon - ?)) ASC LIMIT 160",
                    new String[]{
                            String.valueOf(lat - dLat), String.valueOf(lat + dLat),
                            String.valueOf(lon - dLon), String.valueOf(lon + dLon),
                            String.valueOf(lat), String.valueOf(lat),
                            String.valueOf(lon), String.valueOf(lon)
                    })) {
                while (c.moveToNext()) {
                    TrafficItem item = new TrafficItem(
                            c.getInt(0), c.getDouble(1), c.getDouble(2),
                            c.getInt(3), c.getString(4), c.getString(5));
                    if (item.kind == KIND_SPEED_LIMIT && !"user".equals(item.source)
                            && containsNearSameKind(combined, KIND_SPEED_LIMIT, item.lat, item.lon, 420.0)) {
                        continue;
                    }
                    combined.add(item);
                }
            }
        } catch (Throwable ignored) {
        }

        if (vectorProvider != null && vectorProvider.isAvailable()) {
            List<TrafficItem> fromMap = vectorProvider.queryNearbyTrafficPois(lat, lon);
            for (TrafficItem mf : fromMap) {
                double dedupDist = mf.kind == KIND_SPEED_LIMIT ? 420.0 : 45.0;
                if (!containsNearSameKind(combined, mf.kind, mf.lat, mf.lon, dedupDist)) {
                    combined.add(mf);
                }
            }
        }

        BundledVnSpeedIndex bundled = ensureBundledVnDataLoaded(appContext);
        if (bundled != null) {
            bundled.queryNearbyInto(lat, lon, 3500.0, 48, combined);
        }

        synchronized (cacheLock) {
            cachedOverlayItems.clear();
            cachedOverlayItems.addAll(combined);
            cachedCenterLat = lat;
            cachedCenterLon = lon;
            cachedAtMs = android.os.SystemClock.uptimeMillis();
        }
        return combined;
    }

    /**
     * Resolves verified OSM speed limit, road name, and nearest speed camera info at (lat, lon).
     * Never returns unverified highway-class guesses; returns limitKmh=0 when OSM lacks maxspeed.
     */
    public SpeedLimitInfo resolveSpeedLimitInfo(
            double lat, double lon, OfflineVectorTileProvider vec) {
        return resolveSpeedLimitInfo(lat, lon, vec, Float.NaN, "", false);
    }

    public SpeedLimitInfo resolveSpeedLimitInfo(
            double lat,
            double lon,
            OfflineVectorTileProvider vec,
            boolean allowHighwayInference) {
        return resolveSpeedLimitInfo(lat, lon, vec, Float.NaN, "", allowHighwayInference);
    }

    /**
     * Resolves speed limit info at (lat, lon) with heading + road-name hint and strict priority & honesty:
     *  1) Nearest offline .map road way with explicit OSM maxspeed tag -> verifiedOsm=true
     *  2) Cached Overpass API maxspeed / speed_camera from SQLite (tight 60m / 90m same-road radius)
     *  3) Bundled offline Vietnam OSM dataset ({@code offline_vn_speed_limits.tsv.gz}) with heading & consensus
     *  4) Highway-class inference ONLY when {@code allowHighwayInference} is true -> verifiedOsm=false
     */
    public SpeedLimitInfo resolveSpeedLimitInfo(
            double lat,
            double lon,
            OfflineVectorTileProvider vec,
            float carBearingDeg,
            String hintRoadName,
            boolean allowHighwayInference) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) {
            return new SpeedLimitInfo(0, "", SOURCE_NONE, false, 0, -1);
        }
        OfflineVectorTileProvider.RoadWayMatch wayMatch =
                (vec != null && vec.isAvailable()) ? vec.queryNearestRoadMatch(lat, lon) : null;
        List<TrafficItem> nearby = queryNearbySpeedAndCameraItems(lat, lon);
        BundledVnSpeedIndex bundled = ensureBundledVnDataLoaded(appContext);
        return resolveSpeedLimitFromSources(
                lat, lon, wayMatch, nearby, bundled, carBearingDeg, hintRoadName, allowHighwayInference);
    }

    private List<TrafficItem> queryNearbySpeedAndCameraItems(double lat, double lon) {
        List<TrafficItem> out = new ArrayList<>();
        double d = 0.0062; // ~680m bounding box for cameras + speed signs
        try {
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery(
                    "SELECT kind, lat, lon, speed_kmh, label, source FROM " + TABLE
                            + " WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?"
                            + " AND kind IN (1,2)"
                            + " ORDER BY ((lat - ?) * (lat - ?) + (lon - ?) * (lon - ?)) ASC LIMIT 48",
                    new String[]{
                            String.valueOf(lat - d), String.valueOf(lat + d),
                            String.valueOf(lon - d), String.valueOf(lon + d),
                            String.valueOf(lat), String.valueOf(lat),
                            String.valueOf(lon), String.valueOf(lon)
                    })) {
                while (c.moveToNext()) {
                    out.add(new TrafficItem(
                            c.getInt(0), c.getDouble(1), c.getDouble(2),
                            c.getInt(3), c.getString(4), c.getString(5)));
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /**
     * Pure testable priority & honesty engine for speed limit and speed-camera resolution.
     */
    public static SpeedLimitInfo resolveSpeedLimitFromSources(
            double lat,
            double lon,
            OfflineVectorTileProvider.RoadWayMatch wayMatch,
            List<TrafficItem> nearbySqliteItems,
            boolean allowHighwayInference) {
        return resolveSpeedLimitFromSources(
                lat, lon, wayMatch, nearbySqliteItems, null, Float.NaN, "", allowHighwayInference);
    }

    /**
     * Pure testable priority & honesty engine including bundled Vietnam OSM spatial grid index.
     */
    public static SpeedLimitInfo resolveSpeedLimitFromSources(
            double lat,
            double lon,
            OfflineVectorTileProvider.RoadWayMatch wayMatch,
            List<TrafficItem> nearbySqliteItems,
            BundledVnSpeedIndex bundledIndex,
            boolean allowHighwayInference) {
        return resolveSpeedLimitFromSources(
                lat, lon, wayMatch, nearbySqliteItems, bundledIndex, Float.NaN, "", allowHighwayInference);
    }

    /**
     * Pure testable priority & honesty engine including bundled Vietnam OSM spatial grid index,
     * vehicle bearing alignment, and active road-name hint.
     */
    public static SpeedLimitInfo resolveSpeedLimitFromSources(
            double lat,
            double lon,
            OfflineVectorTileProvider.RoadWayMatch wayMatch,
            List<TrafficItem> nearbySqliteItems,
            BundledVnSpeedIndex bundledIndex,
            float carBearingDeg,
            String hintRoadName,
            boolean allowHighwayInference) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) {
            return new SpeedLimitInfo(0, "", SOURCE_NONE, false, 0, -1);
        }
        String wayRoadName = (wayMatch != null && wayMatch.roadName != null) ? wayMatch.roadName.trim() : "";
        String fallbackHint = hintRoadName != null ? hintRoadName.trim() : "";
        String effectiveHint = !wayRoadName.isEmpty() ? wayRoadName : fallbackHint;

        double nearestCamDist = Double.MAX_VALUE;
        int nearestCamLimit = 0;

        double bestUserKmlScoreDist = Double.MAX_VALUE;
        int bestUserKmlLimit = 0;
        String bestUserKmlRoad = "";
        String bestUserKmlSource = "";

        double bestOsmScoreDist = Double.MAX_VALUE;
        int bestOsmLimit = 0;
        String bestOsmRoad = "";

        if (nearbySqliteItems != null) {
            for (TrafficItem item : nearbySqliteItems) {
                if (item == null || Double.isNaN(item.lat) || Double.isNaN(item.lon)) continue;
                double distM = RouteResolver.distanceMeters(lat, lon, item.lat, item.lon);
                if (item.kind == KIND_CAMERA && distM <= BUNDLED_VN_CAMERA_DIST_M && distM < nearestCamDist) {
                    nearestCamDist = distM;
                    nearestCamLimit = item.speedLimitKmh >= 20 ? item.speedLimitKmh : 0;
                }
                if (item.speedLimitKmh < 20 || (item.kind != KIND_SPEED_LIMIT && item.kind != KIND_CAMERA)) {
                    continue;
                }
                String cleanLabel = isGenericSpeedLabel(item.label) ? "" : item.label.trim();
                boolean osmNameMatches = !effectiveHint.isEmpty() && !cleanLabel.isEmpty()
                        && roadNamesLooselyMatch(effectiveHint, cleanLabel);

                if (isUserOrKmlSource(item.source)) {
                    boolean isUser = "user".equalsIgnoreCase(item.source);
                    boolean confidentMatch = cleanLabel.isEmpty() || effectiveHint.isEmpty()
                            || osmNameMatches || distM <= (isUser ? 55.0 : 65.0);
                    if (distM <= 120.0 && confidentMatch) {
                        double scoreDist = osmNameMatches ? (distM * 0.6) : distM;
                        if (isUser) {
                            scoreDist = Math.max(0.0, scoreDist - 6.0);
                        }
                        if (scoreDist < bestUserKmlScoreDist) {
                            bestUserKmlScoreDist = scoreDist;
                            bestUserKmlLimit = item.speedLimitKmh;
                            bestUserKmlRoad = cleanLabel;
                            bestUserKmlSource = isUser ? SOURCE_USER_REPORT : SOURCE_KML_IMPORT;
                        }
                    }
                } else if (isOsmVerifiedSource(item.source)) {
                    double maxRange = item.kind == KIND_CAMERA
                            ? 120.0
                            : (osmNameMatches ? 90.0 : 60.0);
                    if (distM <= maxRange) {
                        double scoreDist = distM;
                        if (!effectiveHint.isEmpty() && !cleanLabel.isEmpty()) {
                            scoreDist = osmNameMatches ? (distM * 0.5) : (distM + 40.0);
                        }
                        if (osmNameMatches || distM <= 15.0) {
                            scoreDist = Math.max(-5.0, scoreDist - 5.0);
                        }
                        if (scoreDist < bestOsmScoreDist) {
                            bestOsmScoreDist = scoreDist;
                            bestOsmLimit = item.speedLimitKmh;
                            bestOsmRoad = cleanLabel;
                        }
                    }
                }
            }
        }

        BundledVnSpeedIndex.MatchResult bundledMatch = null;
        double bestBundledScoreDist = Double.MAX_VALUE;
        if (bundledIndex != null) {
            bundledMatch = bundledIndex.queryMatch(
                    lat, lon, wayRoadName, fallbackHint, carBearingDeg,
                    BUNDLED_VN_MAX_MATCH_DIST_M, BUNDLED_VN_CAMERA_DIST_M);
            if (bundledMatch.nearestCameraDistM >= 0.0
                    && (nearestCamDist == Double.MAX_VALUE || bundledMatch.nearestCameraDistM < nearestCamDist)) {
                nearestCamDist = bundledMatch.nearestCameraDistM;
                nearestCamLimit = bundledMatch.cameraLimitKmh;
            }
            if (bundledMatch.limitKmh >= 20 && bundledMatch.matchDistanceM >= 0.0) {
                bestBundledScoreDist = bundledMatch.matchDistanceM;
                if (!effectiveHint.isEmpty() && !bundledMatch.roadName.isEmpty()) {
                    if (roadNamesLooselyMatch(effectiveHint, bundledMatch.roadName)) {
                        bestBundledScoreDist *= 0.5;
                    } else {
                        bestBundledScoreDist += 40.0;
                    }
                }
            }
        }

        int outCamDistM = nearestCamDist < Double.MAX_VALUE ? (int) Math.round(nearestCamDist) : -1;

        // 1) Driver quick report / imported KML-GeoJSON speed point (<= 120m)
        if (bestUserKmlLimit >= 20) {
            String road = !wayRoadName.isEmpty() ? wayRoadName : bestUserKmlRoad;
            return new SpeedLimitInfo(
                    bestUserKmlLimit,
                    road,
                    bestUserKmlSource,
                    true,
                    nearestCamLimit,
                    outCamDistM);
        }

        // 2) Nearest offline .map road way with explicit OSM maxspeed tag
        if (wayMatch != null && wayMatch.hasExplicitMaxSpeed
                && wayMatch.explicitMaxSpeedKmh >= 20 && wayMatch.distanceMeters <= 90.0) {
            return new SpeedLimitInfo(
                    wayMatch.explicitMaxSpeedKmh,
                    wayRoadName,
                    SOURCE_MAP_MAXSPEED,
                    true,
                    nearestCamLimit,
                    outCamDistM);
        }

        // 3) Compare Overpass SQLite cache vs Bundled VN OSM fairly by distance score
        boolean hasOsm = bestOsmLimit >= 20;
        boolean hasBundled = bundledMatch != null && bundledMatch.limitKmh >= 20;
        if (hasOsm && (!hasBundled || bestOsmScoreDist <= bestBundledScoreDist)) {
            String road = !wayRoadName.isEmpty() ? wayRoadName : bestOsmRoad;
            return new SpeedLimitInfo(
                    bestOsmLimit,
                    road,
                    SOURCE_OVERPASS_CACHE,
                    true,
                    nearestCamLimit,
                    outCamDistM);
        }

        // 4) Bundled offline Vietnam OSM dataset match within ~55m (with heading + 85m consensus)
        if (hasBundled) {
            String road = !wayRoadName.isEmpty() ? wayRoadName : bundledMatch.roadName;
            return new SpeedLimitInfo(
                    bundledMatch.limitKmh,
                    road,
                    SOURCE_BUNDLED_VN_OSM,
                    true,
                    nearestCamLimit,
                    outCamDistM);
        }

        // 5) Thông tư 38/2024/TT-BGTVT legal inference ONLY if caller asks, clearly marked unverified
        if (allowHighwayInference && wayMatch != null) {
            SpeedLimitInfo tt38 = inferVietnamSpeedLimitTT38(wayMatch);
            if (tt38 != null && tt38.limitKmh >= 20) {
                return new SpeedLimitInfo(
                        tt38.limitKmh,
                        wayRoadName,
                        tt38.source,
                        false,
                        nearestCamLimit,
                        outCamDistM);
            }
            if (wayMatch.inferredSpeedKmh >= 20) {
                return new SpeedLimitInfo(
                        wayMatch.inferredSpeedKmh,
                        wayRoadName,
                        SOURCE_INFERRED_HIGHWAY,
                        false,
                        nearestCamLimit,
                        outCamDistM);
            }
        }

        return new SpeedLimitInfo(0, wayRoadName, SOURCE_NONE, false, nearestCamLimit, outCamDistM);
    }

    /**
     * Stateful spatial + temporal hysteresis filter preventing single-segment or side-street
     * speed limit flickering (e.g. 50 -> 60 -> 50) along the same road.
     */
    public static final class SpeedLimitStabilityFilter {
        private static final long SAME_ROAD_MIN_ELAPSED_MS = 4000L;
        private static final double SAME_ROAD_MIN_DIST_M = 80.0;
        private static final double ROAD_CHANGE_MIN_DIST_M = 25.0;
        private static final double GPS_JUMP_RESET_DIST_M = 500.0;

        private SpeedLimitInfo currentInfo;
        private int currentLimitKmh = 0;
        private String currentRoadName = "";

        private int pendingLimitKmh = -1;
        private int pendingCount = 0;
        private long pendingStartMs = 0L;
        private double pendingStartLat = Double.NaN;
        private double pendingStartLon = Double.NaN;

        private int pendingSameLimitRoadCount = 0;
        private double pendingSameLimitRoadStartLat = Double.NaN;
        private double pendingSameLimitRoadStartLon = Double.NaN;
        private String pendingSameLimitRoadName = "";

        private double lastAcceptedLat = Double.NaN;
        private double lastAcceptedLon = Double.NaN;

        public synchronized void reset() {
            currentInfo = null;
            currentLimitKmh = 0;
            currentRoadName = "";
            pendingLimitKmh = -1;
            pendingCount = 0;
            pendingStartMs = 0L;
            pendingStartLat = Double.NaN;
            pendingStartLon = Double.NaN;
            pendingSameLimitRoadCount = 0;
            pendingSameLimitRoadStartLat = Double.NaN;
            pendingSameLimitRoadStartLon = Double.NaN;
            pendingSameLimitRoadName = "";
            lastAcceptedLat = Double.NaN;
            lastAcceptedLon = Double.NaN;
        }

        public synchronized int getCurrentLimitKmh() {
            return currentLimitKmh;
        }

        public synchronized String getCurrentRoadName() {
            return currentRoadName;
        }

        public synchronized SpeedLimitInfo update(
                SpeedLimitInfo candidate,
                double lat,
                double lon,
                long uptimeMs) {
            if (candidate == null) {
                return currentInfo != null
                        ? currentInfo
                        : new SpeedLimitInfo(0, "", SOURCE_NONE, false, 0, -1);
            }
            if (!Double.isNaN(lastAcceptedLat) && !Double.isNaN(lat) && !Double.isNaN(lon)
                    && RouteResolver.distanceMeters(lastAcceptedLat, lastAcceptedLon, lat, lon) > GPS_JUMP_RESET_DIST_M) {
                reset();
            }
            if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                lastAcceptedLat = lat;
                lastAcceptedLon = lon;
            }

            String candRoad = candidate.roadName != null ? candidate.roadName.trim() : "";

            if (currentLimitKmh <= 0) {
                if (candidate.limitKmh > 0) {
                    currentLimitKmh = candidate.limitKmh;
                    currentRoadName = candRoad;
                    currentInfo = candidate;
                    clearPendingLimit();
                    clearPendingSameLimitRoad();
                } else {
                    if (!candRoad.isEmpty()) {
                        currentRoadName = candRoad;
                    }
                    currentInfo = candidate;
                }
                return currentInfo;
            }

            if (candidate.limitKmh == currentLimitKmh) {
                clearPendingLimit();
                if (!candRoad.isEmpty()) {
                    if (currentRoadName.isEmpty() || roadNamesLooselyMatch(currentRoadName, candRoad)) {
                        currentRoadName = candRoad;
                        clearPendingSameLimitRoad();
                    } else {
                        if (!roadNamesLooselyMatch(pendingSameLimitRoadName, candRoad)) {
                            pendingSameLimitRoadName = candRoad;
                            pendingSameLimitRoadCount = 1;
                            pendingSameLimitRoadStartLat = lat;
                            pendingSameLimitRoadStartLon = lon;
                        } else {
                            pendingSameLimitRoadCount++;
                        }
                        double d = (!Double.isNaN(pendingSameLimitRoadStartLat) && !Double.isNaN(lat))
                                ? RouteResolver.distanceMeters(pendingSameLimitRoadStartLat, pendingSameLimitRoadStartLon, lat, lon)
                                : 0.0;
                        if (pendingSameLimitRoadCount >= 2 || d >= ROAD_CHANGE_MIN_DIST_M) {
                            currentRoadName = candRoad;
                            clearPendingSameLimitRoad();
                        }
                    }
                }
                currentInfo = new SpeedLimitInfo(
                        currentLimitKmh,
                        currentRoadName,
                        candidate.source,
                        candidate.verifiedOsm,
                        candidate.cameraLimitKmh,
                        candidate.nearestCameraDistM);
                return currentInfo;
            }

            clearPendingSameLimitRoad();
            boolean roadChanged = !currentRoadName.isEmpty()
                    && !candRoad.isEmpty()
                    && !roadNamesLooselyMatch(currentRoadName, candRoad);

            if (pendingLimitKmh != candidate.limitKmh) {
                pendingLimitKmh = candidate.limitKmh;
                pendingCount = 1;
                pendingStartMs = uptimeMs;
                pendingStartLat = lat;
                pendingStartLon = lon;
            } else {
                pendingCount++;
            }

            long elapsedMs = Math.max(0L, uptimeMs - pendingStartMs);
            double distMovedM = (!Double.isNaN(pendingStartLat) && !Double.isNaN(lat) && !Double.isNaN(lon))
                    ? RouteResolver.distanceMeters(pendingStartLat, pendingStartLon, lat, lon)
                    : 0.0;

            boolean shouldCommit;
            if (roadChanged) {
                shouldCommit = (pendingCount >= 2) || (distMovedM >= ROAD_CHANGE_MIN_DIST_M);
            } else {
                shouldCommit = (pendingCount >= 2)
                        && (elapsedMs >= SAME_ROAD_MIN_ELAPSED_MS || distMovedM >= SAME_ROAD_MIN_DIST_M);
            }

            if (shouldCommit) {
                currentLimitKmh = candidate.limitKmh;
                if (!candRoad.isEmpty()) {
                    currentRoadName = candRoad;
                }
                currentInfo = new SpeedLimitInfo(
                        candidate.limitKmh,
                        currentRoadName,
                        candidate.source,
                        candidate.verifiedOsm,
                        candidate.cameraLimitKmh,
                        candidate.nearestCameraDistM);
                clearPendingLimit();
                return currentInfo;
            }

            return new SpeedLimitInfo(
                    currentInfo.limitKmh,
                    currentRoadName,
                    currentInfo.source,
                    currentInfo.verifiedOsm,
                    candidate.cameraLimitKmh,
                    candidate.nearestCameraDistM);
        }

        private void clearPendingLimit() {
            pendingLimitKmh = -1;
            pendingCount = 0;
            pendingStartMs = 0L;
            pendingStartLat = Double.NaN;
            pendingStartLon = Double.NaN;
        }

        private void clearPendingSameLimitRoad() {
            pendingSameLimitRoadCount = 0;
            pendingSameLimitRoadStartLat = Double.NaN;
            pendingSameLimitRoadStartLon = Double.NaN;
            pendingSameLimitRoadName = "";
        }
    }

    private static boolean isOsmVerifiedSource(String src) {
        if (src == null || src.isEmpty()) return false;
        String low = src.toLowerCase(Locale.ROOT);
        return "osm".equals(low) || "overpass".equals(low) || "osm_pack".equals(low)
                || "osm_way".equals(low) || "osm_node".equals(low) || "map".equals(low);
    }

    private static boolean isUserOrKmlSource(String src) {
        if (src == null || src.isEmpty()) return false;
        String low = src.toLowerCase(Locale.ROOT);
        return "user".equals(low) || "kml".equals(low);
    }

    private static boolean isGenericSpeedLabel(String label) {
        if (label == null || label.isEmpty()) return true;
        String folded = RouteResolver.foldVietnamese(label);
        return folded.startsWith("toi da ")
                || folded.startsWith("bien ")
                || folded.startsWith("camera ")
                || folded.startsWith("canh bao");
    }

    public static boolean roadNamesLooselyMatch(String a, String b) {
        String fa = RouteResolver.foldVietnamese(a);
        String fb = RouteResolver.foldVietnamese(b);
        if (fa.isEmpty() || fb.isEmpty()) return false;
        if (isAlleyRoadName(fa) != isAlleyRoadName(fb)) {
            return false;
        }
        if (fa.equals(fb)) {
            return true;
        }
        String sa = stripVietnameseRoadPrefix(fa);
        String sb = stripVietnameseRoadPrefix(fb);
        if (!sa.isEmpty() && sa.equals(sb)) {
            return true;
        }
        return safeRoadContains(fa, fb) || safeRoadContains(fb, fa)
                || (!sa.isEmpty() && !sb.isEmpty() && (safeRoadContains(sa, sb) || safeRoadContains(sb, sa)));
    }

    private static boolean safeRoadContains(String outer, String inner) {
        if (outer.length() < inner.length() || inner.length() < 4) return false;
        int idx = outer.indexOf(inner);
        if (idx < 0) return false;
        if (idx > 0 && Character.isLetterOrDigit(outer.charAt(idx - 1))) return false;
        int end = idx + inner.length();
        if (end < outer.length() && Character.isLetterOrDigit(outer.charAt(end))) return false;
        return true;
    }

    public static boolean isAlleyRoadName(String folded) {
        if (folded == null || folded.isEmpty()) return false;
        return folded.startsWith("ngo ") || folded.startsWith("hem ") || folded.startsWith("ngach ")
                || folded.startsWith("ngo/") || folded.startsWith("hem/") || folded.startsWith("kiet ");
    }

    private static String normalizeConsensusRoadKey(String cleanRoad) {
        if (cleanRoad == null || cleanRoad.isEmpty()) return "";
        String folded = RouteResolver.foldVietnamese(cleanRoad);
        if (folded.isEmpty()) return "";
        if (isAlleyRoadName(folded)) return folded;
        String stripped = stripVietnameseRoadPrefix(folded);
        return !stripped.isEmpty() ? stripped : folded;
    }

    private static String stripVietnameseRoadPrefix(String folded) {
        if (folded == null) return "";
        String s = folded.trim();
        String[] prefixes = new String[]{
                "duong ", "pho ", "dai lo ", "cau ", "ngo ", "hem ", "ngach ",
                "quoc lo ", "tinh lo ", "cao toc "
        };
        for (String p : prefixes) {
            if (s.startsWith(p) && s.length() > p.length() + 2) {
                return s.substring(p.length()).trim();
            }
        }
        return s;
    }

    /**
     * Resolves active speed limit (km/h) at car position using tight-radius indexed lookup first,
     * then .map tags, then Vietnam highway-type defaults (returns 0 if unavailable).
     */
    public int resolveSpeedLimitKmh(
            double lat, double lon, OfflineVectorTileProvider vectorProvider) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) return 0;
        double d = 0.0045; // ~500m tight spatial lookup via index
        double bestUserDist = Double.MAX_VALUE;
        int bestUserLimit = 0;
        try {
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery(
                    "SELECT kind, lat, lon, speed_kmh, source FROM " + TABLE
                            + " WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?"
                            + " AND speed_kmh >= 20 AND kind IN (1,2)"
                            + " ORDER BY ((lat - ?) * (lat - ?) + (lon - ?) * (lon - ?)) ASC LIMIT 16",
                    new String[]{
                            String.valueOf(lat - d), String.valueOf(lat + d),
                            String.valueOf(lon - d), String.valueOf(lon + d),
                            String.valueOf(lat), String.valueOf(lat),
                            String.valueOf(lon), String.valueOf(lon)
                    })) {
                while (c.moveToNext()) {
                    double rLat = c.getDouble(1);
                    double rLon = c.getDouble(2);
                    int spd = c.getInt(3);
                    String src = c.getString(4);
                    double distM = RouteResolver.distanceMeters(lat, lon, rLat, rLon);
                    if ("user".equals(src) && distM <= 260.0 && distM < bestUserDist) {
                        bestUserDist = distM;
                        bestUserLimit = spd;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (bestUserLimit >= 20) return bestUserLimit;
        SpeedLimitInfo info = resolveSpeedLimitInfo(lat, lon, vectorProvider, true);
        return info.limitKmh;
    }

    /**
     * Imports user / community KML & GeoJSON alert files placed under /CarKitKatMaps or USB roots.
     */
    public int importLocalKmlAndGeoJsonFiles(OfflineMapStore mapStore) {
        List<File> dirs = new ArrayList<>();
        if (mapStore != null) {
            dirs.add(mapStore.getRootDir());
        }
        try {
            File ext = android.os.Environment.getExternalStorageDirectory();
            if (ext != null) dirs.add(new File(ext, "CarKitKatMaps"));
            for (File usb : UsbStorageHelper.collectExternalMountRoots()) {
                dirs.add(new File(usb, "CarKitKatMaps"));
                dirs.add(usb);
            }
        } catch (Throwable ignored) {
        }

        List<TrafficItem> collected = new ArrayList<>();
        java.util.Set<String> imported = new java.util.HashSet<>(
                syncPrefs().getStringSet(KEY_IMPORTED_FILES, Collections.<String>emptySet()));
        int importedBefore = imported.size();
        java.util.Set<String> seenFiles = new java.util.HashSet<>();
        for (File dir : dirs) {
            if (dir == null || !dir.isDirectory()) continue;
            File[] files = dir.listFiles();
            if (files == null) continue;
            for (File f : files) {
                if (f == null || !f.isFile()) continue;
                String low = f.getName().toLowerCase(Locale.ROOT);
                if (!seenFiles.add(f.getAbsolutePath())) continue;
                boolean kml = low.endsWith(".kml");
                if (!kml && !low.endsWith(".geojson") && !low.endsWith(".json")) continue;
                if (!imported.add(f.getAbsolutePath() + '|' + f.length() + '|' + f.lastModified())) {
                    continue; // đã nằm trong cơ sở dữ liệu từ lần trước
                }
                collected.addAll(kml ? parseKmlFile(f) : parseGeoJsonFile(f));
            }
        }
        if (!collected.isEmpty()) {
            upsertItemsBatch(collected);
            invalidateOverlayCache();
        }
        if (imported.size() != importedBefore) {
            syncPrefs().edit().putStringSet(KEY_IMPORTED_FILES, imported).apply();
        }
        return collected.size();
    }

    public static String buildOverpassMaxspeedQuery(double lat, double lon, int radiusMeters) {
        int rad = Math.max(1000, Math.min(55000, radiusMeters <= 0 ? 15000 : radiusMeters));
        return String.format(Locale.US,
                "[out:json][timeout:25];("
                        + "way[\"maxspeed\"](around:%d,%.4f,%.4f);"
                        + "way[\"maxspeed:forward\"](around:%d,%.4f,%.4f);"
                        + "way[\"maxspeed:backward\"](around:%d,%.4f,%.4f);"
                        + "way[\"zone:maxspeed\"](around:%d,%.4f,%.4f);"
                        + "node[\"maxspeed\"](around:%d,%.4f,%.4f);"
                        + "node[\"zone:maxspeed\"](around:%d,%.4f,%.4f);"
                        + "node[\"highway\"=\"speed_camera\"](around:%d,%.4f,%.4f);"
                        + "node[\"enforcement\"=\"maxspeed\"](around:%d,%.4f,%.4f);"
                        + "node[\"man_made\"=\"surveillance\"][\"surveillance:zone\"=\"traffic\"](around:%d,%.4f,%.4f);"
                        + "node[\"man_made\"=\"surveillance\"][\"surveillance:type\"=\"ALPR\"](around:%d,%.4f,%.4f);"
                        + ");out center geom 4000;",
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon);
    }

    public static String buildOverpassCameraQuery(double lat, double lon, int radiusMeters) {
        int rad = Math.max(2000, Math.min(65000, radiusMeters <= 0 ? 15000 : radiusMeters));
        return String.format(Locale.US,
                "[out:json][timeout:18];("
                        + "node[\"highway\"=\"speed_camera\"](around:%d,%.4f,%.4f);"
                        + "node[\"enforcement\"=\"maxspeed\"](around:%d,%.4f,%.4f);"
                        + "node[\"man_made\"=\"surveillance\"][\"surveillance:zone\"=\"traffic\"](around:%d,%.4f,%.4f);"
                        + "node[\"man_made\"=\"surveillance\"][\"surveillance:type\"=\"ALPR\"](around:%d,%.4f,%.4f);"
                        + "node[\"man_made\"=\"surveillance\"][\"surveillance\"=\"traffic\"](around:%d,%.4f,%.4f);"
                        + ");out body 600;",
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon,
                rad, lat, lon);
    }

    /**
     * Fetches Overpass {@code way["maxspeed"]}, {@code node["maxspeed"]}, and speed cameras around
     * (lat, lon) within {@code radiusMeters} using KitKat-safe {@link HttpURLConnection} + TLS
     * and caches them into SQLite for offline speed limit lookups.
     */
    public int syncCorridorOrAreaFromOverpass(double lat, double lon, int radiusMeters) {
        return fetchAndCacheOverpassQuery(
                buildOverpassMaxspeedQuery(lat, lon, radiusMeters), 5500, 16000);
    }

    /**
     * Fetches Overpass traffic/speed camera nodes around {@code (lat, lon)} within {@code radiusMeters}
     * (up to 65 km per call) and caches them into SQLite so they merge seamlessly with bundled cameras.
     */
    public int syncNearbyCamerasFromOverpass(double lat, double lon, int radiusMeters) {
        return fetchAndCacheOverpassQuery(
                buildOverpassCameraQuery(lat, lon, radiusMeters), 4500, 12000);
    }

    /** @return số mục đã lưu, hoặc -1 nếu không máy chủ nào trả về trọn vẹn */
    private int fetchAndCacheOverpassQuery(String ql, int connectTimeoutMs, int readTimeoutMs) {
        if (ql == null || ql.isEmpty()) return -1;
        if (!NetHealthChecker.shouldAttemptOnline(appContext)) return -1;
        try {
            TlsHelper.install(appContext);
        } catch (Throwable ignored) {
        }
        String encoded;
        try {
            encoded = URLEncoder.encode(ql, "UTF-8");
        } catch (Exception e) {
            return -1;
        }
        for (String endpoint : OVERPASS_ENDPOINTS) {
            if (!NetHealthChecker.shouldAttemptOnline(appContext)) break;
            HttpURLConnection conn = null;
            try {
                URL url = new URL(endpoint + "?data=" + encoded);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(connectTimeoutMs);
                conn.setReadTimeout(readTimeoutMs);
                conn.setUseCaches(false);
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("User-Agent", "CarKitKatLauncher/1.72 (AndroidCarNav)");
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    continue;
                }
                NetHealthChecker.markOnlineSuccess();
                int stored = 0;
                List<TrafficItem> batch = new ArrayList<>(STORE_BATCH);
                try (Reader in = new InputStreamReader(conn.getInputStream(), "UTF-8")) {
                    JsonObjectStream elements = JsonObjectStream.ofArray(in, "elements");
                    for (String text = elements.next(); text != null; text = elements.next()) {
                        addOverpassElement(new JSONObject(text), batch);
                        if (batch.size() >= STORE_BATCH) {
                            upsertItemsBatch(batch);
                            stored += batch.size();
                            batch.clear();
                        }
                    }
                }
                if (!batch.isEmpty()) upsertItemsBatch(batch);
                stored += batch.size();
                if (stored > 0) invalidateOverlayCache();
                return stored;
            } catch (Exception e) {
                if (NetHealthChecker.isLikelyConnectivityFailure(e)) {
                    NetHealthChecker.markOnlineFailure(e);
                    break;
                }
            } finally {
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return -1;
    }

    /**
     * Tải thêm camera quanh vùng bản đồ đang xem. Gói có sẵn đã phủ cả nước nên việc này chỉ để cập nhật: mỗi vùng một
     * tháng một lần, và không làm lúc app vừa mở.
     */
    public void syncCamerasIfMovedAsync(
            final double lat,
            final double lon,
            final double radiusMeters,
            final Runnable onCamerasUpdated) {
        final int radius = (int) Math.max(4500.0, Math.min(65000.0, radiusMeters > 0 ? radiusMeters : 15000.0));
        if (camOverpassInFlight || !mayDownloadNow(lat, lon, lastCamOverpassMs)
                || syncedCameras().covers(lat, lon, radius * 0.5, today())) {
            return;
        }
        camOverpassInFlight = true;
        lastCamOverpassMs = android.os.SystemClock.uptimeMillis();
        CarThreads.start("osm-cameras", CarThreads.CAN_WAIT, () -> {
            try {
                int added = syncNearbyCamerasFromOverpass(lat, lon, radius);
                if (added >= 0) remember(syncedCameras(), KEY_SYNCED_CAMERAS, lat, lon, radius);
                if (added > 0 && onCamerasUpdated != null) onCamerasUpdated.run();
            } finally {
                camOverpassInFlight = false;
            }
        });
    }
    /** Tải thêm giới hạn tốc độ quanh xe, theo đúng nguyên tắc của {@link #syncCamerasIfMovedAsync}. */
    public void syncCorridorIfMovedAsync(final double lat, final double lon, final int radiusMeters) {
        if (corridorSyncInFlight || !mayDownloadNow(lat, lon, lastCorridorSyncMs)
                || syncedSpeedLimits().covers(lat, lon, radiusMeters * 0.45, today())) {
            return;
        }
        corridorSyncInFlight = true;
        lastCorridorSyncMs = android.os.SystemClock.uptimeMillis();
        CarThreads.start("osm-maxspeed", CarThreads.CAN_WAIT, () -> {
            try {
                if (syncCorridorOrAreaFromOverpass(lat, lon, radiusMeters) >= 0) {
                    remember(syncedSpeedLimits(), KEY_SYNCED_SPEED_LIMITS, lat, lon, radiusMeters);
                }
            } finally {
                corridorSyncInFlight = false;
            }
        });
    }

    private static final String SYNC_PREFS = "traffic_sync_v" + DB_VERSION;
    private static final String KEY_SYNCED_CAMERAS = "cameras";
    private static final String KEY_SYNCED_SPEED_LIMITS = "speed_limits";
    private static final String KEY_IMPORTED_FILES = "imported_files";
    private static final int STORE_BATCH = 400;
    /** Lúc vừa mở app, mạng và CPU để dành cho nhạc và bản đồ. */
    private static final long QUIET_AFTER_START_MS = 60_000L;
    private static final long DOWNLOAD_INTERVAL_MS = 180_000L;

    private final long createdAtMs = android.os.SystemClock.uptimeMillis();
    private SyncedRegions syncedCameras;
    private SyncedRegions syncedSpeedLimits;

    private boolean mayDownloadNow(double lat, double lon, long lastTryMs) {
        if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) return false;
        long now = android.os.SystemClock.uptimeMillis();
        return now - createdAtMs >= QUIET_AFTER_START_MS
                && (lastTryMs == 0L || now - lastTryMs >= DOWNLOAD_INTERVAL_MS)
                && NetHealthChecker.shouldAttemptOnline(appContext);
    }

    private synchronized SyncedRegions syncedCameras() {
        if (syncedCameras == null) {
            syncedCameras = new SyncedRegions(syncPrefs().getString(KEY_SYNCED_CAMERAS, ""));
        }
        return syncedCameras;
    }

    private synchronized SyncedRegions syncedSpeedLimits() {
        if (syncedSpeedLimits == null) {
            syncedSpeedLimits = new SyncedRegions(syncPrefs().getString(KEY_SYNCED_SPEED_LIMITS, ""));
        }
        return syncedSpeedLimits;
    }

    private void remember(SyncedRegions regions, String key, double lat, double lon, int radius) {
        regions.add(lat, lon, radius, today());
        syncPrefs().edit().putString(key, regions.save()).apply();
    }

    private android.content.SharedPreferences syncPrefs() {
        return appContext.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE);
    }

    private static long today() {
        return System.currentTimeMillis() / 86_400_000L;
    }
    /**
     * Fetches open OpenStreetMap Overpass traffic cameras, maxspeed signs, toll booths,
     * traffic signals, fuel, and parking around the current car region (~55km radius) and caches offline.
     */
    public int syncOpenOsmRegionBlocking(OkHttpClient client, double centerLat, double centerLon) throws Exception {
        if (client == null) throw new Exception("Thiếu HTTP client");
        if (!NetHealthChecker.shouldAttemptOnline(appContext)) {
            throw new Exception("Thiết bị đang không có kết nối Internet để tải OSM");
        }
        double lat = (Double.isNaN(centerLat) || (centerLat == 0.0 && centerLon == 0.0)) ? 21.0285 : centerLat;
        double lon = (Double.isNaN(centerLon) || (centerLat == 0.0 && centerLon == 0.0)) ? 105.8542 : centerLon;
        int radMeters = 55000;
        String ql = String.format(Locale.US,
                "[out:json][timeout:25];("
                        + "node[\"highway\"=\"speed_camera\"](around:%d,%.4f,%.4f);"
                        + "node[\"enforcement\"=\"maxspeed\"](around:%d,%.4f,%.4f);"
                        + "node[\"man_made\"=\"surveillance\"][\"surveillance:zone\"=\"traffic\"](around:%d,%.4f,%.4f);"
                        + "node[\"man_made\"=\"surveillance\"][\"surveillance:type\"=\"ALPR\"](around:%d,%.4f,%.4f);"
                        + "node[\"maxspeed\"](around:25000,%.4f,%.4f);"
                        + "node[\"zone:maxspeed\"](around:25000,%.4f,%.4f);"
                        + "node[\"traffic_sign\"](around:%d,%.4f,%.4f);"
                        + "node[\"barrier\"=\"toll_booth\"](around:%d,%.4f,%.4f);"
                        + "node[\"highway\"=\"traffic_signals\"](around:%d,%.4f,%.4f);"
                        + "node[\"highway\"=\"rest_area\"](around:%d,%.4f,%.4f);"
                        + "node[\"amenity\"=\"fuel\"](around:%d,%.4f,%.4f);"
                        + "node[\"amenity\"=\"parking\"](around:%d,%.4f,%.4f);"
                        + "way[\"maxspeed\"](around:25000,%.4f,%.4f);"
                        + "way[\"maxspeed:forward\"](around:25000,%.4f,%.4f);"
                        + "way[\"maxspeed:backward\"](around:25000,%.4f,%.4f);"
                        + "way[\"zone:maxspeed\"](around:25000,%.4f,%.4f);"
                        + ");out center geom 4000;",
                radMeters, lat, lon,
                radMeters, lat, lon,
                radMeters, lat, lon,
                radMeters, lat, lon,
                lat, lon,
                lat, lon,
                radMeters, lat, lon,
                radMeters, lat, lon,
                25000, lat, lon,
                radMeters, lat, lon,
                25000, lat, lon,
                20000, lat, lon,
                lat, lon,
                lat, lon,
                lat, lon,
                lat, lon);
        String enc = URLEncoder.encode(ql, "UTF-8");
        OkHttpClient fast = NetHealthChecker.deriveFastClient(client, 4500L, 16000L);
        Exception lastErr = null;
        for (String endpoint : OVERPASS_ENDPOINTS) {
            if (!NetHealthChecker.shouldAttemptOnline(appContext)) break;
            Request req = new Request.Builder()
                    .url(endpoint + "?data=" + enc)
                    .header("Accept", "application/json")
                    .header("User-Agent", "CarKitKatLauncher/1.72 (AndroidCarNav)")
                    .build();
            try (Response resp = fast.newCall(req).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) {
                    lastErr = new Exception("Máy chủ OSM tạm bận (HTTP " + resp.code() + ")");
                    continue;
                }
                NetHealthChecker.markOnlineSuccess();
                String body = resp.body().string();
                List<TrafficItem> parsed = parseOverpassJson(body);
                if (!parsed.isEmpty()) {
                    upsertItemsBatch(parsed);
                    invalidateOverlayCache();
                }
                return parsed.size();
            } catch (Exception e) {
                lastErr = e;
                if (NetHealthChecker.isLikelyConnectivityFailure(e)) {
                    NetHealthChecker.markOnlineFailure(e);
                    break;
                }
            }
        }
        throw (lastErr != null ? lastErr : new Exception("Không thể kết nối Overpass OSM"));
    }

    /**
     * Quietly refreshes regional OSM speed/camera data when online and car moves > 35 km.
     */
    public void syncIfMovedFarWhenOnlineAsync(final OkHttpClient client, final double lat, final double lon) {
        if (client == null || Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0.0 && lon == 0.0)) return;
        if (!NetHealthChecker.shouldAttemptOnline(appContext) || autoSyncInFlight) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (!Double.isNaN(lastAutoSyncLat) && !Double.isNaN(lastAutoSyncLon)) {
            if (RouteResolver.distanceMeters(lat, lon, lastAutoSyncLat, lastAutoSyncLon) < 35000.0
                    && (now - lastAutoSyncMs) < 600_000L) {
                return;
            }
        }
        autoSyncInFlight = true;
        lastAutoSyncLat = lat;
        lastAutoSyncLon = lon;
        lastAutoSyncMs = now;
        CarThreads.start("traffic-sync", CarThreads.CAN_WAIT, () -> {
            try {
                syncOpenOsmRegionBlocking(client, lat, lon);
            } catch (Throwable ignored) {
            } finally {
                autoSyncInFlight = false;
            }
        });
    }

    public static List<TrafficItem> parseOverpassJson(String jsonStr) {
        List<TrafficItem> out = new ArrayList<>();
        if (jsonStr == null || jsonStr.isEmpty()) return out;
        try {
            JsonObjectStream elements = JsonObjectStream.ofArray(new StringReader(jsonStr), "elements");
            for (String text = elements.next(); text != null; text = elements.next()) {
                addOverpassElement(new JSONObject(text), out);
            }
        } catch (IOException | JSONException broken) {
            // Giữ những mục đã đọc được.
        }
        return out;
    }

    /** Một nút hoặc một con đường của OpenStreetMap; đường dài được rải thành nhiều điểm cách nhau 220 m. */
    private static void addOverpassElement(JSONObject el, List<TrafficItem> out) {
        JSONObject tags = el.optJSONObject("tags");
        if (tags == null) return;

        double lat = el.optDouble("lat", Double.NaN);
        double lon = el.optDouble("lon", Double.NaN);
        if (Double.isNaN(lat) || Double.isNaN(lon)) {
            JSONObject center = el.optJSONObject("center");
            if (center != null) {
                lat = center.optDouble("lat", Double.NaN);
                lon = center.optDouble("lon", Double.NaN);
            }
        }
        JSONArray geom = el.optJSONArray("geometry");
        if (geom != null && geom.length() >= 2) {
            double anchorLat = Double.NaN;
            double anchorLon = Double.NaN;
            int addedForWay = 0;
            for (int g = 0; g < geom.length(); g++) {
                JSONObject pt = geom.optJSONObject(g);
                if (pt == null) continue;
                double pLat = pt.optDouble("lat", Double.NaN);
                double pLon = pt.optDouble("lon", Double.NaN);
                if (Double.isNaN(pLat) || Double.isNaN(pLon)) continue;
                boolean isLast = (g == geom.length() - 1);
                if (Double.isNaN(anchorLat) || isLast
                        || RouteResolver.distanceMeters(anchorLat, anchorLon, pLat, pLon) >= 220.0) {
                    TrafficItem segItem = classifyOsmTags(pLat, pLon, tags, "osm");
                    if (segItem == null) break;
                    if (segItem.kind == KIND_SPEED_LIMIT || addedForWay == 0) {
                        out.add(segItem);
                        addedForWay++;
                        anchorLat = pLat;
                        anchorLon = pLon;
                    }
                }
            }
            if (addedForWay > 0) return;
        }
        if (Double.isNaN(lat) || Double.isNaN(lon)) return;
        TrafficItem item = classifyOsmTags(lat, lon, tags, "osm");
        if (item != null) {
            out.add(item);
        }
    }
    private static TrafficItem classifyOsmTags(double lat, double lon, JSONObject tags, String source) {
        String hw = tags.optString("highway", "");
        String enforcement = tags.optString("enforcement", "");
        String manMade = tags.optString("man_made", "");
        String survZone = tags.optString("surveillance:zone", "");
        String survType = tags.optString("surveillance:type", "");
        String surv = tags.optString("surveillance", "");
        String barrier = tags.optString("barrier", "");
        String amenity = tags.optString("amenity", "");
        String sign = tags.optString("traffic_sign", "");
        String maxSpeedRaw = tags.optString("maxspeed", "");
        if (maxSpeedRaw.isEmpty()) maxSpeedRaw = tags.optString("maxspeed:forward", "");
        if (maxSpeedRaw.isEmpty()) maxSpeedRaw = tags.optString("maxspeed:backward", "");
        if (maxSpeedRaw.isEmpty()) maxSpeedRaw = tags.optString("zone:maxspeed", "");
        String name = tags.optString("name", "");
        if (name.isEmpty()) name = tags.optString("ref", "");
        int parsedSpeed = parseSpeedLimitValue(maxSpeedRaw);
        if (parsedSpeed <= 0 && !sign.isEmpty()) {
            parsedSpeed = parseTrafficSignSpeedLimit(sign);
        }

        boolean isCamera = "speed_camera".equals(hw)
                || "maxspeed".equals(enforcement)
                || ("surveillance".equals(manMade)
                && ("traffic".equalsIgnoreCase(survZone)
                || "ALPR".equalsIgnoreCase(survType)
                || "traffic".equalsIgnoreCase(surv)));
        if (isCamera) {
            return new TrafficItem(KIND_CAMERA, lat, lon, parsedSpeed,
                    name.isEmpty() ? "Camera tốc độ" : name, source);
        }
        if ("toll_booth".equals(barrier)) {
            return new TrafficItem(KIND_TOLL, lat, lon, parsedSpeed,
                    name.isEmpty() ? "Trạm thu phí" : name, source);
        }
        if ("traffic_signals".equals(hw)) {
            return new TrafficItem(KIND_TRAFFIC_LIGHT, lat, lon, 0,
                    name.isEmpty() ? "Đèn giao thông" : name, source);
        }
        if ("rest_area".equals(hw) || "services".equals(hw)) {
            return new TrafficItem(KIND_REST_AREA, lat, lon, 0,
                    name.isEmpty() ? "Trạm dừng nghỉ" : name, source);
        }
        if ("fuel".equals(amenity)) {
            return new TrafficItem(KIND_FUEL, lat, lon, 0,
                    name.isEmpty() ? "Trạm xăng" : name, source);
        }
        if ("parking".equals(amenity)) {
            return new TrafficItem(KIND_PARKING, lat, lon, 0,
                    name.isEmpty() ? "Bãi đỗ xe" : name, source);
        }
        if (parsedSpeed >= 20 && parsedSpeed <= 160) {
            return new TrafficItem(KIND_SPEED_LIMIT, lat, lon, parsedSpeed,
                    name.isEmpty() ? ("Tối đa " + parsedSpeed + " km/h") : name, source);
        }
        return null;
    }

    public static List<TrafficItem> parseKmlFile(File file) {
        List<TrafficItem> out = new ArrayList<>();
        if (file == null || !file.isFile()) return out;
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), "UTF-8")) {
            XmlPullParserFactory factory = XmlPullParserFactory.newInstance();
            factory.setNamespaceAware(false);
            XmlPullParser xp = factory.newPullParser();
            xp.setInput(reader);

            boolean inPlacemark = false;
            String curName = "";
            String curDesc = "";
            String curCoords = "";
            String activeTag = "";

            int ev = xp.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    activeTag = xp.getName() != null ? xp.getName().toLowerCase(Locale.ROOT) : "";
                    if ("placemark".equals(activeTag)) {
                        inPlacemark = true;
                        curName = "";
                        curDesc = "";
                        curCoords = "";
                    }
                } else if (ev == XmlPullParser.TEXT && inPlacemark) {
                    String txt = xp.getText();
                    if (txt != null) {
                        if ("name".equals(activeTag)) curName += txt;
                        else if ("description".equals(activeTag)) curDesc += txt;
                        else if ("coordinates".equals(activeTag)) curCoords += txt;
                    }
                } else if (ev == XmlPullParser.END_TAG) {
                    String endTag = xp.getName() != null ? xp.getName().toLowerCase(Locale.ROOT) : "";
                    if ("placemark".equals(endTag) && inPlacemark) {
                        inPlacemark = false;
                        double[] latLon = parseFirstKmlCoord(curCoords);
                        if (latLon != null) {
                            out.add(classifyLabelToTrafficItem(
                                    latLon[0], latLon[1], curName.trim(), curDesc.trim(), "kml"));
                        }
                    }
                    activeTag = "";
                }
                ev = xp.next();
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static List<TrafficItem> parseGeoJsonFile(File file) {
        List<TrafficItem> out = new ArrayList<>();
        if (file == null || !file.isFile()) return out;
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buf = new byte[(int) Math.min(file.length(), 4L * 1024L * 1024L)];
            int read = fis.read(buf);
            if (read <= 0) return out;
            JSONObject root = new JSONObject(new String(buf, 0, read, "UTF-8"));
            JSONArray features = root.optJSONArray("features");
            if (features == null) return out;
            for (int i = 0; i < features.length(); i++) {
                JSONObject f = features.optJSONObject(i);
                if (f == null) continue;
                JSONObject geom = f.optJSONObject("geometry");
                JSONObject props = f.optJSONObject("properties");
                if (geom == null || !"Point".equalsIgnoreCase(geom.optString("type"))) continue;
                JSONArray coords = geom.optJSONArray("coordinates");
                if (coords == null || coords.length() < 2) continue;
                double lon = coords.optDouble(0, Double.NaN);
                double lat = coords.optDouble(1, Double.NaN);
                if (Double.isNaN(lat) || Double.isNaN(lon)) continue;
                String name = props != null ? props.optString("name", "") : "";
                String desc = props != null ? props.optString("description", "") : "";
                if (props != null && props.has("maxspeed")) {
                    desc += " " + props.optString("maxspeed");
                }
                out.add(classifyLabelToTrafficItem(lat, lon, name, desc, "kml"));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static TrafficItem classifyLabelToTrafficItem(
            double lat, double lon, String name, String desc, String source) {
        String merged = ((name != null ? name : "") + " " + (desc != null ? desc : "")).trim();
        String lower = RouteResolver.foldVietnamese(merged);
        int speed = parseSpeedLimitValue(merged);
        if (lower.contains("camera") || lower.contains("phat nguoi") || lower.contains("ban toc do")) {
            return new TrafficItem(KIND_CAMERA, lat, lon, speed,
                    name != null && !name.isEmpty() ? name : "Camera phạt nguội", source);
        }
        if (lower.contains("thu phi") || lower.contains("bot") || lower.contains("toll")) {
            return new TrafficItem(KIND_TOLL, lat, lon, speed,
                    name != null && !name.isEmpty() ? name : "Trạm thu phí", source);
        }
        if (lower.contains("den do") || lower.contains("den giao thong") || lower.contains("signal")) {
            return new TrafficItem(KIND_TRAFFIC_LIGHT, lat, lon, 0,
                    name != null && !name.isEmpty() ? name : "Đèn giao thông", source);
        }
        if (lower.contains("xang") || lower.contains("petrol") || lower.contains("fuel")) {
            return new TrafficItem(KIND_FUEL, lat, lon, 0,
                    name != null && !name.isEmpty() ? name : "Trạm xăng", source);
        }
        if (lower.contains("do xe") || lower.contains("bai xe") || lower.contains("parking")) {
            return new TrafficItem(KIND_PARKING, lat, lon, 0,
                    name != null && !name.isEmpty() ? name : "Bãi đỗ xe", source);
        }
        if (speed >= 20 && speed <= 140) {
            return new TrafficItem(KIND_SPEED_LIMIT, lat, lon, speed,
                    name != null && !name.isEmpty() ? name : ("Biển " + speed + " km/h"), source);
        }
        return new TrafficItem(KIND_CAMERA, lat, lon, 0,
                name != null && !name.isEmpty() ? name : "Cảnh báo giao thông", source);
    }

    public static int parseSpeedLimitValue(String raw) {
        if (raw == null || raw.isEmpty()) return 0;
        String t = raw.trim().toLowerCase(Locale.ROOT);
        if ("none".equals(t) || "signals".equals(t) || "variable".equals(t) || "walk".equals(t)) {
            return 0;
        }
        if ("vn:urban".equals(t)) return 50;
        if ("vn:rural".equals(t)) return 80;
        if ("vn:motorway".equals(t)) return 100;
        if ("vn:living_street".equals(t)) return 30;
        Matcher m = SPEED_NUM_PATTERN.matcher(t);
        if (m.find()) {
            try {
                int v = Integer.parseInt(m.group(1));
                if (t.contains("mph")) {
                    v = Math.round(v * 1.60934f);
                }
                if (v >= 20 && v <= 160) return v;
            } catch (NumberFormatException ignored) {
            }
        }
        return 0;
    }

    public static int parseTrafficSignSpeedLimit(String raw) {
        if (raw == null || raw.isEmpty()) return 0;
        String t = raw.trim().toLowerCase(Locale.ROOT);
        Matcher bracket = SIGN_BRACKET_NUM_PATTERN.matcher(t);
        if (bracket.find()) {
            int v = parseSpeedLimitValue(bracket.group(1));
            if (v >= 20) return v;
        }
        Matcher suffix = SIGN_SUFFIX_NUM_PATTERN.matcher(t);
        if (suffix.find()) {
            int v = parseSpeedLimitValue(suffix.group(1));
            if (v >= 20) return v;
        }
        if (t.contains("vn:p.127") || t.contains("maxspeed")) {
            return parseSpeedLimitValue(t.replace("vn:p.127", ""));
        }
        return parseSpeedLimitValue(t);
    }

    public static int inferDefaultVietnamSpeedLimitByHighway(String highwayTag) {
        if (highwayTag == null || highwayTag.isEmpty()) return 0;
        switch (highwayTag.toLowerCase(Locale.ROOT)) {
            case "motorway":
                return 100;
            case "trunk":
                return 80;
            case "primary":
                return 60;
            case "secondary":
            case "tertiary":
            case "unclassified":
            case "residential":
                return 50;
            case "living_street":
                return 30;
            default:
                return 0;
        }
    }

    /**
     * Infers statutory passenger-car speed limit under Vietnam Thông tư 38/2024/TT-BGTVT (Điều 6 & Điều 9)
     * from offline map road attributes ({@code highway}, {@code oneway}, {@code ref}, {@code urbanZone}).
     */
    public static SpeedLimitInfo inferVietnamSpeedLimitTT38(
            OfflineVectorTileProvider.RoadWayMatch wayMatch) {
        if (wayMatch == null) {
            return new SpeedLimitInfo(0, "", SOURCE_NONE, false, 0, -1);
        }
        return inferVietnamSpeedLimitTT38(
                wayMatch.highwayTag,
                wayMatch.oneWay,
                wayMatch.urbanZone,
                wayMatch.roadName,
                wayMatch.roadRef);
    }

    public static SpeedLimitInfo inferVietnamSpeedLimitTT38(
            String highwayTag,
            boolean oneWay,
            boolean urbanZone,
            String roadName,
            String roadRef) {
        String hw = highwayTag != null ? highwayTag.trim().toLowerCase(Locale.ROOT) : "";
        String cleanName = roadName != null ? roadName.trim() : "";
        String cleanRef = roadRef != null ? roadRef.trim() : "";
        if (hw.isEmpty() && cleanName.isEmpty() && cleanRef.isEmpty()) {
            return new SpeedLimitInfo(0, cleanName, SOURCE_NONE, false, 0, -1);
        }

        if ("motorway_link".equals(hw) || "trunk_link".equals(hw)) {
            return new SpeedLimitInfo(60, cleanName, SOURCE_TT38_LINK, false, 0, -1);
        }
        if ("primary_link".equals(hw) || "secondary_link".equals(hw) || "tertiary_link".equals(hw)) {
            return new SpeedLimitInfo(50, cleanName, SOURCE_TT38_LINK, false, 0, -1);
        }

        String foldedName = RouteResolver.foldVietnamese(cleanName);
        String foldedRef = RouteResolver.foldVietnamese(cleanRef);
        if ("motorway".equals(hw)
                || (!"primary".equals(hw) && !"secondary".equals(hw) && !"tertiary".equals(hw)
                        && (isExpresswayIdentifier(foldedName) || isPureExpresswayRef(foldedRef)))) {
            return new SpeedLimitInfo(100, cleanName, SOURCE_TT38_EXPRESSWAY, false, 0, -1);
        }

        if ("living_street".equals(hw) || isAlleyRoadName(foldedName)) {
            return new SpeedLimitInfo(30, cleanName, SOURCE_TT38_ALLEY, false, 0, -1);
        }

        if ("residential".equals(hw) || "unclassified".equals(hw)) {
            return new SpeedLimitInfo(50, cleanName, SOURCE_TT38_RESIDENTIAL, false, 0, -1);
        }

        if ("trunk".equals(hw) || "primary".equals(hw) || "secondary".equals(hw)) {
            if (urbanZone) {
                return oneWay
                        ? new SpeedLimitInfo(60, cleanName, SOURCE_TT38_URBAN_DUAL, false, 0, -1)
                        : new SpeedLimitInfo(50, cleanName, SOURCE_TT38_URBAN_2WAY, false, 0, -1);
            }
            return oneWay
                    ? new SpeedLimitInfo(90, cleanName, SOURCE_TT38_RURAL_DUAL, false, 0, -1)
                    : new SpeedLimitInfo(80, cleanName, SOURCE_TT38_RURAL_2WAY, false, 0, -1);
        }

        if ("tertiary".equals(hw)) {
            return urbanZone
                    ? new SpeedLimitInfo(50, cleanName, SOURCE_TT38_TERTIARY_URBAN, false, 0, -1)
                    : new SpeedLimitInfo(60, cleanName, SOURCE_TT38_TERTIARY_RURAL, false, 0, -1);
        }

        return new SpeedLimitInfo(0, cleanName, SOURCE_NONE, false, 0, -1);
    }

    private static boolean isExpresswayIdentifier(String folded) {
        if (folded == null || folded.isEmpty()) return false;
        if (folded.contains("duong gom") || folded.contains("cau vuot") || folded.contains("nut giao")) {
            return false;
        }
        return folded.startsWith("ct.")
                || folded.startsWith("ct ")
                || folded.startsWith("dct.")
                || folded.startsWith("dct ")
                || folded.startsWith("cao toc ")
                || folded.startsWith("duong cao toc ")
                || folded.startsWith("dai lo thang long");
    }

    private static boolean isPureExpresswayRef(String foldedRef) {
        if (foldedRef == null || foldedRef.isEmpty()) return false;
        String[] parts = foldedRef.split("[;,/]+");
        int count = 0;
        for (String rawPart : parts) {
            String tok = rawPart.trim();
            if (tok.isEmpty()) continue;
            count++;
            boolean isCt = tok.startsWith("ct.")
                    || tok.startsWith("ct ")
                    || tok.startsWith("dct.")
                    || tok.startsWith("dct ")
                    || (tok.length() >= 3 && tok.startsWith("ct") && Character.isDigit(tok.charAt(2)))
                    || (tok.length() >= 4 && tok.startsWith("dct") && Character.isDigit(tok.charAt(3)));
            if (!isCt) {
                return false;
            }
        }
        return count > 0;
    }

    public static String formatSpeedLimitSourceLabel(String source) {
        if (source == null || source.isEmpty()) return SOURCE_NONE;
        switch (source) {
            case SOURCE_TT38_EXPRESSWAY:
                return "Luật TT 38/2024 • Cao tốc";
            case SOURCE_TT38_LINK:
                return "Luật TT 38/2024 • Nhánh dẫn";
            case SOURCE_TT38_ALLEY:
                return "Luật TT 38/2024 • Ngõ / Khu dân cư hẹp";
            case SOURCE_TT38_RESIDENTIAL:
                return "Luật TT 38/2024 • Đường nội khu";
            case SOURCE_TT38_URBAN_DUAL:
                return "Luật TT 38/2024 • Đường đôi đô thị";
            case SOURCE_TT38_URBAN_2WAY:
                return "Luật TT 38/2024 • Đường 2 chiều đô thị";
            case SOURCE_TT38_RURAL_DUAL:
                return "Luật TT 38/2024 • Đường đôi ngoài đô thị";
            case SOURCE_TT38_RURAL_2WAY:
                return "Luật TT 38/2024 • Đường 2 chiều ngoài đô thị";
            case SOURCE_TT38_TERTIARY_URBAN:
                return "Luật TT 38/2024 • Đường nhánh đô thị";
            case SOURCE_TT38_TERTIARY_RURAL:
                return "Luật TT 38/2024 • Đường nhánh ngoài đô thị";
            default:
                return source;
        }
    }

    private static double[] parseFirstKmlCoord(String coords) {
        if (coords == null) return null;
        String[] tuples = coords.trim().split("\\s+");
        for (String tup : tuples) {
            String[] parts = tup.split(",");
            if (parts.length >= 2) {
                try {
                    double lon = Double.parseDouble(parts[0].trim());
                    double lat = Double.parseDouble(parts[1].trim());
                    if (Math.abs(lat) <= 90.0 && Math.abs(lon) <= 180.0 && !(lat == 0.0 && lon == 0.0)) {
                        return new double[]{lat, lon};
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }

    static int scoreCameraRichness(TrafficItem it) {
        if (it == null) return 0;
        int score = 0;
        if (it.speedLimitKmh >= 20 && it.speedLimitKmh <= 160) score += 100;
        if (!isGenericSpeedLabel(it.label)) score += 30;
        else if (it.label != null && !it.label.trim().isEmpty()) score += 5;
        if ("user".equals(it.source) || "kml".equals(it.source)) score += 10;
        else if ("osm_pack".equals(it.source)) score += 5;
        return score;
    }

    static void mergeCameraItemInto(List<TrafficItem> out, TrafficItem candidate, double dedupRadiusM) {
        if (out == null || candidate == null) return;
        for (int i = 0; i < out.size(); i++) {
            TrafficItem existing = out.get(i);
            if (existing.kind != KIND_CAMERA) continue;
            if (RouteResolver.distanceMeters(existing.lat, existing.lon, candidate.lat, candidate.lon) <= dedupRadiusM) {
                int bestLimit = existing.speedLimitKmh >= 20 ? existing.speedLimitKmh : candidate.speedLimitKmh;
                boolean existingGeneric = isGenericSpeedLabel(existing.label);
                boolean candidateGeneric = isGenericSpeedLabel(candidate.label);
                String bestLabel = existing.label;
                if (existingGeneric && !candidateGeneric) {
                    bestLabel = candidate.label;
                } else if (existingGeneric && candidateGeneric && candidate.label.length() > existing.label.length()) {
                    bestLabel = candidate.label;
                } else if (!existingGeneric && !candidateGeneric && candidate.label.length() > existing.label.length()
                        && RouteResolver.foldVietnamese(candidate.label).contains(
                                RouteResolver.foldVietnamese(existing.label))) {
                    bestLabel = candidate.label;
                }
                int existingScore = scoreCameraRichness(existing);
                int candidateScore = scoreCameraRichness(candidate);
                double useLat = candidateScore > existingScore ? candidate.lat : existing.lat;
                double useLon = candidateScore > existingScore ? candidate.lon : existing.lon;
                String useSource = candidateScore > existingScore ? candidate.source : existing.source;
                if (bestLimit != existing.speedLimitKmh || !bestLabel.equals(existing.label)
                        || candidateScore > existingScore) {
                    out.set(i, new TrafficItem(KIND_CAMERA, useLat, useLon, bestLimit, bestLabel, useSource));
                }
                return;
            }
        }
        out.add(candidate);
    }

    public static double computeCameraClusterRadiusMeters(double queryRadiusM) {
        if (queryRadiusM <= 8_000.0) return 45.0;
        return Math.max(45.0, Math.min(35_000.0, (queryRadiusM - 8_000.0) * 0.045));
    }

    public static List<TrafficItem> clusterCamerasSpatially(
            List<TrafficItem> items,
            final double centerLat,
            final double centerLon,
            double queryRadiusM,
            int cap) {
        if (items == null || items.isEmpty() || cap <= 0) return Collections.emptyList();
        if (items.size() <= cap) return new ArrayList<>(items);

        List<TrafficItem> sorted = new ArrayList<>(items);
        Collections.sort(sorted, (a, b) -> Double.compare(
                RouteResolver.distanceMeters(centerLat, centerLon, a.lat, a.lon),
                RouteResolver.distanceMeters(centerLat, centerLon, b.lat, b.lon)));

        double clusterRadiusM = computeCameraClusterRadiusMeters(queryRadiusM);
        List<TrafficItem> picked = new ArrayList<>(cap);
        List<TrafficItem> deferred = new ArrayList<>(sorted.size());

        for (int i = 0; i < sorted.size(); i++) {
            TrafficItem item = sorted.get(i);
            int nearIdx = -1;
            for (int j = 0; j < picked.size(); j++) {
                TrafficItem p = picked.get(j);
                if (RouteResolver.distanceMeters(item.lat, item.lon, p.lat, p.lon) <= clusterRadiusM) {
                    nearIdx = j;
                    break;
                }
            }
            if (nearIdx < 0) {
                if (picked.size() < cap) {
                    picked.add(item);
                } else {
                    deferred.add(item);
                }
            } else if (scoreCameraRichness(item) > scoreCameraRichness(picked.get(nearIdx))) {
                deferred.add(picked.get(nearIdx));
                picked.set(nearIdx, item);
            } else {
                deferred.add(item);
            }
        }

        if (picked.size() < cap && !deferred.isEmpty()) {
            double secondaryClusterM = Math.max(45.0, clusterRadiusM * 0.35);
            List<TrafficItem> leftover = new ArrayList<>();
            for (int i = 0; i < deferred.size() && picked.size() < cap; i++) {
                TrafficItem item = deferred.get(i);
                if (!containsNearSameKind(picked, KIND_CAMERA, item.lat, item.lon, secondaryClusterM)) {
                    picked.add(item);
                } else {
                    leftover.add(item);
                }
            }
            for (int i = 0; i < leftover.size() && picked.size() < cap; i++) {
                picked.add(leftover.get(i));
            }
        }

        Collections.sort(picked, (a, b) -> Double.compare(
                RouteResolver.distanceMeters(centerLat, centerLon, a.lat, a.lon),
                RouteResolver.distanceMeters(centerLat, centerLon, b.lat, b.lon)));
        return picked;
    }

    public static double computeCameraFetchRadiusMeters(double viewportRadiusM, float zoom) {
        double safeViewportM = Math.max(0.0, viewportRadiusM);
        double maxCapM = (zoom > 0f && zoom < 9.5f) ? 900_000.0 : 180_000.0;
        return Math.max(4500.0, Math.min(maxCapM, safeViewportM * 1.35));
    }

    public static boolean shouldRefetchCamerasForMove(
            double lat, double lon,
            double lastLat, double lastLon,
            double viewportRadiusM,
            double fetchRadiusM, double lastFetchRadiusM,
            long ageMs, boolean cacheEmpty) {
        if (Double.isNaN(lastLat) || Double.isNaN(lastLon) || lastFetchRadiusM <= 0.0) {
            return true;
        }
        double moveThreshM = Math.max(350.0, viewportRadiusM * 0.25);
        double movedM = RouteResolver.distanceMeters(lat, lon, lastLat, lastLon);
        if (movedM > moveThreshM) {
            return true;
        }
        if (fetchRadiusM > lastFetchRadiusM * 1.65 || fetchRadiusM < lastFetchRadiusM * 0.45) {
            return true;
        }
        long minAgeMs = cacheEmpty ? 3_000L : 12_000L;
        return ageMs >= minAgeMs;
    }

    public static String formatCameraCalloutLabel(TrafficItem cam) {
        if (cam == null) return "Cam";
        int limit = cam.speedLimitKmh;
        boolean hasLimit = limit >= 20 && limit <= 160;
        String place = extractCleanCameraPlaceName(cam.label, limit);
        if (place.isEmpty()) {
            return hasLimit ? ("Cam " + limit) : "Camera";
        }
        String prefix = hasLimit ? (limit + " • ") : "Cam • ";
        final int maxLen = 22;
        int budget = maxLen - prefix.length();
        if (place.length() > budget) {
            place = shortenCameraPlaceName(place, budget);
        }
        String combined = prefix + place;
        if (combined.length() <= maxLen) {
            return combined;
        }
        int cut = Math.max(prefix.length() + 1, maxLen - 1);
        String head = combined.substring(0, cut).trim();
        while (head.length() > prefix.length() + 1) {
            char last = head.charAt(head.length() - 1);
            if (last == '-' || last == '–' || last == '/' || last == '•' || last == ',') {
                head = head.substring(0, head.length() - 1).trim();
            } else {
                break;
            }
        }
        return head + "…";
    }

    public static String formatCameraInspectMessage(TrafficItem cam) {
        if (cam == null) return "Camera giám sát tốc độ";
        String raw = cam.label != null ? cam.label.trim() : "";
        String desc = raw.isEmpty() ? "Camera tốc độ" : raw;
        if (cam.speedLimitKmh >= 20 && cam.speedLimitKmh <= 160) {
            return desc + " • Giới hạn " + cam.speedLimitKmh + " km/h";
        }
        if (RouteResolver.foldVietnamese(desc).startsWith("camera")) {
            return desc;
        }
        return "Camera giám sát • " + desc;
    }

    private static String extractCleanCameraPlaceName(String rawLabel, int speedLimitKmh) {
        if (rawLabel == null) return "";
        String s = java.text.Normalizer.normalize(rawLabel.trim(), java.text.Normalizer.Form.NFC);
        if (s.isEmpty()) return "";

        for (int pass = 0; pass < 2; pass++) {
            if (isGenericCameraPrefixPhrase(RouteResolver.foldVietnamese(s))) {
                return "";
            }
            int sepIdx = findEarliestCameraSeparatorIndex(s);
            if (sepIdx > 0) {
                String head = s.substring(0, sepIdx).trim();
                if (isGenericCameraPrefixPhrase(RouteResolver.foldVietnamese(head))) {
                    int skip = sepIdx + 1;
                    while (skip < s.length()) {
                        char ch = s.charAt(skip);
                        if (ch == ' ' || ch == '•' || ch == '·' || ch == ':' || ch == '|' || ch == '-' || ch == '–') {
                            skip++;
                        } else {
                            break;
                        }
                    }
                    s = s.substring(skip).trim();
                    continue;
                }
            }
            String strippedLeading = stripLeadingCameraWords(s);
            if (!strippedLeading.equals(s)) {
                s = strippedLeading;
                continue;
            }
            break;
        }

        String folded = RouteResolver.foldVietnamese(s);
        if (folded.isEmpty() || isGenericCameraPrefixPhrase(folded)) {
            return "";
        }
        if (speedLimitKmh >= 20 && (folded.equals(String.valueOf(speedLimitKmh))
                || folded.equals(speedLimitKmh + " km/h")
                || folded.equals(speedLimitKmh + "km/h"))) {
            return "";
        }
        return s;
    }

    private static int findEarliestCameraSeparatorIndex(String s) {
        int best = -1;
        String[] seps = new String[]{"•", "·", ":", "|", " - ", " – "};
        for (String sep : seps) {
            int idx = s.indexOf(sep);
            if (idx > 0 && (best < 0 || idx < best)) {
                best = idx;
            }
        }
        return best;
    }

    private static boolean isGenericCameraPrefixPhrase(String folded) {
        if (folded == null || folded.isEmpty()) return true;
        return "camera".equals(folded)
                || "cam".equals(folded)
                || "camera phat nguoi".equals(folded)
                || "camera giao thong".equals(folded)
                || "camera giam sat".equals(folded)
                || "camera toc do".equals(folded)
                || "camera ban toc do".equals(folded)
                || "canh bao giao thong".equals(folded)
                || "speed camera".equals(folded)
                || "enforcement camera".equals(folded)
                || "tram kiem soat".equals(folded);
    }

    private static String stripLeadingCameraWords(String s) {
        String folded = RouteResolver.foldVietnamese(s);
        String[] prefixes = new String[]{
                "camera phat nguoi", "camera giao thong", "camera giam sat",
                "camera ban toc do", "camera toc do", "canh bao giao thong",
                "speed camera", "camera"
        };
        for (String p : prefixes) {
            if (folded.startsWith(p) && s.length() > p.length()) {
                char next = s.charAt(p.length());
                if (next == ' ' || next == '•' || next == '·' || next == ':' || next == '|' || next == '-' || next == '–') {
                    int idx = p.length();
                    while (idx < s.length()) {
                        char ch = s.charAt(idx);
                        if (ch == ' ' || ch == '•' || ch == '·' || ch == ':' || ch == '|' || ch == '-' || ch == '–') {
                            idx++;
                        } else {
                            break;
                        }
                    }
                    return s.substring(idx).trim();
                }
            }
        }
        if (s.length() > 4 && (s.startsWith("Cam ") || s.startsWith("cam ") || s.startsWith("CAM "))) {
            String rest = s.substring(4).trim();
            if (!rest.isEmpty() && !rest.toLowerCase(Locale.ROOT).startsWith("ranh")) {
                return rest;
            }
        }
        return s;
    }

    private static String shortenCameraPlaceName(String place, int budget) {
        String cur = place;
        if (cur.length() > budget) {
            String folded = RouteResolver.foldVietnamese(cur);
            if (folded.startsWith("duong cao toc ") && cur.length() > 14) {
                cur = "Cao tốc " + cur.substring(14).trim();
            }
        }
        if (cur.length() > budget) {
            int slashIdx = cur.indexOf(" / ");
            if (slashIdx >= 4) {
                String first = cur.substring(0, slashIdx).trim();
                if (first.length() <= budget) {
                    cur = first;
                }
            }
        }
        if (cur.length() > budget) {
            int parenIdx = cur.indexOf(" (");
            if (parenIdx >= 4) {
                cur = cur.substring(0, parenIdx).trim();
            }
        }
        if (cur.length() > budget) {
            String folded = RouteResolver.foldVietnamese(cur);
            if (folded.startsWith("duong ")
                    && !folded.startsWith("duong tinh ")
                    && !folded.startsWith("duong sat ")
                    && !folded.startsWith("duong huyen ")
                    && !folded.startsWith("duong vanh dai ")
                    && cur.length() > 6) {
                cur = cur.substring(6).trim();
            }
        }
        return cur;
    }

    private static boolean containsNearSameKind(
            List<TrafficItem> list, int kind, double lat, double lon, double maxDistM) {
        for (TrafficItem it : list) {
            if (it.kind == kind && RouteResolver.distanceMeters(lat, lon, it.lat, it.lon) <= maxDistM) {
                return true;
            }
        }
        return false;
    }

    private static double roundCoord(double v) {
        return Math.round(v * 100000.0) / 100000.0;
    }
}
