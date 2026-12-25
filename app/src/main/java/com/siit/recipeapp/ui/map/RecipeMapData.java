package com.siit.recipeapp.ui.map;

import android.os.Bundle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

final class RecipeMapData {

    private List<RecipeMapEntry> entries = List.of();

    void setEntries(List<RecipeMapEntry> entries) {
        this.entries = List.copyOf(entries);
    }

    static final class Place {

        final String country;
        final String region;

        Place(String country, String region) {
            this.country = country;
            this.region = region;
        }

        String label() {
            if (region.isEmpty()) {
                return country;
            }

            if (country.isEmpty()) {
                return region;
            }

            return region + " · " + country;
        }
    }

    static final class Filters {

        int source = RecipeMapEntry.ORIGIN;

        String country = "";
        String region = "";
        String dish = "";
        String meal = "";

        int maxMinutes;
        double minRating;

        Filters() {
        }

        Filters(Bundle values) {
            if (values == null) {
                return;
            }

            source = values.getInt("source")
                    == RecipeMapEntry.AUTHOR
                    ? RecipeMapEntry.AUTHOR
                    : RecipeMapEntry.ORIGIN;

            country = values.getString("country", "");
            region = values.getString("region", "");
            dish = values.getString("dish_name", "");
            meal = values.getString("meal_name", "");

            maxMinutes = values.getInt("max_minutes");
            minRating = values.getDouble("min_rating");
        }

        Bundle save() {
            Bundle values = new Bundle();

            values.putInt("source", source);
            values.putString("country", country);
            values.putString("region", region);
            values.putString("dish_name", dish);
            values.putString("meal_name", meal);
            values.putInt("max_minutes", maxMinutes);
            values.putDouble("min_rating", minRating);

            return values;
        }

        int count() {
            return (country.isEmpty() ? 0 : 1)
                    + (region.isEmpty() ? 0 : 1)
                    + (dish.isEmpty() ? 0 : 1)
                    + (meal.isEmpty() ? 0 : 1)
                    + (maxMinutes == 0 ? 0 : 1)
                    + (minRating == 0 ? 0 : 1);
        }
    }

    List<RecipeMapEntry> select(Filters filters) {
        List<RecipeMapEntry> result = new ArrayList<>();

        for (RecipeMapEntry entry : entries) {

            if (!entry.hasLocation(filters.source)) {
                continue;
            }

            if (!filters.country.isEmpty()
                    && !filters.country.equalsIgnoreCase(
                    entry.getCountry(filters.source))) {
                continue;
            }

            if (!filters.region.isEmpty()
                    && !filters.region.equalsIgnoreCase(
                    entry.getRegion(filters.source))) {
                continue;
            }

            if (!filters.dish.isEmpty()
                    && !filters.dish.equalsIgnoreCase(
                    entry.getDishType())) {
                continue;
            }

            if (!filters.meal.isEmpty()
                    && !filters.meal.equalsIgnoreCase(
                    entry.getMealType())) {
                continue;
            }

            if (filters.maxMinutes > 0
                    && entry.getPreparationMinutes()
                    > filters.maxMinutes) {
                continue;
            }

            result.add(entry);
        }

        return result;
    }

    Map<String, Integer> groups(
            List<RecipeMapEntry> entries,
            Filters filters) {

        Map<String, Integer> groups =
                new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        for (RecipeMapEntry entry : entries) {

            String label = filters.country.isEmpty()
                    ? entry.getCountry(filters.source)
                    : entry.getRegion(filters.source);

            if (label.isEmpty()) {
                continue;
            }

            groups.put(
                    label,
                    groups.getOrDefault(label, 0) + 1
            );
        }

        return groups;
    }

    List<Place> places(int source) {
        Map<String, Place> unique =
                new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        for (RecipeMapEntry entry : entries) {

            if (!entry.hasLocation(source)) {
                continue;
            }

            String country = entry.getCountry(source);
            String region = entry.getRegion(source);

            if (!country.isEmpty()) {
                unique.put(
                        "country/" + country,
                        new Place(country, "")
                );
            }

            if (!region.isEmpty()) {
                unique.put(
                        "region/" + country + "/" + region,
                        new Place(country, region)
                );
            }
        }

        List<Place> result = new ArrayList<>(
                unique.values()
        );

        result.sort(Comparator.comparing(
                Place::label,
                String.CASE_INSENSITIVE_ORDER
        ));

        return result;
    }

    List<String> countries(int source) {
        Set<String> countries =
                new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

        for (RecipeMapEntry entry : entries) {
            String country = entry.getCountry(source);

            if (!country.isEmpty()) {
                countries.add(country);
            }
        }

        return new ArrayList<>(countries);
    }

    List<Place> regions(int source, String country) {
        List<Place> regions = new ArrayList<>();

        for (Place place : places(source)) {

            if (!place.region.isEmpty()
                    && (country.isEmpty()
                    || country.equalsIgnoreCase(place.country))) {

                regions.add(place);
            }
        }

        return regions;
    }

    List<String> types(boolean dish) {
        Set<String> types =
                new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

        for (RecipeMapEntry entry : entries) {

            String type = dish
                    ? entry.getDishType()
                    : entry.getMealType();

            if (!type.isEmpty()) {
                types.add(type);
            }
        }

        List<String> result = new ArrayList<>();

        result.add("");
        result.addAll(types);

        return result;
    }

    Place findPlace(int source, String query) {
        String text = query.trim();

        Place regionMatch = null;

        for (Place place : places(source)) {

            if (place.label().equalsIgnoreCase(text)) {
                return place;
            }

            if (!place.region.isEmpty()
                    && place.region.equalsIgnoreCase(text)) {

                if (regionMatch != null) {
                    return null;
                }

                regionMatch = place;
            }
        }

        return regionMatch;
    }
}