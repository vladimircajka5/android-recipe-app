package com.siit.recipeapp.ui.common;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import com.siit.recipeapp.R;

// Animated repeating food background
public class AnimatedFoodBackground extends View {

    private static final long LOOP_DURATION = 90000L;

    private final Bitmap bitmap;
    private final BitmapShader shader;
    private final Paint paint;
    private final Matrix matrix;


    public AnimatedFoodBackground(Context context, AttributeSet attrs) {
        super(context, attrs);

        bitmap = BitmapFactory.decodeResource(
                getResources(), R.drawable.food_pattern_tile);

        shader = new BitmapShader(
                bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);

        matrix = new Matrix();

        paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setShader(shader);
        paint.setColorFilter(new PorterDuffColorFilter(
                context.getColor(R.color.app_primary),
                PorterDuff.Mode.SRC_IN));
    }


    // ===== Drawing =====

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        boolean animated = ValueAnimator.areAnimatorsEnabled();

        float progress = animated
                ? (SystemClock.uptimeMillis() % LOOP_DURATION) / (float) LOOP_DURATION
                : 0f;

        float offsetX = -bitmap.getWidth() * progress;
        float offsetY = bitmap.getHeight() * progress;

        matrix.setTranslate(offsetX, offsetY);
        shader.setLocalMatrix(matrix);

        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);

        if (animated && isShown() && getWindowVisibility() == VISIBLE) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);

        if (isVisible) {
            invalidate();
        }
    }
}