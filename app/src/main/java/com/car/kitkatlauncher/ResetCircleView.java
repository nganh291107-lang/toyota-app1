package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Crisp circular cyan reset button matching the telemetry stat cards.
 * Draws a thin cyan ring + counter-clockwise reset arrow cleanly on API 16+.
 */
public class ResetCircleView extends View {

    private static final int CYAN_STROKE = 0xFF54D0A6;
    private static final int CYAN_TINT = 0x1E54D0A6;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF outerCircle = new RectF();
    private final RectF iconArc = new RectF();
    private final Path arrowHead = new Path();

    public ResetCircleView(Context context) {
        super(context);
        init();
    }

    public ResetCircleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ResetCircleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    public void setThemeColor(int accentColor) {
        int tint = (accentColor & 0x00FFFFFF) | 0x24000000;
        fillPaint.setColor(tint);
        strokePaint.setColor(accentColor);
        arrowFillPaint.setColor(accentColor);
        invalidate();
    }

    private void init() {
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(CYAN_TINT);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setColor(CYAN_STROKE);

        arrowFillPaint.setStyle(Paint.Style.FILL);
        arrowFillPaint.setColor(CYAN_STROKE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float availW = getWidth() - getPaddingLeft() - getPaddingRight();
        float availH = getHeight() - getPaddingTop() - getPaddingBottom();
        float dim = Math.min(availW, availH);
        if (dim <= 6f) return;

        float cx = getPaddingLeft() + availW * 0.5f;
        float cy = getPaddingTop() + availH * 0.5f;
        float sw = Math.max(1.3f, dim * 0.082f);
        float outerR = dim * 0.45f - sw * 0.5f;

        outerCircle.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR);
        canvas.drawOval(outerCircle, fillPaint);

        strokePaint.setStrokeWidth(sw);
        canvas.drawOval(outerCircle, strokePaint);

        // Counter-clockwise arc arrow centered inside the cyan ring
        float innerR = outerR * 0.48f;
        float startAngleDeg = -145f;
        iconArc.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);
        strokePaint.setStrokeWidth(Math.max(1.2f, dim * 0.078f));
        canvas.drawArc(iconArc, startAngleDeg, 265f, false, strokePaint);

        // Build arrowhead along exact counter-clockwise tangent at startAngleDeg
        double rad = Math.toRadians(startAngleDeg);
        float rx = (float) Math.cos(rad);
        float ry = (float) Math.sin(rad);
        float tx = ry;   // counter-clockwise unit tangent X
        float ty = -rx;  // counter-clockwise unit tangent Y

        float baseX = cx + rx * innerR;
        float baseY = cy + ry * innerR;
        float tipLen = innerR * 0.75f;
        float wingSpan = innerR * 0.58f;

        arrowHead.reset();
        arrowHead.moveTo(baseX + tx * tipLen, baseY + ty * tipLen);
        arrowHead.lineTo(baseX - rx * wingSpan - tx * (tipLen * 0.25f),
                baseY - ry * wingSpan - ty * (tipLen * 0.25f));
        arrowHead.lineTo(baseX + rx * wingSpan - tx * (tipLen * 0.25f),
                baseY + ry * wingSpan - ty * (tipLen * 0.25f));
        arrowHead.close();
        canvas.drawPath(arrowHead, arrowFillPaint);
    }
}
