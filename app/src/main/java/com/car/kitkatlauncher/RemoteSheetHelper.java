package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;

/**
 * Helper dialog and iOS 18 Control-Center sheet styling helpers for the iPhone Remote Connection modal.
 */
public final class RemoteSheetHelper {

    public static final int COLOR_IOS_SHEET_BG = 0xF21C1C1E;
    public static final int COLOR_IOS_GROUP_CARD = 0xFF2C2C2E;
    public static final int COLOR_IOS_BLUE = 0xFF0A84FF;
    public static final int COLOR_IOS_TEXT_PRIMARY = 0xFFFFFFFF;
    public static final int COLOR_IOS_TEXT_SECONDARY = 0xFFAEAEB2;
    public static final int COLOR_IOS_TEXT_MUTED = 0xFF8E8E93;
    public static final int DEFAULT_QR_FRAME_SIZE_DP = 136;

    private RemoteSheetHelper() {
    }

    /**
     * Styles a segmented tab button inside {@code bg_ios_segment_track} for API 16+.
     */
    public static void applySegmentedTabStyle(Button tab, boolean selected) {
        if (tab == null) return;
        if (selected) {
            tab.setBackgroundResource(R.drawable.bg_ios_segment_active);
            tab.setTextColor(COLOR_IOS_TEXT_PRIMARY);
        } else {
            tab.setBackgroundColor(Color.TRANSPARENT);
            tab.setTextColor(COLOR_IOS_TEXT_SECONDARY);
        }
    }

    /**
     * Styles an action pill button as either iOS Blue primary or #2C2C2E secondary capsule.
     */
    public static void applyActionCapsuleStyle(Button button, boolean primary) {
        if (button == null) return;
        button.setBackgroundResource(primary ? R.drawable.bg_ios_action_primary : R.drawable.bg_ios_action_secondary);
        button.setTextColor(COLOR_IOS_TEXT_PRIMARY);
    }

    /**
     * Applies iOS 18 Control-Center glass styling to the sheet container and QR frame if present.
     */
    public static void applySheetGlassContainers(View sheetCard, View modeTrack, View infoCard, View qrFrame) {
        if (sheetCard != null) sheetCard.setBackgroundResource(R.drawable.bg_ios_sheet_glass);
        if (modeTrack != null) modeTrack.setBackgroundResource(R.drawable.bg_ios_segment_track);
        if (infoCard != null) infoCard.setBackgroundResource(R.drawable.bg_ios_segment_track);
        if (qrFrame != null) qrFrame.setBackgroundResource(R.drawable.bg_ios_qr_frame);
    }

    /**
     * Draws an anti-aliased crisp SF-style close ('X') glyph safe for Android 4.1+ / API 16+.
     */
    public static Drawable createIosCloseGlyph(Context ctx, int sizeDp, int color) {
        if (ctx == null) return null;
        int px = CarPlayIcons.dp(ctx, Math.max(8, sizeDp));
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1.5f, px * 0.13f));
        float m = px * 0.30f;
        float e = px - m;
        c.drawLine(m, m, e, e, p);
        c.drawLine(e, m, m, e, p);
        return new BitmapDrawable(ctx.getResources(), bmp);
    }

    public static String formatCompactEndpointHint(String label, String ip, int port) {
        String cleanLabel = (label != null && !label.trim().isEmpty()) ? label.trim() : "Wi-Fi LAN";
        String cleanIp = (ip != null && !ip.trim().isEmpty()) ? ip.trim() : "--";
        return cleanLabel + " • IP: " + cleanIp + " • Cổng: " + port;
    }

    public static void showHotspotConfigDialog(
            final Context ctx, final CarHotspotHelper helper, final Runnable onSaved) {
        TypingDialog.Card card = new TypingDialog.Card(ctx,
                "Cài đặt Wi-Fi Xe (Quét QR iPhone)",
                "Nhập tên và mật khẩu điểm phát Wi-Fi của đầu xe để tạo mã QR cho iPhone quét vào nhanh.");
        final EditText edtSsid = card.addInput("Tên Wi-Fi đầu xe (VD: CarPlay_Xe)", helper.getActiveSsid());
        final EditText edtPass = card.addInput(
                "Mật khẩu (từ 8 ký tự, trống nếu không khóa)", helper.getActivePassword());

        final TypingDialog dialog = new TypingDialog(ctx, card.view(), false);
        Runnable save = () -> {
            dialog.dismiss();
            helper.saveManualHotspotConfig(edtSsid.getText().toString(), edtPass.getText().toString());
            if (onSaved != null) onSaved.run();
        };
        card.addWideButton("Mở Hotspot hệ thống", () -> {
            dialog.dismiss();
            CarHotspotHelper.openSystemTetherSettings(ctx);
        });
        card.addButton("Đóng", false, dialog::dismiss);
        card.addButton("Lưu mã QR", true, save);
        dialog.addInput(edtSsid, OneSideKeyboardHelper.Purpose.text("Tên Wi-Fi đầu xe", "Tiếp"),
                () -> dialog.typeInto(edtPass));
        dialog.addInput(edtPass, OneSideKeyboardHelper.Purpose.text("Mật khẩu Wi-Fi", "Lưu"), save);
        dialog.typeInto(edtSsid);
        dialog.show();
    }
}
