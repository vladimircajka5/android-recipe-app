package com.siit.recipeapp.data.repository;

import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import androidx.lifecycle.LiveData;
import java.time.LocalDate;
import java.util.List;

public interface PantryRepository {
    List<PantryItem> getItems();
    LiveData<List<PantryItem>> observeItems();
    PantryItem findItemByProductId(String productId);
    void saveItem(PantryItem item);
    void addPackages(Product product, int count, LocalDate expiry);
    void removeItem(String itemId);
}
