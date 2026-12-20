package com.siit.recipeapp.domain.service;

import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.RecipeRepository;
import com.siit.recipeapp.domain.validation.RecipeValidator;

import java.util.List;

public class RecipeService {

    // Veze

    private final RecipeRepository repository;


    // Constructor

    public RecipeService(RecipeRepository repository) {
        this.repository = repository;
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


    // ===== Cuvanje =====

    // Validacija i cuvanje recepta
    public void saveRecipe(Recipe recipe) {

        String error = RecipeValidator.getValidationError(recipe);

        if (error != null) {
            throw new IllegalArgumentException(error);
        }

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