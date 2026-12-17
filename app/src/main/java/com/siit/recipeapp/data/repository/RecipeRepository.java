package com.siit.recipeapp.data.repository;

import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.recipe.Recipe;

import java.util.List;

public interface RecipeRepository {

    // ===== Citanje =====

    List<Recipe> getOwnRecipes();

    Recipe findRecipe(String id);

    int countOwnRecipes();


    // ===== Posmatranje =====

    LiveData<List<Recipe>> observeOwnRecipes();


    // ===== Cuvanje =====

    void saveRecipe(Recipe recipe);


    // ===== Brisanje =====

    void deleteRecipe(String id);

}