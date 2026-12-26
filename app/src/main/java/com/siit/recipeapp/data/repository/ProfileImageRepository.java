package com.siit.recipeapp.data.repository;

// S1 Definise atomsku zamenu reference profilne fotografije.
public interface ProfileImageRepository {

    // Zamena URL-a uz vracanje prethodne vrednosti nakon potvrde servera.
    String replaceImageUrl(String ownerId, String imageUrl) throws Exception;

}
