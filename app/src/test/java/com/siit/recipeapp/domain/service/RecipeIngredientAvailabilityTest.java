package com.siit.recipeapp.domain.service;

import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RecipeIngredientAvailabilityTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 10);
    private static final Ingredient FLOUR = new Ingredient(
            "flour", "Flour", "grains", "g", IngredientKind.GENERIC);
    private static final MeasurementUnit GRAMS = new MeasurementUnit("g", "Gram", "g");
    private static final MeasurementUnit KILOGRAMS = new MeasurementUnit("kg", "Kilogram", "kg");

    @Test
    public void returnsOnlyTheShortfallAndDoesNotCountTheSameStockTwice() {
        PantryItem flour = new PantryItem("fresh", "owner", "flour", null, 0.2, "kg", TODAY);
        RecipeIngredientAvailability availability = RecipeIngredientAvailability.pantry(
                List.of(flour), Map.of(), TODAY);

        List<RecipeIngredient> missing = availability.quantitiesToBuy(List.of(
                new RecipeIngredient(125.0, FLOUR, GRAMS),
                new RecipeIngredient(375.0, FLOUR, GRAMS)));

        assertEquals(1, missing.size());
        assertEquals("g", missing.get(0).getUnit().getId());
        assertEquals(300.0, missing.get(0).getQuantity(), 0.0);
    }

    @Test
    public void countsPackageSizeAndExcludesExpiredStock() {
        Product packageOfFlour = new Product(
                "package", "111", null, 250.0, "g", null, "flour");
        PantryItem packaged = new PantryItem(
                "packaged", "owner", "flour", "package", null, 2.0, "piece", TODAY);
        PantryItem expired = new PantryItem(
                "expired", "owner", "flour", null, 1.0, "kg", TODAY.minusDays(1));
        RecipeIngredientAvailability availability = RecipeIngredientAvailability.pantry(
                List.of(packaged, expired), Map.of("package", packageOfFlour), TODAY);

        List<RecipeIngredient> missing = availability.quantitiesToBuy(
                List.of(new RecipeIngredient(0.75, FLOUR, KILOGRAMS)));

        assertEquals(1, missing.size());
        assertEquals("kg", missing.get(0).getUnit().getId());
        assertEquals(0.25, missing.get(0).getQuantity(), 0.0);
    }

    @Test
    public void honorsAnExplicitPantrySelection() {
        PantryItem selected = new PantryItem("selected", "owner", "flour", null, 200.0, "g", TODAY);
        PantryItem unselected = new PantryItem("unselected", "owner", "flour", null, 500.0, "g", TODAY);
        RecipeIngredientAvailability availability = RecipeIngredientAvailability.pantry(
                List.of(selected, unselected), Map.of(), Set.of("selected"), TODAY);

        List<RecipeIngredient> missing = availability.quantitiesToBuy(
                List.of(new RecipeIngredient(500.0, FLOUR, GRAMS)));

        assertEquals(1, missing.size());
        assertEquals(300.0, missing.get(0).getQuantity(), 0.0);
    }

    @Test
    public void leavesAnAbsentUnmeasuredIngredientForTheUserToComplete() {
        RecipeIngredient toTaste = new RecipeIngredient(null, FLOUR, null);
        RecipeIngredientAvailability emptyPantry = RecipeIngredientAvailability.pantry(
                List.of(), Map.of(), TODAY);

        List<RecipeIngredient> missing = emptyPantry.quantitiesToBuy(List.of(toTaste));

        assertEquals(1, missing.size());
        assertNull(missing.get(0).getQuantity());
        assertNull(missing.get(0).getUnit());

        PantryItem present = new PantryItem("present", "owner", "flour", null, null, null, null);
        RecipeIngredientAvailability stockedPantry = RecipeIngredientAvailability.pantry(
                List.of(present), Map.of(), TODAY);
        assertTrue(stockedPantry.quantitiesToBuy(List.of(toTaste)).isEmpty());
    }
}
