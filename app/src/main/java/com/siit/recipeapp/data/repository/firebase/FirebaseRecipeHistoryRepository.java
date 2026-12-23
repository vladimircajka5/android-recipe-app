package com.siit.recipeapp.data.repository.firebase;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class FirebaseRecipeHistoryRepository {
    private static final long HISTORY_DURATION = TimeUnit.DAYS.toMillis(7);

    private final CollectionReference views;
    public interface Observer {
        void onData(Map<String, Long> history, boolean fromCache);
        void onError(Exception error);
    }

    public FirebaseRecipeHistoryRepository(String ownerId) {
        if (ownerId == null || ownerId.trim().isEmpty()) {
            throw new IllegalArgumentException("User ID is required.");
        }

        views = FirebaseFirestore.getInstance()
                .collection("users")
                .document(ownerId)
                .collection("recipeViews");
    }
    public Task<Void> recordView(String recipeId) {

        Map<String, Object> data = new HashMap<>();
        data.put("viewedAt", FieldValue.serverTimestamp());

        return views.document(recipeId).set(data);
    }

    public ListenerRegistration observeRecentlyViewed(Observer observer) {

        Date cutoff = new Date(System.currentTimeMillis() - HISTORY_DURATION);

        return views.whereGreaterThanOrEqualTo("viewedAt", cutoff)
                .addSnapshotListener(
                        MetadataChanges.INCLUDE,
                        (snapshot, error) -> {

                            if (error != null) {
                                observer.onError(error);
                                return;
                            }

                            if (snapshot == null) {
                                return;
                            }

                            Map<String, Long> history = new HashMap<>();

                            for (DocumentSnapshot document : snapshot.getDocuments()) {

                                Date viewedAt = document.getDate(
                                        "viewedAt",
                                        DocumentSnapshot
                                                .ServerTimestampBehavior
                                                .ESTIMATE);

                                if (viewedAt != null) {
                                    history.put(document.getId(), viewedAt.getTime());
                                }
                            }
                            observer.onData(Map.copyOf(history), snapshot.getMetadata().isFromCache());
                        });
    }
}