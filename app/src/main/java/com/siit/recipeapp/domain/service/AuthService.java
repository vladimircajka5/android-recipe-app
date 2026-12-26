package com.siit.recipeapp.domain.service;

import com.siit.recipeapp.data.model.account.AdminAccount;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.domain.validation.AuthValidator;

import java.util.List;
import java.util.function.Consumer;

// S1 Upravlja autentifikacijom, validacijom i korisnickim ulogama.
public class AuthService {

    // Veze

    private final AuthRepository repository;


    // Constructor

    public AuthService(AuthRepository repository) {
        this.repository = repository;
    }


    // ===== Registracija =====

    public void register(
            String username,
            String email,
            String password,
            Consumer<Boolean> onSuccess,
            Consumer<String> onError) {

        // Provera podataka za registraciju
        if (!AuthValidator.isValidUsername(username)
                || !AuthValidator.isValidEmail(email)
                || !AuthValidator.isValidPassword(password)) {
            onError.accept("INVALID_DATA");
            return;
        }

        repository.register(username.trim(), email.trim(), password, new AuthRepository.RegisterCallback() {
            @Override
            public void onSuccess(boolean verificationEmailSent) {
                onSuccess.accept(verificationEmailSent);
            }

            @Override
            public void onError(String message) {
                onError.accept(message);
            }
        });
    }


    // ===== Prijava =====

    public void login(String identifier, String password, Consumer<UserRole> onSuccess, Consumer<String> onError) {

        // Provera podataka za prijavu
        if (identifier == null || identifier.trim().isEmpty() || password == null || password.isEmpty()) {
            onError.accept("INVALID_DATA");
            return;
        }

        String value = identifier.trim();
        if (!value.contains("@") && !AuthValidator.isValidUsername(value)) {
            onError.accept("LOGIN_FAILED");
            return;
        }

        // Ako uloga nije dostupna, prijava ostaje uspesna bez administratorskih prava.
        repository.login(value, password, operationCallback(
                () -> getCurrentRole(onSuccess, error -> onSuccess.accept(UserRole.USER)), onError));
    }


    // ===== Sesija =====

    public boolean hasVerifiedSession() {
        return repository.hasVerifiedSession();
    }

    public String getOwnerId() {
        return repository.getOwnerId();
    }

    public void logout() {
        repository.logout();
    }


    // ===== Upravljanje lozinkama =====

    public void sendPasswordResetEmail(String email, Runnable onSuccess, Consumer<String> onError) {

        if (!AuthValidator.isValidEmail(email)) {
            onError.accept("INVALID_EMAIL");
            return;
        }

        repository.sendPasswordResetEmail(email.trim(), operationCallback(onSuccess, onError));
    }

    public void changePassword(
            String currentPassword,
            String newPassword,
            String confirmPassword,
            Runnable onSuccess,
            Consumer<String> onError) {

        // Provera trenutne i nove lozinke
        if (currentPassword == null || currentPassword.isEmpty()) {
            onError.accept("CURRENT_REQUIRED");
            return;
        }
        if (!AuthValidator.isValidPassword(newPassword)) {
            onError.accept("INVALID_PASSWORD");
            return;
        }
        if (!AuthValidator.passwordsMatch(newPassword, confirmPassword)) {
            onError.accept("PASSWORD_MISMATCH");
            return;
        }

        repository.changePassword(currentPassword, newPassword, operationCallback(onSuccess, onError));
    }


    // ===== Administratorske uloge =====

    public void getCurrentRole(Consumer<UserRole> onLoaded, Consumer<String> onError) {
        repository.getCurrentRole(new AuthRepository.RoleCallback() {
            @Override
            public void onSuccess(UserRole role) {
                onLoaded.accept(role);
            }

            @Override
            public void onError(String message) {
                onError.accept(message);
            }
        });
    }

    public void getAdmins(Consumer<List<AdminAccount>> onLoaded, Consumer<String> onError) {
        repository.getAdmins(new AuthRepository.AdminListCallback() {
            @Override
            public void onSuccess(List<AdminAccount> admins) {
                onLoaded.accept(admins);
            }

            @Override
            public void onError(String message) {
                onError.accept(message);
            }
        });
    }

    public void grantAdmin(String username, Runnable onSuccess, Consumer<String> onError) {

        if (!AuthValidator.isValidUsername(username)) {
            onError.accept("INVALID_USERNAME");
            return;
        }

        repository.grantAdmin(username.trim(), operationCallback(onSuccess, onError));
    }

    public void revokeAdmin(String userId, Runnable onSuccess, Consumer<String> onError) {
        repository.revokeAdmin(userId, operationCallback(onSuccess, onError));
    }


    // ===== Zajednicke pomocne metode =====

    private AuthRepository.OperationCallback operationCallback(Runnable onSuccess, Consumer<String> onError) {
        return new AuthRepository.OperationCallback() {
            @Override
            public void onSuccess() {
                onSuccess.run();
            }

            @Override
            public void onError(String message) {
                onError.accept(message);
            }
        };
    }
}
