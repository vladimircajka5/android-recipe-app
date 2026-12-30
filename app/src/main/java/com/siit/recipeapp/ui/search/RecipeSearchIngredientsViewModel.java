package com.siit.recipeapp.ui.search;

import android.app.Application;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.SavedStateHandle;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.siit.recipeapp.data.local.LocalDataSeeder;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.room.RoomIngredientRepository;
import com.siit.recipeapp.data.repository.room.RoomPantryRepository;
import com.siit.recipeapp.data.repository.room.RoomProductRepository;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;

// S2 Cuva draft izbora i ucitava namirnice i proizvode za picker
public final class RecipeSearchIngredientsViewModel extends AndroidViewModel {
    static final String START_IN_PANTRY = "start_in_pantry";
    static final String FILTER = "ingredient_filter";
    private static final String TAG = "SearchIngredientPicker";
    private static final String PANTRY_MODE = "pantry_mode";
    private static final String MANUAL_IDS = "manual_ids";
    private static final String PANTRY_IDS = "pantry_ids";
    private static final String PANTRY_OWNER = "pantry_owner";
    private static final String MAX_MISSING = "max_missing_text";

    static final class State {
        final boolean pantryMode;
        final boolean hasPantryOwner;
        final boolean catalogFailed;
        final boolean canApply;
        final List<Ingredient> ingredients;
        final List<PantryItem> pantry;
        final Map<String, Ingredient> ingredientsById;
        final Map<String, Product> products;

        State(boolean pantryMode, boolean hasPantryOwner, boolean catalogFailed,
              List<Ingredient> ingredients, List<PantryItem> pantry,
              Map<String, Ingredient> ingredientsById, Map<String, Product> products) {
            this.pantryMode = pantryMode;
            this.hasPantryOwner = hasPantryOwner;
            this.catalogFailed = catalogFailed;
            canApply = ingredients != null && !catalogFailed
                    && (!pantryMode || (hasPantryOwner && pantry != null && products != null));
            this.ingredients = ingredients == null ? List.of() : ingredients;
            this.pantry = pantry == null ? List.of() : pantry;
            this.ingredientsById = ingredientsById;
            this.products = products == null ? Map.of() : products;
        }
    }

    private final SavedStateHandle savedState;
    private final RecipeDatabase database;
    private final Executor mainExecutor;
    private final FirebaseAuth auth;
    private final FirebaseAuth.AuthStateListener authListener = firebase -> onSessionChanged();
    private final MediatorLiveData<State> state = new MediatorLiveData<>();
    private final Set<String> manualIds;
    private final Set<String> pantryIds;

    private boolean pantryMode;
    private String pantryOwner;
    private LiveData<List<PantryItem>> pantrySource;
    private List<PantryItem> pantry;
    private List<Ingredient> ingredients;
    private Map<String, Ingredient> ingredientsById = Map.of();
    private Map<String, Product> products;
    private boolean catalogFailed;
    private boolean observingSession;
    private boolean cleared;

    public RecipeSearchIngredientsViewModel(@NonNull Application application, @NonNull SavedStateHandle savedState) {
        super(application);
        this.savedState = savedState;
        Bundle values = savedState.get(FILTER);
        RecipeSearchIngredientFilter initialFilter = new RecipeSearchIngredientFilter(values == null ? new Bundle() : values);
        if (!savedState.contains(PANTRY_MODE)) {
            boolean startInPantry = Boolean.TRUE.equals(savedState.get(START_IN_PANTRY));
            savedState.set(PANTRY_MODE, initialFilter.usesPantry() || startInPantry);
            savedState.set(PANTRY_OWNER, initialFilter.ownerId);
            saveIds(initialFilter.usesPantry() ? PANTRY_IDS : MANUAL_IDS, initialFilter.selectedIds);
            savedState.set(MAX_MISSING, Integer.toString(initialFilter.maxMissing));
        }
        pantryMode = Boolean.TRUE.equals(savedState.get(PANTRY_MODE));
        pantryOwner = savedState.get(PANTRY_OWNER);
        manualIds = restoreIds(MANUAL_IDS);
        pantryIds = restoreIds(PANTRY_IDS);

        database = RecipeDatabase.getInstance(application);
        mainExecutor = ContextCompat.getMainExecutor(application);
        auth = FirebaseApp.getApps(application).isEmpty() ? null : FirebaseAuth.getInstance();
        state.addSource(new RoomProductRepository(database).observeProducts(), this::onProductsChanged);
        refreshPantry();
        loadCatalog();
    }

    LiveData<State> state() {
        return state;
    }

    State currentState() {
        return state.getValue();
    }

    // ===== Draft izbora =====

    String maximumMissingText() {
        return savedState.get(MAX_MISSING);
    }

    void setMaximumMissingText(String text) {
        savedState.set(MAX_MISSING, text);
    }

    void setPantryMode(boolean pantryMode) {
        if (this.pantryMode != pantryMode) {
            this.pantryMode = pantryMode;
            savedState.set(PANTRY_MODE, pantryMode);
            refreshPantry();
        }
    }

    boolean isSelected(String id) {
        return selectedIds().contains(id);
    }

    int selectedCount() {
        return selectedIds().size();
    }

    void setSelected(String id, boolean selected) {
        Set<String> ids = selectedIds();
        if (selected) {
            ids.add(id);
        } else {
            ids.remove(id);
        }
        saveIds(pantryMode ? PANTRY_IDS : MANUAL_IDS, ids);
    }

    void selectAllPantry() {
        if (pantryMode && currentState().canApply) {
            pantryIds.clear();
            pantryIds.addAll(usablePantryIds());
            saveIds(PANTRY_IDS, pantryIds);
            publishState();
        }
    }

    Bundle appliedFilter(int maximumMissing) {
        return RecipeSearchIngredientFilter.values(pantryMode ? pantryOwner : null, selectedIds(), maximumMissing);
    }

    private Set<String> selectedIds() {
        return pantryMode ? pantryIds : manualIds;
    }

    private Set<String> restoreIds(String key) {
        ArrayList<String> values = savedState.get(key);
        return values == null ? new HashSet<>() : new HashSet<>(values);
    }

    private void saveIds(String key, Set<String> ids) {
        savedState.set(key, new ArrayList<>(ids));
    }

    // ===== Sesija korisnika i stanje ostave =====

    void start() {
        refreshPantry();
        if (auth != null && !observingSession) {
            observingSession = true;
            auth.addAuthStateListener(authListener);
        }
    }

    void stop() {
        if (observingSession) {
            observingSession = false;
            auth.removeAuthStateListener(authListener);
        }
    }

    private void onSessionChanged() {
        if (observingSession) {
            refreshPantry();
        }
    }

    void refreshPantry() {
        String owner = UserDataSession.currentOwnerId(getApplication());
        if (!Objects.equals(owner, pantryOwner)) {
            if (pantrySource != null) {
                state.removeSource(pantrySource);
                pantrySource = null;
            }
            pantryOwner = owner;
            savedState.set(PANTRY_OWNER, owner);
            pantry = null;
            pantryIds.clear();
            saveIds(PANTRY_IDS, pantryIds);
        }
        if (owner != null && pantrySource == null) {
            pantrySource = new RoomPantryRepository(database, getApplication()).observeItems();
            state.addSource(pantrySource, items -> {
                pantry = items;
                reconcilePantrySelection();
            });
        }
        reconcilePantrySelection();
    }

    private void reconcilePantrySelection() {
        if (pantry != null && !pantryIds.isEmpty() && pantryIds.retainAll(usablePantryIds())) {
            saveIds(PANTRY_IDS, pantryIds);
        }
        publishState();
    }

    private Set<String> usablePantryIds() {
        LocalDate today = LocalDate.now();
        Set<String> ids = new HashSet<>();
        for (PantryItem item : pantry) {
            if (!RecipeIngredientAvailability.isExpired(item, today)) {
                ids.add(item.getId());
            }
        }
        return ids;
    }

    // ===== Ucitavanje kataloga =====

    void retryCatalog() {
        if (catalogFailed) {
            loadCatalog();
        }
    }

    private void loadCatalog() {
        catalogFailed = false;
        publishState();
        database.getTransactionExecutor().execute(() -> {
            try {
                LocalDataSeeder.seedIngredients(database);
            } catch (RuntimeException error) {
                Log.w(TAG, "Could not load ingredient catalog", error);
                mainExecutor.execute(() -> {
                    if (!cleared) {
                        catalogFailed = true;
                        publishState();
                    }
                });
                return;
            }
            mainExecutor.execute(() -> {
                if (!cleared) {
                    state.addSource(new RoomIngredientRepository(database).observeIngredients(), this::onCatalogChanged);
                }
            });
        });
    }

    private void onCatalogChanged(List<Ingredient> values) {
        Map<String, Ingredient> byId = new HashMap<>();
        List<Ingredient> predefined = new ArrayList<>();
        for (Ingredient ingredient : values) {
            byId.put(ingredient.getId(), ingredient);
            if (ingredient.getKind() == IngredientKind.GENERIC) {
                predefined.add(ingredient);
            }
        }
        predefined.sort(Comparator.comparing(Ingredient::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Ingredient::getId));
        ingredients = List.copyOf(predefined);
        ingredientsById = byId;
        publishState();
    }

    private void onProductsChanged(List<Product> values) {
        Map<String, Product> byId = new HashMap<>();
        for (Product product : values) {
            byId.put(product.getId(), product);
        }
        products = byId;
        publishState();
    }

    private void publishState() {
        state.setValue(new State(pantryMode, pantryOwner != null, catalogFailed, ingredients, pantry, ingredientsById, products));
    }

    @Override
    protected void onCleared() {
        cleared = true;
        stop();
    }
}
