package com.siit.recipeapp.ui.animation;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatImageButton;

// S1 Dugme kod kojeg se animira samo ikonica srca.
public final class FavoriteImageButton extends AppCompatImageButton {

    // Svojstva
    private float heartScale = 1f;
    private ValueAnimator motion;


    // Constructor
    public FavoriteImageButton(Context context, AttributeSet attrs) {
        super(context, attrs);
    }


    // ===== Iscrtavanje ikonice =====

    @Override
    protected void onDraw(Canvas canvas) {

        // Cuvanje stanja platna i odredjivanje centra ikonice
        int saved = canvas.save();
        float x = (getWidth() + getPaddingLeft() - getPaddingRight()) / 2f;
        float y = (getHeight() + getPaddingTop() - getPaddingBottom()) / 2f;

        // Skaliranje samo tokom iscrtavanja ikonice
        canvas.scale(heartScale, heartScale, x, y);
        super.onDraw(canvas);
        canvas.restoreToCount(saved);
    }


    // ===== Animacija srca =====

    void playHeart(boolean adding) {

        // Prekid prethodne animacije
        resetHeart();

        if (!ValueAnimator.areAnimatorsEnabled()) return;

        // Uvecavanje pri dodavanju, smanjivanje pri uklanjanju
        if (adding) {
            motion = ValueAnimator.ofFloat(1f, 1.45f, 0.94f, 1f);
        } else {
            motion = ValueAnimator.ofFloat(1f, 0.78f, 1.06f, 1f);
        }

        // Ponovno iscrtavanje ikonice pri svakoj promeni skale
        motion.setDuration(330);
        motion.addUpdateListener(animation -> {
            heartScale = (float) animation.getAnimatedValue();
            invalidate();
        });
        motion.start();
    }

    // Prekid animacije i vracanje pocetne skale
    void resetHeart() {

        if (motion != null) {
            motion.cancel();
            motion = null;
        }

        heartScale = 1f;
        invalidate();
    }


    // ===== Zivotni ciklus =====

    @Override
    protected void onDetachedFromWindow() {
        resetHeart();
        super.onDetachedFromWindow();
    }
}
