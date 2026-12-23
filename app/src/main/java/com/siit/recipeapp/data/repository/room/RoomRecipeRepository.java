package com.siit.recipeapp.data.repository.room;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.siit.recipeapp.RecipeApplication;
import com.siit.recipeapp.data.local.EntityMapper;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.SyncState;
import com.siit.recipeapp.data.local.dao.RecipeDao;
import com.siit.recipeapp.data.local.entity.RecipeEntity;
import com.siit.recipeapp.data.local.entity.SyncTombstoneEntity;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.RecipeRepository;
import com.siit.recipeapp.data.repository.supabase.RecipePhotoCleanup;

import java.util.ArrayList;
import java.util.List;

public final class RoomRecipeRepository implements RecipeRepository {

    // Svojstva

    private final String ownerId;

    // Veze

    private final Context context;
    private final RecipeDatabase database;
    private final RecipeDao recipeDao;


    // Constructor

    public RoomRecipeRepository(RecipeDatabase database, Context context) {
        this.database = database;
        this.context = context.getApplicationContext();
        this.recipeDao = database.recipeDao();
        this.ownerId = UserDataSession.currentOwnerId(this.context);
    }


    // ===== Citanje =====

    // Ucitavanje sopstvenih recepata
    @Override
    public List<Recipe> getOwnRecipes() {

        if (!isActiveOwner()) {
            return new ArrayList<>();
        }

        return mapRecipes(recipeDao.getOwnRecipes(ownerId));
    }

    // Pronalazenje lokalno sacuvanog recepta
    @Override
    public Recipe findRecipe(String id) {

        if (!isActiveOwner()) {
            return null;
        }

        RecipeEntity entity = recipeDao.findRecipe(ownerId, id);

        if (entity == null) {
            return null;
        }

        return EntityMapper.recipe(entity);
    }

    // Broj sopstvenih recepata
    @Override
    public int countOwnRecipes() {

        if (!isActiveOwner()) {
            return 0;
        }

        return recipeDao.countOwnRecipes(ownerId);
    }


    // ===== Posmatranje =====

    // Automatsko pracenje promena sopstvenih recepata
    @Override
    public LiveData<List<Recipe>> observeOwnRecipes() {

        if (!isActiveOwner()) {
            return new MutableLiveData<>(new ArrayList<Recipe>());
        }

        return Transformations.map(
                recipeDao.observeOwnRecipes(ownerId),
                entities -> {

                    if (!isActiveOwner()) {
                        return new ArrayList<>();
                    }

                    return mapRecipes(entities);
                }
        );
    }


    // ===== Cuvanje =====

    // Cuvanje novog ili izmenjenog recepta
    @Override
    public void saveRecipe(Recipe recipe) {

        database.runInTransaction(() -> {

            requireActiveOwner();

            if (!ownerId.equals(recipe.getAuthorId())) {
                throw new IllegalStateException(
                        "Cannot save another user's recipe.");
            }

            RecipeEntity existing = recipeDao.findRecipe(
                    ownerId, recipe.getId());

            if (existing != null
                    && !ownerId.equals(existing.authorId)) {
                throw new IllegalStateException(
                        "Cannot replace another user's recipe.");
            }

            if (database.syncDao().findTombstone(
                    "recipes/" + recipe.getId(), ownerId) != null) {
                throw new IllegalStateException(
                        "Cannot save a deleted recipe.");
            }

            RecipeEntity entity = EntityMapper.recipe(
                    recipe, ownerId, SyncState.PENDING);

            RecipePhotoCleanup.enqueueRemoved(database, existing, entity);
            recipeDao.upsertRecipe(entity);
        });

        requestSync();
    }


    // ===== Brisanje =====

    // Brisanje sopstvenog recepta
    @Override
    public void deleteRecipe(String id) {

        database.runInTransaction(() -> {

            requireActiveOwner();

            RecipeEntity entity = recipeDao.findRecipe(
                    ownerId, id);

            if (entity == null) {
                return;
            }

            if (!ownerId.equals(entity.authorId)) {
                throw new IllegalStateException(
                        "Cannot delete another user's recipe.");
            }

            SyncTombstoneEntity tombstone =
                    new SyncTombstoneEntity(
                            ownerId,
                            "recipes",
                            id,
                            System.currentTimeMillis()
                    );

            database.syncDao().upsertTombstone(tombstone);

            RecipePhotoCleanup.enqueueRemoved(database, entity, null);
            recipeDao.deleteLocalRecipe(ownerId, id);
        });

        requestSync();
    }


    // ===== Privatne metode =====

    // Provera da li je korisnik i dalje prijavljen
    private boolean isActiveOwner() {

        return ownerId != null
                && ownerId.equals(UserDataSession.currentOwnerId(context));
    }

    // Zahtevanje aktivne korisnicke sesije
    private void requireActiveOwner() {

        if (!isActiveOwner()) {
            throw new IllegalStateException(
                    "Sign in again before changing recipes.");
        }
    }

    // Pretvaranje liste entiteta u listu modela
    private List<Recipe> mapRecipes(List<RecipeEntity> entities) {

        List<Recipe> recipes = new ArrayList<>();

        for (RecipeEntity entity : entities) {
            recipes.add(EntityMapper.recipe(entity));
        }

        return recipes;
    }

    // Pokretanje sinhronizacije korisnickih podataka
    private void requestSync() {

        RecipeApplication application =
                (RecipeApplication) context.getApplicationContext();

        application.syncSignedInUser();
    }

}