package com.siit.recipeapp.data.model.recipe;

import com.siit.recipeapp.data.model.media.MediaAsset;

import java.util.List;

public class RecipeStep {

    // Svojstva
    private int position;
    private String title;
    private String description;
    private Integer durationMinutes;

    // Veze
    private PreparationType preparationType;
    private List<MediaAsset> photos;

    public RecipeStep() {
    }

    public RecipeStep(int position, String title, String description, Integer durationMinutes, PreparationType preparationType, List<MediaAsset> photos) {
        this.position = position;
        this.title = title;
        this.description = description;
        this.durationMinutes = durationMinutes;
        this.preparationType = preparationType;
        this.photos = photos;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(Integer durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public PreparationType getPreparationType() {
        return preparationType;
    }

    public void setPreparationType(PreparationType preparationType) {
        this.preparationType = preparationType;
    }

    public List<MediaAsset> getPhotos() {
        return photos;
    }

    public void setPhotos(List<MediaAsset> photos) {
        this.photos = photos;
    }
}
