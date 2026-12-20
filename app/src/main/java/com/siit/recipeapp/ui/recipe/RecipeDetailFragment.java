package com.siit.recipeapp.ui.recipe;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseRatingRepository;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData.Amount;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData.Recipe;
import com.siit.recipeapp.ui.report.ReportFormFragment;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.ui.shopping.RecipeIngredientsToListFragment;

import java.util.ArrayList;
import java.util.List;

public class RecipeDetailFragment extends Fragment {
    private static final String RATING_LOG_TAG = "RecipeRatings";
    private static final String ARG_PREVIEW_ID = "preview_recipe_id";
    private Runnable stopModerationListener;
    private ListenerRegistration ratingListener;
    private int ownStars;
    private AlertDialog ratingConfirmation;
    private RecipeDiscussion discussion;

    public RecipeDetailFragment() {
        super(R.layout.fragment_recipe_detail);
    }

    public static RecipeDetailFragment newPreview(String recipeId) {
        RecipeDetailFragment fragment = new RecipeDetailFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_PREVIEW_ID, recipeId);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        root.findViewById(R.id.recipe_rating_stars).setEnabled(false);
        root.findViewById(R.id.recipe_add_comment).setEnabled(false);

        Bundle arguments = getArguments();
        if (arguments == null) return;
        Recipe recipe = RecipeSearchPreviewData.findRecipe(arguments.getString(ARG_PREVIEW_ID));
        if (recipe == null) return;

        MaterialToolbar toolbar = root.findViewById(R.id.recipe_detail_preview_toolbar);
        toolbar.setVisibility(View.VISIBLE);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        setupRecipeMenu(toolbar, recipe);
        setupRatings(root, recipe.id);
        root.findViewById(R.id.recipe_add_comment).setEnabled(true);
        discussion = new RecipeDiscussion(this, root, recipe.id);
        discussion.start();
        root.findViewById(R.id.tv_recipe_detail_title).setVisibility(View.GONE);
        root.findViewById(R.id.tv_recipe_detail_region).setVisibility(View.GONE);
        root.findViewById(R.id.recipe_detail_actions).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_decrease).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_increase).setVisibility(View.GONE);

        showPhoto(root, recipe);
        text(root, R.id.tv_recipe_detail_name).setText(recipe.title);
        text(root, R.id.tv_recipe_detail_author).setText(R.string.search_sample_author);
        text(root, R.id.tv_recipe_detail_duration).setText(getString(
                R.string.search_detail_duration, recipe.minutes));
        text(root, R.id.tv_recipe_detail_description).setVisibility(View.VISIBLE);
        text(root, R.id.tv_recipe_detail_description).setText(recipe.description);
        text(root, R.id.tv_recipe_detail_servings).setText(getResources().getQuantityString(
                R.plurals.search_detail_servings, recipe.servings, recipe.servings));
        ArrayList<String> ingredientRows = formatIngredientRows(recipe);
        text(root, R.id.tv_recipe_detail_ingredients_preview).setText(String.join("\n", ingredientRows));
        setupAddToShoppingList(root, recipe, ingredientRows);
        text(root, R.id.tv_recipe_detail_allergens).setText(formatAllergens(recipe));
        text(root, R.id.tv_recipe_detail_steps_preview).setText(recipe.directions);
        ReportService reportService = ReportUi.serviceIfConfigured(requireContext());
        if (reportService != null) {
            stopModerationListener = reportService.observeRemovedRecipeIds(ids -> {
                if (getView() != root) return;

                boolean removed = ids.contains(recipe.id);
                root.findViewById(R.id.recipe_detail_scroll).setVisibility(removed ? View.GONE : View.VISIBLE);
                root.findViewById(R.id.recipe_removed_notice).setVisibility(removed ? View.VISIBLE : View.GONE);
                toolbar.getMenu().findItem(R.id.recipe_detail_report).setVisible(!removed);
            });
        }
    }

    private void setupRatings(View root, String recipeId) {
        TextView summary = text(root, R.id.recipe_rating_summary);
        RatingBar stars = root.findViewById(R.id.recipe_rating_stars);
        MainActivity activity = (MainActivity) requireActivity();
        String ownerId = UserDataSession.currentOwnerId(requireContext());
        FirebaseRatingRepository repository = ownerId == null ? null
                : new FirebaseRatingRepository(recipeId, ownerId);

        ownStars = 0;
        stars.setSaveEnabled(false);
        stars.setEnabled(true);
        stars.setOnRatingBarChangeListener((bar, rating, fromUser) -> {
            if (!fromUser) return;
            if (!activity.requireVerifiedSession() || repository == null || rating < 1) {
                bar.setRating(ownStars);
                return;
            }
            if (rating == ownStars) return;
            bar.setRating(ownStars);
            confirmRating(root, bar, repository, (int) rating);
        });

        if (repository == null) {
            summary.setText(R.string.recipe_rating_sign_in);
        } else {
            summary.setText(R.string.recipe_rating_loading);
            observeRatings(root, stars, repository);
        }
    }

    private void observeRatings(View root, RatingBar stars, FirebaseRatingRepository repository) {
        TextView summary = text(root, R.id.recipe_rating_summary);
        ratingListener = repository.observe(new FirebaseRatingRepository.Observer() {
            @Override
            public void onRatingsChanged(double average, int count, int savedStars) {
                if (getView() != root) return;
                ownStars = savedStars;
                if (stars.isEnabled()) stars.setRating(savedStars);
                summary.setText(count == 0 ? getString(R.string.recipe_rating_empty)
                        : getResources().getQuantityString(R.plurals.recipe_rating_summary, count, average, count));
            }

            @Override
            public void onError() {
                if (getView() != root) return;
                ratingListener = null;
                summary.setText(R.string.recipe_rating_load_failed);
            }
        });
    }

    private void confirmRating(View root, RatingBar stars, FirebaseRatingRepository repository, int rating) {
        if (ratingConfirmation != null) return;

        ratingConfirmation = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.recipe_rating_confirm_title)
                .setMessage(getResources().getQuantityString(R.plurals.recipe_rating_confirm_message, rating, rating))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_rating_confirm_save, (dialog, which) -> {
                    if (getView() != root) return;
                    stars.setRating(rating);
                    saveRating(root, stars, repository, rating);
                })
                .create();
        ratingConfirmation.setOnDismissListener(dialog -> ratingConfirmation = null);
        ratingConfirmation.show();
    }

    private void saveRating(View root, RatingBar stars, FirebaseRatingRepository repository, int rating) {
        stars.setEnabled(false);
        repository.save(rating).addOnCompleteListener(task -> {
            if (getView() != root) return;
            if (task.isSuccessful()) {
                ownStars = rating;
                if (ratingListener == null) observeRatings(root, stars, repository);
            } else {
                Log.w(RATING_LOG_TAG, "Could not save recipe rating", task.getException());
                Toast.makeText(requireContext(), R.string.recipe_rating_save_failed, Toast.LENGTH_SHORT).show();
            }
            stars.setRating(ownStars);
            stars.setEnabled(true);
        });
    }

    private void setupRecipeMenu(MaterialToolbar toolbar, Recipe recipe) {
        toolbar.inflateMenu(R.menu.recipe_detail_menu);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() != R.id.recipe_detail_report) return false;

            MainActivity activity = (MainActivity) requireActivity();
            activity.openProtectedFragment(ReportFormFragment.newForTarget(recipe.id));
            return true;
        });
    }

    private void setupAddToShoppingList(View root, Recipe recipe, ArrayList<String> ingredientRows) {
        View addButton = root.findViewById(R.id.recipe_detail_add_to_shopping);
        if (ingredientRows.isEmpty()) return;

        addButton.setVisibility(View.VISIBLE);
        addButton.setOnClickListener(view -> {
            MainActivity activity = (MainActivity) requireActivity();
            activity.openProtectedFragment(RecipeIngredientsToListFragment.newInstance(
                    getString(recipe.title), recipe.servings, ingredientRows));
        });
    }

    private void showPhoto(View root, Recipe recipe) {
        ImageView photo = root.findViewById(R.id.iv_recipe_detail_photo);
        if (recipe.photo == 0) {
            photo.setVisibility(View.GONE);
        } else {
            photo.setImageResource(recipe.photo);
        }
    }

    private ArrayList<String> formatIngredientRows(Recipe recipe) {
        ArrayList<String> ingredients = new ArrayList<>();
        for (Amount amount : recipe.ingredients) {
            ingredients.add(getString(R.string.search_detail_ingredient,
                    RecipeSearchPreviewData.ingredientName(amount.ingredientId), amount.quantity));
        }
        return ingredients;
    }

    private String formatAllergens(Recipe recipe) {
        List<String> names = new ArrayList<>();
        for (int allergen : recipe.allergens) names.add(getString(allergen));
        return names.isEmpty() ? getString(R.string.search_detail_no_allergens)
                : getString(R.string.search_detail_allergens, String.join(", ", names));
    }

    private static TextView text(View root, int viewId) {
        return root.findViewById(viewId);
    }

    @Override
    public void onDestroyView() {
        if (discussion != null) {
            discussion.stop();
            discussion = null;
        }
        if (ratingConfirmation != null) {
            ratingConfirmation.dismiss();
            ratingConfirmation = null;
        }
        if (ratingListener != null) {
            ratingListener.remove();
            ratingListener = null;
        }
        if (stopModerationListener != null) {
            stopModerationListener.run();
            stopModerationListener = null;
        }
        super.onDestroyView();
    }
}
