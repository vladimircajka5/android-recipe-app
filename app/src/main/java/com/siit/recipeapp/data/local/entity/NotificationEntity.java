package com.siit.recipeapp.data.local.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;

@Entity(
        tableName = "notifications",
        primaryKeys = {"ownerId", "id"},
        indices = {
                @Index(value = {"ownerId", "createdAt"})
        }
)
public class NotificationEntity {

    @NonNull
    public final String ownerId;

    @NonNull
    public final String id;

    @NonNull
    public final String type;

    @NonNull
    public final String title;

    @NonNull
    public final String message;

    @Nullable
    public final String referenceId;

    public final long createdAt;

    @Nullable
    public final Long readAt;

    public final boolean adminOnly;

    public NotificationEntity(
            @NonNull String ownerId,
            @NonNull String id,
            @NonNull String type,
            @NonNull String title,
            @NonNull String message,
            @Nullable String referenceId,
            long createdAt,
            @Nullable Long readAt,
            boolean adminOnly) {

        this.ownerId = ownerId;
        this.id = id;
        this.type = type;
        this.title = title;
        this.message = message;
        this.referenceId = referenceId;
        this.createdAt = createdAt;
        this.readAt = readAt;
        this.adminOnly = adminOnly;
    }
}
