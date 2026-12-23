package com.car.kitkatlauncher;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/**
 * FrameLayout that clips child surfaces/canvases cleanly to rounded corners
 * so dark child containers (maps, WebView, Vinyl stage) never bleed sharp corners.
 * Compatible down to Android 4.1 (API 16).
 */
public class RoundedClipFrameLayout extends FrameLayout {

    private float cornerRadiusPx;
    private final Path clipPath = new Path();
    private final RectF clipRect = new RectF();

    public RoundedClipFrameLayout(Context context) {
        super(context);
        init(context, null);
    }

    public RoundedClipFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context, attrs);
    }

    public RoundedClipFrameLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, attrs);
    }

    private void init(Context ctx, AttributeSet attrs) {
        float density = ctx.getResources().getDisplayMetrics().density;
        cornerRadiusPx = 14f * density;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    if (view.getWidth() > 0 && view.getHeight() > 0) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cornerRadiusPx);
                    }
                }
            });
            setClipToOutline(true);
        }
    }

    public void setCornerRadiusDp(float dp) {
        cornerRadiusPx = Math.max(0f, dp * getResources().getDisplayMetrics().density);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            invalidateOutline();
        }
        rebuildPath(getWidth(), getHeight());
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildPath(w, h);
    }

    private void rebuildPath(int w, int h) {
        clipPath.reset();
        if (w > 0 && h > 0 && cornerRadiusPx > 0f) {
            clipRect.set(0f, 0f, w, h);
            clipPath.addRoundRect(clipRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW);
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (cornerRadiusPx > 0f && (Build.VERSION.SDK_INT >= 18 || !canvas.isHardwareAccelerated())) {
            int save = canvas.save();
            canvas.clipPath(clipPath);
            super.dispatchDraw(canvas);
            canvas.restoreToCount(save);
        } else {
            super.dispatchDraw(canvas);
        }
    }
}
