package com.siit.recipeapp.domain.service;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;

import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.notifications.CookingTimerReceiver;

public final class CookingTimerService {

    private final Context context;
    private final AlarmManager alarms;

    public CookingTimerService(Context context) {
        this.context = context.getApplicationContext();
        this.alarms = this.context.getSystemService(AlarmManager.class);
    }


    // ===== Dozvole =====

    public boolean canSchedule() {
        return alarms != null && alarms.canScheduleExactAlarms();
    }

    public Intent permissionIntent() {
        return new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:" + context.getPackageName()));
    }


    // ===== Tajmeri =====

    // Vraca trenutak isteka prema monotonom sistemskom satu.
    public long start(String timerId, String recipeId, String recipeTitle,
                      String stepTitle, int durationMinutes) {
        String ownerId = UserDataSession.currentOwnerId(context);
        if (ownerId == null) throw new IllegalStateException("Sign in to start a timer.");
        if (durationMinutes <= 0) throw new IllegalArgumentException("Invalid timer duration.");
        if (!canSchedule()) throw new IllegalStateException("Exact alarm permission is required.");

        long deadline = SystemClock.elapsedRealtime() + durationMinutes * 60_000L;
        Intent intent = timerIntent(ownerId, timerId);
        intent.putExtra(CookingTimerReceiver.EXTRA_OWNER, ownerId);
        intent.putExtra(CookingTimerReceiver.EXTRA_ID, timerId);
        intent.putExtra(CookingTimerReceiver.EXTRA_RECIPE, recipeId);
        intent.putExtra(CookingTimerReceiver.EXTRA_RECIPE_TITLE, recipeTitle);
        intent.putExtra(CookingTimerReceiver.EXTRA_STEP_TITLE, stepTitle);

        PendingIntent pending = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, pending);
        } catch (RuntimeException exception) {
            pending.cancel();
            throw exception;
        }
        return deadline;
    }

    public void cancel(String timerId) {
        String ownerId = UserDataSession.currentOwnerId(context);
        if (ownerId == null || alarms == null) return;

        PendingIntent pending = PendingIntent.getBroadcast(context, 0,
                timerIntent(ownerId, timerId),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            alarms.cancel(pending);
            pending.cancel();
        }
    }

    public long remainingMillis(long deadline) {
        return Math.max(0L, deadline - SystemClock.elapsedRealtime());
    }

    private Intent timerIntent(String ownerId, String timerId) {
        Uri data = new Uri.Builder().scheme("recipeapp").authority("cooking-timer")
                .appendPath(ownerId).appendPath(timerId).build();
        return new Intent(context, CookingTimerReceiver.class)
                .setAction(CookingTimerReceiver.ACTION_FINISHED)
                .setData(data);
    }
}
