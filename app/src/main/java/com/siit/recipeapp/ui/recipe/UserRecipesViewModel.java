package com.siit.recipeapp.ui.recipe;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.profile.ProfileService;
import com.siit.recipeapp.domain.recipe.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// S1 Ucitava javni profil i objavljene recepte autora.
public class UserRecipesViewModel extends AndroidViewModel {

    // Svojstva

    private final MutableLiveData<PublicProfile> profile = new MutableLiveData<>();
    private final MutableLiveData<Boolean> profileUnavailable = new MutableLiveData<>(false);
    private final MutableLiveData<RecipeListViewModel.ListState> state = new MutableLiveData<>();
    private List<Recipe> recipes;
    private Set<String> removedRecipeIds;
    private boolean fromCache;
    private boolean listFailed;
    private Object binding;

    // Veze

    private final ProfileService profileService;
    private final RecipeService recipeService;
    private final ReportService reportService;
    private Runnable stopRecipes;
    private Runnable stopModeration;


    // Constructor

    public UserRecipesViewModel(@NonNull Application application) {
        super(application);
        profileService = AppRepositories.createProfileService(application);
        recipeService = AppRepositories.createRecipeService(application);
        reportService = ReportUi.serviceIfConfigured(application);
    }


    // Getters

    public RecipeService getRecipeService() {
        return recipeService;
    }

    public ReportService getReportService() {
        return reportService;
    }

    public String getOwnerId() {
        return profileService.getOwnerId();
    }

    public LiveData<PublicProfile> profile() {
        return profile;
    }

    public LiveData<Boolean> profileUnavailable() {
        return profileUnavailable;
    }

    public LiveData<RecipeListViewModel.ListState> recipes() {
        return state;
    }


    // ===== Ucitavanje =====

    public void load(String userId, String username) {
        stop();
        profile.setValue(null);
        profileUnavailable.setValue(false);
        publishEmpty(R.string.user_recipes_loading);
        Object request = new Object();
        binding = request;

        profileService.loadPublicProfile(userId, username, value -> {
            if (binding != request) return;
            profile.setValue(value);
            observeRecipes(value.userId, request);
        }, error -> {
            if (binding != request) return;
            profileUnavailable.setValue(true);
            publishEmpty(R.string.user_recipes_load_failed);
        });
    }

    private void observeRecipes(String authorId, Object request) {
        if (reportService == null) {
            onListError(request);
            return;
        }

        stopRecipes = profileService.observePublishedRecipes(authorId, (values, cached) -> {
            if (binding != request) return;
            recipes = values;
            fromCache = cached;
            publishRecipes();
        }, error -> onListError(request));

        observeModeration(request); // S2
    }

    private void publishRecipes() {
        if (listFailed || recipes == null || removedRecipeIds == null) return;

        List<Recipe> visible = new ArrayList<>();
        for (Recipe recipe : recipes) {
            if (!removedRecipeIds.contains(recipe.getId())) visible.add(recipe);
        }

        int message = fromCache && visible.isEmpty() ? R.string.user_recipes_not_cached
                : R.string.user_recipes_empty;
        state.setValue(new RecipeListViewModel.ListState(visible, message));
    }

    private void onListError(Object request) {
        if (binding != request) return;
        listFailed = true;
        publishEmpty(R.string.user_recipes_load_failed);
    }

    private void publishEmpty(int message) {
        state.setValue(new RecipeListViewModel.ListState(new ArrayList<>(), message));
    }

    public void stop() {
        binding = null;
        if (stopRecipes != null) stopRecipes.run();
        if (stopModeration != null) stopModeration.run();
        stopRecipes = null;
        stopModeration = null;
        recipes = null;
        removedRecipeIds = null;
        fromCache = false;
        listFailed = false;
    }

    @Override
    protected void onCleared() {
        stop();
        super.onCleared();
    }


    // ===== S2 Report =====

    private void observeModeration(Object request) {
        stopModeration = reportService.observeRemovedRecipeIds(ids -> {
            if (binding != request) return;
            removedRecipeIds = ids;
            publishRecipes();
        }, error -> onListError(request));
    }
}
