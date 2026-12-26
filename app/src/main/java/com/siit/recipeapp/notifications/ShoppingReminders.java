package com.siit.recipeapp.notifications;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.room.InvalidationTracker;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.entity.ShoppingListEntity;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.model.shopping.ShoppingList;
import com.siit.recipeapp.data.model.shopping.ShoppingListStatus;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.NotificationService;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ShoppingReminders {
    static final String EXTRA_PLANNED_DATE = "planned_date";
    private final Context context;
    private final RecipeDatabase database;
    private final AlarmManager alarms;
    private final SharedPreferences localReminders;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public ShoppingReminders(Context context, RecipeDatabase database) {
        this.context = context.getApplicationContext();
        this.database = database;
        this.alarms = context.getSystemService(AlarmManager.class);
        this.localReminders = context.getSharedPreferences("shopping_reminders", Context.MODE_PRIVATE);

        // A local edit or sync can invalidate a reminder already scheduled on this phone.
        executor.execute(() -> database.getInvalidationTracker().addObserver(
                new InvalidationTracker.Observer("shopping_lists") {
                    @Override
                    public void onInvalidated(@NonNull Set<String> tables) {
                        refresh();
                    }
                }));
    }

    public void schedule(ShoppingList list) {
        String ownerId = list.getOwnerId();
        String key = ownerId + "/" + list.getId();
        LocalDateTime plannedDate = list.getPlannedPurchaseAt();
        run(() -> {
            if (!ownerId.equals(UserDataSession.currentOwnerId(context))) {
                return;
            }

            if (plannedDate == null || !plannedDate.isAfter(LocalDateTime.now())) {
                forget(key);
                return;
            }

            localReminders.edit().putString(key, plannedDate.toString()).apply();
            refreshAlarms(false);
        }, () -> {});
    }

    public void refreshSession() {
        SystemNotificationHelper.clearOtherOwnersShoppingReminders(
                context, UserDataSession.currentOwnerId(context));
        refresh();
    }

    private void refresh() {
        refresh(false, () -> {});
    }

    void refresh(boolean rebooted, Runnable onComplete) {
        run(() -> refreshAlarms(rebooted), onComplete);
    }

    private void refreshAlarms(boolean rebooted) {
        String owner = UserDataSession.currentOwnerId(context);
        long now = System.currentTimeMillis();

        for (Map.Entry<String, ?> reminder : localReminders.getAll().entrySet()) {
            String key = reminder.getKey();
            String plannedDate = (String) reminder.getValue();
            long dueAt = toMillis(LocalDateTime.parse(plannedDate));

            if (rebooted && dueAt <= now) {
                forget(key);
            } else if (!belongsTo(key, owner)) {
                cancelAlarm(key);
            } else {
                ShoppingListEntity list = findList(key, owner);
                if (!matchesDate(list, plannedDate)) {
                    forget(key);
                } else if (!ShoppingListStatus.ACTIVE.name().equals(list.status)) {
                    cancelAlarm(key);
                } else if (dueAt > now) {
                    setAlarm(key, plannedDate, dueAt);
                }
            }
        }
    }

    void deliver(String key, String plannedDate, Runnable onComplete) {
        run(() -> {
            String owner = UserDataSession.currentOwnerId(context);
            if (key == null || plannedDate == null || !belongsTo(key, owner)
                    || !plannedDate.equals(localReminders.getString(key, null))) {
                return;
            }

            AppNotification notification = database.runInTransaction(
                    () -> saveDueReminder(key, owner, plannedDate));
            if (notification != null) {
                forget(key);
                SystemNotificationHelper.showShoppingReminder(context, notification);
            }
        }, onComplete);
    }

    private AppNotification saveDueReminder(String key, String owner, String plannedDate) {
        ShoppingListEntity list = findList(key, owner);
        long now = System.currentTimeMillis();
        if (!matchesDate(list, plannedDate)
                || !ShoppingListStatus.ACTIVE.name().equals(list.status)
                || toMillis(list.plannedPurchaseAt) > now) {
            return null;
        }

        AppNotification notification = new AppNotification(
                "shopping_reminder_" + list.id + "/" + plannedDate,
                owner, NotificationType.SHOPPING_REMINDER,
                context.getString(R.string.shopping_reminder_title),
                context.getString(R.string.shopping_reminder_message, list.name),
                list.id, now, null, false);
        NotificationService service = AppRepositories.createNotificationService(
                AppRepositories.createNotificationRepository(context, owner, UserRole.USER));
        return service.saveNotification(notification) ? notification : null;
    }

    private ShoppingListEntity findList(String key, String owner) {
        return database.shoppingDao().findListForOwner(key.substring(owner.length() + 1), owner);
    }

    private static boolean belongsTo(String key, String owner) {
        return owner != null && key.startsWith(owner + "/");
    }

    private static boolean matchesDate(ShoppingListEntity list, String plannedDate) {
        return list != null && list.plannedPurchaseAt != null
                && plannedDate.equals(list.plannedPurchaseAt.toString());
    }

    private static long toMillis(LocalDateTime date) {
        return date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private void forget(String key) {
        cancelAlarm(key);
        localReminders.edit().remove(key).apply();
    }

    private void cancelAlarm(String key) {
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, alarmIntent(key),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (alarm != null && alarms != null) {
            alarms.cancel(alarm);
            alarm.cancel();
        }
    }

    private void setAlarm(String key, String plannedDate, long dueAt) {
        if (alarms == null) {
            return;
        }
        Intent intent = alarmIntent(key).putExtra(EXTRA_PLANNED_DATE, plannedDate);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, alarm);
                return;
            }
        } catch (SecurityException ignored) {
            // Exact alarm access can change after the check.
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, alarm);
    }

    private Intent alarmIntent(String key) {
        Uri identity = new Uri.Builder().scheme("recipeapp").authority("shopping-reminder")
                .appendPath(key).build();
        return new Intent(context, ShoppingReminderReceiver.class)
                .setAction(ShoppingReminderReceiver.ACTION_REMINDER)
                .setData(identity);
    }

    private void run(Runnable work, Runnable onComplete) {
        executor.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException error) {
                Log.e("ShoppingReminders", "Could not update shopping reminders", error);
            } finally {
                onComplete.run();
            }
        });
    }
}
