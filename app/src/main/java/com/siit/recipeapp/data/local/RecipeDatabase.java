package com.siit.recipeapp.data.local;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import com.siit.recipeapp.data.local.dao.CatalogDao;
import com.siit.recipeapp.data.local.dao.PantryDao;
import com.siit.recipeapp.data.local.dao.RecipeDao;
import com.siit.recipeapp.data.local.dao.ShoppingDao;
import com.siit.recipeapp.data.local.dao.SyncDao;
import com.siit.recipeapp.data.local.dao.UserProfileDao;
import com.siit.recipeapp.data.local.entity.IngredientEntity;
import com.siit.recipeapp.data.local.entity.PantryEntity;
import com.siit.recipeapp.data.local.entity.ProductEntity;
import com.siit.recipeapp.data.local.entity.RecipeEntity;
import com.siit.recipeapp.data.local.entity.ShoppingListEntity;
import com.siit.recipeapp.data.local.entity.ShoppingListItemEntity;
import com.siit.recipeapp.data.local.entity.SyncTombstoneEntity;
import com.siit.recipeapp.data.local.entity.UserProfileEntity;

@Database(
        entities = {
                PantryEntity.class,
                ShoppingListEntity.class,
                ShoppingListItemEntity.class,
                IngredientEntity.class,
                ProductEntity.class,
                SyncTombstoneEntity.class,
                UserProfileEntity.class,
                RecipeEntity.class
        },
        version = 5,
        exportSchema = false
)
@TypeConverters(Converters.class)
public abstract class RecipeDatabase extends RoomDatabase {
    public abstract PantryDao pantryDao();
    public abstract ShoppingDao shoppingDao();
    public abstract CatalogDao catalogDao();
    public abstract SyncDao syncDao();
    public abstract UserProfileDao userProfileDao();
    public abstract RecipeDao recipeDao();
    private static volatile RecipeDatabase instance;

    public static RecipeDatabase getInstance(Context context) {
        RecipeDatabase result = instance;
        if (result == null) {
            synchronized (RecipeDatabase.class) {
                result = instance;
                if (result == null) {
                    instance = result = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    RecipeDatabase.class,
                                    "recipeapp.db")
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                            .allowMainThreadQueries()
                            .build();
                }
            }
        }
        return result;
    }

    private static final androidx.room.migration.Migration MIGRATION_1_2 =
            new androidx.room.migration.Migration(1, 2) {
                @Override
                public void migrate(
                        @androidx.annotation.NonNull
                        androidx.sqlite.db.SupportSQLiteDatabase database) {

                    database.execSQL(
                            "CREATE TABLE IF NOT EXISTS sync_tombstones (" +
                            "`key` TEXT NOT NULL, " +
                            "ownerId TEXT, " +
                            "collection TEXT, " +
                            "documentId TEXT, " +
                            "updatedAt INTEGER NOT NULL, " +
                            "PRIMARY KEY(`key`))"
                    );
                }
            };

    private static final androidx.room.migration.Migration MIGRATION_2_3 =
            new androidx.room.migration.Migration(2, 3) {
                @Override
                public void migrate(
                        @androidx.annotation.NonNull
                        androidx.sqlite.db.SupportSQLiteDatabase database) {

                    String[] tables = {
                            "pantry_items",
                            "shopping_lists",
                            "shopping_list_items",
                            "sync_tombstones"
                    };

                    for (String table : tables) {
                        database.execSQL(
                                "ALTER TABLE `" + table + "` " +
                                        "ADD COLUMN localRevision " +
                                        "TEXT NOT NULL DEFAULT ''"
                        );

                        database.execSQL(
                                "UPDATE `" + table + "` " +
                                        "SET localRevision = lower(hex(randomblob(16)))"
                        );
                    }
                }
            };

    private static final androidx.room.migration.Migration MIGRATION_3_4 =
            new androidx.room.migration.Migration(3, 4) {
                @Override
                public void migrate(
                        @androidx.annotation.NonNull
                        androidx.sqlite.db.SupportSQLiteDatabase database) {

                    database.execSQL(
                            "CREATE TABLE IF NOT EXISTS user_profiles (" +
                                    "ownerId TEXT NOT NULL, " +
                                    "username TEXT NOT NULL, " +
                                    "biography TEXT, " +
                                    "country TEXT, " +
                                    "region TEXT, " +
                                    "city TEXT, " +
                                    "latitude REAL, " +
                                    "longitude REAL, " +
                                    "localImageUri TEXT, " +
                                    "syncState TEXT NOT NULL, " +
                                    "updatedAt INTEGER NOT NULL, " +
                                    "localRevision TEXT NOT NULL DEFAULT '', " +
                                    "PRIMARY KEY(ownerId))"
                    );
                }
            };


    private static final androidx.room.migration.Migration MIGRATION_4_5 =
            new androidx.room.migration.Migration(4, 5) {

                @Override
                public void migrate(
                        @androidx.annotation.NonNull
                        androidx.sqlite.db.SupportSQLiteDatabase database) {

                    database.execSQL(
                            "CREATE TABLE IF NOT EXISTS recipes (" +
                                    "id TEXT NOT NULL, " +
                                    "title TEXT NOT NULL, " +
                                    "description TEXT, " +
                                    "story TEXT, " +
                                    "servings INTEGER NOT NULL, " +
                                    "preparationMinutes INTEGER NOT NULL, " +
                                    "createdAt TEXT NOT NULL, " +
                                    "modificationDescription TEXT, " +
                                    "ownerId TEXT NOT NULL, " +
                                    "authorId TEXT NOT NULL, " +
                                    "authorUsername TEXT NOT NULL, " +
                                    "originalRecipeId TEXT, " +
                                    "detailsJson TEXT NOT NULL, " +
                                    "syncState TEXT NOT NULL, " +
                                    "updatedAt INTEGER NOT NULL, " +
                                    "localRevision TEXT NOT NULL DEFAULT '', " +
                                    "PRIMARY KEY(ownerId, id))"
                    );
                }
            };
}