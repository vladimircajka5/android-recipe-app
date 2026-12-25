package com.siit.recipeapp.data.model.map;

public final class RecipeMapPlace {

    public final String country;
    public final String region;

    public RecipeMapPlace(String country, String region) {
        this.country = country == null ? "" : country.trim();
        this.region = region == null ? "" : region.trim();
    }

    public String label() {
        if (region.isEmpty()) {
            return country;
        }

        if (country.isEmpty()) {
            return region;
        }

        return region + " · " + country;
    }

    public boolean hasCountry() {
        return !country.isEmpty();
    }

    public boolean hasRegion() {
        return !region.isEmpty();
    }
}