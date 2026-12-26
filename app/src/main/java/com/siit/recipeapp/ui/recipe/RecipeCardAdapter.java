package com.siit.recipeapp.ui.recipe;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.domain.recipe.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.animation.FavoriteMotion;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

// Prikazuje kartice recepata i stanje omiljenih recepata.
public class RecipeCardAdapter
        extends RecyclerView.Adapter<RecipeCardAdapter.RecipeViewHolder> {

    private static final String FAVORITE_STATE = "favorite_state";


    // Svojstva

    private final List<Recipe> recipes = new ArrayList<>();
    private final Consumer<Recipe> onClick;
    private final int cardWidth;
    private final ReportService reportService;
    private final Set<RecipeViewHolder> observing = new HashSet<>();
    private final Set<String> favoriteIds = new HashSet<>();
    private boolean favoritesReady;
    private Object favoriteBinding;

    // Veze

    private final RecipeService recipeService;
    private Runnable stopFavorites;


    // Constructor

    public RecipeCardAdapter(Consumer<Recipe> onClick, ReportService reportService, RecipeService recipeService) {
        this(onClick, reportService, recipeService, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    public RecipeCardAdapter(
            Consumer<Recipe> onClick,
            ReportService reportService,
            RecipeService recipeService,
            int cardWidth) {
        this.onClick = onClick;
        this.reportService = reportService;
        this.recipeService = recipeService;
        this.cardWidth = cardWidth;
    }


    // ===== Adapter =====

    // Kreiranje kartice
    @NonNull
    @Override
    public RecipeViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_recipe, parent, false);

        if (cardWidth > 0) {
            ViewGroup.LayoutParams params = view.getLayoutParams();
            params.width = cardWidth;
            view.setLayoutParams(params);
        }
        return new RecipeViewHolder(view);
    }

    // Popunjavanje kartice podacima recepta
    @Override
    public void onBindViewHolder(@NonNull RecipeViewHolder holder, int position) {

        Recipe recipe = recipes.get(position);

        FavoriteMotion.reset(holder.btnFavorite);
        holder.tvTitle.setText(recipe.getTitle());
        holder.itemView.setOnClickListener(v -> {
            int currentPosition = holder.getBindingAdapterPosition();
            if (currentPosition != RecyclerView.NO_POSITION) {
                onClick.accept(recipes.get(currentPosition));
            }
        });
        bindFavorite(holder, recipe);
        holder.btnFavorite.setOnClickListener(v -> toggleFavorite(recipe, v));

        bindPhoto(holder, recipe); // S2
    }

    // Promena favorita ne zahteva ponovno ucitavanje fotografije kartice
    @Override
    public void onBindViewHolder(@NonNull RecipeViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (!payloads.isEmpty()) {
            boolean favoriteOnly = true;
            for (Object payload : payloads) {
                if (!FAVORITE_STATE.equals(payload)) {
                    favoriteOnly = false;
                    break;
                }
            }
            if (favoriteOnly) {
                bindFavorite(holder, recipes.get(position));
                return;
            }
        }
        onBindViewHolder(holder, position);
    }

    @Override
    public void onViewRecycled(@NonNull RecipeViewHolder holder) {
        FavoriteMotion.reset(holder.btnFavorite);
        stopObserving(holder);
        Glide.with(holder.itemView).clear(holder.ivImage);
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
        for (RecipeViewHolder holder : new ArrayList<>(observing)) {
            stopObserving(holder);
        }
        super.onDetachedFromRecyclerView(recyclerView);
    }

    // Broj kartica
    @Override
    public int getItemCount() {
        return recipes.size();
    }


    // ===== Funkcionalnosti =====

    // Azuriranje liste recepata
    public void setRecipes(List<Recipe> values) {

        List<Recipe> updated = new ArrayList<>(values);

        DiffUtil.DiffResult result = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return recipes.size();
            }

            @Override
            public int getNewListSize() {
                return updated.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return recipes.get(oldPosition).getId().equals(updated.get(newPosition).getId());
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                Recipe oldRecipe = recipes.get(oldPosition);
                Recipe newRecipe = updated.get(newPosition);

                return Objects.equals(oldRecipe.getTitle(), newRecipe.getTitle())
                        && Objects.equals(getPhotoUrl(oldRecipe), getPhotoUrl(newRecipe));
            }
        });

        recipes.clear();
        recipes.addAll(updated);
        result.dispatchUpdatesTo(this);
    }


    private String getPhotoUrl(Recipe recipe) {
        return recipe.getMainPhoto() == null ? null : recipe.getMainPhoto().getUri();
    }


    // ===== Omiljeni recepti =====

    // Jedan listener za sve kartice, umesto posebnog za svaki recept
    private void observeFavorites(Context context) {
        if (recipeService == null || UserDataSession.currentOwnerId(context) == null) {
            return;
        }

        Object binding = new Object();
        favoriteBinding = binding;
        stopFavorites = recipeService.observeFavoriteIds(ids -> {
            if (favoriteBinding != binding) return;
            if (favoritesReady && favoriteIds.equals(ids)) return;

            favoriteIds.clear();
            favoriteIds.addAll(ids);
            favoritesReady = true;
            notifyItemRangeChanged(0, recipes.size(), FAVORITE_STATE);
        }, error -> {
            if (favoriteBinding != binding) return;

            favoriteIds.clear();
            favoritesReady = false;
            notifyItemRangeChanged(0, recipes.size(), FAVORITE_STATE);
            Toast.makeText(context, R.string.recipe_favorites_load_failed, Toast.LENGTH_SHORT).show();
        });
    }

    private void bindFavorite(RecipeViewHolder holder, Recipe recipe) {
        boolean favorite = favoriteIds.contains(recipe.getId());
        holder.btnFavorite.setVisibility(favoritesReady ? View.VISIBLE : View.GONE);
        holder.btnFavorite.setEnabled(favoritesReady);
        holder.btnFavorite.setSelected(favorite);
        holder.btnFavorite.setImageResource(favorite ? R.drawable.ic_recipe_favorite_filled
                : R.drawable.ic_recipe_favorite_outline);
        holder.btnFavorite.setContentDescription(holder.itemView.getContext().getString(favorite
                ? R.string.recipe_favorite_remove : R.string.recipe_favorite_add));
    }

    private void toggleFavorite(Recipe recipe, View button) {
        if (!favoritesReady) return;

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


    // ===== ViewHolder =====

    // S1 Cuva reference na elemente jedne kartice.
    public static class RecipeViewHolder
            extends RecyclerView.ViewHolder {

        // Veze

        private final ImageView ivImage;
        private final ImageButton btnFavorite;
        private final TextView tvTitle;
        private Runnable stopPhotoListener;
        private Object photoBinding;


        // Constructor

        public RecipeViewHolder(@NonNull View view) {

            super(view);

            ivImage = view.findViewById(
                    R.id.iv_recipe_card_image);

            tvTitle = view.findViewById(
                    R.id.tv_recipe_card_title);

            btnFavorite = view.findViewById(R.id.btn_recipe_card_favorite);
        }
    }


    // ===== S2 Report fotografija =====

    private void bindPhoto(RecipeViewHolder holder, Recipe recipe) {
        stopObserving(holder);
        String imageUrl = getPhotoUrl(recipe);
        Glide.with(holder.itemView).clear(holder.ivImage);
        if (reportService == null || imageUrl == null) {
            showPhoto(holder, imageUrl);
            return;
        }

        String targetId = ReportTarget.recipePhotoTargetId(recipe.getId(), true, imageUrl);
        Object binding = new Object();
        holder.photoBinding = binding;
        observing.add(holder);
        holder.stopPhotoListener = reportService.observeRemovedRecipePhotos(recipe.getId(), (removed, available) -> {
            if (holder.photoBinding == binding) {
                showPhoto(holder, removed.contains(targetId) ? null : imageUrl);
            }
        });
    }


    private void showPhoto(RecipeViewHolder holder, String url) {
        Glide.with(holder.itemView).load(url).centerCrop().into(holder.ivImage);
    }

    private void stopObserving(RecipeViewHolder holder) {
        holder.photoBinding = null;
        if (holder.stopPhotoListener != null) {
            holder.stopPhotoListener.run();
            holder.stopPhotoListener = null;
        }
        observing.remove(holder);
    }
}
