package com.siit.recipeapp.data.repository;

import android.content.Context;

import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.repository.firebase.FirebaseCatalogRepository;
import com.siit.recipeapp.data.repository.room.RoomRecipeRepository;
import com.siit.recipeapp.data.repository.room.RoomProfileRepository;
import com.siit.recipeapp.domain.service.ProfileService;
import com.siit.recipeapp.domain.service.CatalogService;
import com.siit.recipeapp.domain.service.RecipeService;

public final class AppRepositories {

    // Constructor

    private AppRepositories() {
    }


    // ===== Katalozi =====

    public static CatalogRepository createCatalogRepository() {
        return new FirebaseCatalogRepository();
    }

    public static CatalogService createCatalogService(
            CatalogRepository repository) {

        return new CatalogService(repository);
    }


    // ===== Recepti =====

    public static RecipeRepository createRecipeRepository(
            Context context) {

        return new RoomRecipeRepository(
                RecipeDatabase.getInstance(context),
                context
        );
    }

    public static RecipeService createRecipeService(
            RecipeRepository repository) {

        return new RecipeService(repository);
    }

    // ===== Profili =====

    public static ProfileService createProfileService(Context context) {
        return new ProfileService(new RoomProfileRepository(
                RecipeDatabase.getInstance(context), context));
    }

}
