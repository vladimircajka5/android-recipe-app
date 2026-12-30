package com.siit.recipeapp.data.repository.firebase;

import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

import java.util.HashMap;
import java.util.Map;

// S2 Cita prosek i broj ocena i upisuje jednu ocenu po korisniku
public final class FirebaseRatingRepository {
    public interface Observer {
        void onRatingsChanged(double average, int count, int ownStars);
        void onError();
    }

    private final CollectionReference ratings;
    private final String ownerId;

    public FirebaseRatingRepository(String recipeId, String ownerId) {
        ratings = FirebaseFirestore.getInstance().collection("recipeFeedback")
                .document(recipeId).collection("ratings");
        this.ownerId = ownerId;
    }

    public ListenerRegistration observe(Observer observer) {
        return ratings.addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
            if (error != null || snapshot == null) {
                Log.w("RecipeRatings", "Could not load recipe ratings", error);
                observer.onError();
                return;
            }
            if (snapshot.getMetadata().hasPendingWrites()) {
                return;
            }
            int count = 0;
            int ownStars = 0;
            long total = 0;
            for (DocumentSnapshot document : snapshot.getDocuments()) {
                Long stars = document.getLong("stars");
                if (stars == null || stars < 1 || stars > 5) {
                    continue;
                }
                count++;
                total += stars;
                if (document.getId().equals(ownerId)) {
                    ownStars = stars.intValue();
                }
            }
            observer.onRatingsChanged(count == 0 ? 0 : (double) total / count, count, ownStars);
        });
    }

    public Task<Void> save(int stars) {
        if (stars < 1 || stars > 5) {
            return Tasks.forException(new IllegalArgumentException("Expected 1 to 5 stars"));
        }
        Map<String, Object> fields = new HashMap<>();
        fields.put("stars", stars);
        fields.put("updatedAt", FieldValue.serverTimestamp());
        return ratings.document(ownerId).set(fields);
    }
}
