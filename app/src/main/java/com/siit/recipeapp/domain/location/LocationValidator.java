package com.siit.recipeapp.domain.location;

import com.siit.recipeapp.data.model.location.Location;

// S1 Proverava nazive i koordinate geografskih lokacija.
public final class LocationValidator {

    // Constructor

    private LocationValidator() {
    }


    // ===== Validacija lokacije =====

    public static boolean isValid(Location location) {

        if (location == null) return false;

        // Provera da li ima uneto bilo sta od: drzava, region, grad
        boolean hasName = !isBlank(location.getCountry())
                || !isBlank(location.getRegion())
                || !isBlank(location.getCity());

        if (!hasName) return false;

        return areCoordinatesValid(location.getLatitude(), location.getLongitude());
    }


    // ===== Validacija koordinata =====

    public static boolean areCoordinatesValid(Double latitude, Double longitude) {

        // Obe koordinate mogu biti izostavljene.
        if (latitude == null && longitude == null) return true;

        // Samo jedna koordinata nije dovoljna.
        if (latitude == null || longitude == null) return false;

        // Provera geografskih opsega
        return latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
    }


    // ===== Zajednicke pomocne metode =====

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
