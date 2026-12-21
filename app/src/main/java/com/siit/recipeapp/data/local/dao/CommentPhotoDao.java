package com.siit.recipeapp.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.siit.recipeapp.data.local.entity.CommentPhotoEntity;

import java.util.List;

@Dao
public interface CommentPhotoDao {
    @Query("SELECT * FROM comment_photos WHERE ownerId = :ownerId AND recipeId = :recipeId " +
            "AND commentId = :commentId ORDER BY displayOrder")
    List<CommentPhotoEntity> getPhotosForComment(String ownerId, String recipeId, String commentId);

    @Insert
    void insertAll(List<CommentPhotoEntity> photos);

    @Query("DELETE FROM comment_photos WHERE ownerId = :ownerId AND recipeId = :recipeId AND commentId = :commentId")
    void deleteForComment(String ownerId, String recipeId, String commentId);
}
