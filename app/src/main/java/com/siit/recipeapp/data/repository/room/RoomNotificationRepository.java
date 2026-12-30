package com.siit.recipeapp.data.repository.room;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.dao.NotificationDao;
import com.siit.recipeapp.data.local.entity.NotificationEntity;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.NotificationRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class RoomNotificationRepository implements NotificationRepository {
    private final RecipeDatabase database;
    private final NotificationDao notificationDao;
    private final Context context;
    private final String ownerId;
    private final boolean isAdmin;

    public RoomNotificationRepository(
            RecipeDatabase database,
            Context context,
            String ownerId,
            UserRole role) {
        this.database = database;
        this.notificationDao = database.notificationDao();
        this.context = context.getApplicationContext();
        this.ownerId = ownerId;
        this.isAdmin = role == UserRole.ADMIN;

        requireActiveOwner();
    }

    private boolean isActiveOwner() {
        return ownerId != null && ownerId.equals(UserDataSession.currentOwnerId(context));
    }

    private void requireActiveOwner() {
        if (!isActiveOwner()) {
            throw new IllegalStateException("Sign in again to access notifications.");
        }
    }

    @Override
    public LiveData<List<AppNotification>> observeNotifications() {

        return Transformations.map(
                notificationDao.observeForOwner(ownerId, isAdmin),
                entities -> {

                    if (!isActiveOwner()) {
                        return Collections.<AppNotification>emptyList();
                    }

                    List<AppNotification> notifications = new ArrayList<>(entities.size());

                    for (NotificationEntity entity : entities) {
                        notifications.add(toModel(entity));
                    }

                    return notifications;
                }
        );
    }

    @Override
    public LiveData<Integer> observeUnreadCount() {
        return Transformations.map(
                notificationDao.observeUnreadCount(ownerId, isAdmin),
                count -> isActiveOwner() ? count : 0
        );
    }

    @WorkerThread
    @Override
    public boolean insert(AppNotification notification) {
        requireActiveOwner();

        if (!ownerId.equals(notification.getOwnerId())) {
            throw new IllegalArgumentException(
                    "Invalid notification owner.");
        }

        if (notification.isAdminOnly() && !isAdmin) {
            throw new IllegalStateException(
                    "Administrator access is required.");
        }

        return notificationDao.insert(toEntity(notification)) != -1L;
    }

    @WorkerThread
    @Override
    public boolean updateReadStatus(String notificationId, @Nullable Long readAt) {
        requireActiveOwner();

        return notificationDao.updateReadStatus(
                ownerId,
                notificationId,
                readAt,
                isAdmin
        ) > 0;
    }

    @WorkerThread
    @Override
    public List<AppNotification> syncModerationNotifications(NotificationType type, List<AppNotification> notifications) {
        requireActiveOwner();
        if (type != NotificationType.REPORT && type != NotificationType.CONTENT_REMOVAL) {
            throw new IllegalArgumentException("Invalid moderation notification type.");
        }

        List<NotificationEntity> entities = new ArrayList<>();

        for (AppNotification notification : notifications) {

            if (!ownerId.equals(notification.getOwnerId())) {
                throw new IllegalArgumentException("Invalid notification owner.");
            }

            if (notification.getType() != type || notification.isAdminOnly()) {
                throw new IllegalArgumentException("Invalid moderation notification.");
            }

            entities.add(toEntity(notification));
        }

        return database.runInTransaction(() -> {
            requireActiveOwner();
            Set<String> existingIds = new HashSet<>(notificationDao.getNotificationIds(ownerId, type.name()));
            notificationDao.deleteNotificationsByType(ownerId, type.name());
            if (!entities.isEmpty()) {
                notificationDao.insertAll(entities);
            }

            List<AppNotification> added = new ArrayList<>();
            for (AppNotification notification : notifications) {
                if (!existingIds.contains(notification.getId())) {
                    added.add(notification);
                }
            }
            return added;
        });
    }

    private static AppNotification toModel(NotificationEntity entity) {

        return new AppNotification(
                entity.id,
                entity.ownerId,
                NotificationType.valueOf(entity.type),
                entity.title,
                entity.message,
                entity.referenceId,
                entity.createdAt,
                entity.readAt,
                entity.adminOnly
        );
    }

    private static NotificationEntity toEntity(AppNotification notification) {

        return new NotificationEntity(
                notification.getOwnerId(),
                notification.getId(),
                notification.getType().name(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getReferenceId(),
                notification.getCreatedAt(),
                notification.getReadAt(),
                notification.isAdminOnly()
        );
    }
}