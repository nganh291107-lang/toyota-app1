package com.car.kitkatlauncher;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Local SQLite Vietnamese place gazetteer & offline cache (API 16+).
 * Pre-seeded from assets/offline_vn_places.tsv (~1,800+ VN hubs), enriched automatically
 * by online searches and Mapsforge .map regional POI indexing.
 */
public final class OfflinePlaceIndex extends SQLiteOpenHelper {

    public static final class PlaceEntry {
        public final String name;
        public final String subtitle;
        public final double lat;
        public final double lon;
        public final int sourceTier; // 1=built-in gazetteer, 2=vector .map, 3=online/saved cache

        public PlaceEntry(String name, String subtitle, double lat, double lon, int sourceTier) {
            this.name = name;
            this.subtitle = subtitle;
            this.lat = lat;
            this.lon = lon;
            this.sourceTier = sourceTier;
        }
    }

    private static final String DB_NAME = "offline_places_v1.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE = "places";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final Context appContext;
    private volatile boolean seeded = false;

    public OfflinePlaceIndex(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
        this.appContext = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "subtitle TEXT,"
                + "folded TEXT NOT NULL,"
                + "lat REAL NOT NULL,"
                + "lon REAL NOT NULL,"
                + "tier INTEGER NOT NULL DEFAULT 1,"
                + "UNIQUE(folded, lat, lon) ON CONFLICT REPLACE)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_places_folded ON " + TABLE + " (folded)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
    }

    public void ensureSeededAsync() {
        if (seeded) return;
        CarThreads.start("place-index", CarThreads.CAN_WAIT, this::ensureSeededBlocking);
    }

    public synchronized void ensureSeededBlocking() {
        if (seeded) return;
        try {
            SQLiteDatabase db = getWritableDatabase();
            Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE + " WHERE tier = 1", null);
            long count = 0L;
            if (c != null) {
                if (c.moveToFirst()) count = c.getLong(0);
                c.close();
            }
            if (count >= 100L) {
                seeded = true;
                return;
            }
            List<PlaceEntry> entries = loadGazetteerFromAssets();
            upsertBatchInternal(db, entries);
            seeded = true;
        } catch (Throwable ignored) {
        }
    }

    public boolean hasMapIndexedPlaces() {
        try {
            ensureSeededBlocking();
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE + " WHERE tier = 2", null)) {
                if (c.moveToFirst()) return c.getInt(0) >= 50;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public int getTotalPlaceCount() {
        try {
            ensureSeededBlocking();
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE, null)) {
                if (c.moveToFirst()) return c.getInt(0);
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public void upsertPlacesBatch(List<PlaceEntry> entries) {
        if (entries == null || entries.isEmpty()) return;
        try {
            SQLiteDatabase db = getWritableDatabase();
            upsertBatchInternal(db, entries);
        } catch (Throwable ignored) {
        }
    }

    public void cacheOnlineResults(List<RouteResolver.PlaceResult> results) {
        if (results == null || results.isEmpty()) return;
        List<PlaceEntry> batch = new ArrayList<>(results.size());
        for (RouteResolver.PlaceResult r : results) {
            if (r == null || r.name == null || r.name.trim().isEmpty()) continue;
            batch.add(new PlaceEntry(r.name.trim(), r.subtitle, r.lat, r.lon, 3));
        }
        upsertPlacesBatch(batch);
    }

    public RouteResolver.PlaceResult findNearestPlaceBlocking(double targetLat, double targetLon, double maxRadiusMeters) {
        try {
            ensureSeededBlocking();
            double degPad = Math.max(0.02, maxRadiusMeters / 111000.0);
            SQLiteDatabase db = getReadableDatabase();
            String sql = "SELECT name, subtitle, lat, lon FROM " + TABLE
                    + " WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?"
                    + " ORDER BY ((lat - ?) * (lat - ?) + (lon - ?) * (lon - ?)) ASC LIMIT 1";
            String[] args = new String[]{
                    String.valueOf(targetLat - degPad),
                    String.valueOf(targetLat + degPad),
                    String.valueOf(targetLon - degPad),
                    String.valueOf(targetLon + degPad),
                    String.valueOf(targetLat),
                    String.valueOf(targetLat),
                    String.valueOf(targetLon),
                    String.valueOf(targetLon)
            };
            try (Cursor c = db.rawQuery(sql, args)) {
                if (c.moveToFirst()) {
                    String name = c.getString(0);
                    String sub = c.getString(1);
                    double lat = c.getDouble(2);
                    double lon = c.getDouble(3);
                    if (RouteResolver.distanceMeters(targetLat, targetLon, lat, lon) <= maxRadiusMeters) {
                        return new RouteResolver.PlaceResult(name, sub, lat, lon);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public List<RouteResolver.PlaceResult> searchOffline(
            String query, final double biasLat, final double biasLon, final boolean hasBias, int maxResults) {
        ensureSeededBlocking();
        final String foldedQ = RouteResolver.foldVietnamese(query)
                .replaceAll("[.,/\\-()]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (foldedQ.length() < 2) return Collections.emptyList();
        String[] rawTokens = foldedQ.split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String t : rawTokens) {
            if (!t.isEmpty()) tokens.add(t);
        }
        if (tokens.isEmpty()) return Collections.emptyList();

        List<ScoredPlace> matches = queryTokensInDb(tokens, foldedQ, biasLat, biasLon, hasBias);
        if (matches.isEmpty() && tokens.size() >= 2) {
            List<String> core = stripGenericAdminTokens(tokens);
            if (!core.isEmpty() && core.size() < tokens.size()) {
                matches = queryTokensInDb(core, foldedQ, biasLat, biasLon, hasBias);
            }
        }

        Collections.sort(matches, new Comparator<ScoredPlace>() {
            @Override
            public int compare(ScoredPlace a, ScoredPlace b) {
                return Integer.compare(b.score, a.score);
            }
        });
        List<RouteResolver.PlaceResult> out = new ArrayList<>();
        for (int i = 0; i < matches.size() && out.size() < maxResults; i++) {
            out.add(matches.get(i).place);
        }
        return out;
    }

    private List<ScoredPlace> queryTokensInDb(
            List<String> tokens, String foldedQ, double biasLat, double biasLon, boolean hasBias) {
        String anchor = tokens.get(0);
        for (String t : tokens) {
            if (t.length() > anchor.length()) anchor = t;
        }
        StringBuilder sql = new StringBuilder(
                "SELECT name, subtitle, folded, lat, lon, tier FROM " + TABLE + " WHERE folded LIKE ?");
        for (int i = 0; i < tokens.size(); i++) {
            if (!tokens.get(i).equals(anchor)) {
                sql.append(" AND folded LIKE ?");
            }
        }
        sql.append(" LIMIT 220");

        List<String> argsList = new ArrayList<>();
        argsList.add("%" + escapeLike(anchor) + "%");
        for (String t : tokens) {
            if (!t.equals(anchor)) {
                argsList.add("%" + escapeLike(t) + "%");
            }
        }

        List<ScoredPlace> matches = new ArrayList<>();
        try {
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor c = db.rawQuery(sql.toString(), argsList.toArray(new String[0]))) {
                while (c.moveToNext()) {
                    String name = c.getString(0);
                    String sub = c.getString(1);
                    String fold = c.getString(2);
                    double lat = c.getDouble(3);
                    double lon = c.getDouble(4);
                    int tier = c.getInt(5);
                    int score = scoreOfflineEntry(name, sub, fold, foldedQ, tokens, tier, lat, lon, biasLat, biasLon, hasBias);
                    matches.add(new ScoredPlace(new RouteResolver.PlaceResult(name, sub, lat, lon), score));
                }
            }
        } catch (Throwable ignored) {
        }
        return matches;
    }

    private static List<String> stripGenericAdminTokens(List<String> tokens) {
        List<String> core = new ArrayList<>();
        for (String t : tokens) {
            if ("duong".equals(t) || "pho".equals(t) || "thanh".equals(t) || "tinh".equals(t)
                    || "quan".equals(t) || "huyen".equals(t) || "phuong".equals(t) || "xa".equals(t)
                    || "thi".equals(t) || "tran".equals(t) || "dao".equals(t) || "tron".equals(t)
                    || "vong".equals(t) || "xuyen".equals(t) || "trung".equals(t) || "tam".equals(t)
                    || "tp".equals(t)) {
                continue;
            }
            core.add(t);
        }
        return core;
    }

    private static int scoreOfflineEntry(
            String name, String sub, String foldedHay, String qFold, List<String> tokens,
            int tier, double lat, double lon, double bLat, double bLon, boolean hasBias) {
        String nameFold = RouteResolver.foldVietnamese(name);
        int score = tier == 3 ? 25 : (tier == 1 ? 15 : 8);
        if (nameFold.equals(qFold)) score += 260;
        else if (nameFold.startsWith(qFold)) score += 150;
        else if (nameFold.contains(qFold)) score += 95;
        if (sub != null && sub.contains("Tỉnh / Thành phố")) score += 35;
        for (String t : tokens) {
            if (nameFold.contains(t)) score += 30;
            else if (foldedHay.contains(t)) score += 10;
        }
        if (hasBias) {
            double km = RouteResolver.distanceMeters(bLat, bLon, lat, lon) / 1000.0;
            if (km < 8.0) score += 50;
            else if (km < 30.0) score += 32;
            else if (km < 80.0) score += 15;
            else if (km > 350.0) score -= 20;
        }
        return score;
    }

    private static final class ScoredPlace {
        final RouteResolver.PlaceResult place;
        final int score;

        ScoredPlace(RouteResolver.PlaceResult place, int score) {
            this.place = place;
            this.score = score;
        }
    }

    private void upsertBatchInternal(SQLiteDatabase db, List<PlaceEntry> entries) {
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            for (PlaceEntry e : entries) {
                if (e == null || e.name == null || e.name.trim().isEmpty()) continue;
                String folded = RouteResolver.foldVietnamese(e.name + " " + (e.subtitle != null ? e.subtitle : ""));
                if (folded.isEmpty()) continue;
                cv.clear();
                cv.put("name", e.name.trim());
                cv.put("subtitle", e.subtitle != null ? e.subtitle : "Việt Nam");
                cv.put("folded", folded);
                cv.put("lat", Math.round(e.lat * 100000.0) / 100000.0);
                cv.put("lon", Math.round(e.lon * 100000.0) / 100000.0);
                cv.put("tier", e.sourceTier);
                db.insertWithOnConflict(TABLE, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private List<PlaceEntry> loadGazetteerFromAssets() {
        List<PlaceEntry> list = new ArrayList<>();
        try (InputStream is = appContext.getAssets().open("offline_vn_places.tsv");
             BufferedReader br = new BufferedReader(new InputStreamReader(is, UTF8))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                String[] parts = line.split("\t");
                if (parts.length < 4) continue;
                try {
                    double lat = Double.parseDouble(parts[2].trim());
                    double lon = Double.parseDouble(parts[3].trim());
                    list.add(new PlaceEntry(parts[0].trim(), parts[1].trim(), lat, lon, 1));
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
