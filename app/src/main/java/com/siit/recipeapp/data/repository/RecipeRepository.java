package com.siit.recipeapp.data.repository;

import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.recipe.Recipe;

import java.util.List;

// Definise pristup lokalno sacuvanim receptima.
public interface RecipeRepository {

    // ===== Citanje =====

    Recipe findRecipe(String id);


    // ===== Posmatranje =====

    LiveData<List<Recipe>> observeOwnRecipes();


    // ===== Cuvanje =====

    void saveRecipe(Recipe recipe);


    // ===== Brisanje =====

    void deleteRecipe(String id);

}
