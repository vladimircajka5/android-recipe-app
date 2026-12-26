package com.siit.recipeapp.data.repository.firebase;

import android.content.Context;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.siit.recipeapp.data.local.mapper.EntityMapper;
import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.remote.FirestoreRecipeMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

// S1 Ucitava javne profile i objavljene recepte iz Firestore baze.
public class FirebasePublicProfileRepository {

    // Svojstva

    private static final Executor READER = Executors.newSingleThreadExecutor();

    // Veze

    private final FirebaseFirestore firestore = FirebaseFirestore.getInstance();
    private final Executor mainExecutor;

    // Constructor

    public FirebasePublicProfileRepository(Context context) {
        mainExecutor = ContextCompat.getMainExecutor(context.getApplicationContext());
    }


    // ===== Profil =====

    public void findUserId(String usernameKey, Consumer<String> onLoaded, Consumer<Exception> onError) {
        firestore.collection("usernames")
                .document(usernameKey)
                .get()
                .addOnSuccessListener(document -> {
                    String id = document.getString("uid");
                    if (id == null || id.isBlank()) {
                        onError.accept(new IllegalStateException("User not found."));
                        return;
                    }
                    onLoaded.accept(id);
                })
                .addOnFailureListener(onError::accept);
    }

    public void loadProfile(String userId, Consumer<PublicProfile> onLoaded, Consumer<Exception> onError) {
        firestore.collection("users")
                .document(userId)
                .get()
                .addOnSuccessListener(document -> {
                    if (!document.exists()) {
                        onError.accept(new IllegalStateException("Profile not found."));
                        return;
                    }
                    Location location = new Location(document.getString("country"),
                            document.getString("region"), document.getString("city"), null, null);
                    onLoaded.accept(new PublicProfile(document.getId(),
                            document.getString("username"), document.getString("biography"),
                            document.getString("profileImageUrl"), location));
                })
                .addOnFailureListener(onError::accept);
    }


    // ===== Recepti =====

    public Runnable observePublishedRecipes(
            String authorId,
            BiConsumer<List<Recipe>, Boolean> onLoaded,
            Consumer<Exception> onError) {
        ListenerRegistration listener = firestore.collection("recipes")
                .whereEqualTo("authorId", authorId)
                .whereEqualTo("deleted", false)
                .addSnapshotListener(READER, MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null || snapshot == null) {
                        mainExecutor.execute(() -> onError.accept(error != null ? error :
                                new IllegalStateException("Recipe list unavailable.")));
                        return;
                    }

                    List<Recipe> recipes = new ArrayList<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        try {
                            Recipe recipe = EntityMapper.recipe(
                                    FirestoreRecipeMapper.fromDocument(document, authorId));
                            if (recipe.getTitle() != null && !recipe.getTitle().isBlank()) {
                                recipes.add(recipe);
                            }
                        } catch (RuntimeException invalidRecipe) {
                            Log.w("PublicProfile", "Unreadable recipe " + document.getId(), invalidRecipe);
                        }
                    }
                    recipes.sort((first, second) -> second.getCreatedAt().compareTo(first.getCreatedAt()));
                    boolean fromCache = snapshot.getMetadata().isFromCache();
                    mainExecutor.execute(() -> onLoaded.accept(recipes, fromCache));
                });
        return listener::remove;
    }
}
