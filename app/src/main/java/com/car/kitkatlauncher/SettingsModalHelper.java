package com.car.kitkatlauncher;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.Locale;

/**
 * Apple iOS / iPadOS InsetGrouped dark-mode Settings modal (API 16+ compatible),
 * featuring native iOS switches, segmented controls, sliders, separated GPS/Map tabs,
 * dedicated iPhone/System tools, and an upgraded iOS-authentic "Giới thiệu" showcase.
 */
public final class SettingsModalHelper {

    public static final int TAB_WIDGETS = 0;
    public static final int TAB_APPEARANCE = 1;
    public static final int TAB_GPS = 2;
    public static final int TAB_MAP = 3;
    public static final int TAB_NAVIGATION = 4;
    public static final int TAB_AUDIO = 5;
    public static final int TAB_DOCK = 6;
    public static final int TAB_SYSTEM = 7;
    public static final int TAB_ABOUT = 8;

    private static final int IOS_BG_WINDOW = 0xF70C0C0E;
    private static final int IOS_BG_SIDEBAR = 0xFF1C1C1E;
    private static final int IOS_BG_DETAIL_CANVAS = 0xFF000000;
    private static final int IOS_BG_GROUP_CARD = 0xFF1C1C1E;
    private static final int IOS_DIVIDER = 0xFF2C2C2E;
    private static final int IOS_BLUE = 0xFF0A84FF;
    private static final int IOS_GREEN = 0xFF34C759;
    private static final int IOS_LABEL_PRIMARY = 0xFFFFFFFF;
    private static final int IOS_LABEL_SECONDARY = 0xFF8E8E93;

    private static WeakReference<Dialog> activeDialogRef;
    private static WeakReference<Runnable> activeRefreshRef;

    public interface HostBridge {
        boolean isSpeedGaugeShown();
        void setSpeedGaugeShown(boolean shown);

        boolean isTripStatsShown();
        void setTripStatsShown(boolean shown);

        int getGpsSpeedOffsetKmh();
        void setGpsSpeedOffsetKmh(int offsetKmh);

        int getRawGpsSpeedKmh();
        int getDisplaySpeedKmh();

        String getGpsSignalStatusText();
        int getGpsSignalState();
        String getGpsFixTimeText();
        String getGpsDetailText();
        boolean isGpsLagReductionEnabled();
        void setGpsLagReductionEnabled(boolean enabled);
        boolean isGpsDenoiseEnabled();
        void setGpsDenoiseEnabled(boolean enabled);
        boolean isGpsTrackHistoryEnabled();
        void setGpsTrackHistoryEnabled(boolean enabled);
        void resetTripOdometer();
        void refreshGpsNow();
        void openLocationSystemSettings();

        boolean isInAppBubbleEnabled();
        void setInAppBubbleEnabled(boolean enabled);

        boolean isSysBubbleEnabled();
        void toggleSysBubble();

        void resetBubblePosition();

        boolean isRightPanelVisible();
        void setRightPanelVisible(boolean visible);

        boolean isRightTelemetryTabVisible();
        void setRightTelemetryTabVisible(boolean visible);

        boolean isRightPlayerTabVisible();
        void setRightPlayerTabVisible(boolean visible);

        void openWallpaperPicker();
        void resetSplitLayoutDefaults();

        int getCockpitThemeId();
        void setCockpitThemeId(int themeId);

        int getGridIconDp();
        void setGridIconDp(int iconDp);

        boolean isMapDarkStyle();
        void setMapDarkStyle(boolean dark);

        boolean isMap3DEnabled();
        void setMap3DEnabled(boolean enabled3D);

        boolean isMapHeadingUp();
        void setMapHeadingUp(boolean headingUp);

        boolean isVoiceNavEnabled();
        void setVoiceNavEnabled(boolean enabled);

        boolean isOverspeedVoiceEnabled();
        void setOverspeedVoiceEnabled(boolean enabled);

        boolean isVietmapAlertVoiceEnabled();
        void setVietmapAlertVoiceEnabled(boolean enabled);

        int getVoiceProfile();
        void setVoiceProfile(int profile);

        void previewCameraVoiceSample();
        void previewVoiceNavigationSample();

        MapDisplaySettings getMapDisplaySettings();
        void applyAndSaveMapDisplaySettings();

        boolean isVirtualNavEnabled();
        void setVirtualNavEnabled(boolean enabled);
        boolean isAccessibilityBackReady();
        void openAccessibilitySettings();

        boolean isBackgroundAudioEnabled();
        void setBackgroundAudioEnabled(boolean enabled);

        boolean isBtParallelAudioEnabled();
        void setBtParallelAudioEnabled(boolean enabled);

        boolean isRandomNextEnabled();
        void setRandomNextEnabled(boolean enabled);

        void openBluetoothManager();

        int getDockWidthDp();
        int getDockItemCount();
        void openDockCustomizeDialog();

        int getSideKeyboardMode();
        void setSideKeyboardMode(int mode);

        void openRemoteQrSheet();
        void openDefaultHomePicker();
        void openAndroidSystemSettings();
        void openDiagnostics();
        String getAppVersionLabel();
        void onModalDismissed();
    }

    private static final String[] TAB_TITLES = {
            "Tiện ích màn hình",
            "Giao diện",
            "Định vị GPS",
            "Cài đặt Bản đồ",
            "Dẫn đường",
            "Âm thanh & BT",
            "Phím & Thanh trái",
            "iPhone & Hệ thống",
            "Giới thiệu"
    };

    private static final int[] TAB_COLORS = {
            0xFFFF9F0A, // iOS Orange
            0xFFFF375F, // iOS Pink-Red
            0xFF30D158, // iOS Green (GPS)
            0xFF00C7BE, // iOS Mint/Teal (Map)
            0xFF0A84FF, // iOS Blue (Navigation)
            0xFFBF5AF2, // iOS Purple (Audio)
            0xFF5E5CE6, // iOS Indigo (Dock/Keys)
            0xFF636366, // iOS System Gray (System)
            0xFF0A84FF  // iOS Blue Info (About)
    };

    public interface RouteSettingsBridge {
        void onRoutePreferencesChanged();
    }

    private interface IndexClick {
        void onIndex(int idx);
    }

    private interface ToggleChoice {
        void onChanged(boolean enabled);
    }

    private SettingsModalHelper() {
    }

    public static boolean dismissActiveIfShowing() {
        Dialog dlg = activeDialogRef != null ? activeDialogRef.get() : null;
        if (dlg != null && dlg.isShowing()) {
            dlg.dismiss();
            return true;
        }
        return false;
    }

    public static void refreshActiveIfOpen() {
        Dialog dlg = activeDialogRef != null ? activeDialogRef.get() : null;
        Runnable r = activeRefreshRef != null ? activeRefreshRef.get() : null;
        if (dlg != null && dlg.isShowing() && r != null) {
            r.run();
        }
    }

    public static void show(final Activity activity, final int initialTab, final HostBridge host) {
        if (activity == null || activity.isFinishing() || host == null) return;

        final Handler handler = new Handler(Looper.getMainLooper());
        final int[] activeTab = {Math.max(0, Math.min(TAB_TITLES.length - 1, initialTab))};
        final boolean[] closed = {false};

        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int modalW = Math.min(CarPlayIcons.dp(activity, 740), Math.round(dm.widthPixels * 0.91f));
        int modalH = Math.min(CarPlayIcons.dp(activity, 500), Math.round(dm.heightPixels * 0.90f));

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 13));
        root.setBackgroundDrawable(makePanelBg(activity, IOS_BG_WINDOW, 0x26FFFFFF, 22));

        // Top Apple iOS Navigation Header
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(activity, 4), 0, dp(activity, 2), dp(activity, 10));

        ImageView gearIv = new ImageView(activity);
        gearIv.setImageDrawable(buildCategoryBadge(activity, 0xFF636366, TAB_SYSTEM, 26, false));
        header.addView(gearIv, new LinearLayout.LayoutParams(dp(activity, 26), dp(activity, 26)));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("Cài đặt");
        tvTitle.setTextColor(IOS_LABEL_PRIMARY);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.leftMargin = dp(activity, 9);
        header.addView(tvTitle, titleLp);

        TextView btnDone = new TextView(activity);
        btnDone.setText("Xong");
        btnDone.setTextColor(0xFFFFFFFF);
        btnDone.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btnDone.setTypeface(null, Typeface.BOLD);
        btnDone.setGravity(Gravity.CENTER);
        btnDone.setPadding(dp(activity, 18), 0, dp(activity, 18), 0);
        btnDone.setBackgroundDrawable(makePanelBg(activity, IOS_BLUE, 0x00000000, 18));
        header.addView(btnDone, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 36)));

        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Body Split: Left iPadOS Sidebar + Right InsetGrouped Pane
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout sideCard = new LinearLayout(activity);
        sideCard.setOrientation(LinearLayout.VERTICAL);
        sideCard.setPadding(dp(activity, 7), dp(activity, 7), dp(activity, 7), dp(activity, 7));
        sideCard.setBackgroundDrawable(makePanelBg(activity, IOS_BG_SIDEBAR, 0x1AFFFFFF, 15));

        ScrollView sideScroll = new ScrollView(activity);
        sideScroll.setVerticalScrollBarEnabled(false);
        LinearLayout sideList = new LinearLayout(activity);
        sideList.setOrientation(LinearLayout.VERTICAL);
        sideScroll.addView(sideList);
        sideCard.addView(sideScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout.LayoutParams sideLp = new LinearLayout.LayoutParams(
                dp(activity, 206), ViewGroup.LayoutParams.MATCH_PARENT);
        sideLp.rightMargin = dp(activity, 12);
        body.addView(sideCard, sideLp);

        ScrollView detailScroll = new ScrollView(activity);
        detailScroll.setBackgroundDrawable(makePanelBg(activity, IOS_BG_DETAIL_CANVAS, 0x18FFFFFF, 16));
        detailScroll.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 14));
        final LinearLayout detailPane = new LinearLayout(activity);
        detailPane.setOrientation(LinearLayout.VERTICAL);
        detailScroll.addView(detailPane, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(detailScroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.setContentView(root, new ViewGroup.LayoutParams(modalW, modalH));
        dialog.setCanceledOnTouchOutside(true);

        final LinearLayout[] sideItems = new LinearLayout[TAB_TITLES.length];
        final TextView[] liveGpsViews = new TextView[4];

        final Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            if (closed[0]) return;
            for (int i = 0; i < sideItems.length; i++) {
                boolean selected = (i == activeTab[0]);
                sideItems[i].setBackgroundDrawable(selected
                        ? makePanelBg(activity, IOS_BLUE, 0x00000000, 10)
                        : null);
            }
            detailPane.removeAllViews();
            liveGpsViews[0] = null;
            liveGpsViews[1] = null;
            liveGpsViews[2] = null;
            liveGpsViews[3] = null;

            switch (activeTab[0]) {
                case TAB_WIDGETS:
                    renderWidgetsTab(activity, detailPane, host, dialog, renderRef[0]);
                    break;
                case TAB_APPEARANCE:
                    renderAppearanceTab(activity, detailPane, host, dialog, renderRef[0]);
                    break;
                case TAB_GPS:
                    renderGpsTab(activity, detailPane, host, renderRef[0], liveGpsViews);
                    break;
                case TAB_MAP:
                    renderMapTab(activity, detailPane, host, renderRef[0]);
                    break;
                case TAB_NAVIGATION:
                    renderNavigationTab(activity, detailPane, host, renderRef[0]);
                    break;
                case TAB_AUDIO:
                    renderAudioTab(activity, detailPane, host, dialog, renderRef[0]);
                    break;
                case TAB_DOCK:
                    renderDockTab(activity, detailPane, host, dialog, renderRef[0]);
                    break;
                case TAB_SYSTEM:
                    renderSystemTab(activity, detailPane, host, dialog);
                    break;
                case TAB_ABOUT:
                    renderAboutTab(activity, detailPane, host);
                    break;
            }
        };

        for (int i = 0; i < TAB_TITLES.length; i++) {
            final int tabIdx = i;
            if (i == TAB_ABOUT) {
                View sep = new View(activity);
                sep.setBackgroundColor(IOS_DIVIDER);
                LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1);
                sepLp.topMargin = dp(activity, 5);
                sepLp.bottomMargin = dp(activity, 5);
                sideList.addView(sep, sepLp);
            }
            LinearLayout item = new LinearLayout(activity);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(activity, 10), dp(activity, 9), dp(activity, 10), dp(activity, 9));

            ImageView iv = new ImageView(activity);
            iv.setImageDrawable(buildCategoryBadge(activity, TAB_COLORS[i], i, 26, false));
            item.addView(iv, new LinearLayout.LayoutParams(dp(activity, 26), dp(activity, 26)));

            TextView tv = new TextView(activity);
            tv.setText(TAB_TITLES[i]);
            tv.setTextColor(IOS_LABEL_PRIMARY);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tv.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tvLp.leftMargin = dp(activity, 9);
            item.addView(tv, tvLp);

            LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) itemLp.topMargin = dp(activity, 2);
            item.setOnClickListener(v -> {
                if (activeTab[0] != tabIdx) {
                    activeTab[0] = tabIdx;
                    renderRef[0].run();
                    detailScroll.scrollTo(0, 0);
                }
            });
            sideItems[i] = item;
            sideList.addView(item, itemLp);
        }

        renderRef[0].run();
        activeDialogRef = new WeakReference<>(dialog);
        activeRefreshRef = new WeakReference<>(renderRef[0]);

        final Runnable liveTicker = new Runnable() {
            @Override
            public void run() {
                if (closed[0]) return;
                if (activeTab[0] == TAB_GPS) {
                    updateLiveGpsViews(host, liveGpsViews);
                }
                handler.postDelayed(this, 500L);
            }
        };
        handler.postDelayed(liveTicker, 500L);

        btnDone.setOnClickListener(v -> dialog.dismiss());
        dialog.setOnDismissListener(d -> {
            closed[0] = true;
            if (activeDialogRef != null && activeDialogRef.get() == dialog) {
                activeDialogRef = null;
                activeRefreshRef = null;
            }
            handler.removeCallbacksAndMessages(null);
            host.onModalDismissed();
        });

        dialog.show();
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.setLayout(modalW, modalH);
            SystemKeyboardGuard.block(win);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 0: Tiện ích màn hình (iOS InsetGrouped)
    // ---------------------------------------------------------------------------------------------
    private static void renderWidgetsTab(
            final Activity act, LinearLayout pane, final HostBridge host,
            final Dialog dialog, final Runnable rerender) {
        addIosGroupHeader(act, pane, "MÀN HÌNH CHÍNH CARPLAY", true);
        LinearLayout card1 = createIosGroupCard(act, pane);
        addIosSwitchRow(act, card1,
                "Đồng hồ tốc độ màn chính",
                "Hiện vòng đo tốc độ trực quan bên phải",
                host.isSpeedGaugeShown(), true,
                enabled -> {
                    host.setSpeedGaugeShown(enabled);
                    rerender.run();
                });
        addIosSwitchRow(act, card1,
                "Quãng đường & thời gian lái",
                "Hiển thị chuyến đi, hôm nay & tốc độ trung bình",
                host.isTripStatsShown(), false,
                enabled -> {
                    host.setTripStatsShown(enabled);
                    rerender.run();
                });
        addIosGroupFooter(act, pane,
                "Để tinh chỉnh sai số hoặc lọc tín hiệu vệ tinh, hãy vào mục Định vị GPS.");

        addIosGroupHeader(act, pane, "BONG BÓNG TỐC ĐỘ NỔI", false);
        LinearLayout card2 = createIosGroupCard(act, pane);
        addIosSwitchRow(act, card2,
                "Hiện trên Bản đồ",
                "Vòng tốc độ tối giản cạnh thẻ chỉ đường",
                host.isInAppBubbleEnabled(), true,
                enabled -> {
                    host.setInAppBubbleEnabled(enabled);
                    rerender.run();
                });
        addIosSwitchRow(act, card2,
                "Nổi trên mọi ứng dụng",
                "Luôn hiển thị tốc độ khi chuyển sang app khác",
                host.isSysBubbleEnabled(), false,
                enabled -> {
                    host.toggleSysBubble();
                    rerender.run();
                });
        addIosDisclosureRow(act, card2,
                "Đưa bong bóng về góc mặc định", null, null, false, false,
                () -> {
                    host.resetBubblePosition();
                    dialog.dismiss();
                });
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 1: Giao diện (iOS InsetGrouped)
    // ---------------------------------------------------------------------------------------------
    private static void renderAppearanceTab(
            final Activity act, LinearLayout pane, final HostBridge host,
            final Dialog dialog, final Runnable rerender) {
        addIosGroupHeader(act, pane, "PHONG CÁCH GIAO DIỆN MÀN HÌNH (5 MẪU)", true);
        LinearLayout themeCard = createIosGroupCard(act, pane);
        int activeTheme = host.getCockpitThemeId();
        CockpitThemeEngine.ThemeSpec[] allThemes = CockpitThemeEngine.getAllSpecs();
        for (int i = 0; i < allThemes.length; i++) {
            final CockpitThemeEngine.ThemeSpec spec = allThemes[i];
            addThemeChoiceRow(act, themeCard, spec, spec.id == activeTheme, i == 0, () -> {
                host.setCockpitThemeId(spec.id);
                rerender.run();
            });
        }
        addIosGroupFooter(act, pane,
                "Mặc định Kính Mờ iOS (Liquid Glass). Chạm mẫu bất kỳ để đổi toàn màn hình tức thì.");

        addIosGroupHeader(act, pane, "HÌNH NỀN & BỐ CỤC", false);
        LinearLayout card1 = createIosGroupCard(act, pane);
        addIosDisclosureRow(act, card1,
                "Mở bộ chọn Hình nền iOS", "10 mẫu lụa Sáng / Tối",
                buildSimpleBadge(act, 0xFFFF375F), true, true,
                () -> {
                    dialog.dismiss();
                    host.openWallpaperPicker();
                });
        addIosSwitchRow(act, card1,
                "Hiện cột công cụ bên phải",
                "Tắt hết để mở rộng khung YouTube hoặc Bản đồ tối đa",
                host.isRightPanelVisible(), true,
                enabled -> {
                    host.setRightPanelVisible(enabled);
                    rerender.run();
                });
        addIosSwitchRow(act, card1,
                "Tab Đồng hồ GPS & Tốc độ (Trên phải)",
                "Bật/tắt riêng bảng đồng hồ, quãng đường và iPhone",
                host.isRightTelemetryTabVisible(), true,
                enabled -> {
                    host.setRightTelemetryTabVisible(enabled);
                    rerender.run();
                });
        addIosSwitchRow(act, card1,
                "Tab Trình phát nhạc nhanh (Dưới phải)",
                "Bật/tắt riêng trình phát nhạc nhỏ và kênh nhanh",
                host.isRightPlayerTabVisible(), false,
                enabled -> {
                    host.setRightPlayerTabVisible(enabled);
                    rerender.run();
                });
        addIosDisclosureRow(act, card1,
                "Khôi phục tỷ lệ chia màn hình mặc định", null, null, false, false,
                () -> {
                    host.resetSplitLayoutDefaults();
                    rerender.run();
                });

        addIosGroupHeader(act, pane, "KÍCH THƯỚC ICON MÀN ỨNG DỤNG", false);
        LinearLayout card2 = createIosGroupCard(act, pane);
        LinearLayout sliderWrap = createIosRowContainer(act, true);
        sliderWrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView lbl = makeIosRowTitle(act, "Cỡ icon ngoài lưới app");
        top.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final int curIconDp = AppGridOrderHelper.clampGridIconDp(host.getGridIconDp());
        final TextView tvVal = makeIosBadgePill(act, curIconDp + " dp", true);
        top.addView(tvVal);
        sliderWrap.addView(top);

        final SeekBar iconSeek = new SeekBar(act);
        styleIosSeekBar(act, iconSeek);
        final int stepCount = (AppGridOrderHelper.MAX_GRID_ICON_DP - AppGridOrderHelper.MIN_GRID_ICON_DP) / 2;
        iconSeek.setMax(stepCount);
        iconSeek.setProgress(Math.max(0, Math.min(stepCount, (curIconDp - AppGridOrderHelper.MIN_GRID_ICON_DP) / 2)));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(act, 8);
        sliderWrap.addView(iconSeek, sLp);

        LinearLayout scaleRow = new LinearLayout(act);
        scaleRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView sMin = makeIosSubText(act, AppGridOrderHelper.MIN_GRID_ICON_DP + " dp");
        TextView sDef = makeIosSubText(act, "Mặc định (" + AppGridOrderHelper.DEFAULT_GRID_ICON_DP + " dp)");
        sDef.setTextColor(IOS_BLUE);
        sDef.setTypeface(null, Typeface.BOLD);
        sDef.setGravity(Gravity.RIGHT);
        scaleRow.addView(sMin, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        scaleRow.addView(sDef, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sliderWrap.addView(scaleRow);
        card2.addView(sliderWrap);

        iconSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int newDp = AppGridOrderHelper.clampGridIconDp(AppGridOrderHelper.MIN_GRID_ICON_DP + progress * 2);
                tvVal.setText(newDp + " dp");
                host.setGridIconDp(newDp);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        sDef.setOnClickListener(v -> {
            int defDp = AppGridOrderHelper.DEFAULT_GRID_ICON_DP;
            iconSeek.setProgress((defDp - AppGridOrderHelper.MIN_GRID_ICON_DP) / 2);
            tvVal.setText(defDp + " dp");
            host.setGridIconDp(defDp);
        });
        addIosGroupFooter(act, pane, "Bấm nút 'Sắp xếp' ngay trên màn hình ứng dụng để đổi vị trí từng icon.");
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 2: Định vị GPS (Tách riêng 100%, chuẩn iOS)
    // ---------------------------------------------------------------------------------------------
    private static void renderGpsTab(
            final Activity act,
            LinearLayout pane,
            final HostBridge host,
            final Runnable rerender,
            final TextView[] liveGpsViews) {
        addIosGroupHeader(act, pane, "THÔNG TIN VỆ TINH GPS TRỰC TIẾP", true);
        LinearLayout infoCard = createIosGroupCard(act, pane);
        liveGpsViews[0] = addIosValueRow(act, infoCard, "Trạng thái tín hiệu", host.getGpsSignalStatusText(), IOS_GREEN, true);
        liveGpsViews[1] = addIosValueRow(act, infoCard, "Giờ đồng bộ GPS", host.getGpsFixTimeText(), IOS_LABEL_PRIMARY, false);
        liveGpsViews[2] = addIosValueRow(act, infoCard, "Độ chính xác / Nguồn", host.getGpsDetailText(), IOS_LABEL_PRIMARY, false);
        liveGpsViews[3] = addIosValueRow(act, infoCard, "Tốc độ GPS",
                "Gốc " + host.getRawGpsSpeedKmh() + " • Hiển thị " + host.getDisplaySpeedKmh() + " km/h",
                IOS_LABEL_SECONDARY, false);
        updateLiveGpsViews(host, liveGpsViews);

        addIosHairline(act, infoCard);
        LinearLayout btnRow = createIosRowContainer(act, true);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView btnRef = makeIosPillButton(act, "Làm mới tín hiệu GPS", 0x1E30D158, 0xFF30D158);
        btnRef.setOnClickListener(v -> {
            host.refreshGpsNow();
            rerender.run();
        });
        TextView btnLoc = makeIosPillButton(act, "Vị trí Android", 0xFF2C2C2E, IOS_LABEL_PRIMARY);
        btnLoc.setOnClickListener(v -> host.openLocationSystemSettings());
        btnRow.addView(btnRef, new LinearLayout.LayoutParams(0, dp(act, 34), 1f));
        LinearLayout.LayoutParams locLp = new LinearLayout.LayoutParams(0, dp(act, 34), 0.85f);
        locLp.leftMargin = dp(act, 8);
        btnRow.addView(btnLoc, locLp);
        infoCard.addView(btnRow);

        addIosGroupHeader(act, pane, "ỔN ĐỊNH & LỌC NHIỄU GPS", false);
        LinearLayout filterCard = createIosGroupCard(act, pane);
        addIosSwitchRow(act, filterCard,
                "Giảm độ trễ GPS (Mượt chuyển động)",
                "Giữ vị trí & hướng xe chuyển động ổn định khi tín hiệu chậm",
                host.isGpsLagReductionEnabled(), true,
                enabled -> {
                    host.setGpsLagReductionEnabled(enabled);
                    rerender.run();
                });
        addIosSwitchRow(act, filterCard,
                "Khử nhiễu GPS thông minh",
                "Lọc nhảy tọa độ sai, sai số >100m & giữ 0 km/h khi đứng yên",
                host.isGpsDenoiseEnabled(), false,
                enabled -> {
                    host.setGpsDenoiseEnabled(enabled);
                    rerender.run();
                });

        addIosGroupHeader(act, pane, "HIỆU CHỈNH TỐC ĐỘ GPS", false);
        LinearLayout calCard = createIosGroupCard(act, pane);
        LinearLayout calBox = createIosRowContainer(act, true);
        calBox.setOrientation(LinearLayout.VERTICAL);

        LinearLayout calTop = new LinearLayout(act);
        calTop.setOrientation(LinearLayout.HORIZONTAL);
        calTop.setGravity(Gravity.CENTER_VERTICAL);
        calTop.addView(makeIosRowTitle(act, "Bù trừ so với đồng hồ xe"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView tvOffsetBadge = makeIosBadgePill(act,
                TripTelemetryTracker.formatSpeedOffset(host.getGpsSpeedOffsetKmh()), true);
        calTop.addView(tvOffsetBadge);
        calBox.addView(calTop);

        final SeekBar offsetSeek = new SeekBar(act);
        styleIosSeekBar(act, offsetSeek);
        offsetSeek.setMax(20);
        offsetSeek.setProgress(Math.max(0, Math.min(20, host.getGpsSpeedOffsetKmh() + 10)));
        LinearLayout.LayoutParams osLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        osLp.topMargin = dp(act, 8);
        calBox.addView(offsetSeek, osLp);

        LinearLayout fineRow = new LinearLayout(act);
        fineRow.setOrientation(LinearLayout.HORIZONTAL);
        fineRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        frLp.topMargin = dp(act, 8);

        TextView btnMinus = makeIosPillButton(act, "−1", 0xFF2C2C2E, IOS_LABEL_PRIMARY);
        TextView btnZero = makeIosPillButton(act, "Về 0 km/h", 0xFF2C2C2E, IOS_BLUE);
        TextView btnPlus = makeIosPillButton(act, "+1", 0xFF2C2C2E, IOS_LABEL_PRIMARY);
        fineRow.addView(btnMinus, new LinearLayout.LayoutParams(0, dp(act, 34), 1f));
        LinearLayout.LayoutParams zLp = new LinearLayout.LayoutParams(0, dp(act, 34), 1.3f);
        zLp.leftMargin = dp(act, 8);
        zLp.rightMargin = dp(act, 8);
        fineRow.addView(btnZero, zLp);
        fineRow.addView(btnPlus, new LinearLayout.LayoutParams(0, dp(act, 34), 1f));
        calBox.addView(fineRow, frLp);
        calCard.addView(calBox);

        final boolean[] syncingSlider = {false};
        final Runnable refreshOffsetUi = () -> {
            int off = host.getGpsSpeedOffsetKmh();
            tvOffsetBadge.setText(TripTelemetryTracker.formatSpeedOffset(off));
            syncingSlider[0] = true;
            offsetSeek.setProgress(Math.max(0, Math.min(20, off + 10)));
            syncingSlider[0] = false;
            updateLiveGpsViews(host, liveGpsViews);
        };
        offsetSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || syncingSlider[0]) return;
                host.setGpsSpeedOffsetKmh(progress - 10);
                tvOffsetBadge.setText(TripTelemetryTracker.formatSpeedOffset(host.getGpsSpeedOffsetKmh()));
                updateLiveGpsViews(host, liveGpsViews);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        btnMinus.setOnClickListener(v -> {
            host.setGpsSpeedOffsetKmh(host.getGpsSpeedOffsetKmh() - 1);
            refreshOffsetUi.run();
        });
        btnPlus.setOnClickListener(v -> {
            host.setGpsSpeedOffsetKmh(host.getGpsSpeedOffsetKmh() + 1);
            refreshOffsetUi.run();
        });
        btnZero.setOnClickListener(v -> {
            host.setGpsSpeedOffsetKmh(0);
            refreshOffsetUi.run();
        });

        addIosGroupHeader(act, pane, "LỊCH SỬ DI CHUYỂN GPS", false);
        LinearLayout histCard = createIosGroupCard(act, pane);
        addIosSwitchRow(act, histCard,
                "Lưu lịch sử di chuyển",
                "Tự động đo quãng đường chuyến đi & tốc độ trung bình",
                host.isGpsTrackHistoryEnabled(), true,
                enabled -> {
                    host.setGpsTrackHistoryEnabled(enabled);
                    rerender.run();
                });
        addIosDisclosureRow(act, histCard,
                "Đặt lại số đo chuyến đi hiện tại", null, null, false, false,
                () -> {
                    host.resetTripOdometer();
                    rerender.run();
                });
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 3: Cài đặt Bản đồ (Tách riêng 100%, chuẩn iOS)
    // ---------------------------------------------------------------------------------------------
    private static void renderMapTab(
            final Activity act, LinearLayout pane, final HostBridge host, final Runnable rerender) {
        final MapDisplaySettings ms = host.getMapDisplaySettings();

        addIosGroupHeader(act, pane, "CHẾ ĐỘ BẢN ĐỒ & GÓC NHÌN", true);
        LinearLayout viewCard = createIosGroupCard(act, pane);
        addIosSegmentedRow(act, viewCard,
                new String[]{"Chuẩn", "Đêm", "Vệ tinh", "Giao thông"},
                ms.mapType, true,
                typeVal -> {
                    ms.mapType = typeVal;
                    host.setMapDarkStyle(typeVal == MapDisplaySettings.MAP_TYPE_DARK);
                    host.applyAndSaveMapDisplaySettings();
                    rerender.run();
                });
        addIosSwitchRow(act, viewCard,
                "Chế độ bản đồ 3D",
                "Tắt để chuyển sang bản đồ phẳng 2D",
                host.isMap3DEnabled(), false,
                is3D -> {
                    host.setMap3DEnabled(is3D);
                    rerender.run();
                });
        addIosSwitchRow(act, viewCard,
                "Xoay bản đồ theo đầu xe",
                "Tắt để khóa cố định hướng Bắc",
                host.isMapHeadingUp(), false,
                hUp -> {
                    host.setMapHeadingUp(hUp);
                    rerender.run();
                });

        addIosGroupHeader(act, pane, "ĐỘ SÁNG BẢN ĐỒ SÁNG (CHỐNG CHÓI)", false);
        LinearLayout dayBrightCard = createIosGroupCard(act, pane);
        LinearLayout dayBrightBox = createIosRowContainer(act, true);
        dayBrightBox.setOrientation(LinearLayout.VERTICAL);

        LinearLayout dbTop = new LinearLayout(act);
        dbTop.setOrientation(LinearLayout.HORIZONTAL);
        dbTop.setGravity(Gravity.CENTER_VERTICAL);
        dbTop.addView(makeIosRowTitle(act, "Giảm chói bản đồ Ngày"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView tvDayBrightBadge = makeIosBadgePill(act,
                Math.round(ms.dayMapBrightness * 100f) + "%", true);
        dbTop.addView(tvDayBrightBadge);
        dayBrightBox.addView(dbTop);

        final SeekBar dayBrightSeek = new SeekBar(act);
        styleIosSeekBar(act, dayBrightSeek);
        dayBrightSeek.setMax(13); // 0.35 .. 1.00 in 0.05 steps
        dayBrightSeek.setProgress(Math.max(0, Math.min(13,
                Math.round((ms.dayMapBrightness - MapDisplaySettings.MIN_DAY_BRIGHTNESS) / 0.05f))));
        LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dbLp.topMargin = dp(act, 8);
        dayBrightBox.addView(dayBrightSeek, dbLp);

        LinearLayout dbFoot = new LinearLayout(act);
        dbFoot.setOrientation(LinearLayout.HORIZONTAL);
        TextView dbLeft = makeIosSubText(act, "Rất dịu (35%)");
        TextView dbDef = makeIosSubText(act, "Mặc định xe (60%)");
        dbDef.setTextColor(IOS_BLUE);
        dbDef.setTypeface(null, Typeface.BOLD);
        dbDef.setGravity(Gravity.CENTER);
        TextView dbRight = makeIosSubText(act, "Gốc (100%)");
        dbRight.setGravity(Gravity.RIGHT);
        dbFoot.addView(dbLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dbFoot.addView(dbDef, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        dbFoot.addView(dbRight, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dayBrightBox.addView(dbFoot);
        dayBrightCard.addView(dayBrightBox);

        dayBrightSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                ms.dayMapBrightness = MapDisplaySettings.clampDayBrightness(0.35f + progress * 0.05f);
                tvDayBrightBadge.setText(Math.round(ms.dayMapBrightness * 100f) + "%");
                host.applyAndSaveMapDisplaySettings();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        dbDef.setOnClickListener(v -> {
            ms.dayMapBrightness = MapDisplaySettings.DEFAULT_DAY_BRIGHTNESS;
            dayBrightSeek.setProgress(Math.round((ms.dayMapBrightness - MapDisplaySettings.MIN_DAY_BRIGHTNESS) / 0.05f));
            tvDayBrightBadge.setText(Math.round(ms.dayMapBrightness * 100f) + "%");
            host.applyAndSaveMapDisplaySettings();
        });

        addIosGroupHeader(act, pane, "TỰ ĐỘNG THU PHÓNG THÔNG MINH", false);
        LinearLayout zoomCard = createIosGroupCard(act, pane);
        addIosSwitchRow(act, zoomCard,
                "Tự thu phóng khi dẫn đường", null,
                ms.autoZoomNav, true,
                en -> {
                    ms.autoZoomNav = en;
                    host.applyAndSaveMapDisplaySettings();
                    rerender.run();
                });
        addIosSwitchRow(act, zoomCard,
                "Tự thu phóng khi lái tự do", null,
                ms.autoZoomFree, false,
                en -> {
                    ms.autoZoomFree = en;
                    host.applyAndSaveMapDisplaySettings();
                    rerender.run();
                });

        addIosGroupHeader(act, pane, "KÍCH THƯỚC BIỂU TƯỢNG TỐC ĐỘ TRÊN BẢN ĐỒ", false);
        LinearLayout scaleCard = createIosGroupCard(act, pane);
        LinearLayout scaleBox = createIosRowContainer(act, true);
        scaleBox.setOrientation(LinearLayout.VERTICAL);

        LinearLayout scTop = new LinearLayout(act);
        scTop.setOrientation(LinearLayout.HORIZONTAL);
        scTop.setGravity(Gravity.CENTER_VERTICAL);
        scTop.addView(makeIosRowTitle(act, "Tỷ lệ vòng tốc độ trên BĐ"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView tvScaleBadge = makeIosBadgePill(act,
                String.format(Locale.US, "%.2fx", ms.speedIconScale), true);
        scTop.addView(tvScaleBadge);
        scaleBox.addView(scTop);

        final SeekBar scaleSeek = new SeekBar(act);
        styleIosSeekBar(act, scaleSeek);
        scaleSeek.setMax(11);
        scaleSeek.setProgress(Math.max(0, Math.min(11,
                Math.round((ms.speedIconScale - MapDisplaySettings.MIN_SPEED_ICON_SCALE) / 0.25f))));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = dp(act, 8);
        scaleBox.addView(scaleSeek, scLp);

        LinearLayout scFoot = new LinearLayout(act);
        scFoot.setOrientation(LinearLayout.HORIZONTAL);
        TextView scLeft = makeIosSubText(act, "0.25x");
        TextView scDef = makeIosSubText(act, "Mặc định (1.00x)");
        scDef.setTextColor(IOS_BLUE);
        scDef.setTypeface(null, Typeface.BOLD);
        scDef.setGravity(Gravity.CENTER);
        TextView scRight = makeIosSubText(act, "3.0x");
        scRight.setGravity(Gravity.RIGHT);
        scFoot.addView(scLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        scFoot.addView(scDef, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        scFoot.addView(scRight, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        scaleBox.addView(scFoot);
        scaleCard.addView(scaleBox);

        scaleSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                ms.speedIconScale = MapDisplaySettings.clampSpeedIconScale(0.25f + progress * 0.25f);
                tvScaleBadge.setText(String.format(Locale.US, "%.2fx", ms.speedIconScale));
                host.applyAndSaveMapDisplaySettings();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        scDef.setOnClickListener(v -> {
            ms.speedIconScale = MapDisplaySettings.DEFAULT_SPEED_ICON_SCALE;
            scaleSeek.setProgress(3);
            tvScaleBadge.setText("1.00x");
            host.applyAndSaveMapDisplaySettings();
        });

        addIosGroupHeader(act, pane, "MÀU ĐƯỜNG VẼ & THÀNH PHẦN BẢN ĐỒ", false);
        LinearLayout visualCard = createIosGroupCard(act, pane);
        LinearLayout colBox = createIosRowContainer(act, true);
        colBox.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < MapDisplaySettings.ROUTE_CORE_COLORS.length; i++) {
            final int cIdx = i;
            boolean sel = ms.routeColorIdx == cIdx;
            int col = MapDisplaySettings.ROUTE_CORE_COLORS[i];
            TextView bar = new TextView(act);
            bar.setText(sel ? "✓" : "");
            bar.setTextColor(0xFFFFFFFF);
            bar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            bar.setTypeface(null, Typeface.BOLD);
            bar.setGravity(Gravity.CENTER);
            bar.setBackgroundDrawable(makePanelBg(act, col, sel ? 0xFFFFFFFF : 0x26FFFFFF, 9, sel ? 2.0f : 1.0f));
            bar.setOnClickListener(v -> {
                ms.routeColorIdx = cIdx;
                host.applyAndSaveMapDisplaySettings();
                rerender.run();
            });
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, dp(act, 32), 1f);
            if (i > 0) bLp.leftMargin = dp(act, 7);
            colBox.addView(bar, bLp);
        }
        visualCard.addView(colBox);

        addIosSwitchRow(act, visualCard, "Vòng sáng biểu tượng xe", null, ms.showGpsHalo, false, en -> {
            ms.showGpsHalo = en;
            host.applyAndSaveMapDisplaySettings();
            rerender.run();
        });
        addIosSwitchRow(act, visualCard, "Hiệu ứng chuyển động tuyến", null, ms.showRouteShimmer, false, en -> {
            ms.showRouteShimmer = en;
            host.applyAndSaveMapDisplaySettings();
            rerender.run();
        });
        addIosSwitchRow(act, visualCard, "Thẻ ngã rẽ tiếp theo", null, ms.showNextTurnCallout, false, en -> {
            ms.showNextTurnCallout = en;
            host.applyAndSaveMapDisplaySettings();
            rerender.run();
        });
        addIosSwitchRow(act, visualCard, "Thanh tiến trình lộ trình", null, ms.showRouteProgressBar, false, en -> {
            ms.showRouteProgressBar = en;
            host.applyAndSaveMapDisplaySettings();
            rerender.run();
        });
        addIosSwitchRow(act, visualCard, "Thẻ thông tin điểm đến", null, ms.showDestCard, false, en -> {
            ms.showDestCard = en;
            host.applyAndSaveMapDisplaySettings();
            rerender.run();
        });
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 4: Dẫn đường (iOS InsetGrouped)
    // ---------------------------------------------------------------------------------------------
    private static void renderNavigationTab(
            final Activity act, LinearLayout pane, final HostBridge host, final Runnable rerender) {
        final MapDisplaySettings ms = host.getMapDisplaySettings();

        addIosGroupHeader(act, pane, "LỰA CHỌN TUYẾN ĐƯỜNG & CAO TỐC", true);
        LinearLayout routeCard = createIosGroupCard(act, pane);
        LinearLayout prefBox = createIosRowContainer(act, true);
        prefBox.setOrientation(LinearLayout.VERTICAL);

        LinearLayout prefHdr = new LinearLayout(act);
        prefHdr.setOrientation(LinearLayout.HORIZONTAL);
        prefHdr.setGravity(Gravity.CENTER_VERTICAL);
        prefHdr.addView(makeIosRowTitle(act, "Chiến lược tìm đường"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        prefHdr.addView(makeIosBadgePill(act,
                MapDisplaySettings.getRoutePreferenceLabel(ms.routePreference), true));
        prefBox.addView(prefHdr);

        int[] prefIds = {
                MapDisplaySettings.ROUTE_PREF_BALANCED,
                MapDisplaySettings.ROUTE_PREF_FASTEST,
                MapDisplaySettings.ROUTE_PREF_SHORTEST,
                MapDisplaySettings.ROUTE_PREF_AVOID_EXPRESSWAY,
                MapDisplaySettings.ROUTE_PREF_EXPRESSWAY
        };
        String[] prefLabels = {
                "Đa tuyến (Cân bằng)",
                "Nhanh nhất",
                "Ngắn nhất",
                "Tránh cao tốc",
                "Ưu tiên cao tốc"
        };
        LinearLayout row1 = new LinearLayout(act);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1Lp.topMargin = dp(act, 9);
        for (int i = 0; i < 3; i++) {
            final int prefVal = prefIds[i];
            addRoutePrefChip(act, row1, prefLabels[i], ms.routePreference == prefVal, i > 0, () -> {
                ms.routePreference = prefVal;
                applyRouteSettingsChange(host, rerender);
            });
        }
        prefBox.addView(row1, r1Lp);

        LinearLayout row2 = new LinearLayout(act);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = dp(act, 7);
        for (int i = 3; i < 5; i++) {
            final int prefVal = prefIds[i];
            addRoutePrefChip(act, row2, prefLabels[i], ms.routePreference == prefVal, i > 3, () -> {
                ms.routePreference = prefVal;
                applyRouteSettingsChange(host, rerender);
            });
        }
        prefBox.addView(row2, r2Lp);
        routeCard.addView(prefBox);

        addIosSwitchRow(act, routeCard,
                "Tránh trạm thu phí (BOT)",
                "Ưu tiên tuyến không thu phí khi có đường thay thế",
                ms.avoidTolls, false,
                en -> {
                    ms.avoidTolls = en;
                    applyRouteSettingsChange(host, rerender);
                });
        addIosSwitchRow(act, routeCard,
                "Hiện thẻ chọn đường trên bản đồ",
                "Chạm thẻ hoặc đường xanh nhạt để đổi lộ trình ngay khi đang đi",
                ms.showAltRoutePillsInNav, false,
                en -> {
                    ms.showAltRoutePillsInNav = en;
                    applyRouteSettingsChange(host, rerender);
                });
        addIosGroupFooter(act, pane,
                "Chế độ Đa tuyến hiển thị đồng thời cao tốc, đường nội đô (tránh cao tốc) và tuyến ngắn nhất để bạn chọn trực tiếp.");

        addIosGroupHeader(act, pane, "GOOGLE MAPS ROUTES API (TÙY CHỌN)", false);
        LinearLayout gCard = createIosGroupCard(act, pane);
        String keyBadge = ms.hasGoogleMapsApiKey()
                ? ("Đã lưu (" + MapDisplaySettings.maskApiKey(ms.googleMapsApiKey) + ")")
                : "Chưa nhập";
        addIosDisclosureRow(act, gCard,
                "Khóa Google Maps API",
                keyBadge,
                buildSimpleBadge(act, ms.hasGoogleMapsApiKey() ? IOS_GREEN : 0xFF636366),
                true, true,
                () -> showGoogleApiKeyDialog(act, ms, host, rerender));
        addIosSwitchRow(act, gCard,
                "Ưu tiên Google Routes API",
                "Tự chuyển về Valhalla / OSRM / Offline nếu chưa có khóa hoặc hết hạn mức",
                ms.preferGoogleRoutesApi, false,
                en -> {
                    ms.preferGoogleRoutesApi = en;
                    applyRouteSettingsChange(host, rerender);
                });
        addIosGroupFooter(act, pane,
                "Nhập khóa Google Cloud có bật Routes API để lấy tuyến và mật độ kẹt xe thời gian thực.");

        addIosGroupHeader(act, pane, "KHOẢNG CÁCH ĐỌC NGÃ RẼ TIẾP THEO", false);
        LinearLayout turnCard = createIosGroupCard(act, pane);
        addIosSegmentedRow(act, turnCard,
                new String[]{"20m (Sát ngã rẽ)", "50m (Khuyên dùng)"},
                ms.turnAlertDistMeters <= 25 ? 0 : 1, true,
                idx -> {
                    ms.turnAlertDistMeters = (idx == 0) ? 20 : 50;
                    host.applyAndSaveMapDisplaySettings();
                    rerender.run();
                });

        addIosGroupHeader(act, pane, "ĐỘ NHẠY TÍNH LẠI TUYẾN ĐƯỜNG", false);
        LinearLayout sensCard = createIosGroupCard(act, pane);
        addIosSegmentedRow(act, sensCard,
                new String[]{"Thấp", "Trung bình", "Cao"},
                ms.rerouteSensitivity, true,
                sVal -> {
                    ms.rerouteSensitivity = sVal;
                    host.applyAndSaveMapDisplaySettings();
                    rerender.run();
                });
        addIosGroupFooter(act, pane, "Tự tìm lộ trình mới hướng về đích khi bạn đi lệch tuyến (Cao = đổi nhanh nhất).");

        addIosGroupHeader(act, pane, "GIỌNG NÓI CHỈ ĐƯỜNG", false);
        LinearLayout voiceCard = createIosGroupCard(act, pane);
        addIosSwitchRow(act, voiceCard,
                "Giọng nói dẫn đường thông minh",
                "Đọc rõ rẽ trái, rẽ phải và giữ làn cao tốc",
                host.isVoiceNavEnabled(), true,
                en -> {
                    host.setVoiceNavEnabled(en);
                    rerender.run();
                });
        addIosSwitchRow(act, voiceCard,
                "Nhắc vượt quá giới hạn tốc độ",
                "Phát giọng nhắc 'Bạn đã vượt quá giới hạn tốc độ'",
                host.isOverspeedVoiceEnabled(), false,
                en -> {
                    host.setOverspeedVoiceEnabled(en);
                    rerender.run();
                });
        addIosSwitchRow(act, voiceCard,
                "Báo camera phạt nguội & đổi tốc độ",
                "Đọc 'Phía trước có camera phạt nguội' và 'Tốc độ giới hạn'",
                host.isVietmapAlertVoiceEnabled(), false,
                en -> {
                    host.setVietmapAlertVoiceEnabled(en);
                    rerender.run();
                });
        int activeVoiceProfile = VoiceNavigator.clampVoiceProfile(host.getVoiceProfile());
        addIosVoiceProfileRow(act, voiceCard, activeVoiceProfile, profile -> {
            host.setVoiceProfile(profile);
            host.previewCameraVoiceSample();
            rerender.run();
        });
        addIosDisclosureRow(act, voiceCard,
                "Nghe thử đầy đủ (Camera & Vượt tốc độ)", null, null, false, true,
                host::previewVoiceNavigationSample);
    }

    private static void applyRouteSettingsChange(HostBridge host, Runnable rerender) {
        host.applyAndSaveMapDisplaySettings();
        if (host instanceof RouteSettingsBridge) {
            ((RouteSettingsBridge) host).onRoutePreferencesChanged();
        }
        rerender.run();
    }

    private static void addRoutePrefChip(
            Activity act,
            LinearLayout row,
            String label,
            boolean selected,
            boolean hasLeftGap,
            final Runnable onClick) {
        TextView chip = new TextView(act);
        chip.setText(label);
        chip.setTextColor(selected ? 0xFFFFFFFF : 0xFFD1D1D6);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        chip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(true);
        chip.setPadding(dp(act, 8), 0, dp(act, 8), 0);
        chip.setBackgroundDrawable(selected
                ? makePanelBg(act, IOS_BLUE, 0x3393C5FD, 9, 1.2f)
                : makePanelBg(act, 0xFF2C2C2E, 0x1AFFFFFF, 9, 1.0f));
        chip.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(act, 34), 1f);
        if (hasLeftGap) lp.leftMargin = dp(act, 7);
        row.addView(chip, lp);
    }

    private static void showGoogleApiKeyDialog(
            final Activity act,
            final MapDisplaySettings ms,
            final HostBridge host,
            final Runnable rerender) {
        if (act == null || act.isFinishing()) return;
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(act, 14);
        box.setPadding(pad, pad, pad, pad);
        box.setBackgroundDrawable(makePanelBg(act, 0xFF1C1C1E, 0x30FFFFFF, 16));

        TextView title = new TextView(act);
        title.setText("Khóa Google Maps Routes API");
        title.setTextColor(IOS_LABEL_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTypeface(null, Typeface.BOLD);
        box.addView(title);

        TextView sub = makeIosSubText(act, "Dán khóa API từ Google Cloud Console (bật Routes API). Bỏ trống để dùng bản đồ mở miễn phí.");
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(act, 4);
        box.addView(sub, subLp);

        final EditText edKey = new EditText(act);
        edKey.setHint("AIza...");
        edKey.setHintTextColor(0xFF6B7280);
        edKey.setTextColor(0xFFFFFFFF);
        edKey.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        edKey.setSingleLine(true);
        edKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edKey.setPadding(dp(act, 10), dp(act, 9), dp(act, 10), dp(act, 9));
        edKey.setBackgroundDrawable(makePanelBg(act, 0xFF2C2C2E, 0x26FFFFFF, 10));
        if (ms.googleMapsApiKey != null && !ms.googleMapsApiKey.isEmpty()) {
            edKey.setText(ms.googleMapsApiKey);
            edKey.setSelection(ms.googleMapsApiKey.length());
        }
        LinearLayout.LayoutParams edLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        edLp.topMargin = dp(act, 10);
        box.addView(edKey, edLp);

        LinearLayout btnRow = new LinearLayout(act);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(act, 12);

        TextView btnPaste = makeIosPillButton(act, "Dán", 0xFF2C2C2E, IOS_BLUE);
        TextView btnClear = makeIosPillButton(act, "Xóa", 0x28FF453A, 0xFFFF6961);
        TextView btnCancel = makeIosPillButton(act, "Hủy", 0xFF2C2C2E, IOS_LABEL_PRIMARY);
        TextView btnSave = makeIosPillButton(act, "Lưu", IOS_BLUE, 0xFFFFFFFF);

        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(act, 36), 0.85f);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, dp(act, 36), 0.85f);
        cLp.leftMargin = dp(act, 7);
        LinearLayout.LayoutParams xLp = new LinearLayout.LayoutParams(0, dp(act, 36), 0.85f);
        xLp.leftMargin = dp(act, 7);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, dp(act, 36), 1.15f);
        sLp.leftMargin = dp(act, 7);
        btnRow.addView(btnPaste, pLp);
        btnRow.addView(btnClear, cLp);
        btnRow.addView(btnCancel, xLp);
        btnRow.addView(btnSave, sLp);
        box.addView(btnRow, brLp);

        final TypingDialog dlg = new TypingDialog(act, box, false);
        btnPaste.setOnClickListener(v -> {
            try {
                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip()) {
                    ClipData clip = cm.getPrimaryClip();
                    if (clip != null && clip.getItemCount() > 0) {
                        CharSequence txt = clip.getItemAt(0).coerceToText(act);
                        if (txt != null) {
                            String pasted = txt.toString().trim();
                            edKey.setText(pasted);
                            edKey.setSelection(pasted.length());
                            return;
                        }
                    }
                }
                Toast.makeText(act, "Bộ nhớ tạm trống", Toast.LENGTH_SHORT).show();
            } catch (Exception ignored) {
            }
        });
        btnClear.setOnClickListener(v -> {
            ms.googleMapsApiKey = "";
            applyRouteSettingsChange(host, rerender);
            dlg.dismiss();
            Toast.makeText(act, "Đã xóa khóa Google Maps API", Toast.LENGTH_SHORT).show();
        });
        btnCancel.setOnClickListener(v -> dlg.dismiss());
        Runnable save = () -> {
            ms.googleMapsApiKey = edKey.getText() != null ? edKey.getText().toString().trim() : "";
            if (!ms.googleMapsApiKey.isEmpty()) {
                ms.preferGoogleRoutesApi = true;
            }
            applyRouteSettingsChange(host, rerender);
            dlg.dismiss();
            Toast.makeText(act,
                    ms.hasGoogleMapsApiKey()
                            ? "Đã lưu khóa Google Routes API"
                            : "Đã xóa khóa — dùng bản đồ mở",
                    Toast.LENGTH_SHORT).show();
        };
        btnSave.setOnClickListener(v -> save.run());
        dlg.addInput(edKey, OneSideKeyboardHelper.Purpose.text("Khóa API, bắt đầu bằng AIza...", "Lưu"), save);
        dlg.typeInto(edKey);
        dlg.show();
    }

    private static void addIosVoiceProfileRow(
            Activity act,
            LinearLayout groupCard,
            int activeProfile,
            final IndexClick listener) {
        addIosHairline(act, groupCard);
        LinearLayout row = createIosRowContainer(act, false);
        row.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleTv = makeIosRowTitle(act, "Giọng đọc chỉ đường");
        titleTv.setTypeface(null, Typeface.BOLD);
        header.addView(titleTv,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView badge = makeIosBadgePill(act,
                VoiceNavigator.getVoiceProfileDisplayLabel(activeProfile), true);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.leftMargin = dp(act, 8);
        header.addView(badge, bLp);
        row.addView(header);

        final int cyanAccent = 0xFF22D3EE;
        String[] femaleLabels = {
                "Giọng nữ Miền Nam (Thục Đoan)",
                "Giọng nữ Miền Bắc (Google Nữ)"
        };
        int[] femaleIds = {
                VoiceNavigator.VOICE_PROFILE_SOUTH_FEMALE,
                VoiceNavigator.VOICE_PROFILE_NORTH_FEMALE
        };
        for (int i = 0; i < femaleIds.length; i++) {
            final int pid = femaleIds[i];
            boolean sel = (pid == activeProfile);

            LinearLayout card = new LinearLayout(act);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(act, 12), dp(act, 9), dp(act, 10), dp(act, 9));
            card.setClickable(true);
            card.setFocusable(true);
            card.setBackgroundDrawable(sel
                    ? makePanelBg(act, 0xFF1A252E, cyanAccent, 12, 1.5f)
                    : makePanelBg(act, 0xFF25262B, 0x1FFFFFFF, 12, 1.0f));

            ImageView radioIv = new ImageView(act);
            radioIv.setImageDrawable(buildVoiceRadioDrawable(act, sel, cyanAccent));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(dp(act, 20), dp(act, 20));
            rLp.rightMargin = dp(act, 11);
            card.addView(radioIv, rLp);

            TextView labelTv = new TextView(act);
            labelTv.setText(femaleLabels[i]);
            labelTv.setTextColor(0xFFFFFFFF);
            labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            labelTv.setTypeface(null, Typeface.BOLD);
            labelTv.setSingleLine(true);
            card.addView(labelTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ImageView playBtn = new ImageView(act);
            playBtn.setImageDrawable(buildVoicePlayButtonDrawable(act, sel, cyanAccent));
            playBtn.setClickable(true);
            playBtn.setFocusable(true);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(act, 32), dp(act, 32));
            pLp.leftMargin = dp(act, 10);
            card.addView(playBtn, pLp);

            View.OnClickListener selectAndPreview = v -> listener.onIndex(pid);
            card.setOnClickListener(selectAndPreview);
            playBtn.setOnClickListener(selectAndPreview);

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.topMargin = dp(act, i == 0 ? 9 : 7);
            row.addView(card, cardLp);
        }

        groupCard.addView(row);
    }

    private static Drawable buildVoiceRadioDrawable(Activity act, boolean selected, int accentColor) {
        int px = dp(act, 20);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = px * 0.5f;
        float cy = px * 0.5f;

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Math.max(2f, dp(act, 1.8f)));
        ring.setColor(selected ? accentColor : 0xFF6B7280);
        c.drawCircle(cx, cy, px * 0.40f, ring);

        if (selected) {
            Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            dot.setStyle(Paint.Style.FILL);
            dot.setColor(accentColor);
            c.drawCircle(cx, cy, px * 0.21f, dot);
        }
        return new BitmapDrawable(act.getResources(), bmp);
    }

    private static Drawable buildVoicePlayButtonDrawable(Activity act, boolean selected, int accentColor) {
        int px = dp(act, 32);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = px * 0.5f;
        float cy = px * 0.5f;

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(selected ? 0x2E22D3EE : 0xFF32343B);
        c.drawCircle(cx, cy, px * 0.46f, fill);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Math.max(1.2f, dp(act, selected ? 1.3f : 0.9f)));
        ring.setColor(selected ? accentColor : 0x24FFFFFF);
        c.drawCircle(cx, cy, px * 0.45f, ring);

        Paint tri = new Paint(Paint.ANTI_ALIAS_FLAG);
        tri.setStyle(Paint.Style.FILL);
        tri.setColor(selected ? accentColor : 0xFFD1D5DB);
        Path p = new Path();
        float triHalfH = px * 0.17f;
        float triLeft = cx - px * 0.09f;
        float triRight = cx + px * 0.17f;
        p.moveTo(triLeft, cy - triHalfH);
        p.lineTo(triRight, cy);
        p.lineTo(triLeft, cy + triHalfH);
        p.close();
        c.drawPath(p, tri);
        return new BitmapDrawable(act.getResources(), bmp);
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 5: Âm thanh & Bluetooth (iOS InsetGrouped)
    // ---------------------------------------------------------------------------------------------
    private static void renderAudioTab(
            final Activity act, LinearLayout pane, final HostBridge host,
            final Dialog dialog, final Runnable rerender) {
        addIosGroupHeader(act, pane, "PHÁT NHẠC & TRỘN ÂM", true);
        LinearLayout card1 = createIosGroupCard(act, pane);
        addIosSwitchRow(act, card1,
                "Phát nhạc nền khi rời ứng dụng",
                "Giữ nhạc tiếp tục phát khi mở VietMap hoặc app khác",
                host.isBackgroundAudioEnabled(), true,
                en -> {
                    host.setBackgroundAudioEnabled(en);
                    rerender.run();
                });
        addIosSwitchRow(act, card1,
                "Trộn âm Bluetooth song song",
                "Chỉ giảm nhẹ nhạc khi điện thoại báo cảnh báo/dẫn đường",
                host.isBtParallelAudioEnabled(), false,
                en -> {
                    host.setBtParallelAudioEnabled(en);
                    rerender.run();
                });
        addIosSwitchRow(act, card1,
                "Tự phát bài gợi ý tiếp theo (YouTube)",
                "Tắt để phát tuần tự theo danh sách hiện tại",
                host.isRandomNextEnabled(), false,
                en -> {
                    host.setRandomNextEnabled(en);
                    rerender.run();
                });

        addIosGroupHeader(act, pane, "KẾT NỐI LOA XE & ĐIỆN THOẠI", false);
        LinearLayout card2 = createIosGroupCard(act, pane);
        addIosDisclosureRow(act, card2,
                "Quản lý & ghép đôi Bluetooth", null,
                buildSimpleBadge(act, 0xFF0A84FF), true, true,
                () -> {
                    dialog.dismiss();
                    host.openBluetoothManager();
                });
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 6: Phím & Thanh trái (iOS InsetGrouped)
    // ---------------------------------------------------------------------------------------------
    private static void renderDockTab(
            final Activity act, LinearLayout pane, final HostBridge host,
            final Dialog dialog, final Runnable rerender) {
        addIosGroupHeader(act, pane, "PHÍM ẢO BÊN TRÁI MÀN HÌNH", true);
        LinearLayout vnavCard = createIosGroupCard(act, pane);
        addIosSwitchRow(act, vnavCard,
                "Bật phím ảo cạnh trái",
                "Quay lại, Trang chủ, Đa nhiệm & Âm lượng trên mọi app",
                host.isVirtualNavEnabled(), true,
                en -> {
                    host.setVirtualNavEnabled(en);
                    rerender.run();
                });
        if (!host.isAccessibilityBackReady()) {
            addIosDisclosureRow(act, vnavCard,
                    "Kích hoạt Trợ năng (cho nút Quay lại ngoài app)", null, null, false, true,
                    () -> {
                        dialog.dismiss();
                        host.openAccessibilitySettings();
                    });
        }

        addIosGroupHeader(act, pane, "THANH CÔNG CỤ TRÁI (DOCK)", false);
        LinearLayout dockCard = createIosGroupCard(act, pane);
        addIosDisclosureRow(act, dockCard,
                "Thêm / Bớt & Sắp xếp thanh trái",
                host.getDockItemCount() + " icon • " + host.getDockWidthDp() + " dp",
                buildSimpleBadge(act, 0xFF5E5CE6), true, true,
                () -> {
                    dialog.dismiss();
                    host.openDockCustomizeDialog();
                });

        addIosGroupHeader(act, pane, "BÀN PHÍM CỦA APP NẰM BÊN NÀO", false);
        LinearLayout kbCard = createIosGroupCard(act, pane);
        addIosSegmentedRow(act, kbCard,
                new String[]{"Bên phải", "Bên trái"},
                host.getSideKeyboardMode() == OneSideKeyboardHelper.MODE_LEFT ? 1 : 0, true,
                sel -> {
                    host.setSideKeyboardMode(
                            sel == 1 ? OneSideKeyboardHelper.MODE_LEFT : OneSideKeyboardHelper.MODE_RIGHT);
                    rerender.run();
                });
        addIosGroupFooter(act, pane, "App chỉ dùng bàn phím này, không bật bàn phím của màn hình.");
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 7: iPhone & Hệ thống (Tách riêng phần QR iPhone + Hệ thống Android ra khỏi Giới thiệu)
    // ---------------------------------------------------------------------------------------------
    private static void renderSystemTab(
            final Activity act, LinearLayout pane, final HostBridge host, final Dialog dialog) {
        addIosGroupHeader(act, pane, "ĐIỀU KHIỂN & TÌM ĐƯỜNG TỪ IPHONE", true);
        LinearLayout qrCard = createIosGroupCard(act, pane);
        addIosDisclosureRow(act, qrCard,
                "Mở bảng mã QR kết nối iPhone", "iOS Camera",
                buildSimpleBadge(act, 0xFF0A84FF), true, true,
                () -> {
                    dialog.dismiss();
                    host.openRemoteQrSheet();
                });
        addIosGroupFooter(act, pane,
                "Quét mã QR bằng Camera iPhone qua Điểm phát cá nhân iPhone hoặc Wi-Fi đầu xe để gửi điểm đến và chọn nhạc.");

        addIosGroupHeader(act, pane, "HỆ THỐNG ANDROID & MÀN HÌNH CHÍNH", false);
        LinearLayout sysCard = createIosGroupCard(act, pane);
        addIosDisclosureRow(act, sysCard,
                "Đặt làm Màn hình chính mặc định (Home)", null,
                buildSimpleBadge(act, 0xFFFF9F0A), true, false,
                () -> {
                    dialog.dismiss();
                    host.openDefaultHomePicker();
                });
        addIosDisclosureRow(act, sysCard,
                "Mở Cài đặt Hệ thống Android", "Wi-Fi, Mạng, Giờ...",
                buildSimpleBadge(act, 0xFF636366), false, false,
                () -> {
                    dialog.dismiss();
                    host.openAndroidSystemSettings();
                });
        addIosDisclosureRow(act, sysCard,
                "Chẩn đoán & đo tốc độ máy", "Nhạc lỗi, app giật",
                buildSimpleBadge(act, 0xFF34C759), false, false,
                () -> {
                    dialog.dismiss();
                    host.openDiagnostics();
                });
    }

    // ---------------------------------------------------------------------------------------------
    // TAB 8: Giới thiệu (100% iOS-style Hero Showcase + About Table + Chứng nhận chuẩn Apple)
    // ---------------------------------------------------------------------------------------------
    private static void renderAboutTab(
            final Activity act, LinearLayout pane, final HostBridge host) {
        // 1. iOS Hero App & Author Card
        LinearLayout heroCard = new LinearLayout(act);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        heroCard.setGravity(Gravity.CENTER_HORIZONTAL);
        heroCard.setPadding(dp(act, 16), dp(act, 16), dp(act, 16), dp(act, 14));
        heroCard.setBackgroundDrawable(makePanelBg(act, IOS_BG_GROUP_CARD, 0x22FFFFFF, 14));

        ImageView heroIcon = new ImageView(act);
        heroIcon.setImageDrawable(CarPlayIcons.createSquircleIcon(act, CarPlayIcons.ICON_HOME, 54));
        heroCard.addView(heroIcon, new LinearLayout.LayoutParams(dp(act, 54), dp(act, 54)));

        LinearLayout nameLine = new LinearLayout(act);
        nameLine.setOrientation(LinearLayout.HORIZONTAL);
        nameLine.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams nlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlLp.topMargin = dp(act, 10);

        TextView tvApp = new TextView(act);
        tvApp.setText("Toyota");
        tvApp.setTextColor(IOS_LABEL_PRIMARY);
        tvApp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        tvApp.setTypeface(null, Typeface.BOLD);
        nameLine.addView(tvApp);

        ImageView sealIv = new ImageView(act);
        sealIv.setImageDrawable(buildCertificateEmblem(act, 2, 18));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(dp(act, 18), dp(act, 18));
        sLp.leftMargin = dp(act, 6);
        nameLine.addView(sealIv, sLp);
        heroCard.addView(nameLine, nlLp);

        TextView tvDev = new TextView(act);
        tvDev.setText("Tác giả: Cường Trịnh  •  Chính chủ xác thực");
        tvDev.setTextColor(IOS_BLUE);
        tvDev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
        tvDev.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams devLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        devLp.topMargin = dp(act, 3);
        heroCard.addView(tvDev, devLp);

        TextView tvVer = new TextView(act);
        tvVer.setText("Corolla Altis 2012  •  Phiên bản " + host.getAppVersionLabel());
        tvVer.setTextColor(IOS_LABEL_SECONDARY);
        tvVer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.topMargin = dp(act, 2);
        heroCard.addView(tvVer, verLp);

        LinearLayout.LayoutParams hcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hcLp.topMargin = dp(act, 2);
        pane.addView(heroCard, hcLp);

        // 2. iOS About Table
        addIosGroupHeader(act, pane, "THÔNG TIN ỨNG DỤNG", false);
        LinearLayout infoTable = createIosGroupCard(act, pane);
        addIosValueRow(act, infoTable, "Tên ứng dụng", "Toyota", IOS_LABEL_SECONDARY, true);
        addIosValueRow(act, infoTable, "Tên xe", "Corolla Altis 2012", IOS_LABEL_PRIMARY, false);
        addIosValueRow(act, infoTable, "Phiên bản", host.getAppVersionLabel(), IOS_LABEL_SECONDARY, false);
        addIosValueRow(act, infoTable, "Nhà phát triển", "Cường Trịnh", IOS_LABEL_PRIMARY, false);
        addIosValueRow(act, infoTable, "Nền tảng hỗ trợ", "Android 4.2 – 15 (API 16–37)", IOS_LABEL_SECONDARY, false);

        // 3. iOS Standard Grouped Certificate List
        addIosGroupHeader(act, pane, "TIÊU CHUẨN & CHỨNG NHẬN", false);
        LinearLayout certTable = createIosGroupCard(act, pane);
        String[] certTitles = {
                "An toàn & Quyền riêng tư",
                "Bản quyền Cường Trịnh",
                "Chuẩn Đầu xe Android",
                "Hoạt động Online / Offline"
        };
        String[] certSubs = {
                "Không thu thập hay chia sẻ dữ liệu cá nhân",
                "Phát hành & ký số APK xác thực",
                "Tương thích màn hình ngang, USB & Bluetooth",
                "Tự động bản đồ dẫn đường & tải nhạc USB"
        };
        for (int i = 0; i < certTitles.length; i++) {
            addIosCertRow(act, certTable, i, certTitles[i], certSubs[i], i == 0);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Apple iOS InsetGrouped UI Building Blocks
    // ---------------------------------------------------------------------------------------------
    private static void addIosGroupHeader(Activity act, LinearLayout pane, String title, boolean isFirst) {
        TextView tv = new TextView(act);
        tv.setText(title);
        tv.setTextColor(IOS_LABEL_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        tv.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(act, 10);
        lp.topMargin = dp(act, isFirst ? 2 : 14);
        lp.bottomMargin = dp(act, 5);
        pane.addView(tv, lp);
    }

    private static void addIosGroupFooter(Activity act, LinearLayout pane, String text) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(IOS_LABEL_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setLineSpacing(dp(act, 2), 1.0f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(act, 10);
        lp.rightMargin = dp(act, 8);
        lp.topMargin = dp(act, 5);
        pane.addView(tv, lp);
    }

    private static LinearLayout createIosGroupCard(Activity act, LinearLayout pane) {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundDrawable(makePanelBg(act, IOS_BG_GROUP_CARD, 0x1AFFFFFF, 13));
        pane.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    private static void addIosHairline(Activity act, LinearLayout groupCard) {
        View line = new View(act);
        line.setBackgroundColor(IOS_DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.leftMargin = dp(act, 14);
        groupCard.addView(line, lp);
    }

    private static LinearLayout createIosRowContainer(Activity act, boolean isFirst) {
        LinearLayout row = new LinearLayout(act);
        row.setPadding(dp(act, 14), dp(act, 12), dp(act, 14), dp(act, 12));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private static TextView makeIosRowTitle(Activity act, String text) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(IOS_LABEL_PRIMARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        return tv;
    }

    private static TextView makeIosSubText(Activity act, String text) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(IOS_LABEL_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.8f);
        return tv;
    }

    private static TextView makeIosBadgePill(Activity act, String text, boolean accentBlue) {
        TextView badge = new TextView(act);
        badge.setText(text);
        badge.setTextColor(accentBlue ? IOS_BLUE : IOS_LABEL_PRIMARY);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setPadding(dp(act, 9), dp(act, 3), dp(act, 9), dp(act, 3));
        badge.setBackgroundDrawable(makePanelBg(act, accentBlue ? 0x1F0A84FF : 0xFF2C2C2E, 0x00000000, 8));
        return badge;
    }

    private static void addIosSwitchRow(
            Activity act,
            LinearLayout groupCard,
            String title,
            String subtitle,
            final boolean checked,
            boolean isFirst,
            final ToggleChoice listener) {
        if (!isFirst) addIosHairline(act, groupCard);
        LinearLayout row = createIosRowContainer(act, isFirst);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);

        LinearLayout textCol = new LinearLayout(act);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(makeIosRowTitle(act, title));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = makeIosSubText(act, subtitle);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(act, 2);
            textCol.addView(sub, slp);
        }
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.rightMargin = dp(act, 10);
        row.addView(textCol, tcLp);

        ImageView sw = new ImageView(act);
        sw.setImageDrawable(buildIosSwitchDrawable(act, checked));
        row.addView(sw, new LinearLayout.LayoutParams(dp(act, 52), dp(act, 30)));
        row.setOnClickListener(v -> listener.onChanged(!checked));
        groupCard.addView(row);
    }

    private static void addIosSegmentedRow(
            Activity act,
            LinearLayout groupCard,
            String[] labels,
            int activeIdx,
            boolean isFirst,
            final IndexClick listener) {
        if (!isFirst) addIosHairline(act, groupCard);
        LinearLayout row = createIosRowContainer(act, isFirst);
        row.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout track = new LinearLayout(act);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setPadding(dp(act, 3), dp(act, 3), dp(act, 3), dp(act, 3));
        track.setBackgroundDrawable(makePanelBg(act, 0xFF2C2C2E, 0x00000000, 10));

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean sel = (i == activeIdx);
            TextView seg = new TextView(act);
            seg.setText(labels[i]);
            seg.setTextColor(sel ? 0xFFFFFFFF : 0xFFD1D1D6);
            seg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.6f);
            seg.setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
            seg.setGravity(Gravity.CENTER);
            seg.setSingleLine(true);
            seg.setPadding(dp(act, 8), 0, dp(act, 8), 0);
            if (sel) {
                seg.setBackgroundDrawable(makePanelBg(act, 0xFF636366, 0x20FFFFFF, 8));
            }
            seg.setOnClickListener(v -> listener.onIndex(idx));
            track.addView(seg, new LinearLayout.LayoutParams(0, dp(act, 36), 1f));
        }
        row.addView(track, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        groupCard.addView(row);
    }

    private static void addIosDisclosureRow(
            Activity act,
            LinearLayout groupCard,
            String title,
            String value,
            Drawable iconBadge,
            boolean isFirst,
            boolean isAccentBlue,
            final Runnable action) {
        if (!isFirst) addIosHairline(act, groupCard);
        LinearLayout row = createIosRowContainer(act, isFirst);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);

        if (iconBadge != null) {
            ImageView iv = new ImageView(act);
            iv.setImageDrawable(iconBadge);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(act, 28), dp(act, 28));
            ilp.rightMargin = dp(act, 10);
            row.addView(iv, ilp);
        }

        TextView tvTitle = makeIosRowTitle(act, title);
        if (isAccentBlue && iconBadge == null) {
            tvTitle.setTextColor(IOS_BLUE);
        }
        row.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (value != null && !value.isEmpty()) {
            TextView tvVal = makeIosSubText(act, value);
            tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.rightMargin = dp(act, 6);
            row.addView(tvVal, vlp);
        }

        TextView chev = new TextView(act);
        chev.setText("›");
        chev.setTextColor(0xFF636366);
        chev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        chev.setTypeface(null, Typeface.BOLD);
        row.addView(chev);

        row.setOnClickListener(v -> action.run());
        groupCard.addView(row);
    }

    private static void addThemeChoiceRow(
            Activity act,
            LinearLayout groupCard,
            CockpitThemeEngine.ThemeSpec spec,
            boolean selected,
            boolean isFirst,
            final Runnable onSelect) {
        if (!isFirst) addIosHairline(act, groupCard);
        LinearLayout row = createIosRowContainer(act, isFirst);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        if (selected) {
            row.setBackgroundColor(0x1E0A84FF);
        }

        View swatch = new View(act);
        swatch.setBackgroundDrawable(CockpitThemeEngine.makeGradientRect(
                act, spec.swatchStart, spec.swatchEnd, 0x55FFFFFF, 8));
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(act, 26), dp(act, 26));
        swLp.rightMargin = dp(act, 11);
        row.addView(swatch, swLp);

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView tvTitle = makeIosRowTitle(act, spec.name);
        if (selected) {
            tvTitle.setTypeface(null, Typeface.BOLD);
        }
        col.addView(tvTitle);
        TextView tvSub = makeIosSubText(act, spec.tagline);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(act, 1);
        col.addView(tvSub, subLp);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = makeIosBadgePill(act, selected ? "✓ Đang dùng" : "Chọn", selected);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(act, 28));
        pillLp.leftMargin = dp(act, 8);
        row.addView(pill, pillLp);

        row.setOnClickListener(v -> {
            if (onSelect != null) onSelect.run();
        });
        groupCard.addView(row);
    }

    private static TextView addIosValueRow(
            Activity act, LinearLayout groupCard, String key, String value, int valueColor, boolean isFirst) {
        if (!isFirst) addIosHairline(act, groupCard);
        LinearLayout row = createIosRowContainer(act, isFirst);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvKey = makeIosRowTitle(act, key);
        row.addView(tvKey, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvVal = new TextView(act);
        tvVal.setText(value != null ? value : "");
        tvVal.setTextColor(valueColor);
        tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvVal.setTypeface(null, Typeface.BOLD);
        tvVal.setGravity(Gravity.RIGHT);
        row.addView(tvVal);

        groupCard.addView(row);
        return tvVal;
    }

    private static void addIosCertRow(
            Activity act, LinearLayout groupCard, int type, String title, String sub, boolean isFirst) {
        if (!isFirst) addIosHairline(act, groupCard);
        LinearLayout row = createIosRowContainer(act, isFirst);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        ImageView emblem = new ImageView(act);
        emblem.setImageDrawable(buildCertificateEmblem(act, type, 28));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(act, 28), dp(act, 28));
        elp.rightMargin = dp(act, 11);
        row.addView(emblem, elp);

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView tvT = makeIosRowTitle(act, title);
        tvT.setTypeface(null, Typeface.BOLD);
        col.addView(tvT);
        TextView tvS = makeIosSubText(act, sub);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(act, 1);
        col.addView(tvS, slp);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tick = new TextView(act);
        tick.setText("✓");
        tick.setTextColor(IOS_GREEN);
        tick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tick.setTypeface(null, Typeface.BOLD);
        row.addView(tick);

        groupCard.addView(row);
    }

    private static void updateLiveGpsViews(HostBridge host, TextView[] views) {
        if (host == null || views == null) return;
        if (views[0] != null) {
            views[0].setText(host.getGpsSignalStatusText());
            int st = host.getGpsSignalState();
            views[0].setTextColor(st == 2 ? IOS_GREEN : (st == 1 ? 0xFFFFD60A : 0xFFFF453A));
        }
        if (views[1] != null) {
            views[1].setText(host.getGpsFixTimeText());
        }
        if (views[2] != null) {
            views[2].setText(host.getGpsDetailText());
        }
        if (views[3] != null) {
            views[3].setText("Gốc " + host.getRawGpsSpeedKmh()
                    + " • Hiển thị " + host.getDisplaySpeedKmh() + " km/h");
        }
    }

    private static TextView makeIosPillButton(Activity act, String label, int bgColor, int textColor) {
        TextView tv = new TextView(act);
        tv.setText(label);
        tv.setTextColor(textColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(dp(act, 12), 0, dp(act, 12), 0);
        tv.setBackgroundDrawable(makePanelBg(act, bgColor, 0x00000000, 10));
        return tv;
    }

    private static Drawable buildIosSwitchDrawable(Activity act, boolean on) {
        int w = dp(act, 52);
        int h = dp(act, 30);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(on ? IOS_GREEN : 0xFF39393D);
        float r = h * 0.5f;
        c.drawRoundRect(new RectF(0f, 0f, w, h), r, r, p);

        float knobR = h * 0.42f;
        float knobCy = h * 0.5f;
        float knobCx = on ? (w - h * 0.5f) : (h * 0.5f);

        p.setColor(0x38000000);
        c.drawCircle(knobCx, knobCy + dp(act, 1), knobR, p);

        p.setColor(0xFFFFFFFF);
        c.drawCircle(knobCx, knobCy, knobR, p);
        return new BitmapDrawable(act.getResources(), bmp);
    }

    private static void styleIosSeekBar(Activity act, SeekBar sb) {
        if (sb == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF3A3A3C);
        bg.setCornerRadius(dp(act, 3));

        GradientDrawable prog = new GradientDrawable();
        prog.setColor(IOS_BLUE);
        prog.setCornerRadius(dp(act, 3));
        ClipDrawable clip = new ClipDrawable(prog, Gravity.LEFT, ClipDrawable.HORIZONTAL);

        LayerDrawable ld = new LayerDrawable(new Drawable[]{bg, clip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        sb.setProgressDrawable(ld);

        int ts = dp(act, 24);
        Bitmap tb = Bitmap.createBitmap(ts, ts, Bitmap.Config.ARGB_8888);
        Canvas tc = new Canvas(tb);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(0x33000000);
        tc.drawCircle(ts * 0.5f, ts * 0.5f + 1f, ts * 0.44f, tp);
        tp.setColor(0xFFFFFFFF);
        tc.drawCircle(ts * 0.5f, ts * 0.5f, ts * 0.43f, tp);
        sb.setThumb(new BitmapDrawable(act.getResources(), tb));
        sb.setThumbOffset(dp(act, 6));
    }

    private static Drawable makePanelBg(Activity act, int fill, int stroke, float radiusDp) {
        return makePanelBg(act, fill, stroke, radiusDp, 1.0f);
    }

    private static Drawable makePanelBg(Activity act, int fill, int stroke, float radiusDp, float strokeDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(act, radiusDp));
        if (stroke != 0x00000000) {
            gd.setStroke(Math.max(1, dp(act, strokeDp)), stroke);
        }
        return gd;
    }

    private static Drawable buildSimpleBadge(Activity act, int bgColor) {
        return buildCategoryBadge(act, bgColor, TAB_ABOUT, 26, false);
    }

    private static Drawable buildCategoryBadge(
            Activity act, int bgColor, int type, int sizeDp, boolean asHeaderGear) {
        int px = dp(act, sizeDp);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setColor(asHeaderGear ? 0x00000000 : bgColor);
        if (!asHeaderGear) {
            RectF r = new RectF(0f, 0f, px, px);
            c.drawRoundRect(r, px * 0.25f, px * 0.25f, bgPaint);
        }

        Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        fg.setColor(0xFFFFFFFF);
        fg.setStrokeCap(Paint.Cap.ROUND);
        fg.setStrokeJoin(Paint.Join.ROUND);

        float cx = px * 0.5f;
        float cy = px * 0.5f;

        switch (type) {
            case TAB_WIDGETS: {
                fg.setStyle(Paint.Style.FILL);
                float g = px * 0.08f;
                float b = px * 0.20f;
                c.drawRoundRect(new RectF(cx - g - b, cy - g - b, cx - g, cy - g), 2f, 2f, fg);
                c.drawRoundRect(new RectF(cx + g, cy - g - b, cx + g + b, cy - g), 2f, 2f, fg);
                c.drawRoundRect(new RectF(cx - g - b, cy + g, cx - g, cy + g + b), 2f, 2f, fg);
                c.drawRoundRect(new RectF(cx + g, cy + g, cx + g + b, cy + g + b), 2f, 2f, fg);
                break;
            }
            case TAB_APPEARANCE: {
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(px * 0.085f);
                c.drawCircle(cx, cy, px * 0.24f, fg);
                fg.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - px * 0.07f, cy - px * 0.07f, px * 0.055f, fg);
                c.drawCircle(cx + px * 0.08f, cy - px * 0.04f, px * 0.05f, fg);
                c.drawCircle(cx - px * 0.02f, cy + px * 0.08f, px * 0.055f, fg);
                break;
            }
            case TAB_GPS: {
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(px * 0.085f);
                c.drawCircle(cx, cy, px * 0.22f, fg);
                c.drawLine(cx - px * 0.30f, cy, cx - px * 0.14f, cy, fg);
                c.drawLine(cx + px * 0.14f, cy, cx + px * 0.30f, cy, fg);
                c.drawLine(cx, cy - px * 0.30f, cx, cy - px * 0.14f, fg);
                c.drawLine(cx, cy + px * 0.14f, cx, cy + px * 0.30f, fg);
                fg.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy, px * 0.08f, fg);
                break;
            }
            case TAB_MAP: {
                fg.setStyle(Paint.Style.FILL);
                Path pin = new Path();
                pin.addCircle(cx, cy - px * 0.06f, px * 0.18f, Path.Direction.CW);
                c.drawPath(pin, fg);
                Path tip = new Path();
                tip.moveTo(cx - px * 0.14f, cy + px * 0.02f);
                tip.lineTo(cx, cy + px * 0.28f);
                tip.lineTo(cx + px * 0.14f, cy + px * 0.02f);
                tip.close();
                c.drawPath(tip, fg);
                bgPaint.setColor(bgColor);
                c.drawCircle(cx, cy - px * 0.06f, px * 0.07f, bgPaint);
                break;
            }
            case TAB_NAVIGATION: {
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(px * 0.095f);
                Path rt = new Path();
                rt.moveTo(cx - px * 0.17f, cy + px * 0.21f);
                rt.lineTo(cx - px * 0.17f, cy - px * 0.08f);
                rt.lineTo(cx + px * 0.14f, cy - px * 0.08f);
                c.drawPath(rt, fg);
                Path ah = new Path();
                ah.moveTo(cx + px * 0.05f, cy - px * 0.18f);
                ah.lineTo(cx + px * 0.18f, cy - px * 0.08f);
                ah.lineTo(cx + px * 0.05f, cy + px * 0.02f);
                c.drawPath(ah, fg);
                break;
            }
            case TAB_AUDIO: {
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(px * 0.09f);
                c.drawLine(cx + px * 0.04f, cy - px * 0.22f, cx + px * 0.04f, cy + px * 0.14f, fg);
                c.drawLine(cx + px * 0.04f, cy - px * 0.22f, cx + px * 0.19f, cy - px * 0.14f, fg);
                fg.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - px * 0.06f, cy + px * 0.15f, px * 0.105f, fg);
                break;
            }
            case TAB_DOCK: {
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(px * 0.085f);
                c.drawRoundRect(new RectF(px * 0.24f, px * 0.26f, px * 0.76f, px * 0.74f), 4f, 4f, fg);
                c.drawLine(px * 0.40f, px * 0.26f, px * 0.40f, px * 0.74f, fg);
                break;
            }
            case TAB_SYSTEM: { // Crisp iOS Gear
                fg.setStyle(Paint.Style.STROKE);
                fg.setStrokeWidth(px * 0.09f);
                float gearR = px * 0.23f;
                c.drawCircle(cx, cy, gearR * 0.62f, fg);
                for (int k = 0; k < 8; k++) {
                    double a = Math.toRadians(k * 45.0);
                    c.drawLine(
                            cx + (float) Math.cos(a) * gearR * 0.80f,
                            cy + (float) Math.sin(a) * gearR * 0.80f,
                            cx + (float) Math.cos(a) * gearR * 1.18f,
                            cy + (float) Math.sin(a) * gearR * 1.18f, fg);
                }
                break;
            }
            default: { // Apple iOS Info Circle ("i") for Giới thiệu
                fg.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - px * 0.18f, px * 0.065f, fg);
                c.drawRoundRect(
                        new RectF(cx - px * 0.055f, cy - px * 0.04f, cx + px * 0.055f, cy + px * 0.25f),
                        px * 0.04f, px * 0.04f, fg);
                break;
            }
        }
        return new BitmapDrawable(act.getResources(), bmp);
    }

    private static Drawable buildCertificateEmblem(Activity act, int type, int sizeDp) {
        int px = dp(act, sizeDp);
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = px * 0.5f;
        float cy = px * 0.5f;

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);

        int[] palette = {
                0xFF30D158, // 0: Emerald Shield
                0xFFFF9F0A, // 1: iOS Gold Ribbon
                0xFF0A84FF, // 2: Apple Blue Verified Seal
                0xFFBF5AF2  // 3: iOS Purple Offline/Online
        };
        int accent = palette[Math.abs(type) % palette.length];
        fill.setColor(accent);
        c.drawRoundRect(new RectF(0f, 0f, px, px), px * 0.25f, px * 0.25f, fill);

        stroke.setColor(0xFFFFFFFF);
        stroke.setStrokeWidth(Math.max(1.5f, px * 0.08f));

        switch (type) {
            case 0: { // Shield + checkmark
                Path shield = new Path();
                shield.moveTo(cx, cy - px * 0.26f);
                shield.lineTo(cx + px * 0.21f, cy - px * 0.16f);
                shield.lineTo(cx + px * 0.19f, cy + px * 0.07f);
                shield.quadTo(cx + px * 0.14f, cy + px * 0.23f, cx, cy + px * 0.29f);
                shield.quadTo(cx - px * 0.14f, cy + px * 0.23f, cx - px * 0.19f, cy + px * 0.07f);
                shield.lineTo(cx - px * 0.21f, cy - px * 0.16f);
                shield.close();
                c.drawPath(shield, stroke);
                Path ck = new Path();
                ck.moveTo(cx - px * 0.09f, cy + px * 0.01f);
                ck.lineTo(cx - px * 0.02f, cy + px * 0.09f);
                ck.lineTo(cx + px * 0.10f, cy - px * 0.06f);
                c.drawPath(ck, stroke);
                break;
            }
            case 1: { // Rosette seal
                c.drawCircle(cx, cy - px * 0.04f, px * 0.20f, stroke);
                Path ck = new Path();
                ck.moveTo(cx - px * 0.09f, cy - px * 0.04f);
                ck.lineTo(cx - px * 0.02f, cy + px * 0.04f);
                ck.lineTo(cx + px * 0.09f, cy - px * 0.10f);
                c.drawPath(ck, stroke);
                c.drawLine(cx - px * 0.10f, cy + px * 0.15f, cx - px * 0.14f, cy + px * 0.31f, stroke);
                c.drawLine(cx + px * 0.10f, cy + px * 0.15f, cx + px * 0.14f, cy + px * 0.31f, stroke);
                break;
            }
            case 2: { // Apple Blue rosette checkmark
                Path ck = new Path();
                ck.moveTo(cx - px * 0.15f, cy);
                ck.lineTo(cx - px * 0.03f, cy + px * 0.13f);
                ck.lineTo(cx + px * 0.18f, cy - px * 0.13f);
                stroke.setStrokeWidth(Math.max(1.8f, px * 0.12f));
                c.drawPath(ck, stroke);
                break;
            }
            default: { // Dual sync card icon
                c.drawRoundRect(new RectF(cx - px * 0.24f, cy - px * 0.18f, cx + px * 0.24f, cy + px * 0.18f),
                        px * 0.07f, px * 0.07f, stroke);
                c.drawLine(cx - px * 0.13f, cy - px * 0.05f, cx + px * 0.08f, cy - px * 0.05f, stroke);
                c.drawLine(cx - px * 0.13f, cy + px * 0.06f, cx + px * 0.04f, cy + px * 0.06f, stroke);
                break;
            }
        }
        return new BitmapDrawable(act.getResources(), bmp);
    }

    private static int dp(Activity act, float dp) {
        return CarPlayIcons.dp(act, dp);
    }
}
