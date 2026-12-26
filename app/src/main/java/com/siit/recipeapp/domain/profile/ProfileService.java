package com.siit.recipeapp.domain.profile;

import android.net.Uri;
import android.util.Log;

import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.firebase.FirebasePublicProfileRepository;
import com.siit.recipeapp.data.repository.ProfileRepository;
import com.siit.recipeapp.data.repository.ProfileImageRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseProfilePhotos;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.domain.service.LocationGeocodingService;
import com.siit.recipeapp.domain.auth.AuthValidator;

import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

// S1 Upravlja korisnickim profilima i njihovim fotografijama.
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

    public String getOwnerId() {
        return repository.getOwnerId();
    }

    public Profile getCurrentProfile() {
        return repository.getCurrentProfile();
    }

    public LiveData<Profile> observeCurrentProfile() {
        return repository.observeCurrentProfile();
    }

    public void refreshProfile() {
        repository.refreshProfile();
    }

    public void updateProfile(Profile profile) {

        // Validacija podataka
        if (!ProfileValidator.isValid(profile)) {
            throw new IllegalArgumentException("Invalid profile data.");
        }

        // Provera vlasnistva i nepromenljivog korisnickog imena
        Profile currentProfile = repository.getCurrentProfile();
        validateProfileOwner(profile, currentProfile);

        // S3 Zadrzavanje ili odredjivanje koordinata lokacije
        Location resolvedLocation = resolveProfileLocation(currentProfile.getLocation(), profile.getLocation());
        Profile updatedProfile = new Profile(
                profile.getUserId(),
                profile.getUsername(),
                profile.getBiography(),
                resolvedLocation);

        // Provera lokacije nakon geokodiranja
        if (!ProfileValidator.isValid(updatedProfile)) {
            throw new IllegalArgumentException("Invalid profile data.");
        }

        // Cuvanje profila
        repository.updateProfile(updatedProfile);
    }

    private void validateProfileOwner(Profile profile, Profile currentProfile) {
        if (currentProfile == null
                || !currentProfile.getUserId().equals(profile.getUserId())
                || !currentProfile.getUsername().equals(profile.getUsername())) {
            throw new IllegalStateException("Own profile must be downloaded before editing.");
        }
    }


    // ===== Javni profil =====

    public void loadPublicProfile(
            String userId,
            String username,
            Consumer<PublicProfile> onLoaded,
            Consumer<Exception> onError) {

        // Ako je identifikator poznat, direktno ucitavamo profil.
        if (userId != null && !userId.isBlank() && !userId.contains("/")) {
            publicProfiles.loadProfile(userId, onLoaded, onError);
            return;
        }

        // U suprotnom pronalazimo identifikator prema korisnickom imenu.
        if (!AuthValidator.isValidUsername(username)) {
            onError.accept(new IllegalArgumentException("Invalid user."));
            return;
        }

        String key = username.trim().toLowerCase(Locale.ROOT);
        publicProfiles.findUserId(key, id -> publicProfiles.loadProfile(id, onLoaded, onError), onError);
    }

    public Runnable observePublishedRecipes(
            String authorId,
            BiConsumer<List<Recipe>, Boolean> onLoaded,
            Consumer<Exception> onError) {
        return publicProfiles.observePublishedRecipes(authorId, onLoaded, onError);
    }


    // ===== Profilna fotografija =====

    // Poziva se van UI niti. Null oznacava uklanjanje profilne fotografije.
    public void saveProfilePhoto(String ownerId, Uri source) throws Exception {

        // Provera vlasnistva
        Profile current = repository.getCurrentProfile();
        if (current == null || !current.getUserId().equals(ownerId)) {
            throw new IllegalStateException("Own profile must be downloaded before editing.");
        }

        // Postavljanje ili uklanjanje fotografije
        String url = source == null ? "" : photos.upload(source, ownerId);

        // Zamena reference i uklanjanje stare fotografije
        String previous = imageRepository.replaceImageUrl(ownerId, url);
        deletePreviousPhoto(previous, url, ownerId);
    }

    private void deletePreviousPhoto(String previous, String current, String ownerId) {

        if (current.equals(previous) || !SupabaseProfilePhotos.isOwnedPhoto(previous, ownerId)) return;

        // Neuspesno brisanje ne ponistava uspesno sacuvanu profilnu sliku.
        try {
            photos.delete(previous, ownerId);
        } catch (Exception error) {
            Log.w("ProfileService", "Previous profile photo cleanup failed.", error);
        }
    }


    // ===== S3 Geokodiranje profila =====

    private Location resolveProfileLocation(Location previous, Location updated) {

        Location location = new Location(
                updated.getCountry(),
                updated.getRegion(),
                updated.getCity(),
                null,
                null);

        String newQuery = LocationGeocodingService.buildQuery(location, LocationGeocodingService.Level.REGION);

        if (newQuery.isEmpty()) return location;

        String previousQuery = LocationGeocodingService.buildQuery(previous, LocationGeocodingService.Level.REGION);

        // Zadrzavanje koordinata nepromenjenog regiona
        if (newQuery.equals(previousQuery) && LocationGeocodingService.hasCoordinates(previous)) {

            location.setLatitude(previous.getLatitude());
            location.setLongitude(previous.getLongitude());

            return location;
        }

        try {
            LocationGeocodingService service = geocodingFactory.get();

            if (!service.isAvailable()) return location;

            return service.resolve(location, LocationGeocodingService.Level.REGION).get();

        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException("Profile update interrupted.", error);

        } catch (ExecutionException | RuntimeException error) {
            Log.w("ProfileService", "Could not resolve profile location", error);

            return location;
        }
    }
}
