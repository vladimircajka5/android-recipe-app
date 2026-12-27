package com.siit.recipeapp.notifications;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.siit.recipeapp.RecipeApplication;

public final class PantryExpiryReceiver extends BroadcastReceiver {
    static final String ACTION_REMINDER = "com.siit.recipeapp.PANTRY_EXPIRY_REMINDER";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!ACTION_REMINDER.equals(action) && !ReminderAlarm.isRefreshAction(action)) {
            return;
        }

        RecipeApplication application = (RecipeApplication) context.getApplicationContext();
        PantryExpiryReminders reminders = application.getPantryExpiryReminders();
        if (reminders == null) {
            return;
        }

        PendingResult result = goAsync();
        if (ACTION_REMINDER.equals(action)) {
            reminders.deliver(ReminderAlarm.key(intent), intent.getStringExtra(ReminderAlarm.EXTRA_DATE),
                    result::finish);
        } else {
            reminders.refresh(Intent.ACTION_BOOT_COMPLETED.equals(action), result::finish);
        }
    }
}
