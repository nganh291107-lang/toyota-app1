package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * Sleek floating miniature speed dial (used both inside the Map pane and as a
 * draggable cross-app SpeedBubbleService overlay). Shows live speed cleanly
 * without distracting limit badges or threshold alarms. Compatible with API 16+.
 */
public class SpeedBubbleView extends View {

    private static final float START_ANGLE_DEG = 135f;
    private static final float SWEEP_ANGLE_DEG = 270f;
    private static final int TICK_COUNT = 18;
    private static final float MAX_SPEED_KMH = 160f;

    private int speedKmh = 0;
    private boolean crossAppBadge = false;

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outerGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outerRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeArcGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint speedTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint idleDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF outerBounds = new RectF();
    private final RectF innerBounds = new RectF();
    private final Matrix sweepMatrix = new Matrix();

    private float cachedCx = -1f;
    private float cachedRadius = -1f;

    public SpeedBubbleView(Context context) {
        super(context);
        init();
    }

    public SpeedBubbleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SpeedBubbleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.LOLLIPOP) {
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }
        shadowPaint.setColor(0x66000000);

        outerGlowPaint.setStyle(Paint.Style.STROKE);
        outerRimPaint.setStyle(Paint.Style.STROKE);

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setColor(0xFF1A2C50);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);

        activeArcGlowPaint.setStyle(Paint.Style.STROKE);
        activeArcGlowPaint.setStrokeCap(Paint.Cap.ROUND);

        activeArcPaint.setStyle(Paint.Style.STROKE);
        activeArcPaint.setStrokeCap(Paint.Cap.ROUND);

        speedTextPaint.setColor(0xFFFFFFFF);
        speedTextPaint.setTextAlign(Paint.Align.CENTER);
        speedTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        unitTextPaint.setColor(0xFF9AC5F4);
        unitTextPaint.setTextAlign(Paint.Align.CENTER);
        unitTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        idleDotPaint.setStyle(Paint.Style.FILL);
        idleDotPaint.setColor(0xFF1AD5FF);
    }

    public void setSpeedData(int speedKmh, boolean crossAppBadge) {
        int clamped = Math.max(0, Math.min(260, speedKmh));
        if (this.speedKmh == clamped && this.crossAppBadge == crossAppBadge) {
            return;
        }
        this.speedKmh = clamped;
        this.crossAppBadge = crossAppBadge;
        invalidate();
    }

    public int getSpeedKmh() {
        return speedKmh;
    }

    private void ensureShaders(float cx, float cy, float radius, float innerR) {
        if (cachedCx == cx && cachedRadius == radius) {
            return;
        }
        cachedCx = cx;
        cachedRadius = radius;

        RadialGradient bgGrad = new RadialGradient(
                cx, cy - radius * 0.25f, radius * 1.15f,
                new int[]{0xF217284A, 0xF00F172D, 0xF40A0F1E},
                new float[]{0f, 0.65f, 1f},
                Shader.TileMode.CLAMP);
        fillPaint.setShader(bgGrad);

        LinearGradient rimGrad = new LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                new int[]{0xFF28D0FF, 0xFF4788EE, 0xFF8372FF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP);
        outerRimPaint.setShader(rimGrad);
        outerGlowPaint.setShader(rimGrad);

        SweepGradient arcSweep = new SweepGradient(
                cx, cy,
                new int[]{0xFF00DEFF, 0xFF2B8EFF, 0xFF826DFF, 0xFF00DEFF},
                new float[]{0f, 0.38f, 0.78f, 1f});
        sweepMatrix.setRotate(90f, cx, cy);
        arcSweep.setLocalMatrix(sweepMatrix);
        activeArcPaint.setShader(arcSweep);
        activeArcGlowPaint.setShader(arcSweep);
        activeArcGlowPaint.setAlpha(85);
        if (innerR <= 0f) cachedRadius = -1f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 10f || h <= 10f) return;

        float size = Math.min(w, h);
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float radius = size * 0.44f;
        float outerStroke = Math.max(1.4f, radius * 0.042f);
        float innerR = radius * 0.78f;
        float innerStroke = Math.max(2.6f, radius * 0.088f);

        ensureShaders(cx, cy, radius, innerR);

        // 1. Soft drop halo + deep midnight glass disc
        canvas.drawCircle(cx, cy + size * 0.025f, radius + size * 0.03f, shadowPaint);
        canvas.drawCircle(cx, cy, radius, fillPaint);

        // 2. Thin glowing cyan-to-lavender outer ring
        outerBounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
        outerGlowPaint.setStrokeWidth(outerStroke * 2.6f);
        outerGlowPaint.setAlpha(55);
        canvas.drawOval(outerBounds, outerGlowPaint);
        outerRimPaint.setStrokeWidth(outerStroke);
        outerRimPaint.setAlpha(220);
        canvas.drawOval(outerBounds, outerRimPaint);

        // 3. Delicate radial ticks inside the outer ring
        float tickOuterR = radius - outerStroke * 1.6f;
        float tickLen = radius * 0.072f;
        tickPaint.setStrokeWidth(Math.max(1f, radius * 0.026f));
        float fraction = Math.min(1f, speedKmh / MAX_SPEED_KMH);
        float activeEndDeg = START_ANGLE_DEG + SWEEP_ANGLE_DEG * fraction;
        for (int i = 0; i <= TICK_COUNT; i++) {
            float angleDeg = START_ANGLE_DEG + (SWEEP_ANGLE_DEG * i) / TICK_COUNT;
            double rad = Math.toRadians(angleDeg);
            tickPaint.setColor(speedKmh > 0 && angleDeg <= activeEndDeg + 0.5f ? 0xCC42D8FF : 0x778CA8D0);
            float x1 = cx + (float) Math.cos(rad) * tickOuterR;
            float y1 = cy + (float) Math.sin(rad) * tickOuterR;
            float x2 = cx + (float) Math.cos(rad) * (tickOuterR - tickLen);
            float y2 = cy + (float) Math.sin(rad) * (tickOuterR - tickLen);
            canvas.drawLine(x1, y1, x2, y2, tickPaint);
        }

        // 4. Inner 270-degree horseshoe track + smooth speed progress arc
        innerBounds.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);
        trackPaint.setStrokeWidth(innerStroke);
        canvas.drawArc(innerBounds, START_ANGLE_DEG, SWEEP_ANGLE_DEG, false, trackPaint);

        if (speedKmh > 0) {
            float sweep = Math.max(8f, SWEEP_ANGLE_DEG * fraction);
            activeArcGlowPaint.setStrokeWidth(innerStroke * 2.0f);
            canvas.drawArc(innerBounds, START_ANGLE_DEG, sweep, false, activeArcGlowPaint);
            activeArcPaint.setStrokeWidth(innerStroke);
            canvas.drawArc(innerBounds, START_ANGLE_DEG, sweep, false, activeArcPaint);
        } else {
            // Subtle cyan start dot at 135 deg so idle gauge looks alive without a cluttering full ring
            double startRad = Math.toRadians(START_ANGLE_DEG);
            canvas.drawCircle(
                    cx + (float) Math.cos(startRad) * innerR,
                    cy + (float) Math.sin(startRad) * innerR,
                    innerStroke * 0.52f,
                    idleDotPaint);
        }

        // 5. Crisp white digital speed + "K M / H" label
        String txt = String.valueOf(speedKmh);
        speedTextPaint.setTextSize(txt.length() >= 3 ? radius * 0.62f : radius * 0.74f);
        Paint.FontMetrics fm = speedTextPaint.getFontMetrics();
        float baseY = cy - radius * 0.05f - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(txt, cx, baseY, speedTextPaint);

        unitTextPaint.setTextSize(Math.max(7f, radius * 0.21f));
        canvas.drawText(crossAppBadge ? "K M / H" : "K M / H", cx, cy + radius * 0.47f, unitTextPaint);
    }
}
