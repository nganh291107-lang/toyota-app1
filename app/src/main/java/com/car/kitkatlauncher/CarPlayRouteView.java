package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.VelocityTracker;
import android.view.View;
import android.widget.OverScroller;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.OkHttpClient;

/**
 * Bản đồ dẫn đường 2D/3D.
 *
 * Đầu xe phải vẽ ảnh nền và đường đi bằng CPU, mỗi lần mất vài chục mili giây. Vì vậy phần đó được luồng "map-render" vẽ
 * sẵn thành một bức nền rộng hơn màn hình ({@link MapScene}). Mỗi khung hình ở đây chỉ kéo bức nền ấy tới đúng góc nhìn
 * hiện tại (chip đồ họa làm), rồi dán xe và các nhãn lên trên; khi sắp hở mép hoặc có gì mới thì mới nhờ vẽ bức khác.
 *
 * Mọi trạng thái trong lớp này chỉ do luồng giao diện đụng tới, nên không có khóa nào.
 */
public class CarPlayRouteView extends View {

    public static final int CAMERA_OVERVIEW = 0;
    public static final int CAMERA_FOLLOW_NORTH = 1;
    public static final int CAMERA_NAV_HEADING = 2;
    public static final int CAMERA_MANUAL = 3;

    private static final float MIN_ZOOM = 4.5f;
    private static final float MAX_ZOOM = 21.0f;
    private static final double HANOI_LAT = 21.0285;
    private static final double HANOI_LON = 105.8542;

    /** Đổi độ phóng quá chừng này thì không kéo giãn bức nền cũ nữa, vì chỉ còn là một mảng mờ. */
    private static final float MAX_STRETCH_ZOOM = 1.6f;

    public interface OnCandidateRouteTapListener {
        void onCandidateRouteTapped(int routeIndex);
    }

    public interface OnMapLongPressListener {
        void onMapLongPress(double lat, double lon);
    }

    /** Cách vẽ dự phòng: mỗi lần nhìn khác đi là vẽ lại cả bức nền, không nhờ chip đồ họa kéo hình. */
    private static volatile boolean plainDrawing;

    static void setPlainDrawing(boolean on) {
        plainDrawing = on;
    }

    public static void setTileClient(OkHttpClient client) {
        MapTiles.setClient(client);
    }

    public static void configureOfflineTileSources(
            Context context, OfflineMapStore store, OfflineVectorTileProvider vectorProvider) {
        MapTiles.setOfflineSources(context, store, vectorProvider);
    }

    public static void setTrafficAlertStore(TrafficAlertStore store) {
        MapNearby.setCameraStore(store);
    }

    /** Máy thiếu RAM: chỉ giữ nửa số ô dùng gần đây nhất. */
    static void halveSharedTileCache() {
        MapTiles.halve();
    }

    public static void clearSharedTileCache() {
        MapTiles.clear();
    }

    // --- Góc nhìn ----------------------------------------------------------------------------------------------

    private final MapProjection shown = new MapProjection();
    private int cameraMode = CAMERA_NAV_HEADING;
    private boolean headingUpEnabled = true;
    private boolean mode3DEnabled = true;
    private boolean interactive;
    private double manualX = RouteGeometry.mercatorX(HANOI_LON);
    private double manualY = RouteGeometry.mercatorY(HANOI_LAT);
    private float manualZoom = 17.0f;
    private float manualRotDeg;
    private float followZoom = -1f;
    private float targetFollowZoom = -1f;
    private boolean zoomEasing;
    private long lastZoomStepMs;

    // --- Xe và lộ trình ----------------------------------------------------------------------------------------

    private boolean hasCarFix;
    private double carLat;
    private double carLon;
    private float carBearingDeg;
    /** Vị trí xe đang vẽ, trôi dần tới vị trí GPS mới nhất. */
    private double shownCarLat;
    private double shownCarLon;
    private float shownCarBearingDeg;
    private boolean hasShownCar;
    private double glideFromLat;
    private double glideFromLon;
    private float glideFromBearingDeg;
    private long glideStartMs;
    private long glideDurationMs;
    private boolean gliding;
    private long lastFixMs;
    private float carSpeedKmh;
    private double distToNextTurnMeters = -1.0;
    private double distSinceLastTurnMeters = -1.0;

    private List<RouteResolver.RouteData> candidateRoutes = Collections.emptyList();
    private int selectedRouteIndex;
    private RouteResolver.RouteData route;
    private int activeStepIndex;
    private int progressPolyIdx;
    private boolean routePreviewMode;
    private boolean leftPickerOverlayVisible = true;
    private MapDisplaySettings displaySettings = new MapDisplaySettings();
    private boolean darkStyle;

    // --- Bức nền -----------------------------------------------------------------------------------------------

    private MapSceneRenderer renderer;
    private HandlerThread renderThread;
    private Handler renderHandler;
    private final Handler main = new Handler(android.os.Looper.getMainLooper());
    private MapScene scene;
    /** Ảnh của bức nền trước, không còn hiện nữa, để vẽ bức kế tiếp vào. */
    private Bitmap spareGround;
    private boolean rendering;
    /** Ô ảnh về giữa lúc đang vẽ thì bức nền sắp xong có thể đã lỡ mất ô đó. */
    private boolean tilesArrivedWhileRendering;
    private final GroundPlanner planner = new GroundPlanner();
    /** Tăng mỗi khi nội dung bản đồ đổi (ô ảnh, lộ trình, kiểu bản đồ), khác với chỉ đổi góc nhìn. */
    private long contentVersion = 1L;
    private boolean lowMemory;
    private String lastError = "";

    private final Runnable redrawTask = this::redraw;
    private final float[] mesh = MapScene.newMesh();
    private final double[] world = new double[2];
    private final double[] world2 = new double[2];
    private final double[] distanceOut = new double[1];
    private final float[] point = new float[2];
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final Paint smoothPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint fogPaint = new Paint();
    private int fogHeight = -1;
    private int fogColor;
    private final Paint edgePaint = new Paint();

    // --- Ngón tay ----------------------------------------------------------------------------------------------

    private OnCandidateRouteTapListener candidateRouteTapListener;
    private OnMapLongPressListener mapLongPressListener;
    private Runnable cameraChangedListener;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector longPressDetector;
    private final OverScroller flingScroller;
    private VelocityTracker velocityTracker;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private float lastTouchX;
    private float lastTouchY;
    private boolean isDragging;
    private boolean isFlinging;
    private boolean didPanOrZoomThisGesture;
    private int lastFlingX;
    private int lastFlingY;
    private long lastTapMs;
    private float lastTapX;
    private float lastTapY;
    private Toast activeCameraToast;

    public CarPlayRouteView(Context context) {
        this(context, null);
    }

    public CarPlayRouteView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public CarPlayRouteView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        flingScroller = new OverScroller(context);
        flingScroller.setFriction(0.032f);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector detector) {
                enterManualCamera();
                didPanOrZoomThisGesture = true;
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                float factor = detector.getScaleFactor();
                if (Float.isNaN(factor) || Float.isInfinite(factor) || factor <= 0f) return false;
                manualZoom = clampZoom((float) (manualZoom + Math.log(factor) / Math.log(2.0)));
                didPanOrZoomThisGesture = true;
                cameraChanged();
                return true;
            }
        });
        longPressDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public void onLongPress(MotionEvent e) {
                if (!interactive || isDragging || didPanOrZoomThisGesture || mapLongPressListener == null) return;
                if (getWidth() <= 0 || getHeight() <= 0) return;
                stopFling();
                shown.toWorld(e.getX(), e.getY(), world, 0);
                mapLongPressListener.onMapLongPress(MapProjection.latOf(world[1]), MapProjection.lonOf(world[0]));
            }
        });
    }

    // --- Lệnh từ màn hình chính --------------------------------------------------------------------------------

    /** Nội dung bản đồ vừa đổi: vẽ lại cả bức nền. Muốn chỉ dán lại hình thì dùng {@link #redraw()}. */
    @Override
    public void invalidate() {
        contentVersion++;
        super.invalidate();
    }

    private void redraw() {
        super.invalidate();
    }

    private void cameraChanged() {
        if (cameraChangedListener != null) cameraChangedListener.run();
        redraw();
    }

    public void setOnMapLongPressListener(OnMapLongPressListener listener) {
        mapLongPressListener = listener;
    }

    public void setCameraChangedListener(Runnable listener) {
        cameraChangedListener = listener;
    }

    public void setOnCandidateRouteTapListener(OnCandidateRouteTapListener listener) {
        candidateRouteTapListener = listener;
    }

    public void setInteractive(boolean interactive) {
        this.interactive = interactive;
    }

    public void setDisplaySettings(MapDisplaySettings settings) {
        if (settings == null) return;
        displaySettings = settings;
        darkStyle = settings.isDarkRendering();
        invalidate();
    }

    public void setDarkStyle(boolean dark) {
        if (darkStyle == dark) return;
        darkStyle = dark;
        invalidate();
    }

    public boolean isDarkStyle() {
        return darkStyle;
    }

    public void setLeftPickerOverlayVisible(boolean visible) {
        if (leftPickerOverlayVisible == visible) return;
        leftPickerOverlayVisible = visible;
        invalidate();
    }

    public void setRoutePreviewMode(boolean preview) {
        if (preview) stopFling();
        if (routePreviewMode != preview) {
            routePreviewMode = preview;
            if (preview) cameraMode = CAMERA_OVERVIEW;
            cameraChanged();
            invalidate();
        } else if (preview && cameraMode != CAMERA_OVERVIEW) {
            cameraMode = CAMERA_OVERVIEW;
            redraw();
        }
    }

    public boolean isRoutePreviewMode() {
        return routePreviewMode;
    }

    public void setHeadingUpEnabled(boolean enabled) {
        if (headingUpEnabled == enabled) return;
        headingUpEnabled = enabled;
        if (!enabled) manualRotDeg = 0f;
        if (isFollowCarMode()) cameraMode = followMode();
        cameraChanged();
    }

    public boolean isHeadingUpEnabled() {
        return headingUpEnabled;
    }

    public void setMode3DEnabled(boolean enabled) {
        if (mode3DEnabled == enabled) return;
        mode3DEnabled = enabled;
        cameraChanged();
    }

    public boolean isMode3DEnabled() {
        return mode3DEnabled;
    }

    private int followMode() {
        return headingUpEnabled ? CAMERA_NAV_HEADING : CAMERA_FOLLOW_NORTH;
    }

    public boolean isFollowCarMode() {
        return cameraMode == CAMERA_FOLLOW_NORTH || cameraMode == CAMERA_NAV_HEADING;
    }

    public void setFollowCarMode(boolean follow) {
        stopFling();
        cameraMode = follow ? followMode() : CAMERA_OVERVIEW;
        cameraChanged();
    }

    public void recenterOnCar() {
        setFollowCarMode(true);
    }

    public void zoomIn() {
        zoomBy(1.0f);
    }

    public void zoomOut() {
        zoomBy(-1.0f);
    }

    private void zoomBy(float levels) {
        enterManualCamera();
        manualZoom = clampZoom(manualZoom + levels);
        cameraChanged();
    }

    private static float clampZoom(float zoom) {
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }

    public void setRoute(RouteResolver.RouteData route) {
        this.route = route;
        candidateRoutes = route != null ? Collections.singletonList(route) : Collections.<RouteResolver.RouteData>emptyList();
        selectedRouteIndex = 0;
        forgetProgress();
        activeStepIndex = 0;
        if (route == null && hasCarFix) cameraMode = followMode();
        cameraChanged();
        invalidate();
    }

    public void setRoutes(List<RouteResolver.RouteData> routes, int selectedIndex) {
        candidateRoutes = routes != null ? new ArrayList<>(routes) : Collections.<RouteResolver.RouteData>emptyList();
        selectedRouteIndex = Math.max(0, Math.min(candidateRoutes.size() - 1, selectedIndex));
        route = candidateRoutes.isEmpty() ? null : candidateRoutes.get(selectedRouteIndex);
        forgetProgress();
        activeStepIndex = 0;
        if (route != null) {
            boolean nearRoute = hasCarFix && route.geometry().distanceMetersTo(carLat, carLon) <= 3000.0;
            cameraMode = routePreviewMode || !nearRoute ? CAMERA_OVERVIEW : followMode();
        }
        cameraChanged();
        invalidate();
    }

    /** Danh sách có thêm lựa chọn hoặc thêm tên đường, đường đang chọn vẫn thế: giữ góc nhìn và chỗ đang đi. */
    void refreshRoutes(List<RouteResolver.RouteData> routes, int selectedIndex) {
        candidateRoutes = new ArrayList<>(routes);
        selectedRouteIndex = selectedIndex;
        route = candidateRoutes.get(selectedIndex);
        invalidate();
    }

    public void resetProgressIndex() {
        forgetProgress();
        invalidate();
    }

    private void forgetProgress() {
        progressPolyIdx = 0;
        distSinceLastTurnMeters = -1.0;
    }

    // --- Vị trí xe ---------------------------------------------------------------------------------------------

    public void updateCarPosition(double lat, double lon, float bearingDeg, int stepIdx, boolean gpsValid) {
        updateCarPosition(lat, lon, bearingDeg, stepIdx, gpsValid,
                carSpeedKmh, distToNextTurnMeters, distSinceLastTurnMeters);
    }

    public void updateCarPosition(double lat, double lon, float bearingDeg, int stepIdx, boolean gpsValid,
                                  float speedKmh, double distToNextTurnMeters, double distSinceLastTurnMeters) {
        long now = SystemClock.uptimeMillis();
        float bearing = RouteResolver.normalizeDeg(bearingDeg);
        boolean canGlide = gpsValid && hasShownCar && hasCarFix && !routePreviewMode && isShown();
        if (activeStepIndex != Math.max(0, stepIdx)) {
            activeStepIndex = Math.max(0, stepIdx);
            contentVersion++; // mũi tên rẽ và tên đường kế tiếp đổi theo
        }
        hasCarFix = gpsValid;
        carSpeedKmh = Math.max(0f, speedKmh);
        this.distToNextTurnMeters = distToNextTurnMeters;
        this.distSinceLastTurnMeters = distSinceLastTurnMeters;
        if (canGlide) advanceGlide(now);

        double stepM = RouteResolver.distanceMeters(shownCarLat, shownCarLon, lat, lon);
        float turnDeg = Math.abs(RouteResolver.shortestAngleDeltaDeg(shownCarBearingDeg, bearing));
        long intervalMs = lastFixMs > 0L ? now - lastFixMs : 0L;
        lastFixMs = now;
        carLat = lat;
        carLon = lon;
        carBearingDeg = bearing;
        if (canGlide && stepM < 0.08 && turnDeg < 0.4f) { // xe đứng yên: không có gì để vẽ lại
            gliding = false;
            redraw();
            return;
        }
        glideDurationMs = canGlide ? RouteResolver.computeGlideDurationMs(intervalMs, stepM, carSpeedKmh) : 0L;
        gliding = glideDurationMs > 0L;
        if (gliding) {
            glideFromLat = shownCarLat;
            glideFromLon = shownCarLon;
            glideFromBearingDeg = shownCarBearingDeg;
            glideStartMs = now;
        } else {
            shownCarLat = lat;
            shownCarLon = lon;
            shownCarBearingDeg = bearing;
            hasShownCar = gpsValid;
        }
        redraw();
    }

    private void advanceGlide(long now) {
        if (!gliding) return;
        float t = glideProgress(now);
        shownCarLat = glideFromLat + (carLat - glideFromLat) * t;
        shownCarLon = glideFromLon + (carLon - glideFromLon) * t;
        shownCarBearingDeg = glideBearing(t);
        if (t >= 1f) gliding = false;
    }

    private float glideProgress(long at) {
        return Math.max(0f, Math.min(1f, (at - glideStartMs) / (float) glideDurationMs));
    }

    private float glideBearing(float t) {
        return t >= 1f ? carBearingDeg
                : RouteResolver.lerpAngleDeg(glideFromBearingDeg, carBearingDeg, t * t * (3f - 2f * t));
    }

    // --- Tính góc nhìn -----------------------------------------------------------------------------------------

    /** Phóng to dần khi sắp tới chỗ rẽ và thu lại sau khi rẽ xong. */
    private void easeFollowZoom(long now) {
        boolean navigating = route != null;
        boolean automatic = navigating ? displaySettings.autoZoomNav : displaySettings.autoZoomFree;
        float cruise = interactive ? 16.9f : 15.4f;
        if (!automatic) {
            if (followZoom < 0f) followZoom = navigating || !interactive ? cruise : 16.6f;
            targetFollowZoom = followZoom;
            zoomEasing = false;
            return;
        }
        boolean nearTurn = navigating
                && ((distToNextTurnMeters >= 0.0 && distToNextTurnMeters <= 220.0)
                || (distSinceLastTurnMeters >= 0.0 && distSinceLastTurnMeters <= 50.0));
        float target = nearTurn ? (interactive ? 18.2f : 16.8f) : cruise;
        targetFollowZoom = target;
        float diff = target - followZoom;
        if (followZoom < 0f || Math.abs(diff) <= 0.025f) {
            followZoom = target;
            zoomEasing = false;
        } else {
            long dt = zoomEasing ? Math.max(1L, Math.min(250L, now - lastZoomStepMs)) : 32L;
            float next = followZoom + diff * (1f - (float) Math.exp(-dt / GroundPlanner.ZOOM_EASE_MS));
            followZoom = diff < 0f ? Math.min(followZoom, GroundPlanner.holdZoom(next, scene)) : next;
            zoomEasing = true;
        }
        lastZoomStepMs = now;
    }

    private float zoomToDraw() {
        return zoomEasing ? GroundPlanner.zoomToDraw(followZoom, targetFollowZoom, planner.untilVisible()) : followZoom;
    }

    /** Góc nhìn khi xe ở vị trí này; autoZoom là độ phóng lúc bám theo xe. */
    private void aim(MapProjection out, int w, int h, double lat, double lon, float bearingDeg, float autoZoom) {
        if (cameraMode == CAMERA_MANUAL) {
            out.set(MapProjection.latOf(manualY), MapProjection.lonOf(manualX), clampZoom(manualZoom), manualRotDeg,
                    mode3DEnabled ? (interactive ? 36f : 28f) : 0f, w * 0.5f, h * 0.5f, h);
            return;
        }
        if (cameraMode == CAMERA_OVERVIEW && route != null) {
            aimAtWholeRoute(out, w, h);
            return;
        }
        double centerLat = hasCarFix ? lat : (route != null ? route.originLat : HANOI_LAT);
        double centerLon = hasCarFix ? lon : (route != null ? route.originLon : HANOI_LON);
        boolean headingUp = cameraMode == CAMERA_NAV_HEADING && headingUpEnabled;
        float pivot = 0.5f;
        if (headingUp) pivot = mode3DEnabled ? (interactive ? 0.67f : 0.64f) : (interactive ? 0.64f : 0.60f);
        else if (mode3DEnabled) pivot = interactive ? 0.64f : 0.61f;
        out.set(centerLat, centerLon, clampZoom(autoZoom), headingUp ? bearingDeg : 0f,
                mode3DEnabled ? (interactive ? 38f : 30f) : 0f, w * 0.5f, h * pivot, h);
    }

    private void aimAtWholeRoute(MapProjection out, int w, int h) {
        double minX = Math.min(RouteGeometry.mercatorX(route.originLon), RouteGeometry.mercatorX(route.destLon));
        double maxX = Math.max(RouteGeometry.mercatorX(route.originLon), RouteGeometry.mercatorX(route.destLon));
        double minY = Math.min(RouteGeometry.mercatorY(route.originLat), RouteGeometry.mercatorY(route.destLat));
        double maxY = Math.max(RouteGeometry.mercatorY(route.originLat), RouteGeometry.mercatorY(route.destLat));
        for (RouteResolver.RouteData each : candidateRoutes) {
            RouteGeometry g = each.geometry();
            for (int i = 0; i < g.size; i += Math.max(1, g.size / 180)) {
                minX = Math.min(minX, g.x[i]);
                maxX = Math.max(maxX, g.x[i]);
                minY = Math.min(minY, g.y[i]);
                maxY = Math.max(maxY, g.y[i]);
            }
        }
        if (hasCarFix && route.geometry().roughDistanceMetersTo(carLat, carLon, 200) <= 120_000.0) {
            minX = Math.min(minX, RouteGeometry.mercatorX(carLon));
            maxX = Math.max(maxX, RouteGeometry.mercatorX(carLon));
            minY = Math.min(minY, RouteGeometry.mercatorY(carLat));
            maxY = Math.max(maxY, RouteGeometry.mercatorY(carLat));
        }
        float density = getResources().getDisplayMetrics().density;
        float covered = routePreviewMode && interactive && leftPickerOverlayVisible && w >= 420f * density
                ? Math.min(w * 0.36f, 280f * density) : 0f;
        double fitW = Math.max(180.0, w - covered) * (interactive ? 0.72 : 0.78);
        double fitH = h * (interactive ? 0.72 : 0.78);
        double smallest = 0.0001 / MapProjection.TILE_SIZE;
        double zoomX = Math.log(fitW / (Math.max(smallest, maxX - minX) * MapProjection.TILE_SIZE)) / Math.log(2.0);
        double zoomY = Math.log(fitH / (Math.max(smallest, maxY - minY) * MapProjection.TILE_SIZE)) / Math.log(2.0);
        float zoom = (float) Math.max(MIN_ZOOM, Math.min(16.0, Math.min(zoomX, zoomY)));
        out.set(MapProjection.latOf((minY + maxY) * 0.5), MapProjection.lonOf((minX + maxX) * 0.5), zoom,
                0f, 0f, covered + (w - covered) * 0.5f, h * 0.5f, h);
    }

    // --- Vẽ một khung hình -------------------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) return;
        final long startNs = System.nanoTime();
        final long now = SystemClock.uptimeMillis();
        advanceGlide(now);
        if (isFollowCarMode() || (cameraMode == CAMERA_OVERVIEW && route == null)) easeFollowZoom(now);
        else zoomEasing = false;
        aim(shown, w, h, shownCarLat, shownCarLon, shownCarBearingDeg, followZoom);

        int base = darkStyle ? 0xFF171E2C : MapDisplaySettings.blendDayBaseBackground(displaySettings.dayMapBrightness);
        canvas.drawColor(base);
        final MapScene s = scene;
        if (s != null) {
            if (s.request.width != w || s.request.height != h) {
                drawStretched(canvas, s, w, h);
            } else {
                MapProjection view = mustFreeze(s, w, h) ? s.request.view : shown;
                drawGround(canvas, s, view);
                drawCar(canvas, view);
                if (view.tiltDeg > 5f) drawFog(canvas, w, h);
                for (int i = 0; i < s.markers.size(); i++) {
                    MapScene.Marker m = s.markers.get(i);
                    view.toScreen(m.worldX, m.worldY, point, 0);
                    m.sprite.draw(canvas, point[0], point[1]);
                }
            }
        }
        drawEdge(canvas, w, h);
        requestSceneIfNeeded(w, h, now);
        if (zoomEasing || (gliding && isCarInSight(w, h))) redrawAfter(FramePacer.untilNextFrame());
        PerfProbe.MAP_FRAMES.add((System.nanoTime() - startNs) / 1000L);
    }

    /** Đang xem chỗ khác thì xe chạy cũng không có gì để vẽ. */
    private boolean isCarInSight(int w, int h) {
        if (cameraMode != CAMERA_MANUAL) return true;
        shown.toScreen(RouteGeometry.mercatorX(shownCarLon), RouteGeometry.mercatorY(shownCarLat), point, 0);
        float reach = 50f * getResources().getDisplayMetrics().density;
        return point[0] > -reach && point[0] < w + reach && point[1] > -reach && point[1] < h + reach;
    }

    private void redrawAfter(long delayMs) {
        main.removeCallbacks(redrawTask);
        main.postDelayed(redrawTask, delayMs);
    }

    /** Góc nhìn khác hẳn lúc vẽ bức nền: giữ nguyên hình cũ thêm chút nữa, chờ bức mới, còn hơn hiện một mảng mờ. */
    private boolean mustFreeze(MapScene s, int w, int h) {
        return plainDrawing || Math.abs(s.request.view.zoom - shown.zoom) > MAX_STRETCH_ZOOM
                || s.spareEdge(shown, w, h, world, point) < -0.6f * Math.min(w, h);
    }

    private void drawGround(Canvas canvas, MapScene s, MapProjection view) {
        if (view.looksLike(s.request.view)) {
            canvas.drawBitmap(s.ground, -s.request.marginX, -s.request.marginY, null);
            return;
        }
        s.placeMesh(view, mesh);
        canvas.drawBitmapMesh(s.ground, MapScene.MESH_COLS, MapScene.MESH_ROWS, mesh, 0, null, 0, smoothPaint);
    }

    /** Khung bản đồ vừa đổi kích thước: kéo giãn hình cũ trong lúc chờ hình mới. */
    private void drawStretched(Canvas canvas, MapScene s, int w, int h) {
        srcRect.set(s.request.marginX, s.request.marginY,
                s.request.marginX + s.request.width, s.request.marginY + s.request.height);
        dstRect.set(0f, 0f, w, h);
        canvas.drawBitmap(s.ground, srcRect, dstRect, smoothPaint);
    }

    /** Lớp sương mờ ở chân trời. */
    private void drawFog(Canvas canvas, int w, int h) {
        int day = MapDisplaySettings.blendDayBaseBackground(displaySettings.dayMapBrightness);
        int top = darkStyle ? 0xFF0E1424 : day;
        float fogH = h * 0.16f;
        if (fogHeight != h || fogColor != top) {
            fogHeight = h;
            fogColor = top;
            int below = darkStyle ? 0x00131A2C : (day & 0x00FFFFFF);
            fogPaint.setShader(new LinearGradient(0f, 0f, 0f, fogH,
                    new int[]{top, below | (darkStyle ? 0x80000000 : 0x70000000), below},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0f, 0f, w, fogH, fogPaint);
    }

    /** Viền mảnh quanh khung bản đồ, bằng bốn hình chữ nhật đặc vì chip đồ họa vẽ loại này nhanh nhất. */
    private void drawEdge(Canvas canvas, int w, int h) {
        float t = 1.2f * getResources().getDisplayMetrics().density;
        edgePaint.setColor(darkStyle ? 0x2EFFFFFF : 0x28000000);
        canvas.drawRect(0f, 0f, w, t, edgePaint);
        canvas.drawRect(0f, h - t, w, h, edgePaint);
        canvas.drawRect(0f, t, t, h - t, edgePaint);
        canvas.drawRect(w - t, t, w, h - t, edgePaint);
    }

    // Biểu tượng xe ----------------------------------------------------------------------------------------------

    private MapSprite carSprite;
    private long carSpriteKey = -1L;

    private void drawCar(Canvas canvas, MapProjection view) {
        double lat = hasCarFix ? shownCarLat : (route != null ? route.originLat : HANOI_LAT);
        double lon = hasCarFix ? shownCarLon : (route != null ? route.originLon : HANOI_LON);
        double wx = RouteGeometry.mercatorX(lon);
        double wy = RouteGeometry.mercatorY(lat);
        int angle = Math.round(RouteResolver.normalizeDeg(shownCarBearingDeg - view.rotDeg) / 3f) % 120;
        boolean halo = displaySettings.showGpsHalo;
        long key = angle | (hasCarFix ? 1L << 8 : 0L) | (halo ? 1L << 9 : 0L) | (interactive ? 1L << 10 : 0L)
                | ((long) Math.round(view.tiltDeg) << 11) | ((long) getHeight() << 20);
        if (key != carSpriteKey) {
            carSprite = paintCar(view, angle * 3f, halo);
            carSpriteKey = key;
        }
        if (carSprite == null) return;
        view.toScreen(wx, wy, point, 0);
        float scale = view.scaleAt(wx, wy);
        if (Math.abs(scale - 1f) < 0.03f) {
            carSprite.draw(canvas, point[0], point[1]);
            return;
        }
        dstRect.set(point[0] + carSprite.left * scale, point[1] + carSprite.top * scale,
                point[0] + (carSprite.left + carSprite.image.getWidth()) * scale,
                point[1] + (carSprite.top + carSprite.image.getHeight()) * scale);
        canvas.drawBitmap(carSprite.image, null, dstRect, smoothPaint);
    }

    /** Vẽ sẵn biểu tượng xe nằm trên mặt bản đồ nghiêng. */
    private MapSprite paintCar(MapProjection view, final float angleDeg, final boolean halo) {
        final float density = getResources().getDisplayMetrics().density;
        final float reach = (interactive ? 46f : 34f) * density;
        final Matrix tilt = new Matrix();
        float[] values = new float[9];
        view.fillTiltMatrix(-view.pivotX, -view.pivotY, values);
        tilt.setValues(values);
        final boolean live = hasCarFix;
        return MapSprite.render(-reach, -reach, reach, reach, canvas -> {
            canvas.concat(tilt);
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
            Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (!interactive || !halo) {
                float r = (interactive ? 14f : 10f) * density * 3.1f;
                Paint cone = new Paint(Paint.ANTI_ALIAS_FLAG);
                cone.setShader(new RadialGradient(0f, 0f, r, live ? 0x581A73E8 : 0x50F59E0B,
                        live ? 0x001A73E8 : 0x00F59E0B, Shader.TileMode.CLAMP));
                canvas.save();
                canvas.rotate(angleDeg);
                canvas.drawArc(new RectF(-r, -r, r, r), -118f, 56f, true, cone);
                canvas.restore();
            }
            GoogleMapIcons.drawGoogleNavPuck(canvas, 0f, 0f, angleDeg, interactive ? density : density * 0.72f,
                    live, interactive && halo, new Paint(Paint.ANTI_ALIAS_FLAG), fill, rim, shadow, new Path());
        });
    }

    // --- Nhờ luồng "map-render" vẽ bức nền -----------------------------------------------------------------------

    private void requestSceneIfNeeded(int w, int h, long now) {
        if (rendering || renderHandler == null) return;
        boolean touching = isDragging || isFlinging || scaleDetector.isInProgress();
        long due = planner.due(scene, shown, w, h, contentVersion, gliding || zoomEasing || touching,
                cameraMode == CAMERA_MANUAL || cameraMode == CAMERA_OVERVIEW, hasPassedMoreRoad(), plainDrawing, now);
        if (due == GroundPlanner.NEVER) return;
        if (now < due) {
            redrawAfter(due - now); // đang có chuyển động thì nhịp kế tiếp tới trước, hẹn này bị thay
            return;
        }
        PerfProbe.MAP_REASONS.add(planner.reason);
        startRendering(w, h, now);
    }

    /** Xe đã sang đoạn khác của lộ trình và đi được một quãng dễ thấy, mà phần đường đã qua chưa được tô nhạt. */
    private boolean hasPassedMoreRoad() {
        if (scene == null || route == null || !hasCarFix || scene.request.route != route) return false;
        RouteGeometry g = route.geometry();
        int painted = scene.progressIndex;
        if (g.size < 2 || painted >= g.size - 2) return false;
        double pxPerUnit = shown.worldSize;
        double fromCar = Math.hypot(RouteGeometry.mercatorX(shownCarLon) - g.x[painted + 1],
                RouteGeometry.mercatorY(shownCarLat) - g.y[painted + 1]) * pxPerUnit;
        if (fromCar < 16.0 * getResources().getDisplayMetrics().density || !isCarInSight(getWidth(), getHeight())) return false;
        int at = g.nearestSegment(shownCarLat, shownCarLon, painted, painted + 24, distanceOut);
        return at > painted && distanceOut[0] <= 80.0;
    }

    private void startRendering(int w, int h, long now) {
        final MapScene.Request q = new MapScene.Request();
        q.width = w;
        q.height = h;
        if (!plainDrawing && !lowMemory) {
            q.marginX = GroundPlanner.marginX(w);
            q.marginY = GroundPlanner.marginY(h);
        }
        q.density = getResources().getDisplayMetrics().density;
        q.interactive = interactive;
        q.dark = darkStyle;
        q.preview = routePreviewMode;
        q.pickerVisible = leftPickerOverlayVisible;
        q.moving = isDragging || isFlinging || scaleDetector.isInProgress();
        q.settings = displaySettings;
        q.route = route;
        q.routes = candidateRoutes;
        q.selected = selectedRouteIndex;
        q.step = activeStepIndex;
        q.progressIndex = progressPolyIdx;
        q.contentVersion = contentVersion;
        q.hasCar = hasCarFix;
        q.carLat = hasCarFix ? shownCarLat : (route != null ? route.originLat : HANOI_LAT);
        q.carLon = hasCarFix ? shownCarLon : (route != null ? route.originLon : HANOI_LON);
        if (gliding && !plainDrawing && cameraMode != CAMERA_MANUAL) {
            // Vẽ cho góc nhìn lúc bức nền này hiện ra, không phải lúc này.
            float t = glideProgress(now + planner.untilVisible());
            aim(q.view, w, h, glideFromLat + (carLat - glideFromLat) * t,
                    glideFromLon + (carLon - glideFromLon) * t, glideBearing(t), zoomToDraw());
        } else if (zoomEasing && !plainDrawing && cameraMode != CAMERA_MANUAL) {
            aim(q.view, w, h, shownCarLat, shownCarLon, shownCarBearingDeg, zoomToDraw());
        } else {
            q.view.copyFrom(shown);
        }

        Bitmap reuse = spareGround;
        spareGround = null;
        if (reuse != null && (reuse.getWidth() != q.groundWidth() || reuse.getHeight() != q.groundHeight())) reuse = null;
        final Bitmap target = reuse;
        final MapSceneRenderer painter = renderer;
        rendering = true;
        tilesArrivedWhileRendering = false;
        planner.started(now);
        renderHandler.post(() -> {
            long startMs = SystemClock.uptimeMillis();
            MapScene done = null;
            Throwable problem = null;
            try {
                Bitmap ground = target != null ? target
                        : Bitmap.createBitmap(q.groundWidth(), q.groundHeight(), Bitmap.Config.RGB_565);
                done = painter.render(q, ground);
            } catch (OutOfMemoryError | RuntimeException e) {
                problem = e;
            }
            final MapScene finished = done;
            final Throwable failure = problem;
            final long costMs = SystemClock.uptimeMillis() - startMs;
            main.post(() -> onRendered(finished, failure, costMs));
        });
    }

    private void onRendered(MapScene done, Throwable failure, long costMs) {
        if (renderHandler == null) return; // khung bản đồ đã bị gỡ khỏi màn hình
        rendering = false;
        planner.finished(done, costMs, SystemClock.uptimeMillis());
        PerfProbe.MAP_GROUNDS.add(costMs * 1000L);
        if (failure != null) {
            if (failure instanceof OutOfMemoryError) {
                lowMemory = true;
                MapTiles.halve();
            }
            String error = failure + " " + UiStallMonitor.describe(failure.getStackTrace());
            if (!error.equals(lastError)) NetTrace.add("Vẽ bản đồ lỗi: " + error);
            lastError = error;
        }
        if (done != null) {
            if (scene != null) spareGround = scene.ground;
            scene = done;
            if (tilesArrivedWhileRendering && done.missingInView) contentVersion++;
            if (done.request.route == route) progressPolyIdx = done.progressIndex;
        }
        redraw();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (renderThread != null) return;
        renderer = new MapSceneRenderer();
        renderThread = new HandlerThread("map-render", android.os.Process.THREAD_PRIORITY_DEFAULT + 1);
        renderThread.start();
        renderHandler = new Handler(renderThread.getLooper());
        MapTiles.setChangeListener(this::onTilesArrived);
        redraw();
    }

    /** Có thêm ô ảnh. Ô nằm ngoài màn hình thì để dành, lần vẽ nền sau tự dùng tới. */
    private void onTilesArrived() {
        tilesArrivedWhileRendering = rendering;
        if (scene == null || scene.missingInView) invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        MapTiles.setChangeListener(null);
        main.removeCallbacks(redrawTask);
        if (renderThread != null) renderThread.quit();
        renderThread = null;
        renderHandler = null;
        rendering = false;
        scene = null;
        spareGround = null;
        carSprite = null;
        carSpriteKey = -1L;
        super.onDetachedFromWindow();
    }

    // --- Kéo, chụm, bấm ----------------------------------------------------------------------------------------

    /** Chuyển sang xem tự do, bắt đầu từ đúng chỗ đang nhìn. */
    private void enterManualCamera() {
        if (cameraMode == CAMERA_MANUAL || getWidth() <= 0) return;
        shown.toWorld(getWidth() * 0.5, getHeight() * 0.5, world, 0);
        manualX = world[0];
        manualY = world[1];
        manualZoom = shown.zoom;
        manualRotDeg = shown.rotDeg;
        cameraMode = CAMERA_MANUAL;
    }

    private void stopFling() {
        if (!flingScroller.isFinished()) flingScroller.forceFinished(true);
        isFlinging = false;
    }

    /** Kéo bản đồ sao cho chỗ đang nằm dưới điểm đầu chuyển tới điểm sau. */
    private void pan(float fromX, float fromY, float toX, float toY) {
        shown.toWorld(fromX, fromY, world, 0);
        shown.toWorld(toX, toY, world2, 0);
        manualX = Math.max(0.0, Math.min(1.0, manualX + world[0] - world2[0]));
        manualY = Math.max(0.03, Math.min(0.97, manualY + world[1] - world2[1]));
    }

    @Override
    public void computeScroll() {
        if (!isFlinging) return;
        if (flingScroller.computeScrollOffset()) {
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            int x = flingScroller.getCurrX();
            int y = flingScroller.getCurrY();
            pan(cx, cy, cx + x - lastFlingX, cy + y - lastFlingY);
            lastFlingX = x;
            lastFlingY = y;
        }
        if (flingScroller.isFinished()) {
            isFlinging = false;
            if (cameraChangedListener != null) main.post(cameraChangedListener);
        }
        // Đang ở giữa một lần vẽ: xin vẽ tiếp ngay lúc này thì Android xóa mất yêu cầu khi vẽ xong.
        redrawAfter(0L);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!interactive) return super.onTouchEvent(event);
        longPressDetector.onTouchEvent(event);
        scaleDetector.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                stopFling();
                isDragging = false;
                didPanOrZoomThisGesture = false;
                activePointerId = event.getPointerId(0);
                rememberTouch(event);
                if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
                else velocityTracker.clear();
                velocityTracker.addMovement(event);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (velocityTracker != null) velocityTracker.addMovement(event);
                if (scaleDetector.isInProgress()) rememberTouch(event);
                else dragToFinger(event);
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                didPanOrZoomThisGesture = true;
                return true;
            case MotionEvent.ACTION_POINTER_UP: {
                int lifted = event.getActionIndex();
                if (event.getPointerId(lifted) == activePointerId) {
                    int other = lifted == 0 ? 1 : 0;
                    if (other < event.getPointerCount()) activePointerId = event.getPointerId(other);
                }
                rememberTouch(event);
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (velocityTracker != null) velocityTracker.addMovement(event);
                if (isDragging) {
                    dragToFinger(event);
                    isDragging = false;
                    if (!startFling()) cameraChanged();
                } else if (!didPanOrZoomThisGesture) {
                    onTap(event.getX(), event.getY());
                }
                endGesture();
                return true;
            case MotionEvent.ACTION_CANCEL:
                endGesture();
                redraw();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void endGesture() {
        isDragging = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        if (velocityTracker != null) velocityTracker.recycle();
        velocityTracker = null;
    }

    private void rememberTouch(MotionEvent event) {
        int idx = event.findPointerIndex(activePointerId);
        if (idx < 0) return;
        lastTouchX = event.getX(idx);
        lastTouchY = event.getY(idx);
    }

    private void dragToFinger(MotionEvent event) {
        int idx = event.findPointerIndex(activePointerId);
        if (idx < 0) return;
        float x = event.getX(idx);
        float y = event.getY(idx);
        if (!isDragging) {
            if (Math.abs(x - lastTouchX) <= 6f && Math.abs(y - lastTouchY) <= 6f) return;
            isDragging = true;
            didPanOrZoomThisGesture = true;
            enterManualCamera();
        }
        pan(lastTouchX, lastTouchY, x, y);
        lastTouchX = x;
        lastTouchY = y;
        redraw();
    }

    private boolean startFling() {
        if (velocityTracker == null || scaleDetector.isInProgress()) return false;
        velocityTracker.computeCurrentVelocity(1000, 5200f);
        float vx = velocityTracker.getXVelocity(activePointerId);
        float vy = velocityTracker.getYVelocity(activePointerId);
        if (Math.hypot(vx, vy) < 240f) return false;
        lastFlingX = 0;
        lastFlingY = 0;
        isFlinging = true;
        flingScroller.fling(0, 0, Math.round(vx), Math.round(vy), -12000, 12000, -12000, 12000);
        redraw();
        return true;
    }

    private void onTap(float x, float y) {
        float density = getResources().getDisplayMetrics().density;
        Object camera = findTapped(x, y, 10f * density, TrafficAlertStore.TrafficItem.class);
        if (camera != null) {
            lastTapMs = 0L;
            showCameraInfo((TrafficAlertStore.TrafficItem) camera);
            return;
        }
        if (candidateRouteTapListener != null && candidateRoutes.size() > 1) {
            Object tag = findTapped(x, y, 12f * density, Integer.class);
            int index = tag != null ? (Integer) tag : findTappedRoute(x, y, 22f * density);
            if (index >= 0 && index < candidateRoutes.size()) {
                candidateRouteTapListener.onCandidateRouteTapped(index);
                return;
            }
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastTapMs < 320L && Math.hypot(x - lastTapX, y - lastTapY) < 64f) {
            lastTapMs = 0L;
            zoomBy(1.25f);
        } else {
            lastTapMs = now;
            lastTapX = x;
            lastTapY = y;
        }
    }

    /** Nhãn loại này nằm dưới ngón tay, nhãn vẽ sau (ở trên) được ưu tiên. */
    private Object findTapped(float x, float y, float pad, Class<?> kind) {
        if (scene == null) return null;
        for (int i = scene.markers.size() - 1; i >= 0; i--) {
            MapScene.Marker m = scene.markers.get(i);
            if (m.touchArea == null || !kind.isInstance(m.target)) continue;
            shown.toScreen(m.worldX, m.worldY, point, 0);
            float dx = x - point[0];
            float dy = y - point[1];
            if (dx >= m.touchArea.left - pad && dx <= m.touchArea.right + pad
                    && dy >= m.touchArea.top - pad && dy <= m.touchArea.bottom + pad) {
                return m.target;
            }
        }
        return null;
    }

    /** Lộ trình khác nằm gần ngón tay nhất, -1 nếu không có hoặc ngón tay đang ở trên lộ trình đã chọn. */
    private int findTappedRoute(float x, float y, float reach) {
        int best = -1;
        float bestDist = reach;
        for (int i = 0; i < candidateRoutes.size(); i++) {
            if (i == selectedRouteIndex) continue;
            float d = screenDistanceTo(candidateRoutes.get(i).geometry(), x, y);
            if (d <= bestDist) {
                bestDist = d;
                best = i;
            }
        }
        if (best < 0) return -1;
        float selected = screenDistanceTo(candidateRoutes.get(selectedRouteIndex).geometry(), x, y);
        return selected <= reach && selected <= bestDist + 4f * getResources().getDisplayMetrics().density ? -1 : best;
    }

    private float screenDistanceTo(RouteGeometry geometry, float x, float y) {
        float best = Float.MAX_VALUE;
        int stride = Math.max(1, geometry.size / 120);
        float prevX = 0f;
        float prevY = 0f;
        for (int i = 0, last = geometry.size - 1; i <= last; i = i < last ? Math.min(last, i + stride) : last + 1) {
            shown.toScreen(geometry.x[i], geometry.y[i], point, 0);
            if (i > 0) best = Math.min(best, distanceToSegment(x, y, prevX, prevY, point[0], point[1]));
            prevX = point[0];
            prevY = point[1];
        }
        return best;
    }

    private static float distanceToSegment(float px, float py, float ax, float ay, float bx, float by) {
        float abx = bx - ax;
        float aby = by - ay;
        float len2 = abx * abx + aby * aby;
        float t = len2 < 1e-3f ? 0f : Math.max(0f, Math.min(1f, ((px - ax) * abx + (py - ay) * aby) / len2));
        return (float) Math.hypot(px - ax - abx * t, py - ay - aby * t);
    }

    private void showCameraInfo(TrafficAlertStore.TrafficItem camera) {
        if (activeCameraToast != null) activeCameraToast.cancel();
        activeCameraToast = Toast.makeText(
                getContext(), TrafficAlertStore.formatCameraInspectMessage(camera), Toast.LENGTH_SHORT);
        activeCameraToast.show();
    }
}
