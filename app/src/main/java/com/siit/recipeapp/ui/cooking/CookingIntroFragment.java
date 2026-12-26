package com.siit.recipeapp.ui.cooking;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.recipe.RecipeDetailViewModel;
import com.siit.recipeapp.ui.report.ReportUi;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// S1 Prikazuje namirnice i uvod u rezim kuvanja.
public class CookingIntroFragment extends Fragment {

    // Argumenti

    private static final String ARG_RECIPE_ID = "recipe_id";
    private static final String ARG_SAVED = "saved_recipe";
    private static final String ARG_SERVINGS = "servings";


    // Svojstva

    private Object photoBinding;
    private Runnable stopModeration;
    private Recipe boundRecipe;
    private int boundServings;
    private boolean leaving;
    private final List<String> photoUrls = new ArrayList<>();
    private int photoIndex;


    // Veze

    private View root;
    private RequestManager images;
    private ReportService reports;
    private View gallery;
    private ShapeableImageView photoImage;
    private View previousPhoto;
    private View nextPhoto;
    private LinearLayout rows;


    // Constructor

    public CookingIntroFragment() {
        super(R.layout.fragment_cooking_intro);
    }

    public static CookingIntroFragment newInstance(String recipeId, boolean saved, int servings) {
        CookingIntroFragment fragment = new CookingIntroFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_RECIPE_ID, recipeId);
        arguments.putBoolean(ARG_SAVED, saved);
        arguments.putInt(ARG_SERVINGS, servings);
        fragment.setArguments(arguments);
        return fragment;
    }


    // ===== Lifecycle =====

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);

        configureViews(view);

        Bundle arguments = requireArguments();
        String recipeId = arguments.getString(ARG_RECIPE_ID);
        boolean saved = arguments.getBoolean(ARG_SAVED);
        int servings = arguments.getInt(ARG_SERVINGS);

        RecipeDetailViewModel model = new ViewModelProvider(this).get(RecipeDetailViewModel.class);
        model.state().observe(getViewLifecycleOwner(), detail -> bindRecipe(detail, servings));
        model.load(saved ? recipeId : null, saved ? null : recipeId, null);
    }

    @Override
    public void onDestroyView() {
        clear();
        root = null;
        images = null;
        reports = null;
        gallery = null;
        photoImage = null;
        previousPhoto = null;
        nextPhoto = null;
        rows = null;
        super.onDestroyView();
    }


    // ===== Inicijalizacija i ucitavanje =====

    private void configureViews(View view) {
        root = view;
        leaving = false;
        images = Glide.with(this);
        reports = ReportUi.serviceIfConfigured(requireContext()); // S2
        gallery = view.findViewById(R.id.cooking_intro_gallery);
        photoImage = view.findViewById(R.id.iv_cooking_intro_photo);
        previousPhoto = view.findViewById(R.id.btn_cooking_intro_photo_previous);
        nextPhoto = view.findViewById(R.id.btn_cooking_intro_photo_next);

        photoImage.setShapeAppearanceModel(ShapeAppearanceModel.builder()
                .setAllCornerSizes(dp(12))
                .build());

        previousPhoto.setOnClickListener(v -> changePhoto(-1));
        nextPhoto.setOnClickListener(v -> changePhoto(1));
        rows = view.findViewById(R.id.ll_cooking_ingredient_rows);

        View back = view.findViewById(R.id.btn_cooking_intro_back);
        View play = view.findViewById(R.id.btn_cooking_intro_play);

        back.setOnClickListener(v -> closeIntro());
        play.setOnClickListener(v -> startCooking());
    }

    private void bindRecipe(RecipeDetailViewModel.State detail, int servings) {
        View card = root.findViewById(R.id.card_cooking_intro);
        View play = root.findViewById(R.id.btn_cooking_intro_play);
        TextView notice = root.findViewById(R.id.tv_cooking_intro_notice);

        if (detail.notice != 0 || detail.recipe == null) {
            clear();
            card.setVisibility(View.GONE);
            play.setEnabled(false);
            notice.setText(detail.notice == 0 ? R.string.cooking_loading : detail.notice);
            notice.setVisibility(View.VISIBLE);
            return;
        }

        boolean hasSteps = false;
        if (detail.recipe.getSteps() != null) {
            for (RecipeStep step : detail.recipe.getSteps()) {
                if (step != null) {
                    hasSteps = true;
                    break;
                }
            }
        }
        if (!hasSteps) {
            clear();
            card.setVisibility(View.GONE);
            play.setEnabled(false);
            notice.setText(R.string.cooking_no_steps);
            notice.setVisibility(View.VISIBLE);
            return;
        }

        bind(detail.recipe, servings);
        notice.setVisibility(View.GONE);
        card.setVisibility(View.VISIBLE);
        play.setEnabled(true);
    }


    // ===== Navigacija =====

    private void closeIntro() {
        if (leaving) return;
        FragmentManager manager = getParentFragmentManager();
        if (manager.isStateSaved()) return;
        leaving = true;
        manager.popBackStack();
    }

    private void startCooking() {
        if (leaving || boundRecipe == null) return;
        FragmentManager manager = getParentFragmentManager();
        if (manager.isStateSaved() || manager.getBackStackEntryCount() == 0) return;

        Bundle arguments = requireArguments();
        CookingFragment cooking = CookingFragment.newInstance(
                arguments.getString(ARG_RECIPE_ID), arguments.getBoolean(ARG_SAVED));

        leaving = true;
        // Pop i replace se izvrsavaju zajedno, bez prikaza detalja izmedju njih.
        manager.popBackStack();

        manager.beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, cooking)
                .addToBackStack(null)
                .commit();
    }

    // ===== Prikaz =====

    private void bind(Recipe recipe, int servings) {
        if (boundRecipe == recipe && boundServings == servings) return;

        clear();
        boundRecipe = recipe;
        boundServings = servings;

        TextView title = root.findViewById(R.id.tv_cooking_intro_recipe_name);
        title.setText(recipe.getTitle());

        bindIngredients(recipe, servings);
        bindPhotos(recipe);
    }

    private void bindIngredients(Recipe recipe, int servings) {
        int original = recipe.getServings();
        int selected = servings > 0 ? servings : original;
        double factor = original > 0 && selected > 0 ? (double) selected / original : 1.0;

        TextView count = root.findViewById(R.id.tv_cooking_servings);
        count.setText(String.valueOf(selected));

        NumberFormat format = NumberFormat.getNumberInstance();
        format.setMaximumFractionDigits(6);

        rows.removeAllViews();
        if (recipe.getIngredients() != null) {
            for (RecipeIngredient ingredient : recipe.getIngredients()) {
                if (ingredient == null || ingredient.getIngredient() == null) continue;

                String name = ingredient.getIngredient().getName();
                String amount = "";

                if (ingredient.getQuantity() != null) {
                    amount = format.format(ingredient.getQuantity() * factor);
                    if (ingredient.getUnit() != null && ingredient.getUnit().getAbbreviation() != null) {
                        amount += " " + ingredient.getUnit().getAbbreviation();
                    }
                }

                boolean branded = ingredient.getIngredient().getKind() == IngredientKind.BRANDED;
                addIngredientRow(name, amount, branded);
            }
        }

        root.findViewById(R.id.tv_cooking_ingredients_empty).setVisibility(
                rows.getChildCount() == 0 ? View.VISIBLE : View.GONE);
    }

    private void addIngredientRow(String name, String amount, boolean branded) {
        Context context = root.getContext();

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));

        if (rows.getChildCount() % 2 == 0) {
            row.setBackgroundColor(context.getColor(R.color.app_surface));
        }

        TextView label = new TextView(context);
        label.setText(name);
        label.setTextSize(16);
        label.setTextColor(context.getColor(branded ? R.color.app_primary : R.color.app_text));
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView quantity = new TextView(context);
        quantity.setText(amount);
        quantity.setTextSize(16);
        quantity.setTextColor(context.getColor(R.color.app_text));
        quantity.setGravity(Gravity.END);
        LinearLayout.LayoutParams quantityParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        quantityParams.setMarginStart(dp(12));
        row.addView(quantity, quantityParams);

        rows.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }


    // ===== Fotografije =====

    private void bindPhotos(Recipe recipe) {
        if (reports == null) {
            renderPhotos(recipe, Set.of(), false);
            return;
        }

        // S2 Pracenje moderacije fotografija
        Object binding = new Object();
        photoBinding = binding;
        stopModeration = reports.observeRemovedRecipePhotos(recipe.getId(), (removed, available) -> {
            if (photoBinding == binding) renderPhotos(recipe, removed, available);
        });
    }

    private void renderPhotos(Recipe recipe, Set<String> removed, boolean available) {
        List<String> visible = new ArrayList<>();

        addPhoto(visible, recipe, recipe.getMainPhoto(), true, removed, available);

        if (recipe.getAdditionalPhotos() != null) {
            for (MediaAsset photo : recipe.getAdditionalPhotos()) {
                addPhoto(visible, recipe, photo, false, removed, available);
            }
        }

        if (photoUrls.equals(visible)) return;

        String current = photoUrls.isEmpty() ? null : photoUrls.get(photoIndex);
        photoUrls.clear();
        photoUrls.addAll(visible);
        photoIndex = Math.max(0, photoUrls.indexOf(current));

        showPhoto();
    }

    private void addPhoto(List<String> visible, Recipe recipe, MediaAsset photo,
                          boolean main, Set<String> removed, boolean available) {
        if (photo == null || photo.getUri() == null || photo.getUri().isBlank()) return;

        String url = photo.getUri();
        // S2 Filtriranje moderisanih fotografija
        if (url.startsWith("https://") && (!available || removed.contains(
                ReportTarget.recipePhotoTargetId(recipe.getId(), main, url)))) return;

        visible.add(url);
    }

    // Prelazak na prethodnu ili sledecu fotografiju
    private void changePhoto(int direction) {
        if (photoUrls.size() < 2) return;

        photoIndex = (photoIndex + direction + photoUrls.size()) % photoUrls.size();
        showPhoto();
    }

    private void showPhoto() {
        if (photoUrls.isEmpty()) {
            clearPhotos();
            return;
        }

        gallery.setVisibility(View.VISIBLE);
        int visibility = photoUrls.size() > 1 ? View.VISIBLE : View.GONE;
        previousPhoto.setVisibility(visibility);
        nextPhoto.setVisibility(visibility);

        images.load(photoUrls.get(photoIndex)).into(photoImage);
    }

    private void clearPhotos() {
        images.clear(photoImage);
        photoUrls.clear();
        photoIndex = 0;
        gallery.setVisibility(View.GONE);
    }

    private void clear() {
        photoBinding = null;
        boundRecipe = null;
        if (stopModeration != null) {
            stopModeration.run();
            stopModeration = null;
        }
        clearPhotos();
    }

    private int dp(int value) {
        return Math.round(value * root.getResources().getDisplayMetrics().density);
    }
}
