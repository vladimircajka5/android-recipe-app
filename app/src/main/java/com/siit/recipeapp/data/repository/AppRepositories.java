package com.siit.recipeapp.data.repository;

import android.content.Context;

import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.repository.firebase.FirebaseCatalogRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseFavoriteRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseProfileImageRepository;
import com.siit.recipeapp.data.repository.firebase.FirebasePublicProfileRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeCatalogRepository;
import com.siit.recipeapp.data.repository.room.RoomIngredientRepository;
import com.siit.recipeapp.data.repository.room.RoomRecipeRepository;
import com.siit.recipeapp.data.repository.room.RoomProfileRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseRecipePhotos;
import com.siit.recipeapp.data.repository.supabase.SupabaseProfilePhotos;
import com.siit.recipeapp.domain.service.IngredientService;
import com.siit.recipeapp.domain.auth.AuthService;
import com.siit.recipeapp.domain.profile.ProfileService;
import com.siit.recipeapp.domain.service.CatalogService;
import com.siit.recipeapp.domain.recipe.RecipeService;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.repository.room.RoomNotificationRepository;
import com.siit.recipeapp.domain.service.NotificationService;
import com.siit.recipeapp.data.repository.firebase.FirebaseCategoryProposalRepository;
import com.siit.recipeapp.domain.service.CategoryProposalService;
import com.siit.recipeapp.domain.service.LocationGeocodingService;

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

    // ===== Namirnice =====

    public static IngredientService createIngredientService(Context context) {
        return new IngredientService(new RoomIngredientRepository(
                RecipeDatabase.getInstance(context)));
    }


    // ===== Recepti =====

    // Lokalni repozitorijum radi sa zajednickom instancom Room baze.
    public static RecipeRepository createRecipeRepository(Context context) {
        return new RoomRecipeRepository(RecipeDatabase.getInstance(context), context);
    }

    // Servis povezuje lokalne recepte, udaljeni katalog, fotografije i favorite.
    public static RecipeService createRecipeService(Context context) {
        Context applicationContext = context.getApplicationContext();

        return new RecipeService(
                createRecipeRepository(context),
                new SupabaseRecipePhotos(context),
                new FirebaseFavoriteRepository(context),
                FirebaseRecipeCatalogRepository.createIfConfigured(context),
                () -> new LocationGeocodingService(applicationContext)
        );
    }

    // ===== Autentifikacija =====

    // Firebase implementacija autentifikacije ostaje sakrivena iza servisa.
    public static AuthService createAuthService() {
        return new AuthService(new FirebaseAuthRepository());
    }


    // ===== Profili =====

    // Sopstveni profil se cuva lokalno, a javni podaci i fotografije citaju se sa servera.
    public static ProfileService createProfileService(Context context) {
        Context applicationContext = context.getApplicationContext();

        return new ProfileService(
                new RoomProfileRepository(RecipeDatabase.getInstance(context), context),
                new FirebaseProfileImageRepository(),
                new SupabaseProfilePhotos(context),
                new FirebasePublicProfileRepository(context),
                () -> new LocationGeocodingService(applicationContext)
        );
    }


    // ===== Notifikacije =====

    public static NotificationRepository createNotificationRepository(
            Context context,
            String ownerId,
            UserRole role) {

        return new RoomNotificationRepository(
                RecipeDatabase.getInstance(context),
                context,
                ownerId,
                role
        );
    }

    public static NotificationService createNotificationService(NotificationRepository repository) {
        return new NotificationService(repository);
    }


    // ===== Predlozi kategorija =====

    public static CategoryProposalRepository createCategoryProposalRepository(String ownerId) {
        return new FirebaseCategoryProposalRepository(ownerId);
    }

    public static CategoryProposalService createCategoryProposalService(CategoryProposalRepository repository) {
        return new CategoryProposalService(repository);
    }

}
