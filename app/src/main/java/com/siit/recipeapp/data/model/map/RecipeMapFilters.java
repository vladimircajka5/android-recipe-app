package com.siit.recipeapp.data.model.map;

public final class RecipeMapFilters {

    public int source = RecipeMapEntry.ORIGIN;

    public String country = "";
    public String region = "";
    public String dish = "";
    public String meal = "";

    public int maxMinutes;
    public double minRating;

    public RecipeMapFilters() {
    }

    public int count() {
        return (country.isEmpty() ? 0 : 1)
                + (region.isEmpty() ? 0 : 1)
                + (dish.isEmpty() ? 0 : 1)
                + (meal.isEmpty() ? 0 : 1)
                + (maxMinutes == 0 ? 0 : 1)
                + (minRating == 0 ? 0 : 1);
    }

    public void clearLocation() {
        country = "";
        region = "";
    }

    public void clear() {
        clearLocation();

        dish = "";
        meal = "";
        maxMinutes = 0;
        minRating = 0.0;
    }

    public boolean hasCountry() {
        return !country.isEmpty();
    }

    public boolean hasRegion() {
        return !region.isEmpty();
    }
}