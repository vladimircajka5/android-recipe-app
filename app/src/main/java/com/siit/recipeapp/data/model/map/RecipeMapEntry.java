package com.siit.recipeapp.data.model.map;

import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.recipe.Recipe;

public final class RecipeMapEntry {

 public static final int ORIGIN = 0;
 public static final int AUTHOR = 1;

    private final Recipe recipe;
    private final Location resolvedLocation;
    private final int resolvedSource;

 public RecipeMapEntry(Recipe recipe) {
        this(recipe, null, -1);
    }

    private RecipeMapEntry(Recipe recipe, Location resolvedLocation, int resolvedSource) {
        this.recipe = recipe;
        this.resolvedLocation = resolvedLocation;
        this.resolvedSource = resolvedSource;
    }

 public RecipeMapEntry withCoordinates(int source, double latitude, double longitude) {
        Location location = new Location(
                getCountry(source),
                getRegion(source),
                source == AUTHOR && !getRegion(source).isEmpty() ? "" : getCity(source),
                latitude,
                longitude
        );

        return new RecipeMapEntry(recipe, location, source);
    }

 public Recipe getRecipe() {
        return recipe;
    }

 public String getId() {
        return recipe.getId();
    }

 public String getTitle() {
        return recipe.getTitle();
    }

 public String getAuthor() {
        return normalize(recipe.getAuthorUsername());
    }

 public String getDishType() {
        return recipe.getDishType() == null
                ? ""
                : normalize(recipe.getDishType().getName());
    }

 public String getMealType() {
        return recipe.getMealType() == null
                ? ""
                : normalize(recipe.getMealType().getName());
    }

 public int getPreparationMinutes() {
        return recipe.getPreparationMinutes();
    }

 public String getPhotoUrl() {
        if (recipe.getMainPhoto() == null) {
            return null;
        }

        String url = recipe.getMainPhoto().getUri();

        return url != null && url.startsWith("https://")
                ? url
                : null;
    }

 public Location getOrigin() {
        return recipe.getOrigin();
    }

 public Location getAuthorLocation() {
        return recipe.getAuthorLocation();
    }

 public Location getLocation(int source) {
        if (resolvedLocation != null
                && resolvedSource == source) {
            return resolvedLocation;
        }

        return source == AUTHOR ? getAuthorLocation() : getOrigin();
    }

 public String getCountry(int source) {
        Location location = getLocation(source);

        return location == null
                ? ""
                : normalize(location.getCountry());
    }

 public String getRegion(int source) {
        Location location = getLocation(source);

        return location == null
                ? ""
                : normalize(location.getRegion());
    }

 public String getCity(int source) {
        Location location = getLocation(source);

        return location == null
                ? ""
                : normalize(location.getCity());
    }

 public boolean hasLocation(int source) {
        return !getCountry(source).isEmpty()
                || !getRegion(source).isEmpty()
                || !getCity(source).isEmpty()
                || hasCoordinates(source);
    }

 public boolean hasCoordinates(int source) {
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