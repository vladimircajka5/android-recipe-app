package com.siit.recipeapp.data.model.account;

import com.siit.recipeapp.data.model.location.Location;

// S1 Podaci o trenutno prijavljenom korisniku
public final class CurrentProfile {

    // Svojstva

    private final String userId;
    private final String username;
    private final Location location;


    // Constructor

    public CurrentProfile(String userId, String username, Location location) {
        this.userId = userId;
        this.username = username;
        this.location = location;
    }


    // ===== Getters =====

    public String getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public Location getLocation() {
        return location;
    }
}
