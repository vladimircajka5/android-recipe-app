package com.siit.recipeapp.data.repository.firebase;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.FieldValue;

import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.catalog.DietType;
import com.siit.recipeapp.data.model.catalog.DishType;
import com.siit.recipeapp.data.model.catalog.IngredientCategory;
import com.siit.recipeapp.data.model.catalog.MealType;
import com.siit.recipeapp.data.repository.CatalogRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FirebaseCatalogRepository implements CatalogRepository {

    private final FirebaseFirestore firestore;
    private final Source readSource;

    public FirebaseCatalogRepository() {
        this(Source.SERVER);
    }

    private FirebaseCatalogRepository(Source readSource) {
        firestore = FirebaseFirestore.getInstance();
        this.readSource = readSource;
    }

    public static CatalogRepository forSearch() {
        return new FirebaseCatalogRepository(Source.DEFAULT);
    }

    private interface EntryMapper<T> {
        T create(String id, String name, String description);
    }

    @Override
    public void getIngredientCategories(
            Callback<List<IngredientCategory>> callback) {

        read("ingredientCategories", IngredientCategory::new, callback);
    }

    @Override
    public void getAllergens(Callback<List<Allergen>> callback) {
        read("allergens", Allergen::new, callback);
    }

    @Override
    public void getMealTypes(Callback<List<MealType>> callback) {
        read("mealTypes", MealType::new, callback);
    }

    @Override
    public void getDishTypes(Callback<List<DishType>> callback) {
        read("dishTypes", DishType::new, callback);
    }

    @Override
    public void getDietTypes(Callback<List<DietType>> callback) {
        read("dietTypes", DietType::new, callback);
    }

    @Override
    public void saveIngredientCategory(
            IngredientCategory value, Callback<Void> callback) {

        save(
                "ingredientCategories",
                value.getId(),
                value.getName(),
                value.getDescription(),
                callback
        );
    }

    @Override
    public void saveAllergen(Allergen value, Callback<Void> callback) {
        save(
                "allergens",
                value.getId(),
                value.getName(),
                value.getDescription(),
                callback
        );
    }

    @Override
    public void saveMealType(MealType value, Callback<Void> callback) {
        save(
                "mealTypes",
                value.getId(),
                value.getName(),
                value.getDescription(),
                callback
        );
    }

    @Override
    public void saveDishType(DishType value, Callback<Void> callback) {
        save(
                "dishTypes",
                value.getId(),
                value.getName(),
                value.getDescription(),
                callback
        );
    }

    @Override
    public void saveDietType(DietType value, Callback<Void> callback) {
        save(
                "dietTypes",
                value.getId(),
                value.getName(),
                value.getDescription(),
                callback
        );
    }

    @Override
    public void deleteIngredientCategory(String id, Callback<Void> callback) {
        delete("ingredientCategories", id, callback);
    }

    @Override
    public void deleteAllergen(String id, Callback<Void> callback) {
        delete("allergens", id, callback);
    }

    @Override
    public void deleteMealType(String id, Callback<Void> callback) {
        delete("mealTypes", id, callback);
    }

    @Override
    public void deleteDishType(String id, Callback<Void> callback) {
        delete("dishTypes", id, callback);
    }

    @Override
    public void deleteDietType(String id, Callback<Void> callback) {
        delete("dietTypes", id, callback);
    }

    private <T> void read(
            String collection,
            EntryMapper<T> mapper,
            Callback<List<T>> callback) {

        firestore.collection(collection)
                .orderBy("name")
                .get(readSource)
                .addOnSuccessListener(snapshot -> {
                    List<T> entries = new ArrayList<>();

                    try {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            if (document.contains("archivedAt")) {
                                continue;
                            }
                            entries.add(mapper.create(
                                    document.getId(),
                                    document.getString("name"),
                                    document.getString("description")
                            ));
                        }
                    } catch (RuntimeException error) {
                        callback.onError(error);
                        return;
                    }

                    callback.onSuccess(entries);
                })
                .addOnFailureListener(callback::onError);
    }

    private void save(
            String collection,
            String id,
            String name,
            String description,
            Callback<Void> callback) {

        if (!validId(id)) {
            callback.onError(new IllegalArgumentException(
                    "Invalid catalog entry ID."));
            return;
        }

        if (name == null || name.trim().isEmpty()) {
            callback.onError(new IllegalArgumentException(
                    "Name is required."));
            return;
        }

        Map<String, Object> values = new HashMap<>();
        values.put("id", id);
        values.put("name", name.trim());
        values.put(
                "description",
                description == null ? "" : description.trim()
        );

        firestore.collection(collection)
                .document(id)
                .set(values)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(callback::onError);
    }

    private void delete(String collection, String id, Callback<Void> callback) {

        if (!validId(id)) {
            callback.onError(new IllegalArgumentException("Invalid catalog entry ID."));
            return;
        }

        firestore.collection("recipes")
                .whereEqualTo("deleted", false)
                .get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {

                    for (DocumentSnapshot recipe : snapshot.getDocuments()) {
                        Object details = recipe.get("details");

                        if (!(details instanceof Map)) {
                            callback.onError(new IllegalStateException("Unable to verify recipe details."));
                            return;
                        }
                        if (isEntryUsed(collection, id, (Map<?, ?>) details)) {
                            callback.onError(new CatalogRepository.EntryInUseException());
                            return;
                        }
                    }
                    archiveEntry(collection, id, callback);
                })
                .addOnFailureListener(callback::onError);
    }

    private boolean isEntryUsed(
            String collection,
            String id,
            Map<?, ?> details) {

        switch (collection) {

            case "mealTypes":
                return matchesCatalogId(
                        details.get("mealType"), id);

            case "dishTypes":
                return matchesCatalogId(
                        details.get("dishType"), id);

            case "dietTypes":
                return matchesCatalogId(
                        details.get("dietType"), id);

            case "allergens":
                return containsAllergen(
                        details.get("allergens"), id);

            case "ingredientCategories":
                return containsIngredientCategory(
                        details.get("ingredients"), id);

            default:
                return true;
        }
    }

    private boolean matchesCatalogId(
            Object value,
            String id) {

        if (!(value instanceof Map)) {
            return false;
        }

        Map<?, ?> entry = (Map<?, ?>) value;

        return id.equals(entry.get("id"));
    }

    private boolean containsAllergen(
            Object value,
            String id) {

        if (!(value instanceof List)) {
            return false;
        }

        for (Object allergen : (List<?>) value) {

            if (matchesCatalogId(allergen, id)) {
                return true;
            }
        }

        return false;
    }

    private boolean containsIngredientCategory(Object value, String id) {
        if (!(value instanceof List)) {
            return false;
        }

        for (Object item : (List<?>) value) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<?, ?> recipeIngredient = (Map<?, ?>) item;
            Object ingredient = recipeIngredient.get("ingredient");
            if (!(ingredient instanceof Map)) {
                continue;
            }
            Map<?, ?> ingredientData = (Map<?, ?>) ingredient;
            if (id.equals(ingredientData.get("categoryId"))) {
                return true;
            }
        }
        return false;
    }

    private void archiveEntry(String collection, String id, Callback<Void> callback) {
        firestore.collection(collection)
                .document(id)
                .update("archivedAt", FieldValue.serverTimestamp())
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(callback::onError);
    }

    private boolean validId(String id) {
        return id != null
                && !id.trim().isEmpty()
                && !id.contains("/")
                && !id.equals(".")
                && !id.equals("..");
    }
}