package com.siit.recipeapp.ui.search;

import androidx.annotation.Nullable;

import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability.MissingIngredient;

import java.util.List;

final class RecipeSearchResult {
    final Recipe recipe;
    @Nullable final List<MissingIngredient> missing;

    RecipeSearchResult(Recipe recipe, @Nullable List<MissingIngredient> missing) {
        this.recipe = recipe;
        this.missing = missing;
    }

    int missingCount() {
        return missing == null ? 0 : missing.size();
    }
}
