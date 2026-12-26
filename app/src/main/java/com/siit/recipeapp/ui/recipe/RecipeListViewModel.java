package com.siit.recipeapp.ui.recipe;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.siit.recipeapp.R;
import com.siit.recipeapp.RecipeApplication;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.recipe.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// S1 Upravlja stanjem sopstvenih i omiljenih recepata.
public class RecipeListViewModel extends AndroidViewModel {

    // Svojstva

    private final LiveData<ListState> ownState;
    private final MutableLiveData<ListState> favoriteState = new MutableLiveData<>(
            new ListState(new ArrayList<>(), R.string.recipe_favorites_loading));
    private List<Recipe> favoriteRecipes;
    private Set<String> removedRecipeIds;
    private boolean favoritesIncomplete;
    private boolean favoritesFailed;
    private Object favoritesBinding;

    // Veze

    private final RecipeService recipeService;
    private final ReportService reportService;
    private Runnable stopFavorites;
    private Runnable stopModeration;


    // Constructor

    public RecipeListViewModel(@NonNull Application application) {
        super(application);
        recipeService = AppRepositories.createRecipeService(application);
        reportService = ReportUi.serviceIfConfigured(application);
        ownState = Transformations.map(recipeService.observeOwnRecipes(),
                recipes -> new ListState(recipes, R.string.recipe_list_empty));
    }


    // Getters

    public RecipeService getRecipeService() {
        return recipeService;
    }

    public ReportService getReportService() {
        return reportService;
    }

    public LiveData<ListState> ownState() {
        return ownState;
    }

    public LiveData<ListState> favoriteState() {
        return favoriteState;
    }


    // ===== Sopstveni recepti =====

    public void refresh() {
        RecipeApplication application = getApplication();
        application.syncSignedInUser();
    }


    // ===== Omiljeni recepti =====

    public void observeFavoriteRecipes() {
        stopFavoriteRecipes();
        Object binding = new Object();
        favoritesBinding = binding;

        // Bez podataka o moderaciji nije moguce bezbedno prikazati listu.
        if (reportService == null) {
            onFavoritesError(binding);
            return;
        }

        stopFavorites = recipeService.observeFavoriteRecipes((recipes, incomplete) -> {
            if (favoritesBinding != binding) return;
            favoriteRecipes = recipes;
            favoritesIncomplete = incomplete;
            publishFavorites();
        }, error -> onFavoritesError(binding));

        observeModeration(binding); // S2
    }

    private void publishFavorites() {
        List<Recipe> visible = new ArrayList<>();
        int message = R.string.recipe_favorites_loading;

        if (favoritesFailed) {
            message = R.string.recipe_favorites_load_failed;
        } else if (favoriteRecipes != null && removedRecipeIds != null) {
            for (Recipe recipe : favoriteRecipes) {
                if (!removedRecipeIds.contains(recipe.getId())) visible.add(recipe);
            }
            message = favoritesIncomplete ? R.string.recipe_favorites_not_available
                    : R.string.recipe_list_empty_favorites;
        }

        favoriteState.setValue(new ListState(visible, message));
    }

    private void onFavoritesError(Object binding) {
        if (favoritesBinding != binding) return;
        favoritesFailed = true;
        publishFavorites();
    }

    public void stopFavoriteRecipes() {
        favoritesBinding = null;
        if (stopFavorites != null) stopFavorites.run();
        if (stopModeration != null) stopModeration.run();
        stopFavorites = null;
        stopModeration = null;
        favoriteRecipes = null;
        removedRecipeIds = null;
        favoritesFailed = false;
        favoritesIncomplete = false;
        publishFavorites();
    }

    @Override
    protected void onCleared() {
        stopFavoriteRecipes();
        super.onCleared();
    }


    // ===== Stanje liste =====

    // S1 Sadrzi recepte za prikaz i poruku za praznu listu.
    static final class ListState {
        final List<Recipe> recipes;
        final int message;

        ListState(List<Recipe> recipes, int message) {
            this.recipes = recipes;
            this.message = message;
        }
    }


    // ===== S2 Report =====

    private void observeModeration(Object binding) {
        stopModeration = reportService.observeRemovedRecipeIds(ids -> {
            if (favoritesBinding != binding) return;
            removedRecipeIds = ids;
            publishFavorites();
        }, error -> onFavoritesError(binding));
    }
}
