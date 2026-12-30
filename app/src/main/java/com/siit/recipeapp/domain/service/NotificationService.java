package com.siit.recipeapp.domain.service;

import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;

import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.repository.NotificationRepository;

import java.util.List;
import java.util.Objects;

public final class NotificationService {

    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public LiveData<List<AppNotification>> observeNotifications() {
        return repository.observeNotifications();
    }

    public LiveData<Integer> observeUnreadCount() {
        return repository.observeUnreadCount();
    }

    @WorkerThread
    public boolean saveNotification(AppNotification notification) {
        if (notification == null) {
            throw new IllegalArgumentException("Notification is required.");
        }

        validateId(notification.getId());

        if (notification.getTitle().trim().isEmpty()) {
            throw new IllegalArgumentException("Notification title is required.");
        }

        if (notification.getMessage().trim().isEmpty()) {
            throw new IllegalArgumentException("Notification message is required.");
        }

        if (notification.getCreatedAt() <= 0) {
            throw new IllegalArgumentException("Invalid notification date.");
        }
        return repository.insert(notification);
    }

    @WorkerThread
    public boolean markAsRead(String notificationId) {
        validateId(notificationId);
        return repository.updateReadStatus(notificationId, System.currentTimeMillis());
    }

    @WorkerThread
    public boolean markAsUnread(String notificationId) {
        validateId(notificationId);
        return repository.updateReadStatus(notificationId, null);
    }

    @WorkerThread
    public List<AppNotification> syncModerationNotifications(NotificationType type, List<AppNotification> notifications) {
        return repository.syncModerationNotifications(type, Objects.requireNonNull(notifications));
    }

    private void validateId(String notificationId) {
        if (notificationId == null || notificationId.trim().isEmpty()) {
            throw new IllegalArgumentException("Notification ID is required.");
        }
    }
}