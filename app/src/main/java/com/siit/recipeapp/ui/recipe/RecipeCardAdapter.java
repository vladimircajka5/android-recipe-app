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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class RecipeCardAdapter
        extends RecyclerView.Adapter<RecipeCardAdapter.RecipeViewHolder> {

    // Svojstva

    private final List<Recipe> recipes = new ArrayList<>();
    private final Consumer<Recipe> onClick;


    // Constructor

    public RecipeCardAdapter(Consumer<Recipe> onClick) {
        this.onClick = onClick;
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

        String imageUrl = null;

        if (recipe.getMainPhoto() != null) {
            imageUrl = recipe.getMainPhoto().getUri();
        }

        Glide.with(holder.itemView)
                .load(imageUrl)
                .centerCrop()
                .into(holder.ivImage);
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
