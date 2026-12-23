package com.siit.recipeapp.domain.service;

import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PantryRecipeMatcher {

    private final Set<String> availableIngredientIds = new HashSet<>();

    public PantryRecipeMatcher(List<PantryItem> pantryItems, LocalDate today) {

        for (PantryItem item : pantryItems) {

            if (item == null) {
                continue;
            }

            String ingredientId = item.getIngredientId();

            if (ingredientId == null || ingredientId.trim().isEmpty()) {
                continue;
            }
            LocalDate expirationDate = item.getExpirationDate();

            if (expirationDate != null && expirationDate.isBefore(today)) {
                continue;
            }

            availableIngredientIds.add(ingredientId);
        }
    }

    public boolean canMake(Recipe recipe) {
        if (recipe == null
                || recipe.getIngredients() == null
                || recipe.getIngredients().isEmpty()) {

            return false;
        }

        for (RecipeIngredient ingredient : recipe.getIngredients()) {

            if (ingredient == null || ingredient.getIngredient() == null) {
                return false;
            }
            String ingredientId = ingredient.getIngredient().getId();

            if (!availableIngredientIds.contains(ingredientId)) {
                return false;
            }
        }
        return true;
    }
}