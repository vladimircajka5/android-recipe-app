package com.siit.recipeapp.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.UUID;

// Predstavlja lokalno sacuvan korisnicki profil.
@Entity(tableName = "user_profiles")
public final class UserProfileEntity {

    // Svojstva

    @PrimaryKey
    @NonNull
    public String ownerId;

    @NonNull
    public String username = "";

    public String biography;
    public String country;
    public String region;
    public String city;
    public Double latitude;
    public Double longitude;

    // Putanja slike dostupne na ovom uredjaju
    public String localImageUri;

    // Sinhronizacija

    @NonNull
    public String syncState = "SYNCED";

    public long updatedAt;

    // Oznaka izmene koja se proverava pri potvrdi sinhronizacije.
    @NonNull
    @ColumnInfo(defaultValue = "''")
    public String localRevision = UUID.randomUUID().toString();


    // Constructor

    public UserProfileEntity() {
    }
}
