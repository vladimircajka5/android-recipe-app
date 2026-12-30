package com.siit.recipeapp.data.model.pantry;

import java.time.LocalDate;


// S2 Stavka ostave sa kolicinom, proizvodom i rokom trajanja
public final class PantryItem {
    private final String id;
    private final String ownerId;
    private final String ingredientId;
    private final String productId;
    private final String brand;
    private final Double quantity;
    private final String unitId;
    private final LocalDate expirationDate;

    public PantryItem(String id, String ownerId, String ingredientId, String brand,
                      Double quantity, String unitId, LocalDate expirationDate) {
        this(id, ownerId, ingredientId, null, brand, quantity, unitId, expirationDate);
    }

    public PantryItem(String id, String ownerId, String ingredientId, String productId, String brand,
                      Double quantity, String unitId, LocalDate expirationDate) {
        this.id = id;
        this.ownerId = ownerId;
        this.ingredientId = ingredientId;
        this.productId = productId;
        this.brand = brand;
        this.unitId = unitId;
        if (quantity != null && (!Double.isFinite(quantity) || quantity <= 0)) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }
        if (quantity != null && (this.unitId == null || this.unitId.trim().isEmpty())) {
            throw new IllegalArgumentException("Choose a unit for the quantity");
        }
        this.quantity = quantity;
        this.expirationDate = expirationDate;
    }

    public String getId() {
        return id;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public String getIngredientId() {
        return ingredientId;
    }

    public String getProductId() {
        return productId;
    }

    public String getBrand() {
        return brand;
    }

    public Double getQuantity() {
        return quantity;
    }

    public String getUnitId() {
        return unitId;
    }

    public LocalDate getExpirationDate() {
        return expirationDate;
    }
}
