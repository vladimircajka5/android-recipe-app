package com.siit.recipeapp.data.model.ingredient;

import java.util.List;
import java.util.Objects;


public final class Ingredient {
    private final String id;
    private final String name;
    private final String categoryId;
    private final String defaultUnitId;
    private final IngredientKind kind;
    private final List<String> allergenIds;

    public Ingredient(String id, String name, String categoryId, String defaultUnitId,
                      IngredientKind kind) {
        this(id, name, categoryId, defaultUnitId, kind, null);
    }

    public Ingredient(String id, String name, String categoryId, String defaultUnitId,
                      IngredientKind kind, List<String> allergenIds) {
        this.id = id;
        this.name = name;
        this.categoryId = categoryId;
        this.defaultUnitId = defaultUnitId;
        this.kind = Objects.requireNonNull(kind, "Ingredient kind");
        this.allergenIds = allergenIds == null ? null : List.copyOf(allergenIds);
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getCategoryId() { return categoryId; }
    public String getDefaultUnitId() { return defaultUnitId; }
    public IngredientKind getKind() { return kind; }

    // null = unknown; empty list = no known allergens after verification.
    public List<String> getAllergenIds() { return allergenIds; }

    @Override public String toString() { return name; }
}