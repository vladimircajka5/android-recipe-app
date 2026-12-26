package com.siit.recipeapp.ui.auth;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.siit.recipeapp.data.model.account.AdminAccount;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.auth.AuthService;

import java.util.List;

// S1 Upravlja listom administratora i izmenama njihovih uloga.
public class AdminRoleViewModel extends ViewModel {

    // Svojstva

    private final MutableLiveData<List<AdminAccount>> admins = new MutableLiveData<>();
    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<String> listError = new MutableLiveData<>();
    private final MutableLiveData<ActionResult> actionResult = new MutableLiveData<>();

    // Veze

    private final AuthService service = AppRepositories.createAuthService();


    // Getters

    public LiveData<List<AdminAccount>> getAdmins() {
        return admins;
    }

    public LiveData<Boolean> getBusy() {
        return busy;
    }

    public LiveData<String> getListError() {
        return listError;
    }

    public LiveData<ActionResult> getActionResult() {
        return actionResult;
    }

    public String getOwnerId() {
        return service.getOwnerId();
    }


    // ===== Administratori =====

    public void loadAdmins() {

        if (Boolean.TRUE.equals(busy.getValue())) return;

        requestAdmins();
    }

    private void requestAdmins() {
        // Resetovanje prethodne liste i greske
        busy.setValue(true);
        listError.setValue(null);
        admins.setValue(null);

        // Ucitavanje liste iz servisa
        service.getAdmins(result -> {
            admins.setValue(result);
            busy.setValue(false);
        }, message -> {
            listError.setValue(message);
            busy.setValue(false);
        });
    }


    // ===== Izmena uloga =====

    public void grantAdmin(String username) {

        if (Boolean.TRUE.equals(busy.getValue())) return;

        busy.setValue(true);
        service.grantAdmin(username, () -> finishAction(true, null), message -> finishAction(true, message));
    }

    public void revokeAdmin(String userId) {

        if (Boolean.TRUE.equals(busy.getValue())) return;

        busy.setValue(true);
        service.revokeAdmin(userId, () -> finishAction(false, null), message -> finishAction(false, message));
    }

    private void finishAction(boolean grant, String error) {
        actionResult.setValue(new ActionResult(grant, error));

        // Nakon uspesne izmene osvezi kompletnu listu administratora.
        if (error == null) {
            requestAdmins();
        } else {
            busy.setValue(false);
        }
    }

    public void clearActionResult() {
        actionResult.setValue(null);
    }


    // ===== Rezultat operacije =====

    // Rezultat dodele ili uklanjanja administratorske uloge.
    public static final class ActionResult {

        // Svojstva

        public final boolean grant;
        public final String error;


        // Constructor

        private ActionResult(boolean grant, String error) {
            this.grant = grant;
            this.error = error;
        }
    }
}
