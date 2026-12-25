package com.siit.recipeapp.ui.recipe;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.bumptech.glide.Glide;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import com.siit.recipeapp.R;
import com.siit.recipeapp.RecipeApplication;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.domain.service.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.ui.search.RecipeSearchAdapter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public class RecipeListFragment extends Fragment {

    // Argumenti

    public static final String ARG_FAVORITES = "favorites";
    private static final String SETTINGS = "app_settings";
    private static final String RECIPE_DETAILED_VIEW = "recipe_detailed_view";


    // Svojstva

    private boolean favorites = false;
    private boolean detailedView = false;
    private boolean modeInitialized;
    private boolean ownRecipesLoaded;
    private List<Recipe> myRecipes = new ArrayList<>();
    private List<List<Object>> displayedRecipeState;
    private List<Recipe> favoriteRecipes;
    private Set<String> removedRecipeIds;
    private boolean favoritesIncomplete;
    private boolean favoritesFailed;
    private Object favoritesBinding;


    // Veze

    private RecipeService recipeService;
    private RecipeCardAdapter adapter;
    private RecipeSearchAdapter detailedAdapter;
    private ReportService reportService;
    private Runnable stopFavorites;
    private Runnable stopModeration;


    // Constructor

    public RecipeListFragment() {
        // Required empty public constructor
    }


    // ===== Lifecycle =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {

        return inflater.inflate(
                R.layout.fragment_recipe_list, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view,
                              @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);


        // ===== Povezivanje =====

        MaterialButton btnMyRecipes =
                view.findViewById(R.id.btn_recipe_list_my_recipes);

        MaterialButton btnFavorites =
                view.findViewById(R.id.btn_recipe_list_favorites);

        FloatingActionButton btnCreate =
                view.findViewById(R.id.btn_recipe_list_create);

        FloatingActionButton btnViewMode =
                view.findViewById(R.id.btn_recipe_list_view_mode);

        RecyclerView rvRecipes =
                view.findViewById(R.id.rv_recipe_list);

        displayedRecipeState = null;
        recipeService = AppRepositories.createRecipeService(requireContext());

        reportService = ReportUi.serviceIfConfigured(requireContext());
        adapter = new RecipeCardAdapter(this::onRecipeClicked, reportService, recipeService);
        detailedAdapter = new RecipeSearchAdapter(this::onRecipeClicked, Glide.with(this),
                reportService, UserDataSession.currentOwnerId(requireContext()), false, recipeService);

        rvRecipes.setLayoutManager(
                new LinearLayoutManager(requireContext()));
        rvRecipes.setItemAnimator(null);

        // Vrati prethodno izabrani prikaz
        detailedView = requireContext().getSharedPreferences(SETTINGS, Context.MODE_PRIVATE)
                .getBoolean(RECIPE_DETAILED_VIEW, false);
        if (savedInstanceState != null) {

            favorites = savedInstanceState.getBoolean(ARG_FAVORITES);

        } else if (!modeInitialized && getArguments() != null) {

            favorites = getArguments().getBoolean(
                    ARG_FAVORITES, false);
        }
        modeInitialized = true;
        rvRecipes.setAdapter(detailedView ? detailedAdapter : adapter);
        updateViewModeButton(btnViewMode);


        // ===== Navigacija =====

        btnMyRecipes.setOnClickListener(v -> {

            if (!favorites) return;
            favorites = false;
            stopFavoriteRecipes();
            updateMode(view);
        });

        btnFavorites.setOnClickListener(v -> {

            if (favorites) return;
            favorites = true;
            updateMode(view);
            observeFavoriteRecipes(view);
        });

        btnViewMode.setOnClickListener(v -> {
            detailedView = !detailedView;
            requireContext().getSharedPreferences(SETTINGS, Context.MODE_PRIVATE)
                    .edit().putBoolean(RECIPE_DETAILED_VIEW, detailedView).apply();
            rvRecipes.setAdapter(detailedView ? detailedAdapter : adapter);
            updateViewModeButton(btnViewMode);
        });

        btnCreate.setOnClickListener(v -> {

            getParentFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container,
                            new RecipeEditorFragment())
                    .addToBackStack(null)
                    .commit();
        });


        // ===== Funkcionalnosti =====

        // Pracenje promena recepata u lokalnoj bazi
        recipeService.observeOwnRecipes()
                .observe(getViewLifecycleOwner(), recipes -> {

                    myRecipes = recipes;
                    ownRecipesLoaded = true;
                    if (!favorites) updateMode(view);
                });

        updateMode(view);
        if (favorites) observeFavoriteRecipes(view);

        // Osvezavanje udaljenih podataka
        RecipeApplication application =
                (RecipeApplication) requireActivity().getApplication();

        application.syncSignedInUser();
    }

    @Override
    public void onDestroyView() {
        stopFavoriteRecipes();
        RecyclerView list = requireView().findViewById(R.id.rv_recipe_list);
        list.setAdapter(null);
        adapter = null;
        detailedAdapter = null;
        displayedRecipeState = null;
        super.onDestroyView();
    }

    // Cuvanje izabranog prikaza
    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {

        super.onSaveInstanceState(outState);

        outState.putBoolean(ARG_FAVORITES, favorites);
    }


    // ===== Privatne metode =====

    private void onRecipeClicked(Recipe recipe) {
        if (favorites) {
            openRecipeScreen(RecipeDetailFragment.newPublicRecipe(recipe.getId()));
        } else {
            showRecipeActions(recipe);
        }
    }

    private void showRecipeActions(Recipe recipe) {

        String[] actions = {
                getString(R.string.recipe_list_view_details),
                getString(R.string.recipe_editor_edit),
                getString(R.string.recipe_editor_delete)
        };

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(recipe.getTitle())
                .setItems(actions, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            openRecipeScreen(RecipeDetailFragment.newSaved(recipe.getId()));
                            break;
                        case 1:
                            openRecipeScreen(RecipeEditorFragment.newInstance(recipe.getId()));
                            break;
                        case 2:
                            confirmDelete(recipe);
                            break;
                    }
                })
                .show();
    }

    private void openRecipeScreen(Fragment screen) {
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, screen)
                .addToBackStack(null)
                .commit();
    }

    private void confirmDelete(Recipe recipe) {

        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(getString(R.string.recipe_editor_delete_confirm, recipe.getTitle()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_editor_delete,
                        (dialog, which) -> deleteRecipe(recipe.getId()))
                .show();
    }

    private void deleteRecipe(String id) {

        View view = getView();
        RecipeService service = recipeService;
        Handler handler = new Handler(Looper.getMainLooper());

        new Thread(() -> {
            try {
                service.deleteRecipe(id);
                handler.post(() -> {
                    if (isAdded() && getView() == view) {
                        Toast.makeText(requireContext(), R.string.recipe_editor_deleted,
                                Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception error) {
                handler.post(() -> {
                    if (isAdded() && getView() == view) {
                        Toast.makeText(requireContext(), error.getMessage() == null
                                ? getString(R.string.recipe_editor_operation_failed)
                                : error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    // Azuriranje prikaza u zavisnosti od izabrane liste
    private void updateMode(View view) {

        MaterialButton btnMyRecipes =
                view.findViewById(R.id.btn_recipe_list_my_recipes);

        MaterialButton btnFavorites =
                view.findViewById(R.id.btn_recipe_list_favorites);

        FloatingActionButton btnCreate =
                view.findViewById(R.id.btn_recipe_list_create);

        TextView tvEmpty =
                view.findViewById(R.id.tv_recipe_list_empty);

        RecyclerView rvRecipes =
                view.findViewById(R.id.rv_recipe_list);

        updateTab(btnMyRecipes, !favorites);
        updateTab(btnFavorites, favorites);

        if (favorites) {

            renderFavoriteRecipes(view);
            btnCreate.setVisibility(View.GONE);

        } else {

            setDisplayedRecipes(myRecipes);

            tvEmpty.setText(ownRecipesLoaded
                    ? R.string.recipe_list_empty : R.string.search_loading);

            tvEmpty.setVisibility(
                    myRecipes.isEmpty() ? View.VISIBLE : View.GONE);

            rvRecipes.setVisibility(
                    myRecipes.isEmpty() ? View.GONE : View.VISIBLE);

            btnCreate.setVisibility(View.VISIBLE);
        }
    }

    // Azuriranje izgleda jednog taba
    private void updateTab(MaterialButton button, boolean selected) {
        int background = requireContext().getColor(selected
                ? R.color.app_primary : android.R.color.transparent);
        int text = requireContext().getColor(selected
                ? R.color.app_on_primary : R.color.app_text);

        button.setBackgroundTintList(ColorStateList.valueOf(background));
        button.setTextColor(text);
        button.setStrokeWidth(0);
        button.setSelected(selected);
    }

    // Osvezavanje samo ako su se promenili podaci koji se prikazuju na karticama
    private void setDisplayedRecipes(List<Recipe> recipes) {
        List<List<Object>> state = new ArrayList<>();
        for (Recipe recipe : recipes) {
            state.add(cardState(recipe));
        }
        if (state.equals(displayedRecipeState)) return;

        displayedRecipeState = state;
        adapter.setRecipes(recipes);
        detailedAdapter.submitRecipes(recipes);
    }

    private List<Object> cardState(Recipe recipe) {
        List<Object> state = new ArrayList<>(Arrays.asList(
                recipe.getId(), recipe.getTitle(), recipe.getAuthorUsername(),
                recipe.getPreparationMinutes(), recipe.getServings(),
                recipe.getMainPhoto() == null ? null : recipe.getMainPhoto().getUri(),
                recipe.getDishType() == null ? null : recipe.getDishType().getName(),
                recipe.getMealType() == null ? null : recipe.getMealType().getName(),
                recipe.getDietType() == null ? null : recipe.getDietType().getName()));

        List<List<String>> ingredientAllergens = new ArrayList<>();
        for (RecipeIngredient ingredient : recipe.getIngredients()) {
            List<String> ids = ingredient.getIngredient().getAllergenIds();
            ingredientAllergens.add(ids == null ? null : new ArrayList<>(ids));
        }
        state.add(ingredientAllergens);

        List<List<String>> allergens = new ArrayList<>();
        for (Allergen allergen : recipe.getAllergens()) {
            allergens.add(Arrays.asList(allergen.getId(), allergen.getName()));
        }
        state.add(allergens);
        return state;
    }

    // Ikonica predstavlja prikaz na koji prelazimo
    private void updateViewModeButton(FloatingActionButton button) {
        int icon = detailedView ? R.drawable.ic_view_simple : R.drawable.ic_view_detailed;
        int description = detailedView
                ? R.string.recipe_list_show_simple : R.string.recipe_list_show_detailed;

        button.setImageResource(icon);
        button.setContentDescription(getString(description));
        button.setTooltipText(getString(description));
    }


    // ===== Omiljeni recepti =====

    private void observeFavoriteRecipes(View view) {
        Object binding = new Object();
        favoritesBinding = binding;
        if (reportService == null) {
            onFavoritesError(view, binding);
            return;
        }

        stopFavorites = recipeService.observeFavoriteRecipes((recipes, incomplete) -> {
            if (!isFavoritesView(view, binding)) return;
            favoriteRecipes = recipes;
            favoritesIncomplete = incomplete;
            renderFavoriteRecipes(view);
        }, error -> onFavoritesError(view, binding));

        stopModeration = reportService.observeRemovedRecipeIds(ids -> {
            if (!isFavoritesView(view, binding)) return;
            removedRecipeIds = ids;
            renderFavoriteRecipes(view);
        }, error -> onFavoritesError(view, binding));
    }

    private void renderFavoriteRecipes(View view) {
        List<Recipe> visible = new ArrayList<>();
        int message = R.string.recipe_favorites_loading;

        if (favoritesFailed) {
            message = R.string.recipe_favorites_load_failed;
        } else if (favoriteRecipes != null && removedRecipeIds != null) {
            for (Recipe recipe : favoriteRecipes) {
                if (!removedRecipeIds.contains(recipe.getId())) visible.add(recipe);
            }
            message = favoritesIncomplete ? R.string.recipe_favorites_not_available
                    : R.string.recipe_list_empty_favorites;
        }

        setDisplayedRecipes(visible);
        TextView tvEmpty = view.findViewById(R.id.tv_recipe_list_empty);
        RecyclerView rvRecipes = view.findViewById(R.id.rv_recipe_list);
        tvEmpty.setText(message);
        tvEmpty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        rvRecipes.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void onFavoritesError(View view, Object binding) {
        if (!isFavoritesView(view, binding)) return;
        favoritesFailed = true;
        renderFavoriteRecipes(view);
    }

    private boolean isFavoritesView(View view, Object binding) {
        return isAdded() && getView() == view && adapter != null
                && favorites && favoritesBinding == binding;
    }

    private void stopFavoriteRecipes() {
        favoritesBinding = null;
        if (stopFavorites != null) stopFavorites.run();
        if (stopModeration != null) stopModeration.run();
        stopFavorites = null;
        stopModeration = null;
        favoriteRecipes = null;
        removedRecipeIds = null;
        favoritesFailed = false;
        favoritesIncomplete = false;
    }
}
