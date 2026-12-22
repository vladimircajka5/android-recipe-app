package com.siit.recipeapp.ui.recipe;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeCatalogRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseRatingRepository;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData.Amount;
import com.siit.recipeapp.ui.report.ReportFormFragment;
import com.siit.recipeapp.domain.service.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.ui.shopping.RecipeIngredientsToListFragment;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class RecipeDetailFragment extends Fragment {
    private static final String RATING_LOG_TAG = "RecipeRatings";
    private static final String ARG_PREVIEW_ID = "preview_recipe_id";
    private static final String ARG_SAVED_ID = "saved_recipe_id";
    private static final String ARG_PUBLIC_ID = "public_recipe_id";
    private ListenerRegistration publicRecipeListener;
    private Recipe publicRecipe;
    private int publicRecipeNotice;
    private int publicModerationNotice;
    private Runnable stopModerationListener;
    private Runnable stopPhotoModeration;
    private ListenerRegistration ratingListener;
    private int ownStars;
    private AlertDialog ratingConfirmation;
    private RecipeDiscussion discussion;

    public RecipeDetailFragment() {
        super(R.layout.fragment_recipe_detail);
    }

    public static RecipeDetailFragment newPreview(String recipeId) {
        return withRecipeId(ARG_PREVIEW_ID, recipeId);
    }

    public static RecipeDetailFragment newSaved(String recipeId) {
        return withRecipeId(ARG_SAVED_ID, recipeId);
    }

    public static RecipeDetailFragment newPublicRecipe(String recipeId) {
        return withRecipeId(ARG_PUBLIC_ID, recipeId);
    }

    private static RecipeDetailFragment withRecipeId(String argument, String recipeId) {
        RecipeDetailFragment fragment = new RecipeDetailFragment();
        Bundle arguments = new Bundle();
        arguments.putString(argument, recipeId);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        root.findViewById(R.id.recipe_rating_stars).setEnabled(false);
        root.findViewById(R.id.recipe_add_comment).setEnabled(false);

        MaterialToolbar toolbar = root.findViewById(R.id.recipe_detail_preview_toolbar);
        toolbar.setVisibility(View.VISIBLE);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        hidePlaceholderControls(root);

        Bundle arguments = getArguments();
        if (arguments == null) {
            showRecipeUnavailable(root);
            return;
        }

        String savedId = arguments.getString(ARG_SAVED_ID);
        if (savedId != null) {
            loadSavedRecipe(root, savedId);
            return;
        }

        String publicId = arguments.getString(ARG_PUBLIC_ID);
        if (publicId != null) {
            loadPublicRecipe(root, publicId);
            return;
        }

        RecipeSearchPreviewData.Recipe recipe =
                RecipeSearchPreviewData.findRecipe(arguments.getString(ARG_PREVIEW_ID));
        if (recipe == null) {
            showRecipeUnavailable(root);
            return;
        }
        showPreviewRecipe(root, toolbar, recipe);
    }

    private void hidePlaceholderControls(View root) {
        root.findViewById(R.id.tv_recipe_detail_title).setVisibility(View.GONE);
        root.findViewById(R.id.tv_recipe_detail_region).setVisibility(View.GONE);
        root.findViewById(R.id.recipe_detail_actions).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_decrease).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_increase).setVisibility(View.GONE);
    }

    private void showPreviewRecipe(
            View root, MaterialToolbar toolbar, RecipeSearchPreviewData.Recipe recipe) {
        setupRecipeMenu(toolbar, recipe.id);
        setupFeedback(root, recipe.id);
        setupPreviewPhoto(root, recipe);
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
                if (getView() != root) {
                    return;
                }

                boolean removed = ids.contains(recipe.id);
                root.findViewById(R.id.recipe_detail_scroll).setVisibility(removed ? View.GONE : View.VISIBLE);
                root.findViewById(R.id.recipe_removed_notice).setVisibility(removed ? View.VISIBLE : View.GONE);
                toolbar.getMenu().findItem(R.id.recipe_detail_report).setVisible(!removed);
            });
        }
    }

    private void loadSavedRecipe(View root, String recipeId) {
        View content = root.findViewById(R.id.recipe_detail_scroll);
        content.setVisibility(View.GONE);
        RecipeService service = AppRepositories.createRecipeService(
                AppRepositories.createRecipeRepository(requireContext()));
        Handler mainHandler = new Handler(Looper.getMainLooper());

        new Thread(() -> {
            Recipe recipe;
            try {
                recipe = service.findRecipe(recipeId);
            } catch (RuntimeException error) {
                Log.w("RecipeDetail", "Could not load saved recipe", error);
                mainHandler.post(() -> {
                    if (getView() == root) {
                        showRecipeUnavailable(root);
                    }
                });
                return;
            }

            mainHandler.post(() -> {
                if (getView() != root) {
                    return;
                }
                if (recipe == null) {
                    showRecipeUnavailable(root);
                    return;
                }

                bindRecipe(root, recipe);
                setupFeedback(root, recipe.getId());
                content.setVisibility(View.VISIBLE);
            });
        }).start();
    }

    private void showRecipeUnavailable(View root) {
        showRecipeNotice(root, R.string.recipe_editor_unavailable);
    }

    private void showRecipeNotice(View root, int message) {
        root.findViewById(R.id.recipe_detail_scroll).setVisibility(View.GONE);
        TextView notice = text(root, R.id.recipe_removed_notice);
        notice.setText(message);
        notice.setVisibility(View.VISIBLE);
    }

    private void loadPublicRecipe(View root, String recipeId) {
        FirebaseRecipeCatalogRepository repository =
                FirebaseRecipeCatalogRepository.createIfConfigured(requireContext());
        ReportService reports = ReportUi.serviceIfConfigured(requireContext());
        if (repository == null || reports == null) {
            showRecipeNotice(root, R.string.recipe_public_load_failed);
            return;
        }

        publicRecipeNotice = R.string.recipe_public_loading;
        publicModerationNotice = R.string.recipe_public_loading;
        showRecipeNotice(root, publicRecipeNotice);
        stopModerationListener = reports.observeRemovedRecipeIds(
                ids -> updatePublicModeration(root, ids.contains(recipeId) ? R.string.report_recipe_removed : 0),
                error -> {
                    Log.w("RecipeDetail", "Could not load recipe moderation", error);
                    if (publicModerationNotice != R.string.report_recipe_removed) {
                        updatePublicModeration(root, R.string.recipe_public_load_failed);
                    }
                });
        publicRecipeListener = repository.observeRecipe(recipeId, new FirebaseRecipeCatalogRepository.Observer<Recipe>() {
            @Override
            public void onData(@Nullable Recipe recipe, boolean fromCache) {
                int missingNotice = fromCache ? R.string.recipe_public_not_cached : R.string.recipe_public_unavailable;
                updatePublicRecipe(root, recipe, missingNotice);
            }

            @Override
            public void onError(Exception error) {
                Log.w("RecipeDetail", "Could not load public recipe", error);
                updatePublicRecipe(root, null, R.string.recipe_public_load_failed);
            }
        });
    }

    private void updatePublicRecipe(View root, @Nullable Recipe recipe, int missingNotice) {
        if (getView() != root) {
            return;
        }
        boolean recipeChanged = publicRecipe != recipe;
        publicRecipe = recipe;
        publicRecipeNotice = missingNotice;
        renderPublicRecipe(root, recipeChanged);
    }

    private void updatePublicModeration(View root, int notice) {
        if (getView() != root) {
            return;
        }
        publicModerationNotice = notice;
        renderPublicRecipe(root, false);
    }

    private void renderPublicRecipe(View root, boolean recipeChanged) {
        int notice = publicRecipe == null && publicModerationNotice != R.string.report_recipe_removed
                ? publicRecipeNotice : publicModerationNotice;
        if (notice != 0) {
            if (discussion != null) {
                stopFeedback();
                stopRecipePhotos();
            }
            showRecipeNotice(root, notice);
            return;
        }

        if (recipeChanged || discussion == null) {
            bindRecipe(root, publicRecipe);
        }
        if (discussion == null) {
            setupFeedback(root, publicRecipe.getId());
        }
        root.findViewById(R.id.recipe_removed_notice).setVisibility(View.GONE);
        root.findViewById(R.id.recipe_detail_scroll).setVisibility(View.VISIBLE);
    }

    private void bindRecipe(View root, Recipe recipe) {
        stopRecipePhotos();
        ReportService reports = ReportUi.serviceIfConfigured(requireContext());
        if (reports == null) {
            bindSavedPhotos(root, recipe, Set.of(), false);
        } else {
            stopPhotoModeration = reports.observeRemovedRecipePhotos(recipe.getId(), (removed, available) -> {
                if (getView() == root) {
                    bindSavedPhotos(root, recipe, removed, available);
                }
            });
        }

        text(root, R.id.tv_recipe_detail_name).setText(recipe.getTitle());
        text(root, R.id.tv_recipe_detail_author).setText(
                getString(R.string.recipe_detail_author, recipe.getAuthorUsername()));
        text(root, R.id.tv_recipe_detail_duration).setText(
                getString(R.string.search_detail_duration, recipe.getPreparationMinutes()));
        TextView description = text(root, R.id.tv_recipe_detail_description);
        String recipeDescription = recipe.getDescription();
        description.setText(recipeDescription);
        description.setVisibility(recipeDescription != null && !recipeDescription.isBlank()
                ? View.VISIBLE : View.GONE);
        int servings = recipe.getServings();
        text(root, R.id.tv_recipe_detail_servings).setText(getResources().getQuantityString(
                R.plurals.search_detail_servings, servings, servings));

        SpannableStringBuilder ingredients = new SpannableStringBuilder();
        NumberFormat quantityFormat = NumberFormat.getNumberInstance();
        quantityFormat.setMaximumFractionDigits(6);
        for (RecipeIngredient ingredient : recipe.getIngredients()) {
            if (ingredients.length() > 0) ingredients.append('\n');
            int start = ingredients.length();
            if (ingredient.getQuantity() == null) {
                ingredients.append(ingredient.getIngredient().getName());
            } else {
                ingredients.append(getString(R.string.recipe_detail_saved_ingredient,
                        ingredient.getIngredient().getName(),
                        quantityFormat.format(ingredient.getQuantity()),
                        ingredient.getUnit().getAbbreviation()));
            }
            if (ingredient.getIngredient().getKind() == IngredientKind.BRANDED
                    && ingredients.length() > start) {
                ingredients.setSpan(new ForegroundColorSpan(requireContext().getColor(R.color.app_primary)),
                        start, ingredients.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        text(root, R.id.tv_recipe_detail_ingredients_preview).setText(ingredients);

        List<String> allergens = new ArrayList<>();
        for (Allergen allergen : recipe.getAllergens()) {
            allergens.add(allergen.getName());
        }
        String allergenText = formatAllergenNames(allergens);
        if (RecipeService.hasUnknownAllergens(recipe.getIngredients())) {
            String warning = getString(R.string.recipe_editor_allergens_unknown);
            allergenText = allergens.isEmpty() ? warning : allergenText + "\n" + warning;
        }
        text(root, R.id.tv_recipe_detail_allergens).setText(allergenText);

        List<String> steps = new ArrayList<>();
        for (RecipeStep step : recipe.getSteps()) {
            steps.add(getString(R.string.recipe_detail_saved_step,
                    step.getPosition(), step.getTitle(), step.getDescription()));
        }
        text(root, R.id.tv_recipe_detail_steps_preview).setText(String.join("\n\n", steps));
    }

    private void bindSavedPhotos(View root, Recipe recipe, Set<String> removed, boolean reportable) {
        View main = root.findViewById(R.id.recipe_detail_main_photo);
        bindSavedPhoto(main, recipe.getId(), recipe.getMainPhoto(), true, removed, reportable);

        LinearLayout gallery = root.findViewById(R.id.recipe_detail_additional_photos);
        for (int index = 0; index < gallery.getChildCount(); index++) {
            ImageView image = gallery.getChildAt(index).findViewById(R.id.recipe_reportable_photo_image);
            Glide.with(this).clear(image);
        }
        gallery.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(root.getContext());
        float density = root.getResources().getDisplayMetrics().density;
        for (MediaAsset photo : recipe.getAdditionalPhotos()) {
            View item = inflater.inflate(R.layout.item_recipe_reportable_photo, gallery, false);
            if (bindSavedPhoto(item, recipe.getId(), photo, false, removed, reportable)) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        Math.round(224 * density), ViewGroup.LayoutParams.WRAP_CONTENT);
                params.setMarginEnd(Math.round(8 * density));
                gallery.addView(item, params);
            }
        }
        root.findViewById(R.id.recipe_detail_gallery).setVisibility(
                gallery.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    private boolean bindSavedPhoto(View item, String recipeId, @Nullable MediaAsset photo,
                                   boolean main, Set<String> removed, boolean reportable) {
        ImageView image = item.findViewById(R.id.recipe_reportable_photo_image);
        String url = photo == null ? null : photo.getUri();
        String targetId = url != null && url.startsWith("https://")
                ? ReportTarget.recipePhotoTargetId(recipeId, main, url) : null;
        if (url == null || (targetId != null && removed.contains(targetId))) {
            Glide.with(this).clear(image);
            item.setVisibility(View.GONE);
            return false;
        }
        item.setVisibility(View.VISIBLE);
        Glide.with(this).load(url).into(image);
        View flag = item.findViewById(R.id.recipe_reportable_photo_flag);
        flag.setVisibility(reportable && targetId != null ? View.VISIBLE : View.GONE);
        flag.setOnClickListener(view -> ((MainActivity) requireActivity())
                .openProtectedFragment(ReportFormFragment.newForTarget(targetId)));
        return true;
    }

    private void setupFeedback(View root, String recipeId) {
        setupRatings(root, recipeId);
        root.findViewById(R.id.recipe_add_comment).setEnabled(true);
        discussion = new RecipeDiscussion(this, root, recipeId);
        discussion.start();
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
            if (!fromUser) {
                return;
            }
            if (!activity.requireVerifiedSession() || repository == null || rating < 1) {
                bar.setRating(ownStars);
                return;
            }
            if (rating == ownStars) {
                return;
            }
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
                if (getView() != root) {
                    return;
                }
                ownStars = savedStars;
                if (stars.isEnabled()) {
                    stars.setRating(savedStars);
                }
                summary.setText(count == 0 ? getString(R.string.recipe_rating_empty)
                        : getResources().getQuantityString(R.plurals.recipe_rating_summary, count, average, count));
            }

            @Override
            public void onError() {
                if (getView() != root) {
                    return;
                }
                ratingListener = null;
                summary.setText(R.string.recipe_rating_load_failed);
            }
        });
    }

    private void confirmRating(View root, RatingBar stars, FirebaseRatingRepository repository, int rating) {
        if (ratingConfirmation != null) {
            return;
        }

        ratingConfirmation = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.recipe_rating_confirm_title)
                .setMessage(getResources().getQuantityString(R.plurals.recipe_rating_confirm_message, rating, rating))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_rating_confirm_save, (dialog, which) -> {
                    if (getView() != root) {
                        return;
                    }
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
            if (getView() != root) {
                return;
            }
            if (task.isSuccessful()) {
                ownStars = rating;
                if (ratingListener == null) {
                    observeRatings(root, stars, repository);
                }
            } else {
                Log.w(RATING_LOG_TAG, "Could not save recipe rating", task.getException());
                Toast.makeText(requireContext(), R.string.recipe_rating_save_failed, Toast.LENGTH_SHORT).show();
            }
            stars.setRating(ownStars);
            stars.setEnabled(true);
        });
    }

    private void setupRecipeMenu(MaterialToolbar toolbar, String recipeId) {
        toolbar.inflateMenu(R.menu.recipe_detail_menu);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() != R.id.recipe_detail_report) {
                return false;
            }

            MainActivity activity = (MainActivity) requireActivity();
            activity.openProtectedFragment(ReportFormFragment.newForTarget(recipeId));
            return true;
        });
    }

    private void setupAddToShoppingList(View root, RecipeSearchPreviewData.Recipe recipe, ArrayList<String> ingredientRows) {
        View addButton = root.findViewById(R.id.recipe_detail_add_to_shopping);
        if (ingredientRows.isEmpty()) {
            return;
        }

        addButton.setVisibility(View.VISIBLE);
        addButton.setOnClickListener(view -> {
            MainActivity activity = (MainActivity) requireActivity();
            activity.openProtectedFragment(RecipeIngredientsToListFragment.newInstance(
                    getString(recipe.title), recipe.servings, ingredientRows));
        });
    }

    private void setupPreviewPhoto(View root, RecipeSearchPreviewData.Recipe recipe) {
        if (recipe.photo == 0) {
            return;
        }
        View main = root.findViewById(R.id.recipe_detail_main_photo);
        ImageView image = main.findViewById(R.id.recipe_reportable_photo_image);
        image.setImageResource(recipe.photo);
        ReportService reports = ReportUi.serviceIfConfigured(requireContext());
        if (reports == null || !"pancakes".equals(recipe.id)) {
            main.setVisibility(View.VISIBLE);
            return;
        }
        View flag = main.findViewById(R.id.recipe_reportable_photo_flag);
        flag.setOnClickListener(view -> ((MainActivity) requireActivity()).openProtectedFragment(
                ReportFormFragment.newForTarget(ReportTarget.PANCAKES_PHOTO_ID)));
        stopPhotoModeration = reports.observeRemovedRecipePhotos(recipe.id, (removed, available) -> {
            if (getView() == root) {
                boolean hidden = removed.contains(ReportTarget.PANCAKES_PHOTO_ID);
                main.setVisibility(hidden ? View.GONE : View.VISIBLE);
                flag.setVisibility(available && !hidden ? View.VISIBLE : View.GONE);
            }
        });
    }

    private ArrayList<String> formatIngredientRows(RecipeSearchPreviewData.Recipe recipe) {
        ArrayList<String> ingredients = new ArrayList<>();
        for (Amount amount : recipe.ingredients) {
            ingredients.add(getString(R.string.search_detail_ingredient,
                    RecipeSearchPreviewData.ingredientName(amount.ingredientId), amount.quantity));
        }
        return ingredients;
    }

    private String formatAllergens(RecipeSearchPreviewData.Recipe recipe) {
        List<String> names = new ArrayList<>();
        for (int allergen : recipe.allergens) {
            names.add(getString(allergen));
        }
        return formatAllergenNames(names);
    }

    private String formatAllergenNames(List<String> names) {
        return names.isEmpty() ? getString(R.string.search_detail_no_allergens)
                : getString(R.string.search_detail_allergens, String.join(", ", names));
    }

    private static TextView text(View root, int viewId) {
        return root.findViewById(viewId);
    }

    private void stopFeedback() {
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
    }

    private void stopRecipePhotos() {
        if (stopPhotoModeration != null) {
            stopPhotoModeration.run();
            stopPhotoModeration = null;
        }
    }

    @Override
    public void onDestroyView() {
        if (publicRecipeListener != null) {
            publicRecipeListener.remove();
            publicRecipeListener = null;
        }
        publicRecipe = null;
        stopFeedback();
        if (stopModerationListener != null) {
            stopModerationListener.run();
            stopModerationListener = null;
        }
        stopRecipePhotos();
        super.onDestroyView();
    }
}
