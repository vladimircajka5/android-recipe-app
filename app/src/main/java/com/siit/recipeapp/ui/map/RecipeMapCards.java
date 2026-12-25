package com.siit.recipeapp.ui.map;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.bumptech.glide.RequestManager;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.domain.service.ReportService;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class RecipeMapCards {

    private final Context context;
    private final LinearLayout container;
    private final RequestManager images;
    private final ReportService reports;
    private final RecipeMapRatings ratings;
    private final Consumer<RecipeMapEntry> onClick;

    private final List<Runnable> cleanup = new ArrayList<>();

    private int version;

    RecipeMapCards(
            LinearLayout container,
            RequestManager images,
            ReportService reports,
            RecipeMapRatings ratings,
            Consumer<RecipeMapEntry> onClick) {

        this.context = container.getContext();
        this.container = container;
        this.images = images;
        this.reports = reports;
        this.ratings = ratings;
        this.onClick = onClick;
    }

    void render(List<RecipeMapEntry> entries) {
        clear();

        for (RecipeMapEntry entry : entries) {
            addRecipe(entry);
        }
    }

    private void addRecipe(RecipeMapEntry entry) {
        View card = LayoutInflater.from(context).inflate(
                R.layout.item_map_recipe,
                container,
                false
        );

        TextView title = card.findViewById(
                R.id.tv_map_recipe_title);

        TextView author = card.findViewById(
                R.id.tv_map_recipe_author);

        TextView meta = card.findViewById(
                R.id.tv_map_recipe_meta);

        TextView origin = card.findViewById(
                R.id.tv_map_recipe_origin);

        TextView rating = card.findViewById(
                R.id.tv_map_recipe_rating);

        ImageView photo = card.findViewById(
                R.id.iv_map_recipe);

        title.setText(entry.getTitle());

        author.setText(context.getString(
                R.string.map_recipe_author,
                entry.getAuthor()
        ));

        author.setVisibility(entry.getAuthor().isEmpty()
                ? View.GONE
                : View.VISIBLE);

        List<String> details = new ArrayList<>();

        if (!entry.getDishType().isEmpty()) {
            details.add(entry.getDishType());
        }

        if (!entry.getMealType().isEmpty()) {
            details.add(entry.getMealType());
        }

        details.add(context.getString(
                R.string.search_result_duration,
                entry.getPreparationMinutes()
        ));

        meta.setText(String.join(" · ", details));

        origin.setText(context.getString(
                R.string.map_recipe_origin,
                locationName(context, entry.getOrigin())
        ));

        bindPhoto(photo, entry);
        bindRating(rating, entry);

        card.setOnClickListener(v -> onClick.accept(entry));

        LinearLayout.LayoutParams params =
                (LinearLayout.LayoutParams) card.getLayoutParams();

        params.bottomMargin = dp(12);

        container.addView(card);
    }

    private void bindPhoto(
            ImageView photo,
            RecipeMapEntry entry) {

        showPlaceholder(photo);

        String url = entry.getPhotoUrl();

        if (url == null || reports == null) {
            return;
        }

        int request = version;

        String target = ReportTarget.recipePhotoTargetId(
                entry.getId(),
                true,
                url
        );

        Runnable stop = reports.observeRemovedRecipePhotos(
                entry.getId(),
                (removed, available) -> {

                    if (request != version) {
                        return;
                    }

                    if (!available || removed.contains(target)) {
                        images.clear(photo);
                        showPlaceholder(photo);
                        return;
                    }

                    photo.setImageTintList(null);
                    photo.setPadding(0, 0, 0, 0);
                    photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    photo.setContentDescription(entry.getTitle());

                    images.load(url)
                            .centerCrop()
                            .error(R.drawable.ic_nav_recipes)
                            .into(photo);
                }
        );

        cleanup.add(stop);
        cleanup.add(() -> images.clear(photo));
    }

    private void showPlaceholder(ImageView photo) {
        photo.setImageResource(R.drawable.ic_nav_recipes);

        photo.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(
                        context,
                        R.color.app_text_secondary
                )
        ));

        photo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);

        int padding = dp(36);

        photo.setPadding(
                padding,
                padding,
                padding,
                padding
        );

        photo.setContentDescription(
                context.getString(R.string.map_no_photo)
        );
    }

    private void bindRating(
            TextView view,
            RecipeMapEntry entry) {

        if (!ratings.isAvailable()) {
            view.setVisibility(View.GONE);
            return;
        }

        Double existing = ratings.getAverage(entry.getId());

        if (existing != null) {
            showRating(view, existing);
            return;
        }

        view.setVisibility(View.INVISIBLE);

        int request = version;

        ListenerRegistration listener = ratings.observe(
                entry.getId(),
                average -> {
                    if (request == version) {
                        showRating(view, average);
                    }
                },
                () -> {
                    if (request == version) {
                        view.setVisibility(View.GONE);
                    }
                }
        );

        if (listener != null) {
            cleanup.add(listener::remove);
        }
    }

    private void showRating(TextView view, double average) {
        view.setVisibility(View.VISIBLE);

        view.setText(average > 0
                ? context.getString(
                R.string.map_recipe_rating, average)
                : context.getString(
                R.string.map_recipe_not_rated));
    }

    static String locationName(
            Context context,
            Location location) {

        if (location == null) {
            return context.getString(R.string.map_unknown_origin);
        }

        List<String> parts = new ArrayList<>();

        for (String part : new String[]{
                location.getCity(),
                location.getRegion(),
                location.getCountry()
        }) {
            if (part != null && !part.trim().isEmpty()) {
                parts.add(part.trim());
            }
        }

        return parts.isEmpty()
                ? context.getString(R.string.map_unknown_origin)
                : String.join(", ", parts);
    }

    private int dp(int value) {
        return Math.round(
                value * context.getResources()
                        .getDisplayMetrics().density
        );
    }

    void clear() {
        version++;

        for (Runnable action : cleanup) {
            action.run();
        }

        cleanup.clear();
        container.removeAllViews();
    }
}