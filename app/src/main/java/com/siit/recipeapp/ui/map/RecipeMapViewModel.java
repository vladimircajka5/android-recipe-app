package com.siit.recipeapp.ui.map;

import android.app.Application;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeCatalogRepository;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.domain.service.RecipeMapRatingService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class RecipeMapViewModel extends AndroidViewModel {

    private static final String TAG = "RecipeMapViewModel";

    enum Status {LOADING, READY, CACHED, NO_CACHE, ERROR, NOT_CONFIGURED}

    static final class State {
        final Status status;
        final List<RecipeMapEntry> entries;

        State(Status status, List<RecipeMapEntry> entries) {
            this.status = status;
            this.entries = entries;
        }
    }

    private final MutableLiveData<State> state =
            new MutableLiveData<>();

    private final FirebaseRecipeCatalogRepository repository;
    private final ReportService reportService;
    private final RecipeMapRatingService ratingService;

    private ListenerRegistration catalogListener;
    private Runnable stopModerationListener;

    private List<Recipe> catalog;
    private Set<String> removedRecipeIds;

    private boolean fromCache;
    private boolean active;
    private int requestVersion;

    public RecipeMapViewModel(@NonNull Application application) {
        super(application);

        repository = FirebaseRecipeCatalogRepository
                .createIfConfigured(application);

        reportService = ReportUi.serviceIfConfigured(application);
        ratingService = new RecipeMapRatingService(() -> UserDataSession.currentOwnerId(application));
    }

    LiveData<State> state() {
        return state;
    }
    RecipeMapRatingService ratings() { return ratingService; }
    void start() {
        if (active) {
            return;
        }

        if (repository == null || reportService == null) {
            state.setValue(new State(
                    Status.NOT_CONFIGURED,
                    List.of()
            ));
            return;
        }

        active = true;

        int request = ++requestVersion;

        catalog = null;
        removedRecipeIds = null;
        fromCache = false;

        state.setValue(new State(
                Status.LOADING,
                List.of()
        ));

        stopModerationListener =
                reportService.observeRemovedRecipeIds(
                        ids -> {
                            if (!isCurrent(request)
                                    || ids.equals(removedRecipeIds)) {
                                return;
                            }

                            removedRecipeIds = Set.copyOf(ids);

                            publishState();
                        },
                        error -> handleError(request, error)
                );

        catalogListener = repository.observeRecipes(
                new FirebaseRecipeCatalogRepository.Observer<List<Recipe>>() {

                    @Override
                    public void onData(
                            List<Recipe> recipes,
                            boolean cached) {

                        if (!isCurrent(request)) {
                            return;
                        }

                        catalog = recipes;
                        fromCache = cached;

                        publishState();
                    }

                    @Override
                    public void onError(Exception error) {
                        handleError(request, error);
                    }
                });
    }

    private void publishState() {
        if (catalog == null || removedRecipeIds == null) {
            return;
        }

        List<RecipeMapEntry> entries = new ArrayList<>();

        for (Recipe recipe : catalog) {
            if (removedRecipeIds.contains(recipe.getId())) {
                continue;
            }

            RecipeMapEntry entry = new RecipeMapEntry(recipe);

            if (entry.hasLocation(RecipeMapEntry.ORIGIN)
                    || entry.hasLocation(RecipeMapEntry.AUTHOR)) {
                entries.add(entry);
            }
        }

        entries.sort(Comparator.comparing(
                RecipeMapEntry::getTitle,
                String.CASE_INSENSITIVE_ORDER
        ));

        Status status;

        if (fromCache) {
            status = entries.isEmpty()
                    ? Status.NO_CACHE
                    : Status.CACHED;
        } else {
            status = Status.READY;
        }

        state.setValue(new State(
                status,
                List.copyOf(entries)
        ));
    }

    private boolean isCurrent(int request) {
        return active && request == requestVersion;
    }

    private void handleError(int request, Exception error) {
        if (!isCurrent(request)) {
            return;
        }

        Log.e(TAG, "Could not load map recipes", error);

        stop();

        state.setValue(new State(
                Status.ERROR,
                List.of()
        ));
    }

    void stop() {
        active = false;
        requestVersion++;

        ratingService.clear();

        if (catalogListener != null) {
            catalogListener.remove();
            catalogListener = null;
        }

        if (stopModerationListener != null) {
            stopModerationListener.run();
            stopModerationListener = null;
        }

        catalog = null;
        removedRecipeIds = null;
    }

    @Override
    protected void onCleared() {
        stop();
        super.onCleared();
    }
}