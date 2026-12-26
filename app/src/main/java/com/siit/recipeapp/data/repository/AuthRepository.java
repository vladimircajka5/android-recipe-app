package com.siit.recipeapp.data.repository;

import com.siit.recipeapp.data.model.account.AdminAccount;
import com.siit.recipeapp.data.model.account.UserRole;

import java.util.List;

// Definise operacije autentifikacije i upravljanja korisnickim ulogama.
public interface AuthRepository {

    // ===== Registracija =====

    // Uspesno kreiran nalog i rezultat slanja aktivacionog mejla nisu ista stvar.
    interface RegisterCallback {
        void onSuccess(boolean verificationEmailSent);
        void onError(String message);
    }

    // Registracija korisnika
    void register(String username, String email, String password, RegisterCallback callback);


    // ===== Prijava =====

    // Poziva se po zavrsetku asinhrone operacije koja nema povratnu vrednost.
    interface OperationCallback {
        void onSuccess();
        void onError(String message);
    }

    // Prijava preko emaila ili korisnickog imena
    void login(String identifier, String password, OperationCallback callback);


    // ===== Odjava =====

    // Odjava korisnika
    void logout();


    // ===== Upravljanje lozinkama =====

    // Slanje emaila za resetovanje lozinke
    void sendPasswordResetEmail(String email, OperationCallback callback);

    // Promena lozinke prijavljenog korisnika
    void changePassword(String currentPassword, String newPassword, OperationCallback callback);

    // ===== Sesija =====

    // Provera da li postoji prijavljen i verifikovan korisnik
    boolean hasVerifiedSession();

    // ID verifikovanog korisnika ili null ako nema aktivne sesije.
    String getOwnerId();

    // ===== Administratorske uloge =====

    // Rezultat citanja uloge
    interface RoleCallback {
        void onSuccess(UserRole role);
        void onError(String message);
    }

    // Citanje uloge trenutno prijavljenog korisnika
    void getCurrentRole(RoleCallback callback);

    // Dodela ADMIN uloge korisniku na osnovu username-a
    void grantAdmin(String username, OperationCallback callback);

    // Rezultat citanja liste administratora
    interface AdminListCallback {
        void onSuccess(List<AdminAccount> admins);
        void onError(String message);
    }

    // Citanje svih administratora
    void getAdmins(AdminListCallback callback);

    // Uklanjanje ADMIN uloge drugom korisniku
    void revokeAdmin(String userId, OperationCallback callback);
}
