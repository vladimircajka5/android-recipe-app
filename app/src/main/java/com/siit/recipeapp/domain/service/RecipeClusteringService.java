package com.siit.recipeapp.domain.service;

import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.map.RecipeMapCluster;
import com.siit.recipeapp.data.model.map.RecipeMapCluster.Level;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.model.map.RecipeMapFilters;
import com.siit.recipeapp.data.model.map.RecipeMapPlace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class RecipeClusteringService {

    public Level resolveLevel(RecipeMapFilters filters) {
        if (filters.hasRegion()) {
            return Level.RECIPE;
        }

        if (filters.hasCountry()) {
            return Level.REGION;
        }

        return Level.COUNTRY;
    }

    public List<RecipeMapCluster> buildClusters(
            List<RecipeMapEntry> entries,
            int source,
            Level level) {

        List<RecipeMapCluster> result = new ArrayList<>();

        Comparator<RecipeMapPlace> comparator =
                Comparator.comparing(
                        (RecipeMapPlace place) -> place.country,
                        String.CASE_INSENSITIVE_ORDER
                ).thenComparing(
                        place -> place.region,
                        String.CASE_INSENSITIVE_ORDER
                );

        Map<RecipeMapPlace, List<RecipeMapEntry>> grouped =
                new TreeMap<>(comparator);

        for (RecipeMapEntry entry : entries) {

            if (!entry.hasLocation(source)) {
                continue;
            }

            String country = entry.getCountry(source);
            String region = entry.getRegion(source);

            boolean missingGroup =
                    (level == Level.COUNTRY && country.isEmpty())
                            || (level == Level.REGION && region.isEmpty());

            if (level == Level.RECIPE || missingGroup) {
                result.add(createRecipeCluster(entry, source));
                continue;
            }

            RecipeMapPlace place = level == Level.COUNTRY
                    ? new RecipeMapPlace(country, "")
                    : new RecipeMapPlace(country, region);

            grouped.computeIfAbsent(
                    place,
                    key -> new ArrayList<>()
            ).add(entry);
        }

        for (Map.Entry<RecipeMapPlace, List<RecipeMapEntry>> group
                : grouped.entrySet()) {

            RecipeMapPlace place = group.getKey();
            List<RecipeMapEntry> recipes = group.getValue();

            Location center = calculateCenter(
                    recipes,
                    source,
                    place
            );

            result.add(new RecipeMapCluster(
                    level,
                    place,
                    recipes,
                    center
            ));
        }

        return result;
    }

    private RecipeMapCluster createRecipeCluster(
            RecipeMapEntry entry,
            int source) {

        return new RecipeMapCluster(
                Level.RECIPE,
                null,
                List.of(entry),
                entry.getLocation(source)
        );
    }

    private Location calculateCenter(
            List<RecipeMapEntry> entries,
            int source,
            RecipeMapPlace place) {

        double latitudeSum = 0.0;
        double longitudeSin = 0.0;
        double longitudeCos = 0.0;

        int count = 0;

        for (RecipeMapEntry entry : entries) {

            if (!entry.hasCoordinates(source)) {
                continue;
            }

            Location location = entry.getLocation(source);

            double longitude = Math.toRadians(
                    location.getLongitude()
            );

            latitudeSum += location.getLatitude();
            longitudeSin += Math.sin(longitude);
            longitudeCos += Math.cos(longitude);

            count++;
        }

        if (count == 0) {
            return new Location(
                    place.country,
                    place.region,
                    "",
                    null,
                    null
            );
        }

        double latitude = latitudeSum / count;

        double longitude = Math.toDegrees(
                Math.atan2(longitudeSin, longitudeCos)
        );

        return new Location(
                place.country,
                place.region,
                "",
                latitude,
                longitude
        );
    }
}