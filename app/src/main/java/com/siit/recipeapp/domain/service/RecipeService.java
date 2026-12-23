package com.siit.recipeapp.domain.service;

import android.net.Uri;
import android.util.Log;

import androidx.lifecycle.LiveData;

import com.google.android.gms.tasks.Task;

import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.repository.RecipeRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseFavoriteRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseRecipePhotos;
import com.siit.recipeapp.domain.validation.RecipeValidator;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class RecipeService {

    // Veze

    private final RecipeRepository repository;
    private final SupabaseRecipePhotos photos;
    private final FirebaseFavoriteRepository favorites;


    // Constructor

    public RecipeService(RecipeRepository repository, SupabaseRecipePhotos photos,
                         FirebaseFavoriteRepository favorites) {
        this.repository = repository;
        this.photos = photos;
        this.favorites = favorites;
    }


    // ===== Citanje =====

    // Ucitavanje sopstvenih recepata
    public List<Recipe> getOwnRecipes() {
        return repository.getOwnRecipes();
    }

    // Pronalazenje recepta
    public Recipe findRecipe(String id) {
        return repository.findRecipe(id);
    }

    // Broj sopstvenih recepata
    public int countOwnRecipes() {
        return repository.countOwnRecipes();
    }


    // ===== Posmatranje =====

    // Pracenje promena sopstvenih recepata
    public LiveData<List<Recipe>> observeOwnRecipes() {
        return repository.observeOwnRecipes();
    }


    // ===== Omiljeni recepti =====

    public Runnable observeFavoriteIds(Consumer<Set<String>> onLoaded,
                                       Consumer<Exception> onError) {
        return favorites.observeFavoriteIds(onLoaded, onError);
    }

    public Runnable observeFavoriteRecipes(BiConsumer<List<Recipe>, Boolean> onLoaded,
                                           Consumer<Exception> onError) {
        return favorites.observeFavoriteRecipes(onLoaded, onError);
    }

    public Task<Void> setFavorite(String recipeId, boolean favorite) {
        return favorites.setFavorite(recipeId, favorite);
    }


    // ===== Alergeni =====

    // Odredjivanje alergena na osnovu sastojaka
    public List<Allergen> detectAllergens(List<RecipeIngredient> ingredients,
                                          List<Allergen> catalog) {

        List<Allergen> allergens = new ArrayList<>();

        for (RecipeIngredient ingredient : ingredients) {
            List<String> ids = ingredient.getIngredient().getAllergenIds();
            if (ids == null) {
                continue;
            }
            for (String id : ids) {
                Allergen allergen = findAllergen(id, catalog);
                if (!allergens.contains(allergen)) {
                    allergens.add(allergen);
                }
            }
        }
        return allergens;
    }

    public static boolean hasUnknownAllergens(List<RecipeIngredient> ingredients) {
        for (RecipeIngredient ingredient : ingredients) {
            if (ingredient.getIngredient().getAllergenIds() == null) {
                return true;
            }
        }
        return false;
    }

    private Allergen findAllergen(String id, List<Allergen> catalog) {
        for (Allergen allergen : catalog) {
            if (allergen.getId().equals(id)) {
                return allergen;
            }
        }
        throw new IllegalArgumentException("Allergen not found: " + id);
    }


    // ===== Fotografije =====

    // Postavljanje fotografije u udaljeno skladiste
    public String uploadPhoto(Uri source, String ownerId, String recipeId,
                              boolean stepPhoto) throws Exception {
        return photos.upload(source, ownerId, recipeId, stepPhoto);
    }

    // Brisanje fotografije iz udaljenog skladista
    public void deletePhoto(String photoUrl, String ownerId, String recipeId) throws Exception {
        photos.delete(photoUrl, ownerId, recipeId);
    }


    // ===== Cuvanje =====

    // Validacija, postavljanje novih fotografija i cuvanje recepta
    public void saveRecipe(Recipe recipe, List<Allergen> catalog) throws Exception {

        String error = RecipeValidator.getDraftValidationError(recipe);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }

        recipe.setAllergens(detectAllergens(recipe.getIngredients(), catalog));
        List<String> uploaded = new ArrayList<>();

        try {
            uploadRecipePhoto(recipe.getMainPhoto(), recipe, false, uploaded);
            for (MediaAsset photo : recipe.getAdditionalPhotos()) {
                uploadRecipePhoto(photo, recipe, false, uploaded);
            }
            for (RecipeStep step : recipe.getSteps()) {
                for (MediaAsset photo : step.getPhotos()) {
                    uploadRecipePhoto(photo, recipe, true, uploaded);
                }
            }

            error = RecipeValidator.getValidationError(recipe);
            if (error != null) {
                throw new IllegalArgumentException(error);
            }

            repository.saveRecipe(recipe);
        } catch (Exception failure) {
            // Ako cuvanje ne uspe, uklanjamo samo novopostavljene fotografije.
            for (String url : uploaded) {
                try {
                    deletePhoto(url, recipe.getAuthorId(), recipe.getId());
                } catch (Exception cleanupError) {
                    Log.w("RecipePhotos", "Could not remove uploaded photo", cleanupError);
                }
            }
            throw failure;
        }
    }

    private void uploadRecipePhoto(MediaAsset photo, Recipe recipe, boolean stepPhoto,
                                   List<String> uploaded) throws Exception {
        Uri uri = Uri.parse(photo.getUri());
        if (!"content".equals(uri.getScheme())) return;

        String url = uploadPhoto(uri, recipe.getAuthorId(), recipe.getId(), stepPhoto);
        uploaded.add(url);
        photo.setUri(url);
    }


    // ===== Brisanje =====

    // Brisanje recepta
    public void deleteRecipe(String id) {

        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("Invalid recipe ID.");
        }

        repository.deleteRecipe(id);
    }

}
