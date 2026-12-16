package com.siit.recipeapp.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity(
        tableName = "recipes",
        primaryKeys = {"ownerId", "id"}
)
public final class RecipeEntity {

    // Svojstva

    @NonNull
    public String id;

    @NonNull
    public String title;

    public String description;
    public String story;
    public int servings;
    public int preparationMinutes;

    @NonNull
    public LocalDateTime createdAt;

    public String modificationDescription;

    // Veze

    @NonNull
    public String ownerId;

    @NonNull
    public String authorId;

    @NonNull
    public String authorUsername;

    public String originalRecipeId;

    // Slozeni podaci recepta

    @NonNull
    public String detailsJson;

    // Sinhronizacija

    @NonNull
    public String syncState = "SYNCED";

    public long updatedAt;

    @NonNull
    @ColumnInfo(defaultValue = "''")
    public String localRevision = UUID.randomUUID().toString();

    // Constructor

    public RecipeEntity() {
    }
}