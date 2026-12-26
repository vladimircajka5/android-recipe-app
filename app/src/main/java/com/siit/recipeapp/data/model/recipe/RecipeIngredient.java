package com.siit.recipeapp.data.model.recipe;

import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;

// S1 Povezuje sastojak recepta sa kolicinom i mernom jedinicom
public class RecipeIngredient {

    // Svojstva

    private Double quantity;

    // Veze

    private Ingredient ingredient;
    private MeasurementUnit unit;


    // Constructor

    public RecipeIngredient(Double quantity, Ingredient ingredient,
                            MeasurementUnit unit) {
        this.quantity = quantity;
        this.ingredient = ingredient;
        this.unit = unit;
    }


    // ===== Getters =====

    public Double getQuantity() {
        return quantity;
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public MeasurementUnit getUnit() {
        return unit;
    }


    // ===== Setters =====

    public void setQuantity(Double quantity) {
        this.quantity = quantity;
    }

    public void setIngredient(Ingredient ingredient) {
        this.ingredient = ingredient;
    }

    public void setUnit(MeasurementUnit unit) {
        this.unit = unit;
    }
}
