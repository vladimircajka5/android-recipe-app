package com.siit.recipeapp.ui.shopping;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.siit.recipeapp.RecipeApplication;
import com.siit.recipeapp.data.local.LocalDataSeeder;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.room.RoomPantryRepository;
import com.siit.recipeapp.data.repository.room.RoomProductRepository;
import com.siit.recipeapp.data.repository.room.RoomShoppingRepository;
import com.siit.recipeapp.domain.pantry.PantryService;
import com.siit.recipeapp.domain.service.ProductService;
import com.siit.recipeapp.domain.shopping.ShoppingService;
import com.siit.recipeapp.data.remote.UserDataSession;

// S2 Povezuje model kupovine sa skladistem aktivnog korisnika
public final class ShoppingViewModelFactory implements ViewModelProvider.Factory {
    private final Context context;

    public ShoppingViewModelFactory(Context context) {
        this.context = context.getApplicationContext();
    }
    @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass == ShoppingViewModel.class) {
            RecipeDatabase database = RecipeDatabase.getInstance(context);
            LocalDataSeeder.seedIngredients(database);
            ((RecipeApplication) context.getApplicationContext()).syncSignedInUser();

            ShoppingService service = new ShoppingService(new RoomShoppingRepository(database, context));
            PantryService pantry = new PantryService(new RoomPantryRepository(database, context));
            ProductService products = new ProductService(new RoomProductRepository(database));
            return modelClass.cast(new ShoppingViewModel(
                    service, AppRepositories.createIngredientService(context), pantry, products));
        }
        throw new IllegalArgumentException("Unsupported ViewModel: " + modelClass.getName());
    }

    public static String key(Context context) {
        String ownerId = UserDataSession.currentOwnerId(context);
        return "shopping:" + (ownerId == null ? "guest" : ownerId);
    }
}
