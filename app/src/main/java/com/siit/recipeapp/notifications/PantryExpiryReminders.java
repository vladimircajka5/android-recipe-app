package com.siit.recipeapp.notifications;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.InvalidationTracker;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.entity.IngredientEntity;
import com.siit.recipeapp.data.local.entity.PantryEntity;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.NotificationService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PantryExpiryReminders {
    private final Context context;
    private final RecipeDatabase database;
    private final ReminderAlarm alarms;
    private final SharedPreferences localReminders;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public PantryExpiryReminders(Context context, RecipeDatabase database) {
        this.context = context.getApplicationContext();
        this.database = database;
        this.alarms = new ReminderAlarm(this.context, PantryExpiryReceiver.class,
                PantryExpiryReceiver.ACTION_REMINDER, "pantry-expiry");
        this.localReminders = context.getSharedPreferences("pantry_expiry_reminders", Context.MODE_PRIVATE);
        executor.execute(() -> database.getInvalidationTracker().addObserver(
                new InvalidationTracker.Observer("pantry_items") {
                    @Override
                    public void onInvalidated(@NonNull Set<String> tables) {
                        refresh(false, () -> {});
                    }
                }));
    }

    public void updateExpiry(String ownerId, String itemId, @Nullable LocalDate expiry) {
        String key = ownerId + "/" + itemId;
        run(() -> {
            if (!ownerId.equals(UserDataSession.currentOwnerId(context))) {
                return;
            }
            PantryEntity item = database.pantryDao().findByIdForOwner(itemId, ownerId);
            if (item == null || !Objects.equals(expiry, item.expirationDate)) {
                return;
            }

            LocalDateTime now = LocalDateTime.now();
            LocalDateTime trigger = nextAlertOnSave(expiry, now);
            if (trigger == null || trigger.equals(now)) {
                forget(key);
                if (trigger != null) {
                    notifyIfCurrent(ownerId, itemId, expiry);
                }
                return;
            }

            String date = expiry.toString();
            localReminders.edit().putString(key, date).apply();
            alarms.schedule(key, date, toMillis(trigger));
        }, () -> {});
    }

    public void refreshSession() {
        SystemNotificationHelper.clearOtherOwnersPantryExpiryReminders(
                context, UserDataSession.currentOwnerId(context));
        refresh(false, () -> {});
    }

    void refresh(boolean rebooted, Runnable onComplete) {
        run(() -> refreshAlarms(rebooted), onComplete);
    }

    private void refreshAlarms(boolean rebooted) {
        String owner = UserDataSession.currentOwnerId(context);
        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<String, ?> reminder : localReminders.getAll().entrySet()) {
            String key = reminder.getKey();
            String date = (String) reminder.getValue();
            LocalDate expiry = LocalDate.parse(date);
            LocalDateTime due = scheduledTime(expiry);
            if (expiry.isBefore(now.toLocalDate()) || (rebooted && !due.isAfter(now))) {
                forget(key);
            } else if (!belongsTo(key, owner)) {
                alarms.cancel(key);
            } else {
                PantryEntity item = database.pantryDao().findByIdForOwner(itemId(key, owner), owner);
                if (item == null || !expiry.equals(item.expirationDate)) {
                    forget(key);
                } else if (due.isAfter(now)) {
                    alarms.schedule(key, date, toMillis(due));
                }
            }
        }
    }

    void deliver(String key, String date, Runnable onComplete) {
        run(() -> {
            String owner = UserDataSession.currentOwnerId(context);
            if (key == null || date == null || !belongsTo(key, owner)
                    || !date.equals(localReminders.getString(key, null))) {
                return;
            }

            LocalDate expiry = LocalDate.parse(date);
            LocalDateTime due = scheduledTime(expiry);
            if (due.isAfter(LocalDateTime.now())) {
                alarms.schedule(key, date, toMillis(due));
                return;
            }

            notifyIfCurrent(owner, itemId(key, owner), expiry);
            forget(key);
        }, onComplete);
    }

    private void notifyIfCurrent(String owner, String itemId, LocalDate expiry) {
        AppNotification notification = database.runInTransaction(() -> saveNotification(owner, itemId, expiry));
        if (notification != null) {
            SystemNotificationHelper.showPantryExpiry(context, notification);
        }
    }

    private AppNotification saveNotification(String owner, String itemId, LocalDate expiry) {
        PantryEntity item = database.pantryDao().findByIdForOwner(itemId, owner);
        if (item == null || !expiry.equals(item.expirationDate) || expiry.isBefore(LocalDate.now())
                || !owner.equals(UserDataSession.currentOwnerId(context))) {
            return null;
        }

        IngredientEntity ingredient = database.catalogDao().findIngredient(item.ingredientId);
        String name = ingredient == null ? context.getString(R.string.pantry_expiry_notification_item) : ingredient.name;
        String date = expiry.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));
        AppNotification notification = new AppNotification(
                "pantry_expiry_" + itemId + "/" + expiry, owner, NotificationType.EXPIRY,
                context.getString(R.string.pantry_expiry_notification_title),
                context.getString(R.string.pantry_expiry_notification_message, name, date),
                itemId, System.currentTimeMillis(), null, false);

        NotificationService service = AppRepositories.createNotificationService(
                AppRepositories.createNotificationRepository(context, owner, UserRole.USER));
        return service.saveNotification(notification) ? notification : null;
    }

    @Nullable
    static LocalDateTime nextAlertOnSave(@Nullable LocalDate expiry, LocalDateTime now) {
        if (expiry == null || expiry.isBefore(now.toLocalDate())) {
            return null;
        }
        LocalDateTime due = scheduledTime(expiry);
        return due.isAfter(now) ? due : now;
    }

    private static LocalDateTime scheduledTime(LocalDate expiry) {
        return expiry.minusDays(7).atTime(9, 0);
    }

    private static long toMillis(LocalDateTime date) {
        return date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static boolean belongsTo(String key, String owner) {
        return owner != null && key.startsWith(owner + "/");
    }

    private static String itemId(String key, String owner) {
        return key.substring(owner.length() + 1);
    }

    private void forget(String key) {
        alarms.cancel(key);
        localReminders.edit().remove(key).apply();
    }

    private void run(Runnable work, Runnable onComplete) {
        executor.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException error) {
                Log.e("PantryExpiryReminders", "Could not update pantry expiry reminders", error);
            } finally {
                onComplete.run();
            }
        });
    }
}
