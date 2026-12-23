package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;

/**
 * Comb-masked studio audio waveform inspired by Overtone & SoundCloud track feeds.
 * Supports two styles:
 * - STYLE_SYMMETRIC: compact capsule bars around midline (default, used in Now Playing card)
 * - STYLE_SOUNDCLOUD: dense crisp vertical bars with bright upper wave + dim lower reflection
 * Compatible down to Android 4.1 (API 16).
 */
public class OvertoneWaveformView extends View {

    public static final int STYLE_SYMMETRIC = 0;
    public static final int STYLE_SOUNDCLOUD = 1;

    public interface OnSeekListener {
        void onSeekPermille(int permille);
    }

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /**
     * Các cột sóng, mỗi cột 4 số (x1, y1, x2, y2) để vẽ một lượt bằng drawLines. Trước đây mỗi cột là một hình bo góc
     * riêng; trên Android 4.x mỗi kích thước hình như vậy phải dựng một ảnh nhỏ, vài trăm cột là khựng màn hình.
     */
    private float[] upperBars = new float[0];
    private float[] lowerBars = new float[0];
    private float barWidthPx;
    private float barsLeft;
    private float barsSpan;
    private int barsKeyW = -1;
    private int barsKeyH = -1;
    private int barsKeySeed;
    private int barsKeyStyle = -1;

    private int waveformStyle = STYLE_SYMMETRIC;
    private int seedHash = 0x4F564552;
    private int progressPermille = 0;
    private boolean activeTrack = false;

    // Symmetric style colors
    private int playedColor = 0x80FFFFFF;
    private int restColor = 0x33FFFFFF;
    private int activePlayedColor = 0xEBFFFFFF;
    private int activeRestColor = 0x42FFFFFF;

    // SoundCloud style colors (crisp light-gray idle, vibrant #FF5500 active played + dim reflection)
    private int scActiveUpperPlayed = 0xFFFF5500;
    private int scActiveLowerPlayed = 0xFF993608;
    private int scActiveUpperRest = 0xFFD4D7DD;
    private int scActiveLowerRest = 0xFF63676F;
    private int scIdleUpper = 0xFFC4C8CE;
    private int scIdleLower = 0xFF5A5E66;

    private OnSeekListener seekListener;
    private float touchDownX;
    private float touchDownY;
    private boolean touchDragging;
    private int touchSlopPx = -1;

    public OvertoneWaveformView(Context context) {
        super(context);
        init(context);
    }

    public OvertoneWaveformView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public OvertoneWaveformView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        barPaint.setStyle(Paint.Style.STROKE);
        if (context != null) {
            touchSlopPx = ViewConfiguration.get(context).getScaledTouchSlop();
        }
        if (touchSlopPx <= 0) {
            touchSlopPx = 12;
        }
    }

    public void setWaveformStyle(int style) {
        int normalized = (style == STYLE_SOUNDCLOUD) ? STYLE_SOUNDCLOUD : STYLE_SYMMETRIC;
        if (this.waveformStyle != normalized) {
            this.waveformStyle = normalized;
            invalidate();
        }
    }

    public int getWaveformStyle() {
        return waveformStyle;
    }

    public void setOnSeekListener(OnSeekListener listener) {
        this.seekListener = listener;
    }

    public void setTrackSeed(String seedText) {
        int next = (seedText != null && !seedText.isEmpty()) ? seedText.hashCode() : 0x4F564552;
        if (next == 0) next = 0x1A2B3C4D;
        if (this.seedHash != next) {
            this.seedHash = next;
            invalidate();
        }
    }

    public void setProgressPermille(int permille) {
        int clamped = Math.max(0, Math.min(1000, permille));
        if (this.progressPermille != clamped) {
            this.progressPermille = clamped;
            invalidate();
        }
    }

    public int getProgressPermille() {
        return progressPermille;
    }

    public void setActiveTrack(boolean active) {
        if (this.activeTrack != active) {
            this.activeTrack = active;
            invalidate();
        }
    }

    public boolean isActiveTrack() {
        return activeTrack;
    }

    public void setMintTintActive(boolean mintActive) {
        if (mintActive) {
            activePlayedColor = 0xFF54D0A6;
            activeRestColor = 0x38FFFFFF;
        } else {
            activePlayedColor = 0xEBFFFFFF;
            activeRestColor = 0x42FFFFFF;
        }
        invalidate();
    }

    public void setThemeColors(int activePlayed, int activeRest, int idlePlayed, int idleRest) {
        if (activePlayedColor == activePlayed && activeRestColor == activeRest
                && playedColor == idlePlayed && restColor == idleRest) {
            return;
        }
        this.activePlayedColor = activePlayed;
        this.activeRestColor = activeRest;
        this.playedColor = idlePlayed;
        this.restColor = idleRest;
        invalidate();
    }

    public void setSoundCloudColors(int activeUpperPlayed, int activeLowerPlayed, int restUpper, int restLower) {
        if (scActiveUpperPlayed == activeUpperPlayed && scActiveLowerPlayed == activeLowerPlayed
                && scActiveUpperRest == restUpper && scActiveLowerRest == restLower
                && scIdleUpper == restUpper && scIdleLower == restLower) {
            return;
        }
        this.scActiveUpperPlayed = activeUpperPlayed;
        this.scActiveLowerPlayed = activeLowerPlayed;
        this.scActiveUpperRest = restUpper;
        this.scActiveLowerRest = restLower;
        this.scIdleUpper = restUpper;
        this.scIdleLower = restLower;
        invalidate();
    }

    /** Pure deterministic SoundCloud bar amplitude [0.18..1.0] for bar i of count. */
    public static float computeSoundCloudBarNorm(int index, int count, int seedHash) {
        double t = index / (double) Math.max(1, count - 1);
        double p1 = ((seedHash & 0xFF) / 255.0) * Math.PI * 2.0;
        double p2 = (((seedHash >> 8) & 0xFF) / 255.0) * Math.PI * 2.0;
        double p3 = (((seedHash >> 16) & 0xFF) / 255.0) * Math.PI * 2.0;

        // Macro phrase contour (gentle edge soften so feed fills edge-to-edge like SoundCloud)
        double edge = 0.82 + 0.18 * Math.sin(Math.PI * Math.min(1.0, Math.max(0.0, t)));
        double macro = 0.62
                + 0.18 * Math.sin(t * 7.5 + p1)
                + 0.12 * Math.cos(t * 17.0 + p2)
                + 0.08 * Math.sin(t * 31.0 + p3);

        // High-frequency bar-to-bar transient hash so adjacent bars feel energetic & organic
        int h = seedHash ^ (index * 0x45D9F3B);
        h = (h ^ (h >>> 16)) * 0x45D9F3B;
        h = (h ^ (h >>> 16));
        double jitter = ((h & 0x3FF) / 1023.0); // 0..1
        double micro = 0.48 + 0.52 * jitter;

        double val = edge * macro * micro * 1.18;
        return (float) Math.max(0.18, Math.min(1.0, val));
    }

    /** Maps a touch X coordinate inside this view's width to [0..1000] permille. */
    public static int mapTouchXToPermille(float touchX, int paddingLeft, int contentWidth) {
        if (contentWidth <= 0) return 0;
        float rel = (touchX - paddingLeft) / (float) contentWidth;
        return Math.max(0, Math.min(1000, Math.round(rel * 1000f)));
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (seekListener == null || !activeTrack) {
            return super.onTouchEvent(event);
        }
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                touchDownX = x;
                touchDownY = y;
                touchDragging = false;
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = Math.abs(x - touchDownX);
                float dy = Math.abs(y - touchDownY);
                if (!touchDragging) {
                    if (dy > touchSlopPx && dy > dx) {
                        ViewParent p = getParent();
                        if (p != null) p.requestDisallowInterceptTouchEvent(false);
                        return false;
                    }
                    if (dx > touchSlopPx && dx >= dy) {
                        touchDragging = true;
                        ViewParent p = getParent();
                        if (p != null) p.requestDisallowInterceptTouchEvent(true);
                    }
                }
                if (touchDragging) {
                    int contentW = getWidth() - getPaddingLeft() - getPaddingRight();
                    setProgressPermille(mapTouchXToPermille(x, getPaddingLeft(), contentW));
                    return true;
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(false);
                float dx = Math.abs(x - touchDownX);
                float dy = Math.abs(y - touchDownY);
                boolean wasTap = dx <= touchSlopPx && dy <= touchSlopPx;
                if (touchDragging || wasTap) {
                    int contentW = getWidth() - getPaddingLeft() - getPaddingRight();
                    int permille = mapTouchXToPermille(x, getPaddingLeft(), contentW);
                    setProgressPermille(permille);
                    if (seekListener != null) {
                        seekListener.onSeekPermille(permille);
                    }
                    if (wasTap) {
                        performClick();
                    }
                }
                touchDragging = false;
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(false);
                touchDragging = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth() - getPaddingLeft() - getPaddingRight();
        int h = getHeight() - getPaddingTop() - getPaddingBottom();
        if (w <= 8 || h <= 6) return;

        if (w != barsKeyW || h != barsKeyH || seedHash != barsKeySeed || waveformStyle != barsKeyStyle) {
            barsKeyW = w;
            barsKeyH = h;
            barsKeySeed = seedHash;
            barsKeyStyle = waveformStyle;
            if (waveformStyle == STYLE_SOUNDCLOUD) {
                layoutSoundCloudBars(w, h);
            } else {
                layoutSymmetricBars(w, h);
            }
        }
        barPaint.setStrokeWidth(barWidthPx);
        float splitX = barsLeft + barsSpan * (progressPermille / 1000f);
        if (waveformStyle == STYLE_SOUNDCLOUD) {
            int played = activeTrack && progressPermille > 0 ? countBarsBefore(splitX) : 0;
            drawBars(canvas, upperBars, played, scActiveUpperPlayed, activeTrack ? scActiveUpperRest : scIdleUpper);
            drawBars(canvas, lowerBars, played, scActiveLowerPlayed, activeTrack ? scActiveLowerRest : scIdleLower);
        } else {
            drawBars(canvas, upperBars, countBarsBefore(splitX),
                    activeTrack ? activePlayedColor : playedColor, activeTrack ? activeRestColor : restColor);
        }
    }

    private int countBarsBefore(float splitX) {
        int count = 0;
        while (count * 4 < upperBars.length && upperBars[count * 4] - barWidthPx * 0.5f < splitX) count++;
        return count;
    }

    private void drawBars(Canvas canvas, float[] bars, int playedCount, int playedColorArgb, int restColorArgb) {
        if (playedCount > 0) {
            barPaint.setColor(playedColorArgb);
            canvas.drawLines(bars, 0, playedCount * 4, barPaint);
        }
        if (playedCount * 4 < bars.length) {
            barPaint.setColor(restColorArgb);
            canvas.drawLines(bars, playedCount * 4, bars.length - playedCount * 4, barPaint);
        }
    }

    private static void putBar(float[] bars, int index, float x, float top, float bottom) {
        bars[index * 4] = x;
        bars[index * 4 + 1] = top;
        bars[index * 4 + 2] = x;
        bars[index * 4 + 3] = bottom;
    }

    private void layoutSoundCloudBars(int w, int h) {
        float density = getResources().getDisplayMetrics().density;
        float barW = Math.max(1.2f, 1.35f * density);
        float gap = Math.max(0.9f, 0.95f * density);
        float step = barW + gap;
        int count = Math.max(18, (int) ((w + gap) / step));

        float totalW = count * barW + (count - 1) * gap;
        float left0 = getPaddingLeft() + Math.max(0f, (w - totalW) * 0.5f);
        float top0 = getPaddingTop();
        float baselineY = top0 + h * 0.68f;
        float splitGap = Math.max(1.0f, 1.0f * density);
        float maxUpH = Math.max(3f, (baselineY - top0) - splitGap * 0.5f);
        float maxDownH = Math.max(2f, (top0 + h - baselineY) - splitGap * 0.5f);
        float upBottom = baselineY - splitGap * 0.5f;
        float downTop = baselineY + splitGap * 0.5f;

        barWidthPx = barW;
        barsLeft = left0;
        barsSpan = totalW;
        upperBars = new float[count * 4];
        lowerBars = new float[count * 4];
        for (int i = 0; i < count; i++) {
            float norm = computeSoundCloudBarNorm(i, count, seedHash);
            float x = left0 + i * step + barW * 0.5f;
            putBar(upperBars, i, x, upBottom - Math.max(2.0f, maxUpH * norm), upBottom);
            putBar(lowerBars, i, x, downTop, downTop + Math.max(1.5f, Math.min(maxDownH, maxDownH * norm)));
        }
    }

    private void layoutSymmetricBars(int w, int h) {
        float density = getResources().getDisplayMetrics().density;
        float barW = Math.max(1.5f, 2.0f * density);
        float gap = Math.max(1.5f, 2.0f * density);
        float step = barW + gap;
        int count = Math.max(12, (int) (w / step));

        float left0 = getPaddingLeft() + (w - (count * barW + (count - 1) * gap)) * 0.5f;
        float cy = getPaddingTop() + h * 0.5f;
        float maxHalfH = h * 0.46f;
        float minHalfH = Math.max(1.5f, h * 0.11f);

        double phase1 = ((seedHash & 0xFF) / 255.0) * Math.PI * 2.0;
        double phase2 = (((seedHash >> 8) & 0xFF) / 255.0) * Math.PI * 2.0;
        double phase3 = (((seedHash >> 16) & 0xFF) / 255.0) * Math.PI * 2.0;

        barWidthPx = barW;
        barsLeft = left0;
        barsSpan = count * step;
        upperBars = new float[count * 4];
        for (int i = 0; i < count; i++) {
            double t = i / (double) Math.max(1, count - 1);
            // Organic studio amplitude envelope tapering cleanly at edges
            double edgeTaper = Math.sin(Math.PI * (0.08 + 0.84 * t));
            double carrier = 0.52
                    + 0.24 * Math.sin(t * 9.5 + phase1)
                    + 0.16 * Math.cos(t * 21.0 + phase2)
                    + 0.08 * Math.sin(t * 37.0 + phase3);
            double norm = Math.max(0.14, Math.min(1.0, edgeTaper * carrier * 1.15));
            float halfH = (float) (minHalfH + (maxHalfH - minHalfH) * norm);
            putBar(upperBars, i, left0 + i * step + barW * 0.5f, cy - halfH, cy + halfH);
        }
    }
}
