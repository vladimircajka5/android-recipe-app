package com.siit.recipeapp.data.repository.firebase;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Query;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class FirebaseRecipeHistoryRepository {

    private static final long VIEW_HISTORY_DURATION = TimeUnit.DAYS.toMillis(7);
    private final CollectionReference views;
    private final CollectionReference cookingHistory;

    public interface Observer {
        void onData(Map<String, Long> history, boolean fromCache);
        void onError(Exception error);
    }

    public FirebaseRecipeHistoryRepository(String ownerId) {
        if (ownerId == null || ownerId.trim().isEmpty()) {
            throw new IllegalArgumentException("User ID is required.");
        }

        DocumentReference user = FirebaseFirestore.getInstance()
                .collection("users")
                .document(ownerId);

        views = user.collection("recipeViews");

        cookingHistory = user.collection("recipeCookingHistory");
    }

    public Task<Void> recordView(String recipeId) {
        return saveTimestamp(views, recipeId, "viewedAt");
    }

    public Task<Void> recordCookingStart(String recipeId) {
        return saveTimestamp(cookingHistory, recipeId, "startedAt");
    }

    private Task<Void> saveTimestamp(
            CollectionReference collection,
            String recipeId,
            String field
    ) {
        Map<String, Object> data = new HashMap<>();

        data.put(field, FieldValue.serverTimestamp());

        return collection.document(recipeId).set(data);
    }

    public ListenerRegistration observeRecentlyViewed(Observer observer) {
        Date cutoff = new Date(System.currentTimeMillis() - VIEW_HISTORY_DURATION);

        Query query = views.whereGreaterThanOrEqualTo("viewedAt", cutoff);

        return observeHistory(
                query,
                "viewedAt",
                observer
        );
    }

    public ListenerRegistration observeRecentlyCooked(Observer observer) {
        Query query = cookingHistory.orderBy("startedAt", Query.Direction.DESCENDING);

        return observeHistory(
                query,
                "startedAt",
                observer
        );
    }

    private ListenerRegistration observeHistory(
            Query query,
            String timestampField,
            Observer observer
    ) {
        return query.addSnapshotListener(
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

                        Date timestamp = document.getDate(
                                timestampField,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        );

                        if (timestamp != null) {
                            history.put(
                                    document.getId(),
                                    timestamp.getTime()
                            );
                        }
                    }

                    observer.onData(
                            Map.copyOf(history),
                            snapshot.getMetadata().isFromCache()
                    );
                }
        );
    }
}