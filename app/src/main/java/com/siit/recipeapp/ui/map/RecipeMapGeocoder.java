package com.siit.recipeapp.ui.map;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.osmdroid.util.GeoPoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

final class RecipeMapGeocoder {

    private static final long TIMEOUT_MS = 8000L;
    private static final long RETRY_DELAY_MS = 60000L;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, GeoPoint> cache = new HashMap<>();
    private final Map<String, Long> failedQueries = new HashMap<>();
    private final Map<String, String> pending = new LinkedHashMap<>();
    private final Map<String, String> countryCodes = new HashMap<>();
    private final Geocoder geocoder;
    private Runnable onComplete;
    private Runnable timeout;
    private String activeQuery;
    private int requestVersion;

    RecipeMapGeocoder(Context context) {
        geocoder = Geocoder.isPresent()
                ? new Geocoder(
                context.getApplicationContext(),
                Locale.ENGLISH)
                : null;

        for (String code : Locale.getISOCountries()) {
            Locale locale = new Locale.Builder()
                    .setRegion(code)
                    .build();

            String name = locale.getDisplayCountry(Locale.ENGLISH);

            countryCodes.put(name.toLowerCase(Locale.ROOT), code);
        }
    }

    void resolve(
            List<RecipeMapEntry> entries,
            int source,
            BiConsumer<List<RecipeMapEntry>, Boolean> callback) {

        pending.clear();
        onComplete = null;

        List<RecipeMapEntry> snapshot = List.copyOf(entries);

        if (geocoder == null || snapshot.isEmpty()) {
            callback.accept(snapshot, false);
            return;
        }

        for (RecipeMapEntry entry : snapshot) {

            if (entry.hasCoordinates(source)) {
                continue;
            }

            String query = buildQuery(entry, source);

            if (query.isEmpty()
                    || cache.containsKey(query)
                    || recentlyFailed(query)) {
                continue;
            }

            pending.put(query, entry.getCountry(source));
        }

        if (pending.isEmpty()) {
            callback.accept(applyCoordinates(snapshot, source), false);
            return;
        }

        callback.accept(applyCoordinates(snapshot, source), true);

        onComplete = () -> callback.accept(
                applyCoordinates(snapshot, source),
                false
        );

        processNext();
    }

    private String buildQuery(RecipeMapEntry entry, int source) {

        List<String> parts = new ArrayList<>();

        String city = entry.getCity(source);
        String region = entry.getRegion(source);
        String country = entry.getCountry(source);

        if (source == RecipeMapEntry.ORIGIN || region.isEmpty()) {
            addPart(parts, city);
        }

        addPart(parts, region);
        addPart(parts, country);

        return String.join(", ", parts).toLowerCase(Locale.ROOT);
    }

    private void addPart(List<String> parts, String value) {

        if (value == null || value.isBlank()) {
            return;
        }

        String normalized = value.trim().replaceAll("\\s+", " ");

        for (String part : parts) {
            if (part.equalsIgnoreCase(normalized)) {
                return;
            }
        }

        parts.add(normalized);
    }

    private void processNext() {
        if (activeQuery != null) {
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

        Map.Entry<String, String> next = pending.entrySet().iterator().next();

        String query = next.getKey();
        String country = next.getValue();

        activeQuery = query;

        int request = ++requestVersion;

        timeout = () -> finish(request, query, null);

        mainHandler.postDelayed(timeout, TIMEOUT_MS);

        try {
            geocoder.getFromLocationName(
                    query,
                    3,
                    new Geocoder.GeocodeListener() {

                        @Override
                        public void onGeocode(List<Address> addresses) {

                            mainHandler.post(() -> {
                                GeoPoint point = findPoint(addresses, country);

                                finish(request, query, point);
                            });
                        }

                        @Override
                        public void onError(String errorMessage) {

                            mainHandler.post(() ->
                                    finish(request, query, null));
                        }
                    }
            );
        } catch (IllegalArgumentException
                 | IllegalStateException
                 | SecurityException error) {

            mainHandler.post(() -> finish(request, query, null));
        }
    }

    private GeoPoint findPoint(
            List<Address> addresses,
            String country) {

        if (addresses == null || addresses.isEmpty()) {
            return null;
        }

        String expectedCode = countryCodes.get(country.toLowerCase(Locale.ROOT));

        for (Address address : addresses) {

            if (!address.hasLatitude() || !address.hasLongitude()) {
                continue;
            }

            if (expectedCode != null
                    && address.getCountryCode() != null
                    && !expectedCode.equalsIgnoreCase(
                    address.getCountryCode())) {
                continue;
            }

            double latitude = address.getLatitude();
            double longitude = address.getLongitude();

            if (Double.isFinite(latitude)
                    && Double.isFinite(longitude)
                    && Math.abs(latitude) <= 85.05112878
                    && Math.abs(longitude) <= 180.0) {

                return new GeoPoint(latitude, longitude);
            }
        }

        return null;
    }

    private void finish(int request, String query, GeoPoint point) {

        if (request != requestVersion || !query.equals(activeQuery)) {
            return;
        }

        if (timeout != null) {
            mainHandler.removeCallbacks(timeout);
            timeout = null;
        }

        if (point != null) {
            cache.put(query, point);
            failedQueries.remove(query);
        } else {
            failedQueries.put(query, SystemClock.elapsedRealtime());
        }

        pending.remove(query);
        activeQuery = null;

        processNext();
    }

    private List<RecipeMapEntry> applyCoordinates(
            List<RecipeMapEntry> entries,
            int source) {

        List<RecipeMapEntry> result = new ArrayList<>();

        for (RecipeMapEntry entry : entries) {

            if (entry.hasCoordinates(source)) {
                result.add(entry);
                continue;
            }

            GeoPoint point = cache.get(buildQuery(entry, source));

            if (point == null) {
                result.add(entry);
            } else {
                result.add(entry.withCoordinates(
                        source,
                        point.getLatitude(),
                        point.getLongitude()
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
        requestVersion++;

        if (timeout != null) {
            mainHandler.removeCallbacks(timeout);
            timeout = null;
        }

        pending.clear();
        activeQuery = null;
        onComplete = null;
    }
}