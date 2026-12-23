package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Floating left-edge Virtual Navigation Bar (collapsed pull pill + 6-button bar):
 * 0: Back, 1: Home, 2: Recents, 3: Volume+, 4: Volume-, 5: Collapse.
 * Compatible down to Android 4.1 (API 16).
 */
public class VirtualNavBarView extends View {

    public static final int SLOT_COUNT = 6;
    public static final int SLOT_BACK = 0;
    public static final int SLOT_HOME = 1;
    public static final int SLOT_RECENTS = 2;
    public static final int SLOT_VOL_UP = 3;
    public static final int SLOT_VOL_DOWN = 4;
    public static final int SLOT_COLLAPSE = 5;

    private boolean expanded = false;
    private int pressedSlot = -1;

    private final Paint handleFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint panelFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint panelBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path shapePath = new Path();
    private final Path iconPath = new Path();
    private final RectF rect = new RectF();

    public VirtualNavBarView(Context context) {
        super(context);
        init();
    }

    public VirtualNavBarView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public VirtualNavBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        handleFillPaint.setStyle(Paint.Style.FILL);
        handleFillPaint.setColor(0xBC9FB2C9);

        handleBorderPaint.setStyle(Paint.Style.STROKE);
        handleBorderPaint.setColor(0x66FFFFFF);

        panelFillPaint.setStyle(Paint.Style.FILL);
        panelFillPaint.setColor(0xEB10182A);

        panelBorderPaint.setStyle(Paint.Style.STROKE);
        panelBorderPaint.setColor(0x36FFFFFF);

        pressedPaint.setStyle(Paint.Style.FILL);
        pressedPaint.setColor(0x2864D2FF);

        iconStrokePaint.setStyle(Paint.Style.STROKE);
        iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        iconStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        iconStrokePaint.setColor(0xFFFFFFFF);

        iconFillPaint.setStyle(Paint.Style.FILL);
        iconFillPaint.setColor(0xFFFFFFFF);
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void setExpanded(boolean expanded) {
        if (this.expanded == expanded) return;
        this.expanded = expanded;
        this.pressedSlot = -1;
        requestLayout();
        invalidate();
    }

    public void setPressedSlot(int slot) {
        if (this.pressedSlot == slot) return;
        this.pressedSlot = slot;
        invalidate();
    }

    public int hitTestSlot(float y) {
        if (!expanded || getHeight() <= 0) return -1;
        float slotH = getHeight() / (float) SLOT_COUNT;
        int idx = (int) (y / slotH);
        return Math.max(0, Math.min(SLOT_COUNT - 1, idx));
    }

    public int getCollapsedWidthPx() {
        return CarPlayIcons.dp(getContext(), 15);
    }

    public int getCollapsedHeightPx() {
        return CarPlayIcons.dp(getContext(), 88);
    }

    public int getExpandedWidthPx() {
        return CarPlayIcons.dp(getContext(), 64);
    }

    public int getExpandedHeightPx() {
        return CarPlayIcons.dp(getContext(), 336);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = expanded ? getExpandedWidthPx() : getCollapsedWidthPx();
        int h = expanded ? getExpandedHeightPx() : getCollapsedHeightPx();
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 4f || h <= 4f) return;

        float d = getResources().getDisplayMetrics().density;

        if (!expanded) {
            float r = w * 0.85f;
            shapePath.reset();
            rect.set(0f, 0.5f * d, w - 0.8f * d, h - 0.5f * d);
            float[] radii = {0f, 0f, r, r, r, r, 0f, 0f};
            shapePath.addRoundRect(rect, radii, Path.Direction.CW);
            canvas.drawPath(shapePath, handleFillPaint);
            handleBorderPaint.setStrokeWidth(Math.max(1f, d));
            canvas.drawPath(shapePath, handleBorderPaint);
            return;
        }

        float cornerR = 16f * d;
        shapePath.reset();
        rect.set(0f, 0.8f * d, w - 0.8f * d, h - 0.8f * d);
        float[] panelRadii = {0f, 0f, cornerR, cornerR, cornerR, cornerR, 0f, 0f};
        shapePath.addRoundRect(rect, panelRadii, Path.Direction.CW);
        canvas.drawPath(shapePath, panelFillPaint);
        panelBorderPaint.setStrokeWidth(Math.max(1f, d));
        canvas.drawPath(shapePath, panelBorderPaint);

        float slotH = h / SLOT_COUNT;
        if (pressedSlot >= 0 && pressedSlot < SLOT_COUNT) {
            float top = pressedSlot * slotH + 3f * d;
            float bot = (pressedSlot + 1) * slotH - 3f * d;
            rect.set(5f * d, top, w - 6f * d, bot);
            canvas.drawRoundRect(rect, 11f * d, 11f * d, pressedPaint);
        }

        iconStrokePaint.setStrokeWidth(Math.max(1.8f, 2.2f * d));
        float cx = w * 0.5f - 0.5f * d;
        float s = Math.min(w, slotH) * 0.22f;

        for (int i = 0; i < SLOT_COUNT; i++) {
            float cy = slotH * (i + 0.5f);
            drawSlotIcon(canvas, i, cx, cy, s);
        }
    }

    private void drawSlotIcon(Canvas canvas, int slot, float cx, float cy, float s) {
        switch (slot) {
            case SLOT_BACK: {
                // U-turn back arrow matching reference icon
                float r = s * 0.68f;
                iconPath.reset();
                iconPath.moveTo(cx - s * 0.95f, cy - s * 0.22f);
                iconPath.lineTo(cx + s * 0.30f, cy - s * 0.22f);
                rect.set(cx + s * 0.30f - r, cy - s * 0.22f, cx + s * 0.30f + r, cy - s * 0.22f + r * 2f);
                iconPath.arcTo(rect, -90f, 180f);
                iconPath.lineTo(cx - s * 0.55f, cy - s * 0.22f + r * 2f);
                canvas.drawPath(iconPath, iconStrokePaint);
                // Arrowhead top-left pointing left
                iconPath.reset();
                iconPath.moveTo(cx - s * 0.50f, cy - s * 0.68f);
                iconPath.lineTo(cx - s * 1.02f, cy - s * 0.22f);
                iconPath.lineTo(cx - s * 0.50f, cy + s * 0.24f);
                canvas.drawPath(iconPath, iconStrokePaint);
                break;
            }
            case SLOT_HOME: {
                iconPath.reset();
                iconPath.moveTo(cx - s * 1.0f, cy - s * 0.05f);
                iconPath.lineTo(cx, cy - s * 0.98f);
                iconPath.lineTo(cx + s * 1.0f, cy - s * 0.05f);
                canvas.drawPath(iconPath, iconStrokePaint);
                iconPath.reset();
                iconPath.moveTo(cx - s * 0.72f, cy - s * 0.12f);
                iconPath.lineTo(cx - s * 0.72f, cy + s * 0.90f);
                iconPath.lineTo(cx - s * 0.24f, cy + s * 0.90f);
                iconPath.lineTo(cx - s * 0.24f, cy + s * 0.25f);
                iconPath.lineTo(cx + s * 0.24f, cy + s * 0.25f);
                iconPath.lineTo(cx + s * 0.24f, cy + s * 0.90f);
                iconPath.lineTo(cx + s * 0.72f, cy + s * 0.90f);
                iconPath.lineTo(cx + s * 0.72f, cy - s * 0.12f);
                canvas.drawPath(iconPath, iconStrokePaint);
                break;
            }
            case SLOT_RECENTS: {
                float d = s * 0.18f;
                rect.set(cx - s * 0.90f, cy - s * 0.48f, cx + s * 0.44f, cy + s * 0.86f);
                canvas.drawRoundRect(rect, s * 0.22f, s * 0.22f, iconStrokePaint);
                // Top-right overlapping frame corner
                iconPath.reset();
                iconPath.moveTo(cx - s * 0.42f, cy - s * 0.65f);
                iconPath.lineTo(cx - s * 0.42f, cy - s * 0.86f);
                iconPath.lineTo(cx + s * 0.86f, cy - s * 0.86f);
                iconPath.lineTo(cx + s * 0.86f, cy + s * 0.42f);
                iconPath.lineTo(cx + s * 0.65f + d * 0.2f, cy + s * 0.42f);
                canvas.drawPath(iconPath, iconStrokePaint);
                break;
            }
            case SLOT_VOL_UP:
            case SLOT_VOL_DOWN: {
                // Speaker cone on left
                iconPath.reset();
                iconPath.moveTo(cx - s * 1.05f, cy - s * 0.34f);
                iconPath.lineTo(cx - s * 0.60f, cy - s * 0.34f);
                iconPath.lineTo(cx - s * 0.12f, cy - s * 0.82f);
                iconPath.lineTo(cx - s * 0.12f, cy + s * 0.82f);
                iconPath.lineTo(cx - s * 0.60f, cy + s * 0.34f);
                iconPath.lineTo(cx - s * 1.05f, cy + s * 0.34f);
                iconPath.close();
                canvas.drawPath(iconPath, iconFillPaint);

                // Plus or Minus sign on right
                float px = cx + s * 0.56f;
                float pr = s * 0.42f;
                canvas.drawLine(px - pr, cy, px + pr, cy, iconStrokePaint);
                if (slot == SLOT_VOL_UP) {
                    canvas.drawLine(px, cy - pr, px, cy + pr, iconStrokePaint);
                }
                break;
            }
            case SLOT_COLLAPSE: {
                iconPath.reset();
                iconPath.moveTo(cx + s * 0.38f, cy - s * 0.72f);
                iconPath.lineTo(cx - s * 0.42f, cy);
                iconPath.lineTo(cx + s * 0.38f, cy + s * 0.72f);
                canvas.drawPath(iconPath, iconStrokePaint);
                break;
            }
        }
    }
}
