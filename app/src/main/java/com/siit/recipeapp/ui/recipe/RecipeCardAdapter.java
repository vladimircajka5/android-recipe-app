package com.siit.recipeapp.ui.recipe;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.domain.service.ReportService;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class RecipeCardAdapter
        extends RecyclerView.Adapter<RecipeCardAdapter.RecipeViewHolder> {

    // Svojstva

    private final List<Recipe> recipes = new ArrayList<>();
    private final Consumer<Recipe> onClick;
    private final ReportService reportService;
    private final Set<RecipeViewHolder> observing = new HashSet<>();


    // Constructor

    public RecipeCardAdapter(Consumer<Recipe> onClick, ReportService reportService) {
        this.onClick = onClick;
        this.reportService = reportService;
    }


    // ===== Adapter =====

    // Kreiranje kartice
    @NonNull
    @Override
    public RecipeViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent, int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_recipe, parent, false);

        return new RecipeViewHolder(view);
    }

    // Popunjavanje kartice podacima recepta
    @Override
    public void onBindViewHolder(
            @NonNull RecipeViewHolder holder, int position) {

        Recipe recipe = recipes.get(position);

        holder.tvTitle.setText(recipe.getTitle());
        holder.itemView.setOnClickListener(v -> onClick.accept(recipe));

        stopObserving(holder);
        String imageUrl = recipe.getMainPhoto() == null ? null : recipe.getMainPhoto().getUri();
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

    @Override
    public void onViewRecycled(@NonNull RecipeViewHolder holder) {
        stopObserving(holder);
        Glide.with(holder.itemView).clear(holder.ivImage);
        super.onViewRecycled(holder);
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        for (RecipeViewHolder holder : new ArrayList<>(observing)) {
            stopObserving(holder);
        }
        super.onDetachedFromRecyclerView(recyclerView);
    }

    private void stopObserving(RecipeViewHolder holder) {
        holder.photoBinding = null;
        if (holder.stopPhotoListener != null) {
            holder.stopPhotoListener.run();
            holder.stopPhotoListener = null;
        }
        observing.remove(holder);
    }

    // Broj kartica
    @Override
    public int getItemCount() {
        return recipes.size();
    }


    // ===== Funkcionalnosti =====

    // Azuriranje liste recepata
    public void setRecipes(List<Recipe> values) {

        recipes.clear();
        recipes.addAll(values);

        notifyDataSetChanged();
    }


    // ===== ViewHolder =====

    public static class RecipeViewHolder
            extends RecyclerView.ViewHolder {

        // Veze

        private final ImageView ivImage;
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
        }
    }

}
