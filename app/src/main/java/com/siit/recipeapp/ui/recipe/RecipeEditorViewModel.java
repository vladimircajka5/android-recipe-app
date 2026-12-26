package com.siit.recipeapp.ui.recipe;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.catalog.DietType;
import com.siit.recipeapp.data.model.catalog.DishType;
import com.siit.recipeapp.data.model.catalog.MealType;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.profile.ProfileService;
import com.siit.recipeapp.domain.recipe.RecipeService;
import com.siit.recipeapp.domain.recipe.RecipeValidator;
import com.siit.recipeapp.domain.service.CatalogService;
import com.siit.recipeapp.domain.service.IngredientService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// S1 Ucitava podatke editora i upravlja cuvanjem recepta.
public class RecipeEditorViewModel extends AndroidViewModel {

    // Svojstva

    private final MutableLiveData<EditorData> editorData = new MutableLiveData<>();
    private final MutableLiveData<SaveResult> saveResult = new MutableLiveData<>();
    private final MutableLiveData<List<DishType>> dishTypes = new MutableLiveData<>();
    private final MutableLiveData<List<MealType>> mealTypes = new MutableLiveData<>();
    private final MutableLiveData<List<DietType>> dietTypes = new MutableLiveData<>();
    private final MutableLiveData<List<Allergen>> allergens = new MutableLiveData<>();
    private final MutableLiveData<Boolean> catalogError = new MutableLiveData<>();
    private final MutableLiveData<Boolean> allergenError = new MutableLiveData<>();
    private Object loadRequest;
    private Object catalogRequest;
    private boolean saving;
    private boolean cleared;

    // Veze

    private final RecipeService recipeService;
    private final ProfileService profileService;
    private final CatalogService catalogService;
    private final IngredientService ingredientService;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Executor mainExecutor;


    // Constructor

    public RecipeEditorViewModel(@NonNull Application application) {
        super(application);
        recipeService = AppRepositories.createRecipeService(application);
        profileService = AppRepositories.createProfileService(application);
        catalogService = AppRepositories.createCatalogService(AppRepositories.createCatalogRepository());
        ingredientService = AppRepositories.createIngredientService(application);
        mainExecutor = ContextCompat.getMainExecutor(application);
    }


    // Getters

    public LiveData<EditorData> editorData() {
        return editorData;
    }

    public LiveData<SaveResult> saveResult() {
        return saveResult;
    }

    public boolean isSaving() {
        return saving;
    }


    // ===== Ucitavanje =====

    public void load(String recipeId, boolean modification, boolean savedSource) {
        stopLoading();
        Object request = new Object();
        loadRequest = request;

        // Room i udaljeno citanje se izvrsavaju izvan glavne niti.
        worker.execute(() -> {
            EditorData result = loadData(recipeId, modification, savedSource);
            mainExecutor.execute(() -> {
                if (!cleared && loadRequest == request) editorData.setValue(result);
            });
        });
    }

    private EditorData loadData(String recipeId, boolean modification, boolean savedSource) {
        try {
            Recipe recipe = null;
            if (recipeId != null) {
                recipe = modification && !savedSource
                        ? recipeService.findPublicRecipe(recipeId) : recipeService.findRecipe(recipeId);
            }

            // Samo vlasnik sme da menja postojeci recept.
            Profile author = profileService.getCurrentProfile();
            if (author == null || (recipeId != null && (recipe == null
                    || (!modification && !author.getUserId().equals(recipe.getAuthorId()))))) {
                throw new IllegalStateException();
            }

            return new EditorData(recipe, author, ingredientService.getIngredients(), false);
        } catch (Exception error) {
            return new EditorData(null, null, new ArrayList<>(), true);
        }
    }

    public void stopLoading() {
        loadRequest = null;
        editorData.setValue(null);
        catalogRequest = null;
        dishTypes.setValue(null);
        mealTypes.setValue(null);
        dietTypes.setValue(null);
        allergens.setValue(null);
        catalogError.setValue(null);
        allergenError.setValue(null);
    }


    // ===== Katalozi =====

    public LiveData<List<DishType>> dishTypes() {
        return dishTypes;
    }

    public LiveData<List<MealType>> mealTypes() {
        return mealTypes;
    }

    public LiveData<List<DietType>> dietTypes() {
        return dietTypes;
    }

    public LiveData<List<Allergen>> allergens() {
        return allergens;
    }

    public LiveData<Boolean> catalogError() {
        return catalogError;
    }

    public LiveData<Boolean> allergenError() {
        return allergenError;
    }

    public void loadCatalogs() {
        Object request = new Object();
        catalogRequest = request;

        catalogService.getDishTypes(values -> publishCatalog(request, dishTypes, values),
                error -> publishCatalog(request, catalogError, true));
        catalogService.getMealTypes(values -> publishCatalog(request, mealTypes, values),
                error -> publishCatalog(request, catalogError, true));
        catalogService.getDietTypes(values -> publishCatalog(request, dietTypes, values),
                error -> publishCatalog(request, catalogError, true));
        catalogService.getAllergens(values -> publishCatalog(request, allergens, values),
                error -> publishCatalog(request, allergenError, true));
    }

    private <T> void publishCatalog(Object request, MutableLiveData<T> target, T value) {
        if (!cleared && catalogRequest == request) target.setValue(value);
    }

    public List<Allergen> detectAllergens(List<RecipeIngredient> ingredients, List<Allergen> catalog) {
        return recipeService.detectAllergens(ingredients, catalog);
    }

    public boolean hasUnknownAllergens(List<RecipeIngredient> ingredients) {
        return RecipeService.hasUnknownAllergens(ingredients);
    }

    public boolean isIngredientValid(RecipeIngredient ingredient) {
        return RecipeValidator.isIngredientValid(ingredient);
    }


    // ===== Cuvanje =====

    public void saveRecipe(Recipe recipe, List<Allergen> allergens) {
        if (saving || cleared) return;
        saving = true;
        List<Allergen> catalog = new ArrayList<>(allergens);

        worker.execute(() -> {
            SaveResult result;
            try {
                recipeService.saveRecipe(recipe, catalog);
                result = new SaveResult(true, null);
            } catch (Exception error) {
                result = new SaveResult(false, error.getMessage());
            }

            SaveResult completed = result;
            mainExecutor.execute(() -> {
                saving = false;
                if (!cleared) saveResult.setValue(completed);
            });
        });
    }

    public void consumeSaveResult() {
        saveResult.setValue(null);
    }

    @Override
    protected void onCleared() {
        cleared = true;
        loadRequest = null;
        catalogRequest = null;
        // Vec zapoceto cuvanje treba da se zavrsi i nakon napustanja ekrana.
        worker.shutdown();
        super.onCleared();
    }


    // ===== Rezultati =====

    // S1 Podaci potrebni za popunjavanje editora.
    static final class EditorData {
        final Recipe recipe;
        final Profile author;
        final List<Ingredient> ingredients;
        final boolean failed;

        EditorData(Recipe recipe, Profile author, List<Ingredient> ingredients, boolean failed) {
            this.recipe = recipe;
            this.author = author;
            this.ingredients = ingredients;
            this.failed = failed;
        }
    }

    // S1 Ishod cuvanja recepta.
    static final class SaveResult {
        final boolean success;
        final String message;

        SaveResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
    }
}
