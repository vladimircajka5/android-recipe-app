package com.siit.recipeapp.ui.search;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.annotation.LayoutRes;

import com.bumptech.glide.RequestManager;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.firebase.FirebaseRatingRepository;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability.MissingIngredient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

public final class RecipeSearchAdapter extends ListAdapter<RecipeSearchResult, RecipeSearchAdapter.RecipeHolder> {

    private static final Object AVAILABILITY_CHANGED = new Object();
    private final Consumer<Recipe> openRecipe;
    private final RequestManager images;
    private final ReportService reports;
    private final String ownerId;
    @LayoutRes
    private final int itemLayout;
    private final Set<RecipeHolder> observing = new HashSet<>();

    public RecipeSearchAdapter(
            Consumer<Recipe> openRecipe,
            RequestManager images,
            @Nullable ReportService reports,
            @Nullable String ownerId
    ) {
        this(
                openRecipe,
                images,
                reports,
                ownerId,
                R.layout.item_recipe_search_result
        );
    }

    public RecipeSearchAdapter(
            Consumer<Recipe> openRecipe,
            RequestManager images,
            @Nullable ReportService reports,
            @Nullable String ownerId,
            @LayoutRes int itemLayout
    ) {
        super(new DiffUtil.ItemCallback<RecipeSearchResult>() {
            @Override
            public boolean areItemsTheSame(@NonNull RecipeSearchResult oldResult, @NonNull RecipeSearchResult newResult) {
                return oldResult.recipe.getId().equals(newResult.recipe.getId());
            }

            @SuppressLint("DiffUtilEquals")
            @Override
            public boolean areContentsTheSame(@NonNull RecipeSearchResult oldResult, @NonNull RecipeSearchResult newResult) {
                return oldResult.recipe == newResult.recipe && Objects.equals(oldResult.missing, newResult.missing);
            }

            @Override
            public Object getChangePayload(@NonNull RecipeSearchResult oldResult, @NonNull RecipeSearchResult newResult) {
                return oldResult.recipe == newResult.recipe ? AVAILABILITY_CHANGED : null;
            }
        });
        this.openRecipe = openRecipe;
        this.images = images;
        this.reports = reports;
        this.ownerId = ownerId;
        this.itemLayout = itemLayout;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    public void submitRecipes(@NonNull List<Recipe> recipes) {
        List<RecipeSearchResult> results = new ArrayList<>(recipes.size());

        for (Recipe recipe : recipes) {
            results.add(new RecipeSearchResult(recipe, null));
        }

        submitList(results);
    }

    @NonNull
    @Override
    public RecipeHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View row = LayoutInflater.from(parent.getContext()).inflate(itemLayout, parent, false);

        return new RecipeHolder(row);
    }

    @Override
    public void onBindViewHolder(
            @NonNull RecipeHolder holder,
            int position
    ) {
        stopObserving(holder);

        RecipeSearchResult result = getItem(position);
        Recipe recipe = result.recipe;

        holder.recipe = recipe;

        bindAvailability(holder, result.missing);

        String url = recipe.getMainPhoto() == null
                ? null
                : recipe.getMainPhoto().getUri();

        holder.photoUrl = reports != null
                && url != null
                && url.startsWith("https://")
                ? url : null;

        holder.photoSlot.setVisibility(
                holder.photoUrl == null ? View.GONE : View.VISIBLE
        );

        holder.rating.setVisibility(
                ownerId == null ? View.GONE : View.INVISIBLE
        );

        holder.title.setText(recipe.getTitle());

        Context context = holder.itemView.getContext();

        if (itemLayout == R.layout.item_home_recipe) {
            bindHomeDetails(holder, recipe);
        } else {
            holder.meta.setText(formatSummary(context, recipe));
        }

        holder.allergens.setText(formatAllergens(context, recipe));

        if (holder.summary != null) {
            String description = recipe.getDescription();

            holder.summary.setText(description);
            holder.summary.setVisibility(
                    description == null || description.isBlank()
                            ? View.GONE
                            : View.VISIBLE
            );
        }

        holder.itemView.setOnClickListener(
                view -> openRecipe.accept(recipe)
        );

        if (holder.itemView.isAttachedToWindow()) {
            observeRow(holder);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecipeHolder holder, int position, @NonNull List<Object> payloads) {
        if (payloads.contains(AVAILABILITY_CHANGED)) {
            bindAvailability(holder, getItem(position).missing);
        } else {
            super.onBindViewHolder(holder, position, payloads);
        }
    }

    private static void bindAvailability(RecipeHolder holder, @Nullable List<MissingIngredient> missing) {
        if (holder.availability == null) {
            return;
        }

        holder.availability.setVisibility(missing == null ? View.GONE : View.VISIBLE);
        if (missing == null) {
            holder.availability.setText(null);
            return;
        }
        if (missing.isEmpty()) {
            holder.availability.setText(R.string.search_can_make);
            return;
        }
        Context context = holder.itemView.getContext();
        List<String> ingredients = new ArrayList<>();
        for (MissingIngredient ingredient : missing) {
            int reason = reasonLabel(ingredient);
            ingredients.add(reason == 0 ? ingredient.name : context.getString(R.string.search_missing_reason,
                    ingredient.name, context.getString(reason)));
        }
        holder.availability.setText(context.getString(R.string.search_missing, missing.size(), String.join(", ", ingredients)));
    }

    private static int reasonLabel(MissingIngredient ingredient) {
        switch (ingredient.reason) {
            case UNKNOWN_QUANTITY:
                return R.string.search_quantity_unknown;
            case INSUFFICIENT:
                return R.string.search_quantity_insufficient;
            case INCOMPATIBLE_UNIT:
                return R.string.search_quantity_incompatible;
            case ABSENT:
                return 0;
        }
        throw new IllegalStateException("Unknown ingredient availability reason");
    }

    private static void bindHomeDetails(
            RecipeHolder holder,
            Recipe recipe
    ) {
        Context context = holder.itemView.getContext();

        List<String> categories = new ArrayList<>();

        if (recipe.getDishType() != null) {
            categories.add(recipe.getDishType().getName());
        }

        if (recipe.getMealType() != null) {
            categories.add(recipe.getMealType().getName());
        }

        if (recipe.getDietType() != null) {
            categories.add(recipe.getDietType().getName());
        }

        List<String> lines = new ArrayList<>();

        String author = recipe.getAuthorUsername();

        if (author != null && !author.isBlank()) {
            lines.add(context.getString(
                    R.string.recipe_detail_author,
                    author
            ));
        }

        if (!categories.isEmpty()) {
            lines.add(String.join(" · ", categories));
        }

        holder.meta.setText(String.join("\n", lines));

        holder.time.setText(context.getString(
                R.string.search_result_duration,
                recipe.getPreparationMinutes()
        ));

        int servings = recipe.getServings();

        holder.servings.setText(
                context.getResources().getQuantityString(
                        R.plurals.search_detail_servings,
                        servings,
                        servings
                )
        );
    }

    private static String formatSummary(Context context, Recipe recipe) {
        List<String> summary = new ArrayList<>();
        String author = recipe.getAuthorUsername();
        if (author != null && !author.isBlank()) {
            summary.add(context.getString(R.string.recipe_detail_author, author));
        }
        if (recipe.getDishType() != null) {
            summary.add(recipe.getDishType().getName());
        }
        if (recipe.getMealType() != null) {
            summary.add(recipe.getMealType().getName());
        }
        if (recipe.getDietType() != null) {
            summary.add(recipe.getDietType().getName());
        }
        summary.add(context.getString(R.string.search_result_duration, recipe.getPreparationMinutes()));
        int servings = recipe.getServings();
        summary.add(context.getResources().getQuantityString(R.plurals.search_detail_servings, servings, servings));
        return String.join(" · ", summary);
    }

    private static String formatAllergens(Context context, Recipe recipe) {
        List<RecipeIngredient> ingredients = recipe.getIngredients();
        boolean complete = !ingredients.isEmpty();
        Set<String> allergenIds = new LinkedHashSet<>();
        for (RecipeIngredient ingredient : ingredients) {
            List<String> ids = ingredient.getIngredient().getAllergenIds();
            if (ids == null) {
                complete = false;
            } else {
                allergenIds.addAll(ids);
            }
        }

        Map<String, String> namesById = new HashMap<>();
        for (Allergen allergen : recipe.getAllergens()) {
            namesById.put(allergen.getId(), allergen.getName());
        }
        List<String> names = new ArrayList<>();
        for (String id : allergenIds) {
            names.add(namesById.getOrDefault(id, id));
        }
        if (complete) {
            return names.isEmpty() ? context.getString(R.string.search_detail_no_allergens)
                    : context.getString(R.string.search_detail_allergens, String.join(", ", names));
        }
        String unknown = context.getString(R.string.search_result_allergens_unknown);
        return names.isEmpty() ? unknown
                : context.getString(R.string.search_detail_allergens, String.join(", ", names)) + "\n" + unknown;
    }

    @Override
    public void onViewAttachedToWindow(@NonNull RecipeHolder holder) {
        super.onViewAttachedToWindow(holder);
        if (holder.binding == null && holder.recipe != null) {
            observeRow(holder);
        }
    }

    @Override
    public void onViewRecycled(@NonNull RecipeHolder holder) {
        stopObserving(holder);
        holder.recipe = null;
        holder.photoUrl = null;
        super.onViewRecycled(holder);
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        for (RecipeHolder holder : new ArrayList<>(observing)) {
            stopObserving(holder);
        }
        super.onDetachedFromRecyclerView(recyclerView);
    }

    private void observeRow(RecipeHolder holder) {
        Recipe recipe = holder.recipe;
        Object binding = new Object();
        holder.binding = binding;
        observing.add(holder);
        observePhoto(holder, recipe.getId(), binding);
        if (ownerId != null) {
            observeRating(holder, recipe.getId(), binding);
        }
    }

    private void observePhoto(RecipeHolder holder, String recipeId, Object binding) {
        String url = holder.photoUrl;
        if (url == null || reports == null) {
            return;
        }
        String target = ReportTarget.recipePhotoTargetId(recipeId, true, url);
        holder.stopPhoto = reports.observeRemovedRecipePhotos(recipeId, (removed, available) -> {
            if (holder.binding != binding) {
                return;
            }
            if (!available || removed.contains(target)) {
                images.clear(holder.photo);
                holder.photo.setVisibility(View.INVISIBLE);
            } else if (holder.photo.getVisibility() != View.VISIBLE) {
                images.load(url).centerCrop().into(holder.photo);
                holder.photo.setVisibility(View.VISIBLE);
            }
        });
    }

    private void observeRating(RecipeHolder holder, String recipeId, Object binding) {
        holder.ratingListener = new FirebaseRatingRepository(recipeId, ownerId)
                .observe(new FirebaseRatingRepository.Observer() {
                    @Override
                    public void onRatingsChanged(double average, int count, int ownStars) {
                        if (holder.binding == binding) {
                            Context context = holder.itemView.getContext();

                            if (count == 0) {
                                holder.rating.setText(R.string.recipe_rating_empty);

                            } else if (itemLayout == R.layout.item_home_recipe) {
                                holder.rating.setText(context.getString(
                                        R.string.home_recipe_rating,
                                        average,
                                        count
                                ));

                            } else {
                                holder.rating.setText(
                                        context.getResources().getQuantityString(
                                                R.plurals.recipe_rating_summary,
                                                count,
                                                average,
                                                count
                                        )
                                );
                            }
                            holder.rating.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onError() {
                        if (holder.binding == binding) {
                            holder.rating.setVisibility(View.INVISIBLE);
                        }
                    }
                });
    }

    private void stopObserving(RecipeHolder holder) {
        holder.binding = null;
        if (holder.stopPhoto != null) {
            holder.stopPhoto.run();
            holder.stopPhoto = null;
        }
        if (holder.ratingListener != null) {
            holder.ratingListener.remove();
            holder.ratingListener = null;
        }
        observing.remove(holder);
        images.clear(holder.photo);
        holder.photo.setVisibility(View.INVISIBLE);
        holder.rating.setText(null);
        holder.rating.setVisibility(View.INVISIBLE);
    }

    static final class RecipeHolder extends RecyclerView.ViewHolder {
        private final TextView title;
        private final TextView meta;
        private final TextView summary;
        private final TextView allergens;
        private final TextView rating;
        private final TextView availability;
        private final TextView time;
        private final TextView servings;
        private final View photoSlot;
        private final ImageView photo;
        private Recipe recipe;
        private String photoUrl;
        private Object binding;
        private Runnable stopPhoto;
        private ListenerRegistration ratingListener;

        RecipeHolder(View row) {
            super(row);
            title = row.findViewById(R.id.search_result_title);
            meta = row.findViewById(R.id.search_result_meta);
            summary = row.findViewById(R.id.search_result_summary);
            allergens = row.findViewById(R.id.search_result_allergens);
            rating = row.findViewById(R.id.search_result_rating);
            availability = row.findViewById(R.id.search_result_availability);
            time = row.findViewById(R.id.tv_home_recipe_time);
            servings = row.findViewById(R.id.tv_home_recipe_servings);
            photoSlot = row.findViewById(R.id.search_result_photo_slot);
            photo = row.findViewById(R.id.search_result_photo);
        }
    }
}
