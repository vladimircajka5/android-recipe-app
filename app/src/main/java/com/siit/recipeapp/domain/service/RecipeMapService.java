package com.siit.recipeapp.domain.service;

import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.model.map.RecipeMapFilters;
import com.siit.recipeapp.data.model.map.RecipeMapPlace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

public final class RecipeMapService {

    private List<RecipeMapEntry> entries = List.of();

    public void setEntries(List<RecipeMapEntry> entries) {
        this.entries = List.copyOf(entries);
    }

    public List<RecipeMapEntry> select(RecipeMapFilters filters) {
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

    public Map<String, Integer> groups(
            List<RecipeMapEntry> entries,
            RecipeMapFilters filters) {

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

    public List<RecipeMapPlace> places(int source) {
        Map<String, RecipeMapPlace> unique =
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
                        new RecipeMapPlace(country, "")
                );
            }

            if (!region.isEmpty()) {
                unique.put(
                        "region/" + country + "/" + region,
                        new RecipeMapPlace(country, region)
                );
            }
        }

        List<RecipeMapPlace> result = new ArrayList<>(
                unique.values()
        );

        result.sort(Comparator.comparing(
                RecipeMapPlace::label,
                String.CASE_INSENSITIVE_ORDER
        ));

        return result;
    }

    public List<String> countries(int source) {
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

    public List<RecipeMapPlace> regions(int source, String country) {
        List<RecipeMapPlace> regions = new ArrayList<>();

        for (RecipeMapPlace place : places(source)) {

            if (!place.region.isEmpty()
                    && (country.isEmpty()
                    || country.equalsIgnoreCase(place.country))) {

                regions.add(place);
            }
        }

        return regions;
    }

    public List<String> types(boolean dish) {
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

    public RecipeMapPlace findPlace(int source, String query) {
        String text = query.trim();

        RecipeMapPlace regionMatch = null;

        for (RecipeMapPlace place : places(source)) {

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