package com.siit.recipeapp.domain.recipe;

import com.google.android.gms.tasks.Task;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeHistoryRepository;

// S1 Posreduje pri evidentiranju pregleda i pocetka kuvanja recepta.
public final class RecipeHistoryService {

    // Veze

    private final FirebaseRecipeHistoryRepository repository;


    // Constructor

    public RecipeHistoryService(String ownerId) {
        repository = new FirebaseRecipeHistoryRepository(ownerId);
    }


    // ===== Istorija recepata =====

    public Task<Void> recordView(String recipeId) {
        return repository.recordView(recipeId);
    }

    public Task<Void> recordCookingStart(String recipeId) {
        return repository.recordCookingStart(recipeId);
    }
}
