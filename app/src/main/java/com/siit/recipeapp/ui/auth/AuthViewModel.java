package com.siit.recipeapp.ui.auth;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.auth.AuthService;

import java.util.Objects;

// S1 Upravlja stanjem ekrana za autentifikaciju i proverom sesije.
public class AuthViewModel extends ViewModel {

    // Svojstva

    private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    private final MutableLiveData<UserRole> loginRole = new MutableLiveData<>();
    private final MutableLiveData<Boolean> registration = new MutableLiveData<>();
    private final MutableLiveData<Boolean> passwordSuccess = new MutableLiveData<>();
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<UserRole> currentRole = new MutableLiveData<>();
    private final MutableLiveData<String> roleError = new MutableLiveData<>();
    private int roleRequestVersion;
    private String roleOwnerId;

    // Veze

    private final AuthService service = AppRepositories.createAuthService();


    // Getters

    public LiveData<Boolean> getBusy() {
        return busy;
    }

    public LiveData<UserRole> getLoginRole() {
        return loginRole;
    }

    public LiveData<Boolean> getRegistration() {
        return registration;
    }

    public LiveData<Boolean> getPasswordSuccess() {
        return passwordSuccess;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<UserRole> getCurrentRole() {
        return currentRole;
    }

    public LiveData<String> getRoleError() {
        return roleError;
    }


    // ===== Registracija =====

    public void register(String username, String email, String password) {

        if (!beginOperation()) return;

        // Prosledjivanje rezultata registracije posmatracima
        service.register(username, email, password, sent -> {
            busy.setValue(false);
            registration.setValue(sent);
        }, message -> finishWithError(message));
    }


    // ===== Prijava =====

    public void login(String identifier, String password) {

        if (!beginOperation()) return;

        // Prosledjivanje uloge prijavljenog korisnika posmatracima
        service.login(identifier, password, role -> {
            busy.setValue(false);
            loginRole.setValue(role);
        }, message -> finishWithError(message));
    }


    // ===== Upravljanje lozinkama =====

    public void sendPasswordResetEmail(String email) {

        if (!beginOperation()) return;

        // Rezultat slanja mejla
        service.sendPasswordResetEmail(email, () -> finishPasswordOperation(), message -> finishWithError(message));
    }

    public void changePassword(String currentPassword, String newPassword, String confirmPassword) {

        if (!beginOperation()) return;

        service.changePassword(
                currentPassword,
                newPassword,
                confirmPassword,
                () -> finishPasswordOperation(),
                message -> finishWithError(message));
    }

    private void finishPasswordOperation() {
        busy.setValue(false);
        passwordSuccess.setValue(true);
    }


    // ===== Sesija i uloga =====

    public boolean hasVerifiedSession() {
        return service.hasVerifiedSession();
    }

    public String getOwnerId() {
        return service.getOwnerId();
    }

    public void loadCurrentRole() {
        // Ponisti prethodni zahtev pre provere trenutne sesije.
        invalidateRoleRequest();
        int request = roleRequestVersion;
        String ownerId = service.getOwnerId();

        if (ownerId == null) return;

        roleOwnerId = ownerId;

        // Zanemari odgovor stare sesije ili prethodnog zahteva.
        service.getCurrentRole(role -> {
            if (sameRoleRequest(request, ownerId)) currentRole.setValue(role);
        }, message -> {
            if (sameRoleRequest(request, ownerId)) roleError.setValue(message);
        });
    }

    public void invalidateRoleRequest() {
        // Odgovori prethodnih zahteva vise nisu vazeci.
        roleRequestVersion++;
        roleOwnerId = null;
        currentRole.setValue(null);
        roleError.setValue(null);
    }

    public boolean isCurrentRoleSession() {
        return roleOwnerId != null && roleOwnerId.equals(service.getOwnerId());
    }

    private boolean sameRoleRequest(int request, String ownerId) {
        return request == roleRequestVersion && Objects.equals(ownerId, service.getOwnerId());
    }


    // ===== Zajednicke pomocne metode =====

    // Rezultati koji pokrecu navigaciju ili poruke trose se samo jednom.
    public void clearResult() {
        loginRole.setValue(null);
        registration.setValue(null);
        passwordSuccess.setValue(null);
        error.setValue(null);
    }

    private boolean beginOperation() {

        if (Boolean.TRUE.equals(busy.getValue())) return false;

        // Ocisti prethodni rezultat i spreci paralelno pokretanje operacija.
        clearResult();
        busy.setValue(true);
        return true;
    }

    private void finishWithError(String message) {
        busy.setValue(false);
        error.setValue(message == null ? "FAILED" : message);
    }
}
