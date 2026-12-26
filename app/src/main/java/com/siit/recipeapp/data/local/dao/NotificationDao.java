package com.siit.recipeapp.data.local.dao;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.siit.recipeapp.data.local.entity.NotificationEntity;

import java.util.List;

@Dao
public interface NotificationDao {

    @Query("SELECT * FROM notifications " +
            "WHERE ownerId = :ownerId " +
            "AND (adminOnly = 0 OR :isAdmin = 1) " +
            "ORDER BY createdAt DESC, id ASC")
    LiveData<List<NotificationEntity>> observeForOwner(String ownerId,  boolean isAdmin);

    @Query("SELECT COUNT(*) FROM notifications " +
            "WHERE ownerId = :ownerId " +
            "AND readAt IS NULL " +
            "AND (adminOnly = 0 OR :isAdmin = 1)")
    LiveData<Integer> observeUnreadCount(String ownerId, boolean isAdmin);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(NotificationEntity notification);

    @Query("UPDATE notifications " +
            "SET readAt = :readAt " +
            "WHERE ownerId = :ownerId AND id = :id " +
            "AND (adminOnly = 0 OR :isAdmin = 1)")
    int updateReadStatus(
            String ownerId,
            String id,
            @Nullable Long readAt,
            boolean isAdmin);

    @Query("SELECT id FROM notifications WHERE ownerId = :ownerId AND type = 'REPORT'")
    List<String> getReportNotificationIds(String ownerId);

    @Query("DELETE FROM notifications " +
            "WHERE ownerId = :ownerId AND type = 'REPORT'")
    void deleteReportNotifications(String ownerId);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insertAll(List<NotificationEntity> notifications);
}
