package com.siit.recipeapp.ui.recipe;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.Recipe;

import java.util.ArrayList;


// S1 Prikazuje sopstvene i omiljene recepte.
public class RecipeListFragment extends Fragment {

    // Argumenti

    public static final String ARG_FAVORITES = "favorites";


    // Svojstva

    private boolean favorites = false;
    private boolean modeInitialized;
    // Veze

    private RecipeListViewModel model;
    private RecipeListPresentation presentation;


    // Constructor

    public RecipeListFragment() {
    }


    // ===== Zivotni ciklus =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {

        return inflater.inflate(
                R.layout.fragment_recipe_list, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);


        // Povezivanje

        MaterialButton btnMyRecipes =
                view.findViewById(R.id.btn_recipe_list_my_recipes);

        MaterialButton btnFavorites =
                view.findViewById(R.id.btn_recipe_list_favorites);

        FloatingActionButton btnCreate =
                view.findViewById(R.id.btn_recipe_list_create);

        ImageButton btnViewMode =
                view.findViewById(R.id.btn_recipe_list_view_mode);

        RecyclerView rvRecipes =
                view.findViewById(R.id.rv_recipe_list);

        model = new ViewModelProvider(this).get(RecipeListViewModel.class);
        presentation = new RecipeListPresentation(rvRecipes, btnViewMode, Glide.with(this),
                model.getReportService(), model.getRecipeService(), recipe -> onRecipeClicked(recipe));

        if (savedInstanceState != null) {

            favorites = savedInstanceState.getBoolean(ARG_FAVORITES);

        } else if (!modeInitialized && getArguments() != null) {

            favorites = getArguments().getBoolean(
                    ARG_FAVORITES, false);
        }
        modeInitialized = true;

        presentation.startAtTop(!favorites);


        // Navigacija

        btnMyRecipes.setOnClickListener(v -> {

            if (!favorites) return;
            favorites = false;
            presentation.startAtTop(true);
            model.stopFavoriteRecipes();
            updateMode(view);
        });

        btnFavorites.setOnClickListener(v -> {

            if (favorites) return;
            favorites = true;
            presentation.startAtTop(false);
            updateMode(view);
            model.observeFavoriteRecipes();
        });

        btnCreate.setOnClickListener(v -> {

            getParentFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container,
                            new RecipeEditorFragment())
                    .addToBackStack(null)
                    .commit();
        });


        // Funkcionalnosti

        // Pracenje stanja obe liste
        model.ownState().observe(getViewLifecycleOwner(), state -> {
            if (!favorites) updateMode(view);
        });
        model.favoriteState().observe(getViewLifecycleOwner(), state -> {
            if (favorites && presentation != null) updateMode(view);
        });

        updateMode(view);
        if (favorites) model.observeFavoriteRecipes();

        // Osvezavanje udaljenih podataka
        model.refresh();
    }

    @Override
    public void onDestroyView() {
        model.stopFavoriteRecipes();
        if (presentation != null) presentation.dispose();
        presentation = null;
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
            openRecipeScreen(RecipeDetailFragment.newSaved(recipe.getId()));
        }
    }

    private void openRecipeScreen(Fragment screen) {
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, screen)
                .addToBackStack(null)
                .commit();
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

        RecipeListViewModel.ListState state = favorites ? model.favoriteState().getValue()
                : model.ownState().getValue();
        if (state == null) {
            state = new RecipeListViewModel.ListState(new ArrayList<>(), R.string.search_loading);
        }

        presentation.setRecipes(state.recipes);
        tvEmpty.setText(state.message);
        tvEmpty.setVisibility(state.recipes.isEmpty() ? View.VISIBLE : View.GONE);
        rvRecipes.setVisibility(state.recipes.isEmpty() ? View.GONE : View.VISIBLE);
        btnCreate.setVisibility(favorites ? View.GONE : View.VISIBLE);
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
}
