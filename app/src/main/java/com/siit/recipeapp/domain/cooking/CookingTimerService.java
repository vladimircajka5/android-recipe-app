package com.siit.recipeapp.domain.cooking;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;

import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.notifications.CookingTimerReceiver;

// S1 Zakazuje i otkazuje tajmere koraka pripreme.
public final class CookingTimerService {

    // Veze

    private final Context context;
    private final AlarmManager alarms;


    // Constructor

    public CookingTimerService(Context context) {
        this.context = context.getApplicationContext();
        this.alarms = this.context.getSystemService(AlarmManager.class);
    }


    // ===== Dozvole =====

    public boolean canSchedule() {
        return alarms != null && alarms.canScheduleExactAlarms();
    }

    public Intent permissionIntent() {
        Uri uri = Uri.parse("package:" + context.getPackageName());
        return new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, uri);
    }


    // ===== Tajmeri =====

    // Vraca trenutak isteka prema monotonom sistemskom satu.
    public long start(String timerId, String recipeId, String recipeTitle, String stepTitle, int durationMinutes) {

        // Provera sesije
        String ownerId = UserDataSession.currentOwnerId(context);
        if (ownerId == null) throw new IllegalStateException("Sign in to start a timer.");

        // Provera trajanja
        if (durationMinutes <= 0) throw new IllegalArgumentException("Invalid timer duration.");

        // Provera dozvole
        if (!canSchedule()) throw new IllegalStateException("Exact alarm permission is required.");

        // Izracunavanje vremena isteka
        long deadline = SystemClock.elapsedRealtime() + durationMinutes * 60_000L;

        // Priprema podataka za prijemnik alarma
        Intent intent = timerIntent(ownerId, timerId);
        intent.putExtra(CookingTimerReceiver.EXTRA_OWNER, ownerId);
        intent.putExtra(CookingTimerReceiver.EXTRA_ID, timerId);
        intent.putExtra(CookingTimerReceiver.EXTRA_RECIPE, recipeId);
        intent.putExtra(CookingTimerReceiver.EXTRA_RECIPE_TITLE, recipeTitle);
        intent.putExtra(CookingTimerReceiver.EXTRA_STEP_TITLE, stepTitle);

        // Zakazivanje alarma
        PendingIntent pending = PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, pending);
        } catch (RuntimeException exception) {
            // Uklanjanje PendingIntent-a ako zakazivanje ne uspe.
            pending.cancel();
            throw exception;
        }

        return deadline;
    }

    public void cancel(String timerId) {

        // Provera sesije i dostupnosti alarma
        String ownerId = UserDataSession.currentOwnerId(context);
        if (ownerId == null || alarms == null) return;

        // Pronalazenje postojeceg alarma bez kreiranja novog
        PendingIntent pending = PendingIntent.getBroadcast(
                context,
                0,
                timerIntent(ownerId, timerId),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);

        // Otkazivanje alarma
        if (pending != null) {
            alarms.cancel(pending);
            pending.cancel();
        }
    }

    public long remainingMillis(long deadline) {
        return Math.max(0L, deadline - SystemClock.elapsedRealtime());
    }


    // ===== Zajednicke pomocne metode =====

    // Jedinstvena putanja razlikuje tajmere korisnika i koraka.
    private Intent timerIntent(String ownerId, String timerId) {
        Uri data = new Uri.Builder()
                .scheme("recipeapp")
                .authority("cooking-timer")
                .appendPath(ownerId)
                .appendPath(timerId)
                .build();

        return new Intent(context, CookingTimerReceiver.class)
                .setAction(CookingTimerReceiver.ACTION_FINISHED)
                .setData(data);
    }
}
