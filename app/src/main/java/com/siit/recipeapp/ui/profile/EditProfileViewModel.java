package com.siit.recipeapp.ui.profile;

import android.app.Application;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.ProfileService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// S1 Ucitava profil i cuva izmene nezavisno od zivotnog ciklusa prikaza.
public class EditProfileViewModel extends AndroidViewModel {

    // Svojstva

    public static final int SAVING = -1;
    public static final int SUCCESS = 0;
    private final MutableLiveData<Integer> result = new MutableLiveData<>();
    private final MutableLiveData<String> imageUrl = new MutableLiveData<>();
    private final LiveData<Profile> profile;

    // Veze

    private final ProfileService service;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();


    // Constructor

    public EditProfileViewModel(@NonNull Application application) {
        super(application);
        service = AppRepositories.createProfileService(application);
        profile = service.observeCurrentProfile();
    }


    // ===== Getters =====

    public String getOwnerId() {
        return service.getOwnerId();
    }

    public LiveData<Profile> getProfile() {
        return profile;
    }

    public LiveData<String> getImageUrl() {
        return imageUrl;
    }

    public LiveData<Integer> getResult() {
        return result;
    }


    // ===== Ucitavanje =====

    public void loadProfile() {
        loadPhoto();
        service.refreshProfile();
    }

    public void loadPhoto() {
        String ownerId = service.getOwnerId();
        if (ownerId == null) return;

        service.loadPublicProfile(ownerId, null, value -> imageUrl.setValue(value.imageUrl), error -> { });
    }


    // ===== Cuvanje =====

    public void clearResult() {
        result.setValue(null);
    }

    public void save(Profile profile, boolean photoEdited, Uri photo) {

        if (Integer.valueOf(SAVING).equals(result.getValue())) return;

        result.setValue(SAVING);
        executor.execute(() -> saveChanges(profile, photoEdited, photo));
    }

    private void saveChanges(Profile profile, boolean photoEdited, Uri photo) {

        // Prvo cuvamo fotografiju ako je promenjena.
        if (photoEdited) {
            try {
                service.saveProfilePhoto(profile.getUserId(), photo);
            } catch (Exception error) {
                Log.w("EditProfile", "Profile photo save failed", error);
                result.postValue(R.string.edit_profile_photo_save_failed);
                return;
            }
        }

        // Cuvanje ostalih podataka profila
        try {
            service.updateProfile(profile);
            result.postValue(SUCCESS);
        } catch (RuntimeException error) {
            Log.w("EditProfile", "Profile data save failed", error);
            result.postValue(photoEdited ? R.string.edit_profile_data_failed_after_photo
                    : R.string.edit_profile_save_failed);
        }
    }

    @Override
    protected void onCleared() {
        executor.shutdown();
        super.onCleared();
    }
}
