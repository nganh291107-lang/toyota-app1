package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;

/**
 * Pure Canvas vector icon renderer and Google Maps-style button/marker helpers
 * (100% compatible with Android 4.1 / API 16+ without SVG inflation overhead).
 */
public final class GoogleMapIcons {

    public static final int ICON_SEARCH = 1;
    public static final int ICON_COMPASS = 2;
    public static final int ICON_VOICE_ON = 3;
    public static final int ICON_VOICE_MUTE = 4;
    public static final int ICON_OVERVIEW_FORK = 5;
    public static final int ICON_LAYERS = 6;
    public static final int ICON_CUBE_3D = 7;
    public static final int ICON_FLAT_2D = 8;
    public static final int ICON_DAY_SUN = 9;
    public static final int ICON_NIGHT_MOON = 10;
    public static final int ICON_SATELLITE_GLOBE = 11;
    public static final int ICON_ZOOM_IN = 12;
    public static final int ICON_ZOOM_OUT = 13;
    public static final int ICON_STEPS_UP = 14;
    public static final int ICON_RECENTER_ARROW = 15;
    public static final int ICON_ECO_LEAF = 16;
    public static final int ICON_PIN_RED = 17;
    public static final int ICON_HISTORY_CLOCK = 18;

    public static final int ICON_TURN_STRAIGHT = 100;
    public static final int ICON_TURN_LEFT = 101;
    public static final int ICON_TURN_RIGHT = 102;
    public static final int ICON_TURN_SLIGHT_LEFT = 103;
    public static final int ICON_TURN_SLIGHT_RIGHT = 104;
    public static final int ICON_TURN_SHARP_LEFT = 105;
    public static final int ICON_TURN_SHARP_RIGHT = 106;
    public static final int ICON_TURN_UTURN_LEFT = 107;
    public static final int ICON_TURN_UTURN_RIGHT = 108;
    public static final int ICON_TURN_ROUNDABOUT = 109;
    public static final int ICON_TURN_ARRIVE = 110;

    private static final float[] PUCK_PTS = new float[]{
            0f, -1.0f, 0.72f, 0.68f, 0f, 0.28f, -0.72f, 0.68f
    };

    private GoogleMapIcons() {
    }

    public static int maneuverToIconId(String maneuverType, String modifier) {
        String type = maneuverType != null ? maneuverType.toLowerCase(java.util.Locale.ROOT) : "";
        String mod = modifier != null ? modifier.toLowerCase(java.util.Locale.ROOT) : "";
        if ("arrive".equals(type)) return ICON_TURN_ARRIVE;
        if ("roundabout".equals(type) || "rotary".equals(type) || "roundabout turn".equals(type)) {
            return ICON_TURN_ROUNDABOUT;
        }
        if (mod.contains("uturn") || "uturn".equals(type)) {
            return mod.contains("right") ? ICON_TURN_UTURN_RIGHT : ICON_TURN_UTURN_LEFT;
        }
        if (mod.contains("sharp left")) return ICON_TURN_SHARP_LEFT;
        if (mod.contains("sharp right")) return ICON_TURN_SHARP_RIGHT;
        if (mod.contains("slight left") || mod.contains("keep left")) return ICON_TURN_SLIGHT_LEFT;
        if (mod.contains("slight right") || mod.contains("keep right")) return ICON_TURN_SLIGHT_RIGHT;
        if (mod.contains("left")) return ICON_TURN_LEFT;
        if (mod.contains("right")) return ICON_TURN_RIGHT;
        return ICON_TURN_STRAIGHT;
    }

    public static Drawable createInlineDrawable(Context ctx, int iconId, int sizeDp, int tintColor) {
        int px = CarPlayIcons.dp(ctx, sizeDp);
        VectorGlyphDrawable d = new VectorGlyphDrawable(iconId, px, px, tintColor, 0f, 0, 0, 0f);
        d.setBounds(0, 0, px, px);
        return d;
    }

    public static Drawable createCompassInlineDrawable(Context ctx, int sizeDp, float angleDeg, int tintColor) {
        int px = CarPlayIcons.dp(ctx, sizeDp);
        VectorGlyphDrawable d = new VectorGlyphDrawable(ICON_COMPASS, px, px, tintColor, angleDeg, 0, 0, 0f);
        d.setBounds(0, 0, px, px);
        return d;
    }

    public static Drawable createCenteredButtonBg(
            Context ctx, int iconId, int iconDp, int iconTint, float extraAngleDeg,
            int normalBg, int pressedBg, int cornerDp) {
        int iconPx = CarPlayIcons.dp(ctx, iconDp);
        float radiusPx = CarPlayIcons.dp(ctx, cornerDp);
        StateListDrawable sld = new StateListDrawable();
        sld.addState(new int[]{android.R.attr.state_pressed},
                new VectorGlyphDrawable(iconId, iconPx, iconPx, iconTint, extraAngleDeg, pressedBg, 0, radiusPx));
        sld.addState(new int[0],
                new VectorGlyphDrawable(iconId, iconPx, iconPx, iconTint, extraAngleDeg, normalBg, 0, radiusPx));
        return sld;
    }

    /** Draws Google Maps white navigation puck with cobalt directional arrow and blue GPS halo. */
    public static void drawGoogleNavPuck(
            Canvas canvas, float x, float y, float localBearingDeg, float density,
            boolean liveGps, boolean showHalo,
            Paint haloPaint, Paint fillPaint, Paint rimPaint, Paint shadowPaint, Path scratchPath) {
        if (showHalo) {
            float haloR = 34f * density;
            haloPaint.setColor(liveGps ? 0x241A73E8 : 0x24F59E0B);
            canvas.drawCircle(x, y, haloR, haloPaint);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(1.2f * density);
            rimPaint.setColor(liveGps ? 0x481A73E8 : 0x48D97706);
            canvas.drawCircle(x, y, haloR, rimPaint);
        }

        float puckR = 14.5f * density;
        shadowPaint.setColor(0x42000000);
        canvas.drawCircle(x, y + 1.8f * density, puckR * 1.08f, shadowPaint);

        // Crisp white circular puck
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, y, puckR, fillPaint);

        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(1.2f * density);
        rimPaint.setColor(0x28000000);
        canvas.drawCircle(x, y, puckR, rimPaint);

        // Bold Google Blue directional arrow inside puck
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(localBearingDeg);
        float ar = puckR * 0.64f;
        scratchPath.reset();
        scratchPath.moveTo(PUCK_PTS[0] * ar, PUCK_PTS[1] * ar);
        scratchPath.lineTo(PUCK_PTS[2] * ar, PUCK_PTS[3] * ar);
        scratchPath.lineTo(PUCK_PTS[4] * ar, PUCK_PTS[5] * ar);
        scratchPath.lineTo(PUCK_PTS[6] * ar, PUCK_PTS[7] * ar);
        scratchPath.close();
        fillPaint.setColor(liveGps ? 0xFF1A73E8 : 0xFFD97706);
        canvas.drawPath(scratchPath, fillPaint);
        canvas.restore();
        rimPaint.setColor(0xFFFFFFFF);
    }

    /** Draws Google Maps red teardrop destination pin with dark red center & soft ground shadow. */
    public static void drawGoogleTeardropPin(
            Canvas canvas, float x, float y, float sizePx,
            Paint fillPaint, Paint rimPaint, Paint shadowPaint, Path scratchPath) {
        shadowPaint.setColor(0x3D000000);
        RectF oval = new RectF(x - sizePx * 0.42f, y - sizePx * 0.12f, x + sizePx * 0.42f, y + sizePx * 0.16f);
        canvas.drawOval(oval, shadowPaint);

        float headR = sizePx * 0.56f;
        float headCy = y - sizePx * 1.18f;
        scratchPath.reset();
        scratchPath.moveTo(x, y);
        scratchPath.cubicTo(x - headR * 0.42f, y - sizePx * 0.42f,
                x - headR, headCy + headR * 0.48f,
                x - headR, headCy);
        scratchPath.arcTo(new RectF(x - headR, headCy - headR, x + headR, headCy + headR), 180f, 180f, false);
        scratchPath.cubicTo(x + headR, headCy + headR * 0.48f,
                x + headR * 0.42f, y - sizePx * 0.42f,
                x, y);
        scratchPath.close();

        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(Math.max(2f, sizePx * 0.14f));
        rimPaint.setColor(0xFFFFFFFF);
        canvas.drawPath(scratchPath, rimPaint);

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0xFFEA4335);
        canvas.drawPath(scratchPath, fillPaint);

        fillPaint.setColor(0xFFB31412);
        canvas.drawCircle(x, headCy, headR * 0.40f, fillPaint);
    }

    private static final class VectorGlyphDrawable extends Drawable {
        private final int iconId;
        private final int iconW;
        private final int iconH;
        private final int tint;
        private final float angleDeg;
        private final int bgColor;
        private final int strokeColor;
        private final float cornerRadiusPx;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path path = new Path();

        VectorGlyphDrawable(int iconId, int iconW, int iconH, int tint, float angleDeg,
                            int bgColor, int strokeColor, float cornerRadiusPx) {
            this.iconId = iconId;
            this.iconW = Math.max(8, iconW);
            this.iconH = Math.max(8, iconH);
            this.tint = tint;
            this.angleDeg = angleDeg;
            this.bgColor = bgColor;
            this.strokeColor = strokeColor;
            this.cornerRadiusPx = cornerRadiusPx;
        }

        @Override
        public int getIntrinsicWidth() {
            return iconW;
        }

        @Override
        public int getIntrinsicHeight() {
            return iconH;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b == null || b.isEmpty()) return;

            if ((bgColor >>> 24) != 0) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(bgColor);
                rect.set(b.left, b.top, b.right, b.bottom);
                canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint);
            }
            if ((strokeColor >>> 24) != 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f);
                paint.setColor(strokeColor);
                rect.set(b.left + 0.75f, b.top + 0.75f, b.right - 0.75f, b.bottom - 0.75f);
                canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint);
            }

            float drawSide = Math.min(Math.min(b.width(), b.height()), Math.min(iconW, iconH));
            if (drawSide <= 0f) return;
            float left = b.exactCenterX() - drawSide * 0.5f;
            float top = b.exactCenterY() - drawSide * 0.5f;

            canvas.save();
            canvas.translate(left, top);
            drawGlyph(canvas, drawSide);
            canvas.restore();
        }

        private void drawGlyph(Canvas c, float s) {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(tint);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            switch (iconId) {
                case ICON_SEARCH: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.115f);
                    c.drawCircle(s * 0.43f, s * 0.43f, s * 0.24f, paint);
                    c.drawLine(s * 0.61f, s * 0.61f, s * 0.83f, s * 0.83f, paint);
                    break;
                }
                case ICON_COMPASS: {
                    c.save();
                    c.translate(s * 0.5f, s * 0.5f);
                    c.rotate(angleDeg);
                    // Google Maps North (Red) triangle
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFFEA4335);
                    path.reset();
                    path.moveTo(0f, -s * 0.40f);
                    path.lineTo(s * 0.17f, 0f);
                    path.lineTo(-s * 0.17f, 0f);
                    path.close();
                    c.drawPath(path, paint);
                    // Google Maps South (Cool Grey) triangle
                    paint.setColor(0xFF9AA0A6);
                    path.reset();
                    path.moveTo(0f, s * 0.40f);
                    path.lineTo(s * 0.17f, 0f);
                    path.lineTo(-s * 0.17f, 0f);
                    path.close();
                    c.drawPath(path, paint);
                    paint.setColor(0xFFFFFFFF);
                    c.drawCircle(0f, 0f, s * 0.065f, paint);
                    c.restore();
                    break;
                }
                case ICON_VOICE_ON:
                case ICON_VOICE_MUTE: {
                    boolean muted = (iconId == ICON_VOICE_MUTE);
                    int col = muted ? 0xFFD93025 : tint;
                    paint.setColor(col);
                    paint.setStyle(Paint.Style.FILL);
                    path.reset();
                    path.moveTo(s * 0.18f, s * 0.39f);
                    path.lineTo(s * 0.34f, s * 0.39f);
                    path.lineTo(s * 0.55f, s * 0.21f);
                    path.lineTo(s * 0.55f, s * 0.79f);
                    path.lineTo(s * 0.34f, s * 0.61f);
                    path.lineTo(s * 0.18f, s * 0.61f);
                    path.close();
                    c.drawPath(path, paint);

                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.088f);
                    rect.set(s * 0.46f, s * 0.32f, s * 0.72f, s * 0.68f);
                    c.drawArc(rect, -48f, 96f, false, paint);
                    rect.set(s * 0.44f, s * 0.20f, s * 0.86f, s * 0.80f);
                    c.drawArc(rect, -48f, 96f, false, paint);

                    if (muted) {
                        paint.setColor(0xFFFFFFFF);
                        paint.setStrokeWidth(s * 0.15f);
                        c.drawLine(s * 0.17f, s * 0.17f, s * 0.83f, s * 0.83f, paint);
                        paint.setColor(0xFFD93025);
                        paint.setStrokeWidth(s * 0.095f);
                        c.drawLine(s * 0.17f, s * 0.17f, s * 0.83f, s * 0.83f, paint);
                    }
                    break;
                }
                case ICON_OVERVIEW_FORK: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.10f);
                    // Main bottom stem splitting left and right
                    c.drawLine(s * 0.50f, s * 0.82f, s * 0.50f, s * 0.46f, paint);
                    path.reset();
                    path.moveTo(s * 0.50f, s * 0.48f);
                    path.lineTo(s * 0.27f, s * 0.25f);
                    path.moveTo(s * 0.50f, s * 0.48f);
                    path.lineTo(s * 0.73f, s * 0.25f);
                    c.drawPath(path, paint);
                    // Arrowheads
                    path.reset();
                    path.moveTo(s * 0.24f, s * 0.39f);
                    path.lineTo(s * 0.24f, s * 0.22f);
                    path.lineTo(s * 0.41f, s * 0.22f);
                    path.moveTo(s * 0.59f, s * 0.22f);
                    path.lineTo(s * 0.76f, s * 0.22f);
                    path.lineTo(s * 0.76f, s * 0.39f);
                    c.drawPath(path, paint);
                    break;
                }
                case ICON_LAYERS: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.09f);
                    path.reset();
                    path.moveTo(s * 0.50f, s * 0.16f);
                    path.lineTo(s * 0.84f, s * 0.37f);
                    path.lineTo(s * 0.50f, s * 0.58f);
                    path.lineTo(s * 0.16f, s * 0.37f);
                    path.close();
                    c.drawPath(path, paint);

                    path.reset();
                    path.moveTo(s * 0.18f, s * 0.54f);
                    path.lineTo(s * 0.50f, s * 0.74f);
                    path.lineTo(s * 0.82f, s * 0.54f);
                    c.drawPath(path, paint);

                    path.reset();
                    path.moveTo(s * 0.18f, s * 0.69f);
                    path.lineTo(s * 0.50f, s * 0.88f);
                    path.lineTo(s * 0.82f, s * 0.69f);
                    c.drawPath(path, paint);
                    break;
                }
                case ICON_CUBE_3D:
                case ICON_FLAT_2D: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.085f);
                    if (iconId == ICON_CUBE_3D) {
                        path.reset();
                        path.moveTo(s * 0.50f, s * 0.14f);
                        path.lineTo(s * 0.82f, s * 0.31f);
                        path.lineTo(s * 0.82f, s * 0.69f);
                        path.lineTo(s * 0.50f, s * 0.86f);
                        path.lineTo(s * 0.18f, s * 0.69f);
                        path.lineTo(s * 0.18f, s * 0.31f);
                        path.close();
                        c.drawPath(path, paint);
                        c.drawLine(s * 0.18f, s * 0.31f, s * 0.50f, s * 0.48f, paint);
                        c.drawLine(s * 0.82f, s * 0.31f, s * 0.50f, s * 0.48f, paint);
                        c.drawLine(s * 0.50f, s * 0.48f, s * 0.50f, s * 0.86f, paint);
                    } else {
                        path.reset();
                        path.moveTo(s * 0.16f, s * 0.28f);
                        path.lineTo(s * 0.39f, s * 0.18f);
                        path.lineTo(s * 0.61f, s * 0.28f);
                        path.lineTo(s * 0.84f, s * 0.18f);
                        path.lineTo(s * 0.84f, s * 0.72f);
                        path.lineTo(s * 0.61f, s * 0.82f);
                        path.lineTo(s * 0.39f, s * 0.72f);
                        path.lineTo(s * 0.16f, s * 0.82f);
                        path.close();
                        c.drawPath(path, paint);
                        c.drawLine(s * 0.39f, s * 0.18f, s * 0.39f, s * 0.72f, paint);
                        c.drawLine(s * 0.61f, s * 0.28f, s * 0.61f, s * 0.82f, paint);
                    }
                    break;
                }
                case ICON_DAY_SUN: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.09f);
                    c.drawCircle(s * 0.50f, s * 0.50f, s * 0.19f, paint);
                    for (int k = 0; k < 8; k++) {
                        double rad = k * Math.PI / 4.0;
                        c.drawLine((float) (s * (0.50f + 0.29f * Math.cos(rad))),
                                (float) (s * (0.50f + 0.29f * Math.sin(rad))),
                                (float) (s * (0.50f + 0.38f * Math.cos(rad))),
                                (float) (s * (0.50f + 0.38f * Math.sin(rad))), paint);
                    }
                    break;
                }
                case ICON_NIGHT_MOON: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.095f);
                    rect.set(s * 0.19f, s * 0.19f, s * 0.81f, s * 0.81f);
                    c.drawArc(rect, 35f, 265f, false, paint);
                    rect.set(s * 0.39f, s * 0.16f, s * 0.84f, s * 0.62f);
                    c.drawArc(rect, 92f, 152f, false, paint);
                    break;
                }
                case ICON_SATELLITE_GLOBE: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.085f);
                    c.drawCircle(s * 0.50f, s * 0.50f, s * 0.32f, paint);
                    rect.set(s * 0.34f, s * 0.18f, s * 0.66f, s * 0.82f);
                    c.drawOval(rect, paint);
                    c.drawLine(s * 0.18f, s * 0.50f, s * 0.82f, s * 0.50f, paint);
                    break;
                }
                case ICON_ZOOM_IN:
                case ICON_ZOOM_OUT: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.115f);
                    c.drawLine(s * 0.24f, s * 0.50f, s * 0.76f, s * 0.50f, paint);
                    if (iconId == ICON_ZOOM_IN) {
                        c.drawLine(s * 0.50f, s * 0.24f, s * 0.50f, s * 0.76f, paint);
                    }
                    break;
                }
                case ICON_STEPS_UP: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.12f);
                    path.reset();
                    path.moveTo(s * 0.24f, s * 0.62f);
                    path.lineTo(s * 0.50f, s * 0.34f);
                    path.lineTo(s * 0.76f, s * 0.62f);
                    c.drawPath(path, paint);
                    break;
                }
                case ICON_RECENTER_ARROW: {
                    paint.setStyle(Paint.Style.FILL);
                    path.reset();
                    path.moveTo(s * 0.50f, s * 0.14f);
                    path.lineTo(s * 0.82f, s * 0.84f);
                    path.lineTo(s * 0.50f, s * 0.68f);
                    path.lineTo(s * 0.18f, s * 0.84f);
                    path.close();
                    c.drawPath(path, paint);
                    break;
                }
                case ICON_ECO_LEAF: {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF188038);
                    path.reset();
                    path.moveTo(s * 0.78f, s * 0.20f);
                    path.cubicTo(s * 0.32f, s * 0.18f, s * 0.20f, s * 0.52f, s * 0.30f, s * 0.72f);
                    path.cubicTo(s * 0.56f, s * 0.84f, s * 0.82f, s * 0.62f, s * 0.78f, s * 0.20f);
                    path.close();
                    c.drawPath(path, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.085f);
                    c.drawLine(s * 0.20f, s * 0.82f, s * 0.56f, s * 0.44f, paint);
                    break;
                }
                case ICON_PIN_RED: {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFFEA4335);
                    float r = s * 0.27f;
                    float cy = s * 0.38f;
                    path.reset();
                    path.moveTo(s * 0.50f, s * 0.88f);
                    path.cubicTo(s * 0.32f, s * 0.66f, s * 0.50f - r, cy + r * 0.45f, s * 0.50f - r, cy);
                    rect.set(s * 0.50f - r, cy - r, s * 0.50f + r, cy + r);
                    path.arcTo(rect, 180f, 180f, false);
                    path.cubicTo(s * 0.50f + r, cy + r * 0.45f, s * 0.68f, s * 0.66f, s * 0.50f, s * 0.88f);
                    path.close();
                    c.drawPath(path, paint);
                    paint.setColor(0xFFB31412);
                    c.drawCircle(s * 0.50f, cy, r * 0.40f, paint);
                    break;
                }
                case ICON_HISTORY_CLOCK: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(s * 0.095f);
                    c.drawCircle(s * 0.50f, s * 0.50f, s * 0.32f, paint);
                    c.drawLine(s * 0.50f, s * 0.32f, s * 0.50f, s * 0.52f, paint);
                    c.drawLine(s * 0.50f, s * 0.52f, s * 0.65f, s * 0.61f, paint);
                    break;
                }
                default:
                    drawTurnGlyph(c, s);
                    break;
            }
        }

        private void drawTurnGlyph(Canvas c, float s) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s * 0.125f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            switch (iconId) {
                case ICON_TURN_STRAIGHT:
                    c.drawLine(s * 0.50f, s * 0.82f, s * 0.50f, s * 0.22f, paint);
                    drawArrowHead(c, s * 0.50f, s * 0.19f, 0f, s);
                    break;
                case ICON_TURN_LEFT:
                case ICON_TURN_RIGHT: {
                    float dir = (iconId == ICON_TURN_LEFT) ? -1f : 1f;
                    path.reset();
                    path.moveTo(s * (0.50f - dir * 0.12f), s * 0.82f);
                    path.lineTo(s * (0.50f - dir * 0.12f), s * 0.44f);
                    path.lineTo(s * (0.50f + dir * 0.26f), s * 0.44f);
                    c.drawPath(path, paint);
                    drawArrowHead(c, s * (0.50f + dir * 0.29f), s * 0.44f, dir * 90f, s);
                    break;
                }
                case ICON_TURN_SLIGHT_LEFT:
                case ICON_TURN_SLIGHT_RIGHT: {
                    float dir = (iconId == ICON_TURN_SLIGHT_LEFT) ? -1f : 1f;
                    path.reset();
                    path.moveTo(s * (0.50f - dir * 0.08f), s * 0.82f);
                    path.lineTo(s * (0.50f - dir * 0.08f), s * 0.52f);
                    path.lineTo(s * (0.50f + dir * 0.20f), s * 0.24f);
                    c.drawPath(path, paint);
                    drawArrowHead(c, s * (0.50f + dir * 0.22f), s * 0.22f, dir * 45f, s);
                    break;
                }
                case ICON_TURN_SHARP_LEFT:
                case ICON_TURN_SHARP_RIGHT: {
                    float dir = (iconId == ICON_TURN_SHARP_LEFT) ? -1f : 1f;
                    path.reset();
                    path.moveTo(s * (0.50f - dir * 0.14f), s * 0.82f);
                    path.lineTo(s * (0.50f - dir * 0.14f), s * 0.34f);
                    path.lineTo(s * (0.50f + dir * 0.24f), s * 0.66f);
                    c.drawPath(path, paint);
                    drawArrowHead(c, s * (0.50f + dir * 0.26f), s * 0.68f, dir * 135f, s);
                    break;
                }
                case ICON_TURN_UTURN_LEFT:
                case ICON_TURN_UTURN_RIGHT: {
                    float dir = (iconId == ICON_TURN_UTURN_RIGHT) ? 1f : -1f;
                    c.drawLine(s * (0.50f - dir * 0.18f), s * 0.82f, s * (0.50f - dir * 0.18f), s * 0.40f, paint);
                    rect.set(s * 0.32f, s * 0.22f, s * 0.68f, s * 0.58f);
                    c.drawArc(rect, 180f, 180f, false, paint);
                    c.drawLine(s * (0.50f + dir * 0.18f), s * 0.40f, s * (0.50f + dir * 0.18f), s * 0.72f, paint);
                    drawArrowHead(c, s * (0.50f + dir * 0.18f), s * 0.76f, 180f, s);
                    break;
                }
                case ICON_TURN_ROUNDABOUT: {
                    c.drawLine(s * 0.50f, s * 0.84f, s * 0.50f, s * 0.64f, paint);
                    c.drawCircle(s * 0.50f, s * 0.45f, s * 0.18f, paint);
                    c.drawLine(s * 0.68f, s * 0.45f, s * 0.80f, s * 0.45f, paint);
                    drawArrowHead(c, s * 0.82f, s * 0.45f, 90f, s);
                    break;
                }
                case ICON_TURN_ARRIVE: {
                    paint.setStyle(Paint.Style.FILL);
                    float r = s * 0.24f;
                    float cy = s * 0.39f;
                    path.reset();
                    path.moveTo(s * 0.50f, s * 0.85f);
                    path.cubicTo(s * 0.33f, s * 0.64f, s * 0.50f - r, cy + r * 0.45f, s * 0.50f - r, cy);
                    rect.set(s * 0.50f - r, cy - r, s * 0.50f + r, cy + r);
                    path.arcTo(rect, 180f, 180f, false);
                    path.cubicTo(s * 0.50f + r, cy + r * 0.45f, s * 0.67f, s * 0.64f, s * 0.50f, s * 0.85f);
                    path.close();
                    c.drawPath(path, paint);
                    paint.setColor(0xFF0B6E4F);
                    c.drawCircle(s * 0.50f, cy, r * 0.38f, paint);
                    break;
                }
            }
        }

        private void drawArrowHead(Canvas c, float tipX, float tipY, float rotDeg, float s) {
            c.save();
            c.translate(tipX, tipY);
            c.rotate(rotDeg);
            path.reset();
            path.moveTo(-s * 0.17f, s * 0.18f);
            path.lineTo(0f, 0f);
            path.lineTo(s * 0.17f, s * 0.18f);
            c.drawPath(path, paint);
            c.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
