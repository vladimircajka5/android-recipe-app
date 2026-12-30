package com.siit.recipeapp.notifications;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.net.Uri;
import android.service.notification.StatusBarNotification;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.remote.UserDataSession;

public final class SystemNotificationHelper {
    private static final String SHOPPING_CHANNEL = "shopping_reminder_alerts";
    private static final String SHOPPING_TAG = "shopping_reminder_owner:";
    private static final String EXPIRY_CHANNEL = "pantry_expiry_reminders";
    private static final String EXPIRY_TAG = "pantry_expiry_owner:";
    private static final String PROPOSAL_CHANNEL = "category_proposals";
    private static final String PROPOSAL_TAG = "proposal_notification_";
    private static final String REPORT_CHANNEL = "report_decisions";
    private static final String REPORT_TAG = "report_decision_owner:";
    private SystemNotificationHelper() {
    }
    public static void createChannels(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);

        if (manager == null) {
            return;
        }

        NotificationChannel channel =
                new NotificationChannel(
                        PROPOSAL_CHANNEL,
                        context.getString(R.string.notification_channel_proposals),
                        NotificationManager.IMPORTANCE_DEFAULT);

        channel.setDescription(context.getString(R.string.notification_channel_proposals_description));

        manager.createNotificationChannel(channel);

        NotificationChannel shopping = new NotificationChannel(SHOPPING_CHANNEL,
                context.getString(R.string.shopping_reminder_channel), NotificationManager.IMPORTANCE_DEFAULT);
        shopping.setDescription(context.getString(R.string.shopping_reminder_channel_description));
        shopping.enableVibration(true);
        manager.createNotificationChannel(shopping);

        NotificationChannel expiry = new NotificationChannel(EXPIRY_CHANNEL,
                context.getString(R.string.notification_channel_pantry_expiry), NotificationManager.IMPORTANCE_DEFAULT);
        expiry.setDescription(context.getString(R.string.notification_channel_pantry_expiry_description));
        expiry.enableVibration(true);
        manager.createNotificationChannel(expiry);

        NotificationChannel reports = new NotificationChannel(REPORT_CHANNEL,
                context.getString(R.string.notification_channel_reports), NotificationManager.IMPORTANCE_DEFAULT);
        reports.setDescription(context.getString(R.string.notification_channel_reports_description));
        reports.enableVibration(true);
        manager.createNotificationChannel(reports);
    }

    public static void showProposal(Context context, AppNotification notification) {
        showDecision(context, notification, PROPOSAL_CHANNEL, PROPOSAL_TAG + notification.getId());
    }

    public static void showReportNotification(Context context, AppNotification notification) {
        String tag = REPORT_TAG + notification.getOwnerId() + "/" + notification.getId();
        showDecision(context, notification, REPORT_CHANNEL, tag);
    }

    private static void showDecision(Context context, AppNotification notification,
                                     String channel, String tag) {
        if (!notification.getOwnerId().equals(UserDataSession.currentOwnerId(context))) {
            return;
        }

        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {

            return;
        }

        NotificationManager manager = context.getSystemService(NotificationManager.class);

        if (manager == null || !manager.areNotificationsEnabled()) {
            return;
        }

        Intent intent = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(
                        context,
                        channel)
                        .setSmallIcon(R.drawable.ic_home_notifications)
                        .setContentTitle(notification.getTitle())
                        .setContentText(notification.getMessage())
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(notification.getMessage()))
                        .setColor(ContextCompat.getColor(context, R.color.app_primary))
                        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                        .setWhen(notification.getCreatedAt())
                        .setContentIntent(pendingIntent)
                        .setAutoCancel(true);

        manager.notify(tag, 1, builder.build());
    }

    public static void clearProposalNotifications(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);

        if (manager == null) {
            return;
        }
        for (StatusBarNotification notification : manager.getActiveNotifications()) {
            String tag = notification.getTag();
            if (tag != null && tag.startsWith(PROPOSAL_TAG)) {
                manager.cancel(tag, notification.getId());
            }
        }
    }


    static void showShoppingReminder(Context context, AppNotification notification) {
        showReminder(context, notification, SHOPPING_CHANNEL, SHOPPING_TAG, R.drawable.ic_nav_shopping);
    }

    static void showPantryExpiry(Context context, AppNotification notification) {
        showReminder(context, notification, EXPIRY_CHANNEL, EXPIRY_TAG, R.drawable.ic_nav_pantry);
    }

    private static void showReminder(Context context, AppNotification notification,
                                     String channel, String prefix, int icon) {
        String ownerId = notification.getOwnerId();
        if (!ownerId.equals(UserDataSession.currentOwnerId(context))
                || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) {
            return;
        }

        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openApp = PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channel)
                .setSmallIcon(icon)
                .setContentTitle(notification.getTitle())
                .setContentText(notification.getMessage())
                .setStyle(new NotificationCompat.BigTextStyle().bigText(notification.getMessage()))
                .setColor(ContextCompat.getColor(context, R.color.app_primary))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setWhen(notification.getCreatedAt())
                .setContentIntent(openApp)
                .setAutoCancel(true);

        manager.notify(prefix + ownerId + "/" + notification.getId(), 1, builder.build());
    }

    public static void clearOtherOwnersReportNotifications(Context context, String ownerId) {
        clearOtherOwnersNotifications(context, ownerId, REPORT_TAG);
    }

    static void clearOtherOwnersShoppingReminders(Context context, String ownerId) {
        clearOtherOwnersNotifications(context, ownerId, SHOPPING_TAG);
    }

    static void clearOtherOwnersPantryExpiryReminders(Context context, String ownerId) {
        clearOtherOwnersNotifications(context, ownerId, EXPIRY_TAG);
    }

    private static void clearOtherOwnersNotifications(Context context, String ownerId, String prefix) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        for (StatusBarNotification notification : manager.getActiveNotifications()) {
            String tag = notification.getTag();
            if (tag != null && tag.startsWith(prefix)
                    && (ownerId == null || !tag.startsWith(prefix + ownerId + "/"))) {
                manager.cancel(tag, notification.getId());
            }
        }
    }

    public static void showTimer(Context context, AppNotification notification) {
        if (!notification.getOwnerId().equals(UserDataSession.currentOwnerId(context))) return;
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return;

        String channelId = "cooking_timer_alerts";
        NotificationChannel channel = new NotificationChannel(channelId,
                context.getString(R.string.cooking_timer_channel), NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.cooking_timer_channel_description));
        Uri sound = Uri.parse("android.resource://"
                + context.getPackageName() + "/raw/cooking_timer");

        channel.setSound(sound, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build());
        manager.createNotificationChannel(channel);

        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pending = PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_timer)
                .setContentTitle(notification.getTitle())
                .setContentText(notification.getMessage())
                .setStyle(new NotificationCompat.BigTextStyle().bigText(notification.getMessage()))
                .setColor(ContextCompat.getColor(context, R.color.app_primary))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setWhen(notification.getCreatedAt())
                .setContentIntent(pending)
                .setAutoCancel(true);

        manager.notify(notification.getId(), 1, builder.build());
    }

}