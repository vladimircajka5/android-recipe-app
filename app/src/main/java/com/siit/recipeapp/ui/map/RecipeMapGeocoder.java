package com.siit.recipeapp.ui.map;

import android.content.Context;
import android.os.SystemClock;

import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.domain.service.LocationGeocodingService;
import com.siit.recipeapp.domain.service.LocationGeocodingService.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;

final class RecipeMapGeocoder {

    private static final long RETRY_DELAY_MS = 60000L;
    private final LocationGeocodingService service;
    private final Executor mainExecutor;
    private final Map<String, Location> cache = new HashMap<>();
    private final Map<String, Long> failedQueries = new HashMap<>();
    private final Map<String, Location> pending = new LinkedHashMap<>();
    private CompletableFuture<Location> activeRequest;
    private Runnable onComplete;
    private Level currentLevel = Level.PLACE;
    RecipeMapGeocoder(Context context) {
        service = new LocationGeocodingService(context);
        mainExecutor = context.getMainExecutor();
    }
    void resolve(
            List<RecipeMapEntry> entries,
            int source,
            BiConsumer<List<RecipeMapEntry>, Boolean> callback) {

        pending.clear();
        onComplete = null;

        List<RecipeMapEntry> snapshot = List.copyOf(entries);

        currentLevel = source == RecipeMapEntry.AUTHOR ? Level.REGION : Level.PLACE;

        if (!service.isAvailable() || snapshot.isEmpty()) {
            callback.accept(snapshot, false);
            return;
        }

        for (RecipeMapEntry entry : snapshot) {

            if (entry.hasCoordinates(source)) {
                continue;
            }

            Location location = entry.getLocation(source);

            String query = LocationGeocodingService.buildQuery(location, currentLevel);

            if (query.isEmpty()
                    || cache.containsKey(query)
                    || recentlyFailed(query)) {
                continue;
            }

            pending.put(query, location);
        }

        if (pending.isEmpty()) {
            callback.accept(
                    applyCoordinates(snapshot, source),
                    false
            );
            return;
        }

        callback.accept(
                applyCoordinates(snapshot, source),
                true
        );

        onComplete = () -> callback.accept(
                applyCoordinates(snapshot, source),
                false
        );

        processNext();
    }

    private void processNext() {
        if (activeRequest != null) {
            return;
        }

        if (pending.isEmpty()) {
            Runnable callback = onComplete;
            onComplete = null;

            if (callback != null) {
                callback.run();
            }

            return;
        }

        Map.Entry<String, Location> next = pending.entrySet().iterator().next();

        String query = next.getKey();
        Location location = next.getValue();

        CompletableFuture<Location> request = service.resolve(location, currentLevel);

        activeRequest = request;

        request.whenCompleteAsync(
                (resolved, error) -> {

                    if (activeRequest != request) {
                        return;
                    }

                    if (error == null
                            && LocationGeocodingService
                            .hasCoordinates(resolved)) {

                        cache.put(query, resolved);
                        failedQueries.remove(query);

                    } else {
                        failedQueries.put(
                                query,
                                SystemClock.elapsedRealtime()
                        );
                    }

                    pending.remove(query);
                    activeRequest = null;

                    processNext();
                },
                mainExecutor
        );
    }

    private List<RecipeMapEntry> applyCoordinates(
            List<RecipeMapEntry> entries,
            int source) {

        List<RecipeMapEntry> result = new ArrayList<>();

        Level level = source == RecipeMapEntry.AUTHOR
                ? Level.REGION
                : Level.PLACE;

        for (RecipeMapEntry entry : entries) {

            if (entry.hasCoordinates(source)) {
                result.add(entry);
                continue;
            }

            String query = LocationGeocodingService.buildQuery(
                    entry.getLocation(source),
                    level
            );

            Location location = cache.get(query);

            if (location == null) {
                result.add(entry);
            } else {
                result.add(entry.withCoordinates(
                        source,
                        location.getLatitude(),
                        location.getLongitude()
                ));
            }
        }

        return result;
    }

    private boolean recentlyFailed(String query) {
        Long failedAt = failedQueries.get(query);

        return failedAt != null
                && SystemClock.elapsedRealtime() - failedAt
                < RETRY_DELAY_MS;
    }

    void cancel() {
        if (activeRequest != null) {
            CompletableFuture<Location> request = activeRequest;

            activeRequest = null;
            request.cancel(false);
        }

        pending.clear();
        onComplete = null;
    }
}