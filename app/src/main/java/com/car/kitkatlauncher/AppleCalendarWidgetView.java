package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.Calendar;
import java.util.Locale;

/**
 * Compact Apple iOS-style Calendar widget showing today's weekday, date, and current month grid.
 */
public class AppleCalendarWidgetView extends View {

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint weekdayRedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bigDayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint monthHeaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridHeaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridDayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint todayCirclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF cardRect = new RectF();

    private int curYear;
    private int curMonth;
    private int curDay;
    private String weekdayVi = "THỨ HAI";
    private int leadOffset;
    private int maxDays;
    private int numRows;

    public AppleCalendarWidgetView(Context context) {
        super(context);
        init();
    }

    public AppleCalendarWidgetView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public AppleCalendarWidgetView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        bgPaint.setColor(0xFFF9F9FB);
        bgPaint.setStyle(Paint.Style.FILL);

        borderPaint.setColor(0x18000000);
        borderPaint.setStyle(Paint.Style.STROKE);

        weekdayRedPaint.setColor(0xFFFF3B30);
        weekdayRedPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        weekdayRedPaint.setTextAlign(Paint.Align.LEFT);

        bigDayPaint.setColor(0xFF1C1C1E);
        bigDayPaint.setTypeface(Typeface.create("sans-serif-light", Typeface.BOLD));
        bigDayPaint.setTextAlign(Paint.Align.LEFT);

        subTextPaint.setColor(0xFF8E8E93);
        subTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        subTextPaint.setTextAlign(Paint.Align.LEFT);

        monthHeaderPaint.setColor(0xFFFF3B30);
        monthHeaderPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        monthHeaderPaint.setTextAlign(Paint.Align.LEFT);

        gridHeaderPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        gridHeaderPaint.setTextAlign(Paint.Align.CENTER);

        gridDayPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        gridDayPaint.setTextAlign(Paint.Align.CENTER);

        todayCirclePaint.setColor(0xFFFF3B30);
        todayCirclePaint.setStyle(Paint.Style.FILL);

        refreshDate();
    }

    public void refreshDate() {
        Calendar cal = Calendar.getInstance();
        curYear = cal.get(Calendar.YEAR);
        curMonth = cal.get(Calendar.MONTH);
        curDay = cal.get(Calendar.DAY_OF_MONTH);

        switch (cal.get(Calendar.DAY_OF_WEEK)) {
            case Calendar.MONDAY: weekdayVi = "THỨ HAI"; break;
            case Calendar.TUESDAY: weekdayVi = "THỨ BA"; break;
            case Calendar.WEDNESDAY: weekdayVi = "THỨ TƯ"; break;
            case Calendar.THURSDAY: weekdayVi = "THỨ NĂM"; break;
            case Calendar.FRIDAY: weekdayVi = "THỨ SÁU"; break;
            case Calendar.SATURDAY: weekdayVi = "THỨ BẢY"; break;
            default: weekdayVi = "CHỦ NHẬT"; break;
        }

        Calendar first = (Calendar) cal.clone();
        first.set(Calendar.DAY_OF_MONTH, 1);
        int dow = first.get(Calendar.DAY_OF_WEEK);
        leadOffset = (dow == Calendar.SUNDAY) ? 6 : (dow - Calendar.MONDAY);
        maxDays = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        numRows = Math.max(5, (int) Math.ceil((leadOffset + maxDays) / 7.0));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float radius = 14f * d;
        float strokeW = Math.max(1f, 0.8f * d);
        borderPaint.setStrokeWidth(strokeW);

        cardRect.set(strokeW * 0.5f, strokeW * 0.5f, w - strokeW * 0.5f, h - strokeW * 0.5f);
        canvas.drawRoundRect(cardRect, radius, radius, bgPaint);
        canvas.drawRoundRect(cardRect, radius, radius, borderPaint);

        float padX = Math.max(8f * d, w * 0.055f);
        float padY = Math.max(7f * d, h * 0.10f);
        float leftWidth = w * 0.36f;

        // Left column: Red weekday + large black date + subtle subtitle
        float wdSize = Math.max(7.8f * d, Math.min(10.5f * d, h * 0.105f));
        weekdayRedPaint.setTextSize(wdSize);
        canvas.drawText(weekdayVi, padX, padY + wdSize, weekdayRedPaint);

        float bigSize = Math.max(19f * d, Math.min(30f * d, h * 0.31f));
        bigDayPaint.setTextSize(bigSize);
        canvas.drawText(String.valueOf(curDay), padX, padY + wdSize + bigSize * 1.04f, bigDayPaint);

        float subSize = Math.max(7.2f * d, Math.min(9.2f * d, h * 0.09f));
        subTextPaint.setTextSize(subSize);
        String subLabel = leftWidth > 68f * d ? "Không có sự kiện" : String.format(Locale.US, "Thg %d/%d", curMonth + 1, curYear);
        canvas.drawText(subLabel, padX, h - padY, subTextPaint);

        // Right column: Month title + 7-col matrix (T2..CN)
        float gridLeft = padX + leftWidth;
        float gridRight = w - padX * 0.75f;
        float gridW = Math.max(40f, gridRight - gridLeft);
        float colW = gridW / 7f;

        float mSize = Math.max(7.5f * d, Math.min(9.8f * d, h * 0.095f));
        monthHeaderPaint.setTextSize(mSize);
        float topY = padY + mSize;
        canvas.drawText(String.format(Locale.US, "THÁNG %d", curMonth + 1), gridLeft + colW * 0.15f, topY, monthHeaderPaint);

        float colHdrSize = Math.max(6.4f * d, Math.min(8.2f * d, colW * 0.45f));
        gridHeaderPaint.setTextSize(colHdrSize);
        float hdrY = topY + colHdrSize * 1.38f;
        String[] cols = new String[]{"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
        for (int c = 0; c < 7; c++) {
            gridHeaderPaint.setColor(c >= 5 ? 0xFFAEAEB2 : 0xFF1C1C1E);
            canvas.drawText(cols[c], gridLeft + colW * (c + 0.5f), hdrY, gridHeaderPaint);
        }

        float rowsTop = hdrY + Math.max(3f * d, h * 0.045f);
        float rowsBottom = h - padY * 0.72f;
        float rowH = Math.max(8f, (rowsBottom - rowsTop) / numRows);
        float dayTextSize = Math.max(6.5f * d, Math.min(colW * 0.48f, rowH * 0.72f));
        gridDayPaint.setTextSize(dayTextSize);
        Paint.FontMetrics fm = gridDayPaint.getFontMetrics();
        float textCenterOff = -(fm.ascent + fm.descent) * 0.5f;
        float circleR = Math.min(colW, rowH) * 0.45f;

        int dayNum = 1;
        for (int r = 0; r < numRows; r++) {
            float cy = rowsTop + rowH * (r + 0.5f);
            for (int c = 0; c < 7; c++) {
                int slot = r * 7 + c;
                if (slot < leadOffset || dayNum > maxDays) continue;
                int dVal = dayNum++;
                float cx = gridLeft + colW * (c + 0.5f);
                if (dVal == curDay) {
                    canvas.drawCircle(cx, cy, circleR, todayCirclePaint);
                    gridDayPaint.setColor(0xFFFFFFFF);
                } else {
                    gridDayPaint.setColor(c >= 5 ? 0xFF8E8E93 : 0xFF1C1C1E);
                }
                canvas.drawText(String.valueOf(dVal), cx, cy + textCenterOff, gridDayPaint);
            }
        }
    }
}
