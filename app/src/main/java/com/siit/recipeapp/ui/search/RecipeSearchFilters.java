package com.siit.recipeapp.ui.search;

import android.os.Bundle;

import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

final class RecipeSearchFilters {
    static final String DISH = "dish";
    static final String DIET = "diet";
    static final String MEAL = "meal";
    static final String METHOD = "method";
    static final String MIN_TIME = "min_time";
    static final String MAX_TIME = "max_time";
    static final String MIN_UNIT = "min_unit";
    static final String MAX_UNIT = "max_unit";
    static final String ALLERGENS = "allergens";

    private final String dish;
    private final String diet;
    private final String meal;
    private final String method;
    private final int minMinutes;
    private final int maxMinutes;
    private final Set<String> excludedAllergens;

    RecipeSearchFilters(Bundle values) {
        dish = values.getString(DISH);
        diet = values.getString(DIET);
        meal = values.getString(MEAL);
        method = values.getString(METHOD);
        minMinutes = minutes(values, MIN_TIME, MIN_UNIT, 0);
        maxMinutes = minutes(values, MAX_TIME, MAX_UNIT, Integer.MAX_VALUE);
        ArrayList<String> excluded = values.getStringArrayList(ALLERGENS);
        excludedAllergens = excluded == null ? Set.of() : Set.copyOf(excluded);
    }

    boolean isActive() {
        return dish != null || diet != null || meal != null || method != null
                || minMinutes > 0 || maxMinutes < Integer.MAX_VALUE || !excludedAllergens.isEmpty();
    }

    boolean matches(Recipe recipe) {
        int duration = recipe.getPreparationMinutes();
        return (dish == null || (recipe.getDishType() != null && dish.equals(recipe.getDishType().getId())))
                && (diet == null || (recipe.getDietType() != null && diet.equals(recipe.getDietType().getId())))
                && (meal == null || (recipe.getMealType() != null && meal.equals(recipe.getMealType().getId())))
                && duration >= minMinutes && duration <= maxMinutes
                && matchesMethod(recipe) && matchesAllergens(recipe);
    }

    private boolean matchesMethod(Recipe recipe) {
        if (method == null) {
            return true;
        }
        for (RecipeStep step : recipe.getSteps()) {
            if (step.getPreparationType() != null && method.equals(step.getPreparationType().name())) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesAllergens(Recipe recipe) {
        if (excludedAllergens.isEmpty()) {
            return true;
        }
        List<RecipeIngredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) {
            return false;
        }
        for (RecipeIngredient ingredient : ingredients) {
            List<String> ids = ingredient.getIngredient().getAllergenIds();
            if (ids == null || !Collections.disjoint(excludedAllergens, ids)) {
                return false;
            }
        }
        return true;
    }

    private static int minutes(Bundle values, String time, String unit, int fallback) {
        String text = values.getString(time);
        return text == null || text.isEmpty() ? fallback : toMinutes(Integer.parseInt(text), values.getInt(unit));
    }

    static int toMinutes(int value, int unit) {
        return unit == 1 ? value * 60 : value;
    }
}
