package com.siit.recipeapp.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;

import java.util.List;

public interface NotificationRepository {
    LiveData<List<AppNotification>> observeNotifications();

    LiveData<Integer> observeUnreadCount();

    boolean insert(AppNotification notification);

    boolean updateReadStatus(String notificationId, @Nullable Long readAt);

    List<AppNotification> syncModerationNotifications(NotificationType type, List<AppNotification> notifications);
}
