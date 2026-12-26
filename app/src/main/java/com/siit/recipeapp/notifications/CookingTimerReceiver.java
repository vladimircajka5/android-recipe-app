package com.siit.recipeapp.notifications;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.NotificationService;

import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

// S1 Prima alarm isteka tajmera i pokrece obavestenje.
public final class CookingTimerReceiver extends BroadcastReceiver {

    // Konstante

    public static final String ACTION_FINISHED = "com.siit.recipeapp.COOKING_TIMER_FINISHED";
    public static final String EXTRA_OWNER = "owner";
    public static final String EXTRA_ID = "timer_id";
    public static final String EXTRA_RECIPE = "recipe_id";
    public static final String EXTRA_RECIPE_TITLE = "recipe_title";
    public static final String EXTRA_STEP_TITLE = "step_title";

    // Veze

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();


    // ===== Prijem alarma =====

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTION_FINISHED.equals(intent.getAction())) return;

        // Ucitavanje podataka alarma
        Context app = context.getApplicationContext();
        String ownerId = intent.getStringExtra(EXTRA_OWNER);
        String timerId = intent.getStringExtra(EXTRA_ID);
        String recipeId = intent.getStringExtra(EXTRA_RECIPE);
        String recipeTitle = intent.getStringExtra(EXTRA_RECIPE_TITLE);
        String stepTitle = intent.getStringExtra(EXTRA_STEP_TITLE);
        if (ownerId == null || timerId == null || recipeId == null
                || recipeTitle == null || stepTitle == null) return;
        if (!ownerId.equals(UserDataSession.currentOwnerId(app))) return;

        // Pozadinska obrada alarma
        PendingResult result = goAsync();
        executor.execute(() -> {
            try {
                if (!ownerId.equals(UserDataSession.currentOwnerId(app))) return;
                AppNotification notification = new AppNotification(
                        "timer_" + timerId, ownerId, NotificationType.TIMER,
                        app.getString(R.string.cooking_timer_finished_title),
                        app.getString(R.string.cooking_timer_finished_message, recipeTitle, stepTitle),
                        recipeId, System.currentTimeMillis(), null, false);

                // S3 Cuvanje i prikaz sistemske notifikacije
                NotificationService service = AppRepositories.createNotificationService(
                        AppRepositories.createNotificationRepository(app, ownerId, UserRole.USER));
                if (service.saveNotification(notification)) {
                    SystemNotificationHelper.showTimer(app, notification);
                }
            } catch (RuntimeException exception) {
                Log.e("CookingTimer", "Could not deliver timer notification", exception);
            } finally {
                result.finish();
            }
        });
    }
}
