package com.siit.recipeapp.data.repository.room;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.siit.recipeapp.RecipeApplication;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.SyncState;
import com.siit.recipeapp.data.local.entity.UserProfileEntity;
import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.ProfileRepository;

import java.util.UUID;

// S1 Ucitava i cuva profil prijavljenog korisnika u lokalnoj bazi.
public final class RoomProfileRepository implements ProfileRepository {

    // Svojstva

    private final String ownerId;

    // Veze

    private final RecipeDatabase database;
    private final Context context;


    // Constructor

    public RoomProfileRepository(RecipeDatabase database, Context context) {
        this.database = database;
        this.context = context.getApplicationContext();
        this.ownerId = UserDataSession.currentOwnerId(this.context);
    }

    // ===== Ucitavanje profila =====

    @Override
    public String getOwnerId() {
        return isActiveOwner() ? ownerId : null;
    }

    @Override
    public Profile getCurrentProfile() {

        if (!isActiveOwner()) return null;

        return toProfile(database.userProfileDao().getProfile(ownerId));
    }

    @Override
    public LiveData<Profile> observeCurrentProfile() {

        if (!isActiveOwner()) return new MutableLiveData<>(null);

        return Transformations.map(database.userProfileDao().observeProfile(ownerId), this::toProfile);
    }

    private Profile toProfile(UserProfileEntity entity) {

        if (!isActiveOwner() || entity == null) return null;

        if (entity.username == null || entity.username.trim().isEmpty()) return null;

        Location location = new Location(entity.country, entity.region, entity.city, entity.latitude, entity.longitude);
        return new Profile(ownerId, entity.username, entity.biography, location);
    }


    // ===== Cuvanje profila =====

    @Override
    public void updateProfile(Profile profile) {

        database.runInTransaction(() -> {
            if (!isActiveOwner() || !ownerId.equals(profile.getUserId())) {
                throw new IllegalStateException(
                        "Sign in again before changing profile data.");
            }

            UserProfileEntity entity = database.userProfileDao().getProfile(ownerId);

            if (entity == null || !entity.username.equals(profile.getUsername())) {
                throw new IllegalStateException(
                        "Own profile must be downloaded before editing.");
            }

            // Menjamo samo podatke profila, ostala lokalna polja ostaju nepromenjena.
            Location location = profile.getLocation();

            entity.biography = profile.getBiography();
            entity.country = location.getCountry();
            entity.region = location.getRegion();
            entity.city = location.getCity();
            entity.latitude = location.getLatitude();
            entity.longitude = location.getLongitude();

            // Evidentiranje lokalne izmene za sinhronizaciju
            entity.syncState = SyncState.PENDING.name();
            entity.updatedAt = System.currentTimeMillis();
            entity.localRevision = UUID.randomUUID().toString();

            database.userProfileDao().upsert(entity);
        });

        refreshProfile();
    }

    @Override
    public void refreshProfile() {
        if (isActiveOwner()) ((RecipeApplication) context).syncSignedInUser();
    }


    // ===== Zajednicke pomocne metode =====

    private boolean isActiveOwner() {
        return ownerId != null && ownerId.equals(UserDataSession.currentOwnerId(context));
    }
}
