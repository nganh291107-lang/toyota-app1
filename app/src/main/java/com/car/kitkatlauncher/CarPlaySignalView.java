package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * Displays honest top-left CarPlay connectivity status:
 * hidden completely when offline, or renders signal bars + Wi-Fi arcs / 5G badge when connected.
 */
public class CarPlaySignalView extends View {

    private int signalBars = 0;
    private boolean wifiConnected = false;
    private boolean cellularConnected = false;
    private int inkColor = 0xFFFFFFFF;
    private int inkDimColor = 0x48FFFFFF;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wifiArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF arcRect = new RectF();

    public CarPlaySignalView(Context context) {
        super(context);
        init();
    }

    public CarPlaySignalView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CarPlaySignalView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.LEFT);
        wifiArcPaint.setStyle(Paint.Style.STROKE);
        wifiArcPaint.setStrokeCap(Paint.Cap.ROUND);
        wifiArcPaint.setColor(inkColor);
    }

    public void setInkColor(int color) {
        this.inkColor = color;
        this.inkDimColor = (color & 0x00FFFFFF) | 0x48000000;
        wifiArcPaint.setColor(color);
        invalidate();
    }

    public static boolean shouldShowIndicator(boolean wifiConnected, boolean cellularConnected, int bars) {
        return (wifiConnected || cellularConnected) && bars > 0;
    }

    public void setStatus(int bars, boolean wifiConnected, boolean remoteReady) {
        setStatus(bars, wifiConnected, false, remoteReady);
    }

    public void setStatus(int bars, boolean wifiConnected, boolean cellularConnected, boolean ignoredRemoteReady) {
        int clamped = (wifiConnected || cellularConnected) ? Math.max(1, Math.min(4, bars)) : 0;
        if (clamped != this.signalBars
                || wifiConnected != this.wifiConnected
                || cellularConnected != this.cellularConnected) {
            this.signalBars = clamped;
            this.wifiConnected = wifiConnected;
            this.cellularConnected = cellularConnected;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!shouldShowIndicator(wifiConnected, cellularConnected, signalBars)) {
            return;
        }
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float dp = getResources().getDisplayMetrics().density;
        float barW = Math.max(2f, 2.4f * dp);
        float gap = Math.max(1.3f, 1.6f * dp);
        float maxH = Math.max(4f, h - 2.2f * dp);
        float totalBarsW = 4f * barW + 3f * gap;
        float bottomY = h - 1.2f * dp;

        if (wifiConnected) {
            float wifiW = 12.5f * dp;
            float iconGap = 4.0f * dp;
            float totalW = totalBarsW + iconGap + wifiW;
            float startX = Math.max(0f, (w - totalW) * 0.5f);
            drawSignalBars(canvas, startX, bottomY, barW, gap, maxH);

            float wx = startX + totalBarsW + iconGap + wifiW * 0.5f;
            float wy = bottomY - 1.2f * dp;
            paint.setColor(inkColor);
            canvas.drawCircle(wx, wy, 1.35f * dp, paint);

            wifiArcPaint.setStrokeWidth(Math.max(1.3f, 1.45f * dp));
            float r1 = 4.1f * dp;
            arcRect.set(wx - r1, wy - r1, wx + r1, wy + r1);
            canvas.drawArc(arcRect, -135f, 90f, false, wifiArcPaint);

            float r2 = 7.4f * dp;
            arcRect.set(wx - r2, wy - r2, wx + r2, wy + r2);
            canvas.drawArc(arcRect, -135f, 90f, false, wifiArcPaint);
        } else {
            textPaint.setTextSize(10.0f * dp);
            String tag = "5G";
            float tagW = textPaint.measureText(tag);
            float labelGap = 3.2f * dp;
            float totalW = totalBarsW + labelGap + tagW;
            float startX = Math.max(0f, (w - totalW) * 0.5f);
            drawSignalBars(canvas, startX, bottomY, barW, gap, maxH);

            textPaint.setColor(inkColor);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float centerY = bottomY - maxH * 0.45f;
            float baseline = centerY - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(tag, startX + totalBarsW + labelGap, baseline, textPaint);
        }
    }

    private void drawSignalBars(Canvas canvas, float startX, float bottomY, float barW, float gap, float maxH) {
        for (int i = 0; i < 4; i++) {
            float frac = 0.34f + (i * 0.22f);
            float bh = maxH * frac;
            float left = startX + i * (barW + gap);
            rect.set(left, bottomY - bh, left + barW, bottomY);
            paint.setColor(i < signalBars ? inkColor : inkDimColor);
            canvas.drawRoundRect(rect, barW * 0.5f, barW * 0.5f, paint);
        }
    }
}
