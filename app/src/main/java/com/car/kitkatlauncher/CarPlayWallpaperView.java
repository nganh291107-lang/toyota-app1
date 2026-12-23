package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;

/**
 * Renders the 10 bundled iOS CarPlay silk & abstract satin wallpapers (`wp_silk_01`..`wp_silk_10`),
 * each supporting a Bright Day preview/mode and Dark Night dimmed variant.
 */
public class CarPlayWallpaperView extends View {

    public static final int THEME_SILK_SILVER = 0;
    public static final int THEME_SILK_ICE_BLUE = 1;
    public static final int THEME_SILK_OBSIDIAN = 2;
    public static final int THEME_SILK_DEEP_OCEAN = 3;
    public static final int THEME_SILK_LAVENDER_ROSE = 4;
    public static final int THEME_SILK_ROSE_PEARL = 5;
    public static final int THEME_SILK_MIST_BLUE = 6;
    public static final int THEME_SILK_SKY_AZURE = 7;
    public static final int THEME_SILK_TITAN_VIOLET = 8;
    public static final int THEME_SILK_CHAMPAGNE_DUSK = 9;
    public static final int THEME_IOS18_AURORA = THEME_SILK_DEEP_OCEAN;
    public static final int THEME_COUNT = 10;

    private static final int[] BUNDLED_DRAWABLE_RES = {
            R.drawable.wp_silk_01,
            R.drawable.wp_silk_02,
            R.drawable.wp_silk_03,
            R.drawable.wp_silk_04,
            R.drawable.wp_silk_05,
            R.drawable.wp_silk_06,
            R.drawable.wp_silk_07,
            R.drawable.wp_silk_08,
            R.drawable.wp_silk_09,
            R.drawable.wp_silk_10
    };

    private static final class Palette {
        final String name;
        // [0..2]: foundation gradient, [3..5]: layered curved swells, [6]: sheen highlight (fallback for headless tests)
        final int[] vibrant;
        final int[] dark;

        Palette(String name, int[] vibrant, int[] dark) {
            this.name = name;
            this.vibrant = vibrant;
            this.dark = dark;
        }
    }

    private static final Palette[] PALETTES = new Palette[]{
            new Palette("Lụa Bạc Ngọc",
                    new int[]{0xFFE5E7EB, 0xFFC7CDD6, 0xFF9CA3AF, 0xFFFFFFFF, 0xFFD1D5DB, 0xFF6B7280, 0x48FFFFFF},
                    new int[]{0xFF374151, 0xFF1F2937, 0xFF111827, 0xFF4B5563, 0xFF374151, 0xFF111827, 0x2AE5E7EB}),
            new Palette("Xanh Băng iOS",
                    new int[]{0xFFCFE4EC, 0xFF9DC3D4, 0xFF5D8193, 0xFFEBF7FC, 0xFFA6CBD9, 0xFF4B6D7E, 0x48FFFFFF},
                    new int[]{0xFF18313D, 0xFF0E212B, 0xFF08141B, 0xFF2B4D5C, 0xFF1B3A49, 0xFF0C1E28, 0x309DC3D4}),
            new Palette("Đen Obsidian",
                    new int[]{0xFF323438, 0xFF1B1C1F, 0xFF0B0B0D, 0xFF52565E, 0xFF27292E, 0xFF0E0F12, 0x36FFFFFF},
                    new int[]{0xFF161719, 0xFF0D0E10, 0xFF040406, 0xFF2B2D32, 0xFF17181B, 0xFF050507, 0x229CA3AF}),
            new Palette("Biển Sâu CarPlay",
                    new int[]{0xFF0D7C86, 0xFF2563EB, 0xFF050B2E, 0xFF14B8A6, 0xFF3B82F6, 0xFF1E3A8A, 0x4838BDF8},
                    new int[]{0xFF042D35, 0xFF0B1F54, 0xFF020617, 0xFF0F766E, 0xFF1D4ED8, 0xFF091538, 0x3038BDF8}),
            new Palette("Oải Hương Hồng Kem",
                    new int[]{0xFFE8B4D0, 0xFFBEB2F0, 0xFF5433A8, 0xFFFCE7F3, 0xFFC084FC, 0xFF4338CA, 0x48FFFFFF},
                    new int[]{0xFF3D1D3B, 0xFF2D225A, 0xFF130B2E, 0xFF701A75, 0xFF4C1D95, 0xFF1E1B4B, 0x30C084FC}),
            new Palette("Hồng Ngọc Trai",
                    new int[]{0xFFE5C8C6, 0xFFC99D9B, 0xFF7D5D5C, 0xFFFCECEC, 0xFFD9B2B0, 0xFF6B4C4B, 0x44FFFFFF},
                    new int[]{0xFF3B2626, 0xFF2B1A1A, 0xFF150D0D, 0xFF5C3A3A, 0xFF462B2B, 0xFF1F1212, 0x2AF4CCCC}),
            new Palette("Xanh Sương Mù",
                    new int[]{0xFFDCE4EC, 0xFFAAB9C9, 0xFF5F7184, 0xFFF1F5F9, 0xFFBAC8D8, 0xFF475569, 0x44FFFFFF},
                    new int[]{0xFF1E293B, 0xFF141D2B, 0xFF090E17, 0xFF334155, 0xFF1E293B, 0xFF0F172A, 0x2ACBD5E1}),
            new Palette("Thiên Thanh iOS",
                    new int[]{0xFF8BE2E2, 0xFF3B82F6, 0xFF1E40AF, 0xFFA5F3FC, 0xFF60A5FA, 0xFF2563EB, 0x50FFFFFF},
                    new int[]{0xFF0B3F46, 0xFF16356C, 0xFF081845, 0xFF0E7490, 0xFF1D4ED8, 0xFF1E3A8A, 0x3567E8F9}),
            new Palette("Tím Đêm Titanium",
                    new int[]{0xFF4F4668, 0xFF2B2440, 0xFF110E1D, 0xFF7C6F9F, 0xFF3D3459, 0xFF191529, 0x3CE0E7FF},
                    new int[]{0xFF1E1A2D, 0xFF120F1D, 0xFF06050B, 0xFF342C4A, 0xFF1E1930, 0xFF0B0914, 0x26A78BFA}),
            new Palette("Vàng Cát & Xanh Đêm",
                    new int[]{0xFFD6B98C, 0xFF9F99B0, 0xFF5B7D96, 0xFFF5E6CC, 0xFFA698C2, 0xFF486C88, 0x48FFFFFF},
                    new int[]{0xFF3B3022, 0xFF272433, 0xFF112230, 0xFF6E5B40, 0xFF3E3852, 0xFF1D394C, 0x2CEAD9BE})
    };

    private int themeIndex = THEME_IOS18_AURORA;
    private boolean darkVariant = true;
    private Bitmap cachedBitmap;
    private int renderedWidth = 0;
    private int renderedHeight = 0;
    private int renderedThemeIndex = -1;
    private boolean renderedDarkVariant = true;
    private volatile boolean decodeInFlight = false;
    private final Paint bitmapPaint = new Paint(
            Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fallbackGradientPaint = new Paint(Paint.DITHER_FLAG);
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();

    public CarPlayWallpaperView(Context context) {
        super(context);
    }

    public CarPlayWallpaperView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public CarPlayWallpaperView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public static int normalizeThemeIndex(int index) {
        return ((index % THEME_COUNT) + THEME_COUNT) % THEME_COUNT;
    }

    public static String getThemeName(int index) {
        return PALETTES[normalizeThemeIndex(index)].name;
    }

    public int getThemeIndex() {
        return themeIndex;
    }

    public boolean isDarkVariant() {
        return darkVariant;
    }

    public String getThemeName() {
        return getThemeName(themeIndex);
    }

    public void cycleTheme() {
        themeIndex = (themeIndex + 1) % THEME_COUNT;
        recycleBitmap();
        invalidate();
    }

    public void setTheme(int index, boolean dark) {
        int normalized = normalizeThemeIndex(index);
        if (normalized != themeIndex || dark != darkVariant) {
            themeIndex = normalized;
            darkVariant = dark;
            recycleBitmap();
            invalidate();
        }
    }

    public void setThemeIndex(int index) {
        setTheme(index, darkVariant);
    }

    public void setDarkVariant(boolean dark) {
        setTheme(themeIndex, dark);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            recycleBitmap();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        releaseCache();
    }

    public void releaseCache() {
        if (cachedBitmap != null) {
            cachedBitmap.recycle();
            cachedBitmap = null;
        }
        renderedWidth = 0;
        renderedHeight = 0;
        renderedThemeIndex = -1;
    }

    private void recycleBitmap() {
        releaseCache();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        int capW = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP ? 960 : 800;
        int bw = Math.max(320, Math.min(w, capW));
        int bh = Math.max(180, Math.round(bw * (h / (float) w)));

        boolean needsRender = cachedBitmap == null || cachedBitmap.isRecycled()
                || renderedThemeIndex != themeIndex
                || renderedDarkVariant != darkVariant
                || Math.abs(renderedWidth - bw) > 16
                || Math.abs(renderedHeight - bh) > 16;

        if (needsRender && !decodeInFlight) {
            decodeInFlight = true;
            final Context ctx = getContext() != null ? getContext().getApplicationContext() : null;
            final int reqTheme = themeIndex;
            final boolean reqDark = darkVariant;
            CarThreads.start("wallpaper-decode", CarThreads.CAN_WAIT, () -> {
                Bitmap rendered = null;
                try {
                    rendered = renderWallpaperBitmap(ctx, reqTheme, reqDark, bw, bh);
                } catch (Throwable ignored) {
                }
                final Bitmap doneBmp = rendered;
                post(() -> {
                    decodeInFlight = false;
                    if (doneBmp == null) return;
                    if (reqTheme == themeIndex && reqDark == darkVariant) {
                        Bitmap prev = cachedBitmap;
                        cachedBitmap = doneBmp;
                        renderedWidth = bw;
                        renderedHeight = bh;
                        renderedThemeIndex = reqTheme;
                        renderedDarkVariant = reqDark;
                        if (prev != null && prev != doneBmp) {
                            prev.recycle();
                        }
                        invalidate();
                    } else {
                        doneBmp.recycle();
                        invalidate();
                    }
                });
            });
        }

        if (cachedBitmap != null && !cachedBitmap.isRecycled()) {
            srcRect.set(0, 0, cachedBitmap.getWidth(), cachedBitmap.getHeight());
            dstRect.set(0, 0, w, h);
            canvas.drawBitmap(cachedBitmap, srcRect, dstRect, bitmapPaint);
        } else {
            Palette pal = PALETTES[normalizeThemeIndex(themeIndex)];
            int[] cols = darkVariant ? pal.dark : pal.vibrant;
            fallbackGradientPaint.setShader(new LinearGradient(
                    0f, 0f, w * 0.85f, h,
                    new int[]{cols[0], cols[1], cols[2]},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, fallbackGradientPaint);
        }
    }

    public static Bitmap renderWallpaperBitmap(int index, boolean dark, int bw, int bh) {
        return renderWallpaperBitmap(null, index, dark, bw, bh);
    }

    public static Bitmap renderWallpaperBitmap(Context ctx, int index, boolean dark, int bw, int bh) {
        int norm = normalizeThemeIndex(index);
        Bitmap bmp = Bitmap.createBitmap(Math.max(16, bw), Math.max(16, bh), Bitmap.Config.RGB_565);
        Canvas c = new Canvas(bmp);
        drawThemeOnCanvas(ctx, c, bmp.getWidth(), bmp.getHeight(), norm, dark);
        return bmp;
    }

    public static void drawThemeOnCanvas(
            Canvas c, int bw, int bh, int themeIndex, boolean dark) {
        drawThemeOnCanvas(null, c, bw, bh, themeIndex, dark);
    }

    public static void drawThemeOnCanvas(
            Context ctx, Canvas c, int bw, int bh, int themeIndex, boolean dark) {
        int norm = normalizeThemeIndex(themeIndex);
        int resId = getBundledDrawableRes(norm);
        if (ctx != null && resId != 0 && drawBundledImageCentered(ctx, c, resId, bw, bh, dark)) {
            return;
        }
        Palette pal = PALETTES[norm];
        drawThemeOnCanvas(c, bw, bh, norm, dark ? pal.dark : pal.vibrant, dark);
    }

    private static int getBundledDrawableRes(int normIdx) {
        if (normIdx >= 0 && normIdx < BUNDLED_DRAWABLE_RES.length) {
            return BUNDLED_DRAWABLE_RES[normIdx];
        }
        return BUNDLED_DRAWABLE_RES[0];
    }

    private static boolean drawBundledImageCentered(
            Context ctx, Canvas c, int resId, int bw, int bh, boolean dark) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeResource(ctx.getResources(), resId, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;

            int target = Math.max(Math.max(16, bw), Math.max(16, bh));
            int sample = 1;
            while ((bounds.outWidth / (sample * 2)) >= target && (bounds.outHeight / (sample * 2)) >= target) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap decoded = BitmapFactory.decodeResource(ctx.getResources(), resId, opts);
            if (decoded == null) return false;

            int sw = decoded.getWidth();
            int sh = decoded.getHeight();
            float targetAspect = bw / (float) Math.max(1, bh);
            float srcAspect = sw / (float) Math.max(1, sh);
            Rect src;
            if (srcAspect > targetAspect) {
                int cropW = Math.max(1, Math.round(sh * targetAspect));
                int xOff = Math.max(0, (sw - cropW) / 2);
                src = new Rect(xOff, 0, Math.min(sw, xOff + cropW), sh);
            } else {
                int cropH = Math.max(1, Math.round(sw / targetAspect));
                int yOff = Math.max(0, (sh - cropH) / 2);
                src = new Rect(0, yOff, sw, Math.min(sh, yOff + cropH));
            }
            Paint imgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            c.drawBitmap(decoded, src, new Rect(0, 0, bw, bh), imgPaint);
            decoded.recycle();

            if (dark) {
                Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
                dim.setColor(0x4E000000);
                c.drawRect(0, 0, bw, bh, dim);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void drawThemeOnCanvas(
            Canvas c, int bw, int bh, int normIdx, int[] cols, boolean dark) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);

        p.setShader(new LinearGradient(
                0, 0, bw * 0.85f, bh,
                new int[]{cols[0], cols[1], cols[2]},
                new float[]{0.0f, 0.48f, 1.0f},
                Shader.TileMode.CLAMP
        ));
        c.drawRect(0, 0, bw, bh, p);

        // Shift curve centers slightly per wallpaper so each card has a distinct iOS CarPlay silk wave
        float phase = (normIdx % 3) * 0.11f;
        drawEllipticalAurora(c, p, bw * (0.14f + phase), bh * 0.22f, bw * 0.60f, 1.45f, 0.78f, cols[3]);
        drawEllipticalAurora(c, p, bw * (0.86f - phase * 0.7f), bh * 0.28f, bw * 0.58f, 1.25f, 0.90f, cols[4]);
        drawEllipticalAurora(c, p, bw * 0.48f, bh * (0.86f - phase * 0.5f), bw * 0.66f, 1.55f, 0.68f, cols[5]);
        drawEllipticalAurora(c, p, bw * 0.45f, bh * 0.46f, bw * 0.72f, 1.85f, 0.42f, cols[6]);

        // Smooth curved rim highlight
        p.setShader(new LinearGradient(
                0, bh * 0.42f, bw, bh * 0.56f,
                new int[]{0x00000000, dark ? 0x1AFFFFFF : 0x2CFFFFFF, 0x00000000},
                new float[]{0.05f, 0.52f, 0.95f},
                Shader.TileMode.CLAMP
        ));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.2f, bw * 0.002f));
        c.drawLine(0, bh * (0.64f - phase * 0.4f), bw, bh * (0.32f + phase * 0.3f), p);
        p.setStyle(Paint.Style.FILL);

        // Subtle peripheral vignette keeping text & squircles readable
        int edgeAlpha = dark ? 0x72000000 : 0x36000000;
        int midAlpha = dark ? 0x22000000 : 0x10000000;
        p.setShader(new RadialGradient(
                bw * 0.5f, bh * 0.48f, Math.max(bw, bh) * 0.78f,
                new int[]{0x00000000, midAlpha, edgeAlpha},
                new float[]{0.44f, 0.78f, 1.0f},
                Shader.TileMode.CLAMP
        ));
        c.drawRect(0, 0, bw, bh, p);
        p.setShader(null);
    }

    private static void drawEllipticalAurora(
            Canvas c, Paint p, float cx, float cy, float radius,
            float scaleX, float scaleY, int centerColor) {
        int r = Color.red(centerColor);
        int g = Color.green(centerColor);
        int b = Color.blue(centerColor);
        int a = Color.alpha(centerColor);
        int midColor = Color.argb(Math.round(a * 0.44f), r, g, b);
        int outerColor = Color.argb(0, r, g, b);

        p.setShader(new RadialGradient(
                cx, cy, radius,
                new int[]{centerColor, midColor, outerColor},
                new float[]{0.0f, 0.45f, 1.0f},
                Shader.TileMode.CLAMP
        ));
        c.save();
        c.scale(scaleX, scaleY, cx, cy);
        c.drawCircle(cx, cy, radius, p);
        c.restore();
    }
}
