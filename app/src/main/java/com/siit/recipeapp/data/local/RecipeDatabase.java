package com.siit.recipeapp.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.siit.recipeapp.data.local.dao.CatalogDao;
import com.siit.recipeapp.data.local.dao.NotificationDao;
import com.siit.recipeapp.data.local.dao.PantryDao;
import com.siit.recipeapp.data.local.dao.RecipeDao;
import com.siit.recipeapp.data.local.dao.ShoppingDao;
import com.siit.recipeapp.data.local.dao.SyncDao;
import com.siit.recipeapp.data.local.dao.UserProfileDao;
import com.siit.recipeapp.data.local.entity.IngredientEntity;
import com.siit.recipeapp.data.local.entity.NotificationEntity;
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
                RecipeEntity.class,
                NotificationEntity.class
        },
        version = 9,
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
    public abstract NotificationDao notificationDao();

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
                            .addMigrations(
                                    MIGRATION_1_2,
                                    MIGRATION_2_3,
                                    MIGRATION_3_4,
                                    MIGRATION_4_5,
                                    MIGRATION_5_6,
                                    MIGRATION_6_7,
                                    MIGRATION_7_8,
                                    MIGRATION_8_9
                            )
                            .allowMainThreadQueries()
                            .build();
                }
            }
        }
        return result;
    }

    private static final Migration MIGRATION_1_2 =
            new Migration(1, 2) {
                @Override
                public void migrate(
                        @NonNull SupportSQLiteDatabase database) {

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

    private static final Migration MIGRATION_2_3 =
            new Migration(2, 3) {
                @Override
                public void migrate(
                        @NonNull SupportSQLiteDatabase database) {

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

    private static final Migration MIGRATION_3_4 =
            new Migration(3, 4) {
                @Override
                public void migrate(
                        @NonNull SupportSQLiteDatabase database) {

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

    // Verzija 5 uvodi lokalnu tabelu recepata.
    private static final Migration MIGRATION_4_5 =
            new Migration(4, 5) {
                @Override
                public void migrate(@NonNull SupportSQLiteDatabase database) {
                    createRecipesTable(database);
                }
            };

    private static final Migration MIGRATION_5_6 =
            new Migration(5, 6) {
                @Override
                public void migrate(@NonNull SupportSQLiteDatabase database) {
                    // The two version 5 builds created different tables.
                    createRecipesTable(database);
                    database.execSQL(
                            "CREATE TABLE IF NOT EXISTS comment_photos (" +
                                    "ownerId TEXT NOT NULL, " +
                                    "recipeId TEXT NOT NULL, " +
                                    "commentId TEXT NOT NULL, " +
                                    "fileName TEXT NOT NULL, " +
                                    "displayOrder INTEGER NOT NULL, " +
                                    "PRIMARY KEY(ownerId, recipeId, commentId, fileName))"
                    );
                }
            };

    private static final Migration MIGRATION_6_7 =
            new Migration(6, 7) {
                @Override
                public void migrate(
                        @NonNull SupportSQLiteDatabase database) {

                    database.execSQL(
                            "CREATE TABLE IF NOT EXISTS notifications (" +
                                    "ownerId TEXT NOT NULL, " +
                                    "id TEXT NOT NULL, " +
                                    "type TEXT NOT NULL, " +
                                    "title TEXT NOT NULL, " +
                                    "message TEXT NOT NULL, " +
                                    "referenceId TEXT, " +
                                    "createdAt INTEGER NOT NULL, " +
                                    "readAt INTEGER, " +
                                    "adminOnly INTEGER NOT NULL, " +
                                    "PRIMARY KEY(ownerId, id))"
                    );

                    database.execSQL(
                            "CREATE INDEX IF NOT EXISTS " +
                                    "index_notifications_ownerId_createdAt " +
                                    "ON notifications (ownerId, createdAt)"
                    );
                }
            };
    private static final Migration MIGRATION_7_8 =
            new Migration(7, 8) {
                @Override
                public void migrate(@NonNull SupportSQLiteDatabase database) {
                    database.execSQL("DROP TABLE IF EXISTS comment_photos");
                }
            };


    // Verzija 9 prosiruje sastojke referencama na alergene.
    private static final Migration MIGRATION_8_9 =
            new Migration(8, 9) {
                @Override
                public void migrate(@NonNull SupportSQLiteDatabase database) {
                    database.execSQL("ALTER TABLE ingredients ADD COLUMN allergenIds TEXT");
                }
            };

    // Slozeni detalji recepta cuvaju se kao JSON; lokalne kopije razdvajamo po ownerId i id.
    // syncState i localRevision omogucavaju slanje i potvrdu pojedinacnih lokalnih izmena.
    private static void createRecipesTable(SupportSQLiteDatabase database) {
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
}
