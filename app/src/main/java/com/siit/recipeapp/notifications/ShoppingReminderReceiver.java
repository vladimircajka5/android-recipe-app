package com.siit.recipeapp.notifications;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.siit.recipeapp.RecipeApplication;

public final class ShoppingReminderReceiver extends BroadcastReceiver {
    static final String ACTION_REMINDER = "com.siit.recipeapp.SHOPPING_REMINDER";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!ACTION_REMINDER.equals(action)
                && !Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                && !AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
            return;
        }

        RecipeApplication application = (RecipeApplication) context.getApplicationContext();
        ShoppingReminders reminders = application.getShoppingReminders();
        if (reminders != null) {
            PendingResult result = goAsync();
            if (ACTION_REMINDER.equals(action)) {
                String key = intent.getData() == null ? null : intent.getData().getLastPathSegment();
                reminders.deliver(key, intent.getStringExtra(ShoppingReminders.EXTRA_PLANNED_DATE), result::finish);
            } else {
                reminders.refresh(Intent.ACTION_BOOT_COMPLETED.equals(action), result::finish);
            }
        }
    }
}
