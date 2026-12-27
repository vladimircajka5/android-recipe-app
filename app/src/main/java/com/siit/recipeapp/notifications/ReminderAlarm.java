package com.siit.recipeapp.notifications;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

final class ReminderAlarm {
    static final String EXTRA_DATE = "planned_date";

    private final Context context;
    private final AlarmManager alarms;
    private final Class<? extends BroadcastReceiver> receiver;
    private final String action;
    private final String authority;

    ReminderAlarm(Context context, Class<? extends BroadcastReceiver> receiver, String action, String authority) {
        this.context = context;
        this.alarms = context.getSystemService(AlarmManager.class);
        this.receiver = receiver;
        this.action = action;
        this.authority = authority;
    }

    void schedule(String key, String date, long dueAt) {
        if (alarms == null) {
            return;
        }
        Intent intent = intentFor(key).putExtra(EXTRA_DATE, date);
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

    void cancel(String key) {
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, intentFor(key),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (alarm != null && alarms != null) {
            alarms.cancel(alarm);
            alarm.cancel();
        }
    }

    private Intent intentFor(String key) {
        Uri identity = new Uri.Builder().scheme("recipeapp").authority(authority)
                .appendPath(key).build();
        return new Intent(context, receiver).setAction(action).setData(identity);
    }

    static String key(Intent intent) {
        return intent.getData() == null ? null : intent.getData().getLastPathSegment();
    }

    static boolean isRefreshAction(String action) {
        return Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action);
    }
}
