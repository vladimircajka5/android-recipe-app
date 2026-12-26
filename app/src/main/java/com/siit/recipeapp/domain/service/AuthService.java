package com.siit.recipeapp.domain.service;

import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.repository.AuthRepository;

import java.util.function.Consumer;

// S1 Upravlja operacijama autentifikacije i korisnicke sesije.
public class AuthService {

    // Veze

    private final AuthRepository repository;


    // Constructor

    public AuthService(AuthRepository repository) {
        this.repository = repository;
    }


    // ===== Sesija =====

    public void logout() {
        repository.logout();
    }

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
}
