package com.siit.recipeapp.domain.profile;

import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.domain.location.LocationValidator;

// S1 Proverava ispravnost podataka korisnickog profila.
public final class ProfileValidator {

    // Constructor

    private ProfileValidator() {
    }


    // ===== Validacija =====

    public static boolean isValid(Profile profile) {

        if (profile == null || profile.getLocation() == null) {
            return false;
        }

        Location location = profile.getLocation();

        // Sva tekstualna polja lokacije su opciona
        // Koordinate, ako postoje, moraju biti ispravne
        return LocationValidator.areCoordinatesValid(
                location.getLatitude(),
                location.getLongitude()
        );
    }
}
