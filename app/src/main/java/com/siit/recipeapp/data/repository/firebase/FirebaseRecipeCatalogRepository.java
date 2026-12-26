package com.siit.recipeapp.data.repository.firebase;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.siit.recipeapp.data.local.mapper.EntityMapper;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.remote.FirestoreRecipeMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class FirebaseRecipeCatalogRepository {
    private static final String TAG = "RecipeCatalog";
    private static final Executor READER = Executors.newSingleThreadExecutor();

    private final FirebaseFirestore firestore;
    private final Executor mainExecutor;

    private FirebaseRecipeCatalogRepository(Context context) {
        firestore = FirebaseFirestore.getInstance();
        mainExecutor = ContextCompat.getMainExecutor(context);
    }

    @Nullable
    public static FirebaseRecipeCatalogRepository createIfConfigured(Context context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            return null;
        }
        return new FirebaseRecipeCatalogRepository(context.getApplicationContext());
    }

    public interface Observer<T> {
        void onData(T data, boolean fromCache);
        void onError(Exception error);
    }

    public ListenerRegistration observeRecipes(Observer<List<Recipe>> observer) {
        return firestore.collection("recipes")
                .whereEqualTo("deleted", false)
                .addSnapshotListener(READER, MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null) {
                        mainExecutor.execute(() -> observer.onError(error));
                        return;
                    }

                    List<Recipe> recipes = new ArrayList<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        try {
                            recipes.add(readRecipe(document));
                        } catch (RuntimeException invalidRecipe) {
                            Log.w(TAG, "Skipping unreadable recipe " + document.getId(), invalidRecipe);
                        }
                    }
                    boolean fromCache = snapshot.getMetadata().isFromCache();
                    mainExecutor.execute(() -> observer.onData(List.copyOf(recipes), fromCache));
                });
    }

    // Modifikacije su zasebni, objavljeni recepti koji upucuju na original.
    public ListenerRegistration observeModifications(String originalRecipeId,
                                                     Observer<List<Recipe>> observer) {
        return firestore.collection("recipes")
                .whereEqualTo("deleted", false)
                .whereEqualTo("originalRecipeId", originalRecipeId)
                .addSnapshotListener(READER, MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null) {
                        mainExecutor.execute(() -> observer.onError(error));
                        return;
                    }

                    List<Recipe> recipes = new ArrayList<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        try {
                            recipes.add(readRecipe(document));
                        } catch (RuntimeException invalidRecipe) {
                            Log.w(TAG, "Skipping unreadable recipe " + document.getId(), invalidRecipe);
                        }
                    }
                    recipes.sort((first, second) -> second.getCreatedAt().compareTo(first.getCreatedAt()));
                    boolean fromCache = snapshot.getMetadata().isFromCache();
                    mainExecutor.execute(() -> observer.onData(List.copyOf(recipes), fromCache));
                });
    }

    // Jednokratno ucitavanje javnog recepta za editor; poziva se u pozadinskoj niti.
    public Recipe findPublicRecipe(String recipeId) throws Exception {
        DocumentSnapshot document = Tasks.await(firestore.collection("recipes")
                .document(recipeId).get(), 15, TimeUnit.SECONDS);
        if (!document.exists() || !Boolean.FALSE.equals(document.getBoolean("deleted"))) {
            return null;
        }
        return readRecipe(document);
    }

    public ListenerRegistration observeRecipe(String recipeId, Observer<Recipe> observer) {
        return firestore.collection("recipes").document(recipeId)
                .addSnapshotListener(READER, MetadataChanges.INCLUDE, (document, error) -> {
                    if (error != null) {
                        mainExecutor.execute(() -> observer.onError(error));
                        return;
                    }

                    boolean fromCache = document.getMetadata().isFromCache();
                    try {
                        Recipe recipe = document.exists()
                                && Boolean.FALSE.equals(document.getBoolean("deleted"))
                                ? readRecipe(document) : null;
                        mainExecutor.execute(() -> observer.onData(recipe, fromCache));
                    } catch (RuntimeException invalidRecipe) {
                        mainExecutor.execute(() -> observer.onError(invalidRecipe));
                    }
                });
    }

    private static Recipe readRecipe(DocumentSnapshot document) {
        Recipe recipe = EntityMapper.recipe(FirestoreRecipeMapper.fromDocument(
                document, document.getString("authorId")));
        if (recipe.getTitle() == null || recipe.getTitle().isBlank()) {
            throw new IllegalArgumentException("Missing recipe title");
        }
        return recipe;
    }
}
