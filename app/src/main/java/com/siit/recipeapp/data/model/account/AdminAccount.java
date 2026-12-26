package com.siit.recipeapp.data.model.account;

// S1 Osnovni podaci administratora za upravljanje ulogama
public final class AdminAccount {

    // Svojstva

    public final String userId;
    public final String username;
    public final String email;


    // Constructor

    public AdminAccount(String userId, String username, String email) {
        this.userId = userId;
        this.username = username;
        this.email = email;
    }
}
