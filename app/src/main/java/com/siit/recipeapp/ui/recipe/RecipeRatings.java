package com.siit.recipeapp.ui.recipe;

import android.util.Log;
import android.graphics.Color;
import android.content.res.ColorStateList;
import androidx.core.graphics.ColorUtils;
import android.graphics.drawable.GradientDrawable;
import androidx.core.widget.TextViewCompat;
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

// S2 Prikazuje ocene recepta i cuva korisnikovu ocenu posle potvrde
final class RecipeRatings {
    private static final String TAG = "RecipeRatings";

    private final MainActivity activity;
    private final RatingBar stars;
    private final TextView summary;
    private final TextView averageValue;
    private final TextView countValue;
    private final FirebaseRatingRepository repository;

    private ListenerRegistration listener;
    private AlertDialog confirmation;
    private int ownStars;
    private boolean active;

    RecipeRatings(RecipeDetailFragment fragment, View root, String recipeId) {
        activity = (MainActivity) fragment.requireActivity();
        stars = root.findViewById(R.id.recipe_rating_stars);
        summary = root.findViewById(R.id.recipe_rating_summary);
        averageValue = root.findViewById(R.id.recipe_rating_average);
        countValue = root.findViewById(R.id.recipe_rating_count);
        String ownerId = UserDataSession.currentOwnerId(activity);
        repository = ownerId == null ? null : new FirebaseRatingRepository(recipeId, ownerId);
    }

    // ===== Povezivanje kontrole i slusaoca =====

    void start() {
        active = true;
        renderValues(0, 0, false);
        stars.setSaveEnabled(false);
        stars.setEnabled(true);
        stars.setOnRatingBarChangeListener((bar, rating, fromUser) -> onRatingChanged(rating, fromUser));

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

    // ===== Ucitavanje i prikaz ocena =====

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
                renderValues(average, count, true);
                if (count == 0) {
                    summary.setVisibility(View.VISIBLE);
                    summary.setText(R.string.recipe_rating_empty);
                } else {
                    summary.setVisibility(View.GONE);
                }
            }

            @Override
            public void onError() {
                if (!active) {
                    return;
                }
                listener = null;
                summary.setVisibility(View.VISIBLE);
                summary.setText(R.string.recipe_rating_load_failed);
            }
        });
    }

    private void renderValues(double average, int count, boolean loaded) {
        boolean rated = loaded && count > 0;
        averageValue.setText(rated ? activity.getString(R.string.detail_rating_value, average)
                : activity.getString(R.string.detail_rating_unrated));
        countValue.setText(loaded ? activity.getString(R.string.detail_rating_count, count)
                : activity.getString(R.string.detail_rating_count_unrated));
        countValue.setContentDescription(loaded ? activity.getString(R.string.detail_rating_count, count) : null);
        int primary = activity.getColor(R.color.app_primary);
        GradientDrawable background = (GradientDrawable) averageValue.getBackground().mutate();
        if (!rated) {
            background.setColor(activity.getColor(R.color.app_translucent_primary));
            averageValue.setTextColor(primary);
            TextViewCompat.setCompoundDrawableTintList(averageValue, ColorStateList.valueOf(primary));
            return;
        }
        float position = (float) Math.max(0, Math.min(1, (average - 1) / 4));
        int red = Color.rgb(211, 47, 47);
        int amber = Color.rgb(181, 105, 0);
        int green = Color.rgb(0, 132, 61);
        int color = position < 0.5f ? ColorUtils.blendARGB(red, amber, position * 2)
                : ColorUtils.blendARGB(amber, green, (position - 0.5f) * 2);
        background.setColor(color);
        averageValue.setTextColor(Color.WHITE);
        TextViewCompat.setCompoundDrawableTintList(averageValue, ColorStateList.valueOf(Color.WHITE));
    }

    // ===== Potvrda i cuvanje ocene =====

    private void onRatingChanged(float rating, boolean fromUser) {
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
