package com.siit.recipeapp.ui.recipe;

import android.app.Application;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import com.google.android.gms.tasks.Task;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.cooking.CookingSessionService;
import com.siit.recipeapp.domain.recipe.RecipeHistoryService;
import com.siit.recipeapp.domain.recipe.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

// S1 Upravlja stanjem detalja recepta i komunikacijom sa servisima.
public final class RecipeDetailViewModel extends AndroidViewModel {
    private static final String TAG = "RecipeDetail";
    private static final String STATE_VIEW_RECORDED = "recipe_view_recorded";
    private static final String STATE_COOKING_RECORDED = "recipe_cooking_recorded";

    // Svojstva

    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final MutableLiveData<DeleteResult> deleteResult = new MutableLiveData<>();
    private boolean deleting;

    private boolean started;
    private boolean cleared;
    private String savedOwner;
    private Object savedLoad;
    private Recipe publicRecipe;
    @StringRes private int publicRecipeNotice;
    @StringRes private int publicModerationNotice;

    // Veze

    private final SavedStateHandle savedState;
    private final ExecutorService roomReader = Executors.newSingleThreadExecutor();
    private final Executor mainExecutor;
    private Runnable publicRecipeListener;
    private Runnable stopModeration;


    // Constructor

    public RecipeDetailViewModel(@NonNull Application application, @NonNull SavedStateHandle savedState) {
        super(application);
        this.savedState = savedState;
        mainExecutor = ContextCompat.getMainExecutor(application);
    }

    public LiveData<State> state() {
        return state;
    }


    // ===== Ucitavanje =====

    public void load(@Nullable String savedId, @Nullable String publicId, @Nullable String previewId) {
        if (savedId != null) {
            String owner = UserDataSession.currentOwnerId(getApplication());
            if (!started || !Objects.equals(savedOwner, owner)) {
                started = true;
                savedOwner = owner;
                loadSavedRecipe(savedId, owner);
            }
            return;
        }

        if (started) return;

        started = true;
        if (publicId != null) {
            loadPublicRecipe(publicId);
        } else {
            loadPreviewRecipe(previewId);
        }
    }

    // Osvezavanje lokalnog recepta nakon povratka iz editora.
    public void refreshSaved(String recipeId) {
        String owner = UserDataSession.currentOwnerId(getApplication());
        started = true;
        savedOwner = owner;
        loadSavedRecipe(recipeId, owner);
    }

    private void loadSavedRecipe(String recipeId, @Nullable String owner) {
        Object request = new Object();
        savedLoad = request;
        if (owner == null) {
            publish(null, null, R.string.recipe_editor_unavailable);
            return;
        }
        publish(null, null, 0);

        roomReader.execute(() -> {
            Recipe recipe = findSavedRecipe(recipeId);
            mainExecutor.execute(() -> {
                if (cleared || savedLoad != request) {
                    return;
                }
                if (recipe == null || !owner.equals(UserDataSession.currentOwnerId(getApplication()))) {
                    publish(null, null, R.string.recipe_editor_unavailable);
                } else {
                    publish(recipe, null, 0);
                }
            });
        });
    }

    @Nullable
    private Recipe findSavedRecipe(String recipeId) {
        try {
            return getRecipeService().findRecipe(recipeId);
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not load saved recipe", error);
            return null;
        }
    }

    private void loadPreviewRecipe(@Nullable String recipeId) {
        RecipeSearchPreviewData.Recipe preview = RecipeSearchPreviewData.findRecipe(recipeId);
        if (preview == null) {
            publish(null, null, R.string.recipe_editor_unavailable);
            return;
        }
        publish(null, preview, 0);

        observePreviewModeration(preview); // S2
    }

    private void loadPublicRecipe(String recipeId) {
        ReportService reports = ReportUi.serviceIfConfigured(getApplication());
        if (reports == null) {
            publish(null, null, R.string.recipe_public_load_failed);
            return;
        }

        publicRecipeNotice = R.string.recipe_public_loading;
        publicModerationNotice = R.string.recipe_public_loading;
        publishPublicState();
        observePublicModeration(reports, recipeId); // S2

        publicRecipeListener = getRecipeService().observePublicRecipe(recipeId, (recipe, fromCache) -> {
            int notice = fromCache ? R.string.recipe_public_not_cached : R.string.recipe_public_unavailable;
            updatePublicRecipe(recipe, notice);
        }, error -> {
            Log.w(TAG, "Could not load public recipe", error);
            updatePublicRecipe(null, R.string.recipe_public_load_failed);
        });
    }

    private void updatePublicRecipe(@Nullable Recipe recipe, @StringRes int missingNotice) {
        if (cleared) return;

        publicRecipe = recipe;
        publicRecipeNotice = missingNotice;
        publishPublicState();
    }

    private void publishPublicState() {
        int notice = publicModerationNotice;
        if (publicRecipe == null && publicModerationNotice != R.string.report_recipe_removed) {
            notice = publicRecipeNotice;
        }
        publish(notice == 0 ? publicRecipe : null, null, notice);
    }

    private void publish(
            @Nullable Recipe recipe,
            @Nullable RecipeSearchPreviewData.Recipe preview,
            @StringRes int notice) {
        State current = state.getValue();
        if (current == null || current.recipe != recipe || current.preview != preview || current.notice != notice) {
            state.setValue(new State(recipe, preview, notice));
        }
    }


    // ===== Pristup receptima =====

    public RecipeService getRecipeService() {
        return AppRepositories.createRecipeService(getApplication());
    }

    public String getOwnerId() {
        return UserDataSession.currentOwnerId(getApplication());
    }

    public boolean hasUnknownAllergens(Recipe recipe) {
        return RecipeService.hasUnknownAllergens(recipe.getIngredients());
    }


    // ===== Omiljeni recepti =====

    public Runnable observeFavoriteIds(Consumer<Set<String>> onLoaded, Consumer<Exception> onError) {
        return getRecipeService().observeFavoriteIds(onLoaded, onError);
    }

    public Task<Void> setFavorite(String recipeId, boolean favorite) {
        return getRecipeService().setFavorite(recipeId, favorite);
    }


    // ===== Modifikacije =====

    public Runnable observeModifications(
            String recipeId,
            BiConsumer<List<Recipe>, Boolean> onLoaded,
            Consumer<Exception> onError) {
        return getRecipeService().observeModifications(recipeId, onLoaded, onError);
    }

    public Runnable observePublicRecipe(
            String recipeId,
            BiConsumer<Recipe, Boolean> onLoaded,
            Consumer<Exception> onError) {
        return getRecipeService().observePublicRecipe(recipeId, onLoaded, onError);
    }


    // ===== Brisanje =====

    public boolean isDeleting() {
        return deleting;
    }

    public LiveData<DeleteResult> deleteResult() {
        return deleteResult;
    }

    public void deleteRecipe(String recipeId) {
        if (deleting || cleared) return;
        deleting = true;
        RecipeService service = getRecipeService();

        roomReader.execute(() -> {
            DeleteResult result;
            try {
                service.deleteRecipe(recipeId);
                result = new DeleteResult(true, null);
            } catch (Exception error) {
                result = new DeleteResult(false, error.getMessage());
            }
            DeleteResult completed = result;
            mainExecutor.execute(() -> {
                deleting = false;
                if (!cleared) deleteResult.setValue(completed);
            });
        });
    }

    public void consumeDeleteResult() {
        deleteResult.setValue(null);
    }

    // S1 Ishod brisanja recepta.
    static final class DeleteResult {
        final boolean success;
        final String message;

        DeleteResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
    }


    @Override
    protected void onCleared() {
        cleared = true;
        if (publicRecipeListener != null) {
            publicRecipeListener.run();
        }
        if (stopModeration != null) {
            stopModeration.run();
        }
        // Vec zapoceto brisanje ne treba prekinuti napustanjem ekrana.
        roomReader.shutdown();
        super.onCleared();
    }


    // ===== Stanje prikaza =====

    // S1 Sadrzi recept ili poruku za prikaz detalja.
    public static final class State {
        @Nullable public final Recipe recipe;
        @Nullable final RecipeSearchPreviewData.Recipe preview;
        @StringRes public final int notice;

        State(@Nullable Recipe recipe, @Nullable RecipeSearchPreviewData.Recipe preview,
              @StringRes int notice) {
            this.recipe = recipe;
            this.preview = preview;
            this.notice = notice;
        }
    }


    // ===== S2 Report =====

    private void observePreviewModeration(RecipeSearchPreviewData.Recipe preview) {
        ReportService reports = ReportUi.serviceIfConfigured(getApplication());
        if (reports != null) {
            stopModeration = reports.observeRemovedRecipeIds(ids -> {
                if (!cleared) {
                    publish(null, preview, ids.contains(preview.id) ? R.string.report_recipe_removed : 0);
                }
            });
        }
    }

    private void observePublicModeration(ReportService reports, String recipeId) {
        stopModeration = reports.observeRemovedRecipeIds(ids -> {
            if (!cleared) {
                publicModerationNotice = ids.contains(recipeId) ? R.string.report_recipe_removed : 0;
                publishPublicState();
            }
        }, error -> {
            if (cleared) {
                return;
            }
            Log.w(TAG, "Could not load recipe moderation", error);
            if (publicModerationNotice != R.string.report_recipe_removed) {
                publicModerationNotice = R.string.recipe_public_load_failed;
                publishPublicState();
            }
        });
    }


    // ===== Rezim kuvanja =====

    public boolean hasCookingSession(String recipeId) {
        return new CookingSessionService(getApplication(), recipeId).exists();
    }


    // ===== S3 Istorija recepata =====

    public void recordView(Recipe recipe) {
        recordHistory(recipe, false);
    }

    public void recordCookingStart(Recipe recipe) {
        recordHistory(recipe, true);
    }

    private void recordHistory(Recipe recipe, boolean cooking) {
        if (cleared || recipe == null
                || recipe.getId() == null
                || recipe.getId().isBlank()) {
            return;
        }

        String ownerId = UserDataSession.currentOwnerId(getApplication());

        if (ownerId == null) {
            return;
        }

        String stateKey = cooking ? STATE_COOKING_RECORDED : STATE_VIEW_RECORDED;
        String recordKey = ownerId + ":" + recipe.getId();

        if (recordKey.equals(savedState.get(stateKey))) {
            return;
        }

        savedState.set(stateKey, recordKey);
        RecipeHistoryService historyService = new RecipeHistoryService(ownerId);

        if (cooking) {
            historyService.recordCookingStart(recipe.getId())
                    .addOnFailureListener(error -> {
                        if (recordKey.equals(savedState.get(stateKey))) {
                            savedState.remove(stateKey);
                        }

                        Log.w(TAG, "Could not save cooking history", error);
                    });

        } else {
            historyService.recordView(recipe.getId())
                    .addOnFailureListener(error -> {
                        if (recordKey.equals(savedState.get(stateKey))) {
                            savedState.remove(stateKey);
                        }

                        Log.w(TAG, "Could not save recipe view", error);
                    });
        }
    }
}
