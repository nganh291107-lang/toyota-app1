package com.car.kitkatlauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Vẽ một bức nền bản đồ ({@link MapScene}): ảnh nền, đường đi, và xếp chỗ cho các nhãn. Chỉ chạy trên luồng "map-render"
 * nên không cần khóa; luồng giao diện chỉ nhận kết quả đã xong.
 */
final class MapSceneRenderer {

    private static final int MAX_NATIVE_TILE_ZOOM = 19;
    private static final int MAX_TILES = 40;

    private static Paint stroke() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    private static Paint text(Paint.Align align) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextAlign(align);
        return p;
    }

    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint flatPaint = new Paint();
    private final Paint gridPaint = new Paint();
    private final Paint altOutline = stroke();
    private final Paint altCore = stroke();
    private final Paint routeShadow = stroke();
    private final Paint routeOutline = stroke();
    private final Paint routePast = stroke();
    private final Paint routeCore = stroke();
    private final Paint chevronPaint = stroke();
    private final Paint turnOutline = stroke();
    private final Paint turnCore = stroke();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = stroke();
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nameText = text(Paint.Align.CENTER);
    private final Paint nameHalo = text(Paint.Align.CENTER);
    private final Paint tagText = text(Paint.Align.LEFT);
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();

    private final Matrix tiltMatrix = new Matrix();
    private final float[] matrixValues = new float[9];
    private final Rect tileSrc = new Rect();
    private final RectF tileDst = new RectF();
    private final Path routePath = new Path();
    private final Path smallPath = new Path();
    private final RectF scratchRect = new RectF();
    private final double[] world = new double[2];
    private final float[] point = new float[2];
    private final double[] distM = new double[1];
    /** Phần mặt đất nằm trong cả bức nền, và phần nằm trong màn hình lúc này. */
    private final VisibleArea area = new VisibleArea();
    private final VisibleArea onScreen = new VisibleArea();
    private final RouteGeometry.Viewport viewport = new RouteGeometry.Viewport();

    private static final class PathPen implements RouteGeometry.PathSink {
        Path path;

        @Override
        public void moveTo(float px, float py) {
            path.moveTo(px, py);
        }

        @Override
        public void lineTo(float px, float py) {
            path.lineTo(px, py);
        }
    }

    private final PathPen pen = new PathPen();

    private final MapSprite.Cache nameSprites = new MapSprite.Cache(48);
    private final MapSprite.Cache tagSprites = new MapSprite.Cache(64);
    private String spriteStyle = "";

    // Trạng thái của lần vẽ đang chạy.
    private MapScene.Request q;
    private MapProjection v;
    private float dp;
    private final List<MapScene.Marker> markers = new ArrayList<>();
    /** Những ô chữ nhật đã có nhãn, để nhãn sau không đè lên. */
    private final List<RectF> taken = new ArrayList<>();
    private boolean missingInView;

    /** @param target ảnh đúng cỡ {@code request.groundWidth() x groundHeight()} */
    MapScene render(MapScene.Request request, Bitmap target) {
        final PerfProbe.PartsClock clock = PerfProbe.MAP_PARTS;
        clock.start();
        q = request;
        v = request.view;
        dp = request.density;
        markers.clear();
        taken.clear();
        missingInView = false;

        float dayBrightness = q.settings.dayMapBrightness;
        target.eraseColor(q.dark ? 0xFF171E2C : MapDisplaySettings.blendDayBaseBackground(dayBrightness));
        Canvas canvas = new Canvas(target);
        double farY = v.localY(-q.marginY);
        double nearY = v.localY(q.height + q.marginY);
        double farWidth = v.localWidthAt(-q.marginY);
        double pad = 40.0 * dp;
        viewport.set(v.worldSize, v.centerX * v.worldSize, v.centerY * v.worldSize, v.rotDeg,
                (float) ((-q.marginX - v.pivotX) * farWidth - pad),
                (float) ((q.width + q.marginX - v.pivotX) * farWidth + pad),
                (float) (farY - pad), (float) (nearY + pad));

        boolean turned = Math.abs(v.rotDeg) >= 2f;
        double centerLat = MapProjection.latOf(v.centerY);
        double centerLon = MapProjection.lonOf(v.centerX);
        if (turned || q.interactive) MapNearby.loadNamesAround(centerLat, centerLon);
        double metersPerPx = RouteGeometry.metersPerUnit(centerLat) / v.worldSize;
        double halfSpanPx = 0.5 * Math.hypot((q.width + 48) * farWidth, nearY - farY + 48);
        MapNearby.loadCamerasAround(centerLat, centerLon, Math.max(1200.0, halfSpanPx * metersPerPx), v.zoom);
        clock.done(PerfProbe.MAP_SETUP);

        v.fillTiltMatrix(q.marginX, q.marginY, matrixValues);
        tiltMatrix.setValues(matrixValues);
        canvas.save();
        canvas.concat(tiltMatrix);
        canvas.save();
        canvas.rotate(-v.rotDeg);
        drawTiles(canvas, turned);
        canvas.restore();
        canvas.restore();
        if (!q.dark && q.settings.mapType != MapDisplaySettings.MAP_TYPE_SATELLITE) {
            int veil = MapDisplaySettings.computeDayTileScrimAlpha(dayBrightness);
            if (veil > 0) {
                flatPaint.setColor(Color.argb(veil, 12, 17, 26));
                canvas.drawRect(0f, 0f, target.getWidth(), target.getHeight(), flatPaint);
            }
        }
        clock.done(PerfProbe.MAP_TILES);

        int progress = q.progressIndex;
        if (q.route != null && q.route.geometry().size >= 2) {
            canvas.save();
            canvas.concat(tiltMatrix);
            progress = drawRoutes(canvas);
            canvas.restore();
        }
        clock.done(PerfProbe.MAP_ROUTES);

        String style = dp + "|" + q.height + "|" + q.width + "|" + q.dark + "|" + q.settings.mapType + "|" + q.interactive;
        if (!style.equals(spriteStyle)) {
            spriteStyle = style;
            nameSprites.clear();
            tagSprites.clear();
        }
        placeDestinationTag();
        if (q.interactive && q.route != null && !q.moving) {
            if (!q.routes.isEmpty() && (q.preview || (q.routes.size() > 1 && q.settings.showAltRoutePillsInNav))) {
                placeRouteTags();
            }
            if (!q.preview && q.settings.showNextTurnCallout) placeTurnTags();
        }
        clock.done(PerfProbe.MAP_TAGS);
        placeCameras();
        clock.done(PerfProbe.MAP_CAMERAS);
        if (turned) placeNames();
        clock.done(PerfProbe.MAP_NAMES);
        return new MapScene(request, target, new ArrayList<>(markers), progress, missingInView);
    }

    // --- Ảnh nền -----------------------------------------------------------------------------------------------

    /** Khung vẽ đang có gốc ở tâm bản đồ, trục thẳng bắc nam. */
    private void drawTiles(Canvas canvas, boolean withoutLabels) {
        double centerPxX = v.centerX * v.worldSize;
        double centerPxY = v.centerY * v.worldSize;
        measure(area, q.marginX, q.marginY);
        measure(onScreen, 0, 0);

        int zoom = Math.max(3, Math.min(MAX_NATIVE_TILE_ZOOM, (int) Math.floor(v.zoom)));
        double size;
        int minX;
        int maxX;
        int minY;
        int maxY;
        while (true) {
            size = v.worldSize / (1 << zoom);
            minX = (int) Math.floor((centerPxX + area.minX) / size);
            maxX = (int) Math.floor((centerPxX + area.maxX) / size);
            minY = Math.max(0, (int) Math.floor((centerPxY + area.minY) / size));
            maxY = Math.min((1 << zoom) - 1, (int) Math.floor((centerPxY + area.maxY) / size));
            if ((maxX - minX + 1) * (maxY - minY + 1) <= MAX_TILES || zoom <= 5) break;
            zoom--;
        }
        int style = TileSources.styleOf(q.settings.mapType, withoutLabels);
        int count = 1 << zoom;
        boolean anything = false;
        int used = 0;
        for (int y = minY; y <= maxY; y++) {
            for (int rawX = minX; rawX <= maxX; rawX++) {
                float left = (float) (rawX * size - centerPxX);
                float top = (float) (y * size - centerPxY);
                tileDst.set(left, top, left + (float) size + 0.9f, top + (float) size + 0.9f);
                if (area.misses(tileDst.left, tileDst.top, tileDst.right, tileDst.bottom)) continue;
                used++;
                int x = ((rawX % count) + count) % count;
                Bitmap tile = MapTiles.find(style, zoom, x, y);
                if (tile != null) {
                    tileSrc.set(0, 0, tile.getWidth(), tile.getHeight());
                    canvas.drawBitmap(tile, tileSrc, tileDst, tilePaint);
                    anything = true;
                    continue;
                }
                missingInView |= !onScreen.misses(tileDst.left, tileDst.top, tileDst.right, tileDst.bottom);
                anything |= drawCoarserTile(canvas, style, zoom, x, y);
                MapTiles.request(style, zoom, x, y);
            }
        }
        MapTiles.keepEnoughFor(used);
        if (!anything) drawGrid(canvas);
    }

    private void measure(VisibleArea out, int marginX, int marginY) {
        for (int corner = 0; corner < 4; corner++) {
            v.toWorld((corner & 1) == 0 ? -marginX : q.width + marginX,
                    (corner & 2) == 0 ? -marginY : q.height + marginY, world, 0);
            out.setCorner(corner, (world[0] - v.centerX) * v.worldSize, (world[1] - v.centerY) * v.worldSize);
        }
        out.close();
    }

    /** Ô chi tiết chưa nạp xong: phóng tạm một phần của ô thô hơn. */
    private boolean drawCoarserTile(Canvas canvas, int style, int zoom, int x, int y) {
        for (int up = 1; up <= 7 && zoom - up >= 3; up++) {
            Bitmap tile = MapTiles.find(style, zoom - up, x >> up, y >> up);
            if (tile == null) continue;
            int part = Math.max(1, MapTiles.SIZE >> up);
            int px = (x & ((1 << up) - 1)) * part;
            int py = (y & ((1 << up) - 1)) * part;
            tileSrc.set(px, py, px + part, py + part);
            canvas.drawBitmap(tile, tileSrc, tileDst, tilePaint);
            return true;
        }
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f);
        gridPaint.setColor(q.dark ? 0x16FFFFFF : 0x12000000);
        canvas.drawRect(tileDst, gridPaint);
        return false;
    }

    private void drawGrid(Canvas canvas) {
        gridPaint.setStrokeWidth(1f);
        gridPaint.setColor(q.dark ? 0x14FFFFFF : 0x10000000);
        float step = Math.max(36, Math.min(q.width, q.height) / 6);
        for (float x = (float) (Math.floor(area.minX / step) * step); x <= area.maxX; x += step) {
            canvas.drawLine(x, (float) area.minY, x, (float) area.maxY, gridPaint);
        }
        for (float y = (float) (Math.floor(area.minY / step) * step); y <= area.maxY; y += step) {
            canvas.drawLine((float) area.minX, y, (float) area.maxX, y, gridPaint);
        }
    }

    // --- Đường đi ----------------------------------------------------------------------------------------------

    /** Khung vẽ đang có gốc ở tâm bản đồ, trục theo hướng nhìn. @return xe đang ở đoạn thứ mấy */
    private int drawRoutes(Canvas canvas) {
        float widthScale = (q.height <= 600 || (dp <= 1.25f && q.width <= 920)) ? 1.12f : 1.0f;
        float mainWidth = (q.interactive ? 8.8f : 5.4f) * dp * widthScale;

        if (q.routes.size() > 1) {
            float coreWidth = Math.max(3.0f * dp, mainWidth * (q.interactive ? 0.66f : 0.56f));
            altOutline.setStrokeWidth(coreWidth + 2.8f * dp);
            altOutline.setColor(q.dark ? 0xDD1E3A8A : 0xEB1E40AF);
            altCore.setStrokeWidth(coreWidth);
            altCore.setColor(q.dark ? 0xCC60A5FA : 0xF593C5FD);
            for (int i = 0; i < q.routes.size(); i++) {
                RouteGeometry other = q.routes.get(i).geometry();
                if (i == q.selected || other.size < 2) continue;
                trace(routePath, other, 0, other.size - 1);
                canvas.drawPath(routePath, altOutline);
                canvas.drawPath(routePath, altCore);
            }
        }

        RouteGeometry geometry = q.route.geometry();
        int last = geometry.size - 1;
        int progress = q.progressIndex;
        int split = 0;
        if (q.hasCar) {
            int near = geometry.nearestSegment(q.carLat, q.carLon, progress, progress + 24, distM);
            if (distM[0] <= 80.0) {
                progress = Math.max(progress, near);
                split = progress;
            } else {
                near = geometry.nearestSegment(q.carLat, q.carLon, 0, last, distM);
                if (distM[0] <= 95.0) {
                    progress = near;
                    split = progress;
                }
            }
        }

        MapDisplaySettings s = q.settings;
        if (split > 0) {
            routePast.setStrokeWidth(mainWidth * 0.82f);
            routePast.setColor(q.dark ? 0x883A4E70 : 0x887B8AA8);
            trace(routePath, geometry, 0, split);
            canvas.drawPath(routePath, routePast);
        }
        routeShadow.setStrokeWidth(mainWidth + 6.4f * dp);
        routeShadow.setColor(q.dark ? 0x5500163E : 0x2C001040);
        routeOutline.setStrokeWidth(mainWidth + 3.4f * dp);
        routeOutline.setColor(s.getActiveRouteOutlineColor());
        routeCore.setStrokeWidth(mainWidth);
        routeCore.setColor(s.getActiveRouteCoreColor());
        trace(routePath, geometry, split, last);
        canvas.drawPath(routePath, routeShadow);
        canvas.drawPath(routePath, routeOutline);
        canvas.drawPath(routePath, routeCore);

        if (!q.moving && s.showRouteShimmer) {
            if (v.zoom >= 13.0f) {
                float spacingPx = Math.max(46f, (q.interactive ? 54f : 44f) * dp);
                float arm = Math.max(2.6f * dp, mainWidth * 0.36f);
                routePath.reset();
                pen.path = routePath;
                geometry.chevronsTo(viewport, split, last,
                        spacingPx * RouteGeometry.metersPerUnit(MapProjection.latOf(v.centerY)) / v.worldSize, arm, pen);
                chevronPaint.setColor(0xE8F4FAFF);
                chevronPaint.setStrokeWidth(Math.max(1.5f * dp, mainWidth * 0.22f));
                canvas.drawPath(routePath, chevronPaint);
            }
            RouteResolver.RouteStep step = q.interactive ? currentStep() : null;
            if (step != null && step.polyIdx > 0 && step.polyIdx <= last
                    && !"depart".equalsIgnoreCase(step.maneuverType)) {
                drawTurnArrow(canvas, geometry, step.polyIdx, mainWidth);
            }
        }

        local(q.carLat, q.carLon);
        float carX = point[0];
        float carY = point[1];
        if (local(q.route.originLat, q.route.originLon) && isApart(carX, carY)) {
            drawPin(canvas, point[0], point[1], 5.2f * dp, 0xFF1A73E8, false);
        }
        if (q.route.hasVia && !Double.isNaN(q.route.viaLat) && local(q.route.viaLat, q.route.viaLon)) {
            drawPin(canvas, point[0], point[1], 5.8f * dp, 0xFFFBBC04, true);
        }
        RouteResolver.RouteStep next = currentStep();
        if (next != null && local(next.lat, next.lon) && isApart(carX, carY)) {
            drawPin(canvas, point[0], point[1], 5.2f * dp, 0xFFFFFFFF, true);
        }
        if (local(q.route.destLat, q.route.destLon)) {
            GoogleMapIcons.drawGoogleTeardropPin(
                    canvas, point[0], point[1], 16f * dp, fill, rim, shadow, smallPath);
        }
        return progress;
    }

    private RouteResolver.RouteStep currentStep() {
        List<RouteResolver.RouteStep> steps = q.route.steps;
        return steps != null && q.step >= 0 && q.step < steps.size() ? steps.get(q.step) : null;
    }

    private boolean isApart(float x, float y) {
        return !q.hasCar || Math.hypot(point[0] - x, point[1] - y) > 20f * dp;
    }

    private void trace(Path path, RouteGeometry geometry, int start, int end) {
        path.reset();
        pen.path = path;
        geometry.clipTo(viewport, start, end, 2.2, pen);
    }

    /** Vị trí trên mặt bản đồ chưa nghiêng, trục theo hướng nhìn, ghi vào {@link #point}. @return có trong khung vẽ không */
    private boolean local(double lat, double lon) {
        double dx = (RouteGeometry.mercatorX(lon) - v.centerX) * v.worldSize;
        double dy = (RouteGeometry.mercatorY(lat) - v.centerY) * v.worldSize;
        double x = dx * viewport.cos + dy * viewport.sin;
        double y = -dx * viewport.sin + dy * viewport.cos;
        point[0] = (float) x;
        point[1] = (float) y;
        return x >= viewport.minX && x <= viewport.maxX && y >= viewport.minY && y <= viewport.maxY;
    }

    private void drawPin(Canvas canvas, float x, float y, float r, int color, boolean withHalo) {
        if (withHalo) {
            fill.setColor((color & 0x00FFFFFF) | 0x36000000);
            canvas.drawCircle(x, y, r * 1.75f, fill);
        }
        fill.setColor(color);
        canvas.drawCircle(x, y, r, fill);
        rim.setColor(0xFFFFFFFF);
        rim.setStrokeWidth(Math.max(2f, r * 0.36f));
        canvas.drawCircle(x, y, r, rim);
    }

    /** Mũi tên trắng bẻ theo đúng khúc cua sắp tới, nằm trên mặt đường. */
    private void drawTurnArrow(Canvas canvas, RouteGeometry geometry, int turnIdx, float mainWidth) {
        int from = turnIdx;
        while (from > 0 && geometry.remainingM[from] - geometry.remainingM[turnIdx] < 42.0) from--;
        int to = turnIdx;
        while (to < geometry.size - 1 && geometry.remainingM[turnIdx] - geometry.remainingM[to] < 28.0) to++;
        if (to <= from) return;
        trace(routePath, geometry, from, to);
        turnOutline.setColor(0xFF1D4ED8);
        turnOutline.setStrokeWidth(mainWidth * 1.05f);
        turnCore.setColor(0xFFFFFFFF);
        turnCore.setStrokeWidth(mainWidth * 0.72f);
        canvas.drawPath(routePath, turnOutline);
        canvas.drawPath(routePath, turnCore);

        double[] lats = q.route.polyLats;
        double[] lons = q.route.polyLons;
        local(lats[to - 1], lons[to - 1]);
        float backX = point[0];
        float backY = point[1];
        if (!local(lats[to], lons[to])) return;
        float tipX = point[0];
        float tipY = point[1];
        float len = (float) Math.hypot(tipX - backX, tipY - backY);
        if (len <= 1f) return;
        float ux = (tipX - backX) / len;
        float uy = (tipY - backY) / len;
        float head = mainWidth * 1.15f;
        float wing = mainWidth * 0.85f;
        smallPath.reset();
        smallPath.moveTo(tipX + ux * head * 0.45f, tipY + uy * head * 0.45f);
        smallPath.lineTo(tipX - ux * head * 0.55f - uy * wing, tipY - uy * head * 0.55f + ux * wing);
        smallPath.lineTo(tipX - ux * head * 0.55f + uy * wing, tipY - uy * head * 0.55f - ux * wing);
        smallPath.close();
        fill.setColor(0xFFFFFFFF);
        canvas.drawPath(smallPath, fill);
        rim.setColor(0xFF1D4ED8);
        rim.setStrokeWidth(1.6f * dp);
        canvas.drawPath(smallPath, rim);
    }

    // --- Xếp chỗ cho nhãn --------------------------------------------------------------------------------------

    /** Đổi vị trí ra điểm trên màn hình, ghi vào {@link #point}. */
    private void project(double worldX, double worldY) {
        v.toScreen(worldX, worldY, point, 0);
    }

    private boolean isFree(float l, float t, float r, float b) {
        for (int i = 0; i < taken.size(); i++) {
            RectF other = taken.get(i);
            if (other.left < r && l < other.right && other.top < b && t < other.bottom) return false;
        }
        return true;
    }

    private void take(float l, float t, float r, float b) {
        taken.add(new RectF(l, t, r, b));
    }

    private void add(double worldX, double worldY, MapSprite sprite, RectF touchArea, Object target) {
        if (sprite != null) markers.add(new MapScene.Marker(worldX, worldY, sprite, touchArea, target));
    }

    private void placeDestinationTag() {
        if (q.route == null || q.route.destName == null || q.route.destName.isEmpty()) return;
        double wx = RouteGeometry.mercatorX(q.route.destLon);
        double wy = RouteGeometry.mercatorY(q.route.destLat);
        project(wx, wy);
        float x = point[0];
        float y = point[1];
        if (x < -30f || x > q.width + 30f || y < 24f || y > q.height + 20f) return;
        final String name = q.route.destName.length() > 26 ? q.route.destName.substring(0, 23) + "..." : q.route.destName;
        final float size = 10.2f * dp;
        tagText.setTextSize(size);
        float half = tagText.measureText(name) * 0.5f;
        final float base = -15f * dp;
        final RectF box = new RectF(-half - size * 0.68f, base - size * 1.32f, half + size * 0.68f, base + size * 0.45f);
        take(x + box.left, y + box.top, x + box.right, y + box.bottom);
        MapSprite sprite = tagSprites.get("dest" + name);
        if (sprite == null) {
            sprite = tagSprites.put("dest" + name, MapSprite.render(box.left, box.top, box.right, box.bottom, c -> {
                fill.setColor(0xDE141A29);
                c.drawRoundRect(box, size * 0.45f, size * 0.45f, fill);
                tagText.setColor(0xFFFFFFFF);
                c.drawText(name, box.left + size * 0.68f, base, tagText);
            }));
        }
        add(wx, wy, sprite, null, null);
    }

    // Tên đường --------------------------------------------------------------------------------------------------

    private final List<MapNearby.RoadName> names = new ArrayList<>();
    private RouteResolver.RouteData namesOfRoute;
    private int namesOfStep = -1;
    private List<MapNearby.RoadName> namesOfList;

    /** Gom tên đường sẽ hiện, quan trọng xếp trước. Chỉ làm lại khi lộ trình, bước rẽ hoặc danh sách tên đường đổi. */
    private void collectNames() {
        List<MapNearby.RoadName> nearby = MapNearby.names();
        if (namesOfRoute == q.route && namesOfStep == q.step && namesOfList == nearby) return;
        namesOfRoute = q.route;
        namesOfStep = q.step;
        namesOfList = nearby;
        names.clear();
        Set<String> seen = new HashSet<>();
        if (q.route != null && q.route.steps != null) {
            for (int i = Math.max(0, q.step); i < q.route.steps.size(); i++) {
                RouteResolver.RouteStep st = q.route.steps.get(i);
                String name = st.streetName != null ? st.streetName.trim() : "";
                if (name.length() < 2) continue;
                MapNearby.RoadName label = new MapNearby.RoadName(st.lat, st.lon, name, i == q.step ? 100 : 88);
                if (seen.add(label.key())) names.add(label);
            }
        }
        for (MapNearby.RoadName label : nearby) {
            if (seen.add(label.key())) names.add(label);
        }
        Collections.sort(names, new Comparator<MapNearby.RoadName>() {
            @Override
            public int compare(MapNearby.RoadName a, MapNearby.RoadName b) {
                return b.priority < a.priority ? -1 : (b.priority > a.priority ? 1 : 0);
            }
        });
    }

    private void placeNames() {
        collectNames();
        if (names.isEmpty()) return;
        boolean compact = q.height <= 600 || (dp <= 1.25f && q.width <= 920);
        final float size = (q.interactive ? (compact ? 12.6f : 11.4f) : 9.4f) * dp;
        boolean light = q.dark || q.settings.mapType == MapDisplaySettings.MAP_TYPE_SATELLITE;
        nameText.setTextSize(size);
        nameText.setColor(light ? 0xFFF8FAFC : 0xFF0F172A);
        nameHalo.setStyle(Paint.Style.STROKE);
        nameHalo.setStrokeJoin(Paint.Join.ROUND);
        nameHalo.setTextSize(size);
        nameHalo.setStrokeWidth(3.4f * dp);
        nameHalo.setColor(light ? 0xEE0B1220 : 0xE2D8DEE6);

        final float halo = 2f * dp;
        float sideGap = 24f * dp;
        float topSafe = (v.tiltDeg > 5f ? q.height * 0.14f : 12f * dp) + size;
        float bottomSafe = q.height - 10f * dp;
        float padX = 8f * dp;
        float padY = 4f * dp;
        int left = q.interactive ? 14 : 5;
        project(RouteGeometry.mercatorX(q.carLon), RouteGeometry.mercatorY(q.carLat));
        float carX = q.hasCar ? point[0] : -9999f;
        float carY = q.hasCar ? point[1] : -9999f;
        for (int i = 0; i < names.size() && left > 0; i++) {
            MapNearby.RoadName name = names.get(i);
            project(name.worldX, name.worldY);
            float x = point[0];
            float y = point[1];
            if (x < sideGap || x > q.width - sideGap || y < topSafe || y > bottomSafe) continue;
            if (Math.hypot(x - carX, y - carY) < 26f * dp) continue;
            final String text = name.shortText;
            MapSprite sprite = nameSprites.get(text);
            if (sprite == null) {
                float half = nameText.measureText(text) * 0.5f;
                sprite = nameSprites.put(text, MapSprite.render(
                        -half - halo, -size * 1.1f - halo, half + halo, size * 0.32f + halo, c -> {
                            c.drawText(text, 0f, 0f, nameHalo);
                            c.drawText(text, 0f, 0f, nameText);
                        }));
                if (sprite == null) return;
            }
            float half = sprite.image.getWidth() * 0.5f - halo + padX;
            if (!isFree(x - half, y - size - padY, x + half, y + padY)) continue;
            take(x - half, y - size - padY, x + half, y + padY);
            add(name.worldX, name.worldY, sprite, null, null);
            left--;
        }
    }

    // Camera -----------------------------------------------------------------------------------------------------

    private static final class Candidate {
        TrafficAlertStore.TrafficItem camera;
        double worldX;
        double worldY;
        float x;
        float y;
        int richness;
        double distM;
    }

    private void placeCameras() {
        List<TrafficAlertStore.TrafficItem> all = MapNearby.cameras();
        if (all.isEmpty()) return;
        float topSafe = v.tiltDeg > 5f ? q.height * 0.14f : 10f * dp;
        double fromLat = q.hasCar ? q.carLat : MapProjection.latOf(v.centerY);
        double fromLon = q.hasCar ? q.carLon : MapProjection.lonOf(v.centerX);
        List<Candidate> visible = new ArrayList<>();
        for (TrafficAlertStore.TrafficItem camera : all) {
            Candidate c = new Candidate();
            c.camera = camera;
            c.worldX = RouteGeometry.mercatorX(camera.lon);
            c.worldY = RouteGeometry.mercatorY(camera.lat);
            project(c.worldX, c.worldY);
            c.x = point[0];
            c.y = point[1];
            if (c.x < 12f * dp || c.x > q.width - 12f * dp || c.y < topSafe || c.y > q.height - 10f * dp) continue;
            c.richness = TrafficAlertStore.scoreCameraRichness(camera);
            c.distM = RouteResolver.distanceMeters(fromLat, fromLon, camera.lat, camera.lon);
            visible.add(c);
        }
        final boolean city = v.zoom >= 13.5f;
        boolean region = v.zoom >= 12.0f && !city;
        Collections.sort(visible, new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                if (city && Math.abs(a.distM - b.distM) > 65.0) return Double.compare(a.distM, b.distM);
                if (a.richness != b.richness) return b.richness - a.richness;
                return Double.compare(a.distM, b.distM);
            }
        });

        boolean wide = v.zoom >= 10.0f;
        int calloutsLeft = q.moving ? 0
                : (!q.interactive ? (city ? 4 : 3) : (city ? 24 : (region ? 12 : (wide ? 8 : 6))));
        float calloutGap = (!q.interactive ? 52f : (city ? 36f : (region ? 48f : (wide ? 60f : 76f)))) * dp;
        float dotGap = (city ? 7f : 12f) * dp;
        int left = q.interactive ? 48 : 20;
        float dotR = (q.interactive ? 4.8f : 3.8f) * dp;
        float edge = 1.6f * dp;
        List<Candidate> withCallout = new ArrayList<>();
        List<Candidate> drawn = new ArrayList<>();
        for (int i = 0; i < visible.size() && left > 0; i++) {
            Candidate c = visible.get(i);
            boolean limited = c.camera.speedLimitKmh >= 20 && c.camera.speedLimitKmh <= 160;
            if (calloutsLeft > 0 && !isNear(c, withCallout, calloutGap) && placeCallout(c, limited, dotR, topSafe)) {
                withCallout.add(c);
                drawn.add(c);
                calloutsLeft--;
                left--;
                continue;
            }
            if (isNear(c, drawn, dotGap)) continue;
            float r = limited && q.interactive && (city || region) ? 7.6f * dp : dotR;
            if (!isFree(c.x - r - edge, c.y - r - edge, c.x + r + edge, c.y + r + edge)) {
                if (r == dotR || !isFree(c.x - dotR - edge, c.y - dotR - edge, c.x + dotR + edge, c.y + dotR + edge)) {
                    continue;
                }
                r = dotR;
            }
            take(c.x - r - edge, c.y - r - edge, c.x + r + edge, c.y + r + edge);
            float touch = Math.max(r, 14f * dp);
            add(c.worldX, c.worldY, cameraDot(c.camera.speedLimitKmh, limited, r, dotR),
                    new RectF(-touch, -touch, touch, touch), c.camera);
            drawn.add(c);
            left--;
        }
    }

    private static boolean isNear(Candidate c, List<Candidate> others, float gap) {
        for (int i = 0; i < others.size(); i++) {
            float dx = c.x - others.get(i).x;
            float dy = c.y - others.get(i).y;
            if (dx * dx + dy * dy < gap * gap) return true;
        }
        return false;
    }

    private MapSprite cameraDot(final int limitKmh, final boolean limited, final float r, float dotR) {
        final boolean numbered = limited && r > dotR;
        String key = numbered ? "cam" + limitKmh : (limited ? "dotL" : "dot");
        MapSprite sprite = tagSprites.get(key);
        if (sprite != null) return sprite;
        float reach = r + 4f * dp;
        return tagSprites.put(key, MapSprite.render(-reach, -reach, reach, reach, c -> {
            if (!numbered) {
                paintCameraDot(c, r, limited);
                return;
            }
            fill.setColor(0x42000000);
            c.drawCircle(0f, 1.1f * dp, r + 1.6f * dp, fill);
            fill.setColor(0xFFDC2626);
            c.drawCircle(0f, 0f, r, fill);
            rim.setColor(0xFFFFFFFF);
            rim.setStrokeWidth(1.6f * dp);
            c.drawCircle(0f, 0f, r, rim);
            nameText.setTextSize(8.6f * dp);
            nameText.setColor(0xFFFFFFFF);
            nameText.getFontMetrics(fontMetrics);
            c.drawText(String.valueOf(limitKmh), 0f, -(fontMetrics.ascent + fontMetrics.descent) * 0.5f, nameText);
        }));
    }

    private void paintCameraDot(Canvas c, float r, boolean limited) {
        fill.setColor(0x42000000);
        c.drawCircle(0f, 1.0f * dp, r + 1.3f * dp, fill);
        fill.setColor(limited ? 0xFFDC2626 : 0xFFD97706);
        c.drawCircle(0f, 0f, r, fill);
        rim.setColor(0xFFFFFFFF);
        rim.setStrokeWidth(Math.max(1.4f, 1.5f * dp));
        c.drawCircle(0f, 0f, r, rim);
    }

    /** Thẻ đỏ có tên camera. @return false nếu không còn chỗ trống quanh camera này */
    private boolean placeCallout(Candidate c, final boolean limited, final float dotR, float topSafe) {
        final String label = TrafficAlertStore.formatCameraCalloutLabel(c.camera);
        final float textSize = (q.interactive ? 10.4f : 9.0f) * dp;
        final float iconSize = (q.interactive ? 12.5f : 10.0f) * dp;
        final float padLeft = (q.interactive ? 7f : 5.5f) * dp;
        final float iconGap = (q.interactive ? 4.5f : 3.5f) * dp;
        float padRight = (q.interactive ? 8.5f : 6.5f) * dp;
        tagText.setTextSize(textSize);
        float boxW = padLeft + iconSize + iconGap + tagText.measureText(label) + padRight;
        float boxH = (q.interactive ? 22f : 18f) * dp;
        if (!findCalloutSpot(c.x, c.y, boxW, boxH, topSafe)) return false;

        final RectF box = new RectF(Math.round(scratchRect.left - c.x), Math.round(scratchRect.top - c.y),
                Math.round(scratchRect.left - c.x) + boxW, Math.round(scratchRect.top - c.y) + boxH);
        final float edge = 1.6f * dp;
        take(c.x + box.left - edge, c.y + box.top - edge, c.x + box.right + edge, c.y + box.bottom + edge);
        take(c.x - dotR - edge, c.y - dotR - edge, c.x + dotR + edge, c.y + dotR + edge);
        String key = "c" + limited + (int) box.left + "," + (int) box.top + label;
        MapSprite sprite = tagSprites.get(key);
        if (sprite == null) {
            float reach = dotR + 4f * dp;
            sprite = tagSprites.put(key, MapSprite.render(
                    Math.min(box.left - edge, -reach), Math.min(box.top - edge, -reach),
                    Math.max(box.right + edge, reach), Math.max(box.bottom + edge + 1.5f * dp, reach), canvas -> {
                        float corner = 6f * dp;
                        fill.setColor(0x42000000);
                        scratchRect.set(box.left, box.top + 1.5f * dp, box.right, box.bottom + 1.5f * dp);
                        canvas.drawRoundRect(scratchRect, corner, corner, fill);
                        calloutPointer(box, corner);
                        rim.setColor(0xFFFFFFFF);
                        rim.setStrokeWidth(edge * 2f);
                        canvas.drawPath(smallPath, rim);
                        canvas.drawRoundRect(box, corner, corner, rim);
                        fill.setColor(limited ? 0xFFDC2626 : 0xFF1E293B);
                        canvas.drawPath(smallPath, fill);
                        canvas.drawRoundRect(box, corner, corner, fill);
                        paintCameraDot(canvas, dotR, limited);
                        CarPlayIcons.drawSpeedCameraGlyph(canvas, box.left + padLeft + iconSize * 0.5f, box.centerY(),
                                iconSize, 0xFFFFFFFF, limited ? 0xFF991B1B : 0xFFD97706, fill, scratchRect);
                        tagText.setTextSize(textSize);
                        tagText.setColor(0xFFFFFFFF);
                        tagText.getFontMetrics(fontMetrics);
                        canvas.drawText(label, box.left + padLeft + iconSize + iconGap,
                                box.centerY() - (fontMetrics.ascent + fontMetrics.descent) * 0.5f, tagText);
                    }));
        }
        add(c.worldX, c.worldY, sprite, new RectF(
                Math.min(box.left, -14f * dp), Math.min(box.top, -14f * dp),
                Math.max(box.right, 14f * dp), Math.max(box.bottom, 14f * dp)), c.camera);
        return true;
    }

    /** Tìm chỗ trống quanh điểm gắn cho một thẻ, ghi góc trái trên vào {@link #scratchRect}. */
    private boolean findCalloutSpot(float x, float y, float boxW, float boxH, float topSafe) {
        float minX = q.coveredLeft() + 6f * dp;
        float maxX = q.width - 6f * dp;
        float minY = Math.max(8f * dp, topSafe);
        float maxY = q.height - 8f * dp;
        float keepOff = 0f;
        float carX = 0f;
        float carY = 0f;
        if (q.hasCar || q.route != null) {
            project(RouteGeometry.mercatorX(q.carLon), RouteGeometry.mercatorY(q.carLat));
            carX = point[0];
            carY = point[1];
            keepOff = 18f * dp;
        }
        float gap = 2f * dp;
        for (int k = 0; k < 6; k++) {
            float wantedX = k % 3 == 0 ? x + 8f * dp : (k % 3 == 1 ? x - boxW - 8f * dp : x - boxW * 0.5f);
            float by = k < 3 ? y - boxH - 10f * dp : y + 10f * dp;
            float bx = Math.max(minX, Math.min(maxX - boxW, wantedX));
            if (bx < minX || by < minY || by + boxH > maxY) continue;
            if (Math.abs(x - (bx + boxW * 0.5f)) > boxW * 0.85f + 18f * dp) continue;
            if (keepOff > 0f && bx < carX + keepOff && bx + boxW > carX - keepOff
                    && by < carY + keepOff && by + boxH > carY - keepOff) {
                continue;
            }
            if (isFree(bx - gap, by - gap, bx + boxW + gap, by + boxH + gap)) {
                scratchRect.set(bx, by, bx + boxW, by + boxH);
                return true;
            }
        }
        return false;
    }

    /** Mũi nhọn nối thẻ với điểm gắn (gốc tọa độ), ghi vào {@link #smallPath}. */
    private void calloutPointer(RectF box, float corner) {
        float margin = corner + 4.5f * dp;
        float baseX = Math.max(box.left + margin, Math.min(box.right - margin, 0f));
        float half = Math.min(5f * dp, Math.max(3f * dp, (box.width() - margin * 2f) * 0.25f + 3f * dp));
        float attachY = box.centerY() <= 0f ? box.bottom - 1.5f * dp : box.top + 1.5f * dp;
        smallPath.reset();
        smallPath.moveTo(0f, 0f);
        smallPath.lineTo(baseX - half, attachY);
        smallPath.lineTo(baseX + half, attachY);
        smallPath.close();
    }

    // Thẻ so sánh lộ trình ---------------------------------------------------------------------------------------

    /** Vài điểm trên một lộ trình có thể gắn thẻ, kèm khoảng cách tới lộ trình khác gần nhất. */
    private static final class TagAnchors {
        final int[] polyIdx;
        final double[] apartM;

        TagAnchors(List<RouteResolver.RouteData> routes, int routeIdx, boolean preview) {
            RouteResolver.RouteData route = routes.get(routeIdx);
            int n = route.geometry().size;
            int lo = Math.max(1, (int) (n * (preview ? 0.18f : 0.04f)));
            int hi = Math.min(n - 2, (int) (n * (preview ? 0.84f : 0.92f)));
            if (hi < lo) {
                lo = 0;
                hi = n - 1;
            }
            int step = Math.max(1, (hi - lo) / 18);
            int count = (hi - lo) / step + 1;
            polyIdx = new int[count];
            apartM = new double[count];
            for (int k = 0; k < count; k++) {
                int i = lo + k * step;
                polyIdx[k] = i;
                apartM[k] = Double.MAX_VALUE;
                for (int o = 0; o < routes.size(); o++) {
                    if (o == routeIdx || routes.get(o).polyLats == null) continue;
                    apartM[k] = Math.min(apartM[k], routes.get(o).geometry()
                            .roughDistanceMetersTo(route.polyLats[i], route.polyLons[i], 250));
                }
            }
        }
    }

    private TagAnchors[] tagAnchors = new TagAnchors[0];
    private List<RouteResolver.RouteData> tagAnchorsOf;
    private boolean tagAnchorsForPreview;

    /** So từng lộ trình với nhau rất tốn thời gian mà kết quả không đổi, nên chỉ làm một lần cho mỗi bộ lộ trình. */
    private TagAnchors anchorsFor(int routeIdx) {
        if (!q.routes.equals(tagAnchorsOf) || tagAnchorsForPreview != q.preview) {
            tagAnchors = new TagAnchors[q.routes.size()];
            tagAnchorsOf = q.routes;
            tagAnchorsForPreview = q.preview;
        }
        if (tagAnchors[routeIdx] == null) tagAnchors[routeIdx] = new TagAnchors(q.routes, routeIdx, q.preview);
        return tagAnchors[routeIdx];
    }

    /** Điểm gắn thẻ: đang thấy trên màn hình và cách xa các lộ trình khác nhất. -1 nếu không có. */
    private int bestAnchor(int routeIdx, float preferredFraction, float leftLimit) {
        RouteGeometry geometry = q.routes.get(routeIdx).geometry();
        int best = Math.max(0, Math.min(geometry.size - 1, Math.round((geometry.size - 1) * preferredFraction)));
        if (q.routes.size() <= 1) return best;
        TagAnchors anchors = anchorsFor(routeIdx);
        double bestScore = -1.0;
        for (int k = 0; k < anchors.polyIdx.length; k++) {
            int i = anchors.polyIdx[k];
            project(geometry.x[i], geometry.y[i]);
            boolean onScreen = point[0] >= leftLimit + 16f * dp && point[0] <= q.width - 16f * dp
                    && point[1] >= 24f * dp && point[1] <= q.height - 36f * dp;
            if (!q.preview && !onScreen) continue;
            double score = anchors.apartM[k] + (onScreen ? 50000.0 : 0.0);
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return !q.preview && bestScore < 0.0 ? -1 : best;
    }

    private static final float[] TAG_FRACTIONS = {0.50f, 0.38f, 0.64f, 0.28f};

    private void placeRouteTags() {
        float covered = q.coveredLeft();
        float leftLimit = covered > 0f ? covered : 8f * dp;
        boolean compact = !q.preview || q.width < 420f * dp;
        for (int i = 0; i < q.routes.size(); i++) {
            boolean selected = i == q.selected;
            RouteResolver.RouteData route = q.routes.get(i);
            if ((!q.preview && selected) || route.geometry().size < 2) continue;
            int anchor = bestAnchor(i, TAG_FRACTIONS[i % TAG_FRACTIONS.length], leftLimit);
            if (anchor < 0) continue;
            double wx = route.geometry().x[anchor];
            double wy = route.geometry().y[anchor];
            project(wx, wy);
            float x = point[0];
            float y = point[1];
            if (!q.preview && (x < -24f || x > q.width + 24f || y < 24f || y > q.height - 24f)) continue;
            placeRouteTag(route, i, selected, compact, leftLimit, wx, wy, x, y);
        }
    }

    private void placeRouteTag(RouteResolver.RouteData route, int index, final boolean selected, final boolean compact,
                               float leftLimit, double wx, double wy, float x, float y) {
        final String eta = RouteResolver.formatEta(route.totalDurationSec);
        String distance = RouteResolver.formatDistance(route.totalDistanceMeters);
        String tag = route.strategyTag != null ? route.strategyTag : "";
        String detail = !tag.isEmpty() && (!compact || tag.length() <= 14) ? distance + " • " + tag : distance;
        final boolean leaf = selected || "Tiết kiệm".equals(tag) || "Tối ưu nhất".equals(tag);
        final float etaSize = (compact ? 10.8f : 11.6f) * dp;
        final float detailSize = (compact ? 8.8f : 9.3f) * dp;
        final float padX = (compact ? 8f : 10f) * dp;
        tagText.setTextSize(etaSize);
        final float etaWidth = tagText.measureText(eta);
        tagText.setTextSize(detailSize);
        float boxW = Math.min((compact ? 142f : 176f) * dp,
                Math.max(etaWidth + (leaf ? 13f * dp : 0f), tagText.measureText(detail)) + padX * 2f);
        float boxH = (compact ? 31f : 35f) * dp;
        final String line2 = clip(detail, tagText, boxW - padX * 2f);

        float bx = Math.max(leftLimit + 4f * dp, Math.min(q.width - boxW - 8f * dp, x - boxW * 0.5f));
        float by = Math.max(12f * dp, Math.min(q.height - boxH - 18f * dp, y - boxH - 10f * dp));
        for (int attempt = 0; attempt < 3 && !isFree(bx, by, bx + boxW, by + boxH); attempt++) {
            float shift = attempt == 0 ? boxH + 16f * dp : -(boxH + 12f * dp);
            by = Math.max(10f * dp, Math.min(q.height - boxH - 12f * dp, by + shift));
        }
        take(bx, by, bx + boxW, by + boxH);

        final RectF box = new RectF(Math.round(bx - x), Math.round(by - y),
                Math.round(bx - x) + boxW, Math.round(by - y) + boxH);
        final float edge = (selected ? 1.8f : 1.2f) * dp;
        String key = "r" + selected + compact + leaf + (int) box.left + "," + (int) box.top + eta + line2;
        MapSprite sprite = tagSprites.get(key);
        if (sprite == null) {
            final boolean dark = q.dark;
            sprite = tagSprites.put(key, MapSprite.render(box.left - edge, box.top - 7f * dp, box.right + edge,
                    box.bottom + 7f * dp, c -> paintRouteTag(c, box, edge, selected, dark, compact, leaf,
                            eta, etaSize, etaWidth, line2, detailSize, padX)));
        }
        add(wx, wy, sprite, box, index);
    }

    private void paintRouteTag(Canvas c, RectF box, float edge, boolean selected, boolean dark, boolean compact,
                               boolean leaf, String eta, float etaSize, float etaWidth, String line2, float detailSize,
                               float padX) {
        fill.setColor(selected ? 0xFF1D4ED8 : (dark ? 0xF01E293B : 0xFAFFFFFF));
        rim.setColor(selected ? 0xE693C5FD : (dark ? 0xCC60A5FA : 0xCC64748B));
        rim.setStrokeWidth(edge);
        float corner = 9f * dp;
        c.drawRoundRect(box, corner, corner, fill);
        c.drawRoundRect(box, corner, corner, rim);

        boolean below = box.centerY() > 0f;
        float baseY = below ? box.top + 1f : box.bottom - 1f;
        smallPath.reset();
        smallPath.moveTo(Math.max(box.left + 8f * dp, Math.min(box.right - 8f * dp, 0f)),
                below ? box.top - 6f * dp : box.bottom + 6f * dp);
        smallPath.lineTo(Math.max(box.left + 6f * dp, Math.min(box.right - 14f * dp, -5f * dp)), baseY);
        smallPath.lineTo(Math.max(box.left + 14f * dp, Math.min(box.right - 6f * dp, 5f * dp)), baseY);
        smallPath.close();
        c.drawPath(smallPath, fill);

        float textX = box.left + padX;
        float etaY = box.top + (compact ? 13.5f : 15f) * dp;
        tagText.setTextSize(etaSize);
        tagText.setColor(selected ? 0xFFFFFFFF : (dark ? 0xFFF8FAFC : 0xFF0F172A));
        c.drawText(eta, textX, etaY, tagText);
        if (leaf) {
            float x = textX + etaWidth + 6f * dp;
            float y = etaY - 4f * dp;
            float r = 4.2f * dp;
            smallPath.reset();
            smallPath.moveTo(x - r, y + r * 0.55f);
            smallPath.quadTo(x - r * 0.4f, y - r, x + r, y - r * 0.7f);
            smallPath.quadTo(x + r * 0.6f, y + r, x - r, y + r * 0.55f);
            smallPath.close();
            fill.setColor(selected ? 0xFF86EFAC : 0xFF16A34A);
            c.drawPath(smallPath, fill);
        }
        tagText.setTextSize(detailSize);
        tagText.setColor(selected ? 0xFFDBEAFE : (dark ? 0xFFCBD5E1 : 0xFF475569));
        c.drawText(line2, textX, box.top + (compact ? 25.5f : 28.5f) * dp, tagText);
    }

    private static String clip(String text, Paint paint, float maxWidth) {
        if (paint.measureText(text) <= maxWidth) return text;
        int n = paint.breakText(text, true, Math.max(8f, maxWidth - paint.measureText("…")), null);
        return n <= 0 ? "" : text.substring(0, n).trim() + "…";
    }

    // Thẻ chỗ rẽ sắp tới -----------------------------------------------------------------------------------------

    private void placeTurnTags() {
        final float textSize = 10.6f * dp;
        final float boxH = 22f * dp;
        int left = 4;
        List<RouteResolver.RouteStep> steps = q.route.steps;
        for (int i = Math.max(0, q.step); steps != null && i < steps.size() && left > 0; i++) {
            RouteResolver.RouteStep step = steps.get(i);
            if ("depart".equalsIgnoreCase(step.maneuverType) || goesStraight(step)) continue;
            double wx = RouteGeometry.mercatorX(step.lon);
            double wy = RouteGeometry.mercatorY(step.lat);
            project(wx, wy);
            float x = point[0];
            float y = point[1];
            if (x < 40f * dp || x > q.width - 40f * dp || y < 72f * dp || y > q.height - 64f * dp) continue;

            String street = step.streetName != null ? step.streetName.trim() : "";
            String title = !street.isEmpty() ? street : step.instructionVi;
            if (title == null || title.isEmpty()) continue;
            if (title.length() > 24) title = title.substring(0, 21) + "...";
            String arrow = "arrive".equalsIgnoreCase(step.maneuverType) ? ""
                    : RouteResolver.maneuverArrow(step.maneuverType, step.modifier);
            final String label = arrow.isEmpty() ? title : arrow + "  " + title;
            tagText.setTextSize(textSize);
            float boxW = tagText.measureText(label) + 18f * dp;
            float bx = Math.max(12f * dp, Math.min(q.width - boxW - 12f * dp, x + 10f * dp));
            float by = Math.max(66f * dp, y - boxH - 10f * dp);
            if (!isFree(bx, by, bx + boxW, by + boxH)) continue;
            take(bx, by, bx + boxW, by + boxH);

            final RectF box = new RectF(Math.round(bx - x), Math.round(by - y),
                    Math.round(bx - x) + boxW, Math.round(by - y) + boxH);
            String key = "t" + (int) box.left + "," + (int) box.top + label;
            MapSprite sprite = tagSprites.get(key);
            if (sprite == null) {
                sprite = tagSprites.put(key, MapSprite.render(Math.min(box.left - dp, 0f), box.top - dp,
                        box.right + dp, Math.max(box.bottom + dp, 0f), c -> {
                            fill.setColor(0xFF1D4ED8);
                            rim.setColor(0xD8FFFFFF);
                            rim.setStrokeWidth(1.2f * dp);
                            c.drawRoundRect(box, 6f * dp, 6f * dp, fill);
                            c.drawRoundRect(box, 6f * dp, 6f * dp, rim);
                            smallPath.reset();
                            smallPath.moveTo(0f, 0f);
                            smallPath.lineTo(Math.max(box.left + 6f * dp, Math.min(box.right - 6f * dp, 4f * dp)),
                                    box.bottom - 1f);
                            smallPath.lineTo(Math.max(box.left + 12f * dp, Math.min(box.right - 2f * dp, 12f * dp)),
                                    box.bottom - 1f);
                            smallPath.close();
                            c.drawPath(smallPath, fill);
                            tagText.setTextSize(textSize);
                            tagText.setColor(0xFFFFFFFF);
                            c.drawText(label, box.left + 9f * dp, box.top + boxH * 0.68f, tagText);
                        }));
            }
            add(wx, wy, sprite, null, null);
            left--;
        }
    }

    private static boolean goesStraight(RouteResolver.RouteStep step) {
        String modifier = step.modifier != null ? step.modifier.trim() : "";
        return "continue".equalsIgnoreCase(step.maneuverType)
                && (modifier.isEmpty() || "straight".equalsIgnoreCase(modifier));
    }
}
