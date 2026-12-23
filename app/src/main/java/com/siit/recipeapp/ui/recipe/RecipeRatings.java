package com.siit.recipeapp.ui.recipe;

import android.util.Log;
import android.view.View;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseRatingRepository;

final class RecipeRatings {
    private static final String TAG = "RecipeRatings";

    private final MainActivity activity;
    private final RatingBar stars;
    private final TextView summary;
    private final FirebaseRatingRepository repository;

    private ListenerRegistration listener;
    private AlertDialog confirmation;
    private int ownStars;
    private boolean active;

    RecipeRatings(RecipeDetailFragment fragment, View root, String recipeId) {
        activity = (MainActivity) fragment.requireActivity();
        stars = root.findViewById(R.id.recipe_rating_stars);
        summary = root.findViewById(R.id.recipe_rating_summary);
        String ownerId = UserDataSession.currentOwnerId(activity);
        repository = ownerId == null ? null : new FirebaseRatingRepository(recipeId, ownerId);
    }

    void start() {
        active = true;
        stars.setSaveEnabled(false);
        stars.setEnabled(true);
        stars.setOnRatingBarChangeListener((bar, rating, fromUser) -> {
            if (!fromUser || !active) {
                return;
            }
            if (!activity.requireVerifiedSession() || repository == null || rating < 1) {
                stars.setRating(ownStars);
                return;
            }
            if (rating != ownStars) {
                stars.setRating(ownStars);
                confirmRating((int) rating);
            }
        });

        if (repository == null) {
            summary.setText(R.string.recipe_rating_sign_in);
        } else {
            summary.setText(R.string.recipe_rating_loading);
            observeRatings();
        }
    }

    void stop() {
        active = false;
        stars.setOnRatingBarChangeListener(null);
        stars.setEnabled(false);
        if (confirmation != null) {
            confirmation.dismiss();
            confirmation = null;
        }
        if (listener != null) {
            listener.remove();
            listener = null;
        }
    }

    private void observeRatings() {
        listener = repository.observe(new FirebaseRatingRepository.Observer() {
            @Override
            public void onRatingsChanged(double average, int count, int savedStars) {
                if (!active) {
                    return;
                }
                ownStars = savedStars;
                if (stars.isEnabled()) {
                    stars.setRating(savedStars);
                }
                if (count == 0) {
                    summary.setText(R.string.recipe_rating_empty);
                } else {
                    summary.setText(activity.getResources().getQuantityString(
                            R.plurals.recipe_rating_summary, count, average, count));
                }
            }

            @Override
            public void onError() {
                if (!active) {
                    return;
                }
                listener = null;
                summary.setText(R.string.recipe_rating_load_failed);
            }
        });
    }

    private void confirmRating(int rating) {
        if (confirmation != null) {
            return;
        }

        confirmation = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.recipe_rating_confirm_title)
                .setMessage(activity.getResources().getQuantityString(
                        R.plurals.recipe_rating_confirm_message, rating, rating))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_rating_confirm_save, (dialog, which) -> {
                    if (active) {
                        stars.setRating(rating);
                        saveRating(rating);
                    }
                })
                .create();
        confirmation.setOnDismissListener(dialog -> confirmation = null);
        confirmation.show();
    }

    private void saveRating(int rating) {
        stars.setEnabled(false);
        repository.save(rating).addOnCompleteListener(task -> {
            if (!active) {
                return;
            }
            if (task.isSuccessful()) {
                ownStars = rating;
                if (listener == null) {
                    observeRatings();
                }
            } else {
                Log.w(TAG, "Could not save recipe rating", task.getException());
                Toast.makeText(activity, R.string.recipe_rating_save_failed, Toast.LENGTH_SHORT).show();
            }
            stars.setRating(ownStars);
            stars.setEnabled(true);
        });
    }
}
