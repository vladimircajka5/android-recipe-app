package com.siit.recipeapp.domain.service;

import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.repository.PantryRepository;
import java.time.LocalDate;
import java.util.List;
import androidx.lifecycle.LiveData;

// Pantry stock use cases
public final class PantryService {
    private final PantryRepository repository;
    public PantryService(PantryRepository repository) { this.repository = repository; }
    public List<PantryItem> getItems() { return repository.getItems(); }
    public LiveData<List<PantryItem>> observeItems() {
        return repository.observeItems();
    }
    public PantryItem findItemByProductId(String productId) { return repository.findItemByProductId(productId); }
    public void saveItem(PantryItem item) { repository.saveItem(item); }
    public void addPackages(Product product, int count, LocalDate expiry) {
        if (count <= 0) {
            throw new IllegalArgumentException("Package count must be greater than zero");
        }
        repository.addPackages(product, count, expiry);
    }

    public void removeItem(String itemId) { repository.removeItem(itemId); }
}
