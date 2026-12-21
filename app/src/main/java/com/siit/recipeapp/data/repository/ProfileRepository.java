package com.siit.recipeapp.data.repository;

import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.account.CurrentProfile;

public interface ProfileRepository {
    CurrentProfile getCurrentProfile();

    Profile getProfile(String username);
    void updateProfile(String username, Profile profile);

}
