package com.siit.recipeapp.data.model.map;

import com.siit.recipeapp.data.model.location.Location;

import java.util.List;

public final class RecipeMapCluster {

    public enum Level {COUNTRY, REGION, RECIPE}
    private final Level level;
    private final RecipeMapPlace place;
    private final List<RecipeMapEntry> entries;
    private final Location position;

    public RecipeMapCluster(
            Level level,
            RecipeMapPlace place,
            List<RecipeMapEntry> entries,
            Location position) {

        if (level == null || entries == null || entries.isEmpty()) {
            throw new IllegalArgumentException("Invalid map cluster.");
        }

        if (level != Level.RECIPE && place == null) {
            throw new IllegalArgumentException(
                    "A geographical cluster requires a location."
            );
        }

        if (level == Level.RECIPE && entries.size() != 1) {
            throw new IllegalArgumentException(
                    "A recipe cluster must contain one recipe."
            );
        }

        this.level = level;
        this.place = place;
        this.entries = List.copyOf(entries);
        this.position = position;
    }

    public Level getLevel() {
        return level;
    }

    public RecipeMapPlace getPlace() {
        return place;
    }

    public List<RecipeMapEntry> getEntries() {
        return entries;
    }

    public Location getPosition() {
        return position;
    }

    public int getCount() {
        return entries.size();
    }

    public boolean isRecipe() {
        return level == Level.RECIPE;
    }

    public String getLabel() {
        if (level == Level.COUNTRY) {
            return place.country;
        }

        if (level == Level.REGION) {
            return place.region;
        }

        return entries.get(0).getTitle();
    }
}