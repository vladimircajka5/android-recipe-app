package com.siit.recipeapp.ui.preview;

import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;

import java.util.List;

// Shared ingredient and measurement unit catalog
public final class IngredientPreviewCatalog {

    public static final List<MeasurementUnit> UNITS = List.of(
            new MeasurementUnit("g", "Gram", "g"),
            new MeasurementUnit("kg", "Kilogram", "kg"),
            new MeasurementUnit("l", "Litre", "l"),
            new MeasurementUnit("ml", "Millilitre", "ml"),
            new MeasurementUnit("piece", "Piece", "pcs"));

    public static final List<Ingredient> INGREDIENTS = List.of(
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


    private IngredientPreviewCatalog() { }

    private static Ingredient ingredient(String id, String name, String category,
                                         String unit, List<String> allergenIds) {
        return new Ingredient(id, name, category, unit,
                IngredientKind.GENERIC, allergenIds);
    }
}