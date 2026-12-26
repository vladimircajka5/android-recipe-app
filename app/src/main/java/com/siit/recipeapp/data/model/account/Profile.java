package com.siit.recipeapp.data.model.account;

import com.siit.recipeapp.data.model.location.Location;

// S1 Podaci korisnickog profila.
public class Profile {

    // Svojstva

    private String userId;
    private String username;
    private String biography;
    private Location location;


    // Constructor

    public Profile(String biography, Location location) {
        this(null, null, biography, location);
    }

    public Profile(String userId, String username, String biography, Location location) {
        this.userId = userId;
        this.username = username;
        this.biography = biography;
        this.location = location;
    }


    // ===== Getters =====

    public String getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getBiography() {
        return biography;
    }

    public Location getLocation() {
        return location;
    }


    // ===== Setters =====

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public void setBiography(String biography) {
        this.biography = biography;
    }

    public void setLocation(Location location) {
        this.location = location;
    }
}
