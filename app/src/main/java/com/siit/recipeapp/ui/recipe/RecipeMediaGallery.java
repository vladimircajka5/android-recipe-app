package com.siit.recipeapp.ui.recipe;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.bumptech.glide.Glide;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.media.MediaPurpose;
import com.siit.recipeapp.data.model.media.MediaType;
import com.siit.recipeapp.data.model.recipe.Recipe;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

// Upravlja fotografijama i video zapisom u editoru recepta.
public final class RecipeMediaGallery {

    // Svojstva

    private final List<MediaAsset> photos = new ArrayList<>();
    private MediaAsset video;
    private boolean enabled = true;


    // Veze

    private final LinearLayout thumbnails;
    private final EditText videoUrl;
    private final Runnable pickPhoto;


    // Constructor

    public RecipeMediaGallery(View root, Runnable pickPhoto) {

        this.pickPhoto = pickPhoto;
        thumbnails = root.findViewById(R.id.ll_recipe_media_thumbnails);
        videoUrl = root.findViewById(R.id.et_recipe_media_video_url);

        render();
    }


    // ===== Podaci =====

    public void setRecipe(Recipe recipe) {

        photos.clear();
        video = null;

        if (recipe != null) {
            if (recipe.getMainPhoto() != null) photos.add(recipe.getMainPhoto());
            photos.addAll(recipe.getAdditionalPhotos());
            video = recipe.getVideo();
        }

        videoUrl.setText(video == null ? "" : video.getUri());
        render();
    }

    public void applyTo(Recipe recipe) {

        String url = videoUrl.getText().toString().trim();
        if (!url.isEmpty() && !isHttpsUrl(url)) {
            videoUrl.setError(videoUrl.getContext().getString(R.string.recipe_media_invalid_url));
            throw new IllegalArgumentException(videoUrl.getContext().getString(
                    R.string.recipe_media_invalid_url));
        }

        recipe.setMainPhoto(photos.isEmpty() ? null
                : withPurpose(photos.get(0), MediaPurpose.RECIPE_MAIN_PHOTO));

        List<MediaAsset> additional = new ArrayList<>();
        for (int i = 1; i < photos.size(); i++) {
            additional.add(withPurpose(photos.get(i), MediaPurpose.RECIPE_ADDITIONAL_PHOTO));
        }
        recipe.setAdditionalPhotos(additional);

        if (url.isEmpty()) {
            recipe.setVideo(null);
        } else if (video != null && url.equals(video.getUri())) {
            recipe.setVideo(video);
        } else {
            recipe.setVideo(new MediaAsset(url, null, LocalDateTime.now(), MediaType.VIDEO,
                    MediaPurpose.RECIPE_VIDEO));
        }
    }

    private MediaAsset withPurpose(MediaAsset media, MediaPurpose purpose) {
        return new MediaAsset(media.getUri(), media.getCaption(), media.getUploadedAt(),
                media.getMediaType(), purpose);
    }

    public void addPhoto(Uri uri) {

        if (uri == null || !"content".equals(uri.getScheme())) return;

        MediaPurpose purpose = photos.isEmpty() ? MediaPurpose.RECIPE_MAIN_PHOTO
                : MediaPurpose.RECIPE_ADDITIONAL_PHOTO;
        photos.add(new MediaAsset(uri.toString(), null, LocalDateTime.now(), MediaType.IMAGE, purpose));
        render();
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        videoUrl.setEnabled(enabled);
    }


    // ===== Prikaz =====

    private void render() {
        renderPhotos(thumbnails, photos, pickPhoto, () -> enabled);
    }

    // Isti prikaz za fotografije recepta i fotografije pojedinacnog koraka.
    static void renderPhotos(
            LinearLayout container,
            List<MediaAsset> photos,
            Runnable pickPhoto,
            BooleanSupplier canEdit) {

        for (int i = 0; i < container.getChildCount(); i++) {
            ImageView image = container.getChildAt(i).findViewById(R.id.iv_recipe_step_photo);
            Glide.with(container).clear(image);
        }
        container.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(container.getContext());

        for (MediaAsset photo : photos) {
            View item = inflater.inflate(R.layout.item_recipe_step_photo, container, false);
            ImageView image = item.findViewById(R.id.iv_recipe_step_photo);
            View remove = item.findViewById(R.id.btn_recipe_step_photo_remove);
            Glide.with(container).load(photo.getUri()).centerCrop().into(image);
            remove.setOnClickListener(v -> {
                if (!canEdit.getAsBoolean()) return;
                photos.remove(photo);
                renderPhotos(container, photos, pickPhoto, canEdit);
            });
            container.addView(item);
        }

        // Prazna kartica je uvek poslednja, bez obzira na broj fotografija.
        View add = inflater.inflate(R.layout.item_recipe_step_photo, container, false);
        ImageView placeholder = add.findViewById(R.id.iv_recipe_step_photo);
        placeholder.setImageResource(R.drawable.ic_profile_photo_placeholder);
        placeholder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        add.findViewById(R.id.btn_recipe_step_photo_remove).setVisibility(View.GONE);
        add.setContentDescription(container.getContext().getString(R.string.recipe_editor_add_photo));
        add.setFocusable(true);
        add.setOnClickListener(v -> {
            if (canEdit.getAsBoolean()) pickPhoto.run();
        });
        container.addView(add);
    }


    // ===== Cuvanje stanja =====

    public Bundle saveState() {
        Bundle state = new Bundle();
        ArrayList<Bundle> values = new ArrayList<>();
        for (MediaAsset photo : photos) {
            values.add(toBundle(photo));
        }
        state.putParcelableArrayList("photos", values);
        state.putBundle("video", video == null ? null : toBundle(video));
        state.putString("videoUrl", videoUrl.getText().toString());
        return state;
    }

    public void restoreState(Bundle state) {
        if (state == null) return;
        photos.clear();
        ArrayList<Bundle> values = state.getParcelableArrayList("photos", Bundle.class);
        if (values != null) {
            for (Bundle value : values) {
                photos.add(fromBundle(value, MediaType.IMAGE, MediaPurpose.RECIPE_ADDITIONAL_PHOTO));
            }
        }
        Bundle videoState = state.getBundle("video");
        video = videoState == null ? null : fromBundle(videoState, MediaType.VIDEO,
                MediaPurpose.RECIPE_VIDEO);
        videoUrl.setText(state.getString("videoUrl", video == null ? "" : video.getUri()));
        render();
    }

    private Bundle toBundle(MediaAsset media) {
        Bundle state = new Bundle();
        state.putString("url", media.getUri());
        state.putString("caption", media.getCaption());
        state.putString("date", media.getUploadedAt() == null ? null : media.getUploadedAt().toString());
        return state;
    }

    private MediaAsset fromBundle(Bundle state, MediaType type, MediaPurpose purpose) {
        String date = state.getString("date");
        return new MediaAsset(state.getString("url"), state.getString("caption"),
                date == null ? null : LocalDateTime.parse(date), type, purpose);
    }

    private boolean isHttpsUrl(String url) {
        try {
            URI uri = URI.create(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }
}
