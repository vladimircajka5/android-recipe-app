package com.siit.recipeapp.domain.service;

import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.repository.firebase.FirebaseRatingRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class RecipeMapRatingService {

    private final Supplier<String> ownerIdProvider;

    private final Map<String, Double> averages =
            new HashMap<>();

    private final List<Runnable> listeners =
            new ArrayList<>();

    private int version;

    public RecipeMapRatingService(Supplier<String> ownerIdProvider) {
        this.ownerIdProvider = ownerIdProvider;
    }

    public boolean isAvailable() {
        return ownerIdProvider.get() != null;
    }

    public Double getAverage(String recipeId) {
        return averages.get(recipeId);
    }

    public void filter(
            List<RecipeMapEntry> entries,
            double minimumRating,
            Consumer<List<RecipeMapEntry>> onResult,
            Runnable onError) {

        clear();

        if (minimumRating <= 0 || entries.isEmpty()) {
            onResult.accept(entries);
            return;
        }

        String ownerId = ownerIdProvider.get();

        if (ownerId == null) {
            onError.run();
            return;
        }

        int request = version;

        for (RecipeMapEntry entry : entries) {

            String id = entry.getId();

            Runnable stop = observeAverage(
                    id,
                    ownerId,
                    average -> {

                        if (request != version) {
                            return;
                        }

                        Double previous = averages.put(id, average);

                        if (averages.size() != entries.size()) {
                            return;
                        }

                        if (previous != null
                                && Double.compare(previous, average) == 0) {
                            return;
                        }

                        onResult.accept(
                                filterByMinimumRating(
                                        entries,
                                        minimumRating
                                )
                        );
                    },
                    () -> {
                        if (request == version) {
                            clear();
                            onError.run();
                        }
                    }
            );

            listeners.add(stop);
        }
    }

    private List<RecipeMapEntry> filterByMinimumRating(
            List<RecipeMapEntry> entries,
            double minimumRating) {

        List<RecipeMapEntry> result = new ArrayList<>();

        for (RecipeMapEntry entry : entries) {
            Double rating = averages.get(entry.getId());

            if (rating != null && rating >= minimumRating) {
                result.add(entry);
            }
        }

        return result;
    }

    public Runnable observe(
            String recipeId,
            Consumer<Double> onChanged,
            Runnable onError) {

        String ownerId = ownerIdProvider.get();

        if (ownerId == null) {
            return null;
        }

        return observeAverage(
                recipeId,
                ownerId,
                onChanged,
                onError
        );
    }

    private Runnable observeAverage(
            String recipeId,
            String ownerId,
            Consumer<Double> onChanged,
            Runnable onError) {

        FirebaseRatingRepository repository =
                new FirebaseRatingRepository(recipeId, ownerId);

        ListenerRegistration listener = repository.observe(
                new FirebaseRatingRepository.Observer() {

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
                }
        );

        return listener::remove;
    }

    public void clear() {
        version++;

        for (Runnable stop : listeners) {
            stop.run();
        }

        listeners.clear();
        averages.clear();
    }
}