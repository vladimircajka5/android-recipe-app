package com.siit.recipeapp.data.model.notification;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
public final class AppNotification {
    private final String id;
    private final String ownerId;
    private final NotificationType type;
    private final String title;
    private final String message;
    private final String referenceId;
    private final long createdAt;
    private final Long readAt;
    private final boolean adminOnly;

    public AppNotification(
            @NonNull String id,
            @NonNull String ownerId,
            @NonNull NotificationType type,
            @NonNull String title,
            @NonNull String message,
            @Nullable String referenceId,
            long createdAt,
            @Nullable Long readAt,
            boolean adminOnly) {

        this.id = id;
        this.ownerId = ownerId;
        this.type = type;
        this.title = title;
        this.message = message;
        this.referenceId = referenceId;
        this.createdAt = createdAt;
        this.readAt = readAt;
        this.adminOnly = adminOnly;
    }

    public String getId() {
        return id;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    @Nullable
    public String getReferenceId() {
        return referenceId;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    @Nullable
    public Long getReadAt() {
        return readAt;
    }

    public boolean isAdminOnly() {
        return adminOnly;
    }

    public boolean isRead() {
        return readAt != null;
    }
}
