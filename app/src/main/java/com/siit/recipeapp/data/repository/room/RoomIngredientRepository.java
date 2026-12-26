package com.siit.recipeapp.data.repository.room;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.siit.recipeapp.data.local.mapper.EntityMapper;
import com.siit.recipeapp.data.local.LocalDataSeeder;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.entity.IngredientEntity;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.repository.IngredientRepository;

import java.util.ArrayList;
import java.util.List;

public final class RoomIngredientRepository implements IngredientRepository {
    private final RecipeDatabase database;

    public RoomIngredientRepository(RecipeDatabase database) {
        this.database = database;
    }

    @Override
    public List<Ingredient> getIngredients() {
        LocalDataSeeder.seedIngredients(database);

        return mapIngredients(database.catalogDao().getIngredients());
    }

    public LiveData<List<Ingredient>> observeIngredients() {
        return Transformations.map(database.catalogDao().observeIngredients(), RoomIngredientRepository::mapIngredients);
    }

    private static List<Ingredient> mapIngredients(List<IngredientEntity> entities) {
        List<Ingredient> result = new ArrayList<>(entities.size());
        for (IngredientEntity ingredient : entities) {
            result.add(EntityMapper.ingredient(ingredient));
        }
        return result;
    }

    @Override
    public Ingredient findById(String ingredientId) {
        IngredientEntity ingredient = database.catalogDao().findIngredient(ingredientId);
        return ingredient == null ? null : EntityMapper.ingredient(ingredient);
    }

    @Override
    public void saveIngredient(Ingredient ingredient) {
        database.catalogDao().upsertIngredient(EntityMapper.ingredient(ingredient));
    }
}