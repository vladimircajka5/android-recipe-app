package com.siit.recipeapp.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;

@Entity(tableName = "comment_photos", primaryKeys = {"ownerId", "recipeId", "commentId", "fileName"})
public final class CommentPhotoEntity {
    @NonNull public final String ownerId;
    @NonNull public final String recipeId;
    @NonNull public final String commentId;
    @NonNull public final String fileName;
    public final int displayOrder;

    public CommentPhotoEntity(@NonNull String ownerId, @NonNull String recipeId, @NonNull String commentId,
                              @NonNull String fileName, int displayOrder) {
        this.ownerId = ownerId;
        this.recipeId = recipeId;
        this.commentId = commentId;
        this.fileName = fileName;
        this.displayOrder = displayOrder;
    }
}
