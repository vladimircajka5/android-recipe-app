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

import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeCatalogRepository;
import com.siit.recipeapp.domain.service.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeHistoryRepository;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RecipeDetailViewModel extends AndroidViewModel {
    private static final String TAG = "RecipeDetail";
    private static final String STATE_VIEW_RECORDED = "recipe_view_recorded";
    private static final String STATE_COOKING_RECORDED = "recipe_cooking_recorded";
    private final SavedStateHandle savedState;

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

    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final ExecutorService roomReader = Executors.newSingleThreadExecutor();
    private final Executor mainExecutor;

    private boolean started;
    private boolean cleared;
    private String savedOwner;
    private Object savedLoad;
    private ListenerRegistration publicRecipeListener;
    private Runnable stopModeration;
    private Recipe publicRecipe;
    @StringRes private int publicRecipeNotice;
    @StringRes private int publicModerationNotice;

    public RecipeDetailViewModel(
            @NonNull Application application,
            @NonNull SavedStateHandle savedState
    ) {
        super(application);
        this.savedState = savedState;
        mainExecutor = ContextCompat.getMainExecutor(application);
    }

    public LiveData<State> state() {
        return state;
    }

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
        if (started) {
            return;
        }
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
            RecipeService service = AppRepositories.createRecipeService(getApplication());
            return service.findRecipe(recipeId);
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

        ReportService reports = ReportUi.serviceIfConfigured(getApplication());
        if (reports != null) {
            stopModeration = reports.observeRemovedRecipeIds(ids -> {
                if (!cleared) {
                    publish(null, preview, ids.contains(preview.id) ? R.string.report_recipe_removed : 0);
                }
            });
        }
    }

    private void loadPublicRecipe(String recipeId) {
        FirebaseRecipeCatalogRepository repository =
                FirebaseRecipeCatalogRepository.createIfConfigured(getApplication());
        ReportService reports = ReportUi.serviceIfConfigured(getApplication());
        if (repository == null || reports == null) {
            publish(null, null, R.string.recipe_public_load_failed);
            return;
        }

        publicRecipeNotice = R.string.recipe_public_loading;
        publicModerationNotice = R.string.recipe_public_loading;
        publishPublicState();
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

        publicRecipeListener = repository.observeRecipe(recipeId, new FirebaseRecipeCatalogRepository.Observer<Recipe>() {
            @Override
            public void onData(@Nullable Recipe recipe, boolean fromCache) {
                updatePublicRecipe(recipe, fromCache
                        ? R.string.recipe_public_not_cached : R.string.recipe_public_unavailable);
            }

            @Override
            public void onError(Exception error) {
                Log.w(TAG, "Could not load public recipe", error);
                updatePublicRecipe(null, R.string.recipe_public_load_failed);
            }
        });
    }

    private void updatePublicRecipe(@Nullable Recipe recipe, @StringRes int missingNotice) {
        if (cleared) {
            return;
        }
        publicRecipe = recipe;
        publicRecipeNotice = missingNotice;
        publishPublicState();
    }

    private void publishPublicState() {
        int notice = publicRecipe == null && publicModerationNotice != R.string.report_recipe_removed
                ? publicRecipeNotice : publicModerationNotice;
        publish(notice == 0 ? publicRecipe : null, null, notice);
    }

    private void publish(@Nullable Recipe recipe, @Nullable RecipeSearchPreviewData.Recipe preview,
                         @StringRes int notice) {
        State current = state.getValue();
        if (current == null || current.recipe != recipe || current.preview != preview || current.notice != notice) {
            state.setValue(new State(recipe, preview, notice));
        }
    }

    public void recordView(Recipe recipe) {
        recordHistory(recipe, false);
    }

    public void recordCookingStart(Recipe recipe) {
        recordHistory(recipe, true);
    }

    private void recordHistory(Recipe recipe, boolean cooking
    ) {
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
        FirebaseRecipeHistoryRepository historyRepository = new FirebaseRecipeHistoryRepository(ownerId);

        if (cooking) {
            historyRepository.recordCookingStart(recipe.getId())
                    .addOnFailureListener(error -> {
                        if (recordKey.equals(savedState.get(stateKey))) {
                            savedState.remove(stateKey);
                        }

                        Log.w(TAG, "Could not save cooking history", error);
                    });

        } else {
            historyRepository.recordView(recipe.getId())
                    .addOnFailureListener(error -> {
                        if (recordKey.equals(savedState.get(stateKey))) {
                            savedState.remove(stateKey);
                        }

                        Log.w(TAG, "Could not save recipe view", error);
                    });
        }
    }

    @Override
    protected void onCleared() {
        cleared = true;
        if (publicRecipeListener != null) {
            publicRecipeListener.remove();
        }
        if (stopModeration != null) {
            stopModeration.run();
        }
        roomReader.shutdownNow();
    }
}
