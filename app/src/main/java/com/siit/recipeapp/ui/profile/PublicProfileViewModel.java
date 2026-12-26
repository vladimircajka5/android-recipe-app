package com.siit.recipeapp.ui.profile;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.profile.ProfileService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.List;
import java.util.Set;

// S1 Ucitava javni profil i prati broj dostupnih recepata autora.
public class PublicProfileViewModel extends AndroidViewModel {

    // Svojstva

    private final MutableLiveData<PublicProfile> profile = new MutableLiveData<>();
    private final MutableLiveData<Boolean> unavailable = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> recipeCount = new MutableLiveData<>();
    private List<Recipe> recipes;
    private Set<String> removedRecipeIds;
    private boolean fromCache;
    private boolean countFailed;
    private int requestId;

    // Veze

    private final ProfileService profileService;
    private final ReportService reportService;
    private Runnable stopRecipes;
    private Runnable stopModeration;


    // Constructor

    public PublicProfileViewModel(@NonNull Application application) {
        super(application);
        profileService = AppRepositories.createProfileService(application);
        reportService = ReportUi.serviceIfConfigured(application); // S2
    }


    // Getters

    public LiveData<PublicProfile> getProfile() {
        return profile;
    }

    public LiveData<Boolean> getUnavailable() {
        return unavailable;
    }

    public LiveData<Integer> getRecipeCount() {
        return recipeCount;
    }


    // ===== Zivotni ciklus =====

    @Override
    protected void onCleared() {
        stopObserving();
        super.onCleared();
    }


    // ===== Ucitavanje profila =====

    public void loadProfile(String userId, String username) {

        // Prekid prethodnog ucitavanja i resetovanje stanja
        stopObserving();
        profile.setValue(null);
        unavailable.setValue(false);
        recipeCount.setValue(null);
        recipes = null;
        removedRecipeIds = null;
        fromCache = false;
        countFailed = false;
        int currentRequest = requestId;

        // Ucitavanje korisnickih podataka
        profileService.loadPublicProfile(userId, username, value -> {
            if (currentRequest != requestId) return;

            profile.setValue(value);
            observeRecipeCount(value.userId, currentRequest);
        }, error -> {
            if (currentRequest == requestId) unavailable.setValue(true);
        });
    }

    public void stopObserving() {
        // Ponisti zahteve i ukloni aktivne posmatrace.
        requestId++;

        if (stopRecipes != null) stopRecipes.run();
        stopRecipes = null;

        stopObservingModeration(); // S2
    }


    // ===== Recepti =====

    private void observeRecipeCount(String authorId, int currentRequest) {

        if (reportService == null) return; // S2

        stopRecipes = profileService.observePublishedRecipes(authorId, (values, cached) -> {
            if (currentRequest != requestId) return;

            recipes = values;
            fromCache = cached;
            updateRecipeCount();
        }, error -> onCountError(currentRequest));

        observeModeration(currentRequest); // S2
    }

    private void updateRecipeCount() {

        if (countFailed || recipes == null || removedRecipeIds == null) return;

        int count = 0;
        for (Recipe recipe : recipes) {
            if (!removedRecipeIds.contains(recipe.getId())) count++; // S2
        }

        // Prazan rezultat iz lokalnog kesa ne potvrdjuje da autor nema recepte.
        recipeCount.setValue(fromCache && count == 0 ? null : count);
    }

    private void onCountError(int currentRequest) {
        if (currentRequest != requestId) return;

        countFailed = true;
        recipeCount.setValue(null);
    }


    // ===== S2 Report =====

    private void stopObservingModeration() {

        if (stopModeration != null) stopModeration.run();
        stopModeration = null;
    }

    private void observeModeration(int currentRequest) {
        stopModeration = reportService.observeRemovedRecipeIds(ids -> {
            if (currentRequest != requestId) return;

            removedRecipeIds = ids;
            updateRecipeCount();
        }, error -> onCountError(currentRequest));
    }
}
