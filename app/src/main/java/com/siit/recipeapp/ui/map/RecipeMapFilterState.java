package com.siit.recipeapp.ui.map;

import android.os.Bundle;

import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.model.map.RecipeMapFilters;

final class RecipeMapFilterState {

    private static final String SOURCE = "source";
    private static final String COUNTRY = "country";
    private static final String REGION = "region";
    private static final String DISH = "dish_name";
    private static final String MEAL = "meal_name";
    private static final String MAX_MINUTES = "max_minutes";
    private static final String MIN_RATING = "min_rating";

    private RecipeMapFilterState() {
    }

    static Bundle save(RecipeMapFilters filters) {
        Bundle values = new Bundle();

        values.putInt(SOURCE, filters.source);
        values.putString(COUNTRY, filters.country);
        values.putString(REGION, filters.region);
        values.putString(DISH, filters.dish);
        values.putString(MEAL, filters.meal);
        values.putInt(MAX_MINUTES, filters.maxMinutes);
        values.putDouble(MIN_RATING, filters.minRating);

        return values;
    }

    static RecipeMapFilters restore(Bundle values) {
        RecipeMapFilters filters = new RecipeMapFilters();

        if (values == null) {
            return filters;
        }

        filters.source = values.getInt(SOURCE)
                == RecipeMapEntry.AUTHOR
                ? RecipeMapEntry.AUTHOR
                : RecipeMapEntry.ORIGIN;

        filters.country = values.getString(COUNTRY, "");
        filters.region = values.getString(REGION, "");
        filters.dish = values.getString(DISH, "");
        filters.meal = values.getString(MEAL, "");

        filters.maxMinutes = values.getInt(MAX_MINUTES);
        filters.minRating = values.getDouble(MIN_RATING);

        return filters;
    }
}