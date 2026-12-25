package com.siit.recipeapp.domain.service;

import android.net.Uri;
import android.util.Log;

import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.account.CurrentProfile;
import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.firebase.FirebasePublicProfileRepository;
import com.siit.recipeapp.data.repository.ProfileRepository;
import com.siit.recipeapp.data.repository.ProfileImageRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseProfilePhotos;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.domain.validation.ProfileValidator;
import com.siit.recipeapp.domain.validation.AuthValidator;

import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

public class ProfileService {

    // Veze

    private final ProfileRepository repository;
    private final ProfileImageRepository imageRepository;
    private final SupabaseProfilePhotos photos;
    private final FirebasePublicProfileRepository publicProfiles;
    private final Supplier<LocationGeocodingService> geocodingFactory;


    // Constructor

    public ProfileService(
            ProfileRepository repository,
            ProfileImageRepository imageRepository,
            SupabaseProfilePhotos photos,
            FirebasePublicProfileRepository publicProfiles,
            Supplier<LocationGeocodingService> geocodingFactory) {

        this.repository = repository;
        this.imageRepository = imageRepository;
        this.photos = photos;
        this.publicProfiles = publicProfiles;
        this.geocodingFactory = geocodingFactory;
    }


    // ===== Profil =====

    public CurrentProfile getCurrentProfile() {
        return repository.getCurrentProfile();
    }


    public Profile prepareUpdate(Profile currentProfile, String biography, Location location) {

        if (currentProfile == null) {
            throw new IllegalArgumentException("Current profile cannot be null");
        }

        Profile updatedProfile = new Profile(biography, location);

        if (!ProfileValidator.isValid(updatedProfile)) {
            throw new IllegalArgumentException("Invalid profile data");
        }

        return updatedProfile;
    }

    public void updateProfile(String username, Profile profile) {

        if (profile == null || profile.getLocation() == null) {
            throw new IllegalArgumentException("Invalid profile data.");
        }
        Profile currentProfile = repository.getProfile(username);
        if (currentProfile == null) {
            throw new IllegalStateException("Own profile must be downloaded before editing.");
        }

        Location resolvedLocation = resolveProfileLocation(currentProfile.getLocation(), profile.getLocation());
        Profile updatedProfile = prepareUpdate(
                currentProfile,
                profile.getBiography(),
                resolvedLocation
        );

        repository.updateProfile(username, updatedProfile);
    }

    // ===== Geokodiranje profila =====

    private Location resolveProfileLocation(Location previous, Location updated) {

        Location location = new Location(
                updated.getCountry(),
                updated.getRegion(),
                updated.getCity(),
                null,
                null
        );

        String newQuery = LocationGeocodingService.buildQuery(
                location,
                LocationGeocodingService.Level.REGION
        );

        if (newQuery.isEmpty()) {
            return location;
        }

        String previousQuery = LocationGeocodingService.buildQuery(
                previous,
                LocationGeocodingService.Level.REGION
        );

        if (newQuery.equals(previousQuery)
                && LocationGeocodingService.hasCoordinates(previous)) {

            location.setLatitude(previous.getLatitude());
            location.setLongitude(previous.getLongitude());

            return location;
        }

        try {
            LocationGeocodingService service = geocodingFactory.get();
            if (!service.isAvailable()) {
                return location;
            }
            return service.resolve(location, LocationGeocodingService.Level.REGION).get();

        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException("Profile update interrupted.", error);

        } catch (ExecutionException | RuntimeException error) {
            Log.w(
                    "ProfileService",
                    "Could not resolve profile location",
                    error
            );

            return location;
        }
    }


    // ===== Javni profil =====

    public void loadPublicProfile(String userId, String username, Consumer<PublicProfile> onLoaded,
                                  Consumer<Exception> onError) {
        if (userId != null && !userId.isBlank() && !userId.contains("/")) {
            publicProfiles.loadProfile(userId, onLoaded, onError);
        } else if (AuthValidator.isValidUsername(username)) {
            String key = username.trim().toLowerCase(Locale.ROOT);
            publicProfiles.findUserId(key,
                    id -> publicProfiles.loadProfile(id, onLoaded, onError), onError);
        } else {
            onError.accept(new IllegalArgumentException("Invalid user."));
        }
    }

    public Runnable observePublishedRecipes(String authorId,
                                            BiConsumer<List<Recipe>, Boolean> onLoaded,
                                            Consumer<Exception> onError) {
        return publicProfiles.observePublishedRecipes(authorId, onLoaded, onError);
    }


    // ===== Profilna fotografija =====

    public void loadImageUrl(String userId, ProfileImageRepository.LoadCallback callback) {
        imageRepository.loadImageUrl(userId, callback);
    }

    // Poziva se van UI niti. Null oznacava uklanjanje profilne fotografije.
    public void saveProfilePhoto(String ownerId, Uri source) throws Exception {
        CurrentProfile current = repository.getCurrentProfile();
        if (current == null || !current.getUserId().equals(ownerId)) {
            throw new IllegalStateException("Own profile must be downloaded before editing.");
        }

        String url = source == null ? "" : photos.upload(source, ownerId);
        String previous = imageRepository.replaceImageUrl(ownerId, url);
        deletePreviousPhoto(previous, url, ownerId);
    }

    private void deletePreviousPhoto(String previous, String current, String ownerId) {
        if (current.equals(previous) || !SupabaseProfilePhotos.isOwnedPhoto(previous, ownerId)) {
            return;
        }

        // Neuspesno brisanje ne ponistava uspesno sacuvanu profilnu sliku.
        try {
            photos.delete(previous, ownerId);
        } catch (Exception error) {
            Log.w("ProfileService", "Previous profile photo cleanup failed.", error);
        }
    }
}
