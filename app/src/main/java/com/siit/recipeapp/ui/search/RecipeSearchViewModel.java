package com.siit.recipeapp.ui.search;

import android.app.Application;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.SavedStateHandle;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeCatalogRepository;
import com.siit.recipeapp.data.repository.room.RoomPantryRepository;
import com.siit.recipeapp.data.repository.room.RoomProductRepository;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability.MissingIngredient;
import com.siit.recipeapp.domain.report.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// S2 Prati katalog i racuna rezultate pretrage prema aktivnim filterima
public final class RecipeSearchViewModel extends AndroidViewModel {
    private static final String TAG = "RecipeSearch";
    private static final String FILTERS = "filters";
    private static final String FILTER_DRAFT = "filter_draft";
    private static final String INGREDIENT_FILTER = "ingredient_filter";
    private static final Comparator<RecipeSearchResult> RESULT_ORDER =
            Comparator.comparingInt(RecipeSearchResult::missingCount)
                    .thenComparing(result -> result.recipe.getTitle(), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(result -> result.recipe.getId());

    enum Status {
        LOADING, READY, CACHED, NO_CACHE, ERROR, NOT_CONFIGURED
    }

    static final class State {
        final Status status;
        final List<RecipeSearchResult> results;

        State(Status status, List<RecipeSearchResult> results) {
            this.status = status;
            this.results = results;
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
    private RecipeSearchIngredientFilter ingredientFilter;

    private final FirebaseAuth auth;
    private final FirebaseAuth.AuthStateListener authListener = firebase -> refreshPantry();
    private LiveData<List<PantryItem>> pantrySource;
    private LiveData<List<Product>> productSource;
    private final Observer<List<PantryItem>> pantryObserver = this::onPantryChanged;
    private final Observer<List<Product>> productObserver = this::onProductsChanged;
    private List<PantryItem> pantry;
    private Map<String, Product> products;

    public RecipeSearchViewModel(@NonNull Application application, @NonNull SavedStateHandle savedState) {
        super(application);
        this.savedState = savedState;
        filters = new RecipeSearchFilters(filterValues());
        ingredientFilter = new RecipeSearchIngredientFilter(ingredientFilterValues());
        mainExecutor = ContextCompat.getMainExecutor(application);
        repository = FirebaseRecipeCatalogRepository.createIfConfigured(application);
        reports = ReportUi.serviceIfConfigured(application);
        auth = FirebaseApp.getApps(application).isEmpty() ? null : FirebaseAuth.getInstance();
        if (auth != null) {
            auth.addAuthStateListener(authListener);
        }
        refreshPantry();
        reload();
    }

    LiveData<State> state() {
        return state;
    }

    // ===== Upit i filteri =====

    void setQuery(String input) {
        String normalized = input.trim().toLowerCase(Locale.ROOT);
        if (!query.equals(normalized)) {
            query = normalized;
            matchRecipes();
        }
    }

    private Bundle filterValues() {
        Bundle values = savedState.get(FILTERS);
        return values == null ? new Bundle() : new Bundle(values);
    }

    Bundle filterDraftValues() {
        Bundle draft = savedState.get(FILTER_DRAFT);
        return draft == null ? filterValues() : new Bundle(draft);
    }

    void saveFilterDraft(Bundle values) {
        savedState.set(FILTER_DRAFT, new Bundle(values));
    }

    boolean hasFilters() {
        return filters.isActive();
    }

    void applyFilters(Bundle values) {
        savedState.remove(FILTER_DRAFT);
        savedState.set(FILTERS, new Bundle(values));
        filters = new RecipeSearchFilters(values);
        if (values.isEmpty()) {
            applyIngredientFilter(new Bundle());
        } else {
            matchRecipes();
        }
    }

    Bundle ingredientFilterValues() {
        Bundle values = savedState.get(INGREDIENT_FILTER);
        return values == null ? new Bundle() : new Bundle(values);
    }

    void applyIngredientFilter(Bundle values) {
        String previousOwner = ingredientFilter.ownerId;
        saveIngredientFilter(values);
        if (!Objects.equals(previousOwner, ingredientFilter.ownerId)) {
            stopPantryObservation();
        }
        if (ingredientFilter.usesPantry()) {
            refreshPantry();
        } else {
            matchRecipes();
        }
    }

    boolean hasIngredientFilter() {
        return ingredientFilter.enabled;
    }

    private void saveIngredientFilter(Bundle values) {
        ingredientFilter = new RecipeSearchIngredientFilter(values);
        savedState.set(INGREDIENT_FILTER, new Bundle(values));
    }

    // ===== Pracenje ostave =====

    void refreshPantry() {
        if (!ingredientFilter.usesPantry()) {
            return;
        }
        String owner = UserDataSession.currentOwnerId(getApplication());
        if (!Objects.equals(owner, ingredientFilter.ownerId)) {
            stopPantryObservation();
            saveIngredientFilter(new Bundle());
        } else if (pantrySource == null) {
            startPantryObservation();
        }
        prunePantrySelection();
        matchRecipes();
    }

    private void startPantryObservation() {
        RecipeDatabase database = RecipeDatabase.getInstance(getApplication());
        pantrySource = new RoomPantryRepository(database, getApplication()).observeItems();
        productSource = new RoomProductRepository(database).observeProducts();
        pantrySource.observeForever(pantryObserver);
        productSource.observeForever(productObserver);
    }

    private void onPantryChanged(List<PantryItem> items) {
        pantry = items;
        prunePantrySelection();
        matchRecipes();
    }

    private void onProductsChanged(List<Product> values) {
        Map<String, Product> byId = new HashMap<>();
        for (Product product : values) {
            byId.put(product.getId(), product);
        }
        products = byId;
        matchRecipes();
    }

    private void prunePantrySelection() {
        if (pantry == null || ingredientFilter.selectedIds.isEmpty()) {
            return;
        }
        LocalDate today = LocalDate.now();
        Set<String> selected = new HashSet<>();
        for (PantryItem item : pantry) {
            if (ingredientFilter.selectedIds.contains(item.getId())
                    && !RecipeIngredientAvailability.isExpired(item, today)) {
                selected.add(item.getId());
            }
        }
        if (!selected.equals(ingredientFilter.selectedIds)) {
            saveIngredientFilter(RecipeSearchIngredientFilter.values(
                    ingredientFilter.ownerId, selected, ingredientFilter.maxMissing));
        }
    }

    private void stopPantryObservation() {
        if (pantrySource != null) {
            pantrySource.removeObserver(pantryObserver);
            pantrySource = null;
        }
        if (productSource != null) {
            productSource.removeObserver(productObserver);
            productSource = null;
        }
        pantry = null;
        products = null;
    }

    // ===== Ucitavanje kataloga i moderacije =====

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

    // ===== Matchovanje recepata =====

    private void matchRecipes() {
        if (catalog == null || removedIds == null) {
            return;
        }

        int version = ++matchVersion;
        RecipeSearchIngredientFilter selection = ingredientFilter;
        if (selection.usesPantry() && (pantry == null || products == null)) {
            state.setValue(new State(Status.LOADING, List.of()));
            return;
        }
        List<PantryItem> currentPantry = pantry;
        Map<String, Product> currentProducts = products;
        LocalDate today = LocalDate.now();
        List<Recipe> recipes = catalog;
        Set<String> hidden = removedIds;
        String needle = query;
        RecipeSearchFilters currentFilters = filters;
        Status status = fromCache
                ? (recipes.isEmpty() ? Status.NO_CACHE : Status.CACHED)
                : Status.READY;

        matcher.execute(() -> {
            RecipeIngredientAvailability availability = null;
            if (selection.usesPantry()) {
                availability = RecipeIngredientAvailability.pantry(currentPantry, currentProducts,
                        selection.selectedIds, today);
            } else if (selection.enabled) {
                availability = RecipeIngredientAvailability.manual(selection.selectedIds);
            }
            List<RecipeSearchResult> matches = new ArrayList<>();
            for (Recipe recipe : recipes) {
                if (hidden.contains(recipe.getId())
                        || !recipe.getTitle().toLowerCase(Locale.ROOT).contains(needle)
                        || !currentFilters.matches(recipe)) {
                    continue;
                }
                if (availability == null) {
                    matches.add(new RecipeSearchResult(recipe, null));
                    continue;
                }
                List<MissingIngredient> missing = availability.findMissing(recipe.getIngredients());
                if (missing != null && missing.size() <= selection.maxMissing) {
                    matches.add(new RecipeSearchResult(recipe, missing));
                }
            }
            matches.sort(RESULT_ORDER);
            mainExecutor.execute(() -> {
                if (matchVersion == version) {
                    state.setValue(new State(status, List.copyOf(matches)));
                }
            });
        });
    }

    // ===== Greske i prekid ucitavanja =====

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
        if (auth != null) {
            auth.removeAuthStateListener(authListener);
        }
        stopPantryObservation();
        stopLoading();
        matcher.shutdownNow();
    }
}
