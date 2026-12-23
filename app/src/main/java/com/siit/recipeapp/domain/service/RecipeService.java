package com.siit.recipeapp.domain.service;

import android.net.Uri;

import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.repository.RecipeRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseRecipePhotos;
import com.siit.recipeapp.domain.validation.RecipeValidator;

import java.util.ArrayList;
import java.util.List;

public class RecipeService {

    // Veze

    private final RecipeRepository repository;
    private final SupabaseRecipePhotos photos;


    // Constructor

    public RecipeService(RecipeRepository repository, SupabaseRecipePhotos photos) {
        this.repository = repository;
        this.photos = photos;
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

    // Validacija i cuvanje recepta
    public void saveRecipe(Recipe recipe, List<Allergen> catalog) {

        String error = RecipeValidator.getValidationError(recipe);

        if (error != null) {
            throw new IllegalArgumentException(error);
        }

        recipe.setAllergens(detectAllergens(recipe.getIngredients(), catalog));
        repository.saveRecipe(recipe);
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
