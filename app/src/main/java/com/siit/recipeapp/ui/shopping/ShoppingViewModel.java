package com.siit.recipeapp.ui.shopping;

import androidx.lifecycle.ViewModel;

import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.shopping.ShoppingList;
import com.siit.recipeapp.data.model.shopping.ShoppingListItem;
import com.siit.recipeapp.domain.pantry.PantryService;
import com.siit.recipeapp.domain.service.IngredientService;
import com.siit.recipeapp.domain.service.ProductService;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability;
import com.siit.recipeapp.domain.shopping.ShoppingService;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// S2 Povezuje ekrane kupovine sa listama, ostavom i arhivom
public final class ShoppingViewModel extends ViewModel {
    private final ShoppingService service;
    private final IngredientService ingredientService;
    private final PantryService pantryService;
    private final ProductService productService;

    public ShoppingViewModel(ShoppingService service, IngredientService ingredientService,
                             PantryService pantryService, ProductService productService) {
        this.service = service;
        this.ingredientService = ingredientService;
        this.pantryService = pantryService;
        this.productService = productService;
    }

    // ===== Prenos sastojaka iz recepta =====

    List<RecipeIngredient> quantitiesToBuy(List<RecipeIngredient> ingredients) {
        Map<String, Product> products = new HashMap<>();
        for (Product product : productService.getProducts()) {
            products.put(product.getId(), product);
        }
        return RecipeIngredientAvailability.pantry(pantryService.getItems(), products, LocalDate.now())
                .quantitiesToBuy(ingredients);
    }

    void addRecipeIngredients(String listId, List<RecipeIngredient> ingredients) {
        service.addRecipeIngredients(listId, ingredients);
    }

    // ===== Pregled lista i namirnica =====

    public List<Ingredient> getIngredients() {
        return ingredientService.getIngredients();
    }

    public List<ShoppingList> getLists() {
        return service.getLists();
    }

    public List<ShoppingListItem> getItems() {
        return service.getItems();
    }

    public ShoppingList findList(String id) {
        return service.findList(id);
    }

    public ShoppingListItem findItem(String id) {
        return service.findItem(id);
    }

    public List<ShoppingListItem> itemsFor(String listId) {
        return service.itemsFor(listId);
    }

    // ===== Izmene lista i stavki =====

    public void saveList(ShoppingList list) {
        service.saveList(list);
    }

    public void removeList(String id) {
        service.removeList(id);
    }

    public void saveItem(ShoppingListItem item) {
        service.saveItem(item);
    }

    public void removeItem(String id) {
        service.removeItem(id);
    }

    public void setPurchased(String id, boolean purchased) {
        service.setPurchased(id, purchased);
    }

    public void markAllPurchased(String listId) {
        service.markAllPurchased(listId);
    }

    // ===== Arhiva kupovine =====

    public void archiveList(String listId) {
        service.archiveList(listId);
    }

    public void reactivateList(String listId) {
        service.reactivateList(listId);
    }

    public ShoppingList copyList(String sourceId) {
        return service.copyList(sourceId);
    }

    public void archiveCompletedListIfNeeded(String listId) {
        service.archiveCompletedListIfNeeded(listId);
    }
}
