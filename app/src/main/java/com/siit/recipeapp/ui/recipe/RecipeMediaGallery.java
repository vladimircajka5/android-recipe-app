package com.siit.recipeapp.ui.recipe;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import com.bumptech.glide.Glide;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.local.YouTubeLinks;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.media.MediaPurpose;
import com.siit.recipeapp.data.model.media.MediaType;
import com.siit.recipeapp.data.model.recipe.Recipe;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class RecipeMediaGallery {

    // Svojstva

    private final List<MediaAsset> photos = new ArrayList<>();
    private MediaAsset video;
    private int selected;

    // Veze

    private final View root;
    private final ImageView preview;
    private final VideoView videoView;
    private final TextView empty;
    private final TextView selectedLabel;
    private final LinearLayout thumbnails;
    private final Button play;
    private final Button remove;
    private final boolean editable;
    private final Runnable pickPhoto;
    private final MediaController controller;


    // Constructor

    public RecipeMediaGallery(View root, boolean editable, Runnable pickPhoto) {

        this.root = root;
        this.editable = editable;
        this.pickPhoto = pickPhoto;
        preview = root.findViewById(R.id.iv_recipe_media_preview);
        videoView = root.findViewById(R.id.vv_recipe_media_preview);
        empty = root.findViewById(R.id.tv_recipe_media_empty);
        selectedLabel = root.findViewById(R.id.tv_recipe_media_selected);
        thumbnails = root.findViewById(R.id.ll_recipe_media_thumbnails);
        play = root.findViewById(R.id.btn_recipe_media_play);
        remove = root.findViewById(R.id.btn_recipe_media_remove);
        Button add = root.findViewById(R.id.btn_recipe_media_add);

        controller = new MediaController(root.getContext());
        controller.setAnchorView(videoView);
        videoView.setMediaController(controller);
        videoView.setOnErrorListener((player, what, extra) -> {
            stop();
            showSelected();
            Toast.makeText(root.getContext(), R.string.recipe_media_unavailable,
                    Toast.LENGTH_SHORT).show();
            return true;
        });

        add.setVisibility(editable ? View.VISIBLE : View.GONE);
        remove.setVisibility(editable ? View.VISIBLE : View.GONE);
        add.setOnClickListener(v -> showAddDialog());
        remove.setOnClickListener(v -> removeSelected());

        render();
    }


    // ===== Podaci =====

    public void setRecipe(Recipe recipe) {

        photos.clear();
        video = null;
        selected = 0;

        if (recipe != null) {
            if (recipe.getMainPhoto() != null) {
                photos.add(recipe.getMainPhoto());
            }
            photos.addAll(recipe.getAdditionalPhotos());
            video = recipe.getVideo();
        }

        render();
    }

    // Prva fotografija je naslovna, nezavisno od trenutno izabranog prikaza
    public void applyTo(Recipe recipe) {

        recipe.setMainPhoto(photos.isEmpty() ? null
                : withPurpose(photos.get(0), MediaPurpose.RECIPE_MAIN_PHOTO));

        List<MediaAsset> additional = new ArrayList<>();
        for (int i = 1; i < photos.size(); i++) {
            additional.add(withPurpose(photos.get(i), MediaPurpose.RECIPE_ADDITIONAL_PHOTO));
        }

        recipe.setAdditionalPhotos(additional);
        recipe.setVideo(video);
    }

    private MediaAsset withPurpose(MediaAsset media, MediaPurpose purpose) {
        return new MediaAsset(media.getUri(), media.getCaption(), media.getUploadedAt(),
                media.getMediaType(), purpose);
    }


    // ===== Dodavanje i uklanjanje =====

    private void showAddDialog() {

        String[] types = {root.getContext().getString(R.string.recipe_media_image),
                root.getContext().getString(R.string.recipe_media_video)};

        new MaterialAlertDialogBuilder(root.getContext())
                .setTitle(R.string.recipe_media_add)
                .setItems(types, (dialog, which) -> {
                    if (which == 0) pickPhoto.run();
                    else showVideoUrlDialog();
                })
                .show();
    }

    private void showVideoUrlDialog() {

        EditText input = new EditText(root.getContext());
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint(R.string.recipe_media_url);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(root.getContext())
                .setTitle(R.string.recipe_media_video)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_media_add, null)
                .create();

        dialog.setOnShowListener(v -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    String url = input.getText().toString().trim();
                    if (!isHttpsUrl(url)) {
                        input.setError(root.getContext().getString(R.string.recipe_media_invalid_url));
                        return;
                    }
                    dialog.dismiss();
                    if (video != null) {
                        new MaterialAlertDialogBuilder(root.getContext())
                                .setMessage(R.string.recipe_media_replace_video)
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(R.string.recipe_media_replace,
                                        (d, w) -> addVideo(url))
                                .show();
                    } else {
                        addVideo(url);
                    }
                }));
        dialog.show();
    }

    // Fotografija ostaje lokalna dok se recept ne sacuva.
    public void addPhoto(Uri uri) {
        if (!editable || uri == null || !"content".equals(uri.getScheme())) return;

        photos.add(new MediaAsset(uri.toString(), null, LocalDateTime.now(), MediaType.IMAGE,
                photos.isEmpty() ? MediaPurpose.RECIPE_MAIN_PHOTO
                        : MediaPurpose.RECIPE_ADDITIONAL_PHOTO));
        selected = photos.size() - 1;
        render();
    }

    public boolean hasPendingPhotos() {
        for (MediaAsset photo : photos) {
            if ("content".equals(Uri.parse(photo.getUri()).getScheme())) return true;
        }
        return false;
    }

    private void addVideo(String url) {
        video = new MediaAsset(url, null, LocalDateTime.now(), MediaType.VIDEO,
                MediaPurpose.RECIPE_VIDEO);
        selected = photos.size();
        render();
    }

    private void removeSelected() {

        if (selected < photos.size()) {
            photos.remove(selected);
        } else if (video != null) {
            video = null;
        }

        selected = Math.max(0, Math.min(selected, count() - 1));
        render();
    }


    // ===== Prikaz =====

    private int count() {
        return photos.size() + (video == null ? 0 : 1);
    }

    private void render() {

        thumbnails.removeAllViews();
        int primary = MaterialColors.getColor(root, androidx.appcompat.R.attr.colorPrimary);

        for (int i = 0; i < count(); i++) {

            final int index = i;
            boolean isVideo = i == photos.size();
            View tile = LayoutInflater.from(root.getContext()).inflate(
                    R.layout.item_recipe_media_thumbnail, thumbnails, false);
            ImageView image = tile.findViewById(R.id.iv_recipe_media_thumbnail);
            TextView label = tile.findViewById(R.id.tv_recipe_media_thumbnail);

            if (isVideo) {
                image.setImageResource(android.R.drawable.ic_media_play);
                image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                label.setText(R.string.recipe_media_video);
            } else {
                Glide.with(root).load(photos.get(i).getUri()).centerCrop().into(image);
                label.setText(i == 0 ? R.string.recipe_media_cover : R.string.recipe_media_image);
            }

            if (i == selected) {
                tile.setBackgroundColor(primary);
            }
            tile.setOnClickListener(v -> {
                selected = index;
                render();
            });
            thumbnails.addView(tile);
        }

        remove.setEnabled(editable && count() > 0);
        showSelected();
    }

    private void showSelected() {

        stop();
        Glide.with(root).clear(preview);
        preview.setImageDrawable(null);
        preview.setVisibility(View.VISIBLE);
        play.setVisibility(View.GONE);
        empty.setVisibility(count() == 0 ? View.VISIBLE : View.GONE);
        selectedLabel.setText("");

        if (count() == 0) {
            return;
        }

        if (selected < photos.size()) {
            selectedLabel.setText(selected == 0 ? R.string.recipe_media_cover
                    : R.string.recipe_media_image);
            Glide.with(root).load(photos.get(selected).getUri()).centerCrop().into(preview);
            return;
        }

        selectedLabel.setText(R.string.recipe_media_video);
        play.setVisibility(View.VISIBLE);
        String url = video.getUri();

        // YouTube nije direktan video fajl; otvara se u odgovarajucem plejeru.
        if (YouTubeLinks.isValid(url)) {
            play.setText(R.string.recipe_media_open_video);
            play.setOnClickListener(v -> openVideo(url));
        } else {
            play.setText(R.string.recipe_media_play);
            play.setOnClickListener(v -> {
                preview.setVisibility(View.GONE);
                play.setVisibility(View.GONE);
                videoView.setVisibility(View.VISIBLE);
                videoView.setVideoURI(Uri.parse(url));
                videoView.start();
            });
        }
    }

    private void openVideo(String url) {
        try {
            root.getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException error) {
            Toast.makeText(root.getContext(), R.string.recipe_media_unavailable,
                    Toast.LENGTH_SHORT).show();
        }
    }

    public void stop() {
        if (videoView.getVisibility() == View.VISIBLE) {
            videoView.stopPlayback();
        }
        controller.hide();
        videoView.setVisibility(View.GONE);
    }

    public void pause() {
        if (videoView.isPlaying()) {
            videoView.pause();
        }
        controller.hide();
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
        state.putInt("selected", selected);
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
        video = videoState == null ? null : fromBundle(videoState, MediaType.VIDEO, MediaPurpose.RECIPE_VIDEO);
        selected = Math.max(0, Math.min(state.getInt("selected"), count() - 1));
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
