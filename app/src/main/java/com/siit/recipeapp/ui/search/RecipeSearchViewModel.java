package com.siit.recipeapp.ui.search;

import android.app.Application;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeCatalogRepository;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RecipeSearchViewModel extends AndroidViewModel {
    private static final String TAG = "RecipeSearch";
    private static final String FILTERS = "filters";
    private static final Comparator<Recipe> TITLE_ORDER =
            Comparator.comparing(Recipe::getTitle, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Recipe::getId);

    enum Status {
        LOADING, READY, CACHED, NO_CACHE, ERROR, NOT_CONFIGURED
    }

    static final class State {
        final Status status;
        final List<Recipe> recipes;

        State(Status status, List<Recipe> recipes) {
            this.status = status;
            this.recipes = recipes;
        }
    }

    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final ExecutorService matcher = Executors.newSingleThreadExecutor();
    private final Executor mainExecutor;
    private final FirebaseRecipeCatalogRepository repository;
    private final ReportService reports;

    private ListenerRegistration catalogListener;
    private Runnable stopModeration;
    private List<Recipe> catalog;
    private Set<String> removedIds;
    private boolean fromCache;
    private String query = "";
    private int loadVersion;
    private int matchVersion;

    private final SavedStateHandle savedState;
    private RecipeSearchFilters filters;

    public RecipeSearchViewModel(@NonNull Application application, @NonNull SavedStateHandle savedState) {
        super(application);
        this.savedState = savedState;
        filters = new RecipeSearchFilters(filterValues());
        mainExecutor = ContextCompat.getMainExecutor(application);
        repository = FirebaseRecipeCatalogRepository.createIfConfigured(application);
        reports = ReportUi.serviceIfConfigured(application);
        reload();
    }

    LiveData<State> state() {
        return state;
    }

    void setQuery(String input) {
        String normalized = input.trim().toLowerCase(Locale.ROOT);
        if (!query.equals(normalized)) {
            query = normalized;
            matchRecipes();
        }
    }

    Bundle filterValues() {
        Bundle values = savedState.get(FILTERS);
        return values == null ? new Bundle() : new Bundle(values);
    }

    boolean hasFilters() {
        return filters.isActive();
    }

    void applyFilters(Bundle values) {
        savedState.set(FILTERS, new Bundle(values));
        filters = new RecipeSearchFilters(values);
        matchRecipes();
    }

    void reload() {
        stopLoading();
        int load = loadVersion;
        catalog = null;
        removedIds = null;

        if (repository == null || reports == null) {
            state.setValue(new State(Status.NOT_CONFIGURED, List.of()));
            return;
        }

        state.setValue(new State(Status.LOADING, List.of()));
        catalogListener = repository.observeRecipes(new FirebaseRecipeCatalogRepository.Observer<List<Recipe>>() {
            @Override
            public void onData(List<Recipe> recipes, boolean cached) {
                if (load == loadVersion) {
                    catalog = recipes;
                    fromCache = cached;
                    matchRecipes();
                }
            }

            @Override
            public void onError(Exception error) {
                showError(load, error);
            }
        });
        stopModeration = reports.observeRemovedRecipeIds(ids -> {
            if (load == loadVersion) {
                removedIds = ids;
                matchRecipes();
            }
        }, error -> showError(load, error));
    }

    private void matchRecipes() {
        if (catalog == null || removedIds == null) {
            return;
        }

        int version = ++matchVersion;
        List<Recipe> recipes = catalog;
        Set<String> hidden = removedIds;
        String needle = query;
        RecipeSearchFilters currentFilters = filters;
        Status status = fromCache
                ? (recipes.isEmpty() ? Status.NO_CACHE : Status.CACHED)
                : Status.READY;

        matcher.execute(() -> {
            List<Recipe> matches = new ArrayList<>();
            for (Recipe recipe : recipes) {
                if (!hidden.contains(recipe.getId())
                        && recipe.getTitle().toLowerCase(Locale.ROOT).contains(needle)
                        && currentFilters.matches(recipe)) {
                    matches.add(recipe);
                }
            }
            matches.sort(TITLE_ORDER);
            mainExecutor.execute(() -> {
                if (matchVersion == version) {
                    state.setValue(new State(status, List.copyOf(matches)));
                }
            });
        });
    }

    private void showError(int load, Exception error) {
        if (load == loadVersion) {
            Log.w(TAG, "Could not load recipe search", error);
            stopLoading();
            catalog = null;
            removedIds = null;
            state.setValue(new State(Status.ERROR, List.of()));
        }
    }

    private void stopLoading() {
        loadVersion++;
        matchVersion++;
        if (catalogListener != null) {
            catalogListener.remove();
            catalogListener = null;
        }
        if (stopModeration != null) {
            stopModeration.run();
            stopModeration = null;
        }
    }

    @Override
    protected void onCleared() {
        stopLoading();
        matcher.shutdownNow();
    }
}
