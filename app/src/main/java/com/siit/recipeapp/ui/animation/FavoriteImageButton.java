package com.siit.recipeapp.ui.animation;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatImageButton;

// Dugme kod kog se animira samo ikonica srca
public final class FavoriteImageButton extends AppCompatImageButton {

    private float heartScale = 1f;
    private ValueAnimator motion;

    public FavoriteImageButton(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int saved = canvas.save();
        float x = (getWidth() + getPaddingLeft() - getPaddingRight()) / 2f;
        float y = (getHeight() + getPaddingTop() - getPaddingBottom()) / 2f;
        canvas.scale(heartScale, heartScale, x, y);
        super.onDraw(canvas);
        canvas.restoreToCount(saved);
    }

    void playHeart(boolean adding) {
        resetHeart();
        if (!ValueAnimator.areAnimatorsEnabled()) return;

        motion = adding
                ? ValueAnimator.ofFloat(1f, 1.45f, 0.94f, 1f)
                : ValueAnimator.ofFloat(1f, 0.78f, 1.06f, 1f);
        motion.setDuration(330);
        motion.addUpdateListener(animation -> {
            heartScale = (float) animation.getAnimatedValue();
            invalidate();
        });
        motion.start();
    }

    void resetHeart() {
        if (motion != null) {
            motion.cancel();
            motion = null;
        }
        heartScale = 1f;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        resetHeart();
        super.onDetachedFromWindow();
    }
}
