package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * Dual-badge CarPlay / Google Maps speed HUD cluster (API 16+):
 *  - LEFT badge: official Vietnam/EU speed-limit sign (white circle, thick crimson ring,
 *    bold limit number or "--" when unknown, plus crimson/amber warning glow when overspeeding).
 *  - RIGHT badge: sleek frosted CarPlay speedometer badge with bold current speed, "km/h",
 *    subtle perimeter ticks, and dynamic progress arc.
 */
public class SpeedSignGaugeView extends View {

    private int speedKmh = 0;
    private int speedLimitKmh = 0; // 0 = unknown ("--")
    private boolean darkTheme = false;

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint overspeedGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint signBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint signRedRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint signTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint dialBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dialRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint speedNumPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint speedUnitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();

    private float lastDialR = -1f;
    private float lastDialCx = -1f;
    private float lastDialCy = -1f;
    private boolean lastDark = false;
    private boolean lastLightDial = false;

    private float lastGlowR = -1f;
    private float lastGlowCx = -1f;
    private float lastGlowCy = -1f;

    private boolean lightDial = false;
    private int rimActiveColor = 0xFF38BDF8;
    private int rimGlowColor = 0xFF38BDF8;
    private int tickOffColor = 0x4594A3B8;
    private int dialBorderColor = 0x38FFFFFF;

    public SpeedSignGaugeView(Context context) {
        super(context);
        init();
    }

    public SpeedSignGaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SpeedSignGaugeView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(0x48000000);

        overspeedGlowPaint.setStyle(Paint.Style.FILL);

        signBgPaint.setStyle(Paint.Style.FILL);
        signBgPaint.setColor(0xFFFFFFFF);

        signRedRimPaint.setStyle(Paint.Style.STROKE);
        signRedRimPaint.setColor(0xFFE11D48);

        signTextPaint.setColor(0xFF111827);
        signTextPaint.setTextAlign(Paint.Align.CENTER);
        signTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        dialBgPaint.setStyle(Paint.Style.FILL);

        dialRimPaint.setStyle(Paint.Style.STROKE);

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);

        trackArcPaint.setStyle(Paint.Style.STROKE);
        trackArcPaint.setStrokeCap(Paint.Cap.ROUND);

        activeArcPaint.setStyle(Paint.Style.STROKE);
        activeArcPaint.setStrokeCap(Paint.Cap.ROUND);

        speedNumPaint.setColor(0xFFFFFFFF);
        speedNumPaint.setTextAlign(Paint.Align.CENTER);
        speedNumPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        speedUnitPaint.setColor(0xCCCBD5E1);
        speedUnitPaint.setTextAlign(Paint.Align.CENTER);
        speedUnitPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
    }

    public void setTelemetry(int speedKmh, int limitKmh, boolean darkTheme) {
        int spd = Math.max(0, Math.min(260, speedKmh));
        int lim = Math.max(0, Math.min(180, limitKmh));
        if (this.speedKmh == spd && this.speedLimitKmh == lim && this.darkTheme == darkTheme) {
            return;
        }
        this.speedKmh = spd;
        this.speedLimitKmh = lim;
        this.darkTheme = darkTheme;
        invalidate();
    }

    public int getSpeedKmh() {
        return speedKmh;
    }

    public int getSpeedLimitKmh() {
        return speedLimitKmh;
    }

    public void setThemeSpec(CockpitThemeEngine.ThemeSpec spec, boolean mapDark) {
        if (spec == null) return;
        boolean nextLight = spec.isLight && !mapDark;
        int nextRimActive = spec.gaugeRim1;
        int nextRimGlow = spec.gaugeRim2;
        int nextTickOff = nextLight ? 0x4464748B : 0x40FFFFFF;
        int nextBorder = nextLight ? 0x3A0F172A : 0x38FFFFFF;
        if (this.lightDial != nextLight
                || this.rimActiveColor != nextRimActive
                || this.rimGlowColor != nextRimGlow
                || this.tickOffColor != nextTickOff
                || this.dialBorderColor != nextBorder) {
            this.lightDial = nextLight;
            this.rimActiveColor = nextRimActive;
            this.rimGlowColor = nextRimGlow;
            this.tickOffColor = nextTickOff;
            this.dialBorderColor = nextBorder;
            this.lastDialR = -1f;
            invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float d = getResources().getDisplayMetrics().density;
        int prefH = Math.round(54f * d);
        int prefW = Math.round(112f * d);
        float aspect = 112f / 54f;

        int wMode = MeasureSpec.getMode(widthMeasureSpec);
        int wSize = MeasureSpec.getSize(widthMeasureSpec);
        int hMode = MeasureSpec.getMode(heightMeasureSpec);
        int hSize = MeasureSpec.getSize(heightMeasureSpec);

        int measuredH;
        if (hMode == MeasureSpec.EXACTLY) {
            measuredH = hSize;
        } else if (hMode == MeasureSpec.AT_MOST) {
            measuredH = Math.min(prefH, hSize);
        } else {
            measuredH = prefH;
        }

        int targetW = (hMode == MeasureSpec.EXACTLY || hMode == MeasureSpec.AT_MOST)
                ? Math.round(measuredH * aspect)
                : prefW;
        int measuredW;
        if (wMode == MeasureSpec.EXACTLY) {
            measuredW = wSize;
        } else if (wMode == MeasureSpec.AT_MOST) {
            measuredW = Math.min(targetW, wSize);
            if (hMode != MeasureSpec.EXACTLY && measuredW > 0 && measuredW < targetW) {
                int scaledH = Math.round(measuredW / aspect);
                measuredH = Math.min(measuredH, Math.max(Math.round(28f * d), scaledH));
            }
        } else {
            measuredW = targetW;
        }
        setMeasuredDimension(Math.max(1, measuredW), Math.max(1, measuredH));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float pad = Math.max(1.5f * d, Math.min(4.2f * d, Math.min(w, h) * 0.08f));
        float gap = Math.max(2.0f * d, Math.min(5.0f * d, w * 0.045f));

        float maxRByW = (w - 2f * pad - gap) * 0.25f;
        float maxRByH = (h - 2f * pad) * 0.5f;
        float badgeR = Math.max(6f, Math.min(maxRByW, maxRByH));

        float centerX = w * 0.5f;
        float cy = h * 0.5f;
        float signCx = centerX - gap * 0.5f - badgeR;
        float dialCx = centerX + gap * 0.5f + badgeR;

        boolean overspeed = speedLimitKmh > 0 && speedKmh > speedLimitKmh;

        // 1) LEFT BADGE: Official circular speed limit sign
        if (overspeed) {
            float glowOuterR = badgeR + Math.min(pad, 4.5f * d);
            if (Math.abs(lastGlowR - glowOuterR) > 0.5f
                    || Math.abs(lastGlowCx - signCx) > 0.5f
                    || Math.abs(lastGlowCy - cy) > 0.5f) {
                lastGlowR = glowOuterR;
                lastGlowCx = signCx;
                lastGlowCy = cy;
                overspeedGlowPaint.setShader(new RadialGradient(
                        signCx, cy, glowOuterR,
                        new int[]{0xE0EF4444, 0xA0F59E0B, 0x00EF4444},
                        new float[]{0.68f, 0.85f, 1.0f},
                        Shader.TileMode.CLAMP));
            }
            canvas.drawCircle(signCx, cy, glowOuterR, overspeedGlowPaint);
        }

        // Subtle drop shadow + pure white sign background
        canvas.drawCircle(signCx, cy + 1.4f * d, badgeR + 0.6f * d, shadowPaint);
        canvas.drawCircle(signCx, cy, Math.max(1f, badgeR - 0.3f * d), signBgPaint);

        // Thick crimson-red official ring
        float ringW = Math.max(2.0f * d, badgeR * 0.20f);
        signRedRimPaint.setStrokeWidth(ringW);
        signRedRimPaint.setColor(overspeed ? 0xFFEF4444 : 0xFFE11D48);
        canvas.drawCircle(signCx, cy, Math.max(1f, badgeR - ringW * 0.5f), signRedRimPaint);

        // Centered limit value or "--" when unknown
        String limitText = speedLimitKmh > 0 ? String.valueOf(speedLimitKmh) : "--";
        float limitTextScale = speedLimitKmh >= 100 ? 0.66f : (speedLimitKmh > 0 ? 0.82f : 0.78f);
        signTextPaint.setColor(speedLimitKmh > 0 ? 0xFF111827 : 0xFF94A3B8);
        signTextPaint.setTextSize(badgeR * limitTextScale);
        Paint.FontMetrics signFm = signTextPaint.getFontMetrics();
        float signBaseline = cy - (signFm.ascent + signFm.descent) * 0.5f;
        canvas.drawText(limitText, signCx, signBaseline, signTextPaint);

        // 2) RIGHT BADGE: Sleek frosted CarPlay speed badge
        if (Math.abs(lastDialR - badgeR) > 0.5f
                || Math.abs(lastDialCx - dialCx) > 0.5f
                || Math.abs(lastDialCy - cy) > 0.5f
                || lastDark != darkTheme
                || lastLightDial != lightDial) {
            lastDialR = badgeR;
            lastDialCx = dialCx;
            lastDialCy = cy;
            lastDark = darkTheme;
            lastLightDial = lightDial;
            int[] gradColors = lightDial
                    ? new int[]{0xFAFFFFFF, 0xF5F1F5F9, 0xF2E2E8F0}
                    : new int[]{0xEB222938, 0xF2141923, 0xF80B0F17};
            dialBgPaint.setShader(new RadialGradient(
                    dialCx, cy - badgeR * 0.22f, badgeR * 1.15f,
                    gradColors,
                    new float[]{0f, 0.58f, 1f},
                    Shader.TileMode.CLAMP));
        }

        canvas.drawCircle(dialCx, cy + 1.4f * d, badgeR + 0.6f * d, shadowPaint);
        canvas.drawCircle(dialCx, cy, badgeR, dialBgPaint);

        float rimW = Math.max(1.0f, 1.2f * d);
        dialRimPaint.setStrokeWidth(rimW);
        dialRimPaint.setColor(overspeed ? 0xCCEF4444 : dialBorderColor);
        canvas.drawCircle(dialCx, cy, Math.max(1f, badgeR - rimW * 0.5f), dialRimPaint);

        // Perimeter track + subtle ticks + progress arc
        float arcR = Math.max(2f, badgeR - 3.0f * d);
        arcRect.set(dialCx - arcR, cy - arcR, dialCx + arcR, cy + arcR);
        float arcStroke = Math.max(1.2f, Math.min(2.2f * d, badgeR * 0.10f));

        trackArcPaint.setStrokeWidth(arcStroke);
        trackArcPaint.setColor(tickOffColor);
        canvas.drawArc(arcRect, 135f, 270f, false, trackArcPaint);

        if (badgeR >= 14f * d) {
            float tickOuter = badgeR - 2.0f * d;
            float tickInner = badgeR - 3.9f * d;
            tickPaint.setStrokeWidth(Math.max(0.8f, 0.9f * d));
            for (int i = 0; i <= 12; i++) {
                float deg = 135f + (270f * i / 12f);
                double rad = Math.toRadians(deg);
                float cos = (float) Math.cos(rad);
                float sin = (float) Math.sin(rad);
                boolean lit = (speedKmh / 140f) * 12f >= i && speedKmh > 0;
                tickPaint.setColor(lit ? (overspeed ? 0xFFEF4444 : rimActiveColor) : tickOffColor);
                canvas.drawLine(dialCx + tickInner * cos, cy + tickInner * sin,
                        dialCx + tickOuter * cos, cy + tickOuter * sin, tickPaint);
            }
        }

        if (speedKmh > 0) {
            float sweep = Math.min(270f, (speedKmh / 140f) * 270f);
            activeArcPaint.setStrokeWidth(arcStroke);
            activeArcPaint.setColor(overspeed ? 0xFFEF4444 : rimGlowColor);
            canvas.drawArc(arcRect, 135f, sweep, false, activeArcPaint);
        }

        // Bold current speed + "km/h" below
        float numScale = speedKmh >= 100 ? 0.64f : 0.74f;
        speedNumPaint.setColor(overspeed ? 0xFFFCA5A5 : (lightDial ? 0xFF0F172A : 0xFFFFFFFF));
        speedNumPaint.setTextSize(badgeR * numScale);
        Paint.FontMetrics numFm = speedNumPaint.getFontMetrics();
        float numCenterY = cy - badgeR * 0.10f;
        float numBaseline = numCenterY - (numFm.ascent + numFm.descent) * 0.5f;
        canvas.drawText(String.valueOf(speedKmh), dialCx, numBaseline, speedNumPaint);

        speedUnitPaint.setColor(lightDial ? 0xAA475569 : 0xCCCBD5E1);
        speedUnitPaint.setTextSize(badgeR * 0.27f);
        Paint.FontMetrics unitFm = speedUnitPaint.getFontMetrics();
        float unitCenterY = cy + badgeR * 0.38f;
        float unitBaseline = unitCenterY - (unitFm.ascent + unitFm.descent) * 0.5f;
        canvas.drawText("km/h", dialCx, unitBaseline, speedUnitPaint);
    }
}
