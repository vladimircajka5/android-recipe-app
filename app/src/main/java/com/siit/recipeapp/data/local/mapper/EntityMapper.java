package com.siit.recipeapp.data.local.mapper;

import com.siit.recipeapp.data.local.SyncState;
import com.siit.recipeapp.data.local.entity.IngredientEntity;
import com.siit.recipeapp.data.local.entity.PantryEntity;
import com.siit.recipeapp.data.local.entity.ProductEntity;
import com.siit.recipeapp.data.local.entity.RecipeEntity;
import com.siit.recipeapp.data.local.entity.ShoppingListEntity;
import com.siit.recipeapp.data.local.entity.ShoppingListItemEntity;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.shopping.ShoppingList;
import com.siit.recipeapp.data.model.shopping.ShoppingListItem;
import com.siit.recipeapp.data.model.shopping.ShoppingListStatus;

// Pretvara lokalne Room entitete u modele aplikacije i obrnuto.
public final class EntityMapper {
    private EntityMapper() {}

    public static PantryItem pantry(PantryEntity value) {
        return new PantryItem(value.id, value.ownerId, value.ingredientId, value.productId,
                value.brand, value.quantity, value.unitId, value.expirationDate);
    }

    public static PantryEntity pantry(PantryItem value, SyncState state) {
        return new PantryEntity(value.getId(), value.getOwnerId(), value.getIngredientId(),
                value.getProductId(), value.getBrand(), value.getQuantity(), value.getUnitId(),
                value.getExpirationDate(), state, System.currentTimeMillis());
    }

    public static ShoppingList list(ShoppingListEntity value) {
        return new ShoppingList(value.id, value.ownerId, value.name, value.createdAt,
                value.plannedPurchaseAt, value.permanent,
                ShoppingListStatus.valueOf(value.status));
    }

    public static ShoppingListEntity list(ShoppingList value, SyncState state) {
        return new ShoppingListEntity(value.getId(), value.getOwnerId(), value.getName(),
                value.getCreatedAt(), value.getPlannedPurchaseAt(), value.isPermanent(),
                value.getStatus(), state, System.currentTimeMillis());
    }

    public static ShoppingListItem item(ShoppingListItemEntity value) {
        return new ShoppingListItem(value.id, value.shoppingListId, value.ingredientId,
                value.quantity, value.unitId, value.purchased);
    }

    public static ShoppingListItemEntity item(ShoppingListItem value, SyncState state) {
        return new ShoppingListItemEntity(value.getId(), value.getShoppingListId(),
                value.getIngredientId(), value.getQuantity(), value.getUnitId(),
                value.isPurchased(), state, System.currentTimeMillis());
    }

    public static Ingredient ingredient(IngredientEntity value) {
        return new Ingredient(value.id, value.name, value.categoryId, value.defaultUnitId,
                IngredientKind.valueOf(value.kind), value.allergenIds);
    }

    public static IngredientEntity ingredient(Ingredient value) {
        IngredientEntity result = new IngredientEntity();
        result.id = value.getId();
        result.name = value.getName();
        result.categoryId = value.getCategoryId();
        result.defaultUnitId = value.getDefaultUnitId();
        result.kind = value.getKind().name();
        result.allergenIds = value.getAllergenIds();
        return result;
    }

    public static Product product(ProductEntity value) {
        return new Product(value.id, value.barcode, value.brandName, value.packageQuantity,
                value.unitId, value.displayColor, value.ingredientId);
    }

    public static ProductEntity product(Product value) {
        ProductEntity result = new ProductEntity();
        result.id = value.getId();
        result.barcode = value.getBarcode();
        result.brandName = value.getBrandName();
        result.packageQuantity = value.getPackageQuantity();
        result.unitId = value.getUnitId();
        result.displayColor = value.getDisplayColor();
        result.ingredientId = value.getIngredientId();
        return result;
    }


    // ===== Recepti =====

    // Pretvaranje entiteta u model
    public static Recipe recipe(RecipeEntity value) {

        // Osnovni podaci iz kolona Room tabele
        Recipe recipe = new Recipe(
                value.id,
                value.title,
                value.servings,
                value.preparationMinutes,
                value.createdAt,
                value.authorId,
                value.authorUsername
        );

        // Opcioni podaci i veza sa originalnim receptom
        recipe.setDescription(value.description);
        recipe.setStory(value.story);
        recipe.setOriginalRecipeId(value.originalRecipeId);
        recipe.setModificationDescription(value.modificationDescription);

        // Sastojci, koraci, lokacije i mediji se obnavljaju iz JSON kolone.
        RecipeDetailsMapper.fromJson(recipe, value.detailsJson);

        return recipe;
    }

    // Pretvaranje modela u entitet
    public static RecipeEntity recipe(Recipe value, String ownerId, SyncState state) {

        RecipeEntity entity = new RecipeEntity();

        // Osnovni podaci se cuvaju u zasebnim kolonama.
        entity.id = value.getId();
        entity.title = value.getTitle();
        entity.description = value.getDescription();
        entity.story = value.getStory();
        entity.servings = value.getServings();
        entity.preparationMinutes = value.getPreparationMinutes();
        entity.createdAt = value.getCreatedAt();

        // ownerId odredjuje cija je lokalna kopija, a authorId ko je autor recepta.
        entity.ownerId = ownerId;
        entity.authorId = value.getAuthorId();
        entity.authorUsername = value.getAuthorUsername();

        entity.originalRecipeId = value.getOriginalRecipeId();
        entity.modificationDescription = value.getModificationDescription();

        // Slozeni podaci se cuvaju zajedno u jednoj JSON koloni.
        entity.detailsJson = RecipeDetailsMapper.toJson(value);

        // Stanje i vreme izmene koriste se pri sinhronizaciji sa serverom.
        entity.syncState = state.name();
        entity.updatedAt = System.currentTimeMillis();

        return entity;
    }
}
