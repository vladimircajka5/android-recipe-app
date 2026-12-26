package com.siit.recipeapp.data.repository;

// Definise atomsku zamenu reference profilne fotografije.
public interface ProfileImageRepository {

    // Zamena URL-a uz vracanje prethodne vrednosti nakon potvrde servera.
    // Poziva se van glavne niti jer operacija ceka zavrsetak transakcije.
    String replaceImageUrl(String ownerId, String imageUrl) throws Exception;

}
