package com.siit.recipeapp.data.local.mapper;

import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.catalog.DietType;
import com.siit.recipeapp.data.model.catalog.DishType;
import com.siit.recipeapp.data.model.catalog.MealType;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.media.MediaPurpose;
import com.siit.recipeapp.data.model.media.MediaType;
import com.siit.recipeapp.data.model.recipe.PreparationType;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// Pretvara slozene podatke recepta u JSON za Room i obnavlja ih pri citanju.
public final class RecipeDetailsMapper {

    // Constructor

    private RecipeDetailsMapper() {
    }


    // ===== Recept =====

    // Pretvaranje slozenih podataka recepta u JSON
    public static String toJson(Recipe recipe) {
        try {
            JSONObject json = new JSONObject();

            // Lokacije autora i porekla recepta
            json.put("authorLocation", locationToJson(recipe.getAuthorLocation()));
            json.put("origin", locationToJson(recipe.getOrigin()));

            // Kataloske vrednosti cuvamo sa njihovim ID-jem, nazivom i opisom.
            if (recipe.getDishType() != null) {
                DishType type = recipe.getDishType();
                json.put("dishType", catalogToJson(
                        type.getId(), type.getName(), type.getDescription()));
            }

            if (recipe.getMealType() != null) {
                MealType type = recipe.getMealType();
                json.put("mealType", catalogToJson(
                        type.getId(), type.getName(), type.getDescription()));
            }

            if (recipe.getDietType() != null) {
                DietType type = recipe.getDietType();
                json.put("dietType", catalogToJson(
                        type.getId(), type.getName(), type.getDescription()));
            }

            // Mediji sadrze reference na fajlove, ne njihov binarni sadrzaj.
            json.put("mainPhoto", mediaToJson(recipe.getMainPhoto()));
            json.put("additionalPhotos", photosToJson(recipe.getAdditionalPhotos()));
            json.put("video", mediaToJson(recipe.getVideo()));

            // Sastojci, koraci i alergeni kao JSON nizovi
            json.put("ingredients", ingredientsToJson(recipe.getIngredients()));

            JSONArray steps = new JSONArray();

            for (RecipeStep step : recipe.getSteps()) {
                steps.put(stepToJson(step));
            }

            json.put("steps", steps);

            JSONArray allergens = new JSONArray();

            for (Allergen allergen : recipe.getAllergens()) {
                allergens.put(catalogToJson(
                        allergen.getId(),
                        allergen.getName(),
                        allergen.getDescription()
                ));
            }

            json.put("allergens", allergens);

            return json.toString();

        } catch (JSONException e) {
            // Neispravan zapis ne sme biti sacuvan kao ispravan recept.
            throw new IllegalStateException("Cannot serialize recipe details.", e);
        }
    }

    // Ucitavanje slozenih podataka iz JSON-a
    public static void fromJson(Recipe recipe, String value) {
        try {
            JSONObject json = new JSONObject(value);

            // Opcione lokacije mogu nedostajati u JSON zapisu.
            recipe.setAuthorLocation(locationFromJson(json.optJSONObject("authorLocation")));
            recipe.setOrigin(locationFromJson(json.optJSONObject("origin")));

            // Obnavljanje sacuvanih kataloskih objekata
            JSONObject dishType = json.optJSONObject("dishType");

            if (dishType != null) {
                recipe.setDishType(new DishType(
                        dishType.getString("id"),
                        dishType.getString("name"),
                        getString(dishType, "description")
                ));
            }

            JSONObject mealType = json.optJSONObject("mealType");

            if (mealType != null) {
                recipe.setMealType(new MealType(
                        mealType.getString("id"),
                        mealType.getString("name"),
                        getString(mealType, "description")
                ));
            }

            JSONObject dietType = json.optJSONObject("dietType");

            if (dietType != null) {
                recipe.setDietType(new DietType(
                        dietType.getString("id"),
                        dietType.getString("name"),
                        getString(dietType, "description")
                ));
            }

            // Opcioni pojedinacni mediji i obavezni niz dodatnih fotografija
            recipe.setMainPhoto(mediaFromJson(json.optJSONObject("mainPhoto")));
            recipe.setAdditionalPhotos(photosFromJson(json.getJSONArray("additionalPhotos")));
            recipe.setVideo(mediaFromJson(json.optJSONObject("video")));

            // Stariji zapis moze biti bez niza sastojaka; tada se dobija prazna lista.
            recipe.setIngredients(ingredientsFromJson(json.optJSONArray("ingredients")));

            // Koraci se obnavljaju redom kojim su sacuvani.
            List<RecipeStep> steps = new ArrayList<>();
            JSONArray stepsJson = json.getJSONArray("steps");

            for (int i = 0; i < stepsJson.length(); i++) {
                steps.add(stepFromJson(stepsJson.getJSONObject(i)));
            }

            recipe.setSteps(steps);

            // Obnavljanje liste alergena
            List<Allergen> allergens = new ArrayList<>();
            JSONArray allergensJson = json.getJSONArray("allergens");

            for (int i = 0; i < allergensJson.length(); i++) {
                JSONObject allergen = allergensJson.getJSONObject(i);

                allergens.add(new Allergen(
                        allergen.getString("id"),
                        allergen.getString("name"),
                        getString(allergen, "description")
                ));
            }

            recipe.setAllergens(allergens);

        } catch (JSONException e) {
            throw new IllegalStateException("Cannot deserialize recipe details.", e);
        }
    }


    // ===== Lokacije =====

    // JSONObject.put sa Java null vrednoscu izostavlja kljuc iz objekta.
    private static JSONObject locationToJson(Location location) throws JSONException {

        if (location == null) return null;

        JSONObject json = new JSONObject();

        json.put("country", location.getCountry());
        json.put("region", location.getRegion());
        json.put("city", location.getCity());
        json.put("latitude", location.getLatitude());
        json.put("longitude", location.getLongitude());

        return json;
    }

    private static Location locationFromJson(JSONObject json) throws JSONException {

        if (json == null) return null;

        return new Location(
                getString(json, "country"),
                getString(json, "region"),
                getString(json, "city"),
                getDouble(json, "latitude"),
                getDouble(json, "longitude")
        );
    }


    // ===== Katalozi =====

    private static JSONObject catalogToJson(
            String id, String name, String description)
            throws JSONException {

        JSONObject json = new JSONObject();

        json.put("id", id);
        json.put("name", name);
        json.put("description", description);

        return json;
    }


    // ===== Mediji =====

    private static JSONObject mediaToJson(MediaAsset media) throws JSONException {

        if (media == null) return null;

        JSONObject json = new JSONObject();

        json.put("uri", media.getUri());
        json.put("caption", media.getCaption());

        if (media.getUploadedAt() != null) {
            json.put("uploadedAt", media.getUploadedAt().toString());
        }

        json.put("mediaType", media.getMediaType().name());
        json.put("purpose", media.getPurpose().name());

        return json;
    }

    private static MediaAsset mediaFromJson(JSONObject json) throws JSONException {

        if (json == null) return null;

        // Datum se cuva kao tekst, a enum vrednosti kao nazivi konstanti.
        String uploadedAt = getString(json, "uploadedAt");
        String uri = getString(json, "uri");
        String caption = getString(json, "caption");
        LocalDateTime uploadedTime = null;
        if (uploadedAt != null) uploadedTime = LocalDateTime.parse(uploadedAt);

        return new MediaAsset(
                uri,
                caption,
                uploadedTime,
                MediaType.valueOf(json.getString("mediaType")),
                MediaPurpose.valueOf(json.getString("purpose"))
        );
    }

    private static JSONArray photosToJson(List<MediaAsset> photos) throws JSONException {

        JSONArray json = new JSONArray();

        for (MediaAsset photo : photos) {
            json.put(mediaToJson(photo));
        }

        return json;
    }

    private static List<MediaAsset> photosFromJson(JSONArray json) throws JSONException {

        List<MediaAsset> photos = new ArrayList<>();

        for (int i = 0; i < json.length(); i++) {
            photos.add(mediaFromJson(json.getJSONObject(i)));
        }

        return photos;
    }


    // ===== Namirnice =====

    public static String serializeIngredients(List<RecipeIngredient> ingredients) {
        try {
            return ingredientsToJson(ingredients).toString();
        } catch (JSONException error) {
            throw new IllegalStateException("Cannot serialize recipe ingredients.", error);
        }
    }

    public static List<RecipeIngredient> deserializeIngredients(String json) {
        try {
            return ingredientsFromJson(new JSONArray(json));
        } catch (JSONException error) {
            throw new IllegalStateException("Cannot deserialize recipe ingredients.", error);
        }
    }

    private static JSONArray ingredientsToJson(List<RecipeIngredient> ingredients) throws JSONException {
        JSONArray details = new JSONArray();
        for (RecipeIngredient row : ingredients) {
            details.put(ingredientToJson(row));
        }
        return details;
    }

    private static List<RecipeIngredient> ingredientsFromJson(JSONArray details) throws JSONException {
        List<RecipeIngredient> ingredients = new ArrayList<>();
        if (details != null) {
            for (int i = 0; i < details.length(); i++) {
                ingredients.add(ingredientFromJson(details.getJSONObject(i)));
            }
        }
        return ingredients;
    }

    private static JSONObject ingredientToJson(RecipeIngredient value) throws JSONException {

        JSONObject json = new JSONObject();

        // Sastojak i njegova kolicina se cuvaju odvojeno od jedinice mere.
        Ingredient ingredient = value.getIngredient();
        JSONObject ingredientJson = new JSONObject();

        ingredientJson.put("id", ingredient.getId());
        ingredientJson.put("name", ingredient.getName());
        ingredientJson.put("categoryId", ingredient.getCategoryId());
        ingredientJson.put("defaultUnitId", ingredient.getDefaultUnitId());
        ingredientJson.put("kind", ingredient.getKind().name());
        // JSON null razlikuje nepoznate alergene od poznate, prazne liste alergena.
        Object allergenIds = JSONObject.NULL;
        if (ingredient.getAllergenIds() != null) allergenIds = new JSONArray(ingredient.getAllergenIds());
        ingredientJson.put("allergenIds", allergenIds);

        json.put("ingredient", ingredientJson);
        json.put("quantity", value.getQuantity());

        // Jedinica mere je opcioni ugnjezdeni objekat.
        MeasurementUnit unit = value.getUnit();

        if (unit != null) {
            JSONObject unitJson = new JSONObject();

            unitJson.put("id", unit.getId());
            unitJson.put("name", unit.getName());
            unitJson.put("abbreviation", unit.getAbbreviation());

            json.put("unit", unitJson);
        }

        return json;
    }

    private static RecipeIngredient ingredientFromJson(JSONObject json) throws JSONException {

        // Obnavljanje sastojka, ukljucujuci reference na alergene
        JSONObject ingredientJson = json.getJSONObject("ingredient");

        Ingredient ingredient = new Ingredient(
                ingredientJson.getString("id"),
                ingredientJson.getString("name"),
                getString(ingredientJson, "categoryId"),
                getString(ingredientJson, "defaultUnitId"),
                IngredientKind.valueOf(ingredientJson.getString("kind")),
                allergenIdsFromJson(ingredientJson)
        );

        MeasurementUnit unit = null;
        JSONObject unitJson = json.optJSONObject("unit");

        if (unitJson != null) {
            unit = new MeasurementUnit(
                    unitJson.getString("id"),
                    unitJson.getString("name"),
                    unitJson.getString("abbreviation")
            );
        }

        return new RecipeIngredient(
                getDouble(json, "quantity"),
                ingredient,
                unit
        );
    }


    // Null lista i prazna lista imaju razlicito znacenje i moraju ostati razdvojene.
    private static List<String> allergenIdsFromJson(JSONObject json) throws JSONException {

        if (json.isNull("allergenIds")) return null;

        JSONArray values = json.getJSONArray("allergenIds");
        List<String> ids = new ArrayList<>();

        for (int i = 0; i < values.length(); i++) {
            ids.add(values.getString(i));
        }

        return ids;
    }


    // ===== Koraci pripreme =====

    private static JSONObject stepToJson(RecipeStep step) throws JSONException {

        JSONObject json = new JSONObject();

        // Pozicija odredjuje redosled koraka, a tip i trajanje se koriste u rezimu kuvanja.
        json.put("position", step.getPosition());
        json.put("title", step.getTitle());
        json.put("description", step.getDescription());
        json.put("durationMinutes", step.getDurationMinutes());
        json.put("preparationType", step.getPreparationType().name());
        json.put("photos", photosToJson(step.getPhotos()));

        return json;
    }

    private static RecipeStep stepFromJson(JSONObject json) throws JSONException {

        RecipeStep step = new RecipeStep(
                json.getInt("position"),
                getString(json, "title"),
                getString(json, "description"),
                getInteger(json, "durationMinutes"),
                PreparationType.valueOf(json.getString("preparationType"))
        );

        step.setPhotos(photosFromJson(json.getJSONArray("photos")));

        return step;
    }


    // ===== Pomocne metode =====

    // isNull pokriva i nepostojeci kljuc i eksplicitnu JSON null vrednost.
    private static String getString(JSONObject json, String key) throws JSONException {

        return json.isNull(key) ? null : json.getString(key);
    }

    private static Double getDouble(JSONObject json, String key) throws JSONException {

        return json.isNull(key) ? null : json.getDouble(key);
    }

    private static Integer getInteger(JSONObject json, String key) throws JSONException {

        return json.isNull(key) ? null : json.getInt(key);
    }

}
