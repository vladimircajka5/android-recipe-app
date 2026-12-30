package com.siit.recipeapp.ui.pantry;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.siit.recipeapp.RecipeApplication;
import com.siit.recipeapp.data.local.LocalDataSeeder;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.room.RoomIngredientRepository;
import com.siit.recipeapp.data.repository.room.RoomPantryRepository;
import com.siit.recipeapp.data.repository.room.RoomProductRepository;
import com.siit.recipeapp.domain.service.IngredientService;
import com.siit.recipeapp.domain.pantry.PantryService;
import com.siit.recipeapp.domain.service.ProductService;

// S2 Povezuje model ostave sa skladistem aktivnog korisnika
public final class PantryViewModelFactory implements ViewModelProvider.Factory {
    private final Context context;

    public PantryViewModelFactory(Context context) {
        this.context = context.getApplicationContext();
    }
    @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass == PantryViewModel.class) {
            RecipeDatabase database = RecipeDatabase.getInstance(context);
            LocalDataSeeder.seedIngredients(database);
            ((RecipeApplication) context.getApplicationContext()).syncSignedInUser();

            PantryViewModel viewModel = getViewModel(database);
            return modelClass.cast(viewModel);
        }
        throw new IllegalArgumentException("Unsupported ViewModel: " + modelClass.getName());
    }

    @NonNull
    private PantryViewModel getViewModel(RecipeDatabase database) {
        RoomPantryRepository pantryRepository = new RoomPantryRepository(database, context);
        RoomIngredientRepository ingredientRepository = new RoomIngredientRepository(database);
        RoomProductRepository productRepository = new RoomProductRepository(database);
        return new PantryViewModel(
                new PantryService(pantryRepository),
                new IngredientService(ingredientRepository),
                new ProductService(productRepository));
    }

    public static String key(Context context) {
        String ownerId = UserDataSession.currentOwnerId(context);
        return "pantry:" + (ownerId == null ? "guest" : ownerId);
    }
}
