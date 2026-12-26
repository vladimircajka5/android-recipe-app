package com.siit.recipeapp.data.repository;

import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.account.Profile;

// S1 Definise pristup lokalnom korisnickom profilu.
public interface ProfileRepository {

    String getOwnerId();

    Profile getCurrentProfile();

    LiveData<Profile> observeCurrentProfile();

    void updateProfile(Profile profile);

    void refreshProfile();
}
