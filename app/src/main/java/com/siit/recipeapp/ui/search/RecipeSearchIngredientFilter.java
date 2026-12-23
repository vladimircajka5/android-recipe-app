package com.siit.recipeapp.ui.search;

import android.os.Bundle;

import java.util.ArrayList;
import java.util.Set;

final class RecipeSearchIngredientFilter {
    static final String RESULT = "recipe_search_ingredient_filter";
    private static final String ENABLED = "enabled";
    private static final String OWNER = "owner";
    private static final String IDS = "ids";
    private static final String MAX_MISSING = "max_missing";

    final boolean enabled;
    final String ownerId;
    final Set<String> selectedIds;
    final int maxMissing;

    RecipeSearchIngredientFilter(Bundle values) {
        enabled = values.getBoolean(ENABLED);
        ownerId = values.getString(OWNER);
        ArrayList<String> ids = values.getStringArrayList(IDS);
        selectedIds = ids == null ? Set.of() : Set.copyOf(ids);
        maxMissing = values.getInt(MAX_MISSING);
    }

    boolean usesPantry() {
        return enabled && ownerId != null;
    }

    static Bundle values(String ownerId, Set<String> ids, int maxMissing) {
        Bundle values = new Bundle();
        values.putBoolean(ENABLED, true);
        values.putString(OWNER, ownerId);
        values.putStringArrayList(IDS, new ArrayList<>(ids));
        values.putInt(MAX_MISSING, maxMissing);
        return values;
    }
}
