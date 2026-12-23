package com.siit.recipeapp.ui.recipe;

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
import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import com.siit.recipeapp.R;
import com.siit.recipeapp.RecipeApplication;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class RecipeListFragment extends Fragment {

    // Argumenti

    public static final String ARG_FAVORITES = "favorites";


    // Svojstva

    private boolean favorites = false;
    private boolean modeInitialized;
    private List<Recipe> myRecipes = new ArrayList<>();
    private List<Recipe> favoriteRecipes;
    private Set<String> removedRecipeIds;
    private boolean favoritesIncomplete;
    private boolean favoritesFailed;
    private Object favoritesBinding;


    // Veze

    private RecipeService recipeService;
    private RecipeCardAdapter adapter;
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

        RecyclerView rvRecipes =
                view.findViewById(R.id.rv_recipe_list);

        recipeService = AppRepositories.createRecipeService(requireContext());

        reportService = ReportUi.serviceIfConfigured(requireContext());
        adapter = new RecipeCardAdapter(this::onRecipeClicked, reportService, recipeService);

        rvRecipes.setLayoutManager(
                new LinearLayoutManager(requireContext()));

        rvRecipes.setAdapter(adapter);

        // Vrati prethodno izabrani prikaz
        if (savedInstanceState != null) {

            favorites = savedInstanceState.getBoolean(ARG_FAVORITES);

        } else if (!modeInitialized && getArguments() != null) {

            favorites = getArguments().getBoolean(
                    ARG_FAVORITES, false);
        }
        modeInitialized = true;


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

        // Preuzimanje boja iz trenutne teme
        int primary = MaterialColors.getColor(view,
                androidx.appcompat.R.attr.colorPrimary);

        int onPrimary = MaterialColors.getColor(view,
                com.google.android.material.R.attr.colorOnPrimary);

        int surface = MaterialColors.getColor(view,
                com.google.android.material.R.attr.colorSurface);

        // Pretvaranje 1dp u piksele
        int stroke = Math.round(
                getResources().getDisplayMetrics().density);

        if (favorites) {

            // My Recipes - sekundarni izgled
            btnMyRecipes.setBackgroundTintList(
                    ColorStateList.valueOf(surface));

            btnMyRecipes.setTextColor(primary);

            btnMyRecipes.setStrokeColor(
                    ColorStateList.valueOf(primary));

            btnMyRecipes.setStrokeWidth(stroke);

            // Favorites - primarni izgled
            btnFavorites.setBackgroundTintList(
                    ColorStateList.valueOf(primary));

            btnFavorites.setTextColor(onPrimary);
            btnFavorites.setStrokeWidth(0);

            renderFavoriteRecipes(view);
            btnCreate.setVisibility(View.GONE);

        } else {

            // My Recipes - primarni izgled
            btnMyRecipes.setBackgroundTintList(
                    ColorStateList.valueOf(primary));

            btnMyRecipes.setTextColor(onPrimary);
            btnMyRecipes.setStrokeWidth(0);

            // Favorites - sekundarni izgled
            btnFavorites.setBackgroundTintList(
                    ColorStateList.valueOf(surface));

            btnFavorites.setTextColor(primary);

            btnFavorites.setStrokeColor(
                    ColorStateList.valueOf(primary));

            btnFavorites.setStrokeWidth(stroke);

            // Prikaz sopstvenih recepata
            adapter.setRecipes(myRecipes);

            tvEmpty.setText(R.string.recipe_list_empty);

            tvEmpty.setVisibility(
                    myRecipes.isEmpty() ? View.VISIBLE : View.GONE);

            rvRecipes.setVisibility(
                    myRecipes.isEmpty() ? View.GONE : View.VISIBLE);

            btnCreate.setVisibility(View.VISIBLE);
        }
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

        adapter.setRecipes(visible);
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
