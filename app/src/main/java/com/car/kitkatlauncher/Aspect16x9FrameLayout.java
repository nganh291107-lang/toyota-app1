package com.car.kitkatlauncher;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/**
 * Container maintaining a crisp 16:9 widescreen aspect ratio for YouTube video card thumbnails.
 */
public class Aspect16x9FrameLayout extends FrameLayout {

    public Aspect16x9FrameLayout(Context context) {
        super(context);
    }

    public Aspect16x9FrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public Aspect16x9FrameLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        if (widthSize > 0) {
            int heightSize = Math.round(widthSize * 9f / 16f);
            int fixedHeightSpec = MeasureSpec.makeMeasureSpec(heightSize, MeasureSpec.EXACTLY);
            super.onMeasure(widthMeasureSpec, fixedHeightSpec);
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }
}
