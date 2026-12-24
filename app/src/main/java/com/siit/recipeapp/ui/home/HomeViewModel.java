package com.siit.recipeapp.ui.home;

import android.app.Application;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.repository.room.RoomPantryRepository;
import com.siit.recipeapp.domain.service.PantryService;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseHomePopularityRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeCatalogRepository;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeHistoryRepository;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.repository.room.RoomProductRepository;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability.MissingIngredient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class HomeViewModel extends AndroidViewModel {

    private static final String TAG = "HomeViewModel";
    private static final Comparator<Recipe> NEWEST_FIRST =
            Comparator.comparing(Recipe::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Recipe::getId);

    enum Status {LOADING, READY, CACHED, NO_CACHE, ERROR, NOT_CONFIGURED}

    static final class State {
        final Status status;
        final List<Recipe> recipes;
        final Set<String> removedIds;

        State(Status status, List<Recipe> recipes, Set<String> removedIds) {
            this.status = status;
            this.recipes = recipes;
            this.removedIds = removedIds;
        }
    }
    private final MediatorLiveData<State> state = new MediatorLiveData<>();

    private final FirebaseRecipeCatalogRepository repository;
    private final FirebaseHomePopularityRepository popularity;
    private final ReportService reportService;

    private ListenerRegistration catalogListener;
    private ListenerRegistration historyListener;
    private LiveData<List<PantryItem>> pantrySource;
    private LiveData<List<Product>> productSource;

    private List<PantryItem> pantryItems;
    private Map<String, Product> products;
    private String pantryOwnerId;

    private final ExecutorService pantryMatcher = Executors.newSingleThreadExecutor();

    private int pantryMatchVersion;
    private Map<String, Long> recipeHistory;
    private boolean historyFromCache;
    private Runnable stopModerationListener;

    private List<Recipe> catalog;
    private Set<String> removedIds;
    private boolean fromCache;
    private boolean active;
    private int currentMode = -1;
    private int requestVersion;
    private int rankingVersion;

    public HomeViewModel(@NonNull Application application) {
        super(application);

        repository = FirebaseRecipeCatalogRepository.createIfConfigured(application);
        popularity = repository == null ? null : new FirebaseHomePopularityRepository();
        reportService = ReportUi.serviceIfConfigured(application);
    }

    LiveData<State> state() {
        return state;
    }

    static boolean usesCatalog(int mode) {
        return mode == HomePreviewData.NEWEST
                || mode == HomePreviewData.POPULAR
                || mode == HomePreviewData.VIEWED
                || mode == HomePreviewData.COOKED
                || mode == HomePreviewData.CAN_MAKE;
    }

    private static boolean isHistoryMode(int mode) {
        return mode == HomePreviewData.VIEWED || mode == HomePreviewData.COOKED;
    }

    void start(int mode) {
        if (active && currentMode == mode) {
            return;
        }

        stop();

        currentMode = mode;
        String ownerId = UserDataSession.currentOwnerId(getApplication());

        boolean requiresAccount = mode == HomePreviewData.POPULAR || HomePreviewData.isPersonalMode(mode);

        if (requiresAccount && ownerId == null) {
            state.setValue(new State(Status.READY, List.of(), Set.of()));
            return;
        }
        active = true;
        boolean includeCatalog = usesCatalog(mode);

        int request = requestVersion;

        catalog = null;
        removedIds = null;
        fromCache = false;
        recipeHistory = null;
        historyFromCache = false;
        pantryItems = null;
        products = null;
        pantryOwnerId = null;

        if (reportService == null || (includeCatalog && repository == null)) {
            state.setValue(new State(Status.NOT_CONFIGURED, List.of(), Set.of()));
            return;
        }

        state.setValue(new State(Status.LOADING, List.of(), Set.of()));
        stopModerationListener =
                reportService.observeRemovedRecipeIds(
                        ids -> {
                            if (!isCurrent(request) || ids.equals(removedIds)) {
                                return;
                            }
                            removedIds = Set.copyOf(ids);
                            publishState();
                        },
                        error -> handleError(request, error)
                );

        if (!includeCatalog) {
            return;
        }

        if (isHistoryMode(mode)) {
            observeHistory(ownerId, request);
        }

        if (mode == HomePreviewData.CAN_MAKE) {
            observePantry(ownerId, request);
        }

        catalogListener = repository.observeRecipes(
                new FirebaseRecipeCatalogRepository.Observer<List<Recipe>>() {
                    @Override
                    public void onData(List<Recipe> recipes, boolean cached) {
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
    private void observeHistory(String ownerId, int request) {

        FirebaseRecipeHistoryRepository historyRepository = new FirebaseRecipeHistoryRepository(ownerId);

        FirebaseRecipeHistoryRepository.Observer observer =
                new FirebaseRecipeHistoryRepository.Observer() {

                    @Override
                    public void onData(Map<String, Long> history, boolean cached) {
                        if (!isCurrent(request) || !ownerId.equals(
                                UserDataSession.currentOwnerId(getApplication()))) {
                            return;
                        }

                        recipeHistory = history;
                        historyFromCache = cached;

                        publishState();
                    }

                    @Override
                    public void onError(Exception error) {
                        handleError(request, error);
                    }
                };

        if (currentMode == HomePreviewData.COOKED) {
            historyListener = historyRepository.observeRecentlyCooked(observer);
        } else {
            historyListener = historyRepository.observeRecentlyViewed(observer);
        }
    }

    private void observePantry(String ownerId, int request) {
        if (ownerId == null) {
            return;
        }

        pantryOwnerId = ownerId;

        RecipeDatabase database = RecipeDatabase.getInstance(getApplication());
        RoomPantryRepository pantryRepository = new RoomPantryRepository(database, getApplication());
        RoomProductRepository productRepository = new RoomProductRepository(database);
        PantryService pantryService = new PantryService(pantryRepository);

        pantrySource = pantryService.observeItems();
        productSource = productRepository.observeProducts();

        state.addSource(pantrySource, items -> {
            if (!isCurrent(request) || !ownerId.equals(UserDataSession.currentOwnerId(getApplication()))) {
                return;
            }

            pantryItems = items == null ? List.of() : List.copyOf(items);

            publishState();
        });

        state.addSource(productSource, values -> {
            if (!isCurrent(request) || !ownerId.equals(UserDataSession.currentOwnerId(getApplication()))) {
                return;
            }

            Map<String, Product> byId = new HashMap<>();

            if (values != null) {
                for (Product product : values) {
                    byId.put(product.getId(), product);
                }
            }

            products = byId;
            publishState();
        });
    }

    private void publishState() {
        if (removedIds == null) {
            return;
        }
        if (!usesCatalog(currentMode)) {
            state.setValue(new State(
                    Status.READY,
                    List.of(),
                    removedIds));
            return;
        }
        if (catalog == null) {
            return;
        }
        List<Recipe> visibleRecipes = new ArrayList<>();
        for (Recipe recipe : catalog) {

            if (!removedIds.contains(recipe.getId())) {
                visibleRecipes.add(recipe);
            }
        }

        if (currentMode == HomePreviewData.POPULAR) {
            loadPopularRecipes(visibleRecipes);
            return;
        }

        if (isHistoryMode(currentMode)) {
            publishHistoryRecipes(visibleRecipes);
            return;
        }

        if (currentMode == HomePreviewData.CAN_MAKE) {
            publishCanMakeRecipes(visibleRecipes);
            return;
        }

        visibleRecipes.sort(NEWEST_FIRST);
        Status status;

        if (fromCache) {
            status = visibleRecipes.isEmpty() ? Status.NO_CACHE : Status.CACHED;

        } else {
            status = Status.READY;
        }
        state.setValue(new State(status, List.copyOf(visibleRecipes), removedIds));
    }

    private void publishCanMakeRecipes(List<Recipe> recipes) {
        if (pantryItems == null || products == null || pantryOwnerId == null) {
            return;
        }

        if (!pantryOwnerId.equals(UserDataSession.currentOwnerId(getApplication()))) {
            state.setValue(new State(Status.READY, List.of(), Set.of()));
            return;
        }

        int request = requestVersion;
        int version = ++pantryMatchVersion;

        String ownerId = pantryOwnerId;
        List<PantryItem> currentPantry = pantryItems;
        Map<String, Product> currentProducts = products;
        LocalDate today = LocalDate.now();

        Status status;

        if (fromCache) {
            status = recipes.isEmpty() ? Status.NO_CACHE : Status.CACHED;
        } else {
            status = Status.READY;
        }

        pantryMatcher.execute(() -> {
            try {
                Set<String> selectedIds = new HashSet<>();

                for (PantryItem item : currentPantry) {
                    selectedIds.add(item.getId());
                }

                RecipeIngredientAvailability availability =
                        RecipeIngredientAvailability.pantry(
                                currentPantry,
                                currentProducts,
                                selectedIds,
                                today
                        );

                List<Recipe> matchingRecipes = new ArrayList<>();

                for (Recipe recipe : recipes) {
                    if (recipe.getIngredients() == null) {
                        continue;
                    }

                    List<MissingIngredient> missing = availability.findMissing(recipe.getIngredients());

                    if (missing != null && missing.isEmpty()) {
                        matchingRecipes.add(recipe);
                    }
                }

                matchingRecipes.sort(NEWEST_FIRST);
                List<Recipe> result = List.copyOf(matchingRecipes);

                getApplication().getMainExecutor().execute(() -> {
                    if (!isCurrent(request)
                            || version != pantryMatchVersion
                            || !ownerId.equals(
                            UserDataSession.currentOwnerId(getApplication()))) {
                        return;
                    }

                    state.setValue(new State(status, result, removedIds
                    ));
                });

            } catch (RuntimeException error) {
                getApplication().getMainExecutor().execute(() -> {
                    if (version == pantryMatchVersion) {
                        handleError(request, error);
                    }
                });
            }
        });
    }

    private void publishHistoryRecipes(List<Recipe> recipes) {

        if (recipeHistory == null) {
            return;
        }
        boolean viewed = currentMode == HomePreviewData.VIEWED;
        long cutoff = viewed
                ? System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7)
                : Long.MIN_VALUE;

        List<Recipe> historyRecipes = new ArrayList<>();

        for (Recipe recipe : recipes) {
            Long timestamp = recipeHistory.get(recipe.getId());
            if (timestamp != null && timestamp >= cutoff) {
                historyRecipes.add(recipe);
            }
        }

        historyRecipes.sort(
                Comparator.comparingLong(
                                (Recipe recipe) -> recipeHistory.get(recipe.getId())
                        )
                        .reversed()
                        .thenComparing(Recipe::getId)
        );

        boolean cached = fromCache || historyFromCache;
        Status status;

        if (cached) {
            status = historyRecipes.isEmpty() ? Status.NO_CACHE : Status.CACHED;
        } else {
            status = Status.READY;
        }

        state.setValue(new State(status, List.copyOf(historyRecipes), removedIds
        ));
    }

    private void loadPopularRecipes(List<Recipe> recipes) {
        int request = requestVersion;
        int ranking = ++rankingVersion;
        if (fromCache) {
            state.setValue(new State(Status.NO_CACHE, List.of(), removedIds));
            return;
        }
        if (recipes.isEmpty()) {
            state.setValue(new State(Status.READY, List.of(), removedIds));
            return;
        }

        state.setValue(new State(Status.LOADING, List.of(), removedIds));
        popularity.loadMonthlyAverages(recipes)
                .addOnSuccessListener(averages -> {
                    if (isCurrent(request) && ranking == rankingVersion) {
                        state.setValue(new State(Status.READY, rankPopular(recipes, averages), removedIds));
                    }
                })
                .addOnFailureListener(error -> {
                    if (ranking == rankingVersion) {
                        handleError(request, error);
                    }
                });
    }

    static List<Recipe> rankPopular(List<Recipe> recipes, Map<String, Double> averages) {
        List<Recipe> ranked = new ArrayList<>();
        for (Recipe recipe : recipes) {
            if (averages.containsKey(recipe.getId())) {
                ranked.add(recipe);
            }
        }
        ranked.sort(Comparator.comparingDouble((Recipe recipe) -> averages.get(recipe.getId()))
                .reversed()
                .thenComparing(NEWEST_FIRST));
        return List.copyOf(ranked);
    }

    void retry() {
        stop();
        start(currentMode);
    }

    private boolean isCurrent(int request) {
        return active && requestVersion == request;
    }

    private void handleError(int request, Exception error) {
        if (!isCurrent(request)) {
            return;
        }
        Log.e(TAG, "Could not load home recipes", error);
        stop();

        state.setValue(new State(Status.ERROR, List.of(), Set.of()));
    }

    void stop() {
        active = false;
        requestVersion++;
        pantryMatchVersion++;

        if (catalogListener != null) {
            catalogListener.remove();
            catalogListener = null;
        }

        if (historyListener != null) {
            historyListener.remove();
            historyListener = null;
        }

        recipeHistory = null;

        if (pantrySource != null) {
            state.removeSource(pantrySource);
            pantrySource = null;
        }

        if (productSource != null) {
            state.removeSource(productSource);
            productSource = null;
        }

        pantryItems = null;
        products = null;
        pantryOwnerId = null;

        if (stopModerationListener != null) {
            stopModerationListener.run();
            stopModerationListener = null;
        }
    }

    @Override
    protected void onCleared() {
        stop();
        pantryMatcher.shutdown();
        super.onCleared();
    }
}
