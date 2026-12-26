package com.siit.recipeapp.ui.comments;

import android.net.Uri;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;
import com.google.firebase.auth.FirebaseUser;
import com.siit.recipeapp.BuildConfig;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;

public final class CommentPhotoLoader {
    private CommentPhotoLoader() {}

    public static void clear(ImageView image) {
        image.setTag(R.id.comment_photo_image, null);
        Glide.with(image).clear(image);
    }

    public static void load(ImageView image, @Nullable Uri uri) {
        clear(image);
        if (uri == null) {
            return;
        }
        RequestManager images = Glide.with(image);
        if (!SupabaseCommentPhotos.isDownload(uri)) {
            images.load(uri).into(image);
            return;
        }
        Object request = new Object();
        image.setTag(R.id.comment_photo_image, request);
        FirebaseUser user = SupabaseCommentPhotos.verifiedUser();
        if (user == null) {
            return;
        }
        user.getIdToken(false).addOnSuccessListener(result -> {
            FirebaseUser active = SupabaseCommentPhotos.verifiedUser();
            if (image.getTag(R.id.comment_photo_image) != request || active == null
                    || !user.getUid().equals(active.getUid()) || result.getToken() == null) {
                return;
            }
            LazyHeaders headers = new LazyHeaders.Builder()
                    .addHeader("Authorization", "Bearer " + result.getToken())
                    .addHeader("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                    .build();
            images.load(new GlideUrl(uri.toString(), headers)).into(image);
        });
    }
}
