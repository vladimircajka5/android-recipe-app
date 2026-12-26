package com.siit.recipeapp.domain.recipe;

import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.media.MediaPurpose;
import com.siit.recipeapp.data.model.media.MediaType;
import com.siit.recipeapp.data.model.recipe.PreparationType;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.domain.location.LocationValidator;

import java.net.URI;
import java.util.List;

// S1 Proverava podatke recepta, sastojaka, koraka pripreme i medija.
public final class RecipeValidator {

    // Constructor

    private RecipeValidator() {
    }


    // ===== Validacija recepta =====

    // Pronalazenje prve greske u podacima recepta
    public static String getValidationError(Recipe recipe) {
        return getValidationError(recipe, false);
    }

    // Lokalni URI je dozvoljen samo dok se fotografija jos nije poslala.
    public static String getDraftValidationError(Recipe recipe) {
        return getValidationError(recipe, true);
    }

    private static String getValidationError(Recipe recipe, boolean draft) {

        // Postojanje recepta i osnovni identifikatori
        if (recipe == null) return "Recipe does not exist.";

        if (isBlank(recipe.getId())
                || isBlank(recipe.getAuthorId())
                || isBlank(recipe.getAuthorUsername())
                || recipe.getCreatedAt() == null) {
            return "Invalid recipe information.";
        }

        // Osnovni podaci
        if (isBlank(recipe.getTitle())) return "Enter a recipe title.";

        if (recipe.getServings() <= 0) return "Enter a valid number of servings.";

        if (recipe.getPreparationMinutes() < 0) return "Enter a valid preparation time.";

        if (recipe.getDishType() == null
                || recipe.getMealType() == null
                || recipe.getDietType() == null) {
            return "Select all recipe types.";
        }

        // Lokacije autora i porekla recepta
        if (recipe.getOrigin() != null
                && !LocationValidator.isValid(recipe.getOrigin())) {
            return "Invalid recipe origin.";
        }

        Location authorLocation = recipe.getAuthorLocation();
        if (authorLocation != null && !LocationValidator.areCoordinatesValid(
                authorLocation.getLatitude(),
                authorLocation.getLongitude())) {
            return "Invalid author location.";
        }

        // Fotografije i video
        if (!isPhotoValid(recipe.getMainPhoto(), MediaPurpose.RECIPE_MAIN_PHOTO, draft)) {
            return "Select a valid main photo.";
        }

        if (!arePhotosValid(recipe.getAdditionalPhotos(), MediaPurpose.RECIPE_ADDITIONAL_PHOTO, draft)) {
            return "Invalid additional photos.";
        }

        if (recipe.getVideo() != null
                && !isMediaValid(recipe.getVideo(), MediaType.VIDEO, MediaPurpose.RECIPE_VIDEO)) {
            return "Invalid recipe video.";
        }

        // Sastojci, koraci i alergeni
        if (!areIngredientsValid(recipe.getIngredients())) return "Invalid recipe ingredients.";

        if (!areStepsValid(recipe.getSteps(), draft)) return "Invalid preparation steps.";

        if (recipe.getAllergens() == null || recipe.getAllergens().contains(null)) return "Invalid recipe allergens.";

        // Veza sa originalnim receptom
        if (recipe.getId().equals(recipe.getOriginalRecipeId())) return "Recipe cannot be its own original.";

        return null;
    }


    // ===== Validacija namirnica =====

    public static boolean areIngredientsValid(List<RecipeIngredient> ingredients) {

        if (ingredients == null) return false;

        for (RecipeIngredient ingredient : ingredients) {
            if (!isIngredientValid(ingredient)) return false;
        }

        return true;
    }

    public static boolean isIngredientValid(RecipeIngredient ingredient) {

        if (ingredient == null
                || ingredient.getIngredient() == null
                || isBlank(ingredient.getIngredient().getId())) {
            return false;
        }

        Double quantity = ingredient.getQuantity();

        // Kolicina moze biti opciona
        if (quantity == null) return true;

        return quantity > 0
                && !Double.isNaN(quantity)
                && !Double.isInfinite(quantity)
                && ingredient.getUnit() != null
                && !isBlank(ingredient.getUnit().getId());
    }


    // ===== Validacija koraka =====

    private static boolean areStepsValid(List<RecipeStep> steps, boolean draft) {

        if (steps == null || steps.isEmpty()) return false;

        for (int i = 0; i < steps.size(); i++) {

            RecipeStep step = steps.get(i);

            if (!isStepValid(step, draft)) return false;

            // Redosled koraka pocinje od 1
            if (step.getPosition() != i + 1) return false;
        }

        return true;
    }

    private static boolean isStepValid(RecipeStep step, boolean draft) {

        if (step == null || step.getPreparationType() == null) return false;

        if (step.getPosition() <= 0) return false;

        if (!arePhotosValid(step.getPhotos(), MediaPurpose.RECIPE_STEP_PHOTO, draft)) return false;

        // Trajanje je opciono samo za pripremu bez toplote i ostale tipove.
        Integer duration = step.getDurationMinutes();

        if (duration == null) {
            return step.getPreparationType() == PreparationType.NO_HEAT
                    || step.getPreparationType() == PreparationType.OTHER;
        }

        return duration > 0;
    }


    // ===== Validacija medija =====

    private static boolean arePhotosValid(List<MediaAsset> photos, MediaPurpose purpose, boolean draft) {

        if (photos == null) return false;

        for (MediaAsset photo : photos) {
            if (!isPhotoValid(photo, purpose, draft)) return false;
        }

        return true;
    }

    private static boolean isPhotoValid(MediaAsset photo, MediaPurpose purpose, boolean draft) {

        // Sacuvana fotografija mora imati udaljeni HTTPS URL.
        if (isMediaValid(photo, MediaType.IMAGE, purpose)) return true;

        // Lokalni URI je dozvoljen samo pre postavljanja fotografije.
        return draft && photo != null
                && photo.getMediaType() == MediaType.IMAGE
                && photo.getPurpose() == purpose
                && isLocalPhoto(photo.getUri());
    }

    private static boolean isLocalPhoto(String value) {

        if (isBlank(value)) return false;

        try {
            URI uri = URI.create(value);
            return "content".equals(uri.getScheme()) && uri.getAuthority() != null;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private static boolean isMediaValid(MediaAsset media, MediaType type, MediaPurpose purpose) {

        return media != null
                && media.getMediaType() == type
                && media.getPurpose() == purpose
                && isSharedUrl(media.getUri());
    }

    private static boolean isSharedUrl(String value) {

        if (isBlank(value)) return false;

        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }


    // ===== Zajednicke pomocne metode =====

    private static boolean isBlank(String value) {

        return value == null || value.trim().isEmpty();
    }

}
