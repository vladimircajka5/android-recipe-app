package com.siit.recipeapp.ui.profile;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.auth.AuthService;
import com.siit.recipeapp.domain.profile.ProfileService;
import com.siit.recipeapp.domain.recipe.RecipeService;

// S1 Upravlja stanjem ekrana sopstvenog profila.
public class ProfileViewModel extends AndroidViewModel {

    // Svojstva

    private final LiveData<Profile> profile;
    private final LiveData<Integer> recipeCount;
    private final MutableLiveData<String> imageUrl = new MutableLiveData<>();
    private final MutableLiveData<Boolean> admin = new MutableLiveData<>(false);

    // Veze

    private final ProfileService profileService;
    private final AuthService authService;


    // Constructor

    public ProfileViewModel(@NonNull Application application) {
        super(application);
        profileService = AppRepositories.createProfileService(application);
        authService = AppRepositories.createAuthService();
        // Lokalni profil i broj sopstvenih recepata
        profile = profileService.observeCurrentProfile();

        if (profileService.getOwnerId() == null) {
            recipeCount = new MutableLiveData<>();
        } else {
            RecipeService recipeService = AppRepositories.createRecipeService(application);
            recipeCount = Transformations.map(
                    recipeService.observeOwnRecipes(),
                    recipes -> recipes == null ? null : recipes.size());
        }
    }


    // Getters

    public LiveData<Profile> getProfile() {
        return profile;
    }

    public LiveData<Integer> getRecipeCount() {
        return recipeCount;
    }

    public LiveData<String> getImageUrl() {
        return imageUrl;
    }

    public LiveData<Boolean> getAdmin() {
        return admin;
    }


    // ===== Profil =====

    public void loadProfile() {

        // Provera administratorske uloge
        admin.setValue(false);
        authService.getCurrentRole(role -> admin.setValue(role == UserRole.ADMIN), error -> admin.setValue(false));

        String ownerId = profileService.getOwnerId();
        if (ownerId == null) return;

        // Ucitavanje slike iz javnog profila i osvezavanje lokalnih podataka
        profileService.loadPublicProfile(ownerId, null, value -> imageUrl.setValue(value.imageUrl), error -> {
            // Zadrzi prethodnu sliku ako udaljeni profil nije dostupan.
        });
        profileService.refreshProfile();
    }


    // ===== Odjava =====

    public void logout() {
        authService.logout();
    }
}
