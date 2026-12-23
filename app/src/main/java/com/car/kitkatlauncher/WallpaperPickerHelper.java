package com.car.kitkatlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Apple CarPlay-style "Hình nền" (Tapeta) picker: 3-column grid of split Day/Night
 * gradient preview cards with bottom-center contrast ring and side scroll navigation.
 */
public final class WallpaperPickerHelper {

    public interface Callback {
        void onWallpaperSelected(int themeIndex, boolean darkVariant);
        void onCloseRequested();
    }

    private WallpaperPickerHelper() {
    }

    public static void buildIntoContainer(
            final Context ctx,
            final LinearLayout container,
            final int initialThemeIndex,
            final boolean initialDarkVariant,
            final Callback callback) {
        if (ctx == null || container == null) return;
        container.removeAllViews();
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(0xD804060A);

        final int[] state = new int[]{
                CarPlayWallpaperView.normalizeThemeIndex(initialThemeIndex),
                initialDarkVariant ? 1 : 0
        };
        final List<WallpaperCardView> cards = new ArrayList<>();

        // Top Navigation Bar: "< Quay lại" + centered "Hình nền" + subtle hint
        LinearLayout topBar = new LinearLayout(ctx);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 16), dp(ctx, 8));
        container.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout btnBack = new LinearLayout(ctx);
        btnBack.setOrientation(LinearLayout.HORIZONTAL);
        btnBack.setGravity(Gravity.CENTER_VERTICAL);
        btnBack.setClickable(true);
        btnBack.setFocusable(true);
        btnBack.setPadding(dp(ctx, 2), dp(ctx, 4), dp(ctx, 10), dp(ctx, 4));
        btnBack.setOnClickListener(v -> {
            if (callback != null) callback.onCloseRequested();
        });

        ImageView backCircle = new ImageView(ctx);
        backCircle.setImageDrawable(new android.graphics.drawable.Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas c) {
                float r = Math.min(getBounds().width(), getBounds().height()) / 2f;
                float cx = getBounds().centerX();
                float cy = getBounds().centerY();
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF0A84FF);
                c.drawCircle(cx, cy, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(Color.WHITE);
                p.setStrokeWidth(Math.max(2f, r * 0.18f));
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                float off = r * 0.28f;
                c.drawLine(cx + off * 0.45f, cy - off, cx - off * 0.55f, cy, p);
                c.drawLine(cx - off * 0.55f, cy, cx + off * 0.45f, cy + off, p);
            }

            @Override
            public void setAlpha(int alpha) {
            }

            @Override
            public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            }

            @Override
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        });
        LinearLayout.LayoutParams bcLp = new LinearLayout.LayoutParams(dp(ctx, 22), dp(ctx, 22));
        bcLp.rightMargin = dp(ctx, 7);
        btnBack.addView(backCircle, bcLp);

        TextView tvBack = new TextView(ctx);
        tvBack.setText("Quay lại");
        tvBack.setTextColor(0xFF0A84FF);
        tvBack.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tvBack.setTypeface(null, android.graphics.Typeface.BOLD);
        btnBack.addView(tvBack);
        topBar.addView(btnBack);

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText("Hình nền");
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvTitle.setGravity(Gravity.CENTER);
        topBar.addView(tvTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView tvModeStatus = new TextView(ctx);
        tvModeStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tvModeStatus.setTextColor(0xFF9CA3AF);
        topBar.addView(tvModeStatus);

        final Runnable updateStatus = () -> {
            String tone = state[1] == 1 ? "Tối" : "Sáng";
            tvModeStatus.setText(CarPlayWallpaperView.getThemeName(state[0]) + " • " + tone);
            for (int i = 0; i < cards.size(); i++) {
                WallpaperCardView card = cards.get(i);
                card.setSelectionState(i == state[0], state[1] == 1);
            }
        };

        // Main Area: Scrollable 3-column preview grid + Right CarPlay vertical navigation arrows
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setPadding(dp(ctx, 14), 0, dp(ctx, 6), dp(ctx, 8));
        container.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        body.addView(scroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout gridRows = new LinearLayout(ctx);
        gridRows.setOrientation(LinearLayout.VERTICAL);
        gridRows.setPadding(0, dp(ctx, 2), dp(ctx, 4), dp(ctx, 10));
        scroll.addView(gridRows);

        final int rowHeightPx = Math.max(dp(ctx, 96),
                Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.305f));

        for (int r = 0; r < CarPlayWallpaperView.THEME_COUNT; r += 3) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, rowHeightPx);
            rLp.bottomMargin = dp(ctx, 10);
            gridRows.addView(row, rLp);

            for (int c = 0; c < 3; c++) {
                final int idx = r + c;
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (c < 2) cLp.rightMargin = dp(ctx, 10);
                if (idx >= CarPlayWallpaperView.THEME_COUNT) {
                    View emptySlot = new View(ctx);
                    row.addView(emptySlot, cLp);
                    continue;
                }
                final WallpaperCardView card = new WallpaperCardView(ctx, idx);
                card.setOnHalfPickedListener(pickedDark -> {
                    state[0] = idx;
                    state[1] = pickedDark ? 1 : 0;
                    updateStatus.run();
                    if (callback != null) callback.onWallpaperSelected(idx, pickedDark);
                    Toast.makeText(ctx,
                            CarPlayWallpaperView.getThemeName(idx) + (pickedDark ? " (Tối)" : " (Sáng)"),
                            Toast.LENGTH_SHORT).show();
                });
                cards.add(card);
                row.addView(card, cLp);
            }
        }

        // Right edge CarPlay vertical arrows (^ > v) matching Tapeta reference
        LinearLayout navCol = new LinearLayout(ctx);
        navCol.setOrientation(LinearLayout.VERTICAL);
        navCol.setGravity(Gravity.CENTER);
        body.addView(navCol, new LinearLayout.LayoutParams(
                dp(ctx, 38), ViewGroup.LayoutParams.MATCH_PARENT));

        final int scrollStep = rowHeightPx + dp(ctx, 10);
        navCol.addView(makeArrowButton(ctx, "^", 0xFF38BDF8, v -> scroll.smoothScrollBy(0, -scrollStep)));
        navCol.addView(makeArrowButton(ctx, "›", 0xFFFFFFFF, v -> {
            // Quick flip Light <-> Dark on active wallpaper
            state[1] = state[1] == 1 ? 0 : 1;
            updateStatus.run();
            if (callback != null) callback.onWallpaperSelected(state[0], state[1] == 1);
        }));
        navCol.addView(makeArrowButton(ctx, "v", 0xFF38BDF8, v -> scroll.smoothScrollBy(0, scrollStep)));

        updateStatus.run();
    }

    private static TextView makeArrowButton(
            Context ctx, String symbol, int color, View.OnClickListener listener) {
        TextView tv = new TextView(ctx);
        tv.setText(symbol);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setClickable(true);
        tv.setFocusable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(ctx, 36), dp(ctx, 44));
        lp.topMargin = dp(ctx, 6);
        lp.bottomMargin = dp(ctx, 6);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(listener);
        return tv;
    }

    private static int dp(Context ctx, int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }

    /**
     * Rounded rectangular dual-tone wallpaper preview card with left Vibrant / right Dark split
     * and bottom-center half-filled contrast circle.
     */
    private static final class WallpaperCardView extends View {

        interface OnHalfPickedListener {
            void onPicked(boolean darkHalf);
        }

        private final int themeIndex;
        private boolean selected = false;
        private boolean darkSelected = true;
        private OnHalfPickedListener listener;
        private Bitmap previewBmp;
        private BitmapShader bmpShader;
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint uiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF cardRect = new RectF();
        private final RectF circleRect = new RectF();
        private float touchDownX = 0f;

        WallpaperCardView(Context ctx, int themeIndex) {
            super(ctx);
            this.themeIndex = themeIndex;
            setClickable(true);
            setFocusable(true);
        }

        void setOnHalfPickedListener(OnHalfPickedListener listener) {
            this.listener = listener;
        }

        void setSelectionState(boolean selected, boolean darkSelected) {
            if (this.selected != selected || this.darkSelected != darkSelected) {
                this.selected = selected;
                this.darkSelected = darkSelected;
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            recyclePreview();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            recyclePreview();
        }

        private void recyclePreview() {
            if (previewBmp != null) {
                previewBmp.recycle();
                previewBmp = null;
            }
            bmpShader = null;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                touchDownX = event.getX();
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                int w = Math.max(1, getWidth());
                float x = event.getX() > 0f ? event.getX() : touchDownX;
                boolean pickedDark = x >= (w * 0.5f);
                if (listener != null) {
                    listener.onPicked(pickedDark);
                }
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            if (previewBmp == null || previewBmp.isRecycled()) {
                previewBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(previewBmp);

                // Left half: Vibrant Day wallpaper
                c.save();
                c.clipRect(0, 0, w / 2f, h);
                CarPlayWallpaperView.drawThemeOnCanvas(getContext(), c, w, h, themeIndex, false);
                c.restore();

                // Right half: Deep Night wallpaper
                c.save();
                c.clipRect(w / 2f, 0, w, h);
                CarPlayWallpaperView.drawThemeOnCanvas(getContext(), c, w, h, themeIndex, true);
                c.restore();

                // Clean hairline vertical divider down middle
                uiPaint.setStyle(Paint.Style.STROKE);
                uiPaint.setStrokeWidth(Math.max(1f, dp(getContext(), 1)));
                uiPaint.setColor(0x38FFFFFF);
                c.drawLine(w / 2f, 0, w / 2f, h, uiPaint);

                bmpShader = new BitmapShader(previewBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                shaderPaint.setShader(bmpShader);
            }

            float radius = dp(getContext(), 12);
            float inset = dp(getContext(), 2);
            cardRect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(cardRect, radius, radius, shaderPaint);

            // Bottom-center half-filled contrast circle matching Apple CarPlay Tapeta
            float cx = w * 0.5f;
            float r = dp(getContext(), 9);
            float cy = h - inset - dp(getContext(), 14);
            uiPaint.setStyle(Paint.Style.FILL);
            uiPaint.setColor(0x55000000);
            canvas.drawCircle(cx, cy, r + dp(getContext(), 2), uiPaint);

            uiPaint.setColor(Color.WHITE);
            circleRect.set(cx - r, cy - r, cx + r, cy + r);
            canvas.drawArc(circleRect, 90f, 180f, true, uiPaint);
            uiPaint.setStyle(Paint.Style.STROKE);
            uiPaint.setStrokeWidth(dp(getContext(), 2));
            canvas.drawCircle(cx, cy, r, uiPaint);

            // Crisp border (active ring highlights selected card + active half)
            borderPaint.setStyle(Paint.Style.STROKE);
            if (selected) {
                borderPaint.setStrokeWidth(dp(getContext(), 3));
                borderPaint.setColor(Color.WHITE);
                canvas.drawRoundRect(cardRect, radius, radius, borderPaint);

                float dotX = darkSelected ? (w * 0.75f) : (w * 0.25f);
                uiPaint.setStyle(Paint.Style.FILL);
                uiPaint.setColor(0xFF0A84FF);
                canvas.drawCircle(dotX, inset + dp(getContext(), 10), dp(getContext(), 4), uiPaint);
            } else {
                borderPaint.setStrokeWidth(dp(getContext(), 1));
                borderPaint.setColor(0x36FFFFFF);
                canvas.drawRoundRect(cardRect, radius, radius, borderPaint);
            }
        }
    }
}
