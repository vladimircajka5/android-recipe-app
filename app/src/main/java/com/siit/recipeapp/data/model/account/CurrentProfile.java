package com.siit.recipeapp.data.model.account;

import com.siit.recipeapp.data.model.location.Location;

public final class CurrentProfile {

    private final String userId;
    private final String username;
    private final Location location;

    public CurrentProfile(String userId, String username, Location location) {
        this.userId = userId;
        this.username = username;
        this.location = location;
    }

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
