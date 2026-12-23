package com.siit.recipeapp.domain.service;

import android.net.Uri;
import android.util.Log;

import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.account.CurrentProfile;
import com.siit.recipeapp.data.repository.ProfileRepository;
import com.siit.recipeapp.data.repository.ProfileImageRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseProfilePhotos;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.domain.validation.ProfileValidator;

public class ProfileService {

    // Veze

    private final ProfileRepository repository;
    private final ProfileImageRepository imageRepository;
    private final SupabaseProfilePhotos photos;


    // Constructor

    public ProfileService(ProfileRepository repository, ProfileImageRepository imageRepository,
                          SupabaseProfilePhotos photos) {
        this.repository = repository;
        this.imageRepository = imageRepository;
        this.photos = photos;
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
        repository.updateProfile(username, profile);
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
