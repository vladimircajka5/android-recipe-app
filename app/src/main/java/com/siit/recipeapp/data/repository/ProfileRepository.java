package com.siit.recipeapp.data.repository;

import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.account.Profile;

// Definise pristup lokalnom korisnickom profilu.
public interface ProfileRepository {

    // ===== Citanje =====

    String getOwnerId();

    Profile getCurrentProfile();

    LiveData<Profile> observeCurrentProfile();


    // ===== Cuvanje i sinhronizacija =====

    void updateProfile(Profile profile);

    void refreshProfile();
}
