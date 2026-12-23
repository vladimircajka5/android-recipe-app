package com.siit.recipeapp.ui.recipe;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportFormFragment;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.Set;

final class RecipePhotoGallery {
    private final RequestManager images;
    private final MainActivity activity;
    private final ReportService reports;
    private final View mainPhoto;
    private final View gallerySection;
    private final LinearLayout additionalPhotos;

    private Runnable stopModeration;
    private Object binding;

    RecipePhotoGallery(RecipeDetailFragment fragment, View root) {
        images = Glide.with(fragment);
        activity = (MainActivity) fragment.requireActivity();
        reports = ReportUi.serviceIfConfigured(root.getContext());
        mainPhoto = root.findViewById(R.id.recipe_detail_main_photo);
        gallerySection = root.findViewById(R.id.recipe_detail_gallery);
        additionalPhotos = root.findViewById(R.id.recipe_detail_additional_photos);
    }

    void showPreview(@DrawableRes int photo) {
        stop();
        if (photo != 0) {
            photoImage(mainPhoto).setImageResource(photo);
            mainPhoto.setVisibility(View.VISIBLE);
        }
    }

    void bind(Recipe recipe) {
        stop();
        if (reports == null) {
            render(recipe, Set.of(), false);
            return;
        }

        Object currentBinding = new Object();
        binding = currentBinding;
        stopModeration = reports.observeRemovedRecipePhotos(recipe.getId(), (removed, available) -> {
            if (binding == currentBinding) {
                render(recipe, removed, available);
            }
        });
    }

    void stop() {
        binding = null;
        if (stopModeration != null) {
            stopModeration.run();
            stopModeration = null;
        }

        images.clear(photoImage(mainPhoto));
        View flag = mainPhoto.findViewById(R.id.recipe_reportable_photo_flag);
        flag.setOnClickListener(null);
        flag.setVisibility(View.GONE);
        mainPhoto.setVisibility(View.GONE);
        clearAdditionalPhotos();
        gallerySection.setVisibility(View.GONE);
    }

    private void render(Recipe recipe, Set<String> removed, boolean reportable) {
        bindPhoto(mainPhoto, recipe.getId(), recipe.getMainPhoto(), true, removed, reportable);
        clearAdditionalPhotos();

        LayoutInflater inflater = LayoutInflater.from(additionalPhotos.getContext());
        float density = additionalPhotos.getResources().getDisplayMetrics().density;
        for (MediaAsset photo : recipe.getAdditionalPhotos()) {
            View item = inflater.inflate(R.layout.item_recipe_reportable_photo, additionalPhotos, false);
            if (bindPhoto(item, recipe.getId(), photo, false, removed, reportable)) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        Math.round(224 * density), ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMarginEnd(Math.round(8 * density));
                additionalPhotos.addView(item, params);
            }
        }
        gallerySection.setVisibility(additionalPhotos.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    private void clearAdditionalPhotos() {
        for (int index = 0; index < additionalPhotos.getChildCount(); index++) {
            images.clear(photoImage(additionalPhotos.getChildAt(index)));
        }
        additionalPhotos.removeAllViews();
    }

    private boolean bindPhoto(View item, String recipeId, @Nullable MediaAsset photo,
                              boolean main, Set<String> removed, boolean reportable) {
        ImageView image = photoImage(item);
        String url = photo == null ? null : photo.getUri();
        String targetId = url != null && url.startsWith("https://")
                ? ReportTarget.recipePhotoTargetId(recipeId, main, url) : null;
        View flag = item.findViewById(R.id.recipe_reportable_photo_flag);

        if (url == null || (targetId != null && removed.contains(targetId))) {
            images.clear(image);
            flag.setOnClickListener(null);
            flag.setVisibility(View.GONE);
            item.setVisibility(View.GONE);
            return false;
        }

        images.load(url).into(image);
        item.setVisibility(View.VISIBLE);
        boolean showFlag = reportable && targetId != null;
        flag.setVisibility(showFlag ? View.VISIBLE : View.GONE);
        if (showFlag) {
            flag.setOnClickListener(view -> activity.openProtectedFragment(
                    ReportFormFragment.newForTarget(targetId)));
        } else {
            flag.setOnClickListener(null);
        }
        return true;
    }

    private static ImageView photoImage(View item) {
        return item.findViewById(R.id.recipe_reportable_photo_image);
    }
}
