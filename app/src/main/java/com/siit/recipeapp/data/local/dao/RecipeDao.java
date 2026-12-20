package com.siit.recipeapp.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.siit.recipeapp.data.local.entity.RecipeEntity;

import java.util.List;

@Dao
public interface RecipeDao {

    // ===== Citanje =====

    @Query("SELECT * FROM recipes " +
            "WHERE ownerId = :ownerId AND authorId = :ownerId " +
            "ORDER BY createdAt DESC")
    List<RecipeEntity> getOwnRecipes(String ownerId);

    @Query("SELECT * FROM recipes " +
            "WHERE ownerId = :ownerId AND id = :id LIMIT 1")
    RecipeEntity findRecipe(String ownerId, String id);

    @Query("SELECT COUNT(*) FROM recipes " +
            "WHERE ownerId = :ownerId AND authorId = :ownerId")
    int countOwnRecipes(String ownerId);


    // ===== Posmatranje =====

    @Query("SELECT * FROM recipes " +
            "WHERE ownerId = :ownerId AND authorId = :ownerId " +
            "ORDER BY createdAt DESC")
    LiveData<List<RecipeEntity>> observeOwnRecipes(String ownerId);


    // ===== Cuvanje =====

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertRecipe(RecipeEntity recipe);


    // ===== Brisanje =====

    @Query("DELETE FROM recipes " +
            "WHERE ownerId = :ownerId AND id = :id")
    void deleteLocalRecipe(String ownerId, String id);


    // ===== Sinhronizacija =====

    @Query("SELECT * FROM recipes " +
            "WHERE ownerId = :ownerId AND authorId = :ownerId " +
            "AND syncState = 'PENDING'")
    List<RecipeEntity> getPendingRecipes(String ownerId);

    @Query("UPDATE recipes SET syncState = 'SYNCED' " +
            "WHERE ownerId = :ownerId AND authorId = :ownerId " +
            "AND id = :id AND localRevision = :revision " +
            "AND syncState = 'PENDING'")
    int markSynced(String ownerId, String id, String revision);
}