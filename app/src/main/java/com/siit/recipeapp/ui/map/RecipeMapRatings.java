package com.siit.recipeapp.ui.map;

import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.repository.firebase.FirebaseRatingRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class RecipeMapRatings {

    private final String ownerId;

    private final Map<String, Double> averages =
            new HashMap<>();

    private final List<ListenerRegistration> listeners =
            new ArrayList<>();

    private int version;

    RecipeMapRatings(String ownerId) {
        this.ownerId = ownerId;
    }

    boolean isAvailable() {
        return ownerId != null;
    }

    Double getAverage(String recipeId) {
        return averages.get(recipeId);
    }

    void filter(
            List<RecipeMapEntry> entries,
            double minimumRating,
            Consumer<List<RecipeMapEntry>> onResult,
            Runnable onError) {

        clear();

        if (minimumRating <= 0
                || !isAvailable()
                || entries.isEmpty()) {

            onResult.accept(entries);
            return;
        }

        int request = version;

        for (RecipeMapEntry entry : entries) {
            String id = entry.getId();

            ListenerRegistration listener =
                    new FirebaseRatingRepository(id, ownerId)
                            .observe(new FirebaseRatingRepository.Observer() {

                                @Override
                                public void onRatingsChanged(
                                        double average,
                                        int count,
                                        int ownStars) {

                                    if (request != version) {
                                        return;
                                    }

                                    double value = count > 0
                                            ? average
                                            : 0.0;

                                    Double previous = averages.put(
                                            id, value);

                                    if (averages.size() != entries.size()
                                            || (previous != null
                                            && Double.compare(
                                            previous, value) == 0)) {
                                        return;
                                    }

                                    List<RecipeMapEntry> result =
                                            new ArrayList<>();

                                    for (RecipeMapEntry candidate : entries) {
                                        Double rating = averages.get(
                                                candidate.getId());

                                        if (rating != null
                                                && rating >= minimumRating) {
                                            result.add(candidate);
                                        }
                                    }

                                    onResult.accept(result);
                                }

                                @Override
                                public void onError() {
                                    if (request == version) {
                                        clear();
                                        onError.run();
                                    }
                                }
                            });

            listeners.add(listener);
        }
    }

    ListenerRegistration observe(
            String recipeId,
            Consumer<Double> onChanged,
            Runnable onError) {

        if (!isAvailable()) {
            return null;
        }

        return new FirebaseRatingRepository(recipeId, ownerId)
                .observe(new FirebaseRatingRepository.Observer() {

                    @Override
                    public void onRatingsChanged(
                            double average,
                            int count,
                            int ownStars) {

                        onChanged.accept(
                                count > 0 ? average : 0.0
                        );
                    }

                    @Override
                    public void onError() {
                        onError.run();
                    }
                });
    }

    void clear() {
        version++;

        for (ListenerRegistration listener : listeners) {
            listener.remove();
        }

        listeners.clear();
        averages.clear();
    }
}