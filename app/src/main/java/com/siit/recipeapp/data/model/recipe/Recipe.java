package com.siit.recipeapp.data.model.recipe;

import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.catalog.DietType;
import com.siit.recipeapp.data.model.catalog.DishType;
import com.siit.recipeapp.data.model.catalog.MealType;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.media.MediaAsset;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// S1 Predstavlja recept sa podacima, sastojcima i koracima pripreme.
public class Recipe {

    // Svojstva

    private final String id;
    private String title;
    private String description;
    private String story;
    private int servings;
    private int preparationMinutes;
    private final LocalDateTime createdAt;
    private final String authorId;
    private final String authorUsername;
    private String originalRecipeId;
    private String modificationDescription;

    // Veze

    private Location authorLocation;
    private Location origin;
    private DishType dishType;
    private MealType mealType;
    private DietType dietType;
    private MediaAsset mainPhoto;
    private List<MediaAsset> additionalPhotos;
    private MediaAsset video;
    private List<RecipeIngredient> ingredients;
    private List<RecipeStep> steps;
    private List<Allergen> allergens;


    // Constructor

    public Recipe(String id, String title, int servings,
                  int preparationMinutes, LocalDateTime createdAt,
                  String authorId, String authorUsername) {

        this.id = id;
        this.title = title;
        this.servings = servings;
        this.preparationMinutes = preparationMinutes;
        this.createdAt = createdAt;
        this.authorId = authorId;
        this.authorUsername = authorUsername;

        this.additionalPhotos = new ArrayList<>();
        this.ingredients = new ArrayList<>();
        this.steps = new ArrayList<>();
        this.allergens = new ArrayList<>();
    }


    // ===== Getters =====

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getStory() {
        return story;
    }

    public int getServings() {
        return servings;
    }

    public int getPreparationMinutes() {
        return preparationMinutes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getAuthorId() {
        return authorId;
    }

    public String getAuthorUsername() {
        return authorUsername;
    }

    public String getOriginalRecipeId() {
        return originalRecipeId;
    }

    public String getModificationDescription() {
        return modificationDescription;
    }

    public Location getAuthorLocation() {
        return authorLocation;
    }

    public Location getOrigin() {
        return origin;
    }

    public DishType getDishType() {
        return dishType;
    }

    public MealType getMealType() {
        return mealType;
    }

    public DietType getDietType() {
        return dietType;
    }

    public MediaAsset getMainPhoto() {
        return mainPhoto;
    }

    public List<MediaAsset> getAdditionalPhotos() {
        return additionalPhotos;
    }

    public MediaAsset getVideo() {
        return video;
    }

    public List<RecipeIngredient> getIngredients() {
        return ingredients;
    }

    public List<RecipeStep> getSteps() {
        return steps;
    }

    public List<Allergen> getAllergens() {
        return allergens;
    }


    // ===== Setters =====

    public void setTitle(String title) {
        this.title = title;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setStory(String story) {
        this.story = story;
    }

    public void setServings(int servings) {
        this.servings = servings;
    }

    public void setPreparationMinutes(int preparationMinutes) {
        this.preparationMinutes = preparationMinutes;
    }

    public void setOriginalRecipeId(String originalRecipeId) {
        this.originalRecipeId = originalRecipeId;
    }

    public void setModificationDescription(String modificationDescription) {
        this.modificationDescription = modificationDescription;
    }

    public void setAuthorLocation(Location authorLocation) {
        this.authorLocation = authorLocation;
    }

    public void setOrigin(Location origin) {
        this.origin = origin;
    }

    public void setDishType(DishType dishType) {
        this.dishType = dishType;
    }

    public void setMealType(MealType mealType) {
        this.mealType = mealType;
    }

    public void setDietType(DietType dietType) {
        this.dietType = dietType;
    }

    public void setMainPhoto(MediaAsset mainPhoto) {
        this.mainPhoto = mainPhoto;
    }

    public void setAdditionalPhotos(List<MediaAsset> additionalPhotos) {
        this.additionalPhotos = additionalPhotos;
    }

    public void setVideo(MediaAsset video) {
        this.video = video;
    }

    public void setIngredients(List<RecipeIngredient> ingredients) {
        this.ingredients = ingredients;
    }

    public void setSteps(List<RecipeStep> steps) {
        this.steps = steps;
    }

    public void setAllergens(List<Allergen> allergens) {
        this.allergens = allergens;
    }
}
