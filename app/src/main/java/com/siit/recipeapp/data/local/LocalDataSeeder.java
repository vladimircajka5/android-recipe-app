package com.siit.recipeapp.data.local;

import com.siit.recipeapp.data.local.entity.IngredientEntity;
import com.siit.recipeapp.data.local.mapper.EntityMapper;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;

import java.util.List;

public final class LocalDataSeeder {
    private static final List<Ingredient> DEFAULT_INGREDIENTS = List.of(
            ingredient("apple", "Apple", "fruit", "piece", List.of()),
            ingredient("cheese", "Cheese", "dairy", "g", List.of("milk")),
            ingredient("egg", "Egg", "protein", "piece", List.of("eggs")),
            ingredient("flour", "Flour", "grains", "g", null),
            ingredient("milk", "Milk", "dairy", "ml", List.of("milk")),
            ingredient("onion", "Onion", "vegetables", "piece", List.of()),
            ingredient("pasta", "Pasta", "grains", "g", null),
            ingredient("pepper", "Pepper", "spices", "g", List.of()),
            ingredient("potato", "Potato", "vegetables", "kg", List.of()),
            ingredient("rice", "Rice", "grains", "g", List.of()),
            ingredient("salt", "Salt", "spices", "g", List.of()),
            ingredient("tomato", "Tomato", "vegetables", "piece", List.of()));

    private LocalDataSeeder() {}

    public static void seedIngredients(RecipeDatabase database) {
        database.runInTransaction(() -> {
            for (Ingredient ingredient : DEFAULT_INGREDIENTS) {
                IngredientEntity existing = database.catalogDao().findIngredient(ingredient.getId());

                if (existing == null) {
                    database.catalogDao().upsertIngredient(EntityMapper.ingredient(ingredient));
                } else if (existing.allergenIds == null && ingredient.getAllergenIds() != null) {
                    existing.allergenIds = ingredient.getAllergenIds();
                    database.catalogDao().upsertIngredient(existing);
                }
            }
        });
    }

    private static Ingredient ingredient(String id, String name, String category,
                                         String unit, List<String> allergenIds) {
        return new Ingredient(id, name, category, unit,
                IngredientKind.GENERIC, allergenIds);
    }
}
