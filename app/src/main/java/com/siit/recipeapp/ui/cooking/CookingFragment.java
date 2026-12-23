package com.siit.recipeapp.ui.cooking;

import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.ui.recipe.RecipeDetailViewModel;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CookingFragment extends Fragment {

    private static final String ARG_RECIPE_ID = "recipe_id";
    private static final String ARG_SAVED = "saved_recipe";
    private static final String ARG_SERVINGS = "servings";
    private static final String STATE_PAGE = "cooking_page";

    // Nula je lista namirnica, od jedan pocinju koraci
    private int page;
    private int servings;
    private Recipe recipe;
    private final List<RecipeStep> steps = new ArrayList<>();

    public CookingFragment() {
        super(R.layout.fragment_cooking);
    }

    public static CookingFragment newInstance(String recipeId, boolean saved, int servings) {
        CookingFragment fragment = new CookingFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_RECIPE_ID, recipeId);
        arguments.putBoolean(ARG_SAVED, saved);
        arguments.putInt(ARG_SERVINGS, servings);
        fragment.setArguments(arguments);
        return fragment;
    }


    // ===== Lifecycle =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        super.onViewCreated(root, state);
        if (state != null) page = state.getInt(STATE_PAGE, 0);

        Bundle arguments = requireArguments();
        servings = arguments.getInt(ARG_SERVINGS);
        String recipeId = arguments.getString(ARG_RECIPE_ID);
        boolean saved = arguments.getBoolean(ARG_SAVED);

        MaterialToolbar toolbar = root.findViewById(R.id.cooking_toolbar);
        toolbar.setNavigationOnClickListener(v -> confirmExit());
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(),
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        confirmExit();
                    }
                });

        root.findViewById(R.id.btn_cooking_previous).setOnClickListener(v -> previousPage());
        root.findViewById(R.id.btn_cooking_next).setOnClickListener(v -> {
            if (recipe == null) return;
            if (page == steps.size()) closeCooking();
            else nextPage();
        });

        RecipeDetailViewModel model = new ViewModelProvider(this).get(RecipeDetailViewModel.class);
        model.state().observe(getViewLifecycleOwner(), detail -> {
            if (detail.notice != 0 || detail.recipe == null) {
                recipe = null;
                steps.clear();
                showNotice(root, detail.notice == 0 ? R.string.cooking_loading : detail.notice);
                return;
            }
            recipe = detail.recipe;
            steps.clear();
            if (recipe.getSteps() != null) {
                for (RecipeStep step : recipe.getSteps()) {
                    if (step != null) steps.add(step);
                }
            }
            steps.sort((first, second) -> Integer.compare(first.getPosition(), second.getPosition()));
            if (steps.isEmpty()) {
                recipe = null;
                showNotice(root, R.string.cooking_no_steps);
                return;
            }
            page = Math.max(0, Math.min(page, steps.size()));
            renderPage();
        });
        model.load(saved ? recipeId : null, saved ? null : recipeId, null);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(STATE_PAGE, page);
    }

    @Override
    public void onDestroyView() {
        clearPhotos(requireView());
        super.onDestroyView();
    }


    // ===== Navigacija =====

    private void previousPage() {
        if (recipe == null || page == 0) return;
        page--;
        renderPage();
        scrollToTop();
    }

    private void nextPage() {
        if (recipe == null || page >= steps.size()) return;
        page++;
        renderPage();
        scrollToTop();
    }

    private void scrollToTop() {
        ScrollView scroll = requireView().findViewById(R.id.scroll_cooking_content);
        scroll.scrollTo(0, 0);
    }

    private void confirmExit() {
        if (recipe == null) {
            closeCooking();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.cooking_exit_title)
                .setMessage(R.string.cooking_exit_message)
                .setNegativeButton(R.string.cooking_exit_cancel, null)
                .setPositiveButton(R.string.cooking_exit_confirm, (dialog, which) -> closeCooking())
                .show();
    }

    private void closeCooking() {
        getParentFragmentManager().popBackStack();
    }


    // ===== Prikaz =====

    private void showNotice(View root, int message) {
        clearPhotos(root);
        text(root, R.id.tv_cooking_notice).setText(message);
        root.findViewById(R.id.tv_cooking_notice).setVisibility(View.VISIBLE);
        root.findViewById(R.id.ll_cooking_content).setVisibility(View.GONE);
        root.findViewById(R.id.ll_cooking_navigation).setVisibility(View.GONE);
    }

    private void renderPage() {
        View root = requireView();
        root.findViewById(R.id.tv_cooking_notice).setVisibility(View.GONE);
        root.findViewById(R.id.ll_cooking_content).setVisibility(View.VISIBLE);
        root.findViewById(R.id.ll_cooking_navigation).setVisibility(View.VISIBLE);
        text(root, R.id.tv_cooking_recipe_name).setText(recipe.getTitle());

        boolean ingredients = page == 0;
        root.findViewById(R.id.ll_cooking_ingredients).setVisibility(
                ingredients ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.ll_cooking_step).setVisibility(
                ingredients ? View.GONE : View.VISIBLE);

        if (ingredients) {
            clearPhotos(root);
            bindIngredients(root);
        } else {
            bindStep(root, steps.get(page - 1));
        }

        root.findViewById(R.id.btn_cooking_previous).setEnabled(page > 0);
        Button next = root.findViewById(R.id.btn_cooking_next);
        next.setText(ingredients ? R.string.cooking_start_steps
                : page == steps.size() ? R.string.cooking_finish : R.string.cooking_next);
    }

    private void bindIngredients(View root) {
        int original = recipe.getServings();
        int selected = servings > 0 ? servings : original;
        double factor = original > 0 && selected > 0 ? (double) selected / original : 1.0;
        text(root, R.id.tv_cooking_servings).setText(getResources().getQuantityString(
                R.plurals.search_detail_servings, selected, selected));

        NumberFormat format = NumberFormat.getNumberInstance();
        format.setMaximumFractionDigits(6);
        SpannableStringBuilder rows = new SpannableStringBuilder();
        if (recipe.getIngredients() != null) {
            for (RecipeIngredient ingredient : recipe.getIngredients()) {
                if (ingredient == null || ingredient.getIngredient() == null) continue;
                if (rows.length() > 0) rows.append('\n');
                int start = rows.length();
                String name = ingredient.getIngredient().getName();
                if (ingredient.getQuantity() == null) {
                    rows.append(name);
                } else if (ingredient.getUnit() == null) {
                    rows.append(name).append(" (")
                            .append(format.format(ingredient.getQuantity() * factor)).append(")");
                } else {
                    rows.append(getString(R.string.recipe_detail_saved_ingredient, name,
                            format.format(ingredient.getQuantity() * factor),
                            ingredient.getUnit().getAbbreviation()));
                }
                if (ingredient.getIngredient().getKind() == IngredientKind.BRANDED
                        && rows.length() > start) {
                    rows.setSpan(new ForegroundColorSpan(requireContext().getColor(R.color.app_primary)),
                            start, rows.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }
        TextView ingredients = text(root, R.id.tv_cooking_ingredients);
        if (rows.length() == 0) ingredients.setText(R.string.cooking_no_ingredients);
        else ingredients.setText(rows);
    }

    private void bindStep(View root, RecipeStep step) {
        text(root, R.id.tv_cooking_step_counter).setText(getString(
                R.string.cooking_step_counter, page, steps.size()));
        text(root, R.id.tv_cooking_step_title).setText(step.getTitle());
        text(root, R.id.tv_cooking_step_description).setText(step.getDescription());

        TextView type = text(root, R.id.tv_cooking_step_type);
        if (step.getPreparationType() == null) {
            type.setVisibility(View.GONE);
        } else {
            String name = step.getPreparationType().name().replace('_', ' ').toLowerCase(Locale.ROOT);
            name = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
            type.setText(getString(R.string.recipe_detail_step_type, name));
            type.setVisibility(View.VISIBLE);
        }

        TextView duration = text(root, R.id.tv_cooking_step_duration);
        if (step.getDurationMinutes() == null) {
            duration.setVisibility(View.GONE);
        } else {
            duration.setText(getString(R.string.recipe_detail_step_duration, step.getDurationMinutes()));
            duration.setVisibility(View.VISIBLE);
        }
        bindPhotos(root, step);
    }

    private void bindPhotos(View root, RecipeStep step) {
        clearPhotos(root);
        LinearLayout photos = root.findViewById(R.id.ll_cooking_photos);
        if (step.getPhotos() != null) {
            for (MediaAsset photo : step.getPhotos()) {
                if (photo == null || photo.getUri() == null || photo.getUri().isBlank()) continue;
                ImageView image = new ImageView(requireContext());
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(240), dp(200));
                params.setMarginEnd(dp(8));
                image.setLayoutParams(params);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setContentDescription(getString(R.string.cooking_photo_description));
                photos.addView(image);
                Glide.with(this).load(photo.getUri()).into(image);
            }
        }
        root.findViewById(R.id.scroll_cooking_photos).setVisibility(
                photos.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    private void clearPhotos(View root) {
        LinearLayout photos = root.findViewById(R.id.ll_cooking_photos);
        for (int i = 0; i < photos.getChildCount(); i++) {
            Glide.with(this).clear(photos.getChildAt(i));
        }
        photos.removeAllViews();
        root.findViewById(R.id.scroll_cooking_photos).scrollTo(0, 0);
    }

    private TextView text(View root, int id) {
        return root.findViewById(id);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
