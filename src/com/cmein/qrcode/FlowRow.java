package com.cmein.qrcode;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * Lays its children out left to right and wraps to the next line when they run
 * out of room, so a set of chips can all be on screen at once at any text size
 * and in any orientation instead of being hidden behind a menu.
 */
final class FlowRow extends ViewGroup {

    private final int gap;

    FlowRow(Context ctx, int gapPx) {
        super(ctx);
        this.gap = gapPx;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
        int x = 0, lineHeight = 0, totalHeight = 0;

        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            measureChild(child,
                    MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int width = child.getMeasuredWidth();
            if (x > 0 && x + width > available) {
                totalHeight += lineHeight + gap;
                x = 0;
                lineHeight = 0;
            }
            x += width + gap;
            lineHeight = Math.max(lineHeight, child.getMeasuredHeight());
        }
        totalHeight += lineHeight;
        setMeasuredDimension(MeasureSpec.getSize(widthSpec),
                totalHeight + getPaddingTop() + getPaddingBottom());
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int available = right - left - getPaddingLeft() - getPaddingRight();
        int x = getPaddingLeft(), y = getPaddingTop(), lineHeight = 0;

        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            int width = child.getMeasuredWidth(), height = child.getMeasuredHeight();
            if (x > getPaddingLeft() && x + width > available + getPaddingLeft()) {
                y += lineHeight + gap;
                x = getPaddingLeft();
                lineHeight = 0;
            }
            child.layout(x, y, x + width, y + height);
            x += width + gap;
            lineHeight = Math.max(lineHeight, height);
        }
    }
}
