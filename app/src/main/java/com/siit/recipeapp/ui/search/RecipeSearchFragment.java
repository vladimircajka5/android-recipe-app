package com.siit.recipeapp.ui.search;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.ui.recipe.RecipeDetailFragment;
import com.siit.recipeapp.ui.report.ReportUi;

// S2 Povezuje pretragu, filtere i prikaz rezultata
public final class RecipeSearchFragment extends Fragment {
    private static final String START_IN_PANTRY = "start_in_pantry";
    private static final String OPENED_PICKER = "opened_picker";
    private RecipeSearchViewModel viewModel;
    private boolean openedPicker;

    public RecipeSearchFragment() {
        super(R.layout.fragment_recipe_search);
    }

    public static RecipeSearchFragment newPantrySearch() {
        RecipeSearchFragment fragment = new RecipeSearchFragment();
        Bundle args = new Bundle();
        args.putBoolean(START_IN_PANTRY, true);
        fragment.setArguments(args);
        return fragment;
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        openedPicker = state != null && state.getBoolean(OPENED_PICKER);
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        MaterialToolbar toolbar = root.findViewById(R.id.recipe_search_toolbar);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());

        viewModel = new ViewModelProvider(this).get(RecipeSearchViewModel.class);
        RecipeSearchAdapter adapter = setupResults(root);
        setupQuery(root);

        MaterialButton filters = root.findViewById(R.id.recipe_search_filters);
        MaterialButton ingredients = root.findViewById(R.id.recipe_search_ingredients);
        setupFilters(filters, ingredients);
        root.findViewById(R.id.recipe_search_retry).setOnClickListener(view -> viewModel.reload());
        viewModel.state().observe(getViewLifecycleOwner(), search -> {
            updateFilterLabels(filters, ingredients);
            render(root, adapter, search);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        viewModel.refreshPantry();
        if (!openedPicker && getArguments() != null && getArguments().getBoolean(START_IN_PANTRY)) {
            openedPicker = true;
            openIngredients(true);
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(OPENED_PICKER, openedPicker);
    }

    @Override
    public void onDestroyView() {
        RecyclerView results = requireView().findViewById(R.id.recipe_search_results);
        results.setAdapter(null);
        super.onDestroyView();
    }

    // ===== Rezultati i unos upita =====

    private RecipeSearchAdapter setupResults(View root) {
        RecipeSearchAdapter adapter = new RecipeSearchAdapter(
                recipe -> open(RecipeDetailFragment.newPublicRecipe(recipe.getId())),
                Glide.with(this),
                ReportUi.serviceIfConfigured(requireContext()),
                UserDataSession.currentOwnerId(requireContext()),
                true,
                AppRepositories.createRecipeService(requireContext())
        );
        RecyclerView results = root.findViewById(R.id.recipe_search_results);
        results.setLayoutManager(new LinearLayoutManager(requireContext()));
        results.setAdapter(adapter);
        return adapter;
    }

    private void setupQuery(View root) {
        TextInputEditText query = root.findViewById(R.id.recipe_search_query);
        query.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                viewModel.setQuery(text.toString());
            }

            @Override
            public void afterTextChanged(Editable text) {
            }
        });
    }

    // ===== Povezivanje filtera =====

    private void setupFilters(MaterialButton filters, MaterialButton ingredients) {
        updateFilterLabels(filters, ingredients);
        ingredients.setOnClickListener(view -> openIngredients(false));
        getParentFragmentManager().setFragmentResultListener(RecipeSearchIngredientFilter.RESULT,
                getViewLifecycleOwner(), (key, values) -> {
                    viewModel.applyIngredientFilter(values);
                    updateFilterLabels(filters, ingredients);
                });
        filters.setOnClickListener(view -> open(RecipeSearchFiltersFragment.newInstance(viewModel.filterDraftValues())));
        getParentFragmentManager().setFragmentResultListener(RecipeSearchFiltersFragment.DRAFT_RESULT,
                getViewLifecycleOwner(), (key, values) -> viewModel.saveFilterDraft(values));
        getParentFragmentManager().setFragmentResultListener(RecipeSearchFiltersFragment.RESULT,
                getViewLifecycleOwner(), (key, values) -> {
                    viewModel.applyFilters(values);
                    updateFilterLabels(filters, ingredients);
                });
    }

    private void openIngredients(boolean pantry) {
        open(RecipeSearchIngredientsFragment.newInstance(viewModel.ingredientFilterValues(), pantry));
    }

    private void updateFilterLabels(MaterialButton filters, MaterialButton ingredients) {
        filters.setText(viewModel.hasFilters() ? R.string.search_filters_active : R.string.search_filters);
        ingredients.setText(viewModel.hasIngredientFilter() ? R.string.search_ingredients_active : R.string.search_ingredients);
    }

    // ===== Prikaz rezultata i statusa =====

    private void render(View root, RecipeSearchAdapter adapter, RecipeSearchViewModel.State search) {
        adapter.submitList(search.results);
        boolean loading = search.status == RecipeSearchViewModel.Status.LOADING;
        root.findViewById(R.id.recipe_search_progress).setVisibility(loading ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.recipe_search_results).setVisibility(loading ? View.INVISIBLE : View.VISIBLE);

        TextView status = root.findViewById(R.id.recipe_search_status);
        @StringRes Integer message = statusMessage(search);
        status.setVisibility(message == null ? View.GONE : View.VISIBLE);
        if (message != null) {
            status.setText(message);
        }
        root.findViewById(R.id.recipe_search_retry).setVisibility(
                search.status == RecipeSearchViewModel.Status.ERROR ? View.VISIBLE : View.GONE);
    }

    @Nullable
    @StringRes
    private Integer statusMessage(RecipeSearchViewModel.State search) {
        switch (search.status) {
            case LOADING:
                return null;
            case ERROR:
                return R.string.search_load_failed;
            case NOT_CONFIGURED:
                return R.string.search_unconfigured;
            case NO_CACHE:
                return R.string.search_no_cached_recipes;
            case CACHED:
                return search.results.isEmpty()
                        ? R.string.search_cached_no_matches : R.string.search_cached_status;
            case READY:
                return search.results.isEmpty() ? R.string.search_empty : null;
        }
        throw new IllegalStateException("Unknown recipe search status");
    }

    private void open(Fragment fragment) {
        getParentFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }
}
