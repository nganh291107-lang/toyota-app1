package com.car.kitkatlauncher;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/**
 * Shared drag-resize, dual-app split, pane-swap, and sizing logic for the customizable CarPlay layout:
 * 1) Left dock width resize handle
 * 2) Horizontal split between main left card and right widgets column (or Dual-App Map <-> YouTube)
 * 3) Vertical split between top-right card and bottom-right card
 * 4) Hold & drag pane header handles to swap Left <-> Right app sides
 */
public final class SplitLayoutHelper {

    public static final String KEY_SPLIT_LEFT_RATIO = "split_left_panel_ratio_v1";
    public static final String KEY_SPLIT_RIGHT_TOP_RATIO = "split_right_top_ratio_v1";
    public static final String KEY_DUAL_SPLIT_RATIO = "split_dual_left_ratio_v1";
    public static final String KEY_DUAL_APP_MODE = "split_dual_app_mode_v1";
    public static final String KEY_DUAL_APP_ORDER = "split_dual_app_order_v1";

    public static final int ORDER_MAP_LEFT_YT_RIGHT = 0;
    public static final int ORDER_YT_LEFT_MAP_RIGHT = 1;

    public static final float DEFAULT_LEFT_RATIO = 0.64f;
    public static final float MIN_LEFT_RATIO = 0.56f;
    public static final float MAX_LEFT_RATIO = 0.74f;

    public static final float DEFAULT_DUAL_RATIO = 0.50f;
    public static final float MIN_DUAL_RATIO = 0.35f;
    public static final float MAX_DUAL_RATIO = 0.65f;
    public static final float LIVE_DRAG_MIN_RATIO = 0.15f;
    public static final float LIVE_DRAG_MAX_RATIO = 0.85f;
    public static final float EDGE_COLLAPSE_LEFT_THRESHOLD = 0.20f;
    public static final float EDGE_COLLAPSE_RIGHT_THRESHOLD = 0.80f;
    public static final float DUAL_SNAP_TOLERANCE = 0.03f;
    public static final float[] DUAL_SNAP_PRESETS = new float[]{
            MIN_DUAL_RATIO, DEFAULT_DUAL_RATIO, MAX_DUAL_RATIO
    };

    public static final int EDGE_ACTION_COLLAPSE_LEFT = -1;
    public static final int EDGE_ACTION_STAY_SPLIT = 0;
    public static final int EDGE_ACTION_COLLAPSE_RIGHT = 1;

    public static final float SWAP_TRIGGER_WIDTH_RATIO = 0.28f;
    private static final long PANE_HOLD_TIMEOUT_MS = 220L;
    private static final long DRAG_LAYOUT_THROTTLE_MS = 100L;

    public static final float DEFAULT_RIGHT_TOP_RATIO = 0.48f;
    public static final float MIN_RIGHT_TOP_RATIO = 0.34f;
    public static final float MAX_RIGHT_TOP_RATIO = 0.56f;

    private static final int GRIP_IDLE_COLOR = 0x55FFFFFF;
    private static final int GRIP_ACTIVE_COLOR = 0xFF0A84FF;
    private static final int GRIP_EDGE_COLOR = 0xFF30D158;

    public static final class DockMetrics {
        public final int dockWidthPx;
        public final int iconBoxPx;
        public final int homeBoxPx;
        public final int iconGapPx;
        public final int iconPadPx;
        public final int homePadPx;
        public final int iconDrawableDp;
        public final float clockSp;

        DockMetrics(int dockWidthPx, int iconBoxPx, int homeBoxPx,
                    int iconGapPx, int iconPadPx, int homePadPx,
                    int iconDrawableDp, float clockSp) {
            this.dockWidthPx = dockWidthPx;
            this.iconBoxPx = iconBoxPx;
            this.homeBoxPx = homeBoxPx;
            this.iconGapPx = iconGapPx;
            this.iconPadPx = iconPadPx;
            this.homePadPx = homePadPx;
            this.iconDrawableDp = iconDrawableDp;
            this.clockSp = clockSp;
        }
    }

    public interface RatioCallback {
        void onRatioChanged(float ratio, boolean committed);
    }

    public interface WidthCallback {
        void onWidthDpChanged(int widthDp, boolean committed);
    }

    /** Callback for dual-app / adaptive vertical divider drag-to-resize and edge collapse. */
    public interface DualSplitCallback {
        View getLeftPane();
        View getRightPane();
        boolean isDualAppMode();
        void onPreviewChanged(float ratio, int edgeAction, boolean isDualMode);
        void onRatioLiveLayout(float ratio, boolean isDualMode);
        void onRatioCommitted(float finalRatio, int edgeAction, boolean isDualMode);
    }

    /** Callback for hold-and-drag pane header swaps (and quick tap fallback). */
    public interface PaneSwapCallback {
        void onQuickTapSwap(View sourcePane);
        void onSwapDragStarted(View sourcePane);
        void onSwapDragProgress(View sourcePane, float dxPx, int paneWidthPx, boolean crossedThreshold);
        void onSwapDragFinished(View sourcePane, boolean committedSwap, float dxPx);
    }

    private SplitLayoutHelper() {
    }

    public static float clampRatio(float value, float min, float max, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return fallback;
        return Math.max(min, Math.min(max, value));
    }

    /** Clamps a Dual-App split left ratio strictly to [0.35f, 0.65f]. */
    public static float clampDualLeftRatio(float value) {
        return clampRatio(value, MIN_DUAL_RATIO, MAX_DUAL_RATIO, DEFAULT_DUAL_RATIO);
    }

    /**
     * Clamps a Dual-App split ratio to [0.35f, 0.65f] and magnetically snaps
     * to presets {0.35f, 0.50f, 0.65f} when within +-0.03f.
     */
    public static float snapDualLeftRatio(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return DEFAULT_DUAL_RATIO;
        float clamped = clampDualLeftRatio(value);
        for (float preset : DUAL_SNAP_PRESETS) {
            if (Math.abs(clamped - preset) <= DUAL_SNAP_TOLERANCE + 1e-4f) {
                return preset;
            }
        }
        return clamped;
    }

    /**
     * Evaluates whether a raw drag ratio crossed an edge collapse threshold:
     * -1 = collapse Left (100% Right), +1 = collapse Right (100% Left), 0 = stay split.
     */
    public static int evaluateDualEdgeAction(float rawRatio) {
        if (Float.isNaN(rawRatio) || Float.isInfinite(rawRatio)) return EDGE_ACTION_STAY_SPLIT;
        if (rawRatio <= EDGE_COLLAPSE_LEFT_THRESHOLD + 1e-4f) return EDGE_ACTION_COLLAPSE_LEFT;
        if (rawRatio >= EDGE_COLLAPSE_RIGHT_THRESHOLD - 1e-4f) return EDGE_ACTION_COLLAPSE_RIGHT;
        return EDGE_ACTION_STAY_SPLIT;
    }

    /**
     * Computes live visual drag ratio over [0.15f, 0.85f] with magnetic snap
     * at {0.35f, 0.50f, 0.65f} while still allowing smooth travel to edge collapse thresholds.
     */
    public static float computeLiveDualVisualRatio(float rawRatio) {
        float clamped = clampRatio(rawRatio, LIVE_DRAG_MIN_RATIO, LIVE_DRAG_MAX_RATIO, DEFAULT_DUAL_RATIO);
        for (float preset : DUAL_SNAP_PRESETS) {
            if (Math.abs(clamped - preset) <= DUAL_SNAP_TOLERANCE + 1e-4f) {
                return preset;
            }
        }
        return clamped;
    }

    /** True when horizontal drag distance meets or exceeds 28% of the dragged pane width. */
    public static boolean hasCrossedSwapThreshold(float dxPx, int paneWidthPx) {
        if (paneWidthPx <= 0 || Float.isNaN(dxPx) || Float.isInfinite(dxPx)) return false;
        return Math.abs(dxPx) >= paneWidthPx * SWAP_TRIGGER_WIDTH_RATIO;
    }

    /** Formats a live badge string shown while dragging the split divider. */
    public static String formatSplitRatioLabel(float leftRatio, int edgeAction) {
        if (edgeAction == EDGE_ACTION_COLLAPSE_LEFT) {
            return "Thả để mở Phải 100%";
        }
        if (edgeAction == EDGE_ACTION_COLLAPSE_RIGHT) {
            return "Thả để mở Trái 100%";
        }
        int leftPct = Math.round(clampRatio(leftRatio, LIVE_DRAG_MIN_RATIO, LIVE_DRAG_MAX_RATIO, DEFAULT_DUAL_RATIO) * 100f);
        return leftPct + "% | " + (100 - leftPct) + "%";
    }

    public static DockMetrics computeDockMetrics(
            int dockWidthDp, int availHeightPx, float density, int itemCount) {
        float safeDensity = density > 0f ? density : 1.0f;
        int clampedDp = DockCustomizer.clampDockWidthDp(dockWidthDp);
        int widthPx = Math.round(clampedDp * safeDensity);
        int count = Math.max(1, itemCount);

        float widthFactor = (clampedDp - 54f) / (112f - 54f);
        float clockSp = 13.5f + widthFactor * 6.5f;

        float baseBoxDp = Math.max(38f, Math.min(98f, clampedDp - 4f));
        float baseGapDp = count <= 3 ? 10.5f : (count > 5 ? 3.5f : (3.5f + widthFactor * 3.0f));

        int topHeaderPx = Math.round((36f + clockSp) * safeDensity);
        int paddingVPx = Math.round(16f * safeDensity);
        int iconBoxPx = Math.round(baseBoxDp * safeDensity);
        int homeBoxPx = Math.round(Math.min(baseBoxDp * 0.90f, 62f) * safeDensity);
        int gapPx = Math.max(1, Math.round(baseGapDp * safeDensity));

        if (availHeightPx > 0) {
            int maxForItems = availHeightPx - topHeaderPx - paddingVPx - homeBoxPx - Math.round(12f * safeDensity);
            int totalWithBase = count * iconBoxPx + Math.max(0, count - 1) * gapPx;
            if (maxForItems > 0 && totalWithBase > maxForItems) {
                float shrink = (float) maxForItems / (float) Math.max(1, totalWithBase);
                iconBoxPx = Math.max(Math.round(28f * safeDensity), Math.round(iconBoxPx * shrink));
                homeBoxPx = Math.min(iconBoxPx, Math.max(Math.round(30f * safeDensity), Math.round(homeBoxPx * shrink)));
                gapPx = Math.max(1, Math.round(gapPx * shrink));
            }
        }

        int padPx = 0;
        int homePadPx = Math.max(Math.round(4f * safeDensity), Math.round(homeBoxPx * 0.19f));
        int drawableDp = Math.max(32, Math.round(iconBoxPx / safeDensity));
        return new DockMetrics(widthPx, iconBoxPx, homeBoxPx, gapPx, padPx, homePadPx, drawableDp, clockSp);
    }

    public static void applyLinearWeights(View first, View second, float firstRatio) {
        if (first == null || second == null) return;
        float clamped = Math.max(0.15f, Math.min(0.85f, firstRatio));
        ViewGroup.LayoutParams lp1 = first.getLayoutParams();
        ViewGroup.LayoutParams lp2 = second.getLayoutParams();
        if (lp1 instanceof LinearLayout.LayoutParams && lp2 instanceof LinearLayout.LayoutParams) {
            ((LinearLayout.LayoutParams) lp1).weight = clamped * 10f;
            ((LinearLayout.LayoutParams) lp2).weight = (1f - clamped) * 10f;
            first.setLayoutParams(lp1);
            second.setLayoutParams(lp2);
        }
    }

    public static float loadSavedRatio(SharedPreferences prefs, String key, float fallback, float min, float max) {
        if (prefs == null) return fallback;
        return clampRatio(prefs.getFloat(key, fallback), min, max, fallback);
    }

    public static void saveRatio(SharedPreferences prefs, String key, float ratio) {
        if (prefs == null) return;
        prefs.edit().putFloat(key, ratio).apply();
    }

    public static void attachWeightDragHandle(
            final FrameLayout handleContainer,
            final View container,
            final View firstPane,
            final View secondPane,
            final boolean horizontal,
            final float minRatio,
            final float maxRatio,
            final float defaultRatio,
            final RatioCallback callback) {
        if (handleContainer == null || container == null || firstPane == null || secondPane == null) return;

        final GradientDrawable gripDrawable = installGripPill(handleContainer, horizontal);
        final GestureDetector detector = new GestureDetector(handleContainer.getContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        applyLinearWeights(firstPane, secondPane, defaultRatio);
                        if (callback != null) callback.onRatioChanged(defaultRatio, true);
                        return true;
                    }
                });

        final float[] dragState = new float[2]; // [0]=startRaw, [1]=startRatio
        handleContainer.setOnTouchListener((v, event) -> {
            detector.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    dragState[0] = horizontal ? event.getRawX() : event.getRawY();
                    dragState[1] = readCurrentRatio(firstPane, secondPane, defaultRatio);
                    gripDrawable.setColor(GRIP_ACTIVE_COLOR);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int span = horizontal
                            ? Math.max(1, container.getWidth() - handleContainer.getWidth())
                            : Math.max(1, container.getHeight() - handleContainer.getHeight());
                    float now = horizontal ? event.getRawX() : event.getRawY();
                    float deltaRatio = (now - dragState[0]) / span;
                    float next = clampRatio(dragState[1] + deltaRatio, minRatio, maxRatio, defaultRatio);
                    applyLinearWeights(firstPane, secondPane, next);
                    if (callback != null) callback.onRatioChanged(next, false);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    gripDrawable.setColor(GRIP_IDLE_COLOR);
                    float current = readCurrentRatio(firstPane, secondPane, defaultRatio);
                    if (callback != null) callback.onRatioChanged(current, true);
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                default:
                    return false;
            }
        });
    }

    /**
     * Attaches the adaptive vertical split divider handler supporting both Widgets mode
     * (56%..74%, default 64%) and Dual-App Split mode (35%..65%, presets at 35%/50%/65%,
     * and edge collapse to 100% Left/Right past 20%/80%) with 100ms drag throttling for API 16+.
     */
    @SuppressLint("ClickableViewAccessibility")
    public static void attachDualSplitDragHandle(
            final FrameLayout handleContainer,
            final View container,
            final DualSplitCallback callback) {
        if (handleContainer == null || container == null || callback == null) return;

        final GradientDrawable gripDrawable = installGripPill(handleContainer, true, 4f, 46f);
        final Handler uiHandler = new Handler(Looper.getMainLooper());
        final float[] startRawX = new float[1];
        final float[] startRatio = new float[1];
        final boolean[] doubleTapHandled = new boolean[1];
        final float[] lastSnapTickRatio = new float[]{-1f};
        final int[] lastEdgeAction = new int[]{EDGE_ACTION_STAY_SPLIT};
        final long[] lastLayoutApplyMs = new long[]{0L};
        final float[] pendingVisualRatio = new float[]{DEFAULT_DUAL_RATIO};
        final boolean[] pendingDualMode = new boolean[]{true};
        final Runnable[] pendingLayoutRunnable = new Runnable[1];

        final GestureDetector detector = new GestureDetector(handleContainer.getContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        boolean isDual = callback.isDualAppMode();
                        View leftPane = callback.getLeftPane();
                        View rightPane = callback.getRightPane();
                        float resetRatio = isDual ? DEFAULT_DUAL_RATIO : DEFAULT_LEFT_RATIO;
                        doubleTapHandled[0] = true;
                        startRatio[0] = resetRatio;
                        cancelPendingThrottle(uiHandler, pendingLayoutRunnable);
                        if (leftPane != null && rightPane != null) {
                            applyLinearWeights(leftPane, rightPane, resetRatio);
                        }
                        handleContainer.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        callback.onPreviewChanged(resetRatio, EDGE_ACTION_STAY_SPLIT, isDual);
                        callback.onRatioCommitted(resetRatio, EDGE_ACTION_STAY_SPLIT, isDual);
                        return true;
                    }
                });

        handleContainer.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    doubleTapHandled[0] = false;
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    boolean isDual = callback.isDualAppMode();
                    View leftPane = callback.getLeftPane();
                    View rightPane = callback.getRightPane();
                    float fallback = isDual ? DEFAULT_DUAL_RATIO : DEFAULT_LEFT_RATIO;
                    startRawX[0] = event.getRawX();
                    startRatio[0] = (leftPane != null && rightPane != null)
                            ? readCurrentRatio(leftPane, rightPane, fallback)
                            : fallback;
                    lastSnapTickRatio[0] = -1f;
                    lastEdgeAction[0] = EDGE_ACTION_STAY_SPLIT;
                    lastLayoutApplyMs[0] = 0L;
                    cancelPendingThrottle(uiHandler, pendingLayoutRunnable);
                    gripDrawable.setColor(GRIP_ACTIVE_COLOR);
                    detector.onTouchEvent(event);
                    if (!doubleTapHandled[0]) {
                        callback.onPreviewChanged(startRatio[0], EDGE_ACTION_STAY_SPLIT, isDual);
                    }
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    detector.onTouchEvent(event);
                    if (doubleTapHandled[0]) return true;
                    boolean isDual = callback.isDualAppMode();
                    View leftPane = callback.getLeftPane();
                    View rightPane = callback.getRightPane();
                    int span = Math.max(1, container.getWidth() - handleContainer.getWidth());
                    float deltaRatio = (event.getRawX() - startRawX[0]) / span;
                    float rawNext = startRatio[0] + deltaRatio;
                    final float visualRatio;
                    final int edgeAction;
                    if (isDual) {
                        float clampedLive = clampRatio(rawNext, LIVE_DRAG_MIN_RATIO, LIVE_DRAG_MAX_RATIO, DEFAULT_DUAL_RATIO);
                        edgeAction = evaluateDualEdgeAction(clampedLive);
                        visualRatio = computeLiveDualVisualRatio(clampedLive);

                        float matchedPreset = -1f;
                        for (float p : DUAL_SNAP_PRESETS) {
                            if (Math.abs(visualRatio - p) < 0.001f) {
                                matchedPreset = p;
                                break;
                            }
                        }
                        if (matchedPreset > 0f && Math.abs(lastSnapTickRatio[0] - matchedPreset) > 0.001f) {
                            handleContainer.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        }
                        lastSnapTickRatio[0] = matchedPreset;

                        if (edgeAction != lastEdgeAction[0] && edgeAction != EDGE_ACTION_STAY_SPLIT) {
                            handleContainer.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        }
                        lastEdgeAction[0] = edgeAction;
                        gripDrawable.setColor(edgeAction != EDGE_ACTION_STAY_SPLIT ? GRIP_EDGE_COLOR : GRIP_ACTIVE_COLOR);
                    } else {
                        visualRatio = clampRatio(rawNext, MIN_LEFT_RATIO, MAX_LEFT_RATIO, DEFAULT_LEFT_RATIO);
                        edgeAction = EDGE_ACTION_STAY_SPLIT;
                        gripDrawable.setColor(GRIP_ACTIVE_COLOR);
                    }

                    callback.onPreviewChanged(visualRatio, edgeAction, isDual);

                    pendingVisualRatio[0] = visualRatio;
                    pendingDualMode[0] = isDual;
                    long nowMs = SystemClock.uptimeMillis();
                    long elapsed = nowMs - lastLayoutApplyMs[0];
                    if (elapsed >= DRAG_LAYOUT_THROTTLE_MS) {
                        cancelPendingThrottle(uiHandler, pendingLayoutRunnable);
                        lastLayoutApplyMs[0] = nowMs;
                        if (leftPane != null && rightPane != null) {
                            applyLinearWeights(leftPane, rightPane, visualRatio);
                        }
                        callback.onRatioLiveLayout(visualRatio, isDual);
                    } else if (pendingLayoutRunnable[0] == null) {
                        long delay = Math.max(16L, DRAG_LAYOUT_THROTTLE_MS - elapsed);
                        pendingLayoutRunnable[0] = () -> {
                            pendingLayoutRunnable[0] = null;
                            lastLayoutApplyMs[0] = SystemClock.uptimeMillis();
                            View lp = callback.getLeftPane();
                            View rp = callback.getRightPane();
                            if (lp != null && rp != null) {
                                applyLinearWeights(lp, rp, pendingVisualRatio[0]);
                            }
                            callback.onRatioLiveLayout(pendingVisualRatio[0], pendingDualMode[0]);
                        };
                        uiHandler.postDelayed(pendingLayoutRunnable[0], delay);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    detector.onTouchEvent(event);
                    cancelPendingThrottle(uiHandler, pendingLayoutRunnable);
                    gripDrawable.setColor(GRIP_IDLE_COLOR);
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    if (doubleTapHandled[0]) {
                        doubleTapHandled[0] = false;
                        return true;
                    }
                    boolean isDual = callback.isDualAppMode();
                    View leftPane = callback.getLeftPane();
                    View rightPane = callback.getRightPane();
                    if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        if (leftPane != null && rightPane != null) {
                            applyLinearWeights(leftPane, rightPane, startRatio[0]);
                        }
                        callback.onRatioCommitted(startRatio[0], EDGE_ACTION_STAY_SPLIT, isDual);
                        return true;
                    }
                    int span = Math.max(1, container.getWidth() - handleContainer.getWidth());
                    float deltaRatio = (event.getRawX() - startRawX[0]) / span;
                    float rawFinal = startRatio[0] + deltaRatio;
                    if (isDual) {
                        float clampedLive = clampRatio(rawFinal, LIVE_DRAG_MIN_RATIO, LIVE_DRAG_MAX_RATIO, DEFAULT_DUAL_RATIO);
                        int edgeAction = evaluateDualEdgeAction(clampedLive);
                        float finalRatio = (edgeAction == EDGE_ACTION_STAY_SPLIT)
                                ? snapDualLeftRatio(clampedLive)
                                : clampDualLeftRatio(clampedLive);
                        if (edgeAction == EDGE_ACTION_STAY_SPLIT && leftPane != null && rightPane != null) {
                            applyLinearWeights(leftPane, rightPane, finalRatio);
                        }
                        callback.onRatioCommitted(finalRatio, edgeAction, true);
                    } else {
                        float finalRatio = clampRatio(rawFinal, MIN_LEFT_RATIO, MAX_LEFT_RATIO, DEFAULT_LEFT_RATIO);
                        if (leftPane != null && rightPane != null) {
                            applyLinearWeights(leftPane, rightPane, finalRatio);
                        }
                        callback.onRatioCommitted(finalRatio, EDGE_ACTION_STAY_SPLIT, false);
                    }
                    return true;
                }
                default:
                    return false;
            }
        });
    }

    /**
     * Attaches a minSdk-16 safe pure MotionEvent controller for hold-and-drag pane swapping
     * (plus quick-tap fallback) without using View.startDrag or LinearLayout.bringToFront().
     */
    @SuppressLint("ClickableViewAccessibility")
    public static void attachPaneSwapDragHandle(
            final View handleView,
            final View sourcePane,
            final View dashboardContainer,
            final PaneSwapCallback callback) {
        if (handleView == null || sourcePane == null || callback == null) return;
        handleView.setClickable(true);

        final int touchSlop = ViewConfiguration.get(handleView.getContext()).getScaledTouchSlop();
        final Handler uiHandler = new Handler(Looper.getMainLooper());
        final long[] downTimeMs = new long[1];
        final float[] downRaw = new float[2];
        final boolean[] dragActive = new boolean[1];
        final boolean[] cancelledByVertical = new boolean[1];
        final boolean[] movedBeyondSlop = new boolean[1];
        final boolean[] lastCrossed = new boolean[1];
        final float[] lastClampedDx = new float[1];

        final Runnable activateDrag = () -> {
            if (dragActive[0]) return;
            dragActive[0] = true;
            if (handleView.getParent() != null) {
                handleView.getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (dashboardContainer != null && dashboardContainer.getParent() != null) {
                dashboardContainer.getParent().requestDisallowInterceptTouchEvent(true);
            }
            sourcePane.animate().cancel();
            sourcePane.setScaleX(0.96f);
            sourcePane.setScaleY(0.96f);
            sourcePane.setAlpha(0.92f);
            handleView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            callback.onSwapDragStarted(sourcePane);
        };

        final Runnable holdRunnable = () -> {
            if (!cancelledByVertical[0] && !dragActive[0]) {
                activateDrag.run();
            }
        };

        handleView.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    uiHandler.removeCallbacks(holdRunnable);
                    dragActive[0] = false;
                    cancelledByVertical[0] = false;
                    movedBeyondSlop[0] = false;
                    lastCrossed[0] = false;
                    lastClampedDx[0] = 0f;
                    downTimeMs[0] = SystemClock.uptimeMillis();
                    downRaw[0] = event.getRawX();
                    downRaw[1] = event.getRawY();
                    uiHandler.postDelayed(holdRunnable, PANE_HOLD_TIMEOUT_MS);
                    return true;

                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getRawX() - downRaw[0];
                    float dy = event.getRawY() - downRaw[1];
                    if (!movedBeyondSlop[0] && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                        movedBeyondSlop[0] = true;
                    }
                    if (!dragActive[0]) {
                        if (!cancelledByVertical[0] && Math.abs(dy) > touchSlop * 1.5f && Math.abs(dy) > Math.abs(dx)) {
                            cancelledByVertical[0] = true;
                            uiHandler.removeCallbacks(holdRunnable);
                            return true;
                        }
                        if (!cancelledByVertical[0] && Math.abs(dx) > touchSlop * 1.8f && Math.abs(dx) > Math.abs(dy)) {
                            uiHandler.removeCallbacks(holdRunnable);
                            activateDrag.run();
                        }
                    }
                    if (dragActive[0]) {
                        int paneW = resolveSafePaneWidth(sourcePane, dashboardContainer);
                        int containerW = (dashboardContainer != null && dashboardContainer.getWidth() > 0)
                                ? dashboardContainer.getWidth()
                                : (paneW * 2);
                        float maxTravel = Math.max(paneW * 0.50f, containerW * 0.55f);
                        float clampedDx = Math.max(-maxTravel, Math.min(maxTravel, dx));
                        lastClampedDx[0] = clampedDx;
                        sourcePane.setTranslationX(clampedDx);
                        boolean crossed = hasCrossedSwapThreshold(clampedDx, paneW);
                        if (crossed && !lastCrossed[0]) {
                            handleView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        }
                        lastCrossed[0] = crossed;
                        callback.onSwapDragProgress(sourcePane, clampedDx, paneW, crossed);
                    }
                    return true;
                }

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    uiHandler.removeCallbacks(holdRunnable);
                    if (v.getParent() != null) {
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (dashboardContainer != null && dashboardContainer.getParent() != null) {
                        dashboardContainer.getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (dragActive[0]) {
                        int paneW = resolveSafePaneWidth(sourcePane, dashboardContainer);
                        boolean commit = (event.getActionMasked() == MotionEvent.ACTION_UP)
                                && hasCrossedSwapThreshold(lastClampedDx[0], paneW);
                        if (commit) {
                            sourcePane.animate().cancel();
                            sourcePane.setTranslationX(0f);
                            sourcePane.setScaleX(1.0f);
                            sourcePane.setScaleY(1.0f);
                            sourcePane.setAlpha(1.0f);
                            callback.onSwapDragFinished(sourcePane, true, lastClampedDx[0]);
                        } else {
                            sourcePane.animate()
                                    .translationX(0f)
                                    .scaleX(1.0f)
                                    .scaleY(1.0f)
                                    .alpha(1.0f)
                                    .setDuration(180L)
                                    .setInterpolator(new DecelerateInterpolator())
                                    .start();
                            callback.onSwapDragFinished(sourcePane, false, lastClampedDx[0]);
                        }
                        dragActive[0] = false;
                    } else {
                        long elapsed = SystemClock.uptimeMillis() - downTimeMs[0];
                        if (event.getActionMasked() == MotionEvent.ACTION_UP
                                && !movedBeyondSlop[0]
                                && !cancelledByVertical[0]
                                && elapsed < PANE_HOLD_TIMEOUT_MS) {
                            callback.onQuickTapSwap(sourcePane);
                        }
                    }
                    return true;
                }

                default:
                    return false;
            }
        });
    }

    private static void cancelPendingThrottle(Handler handler, Runnable[] holder) {
        if (holder[0] != null) {
            handler.removeCallbacks(holder[0]);
            holder[0] = null;
        }
    }

    private static int resolveSafePaneWidth(View sourcePane, View dashboardContainer) {
        if (sourcePane != null && sourcePane.getWidth() > 0) {
            return sourcePane.getWidth();
        }
        if (dashboardContainer != null && dashboardContainer.getWidth() > 0) {
            return Math.max(1, dashboardContainer.getWidth() / 2);
        }
        return 300;
    }

    public static void attachDockWidthDragHandle(
            final FrameLayout handleContainer,
            final View dockView,
            final WidthCallback callback) {
        if (handleContainer == null || dockView == null) return;
        final float density = handleContainer.getResources().getDisplayMetrics().density;
        final GradientDrawable gripDrawable = installGripPill(handleContainer, true);
        gripDrawable.setColor(0x00FFFFFF);

        final GestureDetector detector = new GestureDetector(handleContainer.getContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        if (callback != null) {
                            callback.onWidthDpChanged(DockCustomizer.DEFAULT_DOCK_WIDTH_DP, true);
                        }
                        return true;
                    }
                });

        final float[] dragState = new float[2]; // [0]=startRawX, [1]=startWidthDp
        handleContainer.setOnTouchListener((v, event) -> {
            detector.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    dragState[0] = event.getRawX();
                    dragState[1] = density > 0f ? (dockView.getWidth() / density) : DockCustomizer.DEFAULT_DOCK_WIDTH_DP;
                    gripDrawable.setColor(GRIP_ACTIVE_COLOR);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dxDp = (event.getRawX() - dragState[0]) / Math.max(1f, density);
                    int nextDp = DockCustomizer.clampDockWidthDp(Math.round(dragState[1] + dxDp));
                    if (callback != null) callback.onWidthDpChanged(nextDp, false);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    gripDrawable.setColor(0x00FFFFFF);
                    float dxDp = (event.getRawX() - dragState[0]) / Math.max(1f, density);
                    int finalDp = DockCustomizer.clampDockWidthDp(Math.round(dragState[1] + dxDp));
                    if (callback != null) callback.onWidthDpChanged(finalDp, true);
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                }
                default:
                    return false;
            }
        });
    }

    private static float readCurrentRatio(View firstPane, View secondPane, float fallback) {
        ViewGroup.LayoutParams lp1 = firstPane.getLayoutParams();
        ViewGroup.LayoutParams lp2 = secondPane.getLayoutParams();
        if (lp1 instanceof LinearLayout.LayoutParams && lp2 instanceof LinearLayout.LayoutParams) {
            float w1 = ((LinearLayout.LayoutParams) lp1).weight;
            float w2 = ((LinearLayout.LayoutParams) lp2).weight;
            if (w1 + w2 > 0.01f) {
                return w1 / (w1 + w2);
            }
        }
        return fallback;
    }

    private static GradientDrawable installGripPill(FrameLayout host, boolean verticalLine) {
        return installGripPill(host, verticalLine, 3f, 36f);
    }

    private static GradientDrawable installGripPill(
            FrameLayout host, boolean verticalLine, float thickDp, float lengthDp) {
        host.removeAllViews();
        float d = host.getResources().getDisplayMetrics().density;
        int w = Math.max(2, Math.round((verticalLine ? thickDp : lengthDp) * d));
        int h = Math.max(2, Math.round((verticalLine ? lengthDp : thickDp) * d));

        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(99f * d);
        gd.setColor(GRIP_IDLE_COLOR);

        View pill = new View(host.getContext());
        pill.setBackgroundDrawable(gd);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, Gravity.CENTER);
        host.addView(pill, lp);
        return gd;
    }

    /** True for ~6-inch physical head units (e.g. 800x480 / 1024x600 low-dpi panels). */
    public static boolean isSmallPhysicalCarScreen(int widthPx, int heightPx, float density) {
        if (widthPx <= 0 || heightPx <= 0 || density <= 0f) return false;
        int minSidePx = Math.min(widthPx, heightPx);
        int maxSidePx = Math.max(widthPx, heightPx);
        return minSidePx <= 640 && maxSidePx <= 1080 && density <= 1.35f;
    }

    /** True when the map viewport width is tight enough to need compact HUD labels/pills. */
    public static boolean isCompactMapViewport(int mapWidthDp) {
        return mapWidthDp > 0 && mapWidthDp < 560;
    }
}
