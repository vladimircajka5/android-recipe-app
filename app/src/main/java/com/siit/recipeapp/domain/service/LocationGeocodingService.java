package com.siit.recipeapp.domain.service;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;

import com.siit.recipeapp.data.model.location.Location;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class LocationGeocodingService {

    private static final long TIMEOUT_SECONDS = 8L;

    public enum Level {
        PLACE,
        REGION
    }

    private final Geocoder geocoder;

    private final Map<String, String> countryCodes =
            new HashMap<>();

    public LocationGeocodingService(Context context) {
        geocoder = Geocoder.isPresent()
                ? new Geocoder(
                context.getApplicationContext(),
                Locale.ENGLISH)
                : null;

        for (String code : Locale.getISOCountries()) {
            Locale locale = new Locale.Builder()
                    .setRegion(code)
                    .build();

            String name = locale.getDisplayCountry(
                    Locale.ENGLISH);

            countryCodes.put(
                    name.toLowerCase(Locale.ROOT),
                    code
            );
        }
    }

    public boolean isAvailable() {
        return geocoder != null;
    }

    public CompletableFuture<Location> resolve(
            Location location,
            Level level) {

        if (location == null) {
            return CompletableFuture.completedFuture(null);
        }

        Location original = copyLocation(location);

        if (hasCoordinates(original) || !isAvailable()) {
            return CompletableFuture.completedFuture(original);
        }

        String query = buildQuery(original, level);

        if (query.isEmpty()) {
            return CompletableFuture.completedFuture(original);
        }

        CompletableFuture<Location> result =
                new CompletableFuture<>();

        try {
            geocoder.getFromLocationName(
                    query,
                    3,
                    new Geocoder.GeocodeListener() {

                        @Override
                        public void onGeocode(
                                List<Address> addresses) {

                            if (result.isDone()) {
                                return;
                            }

                            Location resolved = findLocation(
                                    addresses,
                                    original
                            );

                            result.complete(resolved);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            result.complete(original);
                        }
                    }
            );
        } catch (IllegalArgumentException
                 | IllegalStateException
                 | SecurityException error) {

            result.complete(original);
        }

        return result.completeOnTimeout(
                original,
                TIMEOUT_SECONDS,
                TimeUnit.SECONDS
        );
    }

    public static String buildQuery(
            Location location,
            Level level) {

        if (location == null) {
            return "";
        }

        List<String> parts = new ArrayList<>();

        String city = normalize(location.getCity());
        String region = normalize(location.getRegion());
        String country = normalize(location.getCountry());

        if (level == Level.PLACE || region.isEmpty()) {
            addPart(parts, city);
        }

        addPart(parts, region);
        addPart(parts, country);

        return String.join(", ", parts)
                .toLowerCase(Locale.ROOT);
    }

    private static void addPart(
            List<String> parts,
            String value) {

        if (value.isEmpty()) {
            return;
        }

        for (String part : parts) {
            if (part.equalsIgnoreCase(value)) {
                return;
            }
        }

        parts.add(value);
    }

    private Location findLocation(
            List<Address> addresses,
            Location original) {

        if (addresses == null || addresses.isEmpty()) {
            return original;
        }

        String expectedCode = countryCodes.get(
                normalize(original.getCountry())
                        .toLowerCase(Locale.ROOT)
        );

        for (Address address : addresses) {

            if (!address.hasLatitude()
                    || !address.hasLongitude()) {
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

            if (validCoordinates(latitude, longitude)) {
                return new Location(
                        original.getCountry(),
                        original.getRegion(),
                        original.getCity(),
                        latitude,
                        longitude
                );
            }
        }

        return original;
    }

    public static boolean hasCoordinates(Location location) {
        return location != null
                && location.getLatitude() != null
                && location.getLongitude() != null
                && validCoordinates(
                location.getLatitude(),
                location.getLongitude()
        );
    }

    private static boolean validCoordinates(
            double latitude,
            double longitude) {

        return Double.isFinite(latitude)
                && Double.isFinite(longitude)
                && Math.abs(latitude) <= 85.05112878
                && Math.abs(longitude) <= 180.0;
    }

    private static Location copyLocation(Location location) {
        return new Location(
                location.getCountry(),
                location.getRegion(),
                location.getCity(),
                location.getLatitude(),
                location.getLongitude()
        );
    }

    private static String normalize(String value) {
        return value == null
                ? ""
                : value.trim().replaceAll("\\s+", " ");
    }
}