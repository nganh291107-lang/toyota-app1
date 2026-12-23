package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generates crisp Apple iOS 18 / CarPlay Squircle app icons and monochrome SF-style glyphs
 * using pure Canvas primitives (100% compatible down to Android 4.1 / API 16).
 */
public final class CarPlayIcons {

    public static final int ICON_YOUTUBE = 1;
    public static final int ICON_NOW_PLAYING = 2;
    public static final int ICON_PHONE_CARPLAY = 3;
    public static final int ICON_WIFI = 4;
    public static final int ICON_BLUETOOTH = 5;
    public static final int ICON_SETTINGS = 6;
    public static final int ICON_WALLPAPER = 7;
    public static final int ICON_VPOP = 8;
    public static final int ICON_REMIX = 9;
    public static final int ICON_CHILL = 10;
    public static final int ICON_BOLERO = 11;
    public static final int ICON_AUTOKIT = 12;
    public static final int ICON_HOME = 13;
    public static final int ICON_MAP = 14;
    public static final int ICON_SPEED_BUBBLE = 15;
    public static final int ICON_LOCAL_MEDIA = 16;
    public static final int ICON_CALENDAR = 17;
    public static final int ICON_DOCK_CUSTOM = 18;

    public static final int GLYPH_GRID = 1;
    public static final int GLYPH_DASHBOARD = 2;
    public static final int GLYPH_PREV = 3;
    public static final int GLYPH_NEXT = 4;
    public static final int GLYPH_PLAY = 5;
    public static final int GLYPH_PAUSE = 6;
    public static final int GLYPH_FULLSCREEN_ON = 7;
    public static final int GLYPH_FULLSCREEN_OFF = 8;
    public static final int GLYPH_SEARCH = 9;
    public static final int GLYPH_CHEVRON = 10;
    public static final int GLYPH_SIDEBAR = 11;
    public static final int GLYPH_YT_HOME = 12;
    public static final int GLYPH_YT_HISTORY = 13;
    public static final int GLYPH_YT_PLAYLIST = 14;
    public static final int GLYPH_YT_HEART_OUTLINE = 15;
    public static final int GLYPH_YT_HEART_FILLED = 16;
    public static final int GLYPH_YT_CHANNEL = 17;
    public static final int GLYPH_YT_LOCAL = 18;
    public static final int GLYPH_KEYBOARD = 19;
    public static final int GLYPH_BACK_ARROW = 20;
    public static final int GLYPH_SQUARE_HOME = 21;
    public static final int GLYPH_DOWNLOAD = 22;
    public static final int GLYPH_SKIP_BACK_15 = 23;
    public static final int GLYPH_SKIP_FWD_15 = 24;
    public static final int GLYPH_SHUFFLE = 25;
    public static final int GLYPH_MORE = 26;
    public static final int GLYPH_PLAY_NEXT = 27;
    public static final int GLYPH_QUEUE_ADD = 28;
    public static final int GLYPH_PLAY_STAT = 29;
    public static final int GLYPH_SWAP_PANES = 30;
    public static final int GLYPH_DRAG_GRIP = 31;
    public static final int GLYPH_SPEED_CAMERA = 32;

    // Convenience aliases matching CarPlay semantic names
    public static final int GLYPH_APP_GRID = GLYPH_GRID;
    public static final int GLYPH_BACK = GLYPH_BACK_ARROW;
    public static final int GLYPH_HOME = GLYPH_SQUARE_HOME;

    private static final float SQUIRCLE_RADIUS_RATIO = 0.2237f;
    private static final float SQUIRCLE_CURVATURE = 0.34f;

    private CarPlayIcons() {
    }

    public static int dp(Context ctx, float dp) {
        if (ctx == null) return Math.max(1, Math.round(dp));
        return Math.max(1, Math.round(dp * ctx.getResources().getDisplayMetrics().density));
    }

    public static boolean isSupportedIconType(int iconType) {
        return iconType >= ICON_YOUTUBE && iconType <= ICON_DOCK_CUSTOM;
    }

    public static boolean isLightIconSurface(int iconType) {
        return iconType == ICON_NOW_PLAYING
                || iconType == ICON_LOCAL_MEDIA
                || iconType == ICON_WALLPAPER
                || iconType == ICON_MAP
                || iconType == ICON_CALENDAR
                || iconType == ICON_SETTINGS;
    }

    public static float getSquircleCornerRadiusRatio() {
        return SQUIRCLE_RADIUS_RATIO;
    }

    public static float getSquircleCurvatureFactor() {
        return SQUIRCLE_CURVATURE;
    }

    public static String formatVietnameseWeekday(int calendarDayOfWeek) {
        switch (calendarDayOfWeek) {
            case java.util.Calendar.MONDAY:
                return "THỨ HAI";
            case java.util.Calendar.TUESDAY:
                return "THỨ BA";
            case java.util.Calendar.WEDNESDAY:
                return "THỨ TƯ";
            case java.util.Calendar.THURSDAY:
                return "THỨ NĂM";
            case java.util.Calendar.FRIDAY:
                return "THỨ SÁU";
            case java.util.Calendar.SATURDAY:
                return "THỨ BẢY";
            default:
                return "CHỦ NHẬT";
        }
    }

    /**
     * Returns authentic 3-stop iOS 18 vertical gradient colors (top, mid, bottom)
     * for each squircle icon type.
     */
    public static int[] getMultiStopGradientColors(int iconType) {
        switch (iconType) {
            case ICON_YOUTUBE:
                return new int[]{0xFFFF453A, 0xFFFF1E27, 0xFFC20816};
            case ICON_NOW_PLAYING:
            case ICON_LOCAL_MEDIA:
                return new int[]{0xFFFFFFFF, 0xFFFCFCFE, 0xFFEEEFF4};
            case ICON_PHONE_CARPLAY:
                return new int[]{0xFF66F27A, 0xFF30D158, 0xFF159E37};
            case ICON_WIFI:
                return new int[]{0xFF5AC8FA, 0xFF0A84FF, 0xFF0051D5};
            case ICON_BLUETOOTH:
                return new int[]{0xFF47A9FF, 0xFF0A7AFF, 0xFF0047B3};
            case ICON_SETTINGS:
                return new int[]{0xFFECEEF2, 0xFFB8BDC7, 0xFF7C828E};
            case ICON_WALLPAPER:
                return new int[]{0xFFFFFFFF, 0xFFFAFAFC, 0xFFF0F1F6};
            case ICON_VPOP:
                return new int[]{0xFFFFCB47, 0xFFFF782C, 0xFFE63922};
            case ICON_REMIX:
                return new int[]{0xFFFF4976, 0xFFD9369A, 0xFF8327DC};
            case ICON_CHILL:
                return new int[]{0xFF7CD9FF, 0xFF2CC2DD, 0xFF0F7D9E};
            case ICON_BOLERO:
                return new int[]{0xFFFF789A, 0xFFDC3660, 0xFF981A39};
            case ICON_AUTOKIT:
                return new int[]{0xFF3B82F6, 0xFF1D4ED8, 0xFF0A2468};
            case ICON_HOME:
                return new int[]{0xFF43454B, 0xFF2D2F34, 0xFF1B1C20};
            case ICON_MAP:
                return new int[]{0xFFF9F7F1, 0xFFF2EFE5, 0xFFE7E2D4};
            case ICON_SPEED_BUBBLE:
                return new int[]{0xFF2A2C34, 0xFF16181E, 0xFF0A0B0F};
            case ICON_CALENDAR:
                return new int[]{0xFFFFFFFF, 0xFFFCFCFE, 0xFFF0F2F7};
            case ICON_DOCK_CUSTOM:
                return new int[]{0xFF7D7AFF, 0xFF5856D6, 0xFF3634A3};
            default:
                return new int[]{0xFF3C404E, 0xFF282B36, 0xFF171922};
        }
    }

    /**
     * Returns 3-stop obsidian dark-glass tile gradient for CarPlay left dock icons.
     */
    public static int[] getDarkDockGradientColors(int iconType) {
        if (iconType == ICON_HOME) {
            return new int[]{0xFF3C3E44, 0xFF27282D, 0xFF16171B};
        }
        return new int[]{0xFF2B2E37, 0xFF191B21, 0xFF0D0F14};
    }

    private static Path buildIosSquirclePath(float left, float top, float right, float bottom) {
        float w = right - left;
        float h = bottom - top;
        float r = Math.min(w, h) * SQUIRCLE_RADIUS_RATIO;
        float k = r * SQUIRCLE_CURVATURE; // Apple iOS continuous superellipse curvature
        Path p = new Path();
        p.moveTo(left + r, top);
        p.lineTo(right - r, top);
        p.cubicTo(right - k, top, right, top + k, right, top + r);
        p.lineTo(right, bottom - r);
        p.cubicTo(right, bottom - k, right - k, bottom, right - r, bottom);
        p.lineTo(left + r, bottom);
        p.cubicTo(left + k, bottom, left, bottom - k, left, bottom - r);
        p.lineTo(left, top + r);
        p.cubicTo(left, top + k, left + k, top, left + r, top);
        p.close();
        return p;
    }

    private static Drawable finishSquircleBitmap(
            Context ctx, Bitmap content, int px, boolean lightSurface, boolean applyDepthLighting) {
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float inset = px * 0.02f;
        Path squircle = buildIosSquirclePath(inset, inset, px - inset, px - inset);

        Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        maskPaint.setColor(0xFFFFFFFF);
        c.drawPath(squircle, maskPaint);

        Paint srcIn = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        srcIn.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawBitmap(content, 0, 0, srcIn);
        content.recycle();

        // Crisp iOS 18 glass top specular highlight + subtle bottom depth using SRC_ATOP (respects AA edge)
        Paint glassOverlay = new Paint(Paint.ANTI_ALIAS_FLAG);
        glassOverlay.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        if (!lightSurface) {
            int topGlow = applyDepthLighting ? 0x36FFFFFF : 0x22FFFFFF;
            int midGlow = applyDepthLighting ? 0x0CFFFFFF : 0x06FFFFFF;
            int botShade = applyDepthLighting ? 0x24000000 : 0x10000000;
            glassOverlay.setShader(new LinearGradient(
                    0, inset, 0, px - inset,
                    new int[]{topGlow, midGlow, 0x00000000, botShade},
                    new float[]{0f, 0.30f, 0.62f, 1f},
                    Shader.TileMode.CLAMP));
            c.drawRect(0, 0, px, px, glassOverlay);
        } else if (applyDepthLighting) {
            glassOverlay.setShader(new LinearGradient(
                    0, inset, 0, px * 0.42f,
                    new int[]{0x1CFFFFFF, 0x00FFFFFF},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP));
            c.drawRect(0, 0, px, px * 0.42f, glassOverlay);
        }

        // Inner 1px hairline border strictly inside the squircle edge
        float borderW = Math.max(1f, px * 0.015f);
        float borderInset = inset + borderW * 0.5f;
        Path innerBorder = buildIosSquirclePath(borderInset, borderInset, px - borderInset, px - borderInset);

        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(borderW);
        if (lightSurface) {
            rim.setShader(new LinearGradient(
                    0, borderInset, 0, px - borderInset,
                    new int[]{0x22000000, 0x1A000000, 0x2A000000},
                    new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP));
            c.drawPath(innerBorder, rim);

            float glossInset = borderInset + borderW;
            Path innerGloss = buildIosSquirclePath(glossInset, glossInset, px - glossInset, px - glossInset);
            Paint topLip = new Paint(Paint.ANTI_ALIAS_FLAG);
            topLip.setStyle(Paint.Style.STROKE);
            topLip.setStrokeWidth(Math.max(1f, borderW * 0.9f));
            topLip.setShader(new LinearGradient(
                    0, glossInset, 0, px * 0.45f,
                    0x70FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawPath(innerGloss, topLip);
        } else {
            rim.setShader(new LinearGradient(
                    0, borderInset, 0, px - borderInset,
                    new int[]{0x6EFFFFFF, 0x26FFFFFF, 0x1AFFFFFF},
                    new float[]{0f, 0.42f, 1f},
                    Shader.TileMode.CLAMP));
            c.drawPath(innerBorder, rim);
        }

        return new BitmapDrawable(ctx.getResources(), bmp);
    }

    public static int getUploadedIconResId(int iconType) {
        switch (iconType) {
            case ICON_MAP:
                return R.drawable.ic_ios_map;
            case ICON_SETTINGS:
                return R.drawable.ic_ios_settings;
            case ICON_WALLPAPER:
                return R.drawable.ic_ios_photos;
            case ICON_NOW_PLAYING:
            case ICON_LOCAL_MEDIA:
                return R.drawable.ic_ios_music;
            case ICON_PHONE_CARPLAY:
                return R.drawable.ic_ios_phone;
            case ICON_HOME:
                return R.drawable.ic_ios_toyota;
            default:
                return 0;
        }
    }

    private static Drawable tryCreateUploadedSquircleIcon(Context ctx, int iconType, int sizeDp) {
        if (ctx == null) return null;
        int resId = getUploadedIconResId(iconType);
        if (resId == 0) return null;
        Bitmap raw = BitmapFactory.decodeResource(ctx.getResources(), resId);
        if (raw == null) return null;
        int px = dp(ctx, sizeDp);
        Bitmap content = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cc = new Canvas(content);

        // Trim pre-baked grey corner strokes on ic_ios_music.png by drawing slightly expanded over crisp white
        float bleed = (resId == R.drawable.ic_ios_music) ? px * 0.032f : 0f;
        if (resId == R.drawable.ic_ios_music || resId == R.drawable.ic_ios_photos) {
            cc.drawColor(0xFFFFFFFF);
        }
        Paint imgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        cc.drawBitmap(raw, null, new RectF(-bleed, -bleed, px + bleed, px + bleed), imgPaint);
        raw.recycle();

        boolean light = isLightIconSurface(iconType);
        boolean depthOverlay = (iconType == ICON_HOME);
        return finishSquircleBitmap(ctx, content, px, light, depthOverlay);
    }

    public static Drawable createSquircleIcon(Context ctx, int iconType, int sizeDp) {
        if (ctx == null) return null;
        Drawable uploaded = tryCreateUploadedSquircleIcon(ctx, iconType, sizeDp);
        if (uploaded != null) {
            return uploaded;
        }
        int px = dp(ctx, sizeDp);
        Bitmap content = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cc = new Canvas(content);
        int[] grad = getMultiStopGradientColors(iconType);
        drawSquircleBackground(cc, px, grad);
        drawSquircleEmblem(cc, px, iconType);
        return finishSquircleBitmap(ctx, content, px, isLightIconSurface(iconType), true);
    }

    /**
     * Generates iOS 18 / 26 Dark-Mode Liquid Glass squircle icons matching the floating left CarPlay bar
     * (dark obsidian glass tile with vibrant luminous emblems).
     */
    public static Drawable createDockGlassIcon(Context ctx, int iconType, int sizeDp) {
        if (ctx == null) return null;
        Drawable uploaded = tryCreateUploadedSquircleIcon(ctx, iconType, sizeDp);
        if (uploaded != null) {
            return uploaded;
        }
        int px = dp(ctx, sizeDp);
        Bitmap content = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cc = new Canvas(content);
        drawSquircleBackground(cc, px, getDarkDockGradientColors(iconType));
        drawDarkDockEmblem(cc, px, iconType);
        return finishSquircleBitmap(ctx, content, px, false, true);
    }

    public static Drawable frameAndroidAppIcon(Context ctx, Drawable appIcon, int sizeDp) {
        if (ctx == null) return null;
        int px = dp(ctx, sizeDp);
        Bitmap content = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cc = new Canvas(content);
        drawSquircleBackground(cc, px, new int[]{0xFF33394A, 0xFF232735, 0xFF141720});
        if (appIcon != null) {
            int pad = Math.round(px * 0.13f);
            appIcon.setBounds(pad, pad, px - pad, px - pad);
            appIcon.draw(cc);
        }
        return finishSquircleBitmap(ctx, content, px, false, true);
    }

    /** Cùng một nét vẽ được dùng ở nhiều nút và vẽ lại mỗi lần đổi giao diện, nên chỉ vẽ một lần rồi dùng chung. */
    private static final int MAX_CACHED_GLYPHS = 160;
    private static final Map<Long, Bitmap> GLYPH_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<Long, Bitmap>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, Bitmap> eldest) {
                    return size() > MAX_CACHED_GLYPHS;
                }
            });

    static long glyphBytesInRam() {
        long sum = 0L;
        synchronized (GLYPH_CACHE) {
            for (Bitmap b : GLYPH_CACHE.values()) sum += (long) b.getRowBytes() * b.getHeight();
        }
        return sum;
    }

    public static Drawable createGlyph(Context ctx, int glyphId, int sizeDp, int color) {
        if (ctx == null) return null;
        int px = dp(ctx, sizeDp);
        long key = ((long) (glyphId * 1024 + px) << 32) | (color & 0xFFFFFFFFL);
        Bitmap bmp = GLYPH_CACHE.get(key);
        if (bmp == null) {
            bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            drawGlyphOnCanvas(new Canvas(bmp), px, glyphId, color);
            GLYPH_CACHE.put(key, bmp);
        }
        return new BitmapDrawable(ctx.getResources(), bmp);
    }

    /**
     * Center-crops any source bitmap (e.g., 16:9 YouTube thumbnail) to a 1:1 square BEFORE
     * applying rounded corners via PorterDuff SRC_IN (100% safe on API 16-17 hardware canvases).
     */
    public static Bitmap createCenterSquareRoundedBitmap(Bitmap src, float radiusPx) {
        if (src == null || src.isRecycled()) return null;
        int sw = src.getWidth();
        int sh = src.getHeight();
        if (sw <= 0 || sh <= 0) return src;
        int size = Math.min(sw, sh);
        int left = (sw - size) / 2;
        int top = (sh - size) / 2;

        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        android.graphics.Rect srcRect = new android.graphics.Rect(left, top, left + size, top + size);
        android.graphics.Rect dstRect = new android.graphics.Rect(0, 0, size, size);
        RectF dstRectF = new RectF(dstRect);

        c.drawARGB(0, 0, 0, 0);
        p.setColor(0xFFFFFFFF);
        if (radiusPx > 0f) {
            c.drawRoundRect(dstRectF, radiusPx, radiusPx, p);
        } else {
            c.drawRect(dstRect, p);
        }
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawBitmap(src, srcRect, dstRect, p);
        return out;
    }

    /**
     * Draws an authentic crisp red rounded-rectangle YouTube logo badge with white Play triangle.
     */
    public static Drawable createYouTubeLogoBadge(Context ctx, int widthDp, int heightDp) {
        if (ctx == null) return null;
        int w = dp(ctx, widthDp);
        int h = dp(ctx, heightDp);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(
                0, 0, 0, h,
                new int[]{0xFFFF2A2A, 0xFFFF0814, 0xFFD0000D},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        float r = h * 0.28f;
        c.drawRoundRect(new RectF(0, 0, w, h), r, r, bg);

        Paint triPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        triPaint.setColor(0xFFFFFFFF);
        triPaint.setStyle(Paint.Style.FILL);
        Path tri = new Path();
        float cx = w * 0.50f;
        float cy = h * 0.50f;
        float tw = h * 0.36f;
        float th = h * 0.42f;
        tri.moveTo(cx - tw * 0.42f, cy - th * 0.50f);
        tri.lineTo(cx + tw * 0.62f, cy);
        tri.lineTo(cx - tw * 0.42f, cy + th * 0.50f);
        tri.close();
        c.drawPath(tri, triPaint);

        return new BitmapDrawable(ctx.getResources(), bmp);
    }

    /**
     * Generates a clean circular YouTube-style channel monogram badge from the channel name.
     */
    public static Drawable createChannelAvatarDrawable(Context ctx, String channelName, int sizeDp) {
        if (ctx == null) return null;
        int px = dp(ctx, sizeDp);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        int[] palette = new int[]{
                0xFFE11D48, 0xFFEA580C, 0xFF0284C7, 0xFF7C3AED,
                0xFF0D9488, 0xFF2563EB, 0xFFDB2777, 0xFF16A34A
        };
        String clean = channelName != null ? channelName.trim() : "";
        int hash = Math.abs(clean.toLowerCase(java.util.Locale.ROOT).hashCode());
        int fillCol = palette[hash % palette.length];

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(fillCol);
        float rad = px * 0.5f;
        c.drawCircle(rad, rad, rad - 1f, bg);

        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setColor(0x33FFFFFF);
        rim.setStrokeWidth(Math.max(1f, px * 0.04f));
        c.drawCircle(rad, rad, rad - Math.max(1.5f, px * 0.03f), rim);

        String initials = extractInitials(clean);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(0xFFFFFFFF);
        tp.setFakeBoldText(true);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(initials.length() > 1 ? px * 0.38f : px * 0.44f);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float baseline = rad - (fm.ascent + fm.descent) * 0.5f;
        c.drawText(initials, rad, baseline, tp);

        return new BitmapDrawable(ctx.getResources(), bmp);
    }

    private static String extractInitials(String name) {
        if (name == null || name.isEmpty()) return "YT";
        String[] parts = name.split("\\s+");
        if (parts.length >= 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
            return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase(java.util.Locale.ROOT);
        }
        return name.substring(0, Math.min(2, name.length())).toUpperCase(java.util.Locale.ROOT);
    }

    private static void drawSquircleBackground(Canvas c, int size, int[] stops) {
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (stops != null && stops.length >= 3) {
            fill.setShader(new LinearGradient(
                    0, 0, 0, size,
                    new int[]{stops[0], stops[1], stops[2]},
                    new float[]{0f, 0.48f, 1f},
                    Shader.TileMode.CLAMP));
        } else if (stops != null && stops.length == 2) {
            fill.setShader(new LinearGradient(0, 0, 0, size, stops[0], stops[1], Shader.TileMode.CLAMP));
        } else {
            fill.setColor(0xFF282B36);
        }
        c.drawRect(0, 0, size, size, fill);
    }

    private static void drawSquircleEmblem(Canvas c, int s, int iconType) {
        Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
        white.setColor(0xFFFFFFFF);
        white.setStyle(Paint.Style.FILL);
        white.setStrokeCap(Paint.Cap.ROUND);
        white.setStrokeJoin(Paint.Join.ROUND);

        float cx = s * 0.5f;
        float cy = s * 0.5f;

        switch (iconType) {
            case ICON_YOUTUBE: {
                drawYouTubeTileEmblem(c, s, white);
                break;
            }
            case ICON_NOW_PLAYING: {
                // YouTube Music disc fallback (used when PNG unavailable)
                Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
                disc.setShader(new LinearGradient(
                        0, s * 0.16f, 0, s * 0.84f,
                        new int[]{0xFFFF2D37, 0xFFFF0E1A, 0xFFC80010},
                        new float[]{0f, 0.5f, 1f},
                        Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, s * 0.34f, disc);

                Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                ring.setColor(0xFFFFFFFF);
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(s * 0.044f);
                c.drawCircle(cx, cy, s * 0.21f, ring);

                Path tri = new Path();
                tri.moveTo(s * 0.44f, s * 0.395f);
                tri.lineTo(s * 0.61f, cy);
                tri.lineTo(s * 0.44f, s * 0.605f);
                tri.close();
                c.drawPath(tri, white);
                break;
            }
            case ICON_PHONE_CARPLAY: {
                drawPhoneHandsetEmblem(c, s, white, 0x24004D1A);
                break;
            }
            case ICON_WIFI: {
                drawWifiEmblem(c, s, white, 0x2800256E);
                break;
            }
            case ICON_BLUETOOTH: {
                drawBluetoothEmblem(c, s, white, 0x30001C5C);
                break;
            }
            case ICON_SETTINGS: {
                drawSettingsGearEmblem(c, s);
                break;
            }
            case ICON_WALLPAPER: {
                drawPhotosFlowerEmblem(c, s, white);
                break;
            }
            case ICON_VPOP: {
                Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
                shadow.setColor(0x28601400);
                c.save();
                c.translate(0, s * 0.018f);
                drawSparkleStar(c, s, shadow);
                c.restore();
                drawSparkleStar(c, s, white);
                break;
            }
            case ICON_REMIX: {
                float bw = s * 0.092f;
                float[] xs = new float[]{0.275f, 0.425f, 0.575f, 0.725f};
                float[] hs = new float[]{0.30f, 0.56f, 0.44f, 0.26f};
                Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
                shadow.setColor(0x2838004C);
                for (int i = 0; i < 4; i++) {
                    float left = s * xs[i] - bw * 0.5f;
                    float halfH = s * hs[i] * 0.5f;
                    c.drawRoundRect(new RectF(left, cy - halfH + s * 0.015f, left + bw, cy + halfH + s * 0.015f),
                            bw * 0.5f, bw * 0.5f, shadow);
                    c.drawRoundRect(new RectF(left, cy - halfH, left + bw, cy + halfH),
                            bw * 0.5f, bw * 0.5f, white);
                }
                break;
            }
            case ICON_CHILL: {
                Bitmap layer = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
                Canvas lc = new Canvas(layer);
                lc.drawCircle(s * 0.49f, s * 0.51f, s * 0.255f, white);
                Paint erase = new Paint(Paint.ANTI_ALIAS_FLAG);
                erase.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                lc.drawCircle(s * 0.60f, s * 0.415f, s * 0.205f, erase);
                c.drawBitmap(layer, 0, 0, null);
                layer.recycle();

                // Tiny companion evening star
                Path star = new Path();
                float sx = s * 0.69f;
                float sy = s * 0.29f;
                float sr = s * 0.065f;
                star.moveTo(sx, sy - sr);
                star.quadTo(sx, sy, sx + sr, sy);
                star.quadTo(sx, sy, sx, sy + sr);
                star.quadTo(sx, sy, sx - sr, sy);
                star.quadTo(sx, sy, sx, sy - sr);
                star.close();
                c.drawPath(star, white);
                break;
            }
            case ICON_BOLERO: {
                Paint outer = new Paint(Paint.ANTI_ALIAS_FLAG);
                outer.setColor(0xF5FFFFFF);
                outer.setStyle(Paint.Style.STROKE);
                outer.setStrokeWidth(s * 0.105f);
                c.drawCircle(cx, cy, s * 0.24f, outer);

                Paint groove = new Paint(Paint.ANTI_ALIAS_FLAG);
                groove.setColor(0x45800022);
                groove.setStyle(Paint.Style.STROKE);
                groove.setStrokeWidth(Math.max(1f, s * 0.015f));
                c.drawCircle(cx, cy, s * 0.24f, groove);

                c.drawCircle(cx, cy, s * 0.07f, white);
                break;
            }
            case ICON_AUTOKIT: {
                Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
                halo.setColor(0xF2FFFFFF);
                halo.setStyle(Paint.Style.STROKE);
                halo.setStrokeWidth(s * 0.062f);
                c.drawRoundRect(new RectF(s * 0.20f, s * 0.24f, s * 0.80f, s * 0.76f),
                        s * 0.16f, s * 0.16f, halo);
                Path tri = new Path();
                tri.moveTo(s * 0.43f, s * 0.38f);
                tri.lineTo(s * 0.65f, s * 0.50f);
                tri.lineTo(s * 0.43f, s * 0.62f);
                tri.close();
                c.drawPath(tri, white);
                break;
            }
            case ICON_HOME: {
                drawToyotaEmblem(c, s, white);
                break;
            }
            case ICON_MAP: {
                drawAppleMapsFallbackEmblem(c, s, white);
                break;
            }
            case ICON_CALENDAR: {
                drawCalendarEmblem(c, s, false);
                break;
            }
            case ICON_SPEED_BUBBLE: {
                drawSpeedometerEmblem(c, s, white);
                break;
            }
            case ICON_LOCAL_MEDIA: {
                drawGradientDoubleMusicNote(c, s);
                break;
            }
            case ICON_DOCK_CUSTOM: {
                drawCarPlayDockLayoutEmblem(c, s, false);
                break;
            }
        }
    }

    private static void drawYouTubeTileEmblem(Canvas c, int s, Paint white) {
        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(0x2E4A0006);
        RectF shadowBox = new RectF(s * 0.19f, s * 0.295f, s * 0.81f, s * 0.735f);
        c.drawRoundRect(shadowBox, s * 0.135f, s * 0.135f, shadow);

        Paint pill = new Paint(white);
        pill.setShader(new LinearGradient(0, s * 0.28f, 0, s * 0.72f, 0xFFFFFFFF, 0xFFF2F4F8, Shader.TileMode.CLAMP));
        RectF box = new RectF(s * 0.19f, s * 0.28f, s * 0.81f, s * 0.72f);
        c.drawRoundRect(box, s * 0.135f, s * 0.135f, pill);

        Paint cut = new Paint(Paint.ANTI_ALIAS_FLAG);
        cut.setColor(0xFFE00E1F);
        Path tri = new Path();
        tri.moveTo(s * 0.435f, s * 0.39f);
        tri.lineTo(s * 0.628f, s * 0.50f);
        tri.lineTo(s * 0.435f, s * 0.61f);
        tri.close();
        c.drawPath(tri, cut);
    }

    private static void drawSparkleStar(Canvas c, int s, Paint paint) {
        float cx = s * 0.5f;
        float cy = s * 0.5f;
        Path star = new Path();
        star.moveTo(cx, s * 0.20f);
        star.quadTo(cx, cy, s * 0.80f, cy);
        star.quadTo(cx, cy, cx, s * 0.80f);
        star.quadTo(cx, cy, s * 0.20f, cy);
        star.quadTo(cx, cy, cx, s * 0.20f);
        star.close();
        c.drawPath(star, paint);
    }

    private static void drawPhoneHandsetEmblem(Canvas c, int s, Paint fill, int shadowColor) {
        Path phone = new Path();
        phone.moveTo(s * 0.30f, s * 0.22f);
        phone.quadTo(s * 0.21f, s * 0.29f, s * 0.24f, s * 0.45f);
        phone.quadTo(s * 0.31f, s * 0.67f, s * 0.55f, s * 0.76f);
        phone.quadTo(s * 0.71f, s * 0.79f, s * 0.78f, s * 0.70f);
        phone.quadTo(s * 0.81f, s * 0.63f, s * 0.74f, s * 0.56f);
        phone.lineTo(s * 0.66f, s * 0.50f);
        phone.quadTo(s * 0.60f, s * 0.47f, s * 0.55f, s * 0.53f);
        phone.quadTo(s * 0.49f, s * 0.51f, s * 0.44f, s * 0.42f);
        phone.quadTo(s * 0.49f, s * 0.37f, s * 0.46f, s * 0.31f);
        phone.lineTo(s * 0.39f, s * 0.23f);
        phone.quadTo(s * 0.34f, s * 0.19f, s * 0.30f, s * 0.22f);
        phone.close();

        if (shadowColor != 0) {
            Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
            sh.setColor(shadowColor);
            c.save();
            c.translate(0, s * 0.018f);
            c.drawPath(phone, sh);
            c.restore();
        }
        c.drawPath(phone, fill);
    }

    private static void drawWifiEmblem(Canvas c, int s, Paint foreground, int shadowColor) {
        float cx = s * 0.5f;
        float wy = s * 0.695f;
        float[] radii = new float[]{s * 0.165f, s * 0.292f, s * 0.418f};
        float strokeW = s * 0.078f;

        if (shadowColor != 0) {
            Paint shDot = new Paint(Paint.ANTI_ALIAS_FLAG);
            shDot.setColor(shadowColor);
            Paint shArc = new Paint(Paint.ANTI_ALIAS_FLAG);
            shArc.setColor(shadowColor);
            shArc.setStyle(Paint.Style.STROKE);
            shArc.setStrokeWidth(strokeW);
            shArc.setStrokeCap(Paint.Cap.ROUND);
            float dy = s * 0.016f;
            c.drawCircle(cx, wy + dy, s * 0.058f, shDot);
            for (float r : radii) {
                c.drawArc(new RectF(cx - r, wy - r + dy, cx + r, wy + r + dy), -135f, 90f, false, shArc);
            }
        }

        Paint dotPaint = new Paint(foreground);
        dotPaint.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, wy, s * 0.058f, dotPaint);

        Paint arcPaint = new Paint(foreground);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(strokeW);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        for (float r : radii) {
            c.drawArc(new RectF(cx - r, wy - r, cx + r, wy + r), -135f, 90f, false, arcPaint);
        }
    }

    private static void drawBluetoothEmblem(Canvas c, int s, Paint foreground, int shadowColor) {
        float cx = s * 0.495f;
        float leftX = s * 0.330f;
        float rightX = s * 0.660f;
        float topY = s * 0.208f;
        float upY = s * 0.354f;
        float midY = s * 0.500f;
        float loY = s * 0.646f;
        float botY = s * 0.792f;
        float strokeW = s * 0.068f;

        // Closed symmetric diamond-loop + center vertical spine
        Path kite = new Path();
        kite.moveTo(cx, topY);
        kite.lineTo(rightX, upY);
        kite.lineTo(cx, midY);
        kite.lineTo(rightX, loY);
        kite.lineTo(cx, botY);
        kite.close();

        // Crossing entry diagonals from left
        Path tails = new Path();
        tails.moveTo(leftX, upY);
        tails.lineTo(cx, midY);
        tails.moveTo(leftX, loY);
        tails.lineTo(cx, midY);

        if (shadowColor != 0) {
            Paint shKite = new Paint(Paint.ANTI_ALIAS_FLAG);
            shKite.setColor(shadowColor);
            shKite.setStyle(Paint.Style.STROKE);
            shKite.setStrokeWidth(strokeW);
            shKite.setStrokeJoin(Paint.Join.ROUND);
            shKite.setStrokeCap(Paint.Cap.ROUND);
            c.save();
            c.translate(0, s * 0.018f);
            c.drawPath(kite, shKite);
            c.drawPath(tails, shKite);
            c.restore();
        }

        Paint pKite = new Paint(foreground);
        pKite.setStyle(Paint.Style.STROKE);
        pKite.setStrokeWidth(strokeW);
        pKite.setStrokeJoin(Paint.Join.ROUND);
        pKite.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(kite, pKite);
        c.drawPath(tails, pKite);
    }

    private static void drawSettingsGearEmblem(Canvas c, int s) {
        float cx = s * 0.5f;
        float cy = s * 0.5f;

        Paint housing = new Paint(Paint.ANTI_ALIAS_FLAG);
        housing.setShader(new LinearGradient(0, s * 0.10f, 0, s * 0.90f, 0xFF34373F, 0xFF1F2127, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, s * 0.42f, housing);

        // Outer toothed brushed silver ring
        Paint outerBezel = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerBezel.setShader(new LinearGradient(0, s * 0.12f, 0, s * 0.88f, 0xFFF5F7FA, 0xFF8C929E, Shader.TileMode.CLAMP));
        outerBezel.setStyle(Paint.Style.STROKE);
        outerBezel.setStrokeWidth(s * 0.068f);
        c.drawCircle(cx, cy, s * 0.34f, outerBezel);

        Paint tooth = new Paint(Paint.ANTI_ALIAS_FLAG);
        tooth.setShader(new LinearGradient(0, s * 0.10f, 0, s * 0.90f, 0xFFFFFFFF, 0xFF8D93A0, Shader.TileMode.CLAMP));
        tooth.setStyle(Paint.Style.STROKE);
        tooth.setStrokeWidth(s * 0.024f);
        for (int i = 0; i < 36; i++) {
            double rad = Math.toRadians(i * 10.0);
            float x1 = (float) (cx + Math.cos(rad) * s * 0.365f);
            float y1 = (float) (cy + Math.sin(rad) * s * 0.365f);
            float x2 = (float) (cx + Math.cos(rad) * s * 0.405f);
            float y2 = (float) (cy + Math.sin(rad) * s * 0.405f);
            c.drawLine(x1, y1, x2, y2, tooth);
        }

        // Inner ring gear + 3 metallic Apple spokes
        Paint midRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        midRing.setShader(new LinearGradient(0, s * 0.22f, 0, s * 0.78f, 0xFFF7F8FA, 0xFF9EA4B2, Shader.TileMode.CLAMP));
        midRing.setStyle(Paint.Style.STROKE);
        midRing.setStrokeWidth(s * 0.056f);
        c.drawCircle(cx, cy, s * 0.215f, midRing);

        Paint spoke = new Paint(Paint.ANTI_ALIAS_FLAG);
        spoke.setShader(new LinearGradient(0, s * 0.18f, 0, s * 0.82f, 0xFFFFFFFF, 0xFF999FA9, Shader.TileMode.CLAMP));
        spoke.setStyle(Paint.Style.STROKE);
        spoke.setStrokeWidth(s * 0.062f);
        spoke.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 3; i++) {
            double rad = Math.toRadians(i * 120.0);
            float sx2 = (float) (cx + Math.cos(rad) * s * 0.335f);
            float sy2 = (float) (cy + Math.sin(rad) * s * 0.335f);
            c.drawLine(cx, cy, sx2, sy2, spoke);
        }

        Paint hub = new Paint(Paint.ANTI_ALIAS_FLAG);
        hub.setShader(new LinearGradient(0, s * 0.42f, 0, s * 0.58f, 0xFFFFFFFF, 0xFF9DA3B0, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, s * 0.072f, hub);

        Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
        hole.setColor(0xFF282B33);
        c.drawCircle(cx, cy, s * 0.028f, hole);
    }

    private static void drawPhotosFlowerEmblem(Canvas c, int s, Paint white) {
        float cx = s * 0.5f;
        float cy = s * 0.5f;
        int[] petalColors = new int[]{
                0xE6FF9F0A, 0xE6A7C623, 0xE65AC93A, 0xE600A6B4,
                0xE638A1FF, 0xE6A55CE6, 0xE6F26B9A, 0xE6FF453A
        };
        Bitmap flower = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas fc = new Canvas(flower);
        fc.drawColor(0xFFFFFFFF);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.MULTIPLY));
        for (int i = 0; i < 8; i++) {
            fc.save();
            fc.rotate(i * 45f, cx, cy);
            p.setColor(petalColors[i]);
            float pw = s * 0.21f;
            float ph = s * 0.33f;
            fc.drawRoundRect(new RectF(cx - pw * 0.5f, s * 0.11f, cx + pw * 0.5f, s * 0.11f + ph),
                    pw * 0.5f, pw * 0.5f, p);
            fc.restore();
        }
        c.drawBitmap(flower, 0, 0, null);
        flower.recycle();
        c.drawCircle(cx, cy, s * 0.042f, white);
    }

    private static void drawAppleMapsFallbackEmblem(Canvas c, int s, Paint white) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF7BE06B);
        c.drawRect(0, 0, s * 0.44f, s * 0.52f, p);
        c.drawRect(s * 0.52f, s * 0.16f, s, s * 0.62f, p);

        p.setColor(0xFFFFCA28);
        c.drawRect(s * 0.52f, s * 0.62f, s, s, p);
        p.setColor(0xFFF48FB1);
        c.drawRect(0, s * 0.54f, s * 0.42f, s, p);

        Paint roadWhite = new Paint(Paint.ANTI_ALIAS_FLAG);
        roadWhite.setColor(0xFFFFFFFF);
        roadWhite.setStrokeWidth(s * 0.12f);
        c.drawLine(0, s * 0.48f, s, s * 0.78f, roadWhite);
        c.drawLine(s * 0.36f, 0, s * 0.36f, s, roadWhite);

        Paint blueHwy = new Paint(Paint.ANTI_ALIAS_FLAG);
        blueHwy.setColor(0xFF007AFF);
        c.drawRect(s * 0.28f, 0, s * 0.46f, s * 0.58f, blueHwy);

        float nx = s * 0.37f;
        float ny = s * 0.60f;
        Paint discShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        discShadow.setColor(0x28000000);
        c.drawCircle(nx, ny + s * 0.018f, s * 0.245f, discShadow);

        c.drawCircle(nx, ny, s * 0.245f, white);
        Paint discBlue = new Paint(Paint.ANTI_ALIAS_FLAG);
        discBlue.setColor(0xFF007AFF);
        c.drawCircle(nx, ny, s * 0.20f, discBlue);

        Path arr = new Path();
        arr.moveTo(nx, ny - s * 0.125f);
        arr.lineTo(nx - s * 0.095f, ny + s * 0.095f);
        arr.lineTo(nx, ny + s * 0.042f);
        arr.lineTo(nx + s * 0.095f, ny + s * 0.095f);
        arr.close();
        c.drawPath(arr, white);
    }

    private static void drawCalendarEmblem(Canvas c, int s, boolean darkMode) {
        float cx = s * 0.5f;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int dow = cal.get(java.util.Calendar.DAY_OF_WEEK);
        int dayNum = cal.get(java.util.Calendar.DAY_OF_MONTH);
        String wdText = formatVietnameseWeekday(dow);

        Paint wdPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        wdPaint.setColor(darkMode ? 0xFFFF453A : 0xFFFF3B30);
        wdPaint.setTextAlign(Paint.Align.CENTER);
        wdPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        wdPaint.setFakeBoldText(true);
        float wdSize = wdText.length() > 7 ? s * 0.128f : s * 0.142f;
        wdPaint.setTextSize(wdSize);
        float maxW = s * 0.78f;
        float measured = wdPaint.measureText(wdText);
        if (measured > maxW && measured > 0f) {
            wdPaint.setTextSize(wdSize * (maxW / measured));
        }
        c.drawText(wdText, cx, s * 0.278f, wdPaint);

        Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        numPaint.setColor(darkMode ? 0xFFFFFFFF : 0xFF1C1C1E);
        numPaint.setTextAlign(Paint.Align.CENTER);
        numPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        numPaint.setFakeBoldText(true);
        numPaint.setTextSize(s * 0.475f);
        c.drawText(String.valueOf(dayNum), cx, s * 0.76f, numPaint);
    }

    private static void drawSpeedometerEmblem(Canvas c, int s, Paint white) {
        float cx = s * 0.50f;
        float dialCy = s * 0.525f;
        float dialR = s * 0.285f;
        RectF dial = new RectF(cx - dialR, dialCy - dialR, cx + dialR, dialCy + dialR);

        // Subtle circular Apple Watch instrument dial bezel
        Paint outerRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerRing.setColor(0x22FFFFFF);
        outerRing.setStyle(Paint.Style.STROKE);
        outerRing.setStrokeWidth(Math.max(1f, s * 0.018f));
        c.drawCircle(cx, dialCy, s * 0.375f, outerRing);

        // Precision radial tick marks around 260-degree sweep
        Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
        tick.setColor(0x5AFFFFFF);
        tick.setStrokeCap(Paint.Cap.ROUND);
        tick.setStrokeWidth(Math.max(1f, s * 0.018f));
        for (int i = 0; i <= 10; i++) {
            double ang = Math.toRadians(140.0 + i * 26.0);
            float r1 = s * 0.335f;
            float r2 = s * 0.370f;
            c.drawLine(
                    (float) (cx + Math.cos(ang) * r1), (float) (dialCy + Math.sin(ang) * r1),
                    (float) (cx + Math.cos(ang) * r2), (float) (dialCy + Math.sin(ang) * r2),
                    tick);
        }

        // Recessed track groove
        Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        track.setColor(0x28FFFFFF);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(s * 0.078f);
        track.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(dial, 140f, 260f, false, track);

        // Luminous emerald-to-cyan active arc + soft outer glow
        LinearGradient arcShader = new LinearGradient(
                cx - dialR, dialCy + dialR * 0.5f, cx + dialR, dialCy - dialR * 0.6f,
                new int[]{0xFF30D158, 0xFF32D7D0, 0xFF38BDF8},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP);

        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(s * 0.125f);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setColor(0x3032D74B);
        c.drawArc(dial, 140f, 175f, false, glow);

        Paint gauge = new Paint(Paint.ANTI_ALIAS_FLAG);
        gauge.setShader(arcShader);
        gauge.setStyle(Paint.Style.STROKE);
        gauge.setStrokeWidth(s * 0.078f);
        gauge.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(dial, 140f, 175f, false, gauge);

        // Precision tapered instrument needle pointing to 315 deg (-45 deg)
        double rad = Math.toRadians(-45.0);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        float px = -sin;
        float py = cos;
        float tipLen = s * 0.232f;
        float tailLen = s * 0.052f;
        float baseHalf = s * 0.028f;
        float tipHalf = s * 0.009f;

        Path needle = new Path();
        needle.moveTo(cx - cos * tailLen + px * baseHalf, dialCy - sin * tailLen + py * baseHalf);
        needle.lineTo(cx + cos * tipLen + px * tipHalf, dialCy + sin * tipLen + py * tipHalf);
        needle.lineTo(cx + cos * tipLen - px * tipHalf, dialCy + sin * tipLen - py * tipHalf);
        needle.lineTo(cx - cos * tailLen - px * baseHalf, dialCy - sin * tailLen - py * baseHalf);
        needle.close();

        Paint needleShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        needleShadow.setColor(0x55000000);
        c.save();
        c.translate(0, s * 0.016f);
        c.drawPath(needle, needleShadow);
        c.restore();

        c.drawPath(needle, white);
        c.drawCircle(cx, dialCy, s * 0.068f, white);

        Paint hubCore = new Paint(Paint.ANTI_ALIAS_FLAG);
        hubCore.setColor(0xFF1A1C22);
        c.drawCircle(cx, dialCy, s * 0.028f, hubCore);
    }

    private static void drawCarPlayDockLayoutEmblem(Canvas c, int s, boolean darkMode) {
        RectF bezel = new RectF(s * 0.175f, s * 0.225f, s * 0.825f, s * 0.775f);
        float bezelR = s * 0.115f;

        // Subtle shadow behind CarPlay frame
        Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        sh.setStyle(Paint.Style.STROKE);
        sh.setStrokeWidth(s * 0.042f);
        sh.setColor(darkMode ? 0x50000000 : 0x26000040);
        c.save();
        c.translate(0, s * 0.016f);
        c.drawRoundRect(bezel, bezelR, bezelR, sh);
        c.restore();

        // Translucent frosted screen interior
        Paint glassFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        glassFill.setColor(darkMode ? 0x246366F1 : 0x26FFFFFF);
        c.drawRoundRect(bezel, bezelR, bezelR, glassFill);

        // Crisp outer screen bezel stroke
        Paint bezelStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        bezelStroke.setStyle(Paint.Style.STROKE);
        bezelStroke.setStrokeWidth(s * 0.040f);
        bezelStroke.setColor(darkMode ? 0xFF8E8CFF : 0xF5FFFFFF);
        c.drawRoundRect(bezel, bezelR, bezelR, bezelStroke);

        // Left CarPlay Dock capsule
        RectF dockRect = new RectF(s * 0.232f, s * 0.285f, s * 0.362f, s * 0.715f);
        float dockR = s * 0.052f;
        Paint dockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dockPaint.setColor(0xFFFFFFFF);
        c.drawRoundRect(dockRect, dockR, dockR, dockPaint);

        // Crisp mini app dots inside dock capsule at sufficient pixel resolution
        if (s >= 48) {
            Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            dotPaint.setColor(darkMode ? 0xFF4F4CE0 : 0xFF5856D6);
            float dotHalf = s * 0.025f;
            float dcx = (dockRect.left + dockRect.right) * 0.5f;
            float[] dotYs = new float[]{s * 0.365f, s * 0.485f, s * 0.625f};
            for (int i = 0; i < dotYs.length; i++) {
                float dy = dotYs[i];
                if (i == 2) {
                    c.drawCircle(dcx, dy, dotHalf, dotPaint);
                } else {
                    c.drawRoundRect(
                            new RectF(dcx - dotHalf, dy - dotHalf, dcx + dotHalf, dy + dotHalf),
                            dotHalf * 0.4f, dotHalf * 0.4f, dotPaint);
                }
            }
        }

        // Right CarPlay Split Dashboard cards (top map card + bottom media card)
        Paint topCard = new Paint(Paint.ANTI_ALIAS_FLAG);
        topCard.setColor(darkMode ? 0xD8A5B4FC : 0xDBFFFFFF);
        c.drawRoundRect(new RectF(s * 0.412f, s * 0.285f, s * 0.768f, s * 0.515f), s * 0.056f, s * 0.056f, topCard);

        Paint botCard = new Paint(Paint.ANTI_ALIAS_FLAG);
        botCard.setColor(darkMode ? 0x8C818CF8 : 0x90FFFFFF);
        c.drawRoundRect(new RectF(s * 0.412f, s * 0.560f, s * 0.768f, s * 0.715f), s * 0.056f, s * 0.056f, botCard);
    }

    private static void drawGradientDoubleMusicNote(Canvas c, int s) {
        Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        notePaint.setShader(new LinearGradient(
                0, s * 0.18f, 0, s * 0.80f,
                new int[]{0xFFFF2D78, 0xFFBF5AF2, 0xFF0A84FF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP));
        notePaint.setStyle(Paint.Style.FILL);
        notePaint.setStrokeCap(Paint.Cap.ROUND);
        notePaint.setStrokeJoin(Paint.Join.ROUND);
        drawDoubleMusicNote(c, s, notePaint);
    }

    private static void drawDoubleMusicNote(Canvas c, int s, Paint notePaint) {
        c.save();
        c.rotate(-14f, s * 0.34f, s * 0.71f);
        c.drawOval(new RectF(s * 0.21f, s * 0.61f, s * 0.43f, s * 0.78f), notePaint);
        c.restore();

        c.save();
        c.rotate(-14f, s * 0.65f, s * 0.64f);
        c.drawOval(new RectF(s * 0.52f, s * 0.54f, s * 0.74f, s * 0.71f), notePaint);
        c.restore();

        Paint stem = new Paint(notePaint);
        stem.setStyle(Paint.Style.STROKE);
        stem.setStrokeWidth(s * 0.072f);
        stem.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(s * 0.395f, s * 0.67f, s * 0.395f, s * 0.28f, stem);
        c.drawLine(s * 0.705f, s * 0.60f, s * 0.705f, s * 0.21f, stem);

        Path beam = new Path();
        beam.moveTo(s * 0.365f, s * 0.27f);
        beam.lineTo(s * 0.735f, s * 0.19f);
        beam.lineTo(s * 0.735f, s * 0.32f);
        beam.lineTo(s * 0.365f, s * 0.40f);
        beam.close();
        c.drawPath(beam, notePaint);
    }

    private static void drawDarkDockEmblem(Canvas c, int s, int iconType) {
        Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
        white.setColor(0xFFFFFFFF);
        white.setStyle(Paint.Style.FILL);
        white.setStrokeCap(Paint.Cap.ROUND);
        white.setStrokeJoin(Paint.Join.ROUND);

        switch (iconType) {
            case ICON_MAP: {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(0xFF181A20);
                c.drawRect(0, 0, s, s, p);

                Paint darkBlock = new Paint(Paint.ANTI_ALIAS_FLAG);
                darkBlock.setColor(0xFF282B33);
                c.drawRoundRect(new RectF(s * 0.48f, -s * 0.05f, s * 1.05f, s * 0.44f), s * 0.16f, s * 0.16f, darkBlock);
                c.drawRoundRect(new RectF(s * 0.52f, s * 0.56f, s * 1.05f, s * 1.05f), s * 0.22f, s * 0.22f, darkBlock);

                Paint road = new Paint(Paint.ANTI_ALIAS_FLAG);
                road.setColor(0xFF3E424D);
                road.setStyle(Paint.Style.STROKE);
                road.setStrokeWidth(s * 0.105f);
                c.drawLine(0, s * 0.48f, s, s * 0.48f, road);
                c.drawArc(new RectF(s * 0.42f, s * 0.48f, s * 1.18f, s * 1.24f), 180f, 95f, false, road);

                Paint hwy = new Paint(Paint.ANTI_ALIAS_FLAG);
                hwy.setShader(new LinearGradient(0, 0, 0, s, 0xFF34A8FF, 0xFF0A84FF, Shader.TileMode.CLAMP));
                c.drawRect(s * 0.29f, 0, s * 0.45f, s, hwy);

                float nx = s * 0.37f;
                float ny = s * 0.59f;
                c.drawCircle(nx, ny, s * 0.225f, white);
                Paint cyan = new Paint(Paint.ANTI_ALIAS_FLAG);
                cyan.setShader(new LinearGradient(0, ny - s * 0.18f, 0, ny + s * 0.18f, 0xFF39CAFF, 0xFF0A98FF, Shader.TileMode.CLAMP));
                c.drawCircle(nx, ny, s * 0.178f, cyan);

                Path arr = new Path();
                arr.moveTo(nx, ny - s * 0.115f);
                arr.lineTo(nx - s * 0.088f, ny + s * 0.085f);
                arr.lineTo(nx, ny + s * 0.038f);
                arr.lineTo(nx + s * 0.088f, ny + s * 0.085f);
                arr.close();
                c.drawPath(arr, white);
                break;
            }
            case ICON_NOW_PLAYING:
            case ICON_LOCAL_MEDIA: {
                drawGradientDoubleMusicNote(c, s);
                break;
            }
            case ICON_PHONE_CARPLAY: {
                Paint greenHandset = new Paint(Paint.ANTI_ALIAS_FLAG);
                greenHandset.setShader(new LinearGradient(
                        0, s * 0.20f, 0, s * 0.80f,
                        0xFF47F072, 0xFF19B63E, Shader.TileMode.CLAMP));
                greenHandset.setStyle(Paint.Style.FILL);
                drawPhoneHandsetEmblem(c, s, greenHandset, 0);
                break;
            }
            case ICON_CALENDAR: {
                drawCalendarEmblem(c, s, true);
                break;
            }
            case ICON_WIFI: {
                Paint cyanWifi = new Paint(Paint.ANTI_ALIAS_FLAG);
                cyanWifi.setShader(new LinearGradient(
                        0, s * 0.22f, 0, s * 0.78f,
                        0xFF64D2FF, 0xFF0A84FF, Shader.TileMode.CLAMP));
                drawWifiEmblem(c, s, cyanWifi, 0);
                break;
            }
            case ICON_BLUETOOTH: {
                Paint bt = new Paint(Paint.ANTI_ALIAS_FLAG);
                bt.setShader(new LinearGradient(
                        0, s * 0.20f, 0, s * 0.80f,
                        0xFF5AC8FA, 0xFF0A84FF, Shader.TileMode.CLAMP));
                drawBluetoothEmblem(c, s, bt, 0);
                break;
            }
            case ICON_YOUTUBE: {
                Paint redTile = new Paint(Paint.ANTI_ALIAS_FLAG);
                redTile.setShader(new LinearGradient(0, s * 0.28f, 0, s * 0.72f, 0xFFFF453A, 0xFFD90012, Shader.TileMode.CLAMP));
                c.drawRoundRect(new RectF(s * 0.19f, s * 0.28f, s * 0.81f, s * 0.72f),
                        s * 0.135f, s * 0.135f, redTile);
                Path tri = new Path();
                tri.moveTo(s * 0.435f, s * 0.39f);
                tri.lineTo(s * 0.628f, s * 0.50f);
                tri.lineTo(s * 0.435f, s * 0.61f);
                tri.close();
                c.drawPath(tri, white);
                break;
            }
            case ICON_AUTOKIT: {
                Paint blueRing = new Paint(Paint.ANTI_ALIAS_FLAG);
                blueRing.setShader(new LinearGradient(0, s * 0.24f, 0, s * 0.76f, 0xFF64D2FF, 0xFF0A84FF, Shader.TileMode.CLAMP));
                blueRing.setStyle(Paint.Style.STROKE);
                blueRing.setStrokeWidth(s * 0.065f);
                c.drawRoundRect(new RectF(s * 0.20f, s * 0.24f, s * 0.80f, s * 0.76f),
                        s * 0.16f, s * 0.16f, blueRing);
                Path tri = new Path();
                tri.moveTo(s * 0.43f, s * 0.38f);
                tri.lineTo(s * 0.65f, s * 0.50f);
                tri.lineTo(s * 0.43f, s * 0.62f);
                tri.close();
                c.drawPath(tri, white);
                break;
            }
            case ICON_DOCK_CUSTOM: {
                drawCarPlayDockLayoutEmblem(c, s, true);
                break;
            }
            case ICON_HOME: {
                drawToyotaEmblem(c, s, white);
                break;
            }
            default:
                drawSquircleEmblem(c, s, iconType);
                break;
        }
    }

    private static void drawToyotaEmblem(Canvas c, int s, Paint paint) {
        float cx = s * 0.50f;
        float cy = s * 0.50f;
        paint.setStyle(Paint.Style.FILL);

        // 1. Outer horizontal oval ring
        Path outerRing = new Path();
        outerRing.setFillType(Path.FillType.EVEN_ODD);
        outerRing.addOval(new RectF(cx - s * 0.35f, cy - s * 0.225f, cx + s * 0.35f, cy + s * 0.225f), Path.Direction.CW);
        outerRing.addOval(new RectF(cx - s * 0.265f, cy - s * 0.175f, cx + s * 0.265f, cy + s * 0.175f), Path.Direction.CW);
        c.drawPath(outerRing, paint);

        // 2. Central vertical oval ring
        Path verticalRing = new Path();
        verticalRing.setFillType(Path.FillType.EVEN_ODD);
        verticalRing.addOval(new RectF(cx - s * 0.095f, cy - s * 0.205f, cx + s * 0.095f, cy + s * 0.205f), Path.Direction.CW);
        verticalRing.addOval(new RectF(cx - s * 0.044f, cy - s * 0.145f, cx + s * 0.044f, cy + s * 0.145f), Path.Direction.CW);
        c.drawPath(verticalRing, paint);

        // 3. Upper horizontal inner oval ring
        Path upperRing = new Path();
        upperRing.setFillType(Path.FillType.EVEN_ODD);
        upperRing.addOval(new RectF(cx - s * 0.235f, cy - s * 0.195f, cx + s * 0.235f, cy - s * 0.005f), Path.Direction.CW);
        upperRing.addOval(new RectF(cx - s * 0.190f, cy - s * 0.170f, cx + s * 0.190f, cy - s * 0.058f), Path.Direction.CW);
        c.drawPath(upperRing, paint);
    }

    private static void drawGlyphOnCanvas(Canvas c, int s, int glyphId, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);

        switch (glyphId) {
            case GLYPH_GRID: {
                // Signature Apple CarPlay 3x3 rounded grid squares button
                float cell = s * 0.165f;
                float gap = s * 0.088f;
                float total = 3 * cell + 2 * gap;
                float start = (s - total) * 0.5f;
                float r = cell * 0.28f;
                for (int row = 0; row < 3; row++) {
                    for (int col = 0; col < 3; col++) {
                        float left = start + col * (cell + gap);
                        float top = start + row * (cell + gap);
                        c.drawRoundRect(new RectF(left, top, left + cell, top + cell), r, r, p);
                    }
                }
                break;
            }
            case GLYPH_DASHBOARD: {
                // Signature Apple CarPlay Split Dashboard icon (1 tall left + 2 stacked right)
                float pad = s * 0.195f;
                float gap = s * 0.082f;
                float leftW = s * 0.295f;
                float rightLeft = pad + leftW + gap;
                float rightRight = s - pad;
                float top = pad;
                float bottom = s - pad;
                float midTop = top + (bottom - top - gap) * 0.5f;
                float r = s * 0.072f;

                c.drawRoundRect(new RectF(pad, top, pad + leftW, bottom), r, r, p);
                c.drawRoundRect(new RectF(rightLeft, top, rightRight, midTop), r, r, p);
                c.drawRoundRect(new RectF(rightLeft, midTop + gap, rightRight, bottom), r, r, p);
                break;
            }
            case GLYPH_PLAY: {
                Path tri = new Path();
                tri.moveTo(s * 0.34f, s * 0.24f);
                tri.lineTo(s * 0.76f, s * 0.50f);
                tri.lineTo(s * 0.34f, s * 0.76f);
                tri.close();
                c.drawPath(tri, p);
                break;
            }
            case GLYPH_PAUSE: {
                float r = s * 0.05f;
                c.drawRoundRect(new RectF(s * 0.30f, s * 0.25f, s * 0.44f, s * 0.75f), r, r, p);
                c.drawRoundRect(new RectF(s * 0.56f, s * 0.25f, s * 0.70f, s * 0.75f), r, r, p);
                break;
            }
            case GLYPH_PREV: {
                float r = s * 0.04f;
                c.drawRoundRect(new RectF(s * 0.22f, s * 0.29f, s * 0.30f, s * 0.71f), r, r, p);
                Path t1 = new Path();
                t1.moveTo(s * 0.55f, s * 0.29f);
                t1.lineTo(s * 0.31f, s * 0.50f);
                t1.lineTo(s * 0.55f, s * 0.71f);
                t1.close();
                c.drawPath(t1, p);
                Path t2 = new Path();
                t2.moveTo(s * 0.80f, s * 0.29f);
                t2.lineTo(s * 0.56f, s * 0.50f);
                t2.lineTo(s * 0.80f, s * 0.71f);
                t2.close();
                c.drawPath(t2, p);
                break;
            }
            case GLYPH_NEXT: {
                float r = s * 0.04f;
                c.drawRoundRect(new RectF(s * 0.70f, s * 0.29f, s * 0.78f, s * 0.71f), r, r, p);
                Path t1 = new Path();
                t1.moveTo(s * 0.20f, s * 0.29f);
                t1.lineTo(s * 0.44f, s * 0.50f);
                t1.lineTo(s * 0.20f, s * 0.71f);
                t1.close();
                c.drawPath(t1, p);
                Path t2 = new Path();
                t2.moveTo(s * 0.45f, s * 0.29f);
                t2.lineTo(s * 0.69f, s * 0.50f);
                t2.lineTo(s * 0.45f, s * 0.71f);
                t2.close();
                c.drawPath(t2, p);
                break;
            }
            case GLYPH_FULLSCREEN_ON: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.09f);
                float a = s * 0.22f, b = s * 0.40f, d = s * 0.78f, e = s * 0.60f;
                c.drawLine(a, b, a, a, st);
                c.drawLine(a, a, b, a, st);
                c.drawLine(e, a, d, a, st);
                c.drawLine(d, a, d, b, st);
                c.drawLine(a, e, a, d, st);
                c.drawLine(a, d, b, d, st);
                c.drawLine(e, d, d, d, st);
                c.drawLine(d, d, d, e, st);
                break;
            }
            case GLYPH_FULLSCREEN_OFF: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.09f);
                float a = s * 0.20f, b = s * 0.39f, d = s * 0.80f, e = s * 0.61f;
                c.drawLine(a, b, b, b, st);
                c.drawLine(b, b, b, a, st);
                c.drawLine(e, a, e, b, st);
                c.drawLine(e, b, d, b, st);
                c.drawLine(a, e, b, e, st);
                c.drawLine(b, e, b, d, st);
                c.drawLine(e, d, e, e, st);
                c.drawLine(e, e, d, e, st);
                break;
            }
            case GLYPH_SEARCH: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.10f);
                c.drawCircle(s * 0.43f, s * 0.43f, s * 0.21f, st);
                c.drawLine(s * 0.59f, s * 0.59f, s * 0.78f, s * 0.78f, st);
                break;
            }
            case GLYPH_CHEVRON: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.10f);
                Path ch = new Path();
                ch.moveTo(s * 0.38f, s * 0.25f);
                ch.lineTo(s * 0.64f, s * 0.50f);
                ch.lineTo(s * 0.38f, s * 0.75f);
                c.drawPath(ch, st);
                break;
            }
            case GLYPH_SIDEBAR: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.09f);
                RectF box = new RectF(s * 0.16f, s * 0.22f, s * 0.84f, s * 0.78f);
                c.drawRoundRect(box, s * 0.10f, s * 0.10f, st);
                c.drawRect(new RectF(s * 0.58f, s * 0.26f, s * 0.80f, s * 0.74f), p);
                break;
            }
            case GLYPH_YT_HOME: {
                Path house = new Path();
                house.moveTo(s * 0.50f, s * 0.16f);
                house.lineTo(s * 0.84f, s * 0.44f);
                house.lineTo(s * 0.74f, s * 0.44f);
                house.lineTo(s * 0.74f, s * 0.82f);
                house.lineTo(s * 0.57f, s * 0.82f);
                house.lineTo(s * 0.57f, s * 0.58f);
                house.lineTo(s * 0.43f, s * 0.58f);
                house.lineTo(s * 0.43f, s * 0.82f);
                house.lineTo(s * 0.26f, s * 0.82f);
                house.lineTo(s * 0.26f, s * 0.44f);
                house.lineTo(s * 0.16f, s * 0.44f);
                house.close();
                c.drawPath(house, p);
                break;
            }
            case GLYPH_YT_HISTORY: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.085f);
                RectF arc = new RectF(s * 0.22f, s * 0.20f, s * 0.82f, s * 0.80f);
                c.drawArc(arc, -155f, 305f, false, st);
                Path arrow = new Path();
                arrow.moveTo(s * 0.14f, s * 0.26f);
                arrow.lineTo(s * 0.18f, s * 0.46f);
                arrow.lineTo(s * 0.34f, s * 0.34f);
                arrow.close();
                c.drawPath(arrow, p);
                c.drawLine(s * 0.52f, s * 0.34f, s * 0.52f, s * 0.53f, st);
                c.drawLine(s * 0.52f, s * 0.53f, s * 0.65f, s * 0.61f, st);
                break;
            }
            case GLYPH_YT_PLAYLIST: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.085f);
                c.drawLine(s * 0.18f, s * 0.30f, s * 0.78f, s * 0.30f, st);
                c.drawLine(s * 0.18f, s * 0.48f, s * 0.78f, s * 0.48f, st);
                c.drawLine(s * 0.18f, s * 0.66f, s * 0.52f, s * 0.66f, st);
                Path tri = new Path();
                tri.moveTo(s * 0.61f, s * 0.56f);
                tri.lineTo(s * 0.84f, s * 0.68f);
                tri.lineTo(s * 0.61f, s * 0.80f);
                tri.close();
                c.drawPath(tri, p);
                break;
            }
            case GLYPH_YT_HEART_OUTLINE:
            case GLYPH_YT_HEART_FILLED: {
                Path heart = new Path();
                float cx = s * 0.50f;
                heart.moveTo(cx, s * 0.80f);
                heart.cubicTo(s * 0.16f, s * 0.58f, s * 0.14f, s * 0.24f, s * 0.35f, s * 0.22f);
                heart.cubicTo(s * 0.44f, s * 0.21f, cx, s * 0.31f, cx, s * 0.35f);
                heart.cubicTo(cx, s * 0.31f, s * 0.56f, s * 0.21f, s * 0.65f, s * 0.22f);
                heart.cubicTo(s * 0.86f, s * 0.24f, s * 0.84f, s * 0.58f, cx, s * 0.80f);
                heart.close();
                if (glyphId == GLYPH_YT_HEART_OUTLINE) {
                    Paint st = new Paint(p);
                    st.setStyle(Paint.Style.STROKE);
                    st.setStrokeWidth(s * 0.085f);
                    c.drawPath(heart, st);
                } else {
                    c.drawPath(heart, p);
                }
                break;
            }
            case GLYPH_YT_CHANNEL: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.085f);
                c.drawRoundRect(new RectF(s * 0.16f, s * 0.26f, s * 0.84f, s * 0.72f), s * 0.10f, s * 0.10f, st);
                c.drawLine(s * 0.34f, s * 0.82f, s * 0.66f, s * 0.82f, st);
                Path play = new Path();
                play.moveTo(s * 0.43f, s * 0.39f);
                play.lineTo(s * 0.63f, s * 0.49f);
                play.lineTo(s * 0.43f, s * 0.59f);
                play.close();
                c.drawPath(play, p);
                break;
            }
            case GLYPH_YT_LOCAL: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.085f);
                c.drawCircle(s * 0.33f, s * 0.70f, s * 0.11f, p);
                c.drawCircle(s * 0.67f, s * 0.63f, s * 0.11f, p);
                c.drawLine(s * 0.41f, s * 0.68f, s * 0.41f, s * 0.28f, st);
                c.drawLine(s * 0.75f, s * 0.61f, s * 0.75f, s * 0.22f, st);
                c.drawLine(s * 0.41f, s * 0.28f, s * 0.75f, s * 0.22f, st);
                break;
            }
            case GLYPH_KEYBOARD: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.08f);
                c.drawRoundRect(new RectF(s * 0.12f, s * 0.26f, s * 0.88f, s * 0.74f), s * 0.09f, s * 0.09f, st);
                float kw = s * 0.10f;
                float kh = s * 0.09f;
                float[] xs = new float[]{0.22f, 0.37f, 0.52f, 0.67f};
                for (float kx : xs) {
                    c.drawRoundRect(new RectF(s * kx, s * 0.36f, s * kx + kw, s * 0.36f + kh), 2f, 2f, p);
                }
                c.drawRoundRect(new RectF(s * 0.26f, s * 0.54f, s * 0.74f, s * 0.63f), 2f, 2f, p);
                break;
            }
            case GLYPH_BACK_ARROW: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.088f);
                st.setStrokeCap(Paint.Cap.ROUND);
                st.setStrokeJoin(Paint.Join.ROUND);
                Path arr = new Path();
                arr.moveTo(s * 0.50f, s * 0.26f);
                arr.lineTo(s * 0.25f, s * 0.50f);
                arr.lineTo(s * 0.50f, s * 0.74f);
                c.drawPath(arr, st);
                c.drawLine(s * 0.27f, s * 0.50f, s * 0.76f, s * 0.50f, st);
                break;
            }
            case GLYPH_SQUARE_HOME: {
                // Iconic iOS CarPlay rounded-square outline button at bottom of left glass bar
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.088f);
                RectF sq = new RectF(s * 0.175f, s * 0.175f, s * 0.825f, s * 0.825f);
                c.drawRoundRect(sq, s * 0.225f, s * 0.225f, st);
                break;
            }
            case GLYPH_DOWNLOAD: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.095f);
                st.setStrokeCap(Paint.Cap.ROUND);
                st.setStrokeJoin(Paint.Join.ROUND);
                c.drawLine(s * 0.50f, s * 0.18f, s * 0.50f, s * 0.62f, st);
                Path head = new Path();
                head.moveTo(s * 0.31f, s * 0.45f);
                head.lineTo(s * 0.50f, s * 0.64f);
                head.lineTo(s * 0.69f, s * 0.45f);
                c.drawPath(head, st);
                Path tray = new Path();
                tray.moveTo(s * 0.20f, s * 0.68f);
                tray.lineTo(s * 0.20f, s * 0.81f);
                tray.lineTo(s * 0.80f, s * 0.81f);
                tray.lineTo(s * 0.80f, s * 0.68f);
                c.drawPath(tray, st);
                break;
            }
            case GLYPH_SKIP_BACK_15:
            case GLYPH_SKIP_FWD_15: {
                boolean forward = (glyphId == GLYPH_SKIP_FWD_15);
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.075f);
                st.setStrokeCap(Paint.Cap.ROUND);
                st.setStrokeJoin(Paint.Join.ROUND);
                RectF arc = new RectF(s * 0.19f, s * 0.22f, s * 0.81f, s * 0.84f);
                if (forward) {
                    c.drawArc(arc, -88f, 295f, false, st);
                    Path ah = new Path();
                    ah.moveTo(s * 0.44f, s * 0.14f);
                    ah.lineTo(s * 0.56f, s * 0.22f);
                    ah.lineTo(s * 0.44f, s * 0.30f);
                    c.drawPath(ah, st);
                } else {
                    c.drawArc(arc, -92f, -295f, false, st);
                    Path ah = new Path();
                    ah.moveTo(s * 0.56f, s * 0.14f);
                    ah.lineTo(s * 0.44f, s * 0.22f);
                    ah.lineTo(s * 0.56f, s * 0.30f);
                    c.drawPath(ah, st);
                }
                Paint num = new Paint(Paint.ANTI_ALIAS_FLAG);
                num.setColor(color);
                num.setTextAlign(Paint.Align.CENTER);
                num.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                num.setTextSize(s * 0.27f);
                c.drawText("15", s * 0.50f, s * 0.63f, num);
                break;
            }
            case GLYPH_SHUFFLE: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.085f);
                st.setStrokeCap(Paint.Cap.ROUND);
                st.setStrokeJoin(Paint.Join.ROUND);

                Path c1 = new Path();
                c1.moveTo(s * 0.16f, s * 0.68f);
                c1.cubicTo(s * 0.40f, s * 0.68f, s * 0.48f, s * 0.32f, s * 0.72f, s * 0.32f);
                c1.lineTo(s * 0.80f, s * 0.32f);
                c.drawPath(c1, st);

                Path c2 = new Path();
                c2.moveTo(s * 0.16f, s * 0.32f);
                c2.cubicTo(s * 0.40f, s * 0.32f, s * 0.48f, s * 0.68f, s * 0.72f, s * 0.68f);
                c2.lineTo(s * 0.80f, s * 0.68f);
                c.drawPath(c2, st);

                Path a1 = new Path();
                a1.moveTo(s * 0.72f, s * 0.22f);
                a1.lineTo(s * 0.84f, s * 0.32f);
                a1.lineTo(s * 0.72f, s * 0.42f);
                c.drawPath(a1, st);

                Path a2 = new Path();
                a2.moveTo(s * 0.72f, s * 0.58f);
                a2.lineTo(s * 0.84f, s * 0.68f);
                a2.lineTo(s * 0.72f, s * 0.78f);
                c.drawPath(a2, st);
                break;
            }
            case GLYPH_MORE: {
                float r = s * 0.088f;
                float cy = s * 0.50f;
                c.drawCircle(s * 0.24f, cy, r, p);
                c.drawCircle(s * 0.50f, cy, r, p);
                c.drawCircle(s * 0.76f, cy, r, p);
                break;
            }
            case GLYPH_PLAY_NEXT: {
                Path tri = new Path();
                tri.moveTo(s * 0.23f, s * 0.24f);
                tri.lineTo(s * 0.62f, s * 0.50f);
                tri.lineTo(s * 0.23f, s * 0.76f);
                tri.close();
                c.drawPath(tri, p);
                float r = s * 0.045f;
                c.drawRoundRect(new RectF(s * 0.67f, s * 0.25f, s * 0.78f, s * 0.75f), r, r, p);
                break;
            }
            case GLYPH_QUEUE_ADD: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.088f);
                st.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(s * 0.16f, s * 0.28f, s * 0.78f, s * 0.28f, st);
                c.drawLine(s * 0.16f, s * 0.48f, s * 0.78f, s * 0.48f, st);
                c.drawLine(s * 0.16f, s * 0.68f, s * 0.47f, s * 0.68f, st);
                c.drawLine(s * 0.58f, s * 0.70f, s * 0.86f, s * 0.70f, st);
                c.drawLine(s * 0.72f, s * 0.56f, s * 0.72f, s * 0.84f, st);
                break;
            }
            case GLYPH_PLAY_STAT: {
                Path tri = new Path();
                tri.moveTo(s * 0.34f, s * 0.25f);
                tri.lineTo(s * 0.75f, s * 0.50f);
                tri.lineTo(s * 0.34f, s * 0.75f);
                tri.close();
                c.drawPath(tri, p);
                break;
            }
            case GLYPH_SWAP_PANES: {
                Paint st = new Paint(p);
                st.setStyle(Paint.Style.STROKE);
                st.setStrokeWidth(s * 0.088f);
                st.setStrokeCap(Paint.Cap.ROUND);
                st.setStrokeJoin(Paint.Join.ROUND);
                c.drawLine(s * 0.20f, s * 0.34f, s * 0.80f, s * 0.34f, st);
                Path rArr = new Path();
                rArr.moveTo(s * 0.64f, s * 0.20f);
                rArr.lineTo(s * 0.80f, s * 0.34f);
                rArr.lineTo(s * 0.64f, s * 0.48f);
                c.drawPath(rArr, st);
                c.drawLine(s * 0.80f, s * 0.66f, s * 0.20f, s * 0.66f, st);
                Path lArr = new Path();
                lArr.moveTo(s * 0.36f, s * 0.52f);
                lArr.lineTo(s * 0.20f, s * 0.66f);
                lArr.lineTo(s * 0.36f, s * 0.80f);
                c.drawPath(lArr, st);
                break;
            }
            case GLYPH_DRAG_GRIP: {
                float r = s * 0.072f;
                float[] xs = new float[]{0.36f, 0.64f};
                float[] ys = new float[]{0.25f, 0.50f, 0.75f};
                for (float gx : xs) {
                    for (float gy : ys) {
                        c.drawCircle(s * gx, s * gy, r, p);
                    }
                }
                break;
            }
            case GLYPH_SPEED_CAMERA: {
                drawSpeedCameraGlyph(
                        c, s * 0.50f, s * 0.50f, s * 0.86f,
                        color, 0xFF991B1B, p, new RectF());
                break;
            }
        }
    }

    /**
     * Draws a crisp front-facing speed/traffic camera vector icon centered at {@code (cx, cy)}
     * (100% API 16+ Canvas primitives with zero per-frame allocations when scratch objects are passed).
     */
    public static void drawSpeedCameraGlyph(
            Canvas canvas, float cx, float cy, float sizePx,
            int bodyColor, int lensColor, Paint scratchPaint, RectF scratchRect) {
        if (canvas == null || sizePx <= 0f) return;
        Paint p = scratchPaint != null ? scratchPaint : new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF r = scratchRect != null ? scratchRect : new RectF();
        p.setStyle(Paint.Style.FILL);
        p.setColor(bodyColor);

        float halfW = sizePx * 0.44f;
        float bodyTop = cy - sizePx * 0.24f;
        float bodyBot = cy + sizePx * 0.34f;

        // Top viewfinder prism
        r.set(cx - sizePx * 0.17f, cy - sizePx * 0.37f, cx + sizePx * 0.17f, bodyTop + sizePx * 0.06f);
        canvas.drawRoundRect(r, sizePx * 0.07f, sizePx * 0.07f, p);

        // Main rounded camera body
        r.set(cx - halfW, bodyTop, cx + halfW, bodyBot);
        canvas.drawRoundRect(r, sizePx * 0.13f, sizePx * 0.13f, p);

        // Lens ring & flash indicator
        float lensCy = cy + sizePx * 0.05f;
        p.setColor(lensColor);
        canvas.drawCircle(cx, lensCy, sizePx * 0.195f, p);
        canvas.drawCircle(cx + sizePx * 0.27f, cy - sizePx * 0.11f, sizePx * 0.048f, p);

        // Inner lens specular pupil
        p.setColor(bodyColor);
        canvas.drawCircle(cx, lensCy, sizePx * 0.082f, p);
    }
}
