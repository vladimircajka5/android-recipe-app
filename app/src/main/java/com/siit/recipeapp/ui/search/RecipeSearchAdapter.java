package com.siit.recipeapp.ui.search;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.Recipe;

import java.util.function.Consumer;

final class RecipeSearchAdapter extends ListAdapter<Recipe, RecipeSearchAdapter.RecipeHolder> {
    private final Consumer<Recipe> openRecipe;

    RecipeSearchAdapter(Consumer<Recipe> openRecipe) {
        super(new DiffUtil.ItemCallback<Recipe>() {
            @Override
            public boolean areItemsTheSame(@NonNull Recipe oldRecipe, @NonNull Recipe newRecipe) {
                return oldRecipe.getId().equals(newRecipe.getId());
            }

            @Override
            public boolean areContentsTheSame(@NonNull Recipe oldRecipe, @NonNull Recipe newRecipe) {
                return oldRecipe == newRecipe;
            }
        });
        this.openRecipe = openRecipe;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public RecipeHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_recipe_search_result, parent, false);
        return new RecipeHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull RecipeHolder holder, int position) {
        Recipe recipe = getItem(position);
        holder.title.setText(recipe.getTitle());

        String author = recipe.getAuthorUsername();
        int minutes = recipe.getPreparationMinutes();
        if (author == null || author.isBlank()) {
            holder.meta.setText(holder.itemView.getContext().getString(R.string.search_detail_duration, minutes));
        } else {
            holder.meta.setText(holder.itemView.getContext().getString(R.string.search_result_author_duration,
                    author, minutes));
        }

        String summary = recipe.getDescription();
        holder.summary.setText(summary);
        holder.summary.setVisibility(summary == null || summary.isBlank() ? View.GONE : View.VISIBLE);
        holder.itemView.setOnClickListener(view -> openRecipe.accept(recipe));
    }

    static final class RecipeHolder extends RecyclerView.ViewHolder {
        private final TextView title;
        private final TextView meta;
        private final TextView summary;

        RecipeHolder(View row) {
            super(row);
            title = row.findViewById(R.id.search_result_title);
            meta = row.findViewById(R.id.search_result_meta);
            summary = row.findViewById(R.id.search_result_summary);
        }
    }
}
