package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;

/**
 * Multi-theme visual design engine supporting 5 selectable automotive UI styles:
 * 0: Apple Liquid Glass (translucent iOS 26 smoked glass) [default]
 * 1: Sáng Ban Ngày Porcelain (crisp daylight alabaster CarPlay)
 * 2: Phát Sáng Bìa Nhạc Dynamic Glow (rich magenta-indigo ambient studio)
 * 3: Toyota Sport Carbon (titanium satin carbon + amber & racing red)
 * 4: Aero Tối Giản (Rivian/Tesla midnight navy + ice cyan)
 */
public final class CockpitThemeEngine {

    public static final String KEY_COCKPIT_THEME = "cockpit_ui_theme";

    public static final int THEME_LIQUID_GLASS = 0;
    public static final int THEME_PORCELAIN_LIGHT = 1;
    public static final int THEME_ALBUM_GLOW = 2;
    public static final int THEME_TOYOTA_SPORT = 3;
    public static final int THEME_AERO_NAVY = 4;
    public static final int THEME_COUNT = 5;
    public static final int DEFAULT_THEME = THEME_LIQUID_GLASS;

    public static final class ThemeSpec {
        public final int id;
        public final String name;
        public final String tagline;
        public final boolean isLight;
        public final int swatchStart;
        public final int swatchEnd;

        public final int panelBg;
        public final int panelStroke;
        public final int stageBg;
        public final int sidebarBg;
        public final int dockBg;
        public final int dockStroke;
        public final int dockClockColor;
        public final int dockSignalColor;
        public final int homeBtnBg;
        public final int homeBtnStroke;

        public final int subCardBg;
        public final int subCardPressed;
        public final int subCardStroke;
        public final int heroStart;
        public final int heroEnd;
        public final int heroStroke;
        public final int searchBg;
        public final int searchStroke;

        public final int rowIdleBg;
        public final int rowIdleStroke;
        public final int rowPlayingBg;
        public final int rowPlayingStroke;

        public final int textPrimary;
        public final int textSecondary;
        public final int textMuted;

        public final int accent;
        public final int accentInk;
        public final int accentSecondary;
        public final int accentSoft;

        public final int playCircleBg;
        public final int playCircleInk;

        public final int gaugeRim1;
        public final int gaugeRim2;
        public final int gaugeRim3;
        public final int gaugeTrackBg;
        public final int gaugeTickOff;

        public final int waveActive;
        public final int waveRest;
        public final int waveIdlePlayed;
        public final int waveIdleRest;
        public final int hairlineColor;

        ThemeSpec(
                int id, String name, String tagline, boolean isLight,
                int swatchStart, int swatchEnd,
                int panelBg, int panelStroke, int stageBg, int sidebarBg,
                int dockBg, int dockStroke, int dockClockColor, int dockSignalColor,
                int homeBtnBg, int homeBtnStroke,
                int subCardBg, int subCardPressed, int subCardStroke,
                int heroStart, int heroEnd, int heroStroke,
                int searchBg, int searchStroke,
                int rowIdleBg, int rowIdleStroke, int rowPlayingBg, int rowPlayingStroke,
                int textPrimary, int textSecondary, int textMuted,
                int accent, int accentInk, int accentSecondary, int accentSoft,
                int playCircleBg, int playCircleInk,
                int gaugeRim1, int gaugeRim2, int gaugeRim3, int gaugeTrackBg, int gaugeTickOff,
                int waveActive, int waveRest, int waveIdlePlayed, int waveIdleRest,
                int hairlineColor) {
            this.id = id;
            this.name = name;
            this.tagline = tagline;
            this.isLight = isLight;
            this.swatchStart = swatchStart;
            this.swatchEnd = swatchEnd;
            this.panelBg = panelBg;
            this.panelStroke = panelStroke;
            this.stageBg = stageBg;
            this.sidebarBg = sidebarBg;
            this.dockBg = dockBg;
            this.dockStroke = dockStroke;
            this.dockClockColor = dockClockColor;
            this.dockSignalColor = dockSignalColor;
            this.homeBtnBg = homeBtnBg;
            this.homeBtnStroke = homeBtnStroke;
            this.subCardBg = subCardBg;
            this.subCardPressed = subCardPressed;
            this.subCardStroke = subCardStroke;
            this.heroStart = heroStart;
            this.heroEnd = heroEnd;
            this.heroStroke = heroStroke;
            this.searchBg = searchBg;
            this.searchStroke = searchStroke;
            this.rowIdleBg = rowIdleBg;
            this.rowIdleStroke = rowIdleStroke;
            this.rowPlayingBg = rowPlayingBg;
            this.rowPlayingStroke = rowPlayingStroke;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.textMuted = textMuted;
            this.accent = accent;
            this.accentInk = accentInk;
            this.accentSecondary = accentSecondary;
            this.accentSoft = accentSoft;
            this.playCircleBg = playCircleBg;
            this.playCircleInk = playCircleInk;
            this.gaugeRim1 = gaugeRim1;
            this.gaugeRim2 = gaugeRim2;
            this.gaugeRim3 = gaugeRim3;
            this.gaugeTrackBg = gaugeTrackBg;
            this.gaugeTickOff = gaugeTickOff;
            this.waveActive = waveActive;
            this.waveRest = waveRest;
            this.waveIdlePlayed = waveIdlePlayed;
            this.waveIdleRest = waveIdleRest;
            this.hairlineColor = hairlineColor;
        }
    }

    private static final ThemeSpec[] THEMES = new ThemeSpec[]{
            // 0: Apple Liquid Glass (default)
            new ThemeSpec(
                    THEME_LIQUID_GLASS,
                    "Kính Mờ iOS (Liquid Glass)",
                    "Trong suốt sáng sang hòa hình nền",
                    false,
                    0xFF38BDF8, 0xFF6366F1,
                    0x7A101B30, 0x4DFFFFFF, 0x480B1324, 0x620C1526,
                    0x42FFFFFF, 0x68FFFFFF, 0xFFFFFFFF, 0xFFFFFFFF,
                    0x48FFFFFF, 0x60FFFFFF,
                    0x26FFFFFF, 0x40FFFFFF, 0x36FFFFFF,
                    0x550EA5E9, 0x664F46E5, 0x52FFFFFF,
                    0x440D1628, 0x4CFFFFFF,
                    0x22FFFFFF, 0x24FFFFFF, 0x4438BDF8, 0x8038BDF8,
                    0xFFFFFFFF, 0xFFE2E8F0, 0xB8CBD5E1,
                    0xFF38BDF8, 0xFF071B2E, 0xFFFF6B8A, 0x3838BDF8,
                    0xFFFFFFFF, 0xFF0F172A,
                    0xFF38BDF8, 0xFF60A5FA, 0xFFA78BFA, 0x42FFFFFF, 0x78FFFFFF,
                    0xFF38BDF8, 0x48FFFFFF, 0x66FFFFFF, 0x2EFFFFFF,
                    0x28FFFFFF
            ),
            // 1: Sáng Ban Ngày Porcelain
            new ThemeSpec(
                    THEME_PORCELAIN_LIGHT,
                    "Sáng Ban Ngày (Porcelain)",
                    "Nền trắng sứ sạch, chống chói nắng",
                    true,
                    0xFFBAE6FD, 0xFFFFFFFF,
                    0xEBFFFFFF, 0x200F172A, 0xE8F8FAFC, 0xF2EEF2F7,
                    0xDEFFFFFF, 0x2A0F172A, 0xFF0F172A, 0xFF0F172A,
                    0xFFE2E8F0, 0x220F172A,
                    0xFFF1F5F9, 0xFFE2E8F0, 0x1A0F172A,
                    0xFFE0F2FE, 0xFFDBEAFE, 0x30007AFF,
                    0xFFF1F5F9, 0x240F172A,
                    0xFFFFFFFF, 0x160F172A, 0xFFE6F2FF, 0xFF007AFF,
                    0xFF0F172A, 0xFF475569, 0xFF64748B,
                    0xFF007AFF, 0xFFFFFFFF, 0xFFFF2D55, 0x1F007AFF,
                    0xFF0F172A, 0xFFFFFFFF,
                    0xFF007AFF, 0xFF0EA5E9, 0xFF2563EB, 0xFFE2E8F0, 0x6664748B,
                    0xFF007AFF, 0x330F172A, 0x550F172A, 0x220F172A,
                    0x180F172A
            ),
            // 2: Phát Sáng Bìa Nhạc Dynamic Glow
            new ThemeSpec(
                    THEME_ALBUM_GLOW,
                    "Phát Sáng Bìa Nhạc (Glow)",
                    "Tím hồng rực rỡ kiểu Apple Music",
                    false,
                    0xFFF43F5E, 0xFF4F46E5,
                    0xD2180F28, 0x38FFFFFF, 0xAD140C22, 0xC6120B1E,
                    0x941E1433, 0x45FB7185, 0xFFFFFFFF, 0xFFFFFFFF,
                    0x33FFFFFF, 0x3FFFFFFF,
                    0x20FFFFFF, 0x38FFFFFF, 0x2BFFFFFF,
                    0x7AE11D48, 0x7A4F46E5, 0x4AFFFFFF,
                    0xAA1F1434, 0x3CFFFFFF,
                    0x1CFFFFFF, 0x20FFFFFF, 0x4DFB7185, 0x99FB7185,
                    0xFFFFFFFF, 0xFFE2D9F3, 0xFFB8AEE0,
                    0xFFFB7185, 0xFF1F0814, 0xFFC084FC, 0x34FB7185,
                    0xFFFFFFFF, 0xFF1D0E2F,
                    0xFFFB7185, 0xFFC084FC, 0xFF818CF8, 0xFF281D40, 0x70C4B5FD,
                    0xFFFB7185, 0x44FFFFFF, 0x64FFFFFF, 0x2CFFFFFF,
                    0x24FFFFFF
            ),
            // 3: Toyota Sport Carbon
            new ThemeSpec(
                    THEME_TOYOTA_SPORT,
                    "Toyota Sport Carbon",
                    "Đen Titan phối Hổ phách thể thao",
                    false,
                    0xFFF59E0B, 0xFFDC2626,
                    0xEC11141A, 0x2EFFFFFF, 0xE20C0E13, 0xEA0B0D11,
                    0xDD141820, 0x52F59E0B, 0xFFF8FAFC, 0xFFF59E0B,
                    0x28F59E0B, 0x52F59E0B,
                    0xFF1B1F28, 0xFF272D3A, 0x3DF59E0B,
                    0x52F59E0B, 0x52DC2626, 0x60F59E0B,
                    0xFF171A22, 0x44F59E0B,
                    0xFF181C24, 0x1DFFFFFF, 0x3BF59E0B, 0x99F59E0B,
                    0xFFF8FAFC, 0xFFCBD5E1, 0xFF94A3B8,
                    0xFFF59E0B, 0xFF140D02, 0xFFEF4444, 0x30F59E0B,
                    0xFFF59E0B, 0xFF140D02,
                    0xFFF59E0B, 0xFFFB923C, 0xFFEF4444, 0xFF1E232D, 0x7094A3B8,
                    0xFFF59E0B, 0x3DFFFFFF, 0x66FBBF24, 0x28FFFFFF,
                    0x1EFFFFFF
            ),
            // 4: Aero Tối Giản
            new ThemeSpec(
                    THEME_AERO_NAVY,
                    "Aero Tối Giản (Navy)",
                    "Xanh đêm dịu mắt đi cao tốc",
                    false,
                    0xFF38BDF8, 0xFF0F172A,
                    0xE00F172A, 0x3894A3B8, 0xD00B1222, 0xD80D1527,
                    0xCA172338, 0x5238BDF8, 0xFFF1F5F9, 0xFF38BDF8,
                    0x2438BDF8, 0x4C38BDF8,
                    0x2638BDF8, 0x4038BDF8, 0x3838BDF8,
                    0x480284C7, 0x481E3A8A, 0x5238BDF8,
                    0xCC131E33, 0x4838BDF8,
                    0x241E293B, 0x2A94A3B8, 0x440EA5E9, 0xAA38BDF8,
                    0xFFF1F5F9, 0xFFCBD5E1, 0xFF94A3B8,
                    0xFF38BDF8, 0xFF062033, 0xFF22D3EE, 0x2C38BDF8,
                    0xFF38BDF8, 0xFF062033,
                    0xFF38BDF8, 0xFF22D3EE, 0xFF0EA5E9, 0xFF17253D, 0x6E94A3B8,
                    0xFF38BDF8, 0x3DFFFFFF, 0x6638BDF8, 0x28FFFFFF,
                    0x2494A3B8
            )
    };

    private CockpitThemeEngine() {
    }

    public static int clampThemeId(int rawThemeId) {
        if (rawThemeId < 0) return DEFAULT_THEME;
        if (rawThemeId >= THEME_COUNT) return THEME_COUNT - 1;
        return rawThemeId;
    }

    public static ThemeSpec getSpec(int themeId) {
        return THEMES[clampThemeId(themeId)];
    }

    public static ThemeSpec[] getAllSpecs() {
        return THEMES;
    }

    public static Drawable makeRoundedRect(Context ctx, int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadius(CarPlayIcons.dp(ctx, radiusDp));
        if (strokeColor != 0) {
            d.setStroke(Math.max(1, CarPlayIcons.dp(ctx, 1)), strokeColor);
        }
        return d;
    }

    public static Drawable makeInteractiveRect(
            Context ctx, int fillColor, int pressedColor, int strokeColor, int radiusDp) {
        StateListDrawable states = new StateListDrawable();
        states.addState(
                new int[]{android.R.attr.state_pressed},
                makeRoundedRect(ctx, pressedColor, strokeColor, radiusDp));
        states.addState(
                new int[0],
                makeRoundedRect(ctx, fillColor, strokeColor, radiusDp));
        return states;
    }

    public static Drawable makeOval(Context ctx, int fillColor, int pressedColor, int strokeColor) {
        StateListDrawable states = new StateListDrawable();
        GradientDrawable pressed = new GradientDrawable();
        pressed.setShape(GradientDrawable.OVAL);
        pressed.setColor(pressedColor);
        if (strokeColor != 0) {
            pressed.setStroke(Math.max(1, CarPlayIcons.dp(ctx, 1)), strokeColor);
        }

        GradientDrawable idle = new GradientDrawable();
        idle.setShape(GradientDrawable.OVAL);
        idle.setColor(fillColor);
        if (strokeColor != 0) {
            idle.setStroke(Math.max(1, CarPlayIcons.dp(ctx, 1)), strokeColor);
        }
        states.addState(new int[]{android.R.attr.state_pressed}, pressed);
        states.addState(new int[0], idle);
        return states;
    }

    public static Drawable makeGradientRect(
            Context ctx, int startColor, int endColor, int strokeColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{startColor, endColor});
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(CarPlayIcons.dp(ctx, radiusDp));
        if (strokeColor != 0) {
            d.setStroke(Math.max(1, CarPlayIcons.dp(ctx, 1)), strokeColor);
        }
        return d;
    }

    /** High-legibility frosted glass fill for floating Map HUD cards over street/satellite tiles. */
    public static int resolveMapHudBg(ThemeSpec s, boolean mapDark) {
        if (s == null) s = getSpec(DEFAULT_THEME);
        if (s.isLight && !mapDark) {
            return 0xEAFFFFFF;
        }
        switch (s.id) {
            case THEME_ALBUM_GLOW:
                return 0xD6180F28;
            case THEME_TOYOTA_SPORT:
                return 0xDE11141A;
            case THEME_AERO_NAVY:
                return 0xDC0F172A;
            case THEME_LIQUID_GLASS:
            case THEME_PORCELAIN_LIGHT:
            default:
                return 0xD4101B30;
        }
    }
}
