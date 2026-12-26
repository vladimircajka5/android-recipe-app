package com.siit.recipeapp.data.model.account;

// Osnovni podaci administratora za upravljanje ulogama
public final class AdminAccount {

    public final String userId;
    public final String username;
    public final String email;

    public AdminAccount(String userId, String username, String email) {
        this.userId = userId;
        this.username = username;
        this.email = email;
    }
}
