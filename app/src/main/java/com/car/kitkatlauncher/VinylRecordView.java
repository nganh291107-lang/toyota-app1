package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/**
 * Hardware-safe spinning Vinyl LP record view inspired by Apple CarPlay / Vinyls.
 * Rotates the inner label artwork smoothly while keeping the realistic bow-tie specular sheen fixed.
 *
 * Phần đứng yên (bóng, đĩa, 18 vòng rãnh) vẽ một lần vào ảnh; mỗi khung hình chỉ vẽ lại nhãn đĩa đang quay. Vẽ lại tất
 * cả 60 lần mỗi giây như trước làm đầu xe luôn bận khi có nhạc, bấm gì cũng chậm.
 */
public class VinylRecordView extends View {

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint groovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint artPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint spindlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ovalRect = new RectF();
    private final Matrix shaderMatrix = new Matrix();

    private Bitmap artBitmap;
    private BitmapShader artShader;
    private boolean playing = false;
    private float angleDeg = 0f;
    private long lastTickMs = 0L;
    private int lastSize = -1;
    private Bitmap staticDisc;

    private static final int[] DEFAULT_PETAL_COLORS = new int[]{
            0xFF2EC4B6, 0xFFFF9F1C, 0xFFFA2D48, 0xFF0A84FF,
            0xFF30D158, 0xFFFFD60A, 0xFFAF52DE, 0xFF5AC8FA
    };

    public VinylRecordView(Context context) {
        super(context);
        init();
    }

    public VinylRecordView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public VinylRecordView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        groovePaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStyle(Paint.Style.STROKE);
        labelRingPaint.setStyle(Paint.Style.STROKE);
        spindlePaint.setStyle(Paint.Style.FILL);
    }

    public void setPlaying(boolean isPlaying) {
        if (this.playing == isPlaying) return;
        this.playing = isPlaying;
        lastTickMs = SystemClock.uptimeMillis();
        if (isPlaying && isShown()) {
            scheduleNextFrame();
        }
    }

    public void setArtworkBitmap(Bitmap bmp) {
        if (this.artBitmap == bmp) return;
        this.artBitmap = bmp;
        rebuildArtShader();
        invalidate();
    }

    private void rebuildArtShader() {
        if (artBitmap == null || artBitmap.isRecycled()) {
            artShader = null;
            artPaint.setShader(null);
            return;
        }
        artShader = new BitmapShader(artBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        int bw = Math.max(1, artBitmap.getWidth());
        int bh = Math.max(1, artBitmap.getHeight());
        int side = Math.min(bw, bh);
        int w = getWidth();
        int h = getHeight();
        float radius = Math.min(w, h) * 0.45f;
        float labelR = radius * 0.34f;
        if (labelR > 1f) {
            float scale = (labelR * 2f) / side;
            shaderMatrix.reset();
            shaderMatrix.setTranslate(-bw * 0.5f, -bh * 0.5f);
            shaderMatrix.postScale(scale, scale);
            artShader.setLocalMatrix(shaderMatrix);
        }
        artPaint.setShader(artShader);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        staticDisc = null;
        int size = Math.min(w, h);
        if (size <= 0 || size == lastSize) return;
        lastSize = size;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float radius = size * 0.44f;

        shadowPaint.setShader(new RadialGradient(
                cx, cy + radius * 0.05f, radius * 1.12f,
                new int[]{0x90000000, 0x45000000, 0x00000000},
                new float[]{0.70f, 0.88f, 1.0f},
                Shader.TileMode.CLAMP));

        discPaint.setShader(new LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                new int[]{0xFF1A1D24, 0xFF0E1015, 0xFF171A21},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));

        sheenPaint.setShader(new SweepGradient(
                cx, cy,
                new int[]{
                        0x06FFFFFF, 0x26FFFFFF, 0x05FFFFFF, 0x02FFFFFF,
                        0x06FFFFFF, 0x22FFFFFF, 0x04FFFFFF, 0x06FFFFFF
                },
                new float[]{0f, 0.12f, 0.25f, 0.45f, 0.50f, 0.62f, 0.78f, 1.0f}
        ));
        rebuildArtShader();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && playing) {
            lastTickMs = SystemClock.uptimeMillis();
            scheduleNextFrame();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (playing && isShown()) {
            lastTickMs = SystemClock.uptimeMillis();
            scheduleNextFrame();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        staticDisc = null;
    }

    /** Chỉ xin vẽ lại đúng ô vuông chứa nhãn đĩa. */
    private void scheduleNextFrame() {
        int cx = getWidth() / 2;
        int cy = getHeight() / 2;
        int reach = Math.round(Math.min(getWidth(), getHeight()) * 0.44f * 0.34f) + 4;
        postInvalidateDelayed(FramePacer.untilNextFrame(), cx - reach, cy - reach, cx + reach, cy + reach);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        final long startNs = System.nanoTime();

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float radius = Math.min(w, h) * 0.44f;
        float labelR = radius * 0.34f;
        float dp = getResources().getDisplayMetrics().density;

        if (staticDisc == null) {
            try {
                staticDisc = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                drawStaticDisc(new Canvas(staticDisc), cx, cy, radius, dp);
            } catch (OutOfMemoryError lowMemory) {
                staticDisc = null;
            }
        }
        if (staticDisc != null) {
            canvas.drawBitmap(staticDisc, 0f, 0f, null);
        } else {
            drawStaticDisc(canvas, cx, cy, radius, dp);
        }

        // 4. Spinning center record label (album art or colorful geometric mandala)
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(angleDeg);

        if (artShader != null) {
            canvas.drawCircle(0f, 0f, labelR, artPaint);
        } else {
            drawGeometricLabel(canvas, labelR);
        }

        // Crisp inner label border & spindle hole
        labelRingPaint.setStrokeWidth(Math.max(1f, 1.2f * dp));
        labelRingPaint.setColor(0x55FFFFFF);
        canvas.drawCircle(0f, 0f, labelR, labelRingPaint);

        spindlePaint.setColor(0xFFD1D5DB);
        canvas.drawCircle(0f, 0f, labelR * 0.21f, spindlePaint);
        spindlePaint.setColor(0xFF0A0C12);
        canvas.drawCircle(0f, 0f, labelR * 0.13f, spindlePaint);

        canvas.restore();

        if (playing && isShown()) {
            long now = SystemClock.uptimeMillis();
            long dt = Math.min(150L, Math.max(1L, now - lastTickMs));
            lastTickMs = now;
            angleDeg = (angleDeg + dt * 0.022f) % 360f;
            scheduleNextFrame();
        }
        PerfProbe.DISC_FRAMES.add((System.nanoTime() - startNs) / 1000L);
    }

    private void drawStaticDisc(Canvas canvas, float cx, float cy, float radius, float dp) {
        // 1. Soft floor shadow + Vinyl LP body
        canvas.drawCircle(cx, cy + radius * 0.05f, radius * 1.12f, shadowPaint);
        canvas.drawCircle(cx, cy, radius, discPaint);

        // 2. Stationary realistic studio reflection sheen
        canvas.save();
        canvas.rotate(-28f, cx, cy);
        canvas.drawCircle(cx, cy, radius * 0.96f, sheenPaint);
        canvas.restore();

        // 3. Fine concentric micro-grooves + dead-wax band
        groovePaint.setStrokeWidth(Math.max(0.75f, 0.7f * dp));
        int rings = 15;
        for (int i = 0; i < rings; i++) {
            float frac = 0.43f + (i / (float) (rings - 1)) * 0.52f;
            groovePaint.setColor((i % 3 == 0) ? 0x22FFFFFF : 0x16000000);
            canvas.drawCircle(cx, cy, radius * frac, groovePaint);
        }
        groovePaint.setColor(0x28FFFFFF);
        canvas.drawCircle(cx, cy, radius * 0.39f, groovePaint);

        // Outer vinyl bevel rim
        rimPaint.setStrokeWidth(Math.max(1f, 1.1f * dp));
        rimPaint.setColor(0x36FFFFFF);
        canvas.drawCircle(cx, cy, radius - rimPaint.getStrokeWidth() * 0.5f, rimPaint);
    }

    private void drawGeometricLabel(Canvas canvas, float labelR) {
        labelFillPaint.setStyle(Paint.Style.FILL);
        labelFillPaint.setColor(0xFF14213D);
        canvas.drawCircle(0f, 0f, labelR, labelFillPaint);

        float outerR = labelR * 0.90f;
        ovalRect.set(-outerR, -outerR, outerR, outerR);
        int count = DEFAULT_PETAL_COLORS.length;
        float sweep = 360f / count;
        for (int i = 0; i < count; i++) {
            labelFillPaint.setColor(DEFAULT_PETAL_COLORS[i]);
            canvas.drawArc(ovalRect, i * sweep, sweep - 3f, true, labelFillPaint);
        }

        labelFillPaint.setColor(0xFF0E1B33);
        canvas.drawCircle(0f, 0f, labelR * 0.56f, labelFillPaint);

        float innerR = labelR * 0.44f;
        ovalRect.set(-innerR, -innerR, innerR, innerR);
        for (int i = 0; i < count; i++) {
            labelFillPaint.setColor(DEFAULT_PETAL_COLORS[(i + 3) % count]);
            canvas.drawArc(ovalRect, i * sweep + 18f, sweep * 0.72f, true, labelFillPaint);
        }
    }
}
