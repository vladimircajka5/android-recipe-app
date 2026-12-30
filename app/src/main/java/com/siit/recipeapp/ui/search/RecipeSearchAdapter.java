package com.siit.recipeapp.ui.search;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Toast;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.RequestManager;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.firebase.FirebaseRatingRepository;
import com.siit.recipeapp.domain.report.ReportService;
import com.siit.recipeapp.domain.recipe.RecipeService;
import com.siit.recipeapp.ui.animation.FavoriteMotion;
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

// S2 Prikazuje rezultate pretrage i dopunjuje kartice podacima
public final class RecipeSearchAdapter extends ListAdapter<RecipeSearchResult, RecipeSearchAdapter.RecipeHolder> {

    private static final Object AVAILABILITY_CHANGED = new Object();
    private static final Object FAVORITE_CHANGED = new Object();
    private final Consumer<Recipe> openRecipe;
    private final RequestManager images;
    private final ReportService reports;
    private final String ownerId;
    private final boolean showDescription;
    private final Set<RecipeHolder> observing = new HashSet<>();
    private final RecipeService recipeService;
    private final Set<String> favoriteIds = new HashSet<>();
    private boolean favoritesReady;
    private Runnable stopFavorites;
    private Object favoriteBinding;

    public RecipeSearchAdapter(
            Consumer<Recipe> openRecipe,
            RequestManager images,
            @Nullable ReportService reports,
            @Nullable String ownerId,
            boolean showDescription,
            RecipeService recipeService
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
        this.showDescription = showDescription;
        this.recipeService = recipeService;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    // ===== Prikaz i povezivanje kartica =====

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
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recipe_discovery, parent, false);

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

        FavoriteMotion.reset(holder.favorite);
        bindFavorite(holder, recipe);
        holder.favorite.setOnClickListener(view -> toggleFavorite(recipe, view));

        bindAvailability(holder, result.missing);

        String url = recipe.getMainPhoto() == null
                ? null
                : recipe.getMainPhoto().getUri();

        holder.photoUrl = reports != null
                && url != null
                && url.startsWith("https://")
                ? url : null;

        holder.photo.setVisibility(holder.photoUrl == null ? View.GONE : View.INVISIBLE);

        holder.rating.setVisibility(
                ownerId == null ? View.GONE : View.INVISIBLE
        );

        holder.title.setText(recipe.getTitle());

        Context context = holder.itemView.getContext();

        bindDetails(holder, recipe);
        holder.allergens.setText(formatAllergens(context, recipe));

        String description = recipe.getDescription();
        boolean hasDescription = showDescription && description != null && !description.isBlank();
        holder.summary.setText(hasDescription ? description : null);
        holder.summary.setVisibility(hasDescription ? View.VISIBLE : View.GONE);

        holder.itemView.setOnClickListener(
                view -> openRecipe.accept(recipe)
        );

        if (holder.itemView.isAttachedToWindow()) {
            observeRow(holder);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecipeHolder holder, int position, @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) {
            super.onBindViewHolder(holder, position, payloads);
            return;
        }
        for (Object payload : payloads) {
            if (payload != AVAILABILITY_CHANGED && payload != FAVORITE_CHANGED) {
                super.onBindViewHolder(holder, position, payloads);
                return;
            }
        }
        if (payloads.contains(AVAILABILITY_CHANGED)) {
            bindAvailability(holder, getItem(position).missing);
        }
        if (payloads.contains(FAVORITE_CHANGED)) {
            bindFavorite(holder, getItem(position).recipe);
        }
    }

    // ===== Namirnice i podaci o receptu =====

    private static void bindAvailability(RecipeHolder holder, @Nullable List<MissingIngredient> missing) {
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

    private static void bindDetails(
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

    // ===== Zivotni ciklus kartice i adaptera =====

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
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);
        observeFavorites(recyclerView.getContext());
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        stopObservingFavorites();
        for (RecipeHolder holder : new ArrayList<>(observing)) {
            stopObserving(holder);
        }
        super.onDetachedFromRecyclerView(recyclerView);
    }

    // ===== Omiljeni recepti =====

    private void observeFavorites(Context context) {
        if (ownerId == null) {
            return;
        }

        Object binding = new Object();
        favoriteBinding = binding;
        stopFavorites = recipeService.observeFavoriteIds(ids -> {
            if (favoriteBinding != binding) {
                return;
            }
            if (favoritesReady && favoriteIds.equals(ids)) {
                return;
            }

            favoriteIds.clear();
            favoriteIds.addAll(ids);
            favoritesReady = true;
            notifyItemRangeChanged(0, getItemCount(), FAVORITE_CHANGED);
        }, error -> {
            if (favoriteBinding != binding) {
                return;
            }

            favoriteIds.clear();
            favoritesReady = false;
            notifyItemRangeChanged(0, getItemCount(), FAVORITE_CHANGED);
            Toast.makeText(context, R.string.recipe_favorites_load_failed, Toast.LENGTH_SHORT).show();
        });
    }

    private void bindFavorite(RecipeHolder holder, Recipe recipe) {
        boolean favorite = favoriteIds.contains(recipe.getId());
        holder.favorite.setEnabled(favoritesReady);
        holder.favorite.setSelected(favorite);
        holder.favorite.setImageResource(favorite ? R.drawable.ic_recipe_favorite_filled
                : R.drawable.ic_recipe_favorite_outline);
        holder.favorite.setContentDescription(holder.itemView.getContext().getString(favorite
                ? R.string.recipe_favorite_remove : R.string.recipe_favorite_add));
    }

    private void toggleFavorite(Recipe recipe, View button) {
        if (!favoritesReady) {
            return;
        }

        Context context = button.getContext();
        boolean adding = !favoriteIds.contains(recipe.getId());
        FavoriteMotion.play(button, adding);

        Object binding = favoriteBinding;
        recipeService.setFavorite(recipe.getId(), adding)
                .addOnFailureListener(error -> {
                    if (favoriteBinding == binding) {
                        Toast.makeText(context, R.string.recipe_favorite_save_failed,
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void stopObservingFavorites() {
        favoriteBinding = null;
        if (stopFavorites != null) {
            stopFavorites.run();
            stopFavorites = null;
        }
        favoriteIds.clear();
        favoritesReady = false;
    }

    // ===== Pracenje fotografija i ocena =====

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
                            if (count == 0) {
                                holder.rating.setText(R.string.recipe_rating_empty);
                            } else {
                                holder.rating.setText(holder.itemView.getContext().getString(
                                        R.string.home_recipe_rating,
                                        average,
                                        count
                                ));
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
        private final ImageView photo;
        private final ImageButton favorite;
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
            photo = row.findViewById(R.id.search_result_photo);
            favorite = row.findViewById(R.id.btn_recipe_card_favorite);
        }
    }
}
