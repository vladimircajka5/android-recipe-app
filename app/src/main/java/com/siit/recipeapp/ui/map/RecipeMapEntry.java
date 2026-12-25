package com.siit.recipeapp.ui.map;

import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.recipe.Recipe;

final class RecipeMapEntry {

    static final int ORIGIN = 0;
    static final int AUTHOR = 1;

    private final Recipe recipe;
    private final Location resolvedLocation;
    private final int resolvedSource;

    RecipeMapEntry(Recipe recipe) {
        this(recipe, null, -1);
    }

    private RecipeMapEntry(Recipe recipe, Location resolvedLocation, int resolvedSource) {
        this.recipe = recipe;
        this.resolvedLocation = resolvedLocation;
        this.resolvedSource = resolvedSource;
    }

    RecipeMapEntry withCoordinates(int source, double latitude, double longitude) {
        Location location = new Location(
                getCountry(source),
                getRegion(source),
                source == AUTHOR && !getRegion(source).isEmpty() ? "" : getCity(source),
                latitude,
                longitude
        );

        return new RecipeMapEntry(recipe, location, source);
    }

    Recipe getRecipe() {
        return recipe;
    }

    String getId() {
        return recipe.getId();
    }

    String getTitle() {
        return recipe.getTitle();
    }

    String getAuthor() {
        return normalize(recipe.getAuthorUsername());
    }

    String getDishType() {
        return recipe.getDishType() == null
                ? ""
                : normalize(recipe.getDishType().getName());
    }

    String getMealType() {
        return recipe.getMealType() == null
                ? ""
                : normalize(recipe.getMealType().getName());
    }

    int getPreparationMinutes() {
        return recipe.getPreparationMinutes();
    }

    String getPhotoUrl() {
        if (recipe.getMainPhoto() == null) {
            return null;
        }

        String url = recipe.getMainPhoto().getUri();

        return url != null && url.startsWith("https://")
                ? url
                : null;
    }

    Location getOrigin() {
        return recipe.getOrigin();
    }

    Location getAuthorLocation() {
        return recipe.getAuthorLocation();
    }

    Location getLocation(int source) {
        if (resolvedLocation != null
                && resolvedSource == source) {
            return resolvedLocation;
        }

        return source == AUTHOR ? getAuthorLocation() : getOrigin();
    }

    String getCountry(int source) {
        Location location = getLocation(source);

        return location == null
                ? ""
                : normalize(location.getCountry());
    }

    String getRegion(int source) {
        Location location = getLocation(source);

        return location == null
                ? ""
                : normalize(location.getRegion());
    }

    String getCity(int source) {
        Location location = getLocation(source);

        return location == null
                ? ""
                : normalize(location.getCity());
    }

    boolean hasLocation(int source) {
        return !getCountry(source).isEmpty()
                || !getRegion(source).isEmpty()
                || !getCity(source).isEmpty()
                || hasCoordinates(source);
    }

    boolean hasCoordinates(int source) {
        Location location = getLocation(source);

        if (location == null
                || location.getLatitude() == null
                || location.getLongitude() == null) {
            return false;
        }

        double latitude = location.getLatitude();
        double longitude = location.getLongitude();

        return Double.isFinite(latitude)
                && Double.isFinite(longitude)
                && Math.abs(latitude) <= 85.05112878
                && Math.abs(longitude) <= 180.0;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}