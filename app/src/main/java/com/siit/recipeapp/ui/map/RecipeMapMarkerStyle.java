package com.siit.recipeapp.ui.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.util.LruCache;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.map.RecipeMapCluster;

import org.osmdroid.views.overlay.Marker;

import java.util.List;

final class RecipeMapMarkerStyle {

    private final Context context;
    private final float density;

    private final int primaryColor;
    private final int contentColor;

    private final LruCache<Integer, Bitmap> icons =
            new LruCache<>(32);

    RecipeMapMarkerStyle(Context context) {
        this.context = context;

        density = context.getResources()
                .getDisplayMetrics().density;

        primaryColor = ContextCompat.getColor(
                context,
                R.color.app_primary
        );

        contentColor = ContextCompat.getColor(
                context,
                R.color.app_on_primary
        );
    }

    void apply(
            Marker marker,
            List<RecipeMapCluster> clusters) {

        if (clusters.size() == 1
                && clusters.get(0).isRecipe()) {

            applyRecipeMarker(marker);
            return;
        }

        int count = 0;

        for (RecipeMapCluster cluster : clusters) {
            count += cluster.getCount();
        }

        applyClusterMarker(marker, count);
    }

    private void applyRecipeMarker(Marker marker) {

        marker.setAnchor(
                Marker.ANCHOR_CENTER,
                Marker.ANCHOR_BOTTOM
        );

        marker.setIcon(ContextCompat.getDrawable(
                context,
                R.drawable.ic_map_recipe_marker
        ));
    }

    private void applyClusterMarker(
            Marker marker,
            int count) {

        Bitmap bitmap = icons.get(count);

        if (bitmap == null) {
            bitmap = createClusterIcon(count);
            icons.put(count, bitmap);
        }

        marker.setAnchor(
                Marker.ANCHOR_CENTER,
                Marker.ANCHOR_CENTER
        );

        marker.setIcon(new BitmapDrawable(
                context.getResources(),
                bitmap
        ));
    }

    private Bitmap createClusterIcon(int count) {

        int size = Math.round(dp(48));

        Bitmap bitmap = Bitmap.createBitmap(
                size,
                size,
                Bitmap.Config.ARGB_8888
        );

        Canvas canvas = new Canvas(bitmap);

        float center = size / 2f;

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        paint.setStyle(Paint.Style.FILL);

        paint.setColor(
                ColorUtils.setAlphaComponent(
                        primaryColor,
                        55
                )
        );

        canvas.drawCircle(
                center,
                center,
                dp(24),
                paint
        );

        paint.setColor(contentColor);

        canvas.drawCircle(
                center,
                center,
                dp(20),
                paint
        );

        paint.setColor(primaryColor);

        canvas.drawCircle(
                center,
                center,
                dp(18),
                paint
        );

        String label = count > 999
                ? "999+"
                : String.valueOf(count);

        paint.setColor(contentColor);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);

        if (label.length() <= 2) {
            paint.setTextSize(dp(16));
        } else if (label.length() == 3) {
            paint.setTextSize(dp(14));
        } else {
            paint.setTextSize(dp(11));
        }

        Paint.FontMetrics metrics = paint.getFontMetrics();

        float baseline = center
                - (metrics.ascent + metrics.descent) / 2f;

        canvas.drawText(
                label,
                center,
                baseline,
                paint
        );

        return bitmap;
    }

    private float dp(float value) {
        return value * density;
    }
}