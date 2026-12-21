package com.siit.recipeapp.ui.recipe;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;
import com.google.firebase.auth.FirebaseUser;
import com.siit.recipeapp.BuildConfig;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;
import com.siit.recipeapp.R;

import java.util.List;
import java.util.function.Consumer;

final class CommentPhotoStrip {
    private CommentPhotoStrip() {}

    static void show(View scroll, LinearLayout strip, List<Uri> photos, @Nullable Consumer<Uri> onRemove) {
        for (int i = 0; i < strip.getChildCount(); i++) {
            ImageView image = strip.getChildAt(i).findViewById(R.id.comment_photo_image);
            Glide.with(strip).clear(image);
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
            if (SupabaseCommentPhotos.isDownload(uri)) {
                loadSharedPhoto(strip, item, image, uri);
            } else {
                Glide.with(strip).load(uri).into(image);
            }
        }
    }

    private static void loadSharedPhoto(LinearLayout strip, View item, ImageView image, Uri uri) {
        FirebaseUser user = SupabaseCommentPhotos.verifiedUser();
        if (user == null) {
            return;
        }
        RequestManager images = Glide.with(strip);
        user.getIdToken(false).addOnSuccessListener(result -> {
            FirebaseUser active = SupabaseCommentPhotos.verifiedUser();
            if (item.getParent() != strip
                    || active == null || !user.getUid().equals(active.getUid()) || result.getToken() == null) {
                return;
            }
            LazyHeaders headers = new LazyHeaders.Builder()
                    .addHeader("Authorization", "Bearer " + result.getToken())
                    .addHeader("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                    .build();
            images.load(new GlideUrl(uri.toString(), headers)).into(image);
        });
    }

    static void setRemoveEnabled(LinearLayout strip, boolean enabled) {
        for (int i = 0; i < strip.getChildCount(); i++) {
            strip.getChildAt(i).findViewById(R.id.comment_photo_remove).setEnabled(enabled);
        }
    }
}
