package com.siit.recipeapp.ui.comments;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.siit.recipeapp.R;

import java.util.List;
import java.util.function.Consumer;

final class CommentPhotoStrip {
    private CommentPhotoStrip() {}

    static void show(View scroll, LinearLayout strip, List<Uri> photos,
                     @Nullable Consumer<Uri> onRemove, @Nullable Consumer<Uri> onPreview) {
        for (int i = 0; i < strip.getChildCount(); i++) {
            ImageView image = strip.getChildAt(i).findViewById(R.id.comment_photo_image);
            CommentPhotoLoader.clear(image);
        }
        strip.removeAllViews();
        scroll.setVisibility(photos.isEmpty() ? View.GONE : View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(strip.getContext());
        for (Uri uri : photos) {
            View item = inflater.inflate(R.layout.item_comment_photo, strip, false);
            ImageView image = item.findViewById(R.id.comment_photo_image);
            View remove = item.findViewById(R.id.comment_photo_remove);
            if (onRemove != null) {
                remove.setVisibility(View.VISIBLE);
                remove.setOnClickListener(view -> onRemove.accept(uri));
            }
            strip.addView(item);
            CommentPhotoLoader.load(image, uri);
            if (onPreview != null) {
                image.setContentDescription(strip.getContext().getString(R.string.recipe_comment_photo_preview));
                image.setOnClickListener(view -> onPreview.accept(uri));
            }
        }
    }

    static void setRemoveEnabled(LinearLayout strip, boolean enabled) {
        for (int i = 0; i < strip.getChildCount(); i++) {
            strip.getChildAt(i).findViewById(R.id.comment_photo_remove).setEnabled(enabled);
        }
    }
}
