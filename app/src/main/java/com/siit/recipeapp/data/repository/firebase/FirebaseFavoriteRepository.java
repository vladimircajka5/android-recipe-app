package com.siit.recipeapp.data.repository.firebase;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.data.remote.UserDataSession;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

public class FirebaseFavoriteRepository {

    // Svojstva

    private final String ownerId;

    // Veze

    private final Context context;


    // Constructor

    public FirebaseFavoriteRepository(Context context) {
        this.context = context.getApplicationContext();
        this.ownerId = UserDataSession.currentOwnerId(this.context);
    }


    // ===== Posmatranje =====

    // Pracenje privatne kolekcije omiljenih recepata
    public Runnable observeFavoriteIds(Consumer<Set<String>> onLoaded,
                                       Consumer<Exception> onError) {
        if (!isActiveOwner()) {
            onError.accept(new IllegalStateException("A verified session is required."));
            return () -> {};
        }

        ListenerRegistration listener = favorites().addSnapshotListener((snapshot, error) -> {
            if (!isActiveOwner()) {
                onLoaded.accept(Collections.emptySet());
                return;
            }
            if (error != null || snapshot == null) {
                onError.accept(error != null ? error :
                        new IllegalStateException("Favorites unavailable."));
                return;
            }

            Set<String> ids = new HashSet<>();
            for (DocumentSnapshot document : snapshot.getDocuments()) {
                ids.add(document.getId());
            }
            onLoaded.accept(ids);
        });
        return listener::remove;
    }


    // ===== Cuvanje =====

    // Dodavanje ili uklanjanje recepta iz omiljenih
    public Task<Void> setFavorite(String recipeId, boolean favorite) {
        if (!isActiveOwner()) {
            return Tasks.forException(new IllegalStateException("A verified session is required."));
        }
        if (recipeId == null || recipeId.isBlank() || recipeId.contains("/")
                || ".".equals(recipeId) || "..".equals(recipeId)) {
            return Tasks.forException(new IllegalArgumentException("Invalid recipe ID."));
        }

        if (favorite) {
            return favorites().document(recipeId).set(Collections.singletonMap("recipeId", recipeId));
        }
        return favorites().document(recipeId).delete();
    }


    // ===== Privatne metode =====

    private boolean isActiveOwner() {
        return ownerId != null && ownerId.equals(UserDataSession.currentOwnerId(context));
    }

    private CollectionReference favorites() {
        return FirebaseFirestore.getInstance().collection("users")
                .document(ownerId).collection("favorites");
    }
}
