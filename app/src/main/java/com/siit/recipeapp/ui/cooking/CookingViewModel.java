package com.siit.recipeapp.ui.cooking;

import android.app.Application;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;

import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.domain.cooking.CookingSessionService;

// S1 Cuva stanje sesije kuvanja i prosledjuje operacije servisima.
public final class CookingViewModel extends AndroidViewModel {

    // Svojstva

    private int page = 1;
    private Bundle timers = new Bundle();

    // Veze

    private CookingSessionService sessionService;


    // Constructor

    public CookingViewModel(@NonNull Application application) {
        super(application);
    }


    // Getters

    public int getPage() {
        return page;
    }

    public Bundle getTimers() {
        return timers;
    }


    // ===== Sesija kuvanja =====

    public void openSession(String id) {
        sessionService = new CookingSessionService(getApplication(), id);
        Bundle session = sessionService.load();
        page = session.getInt("page", 1);
        timers = session.getBundle("timers");
        if (timers == null) timers = new Bundle();
    }

    public void savePage(int page) {
        this.page = page;
        sessionService.save(page, timers);
    }

    public void finishSession() {
        sessionService.finish(timers);
    }


    // ===== Tajmeri =====

    public boolean canSchedule() {
        return sessionService.canSchedule();
    }

    public Intent permissionIntent() {
        return sessionService.permissionIntent();
    }

    public long remainingMillis(long deadline) {
        return sessionService.remainingMillis(deadline);
    }

    public void startTimer(Recipe recipe, RecipeStep step) {
        Bundle timer = sessionService.startTimer(recipe, step, page);
        timers.putBundle(String.valueOf(step.getPosition()), timer);
        sessionService.save(page, timers);
    }

    public void cancelTimer(Bundle timer) {
        sessionService.cancelTimer(timer);
        sessionService.save(page, timers);
    }
}
