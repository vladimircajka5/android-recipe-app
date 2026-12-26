package com.siit.recipeapp.data.model.recipe;

import com.siit.recipeapp.data.model.media.MediaAsset;

import java.util.ArrayList;
import java.util.List;

// S1 Predstavlja pojedinacni korak pripreme recepta.
public class RecipeStep {

    // Svojstva

    private int position;
    private String title;
    private String description;
    private Integer durationMinutes;

    // Veze

    private PreparationType preparationType;
    private List<MediaAsset> photos;


    // Constructor

    public RecipeStep(int position, String title,
                      String description, Integer durationMinutes,
                      PreparationType preparationType) {

        this.position = position;
        this.title = title;
        this.description = description;
        this.durationMinutes = durationMinutes;
        this.preparationType = preparationType;

        this.photos = new ArrayList<>();
    }


    // ===== Getters =====

    public int getPosition() {
        return position;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public PreparationType getPreparationType() {
        return preparationType;
    }

    public List<MediaAsset> getPhotos() {
        return photos;
    }


    // ===== Setters =====

    public void setPosition(int position) {
        this.position = position;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setDurationMinutes(Integer durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public void setPreparationType(PreparationType preparationType) {
        this.preparationType = preparationType;
    }

    public void setPhotos(List<MediaAsset> photos) {
        this.photos = photos;
    }
}
