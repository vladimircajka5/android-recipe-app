package com.siit.recipeapp.ui.common;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import com.siit.recipeapp.R;

// Animated repeating photo background
public class AnimatedPhotoBackground extends View {

    private static final long LOOP_DURATION = 40000L;
    private static final float ROTATION = -45f;

    private static final int PHOTO_WIDTH = 200;
    private static final int PHOTO_HEIGHT = 150;
    private static final int PHOTO_GAP = 8;
    private static final float BLUR_RADIUS = 4f;

    private static final int ROWS = 2;
    private static final int COLUMNS = 2;

    private static final int[] PHOTO_IDS = {
            R.drawable.recipe_sample_pancakes,
            R.drawable.food_pizza,
            R.drawable.food_burger,
            R.drawable.food_pasta,
            R.drawable.food_salad,
            R.drawable.food_steak,
            R.drawable.food_soup,
            R.drawable.food_sushi,
            R.drawable.food_cake
    };

    private final Bitmap bitmap;
    private final BitmapShader shader;
    private final Paint paint;
    private final Matrix matrix;


    public AnimatedPhotoBackground(Context context, AttributeSet attrs) {
        super(context, attrs);

        float density = getResources().getDisplayMetrics().density;

        bitmap = createTile(density);

        shader = new BitmapShader(
                bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);

        matrix = new Matrix();

        paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setShader(shader);

        setRenderEffect(RenderEffect.createBlurEffect(
                BLUR_RADIUS * density,
                BLUR_RADIUS * density,
                Shader.TileMode.CLAMP));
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

        matrix.setTranslate(offsetX, 0f);
        matrix.postRotate(ROTATION);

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


    // ===== Private methods =====

    // Create a repeating matrix of photos
    private Bitmap createTile(float density) {

        int width = Math.round(PHOTO_WIDTH * density);
        int height = Math.round(PHOTO_HEIGHT * density);
        int gap = Math.round(PHOTO_GAP * density);

        int tileWidth = COLUMNS * (width + gap);
        int tileHeight = ROWS * (height + gap);

        Bitmap tile = Bitmap.createBitmap(
                tileWidth, tileHeight, Bitmap.Config.ARGB_8888);

        Canvas canvas = new Canvas(tile);

        Paint photoPaint = new Paint(
                Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        Paint shadePaint = new Paint();
        shadePaint.setColor(0x33000000);

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;

        Bitmap[] photos = new Bitmap[PHOTO_IDS.length];

        for (int i = 0; i < PHOTO_IDS.length; i++) {
            photos[i] = BitmapFactory.decodeResource(
                    getResources(), PHOTO_IDS[i], options);
        }

        for (int row = 0; row < ROWS; row++) {

            for (int column = 0; column < COLUMNS; column++) {

                int index = (row * COLUMNS + column) % photos.length;

                Bitmap photo = photos[index];

                int left = column * (width + gap);
                int top = row * (height + gap);

                Rect destination = new Rect(
                        left, top, left + width, top + height);

                Rect source = getCropRect(photo, width, height);

                canvas.drawBitmap(photo, source, destination, photoPaint);
                canvas.drawRect(destination, shadePaint);
            }
        }

        return tile;
    }

    // Crop photo without changing its proportions
    private Rect getCropRect(Bitmap photo, int width, int height) {

        float scale = Math.max(
                width / (float) photo.getWidth(),
                height / (float) photo.getHeight());

        int cropWidth = Math.round(width / scale);
        int cropHeight = Math.round(height / scale);

        int left = (photo.getWidth() - cropWidth) / 2;
        int top = (photo.getHeight() - cropHeight) / 2;

        return new Rect(
                left, top, left + cropWidth, top + cropHeight);
    }
}