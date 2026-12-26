package com.siit.recipeapp.ui.recipe;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.google.android.material.card.MaterialCardView;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportFormFragment;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

// Prikaz jedne glavne fotografije i navigacionih slicica
final class RecipePhotoGallery {

    // Veze

    private final RequestManager images;
    private final MainActivity activity;
    private final ReportService reports;
    private final View mainPhoto;
    private final ImageView mainImage;
    private final View videoButton;
    private final View gallerySection;
    private final LinearLayout thumbnails;

    private Runnable stopModeration;
    private Object binding;
    private String boundRecipeId;
    private final List<MediaItem> source = new ArrayList<>();
    private final List<MediaItem> visible = new ArrayList<>();
    private int selectedIndex;
    private boolean reportable;

    // Constructor

    RecipePhotoGallery(RecipeDetailFragment fragment, View root) {
        images = Glide.with(fragment);
        activity = (MainActivity) fragment.requireActivity();
        reports = ReportUi.serviceIfConfigured(root.getContext());
        mainPhoto = root.findViewById(R.id.recipe_detail_main_photo);
        mainImage = root.findViewById(R.id.recipe_reportable_photo_image);
        videoButton = root.findViewById(R.id.btn_recipe_detail_video);
        gallerySection = root.findViewById(R.id.recipe_detail_gallery);
        thumbnails = root.findViewById(R.id.recipe_detail_additional_photos);
    }

    // ===== Funkcionalnosti =====

    void showPreview(@DrawableRes int photo) {
        stop();
        if (photo != 0) {
            mainImage.setImageResource(photo);
            mainPhoto.setVisibility(View.VISIBLE);
        }
    }

    void bind(Recipe recipe) {
        List<MediaItem> media = new ArrayList<>();
        addPhoto(media, recipe.getId(), recipe.getMainPhoto(), true);
        for (MediaAsset photo : recipe.getAdditionalPhotos()) {
            addPhoto(media, recipe.getId(), photo, false);
        }
        MediaAsset video = recipe.getVideo();
        if (video != null && validVideo(video.getUri())) {
            media.add(new MediaItem(video.getUri(), null, true));
        }

        if (Objects.equals(boundRecipeId, recipe.getId()) && source.equals(media)) return;

        stop();
        boundRecipeId = recipe.getId();
        source.addAll(media);
        if (reports == null) {
            render(Set.of(), false);
            return;
        }

        Object currentBinding = new Object();
        binding = currentBinding;
        stopModeration = reports.observeRemovedRecipePhotos(recipe.getId(), (removed, available) -> {
            if (binding == currentBinding) render(removed, available);
        });
    }

    void stop() {
        binding = null;
        boundRecipeId = null;
        if (stopModeration != null) {
            stopModeration.run();
            stopModeration = null;
        }
        source.clear();
        visible.clear();
        selectedIndex = 0;
        reportable = false;
        clearThumbnails();
        clearMainPhoto();
        gallerySection.setVisibility(View.GONE);
    }

    // ===== Prikaz =====

    private void render(Set<String> removed, boolean canReport) {
        MediaItem previous = selectedIndex < visible.size() ? visible.get(selectedIndex) : null;
        List<MediaItem> next = new ArrayList<>();
        for (MediaItem item : source) {
            if (item.targetId == null || !removed.contains(item.targetId)) next.add(item);
        }
        if (next.equals(visible) && reportable == canReport) return;

        visible.clear();
        visible.addAll(next);
        reportable = canReport;
        selectedIndex = previous == null ? 0 : Math.max(0, visible.indexOf(previous));
        clearThumbnails();
        if (visible.isEmpty()) {
            clearMainPhoto();
            gallerySection.setVisibility(View.GONE);
            return;
        }
        if (visible.size() > 1) {
            for (int i = 0; i < visible.size(); i++) addThumbnail(i);
        }
        gallerySection.setVisibility(visible.size() > 1 ? View.VISIBLE : View.GONE);
        showSelected();
    }

    private void addThumbnail(int index) {
        MediaItem item = visible.get(index);
        MaterialCardView card = new MaterialCardView(activity);
        card.setRadius(dp(10));
        card.setCardElevation(0);
        card.setStrokeColor(activity.getColor(R.color.app_primary));
        card.setCardBackgroundColor(activity.getColor(R.color.app_surface));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(68), dp(68));
        params.setMarginEnd(dp(8));

        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setContentDescription(activity.getString(item.video
                ? R.string.recipe_detail_watch_video : R.string.recipe_detail_photo_description));
        if (item.video) {
            image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            image.setPadding(dp(18), dp(18), dp(18), dp(18));
            image.setImageResource(R.drawable.ic_detail_video);
            image.setColorFilter(activity.getColor(R.color.app_primary));
        } else {
            images.load(item.url).into(image);
        }
        card.addView(image, new android.widget.FrameLayout.LayoutParams(-1, -1));
        thumbnails.addView(card, params);
        card.setOnClickListener(v -> {
            selectedIndex = index;
            showSelected();
        });
        bindReport(card, item);
    }

    private void showSelected() {
        MediaItem item = visible.get(selectedIndex);
        mainPhoto.setVisibility(View.VISIBLE);
        images.clear(mainImage);
        mainImage.setImageDrawable(null);
        mainImage.setVisibility(item.video ? View.INVISIBLE : View.VISIBLE);
        videoButton.setVisibility(item.video ? View.VISIBLE : View.GONE);
        videoButton.setOnClickListener(item.video ? v -> openVideo(item.url) : null);
        if (!item.video) images.load(item.url).into(mainImage);
        bindReport(mainImage, item);
        for (int i = 0; i < thumbnails.getChildCount(); i++) {
            MaterialCardView card = (MaterialCardView) thumbnails.getChildAt(i);
            card.setStrokeWidth(i == selectedIndex ? dp(2) : 0);
        }
    }

    private void clearMainPhoto() {
        images.clear(mainImage);
        mainImage.setImageDrawable(null);
        mainImage.setVisibility(View.VISIBLE);
        mainImage.setOnLongClickListener(null);
        mainImage.setLongClickable(false);
        videoButton.setOnClickListener(null);
        videoButton.setVisibility(View.GONE);
        mainPhoto.setVisibility(View.GONE);
    }

    private void clearThumbnails() {
        for (int i = 0; i < thumbnails.getChildCount(); i++) {
            MaterialCardView card = (MaterialCardView) thumbnails.getChildAt(i);
            images.clear((ImageView) card.getChildAt(0));
        }
        thumbnails.removeAllViews();
    }

    // ===== Pomocne metode =====

    private void bindReport(View anchor, MediaItem item) {
        anchor.setOnLongClickListener(null);
        anchor.setLongClickable(false);
        if (!reportable || item.targetId == null) return;
        anchor.setOnLongClickListener(v -> {
            PopupMenu popup = new PopupMenu(activity, anchor);
            popup.getMenu().add(R.string.report_photo_action);
            popup.setOnMenuItemClickListener(menuItem -> {
                activity.openProtectedFragment(ReportFormFragment.newForTarget(item.targetId));
                return true;
            });
            popup.show();
            return true;
        });
    }

    private void addPhoto(List<MediaItem> media, String recipeId, @Nullable MediaAsset photo, boolean main) {
        if (photo == null || photo.getUri() == null || photo.getUri().isBlank()) return;
        String url = photo.getUri();
        String target = url.startsWith("https://") ? ReportTarget.recipePhotoTargetId(recipeId, main, url) : null;
        media.add(new MediaItem(url, target, false));
    }

    private boolean validVideo(String url) {
        if (url == null) return false;
        Uri uri = Uri.parse(url);
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && !uri.getHost().isBlank();
    }

    private void openVideo(String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(activity, R.string.recipe_detail_video_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static final class MediaItem {
        final String url;
        final String targetId;
        final boolean video;

        MediaItem(String url, String targetId, boolean video) {
            this.url = url;
            this.targetId = targetId;
            this.video = video;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof MediaItem)) return false;
            MediaItem item = (MediaItem) other;
            return video == item.video && url.equals(item.url) && Objects.equals(targetId, item.targetId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(url, targetId, video);
        }
    }
}
