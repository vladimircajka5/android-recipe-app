package com.siit.recipeapp.data.model.account;

import com.siit.recipeapp.data.model.location.Location;

// S1 Podaci dostupni na javnom profilu korisnika.
public final class PublicProfile {

    // Svojstva

    public final String userId;
    public final String username;
    public final String biography;
    public final String imageUrl;
    public final Location location;


    // Constructor

    public PublicProfile(String userId, String username, String biography,
                         String imageUrl, Location location) {
        this.userId = userId;
        this.username = username;
        this.biography = biography;
        this.imageUrl = imageUrl;
        this.location = location;
    }
}
