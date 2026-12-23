package com.siit.recipeapp.data.repository.firebase;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.AggregateField;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import com.siit.recipeapp.data.model.recipe.Recipe;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FirebaseHomePopularityRepository {

    private final FirebaseFirestore firestore = FirebaseFirestore.getInstance();

    public Task<Map<String, Double>> loadMonthlyAverages(List<Recipe> recipes) {
        ZonedDateTime now = ZonedDateTime.now();
        Date start = Date.from(now.minusMonths(1).toInstant());
        Date end = Date.from(now.toInstant());

        Map<String, Task<Double>> requests = new HashMap<>();
        for (Recipe recipe : recipes) {
            Query ratings = firestore.collection("recipeFeedback")
                    .document(recipe.getId())
                    .collection("ratings")
                    .whereGreaterThanOrEqualTo("updatedAt", start)
                    .whereLessThanOrEqualTo("updatedAt", end);
            requests.put(recipe.getId(), average(ratings));
        }

        List<Task<?>> pending = new ArrayList<>(requests.values());

        return Tasks.whenAll(pending).onSuccessTask(unused -> {

            Map<String, Double> averages = new HashMap<>();

            for (Map.Entry<String, Task<Double>> entry : requests.entrySet()) {

                Double average = entry.getValue().getResult();

                if (average != null && average >= 1 && average <= 5) {
                    averages.put(entry.getKey(), average);
                }
            }
            return Tasks.forResult(averages);
        });
    }

    private Task<Double> average(Query ratings) {
        AggregateField.AverageAggregateField stars = AggregateField.average("stars");

        return ratings.aggregate(stars).get(AggregateSource.SERVER).continueWithTask(task -> {

            if (task.isSuccessful()) {
                return Tasks.forResult(task.getResult().get(stars));
            }

            if (task.isCanceled()) {
                return Tasks.forCanceled();
            }
            Exception error = task.getException();
            if (!(error instanceof FirebaseFirestoreException)
                    || ((FirebaseFirestoreException) error).getCode()
                    != FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                throw error;
            }

            return ratings.get(Source.SERVER).onSuccessTask(snapshot -> {
                long sum = 0;
                int count = 0;
                for (DocumentSnapshot rating : snapshot) {
                    Long value = rating.getLong("stars");
                    if (value != null && value >= 1 && value <= 5) {
                        sum += value;
                        count++;
                    }
                }
                return Tasks.forResult(count == 0 ? null : (double) sum / count);
            });
        });
    }
}
