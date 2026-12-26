package com.siit.recipeapp.domain.cooking;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import com.siit.recipeapp.data.local.CookingSessionStore;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeStep;

import java.util.UUID;

// S1 Upravlja napretkom kuvanja i zakazanim tajmerima sesije.
public final class CookingSessionService {

    // Veze

    private final CookingSessionStore store;
    private final CookingTimerService timerService;


    // Constructor

    public CookingSessionService(Context context, String recipeId) {
        store = new CookingSessionStore(context, recipeId);
        timerService = new CookingTimerService(context);
    }


    // ===== Sesija kuvanja =====

    public boolean exists() {
        return store.exists();
    }

    public Bundle load() {
        return store.load();
    }

    public void save(int page, Bundle timers) {
        store.save(page, timers);
    }

    public void finish(Bundle timers) {

        // Otkazivanje preostalih alarma
        for (String key : timers.keySet()) {
            Bundle timer = timers.getBundle(key);
            if (timer == null) continue;
            String id = timer.getString("id");
            if (id != null) timerService.cancel(id);
        }

        // Brisanje napretka
        timers.clear();
        store.remove();
    }


    // ===== Tajmeri =====

    public boolean canSchedule() {
        return timerService.canSchedule();
    }

    public Intent permissionIntent() {
        return timerService.permissionIntent();
    }

    public long remainingMillis(long deadline) {
        return timerService.remainingMillis(deadline);
    }

    public Bundle startTimer(Recipe recipe, RecipeStep step, int page) {

        // Zakazivanje alarma
        String id = UUID.randomUUID().toString();
        long deadline = timerService.start(
                id,
                recipe.getId(),
                recipe.getTitle(),
                step.getTitle(),
                step.getDurationMinutes());

        // Podaci potrebni za obnovu tajmera
        Bundle timer = new Bundle();
        timer.putString("id", id);
        timer.putString("title", step.getTitle());
        timer.putInt("page", page);
        timer.putLong("deadline", deadline);
        return timer;
    }

    public void cancelTimer(Bundle timer) {
        timerService.cancel(timer.getString("id"));
        timer.putLong("deadline", -1L);
    }
}
