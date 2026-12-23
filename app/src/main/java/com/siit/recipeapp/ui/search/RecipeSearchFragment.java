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
import com.siit.recipeapp.ui.recipe.RecipeDetailFragment;
import com.siit.recipeapp.ui.report.ReportUi;

public final class RecipeSearchFragment extends Fragment {
    public RecipeSearchFragment() {
        super(R.layout.fragment_recipe_search);
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        MaterialToolbar toolbar = root.findViewById(R.id.recipe_search_toolbar);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());

        RecipeSearchViewModel viewModel = new ViewModelProvider(this).get(RecipeSearchViewModel.class);
        RecipeSearchAdapter adapter = new RecipeSearchAdapter(recipe -> open(
                RecipeDetailFragment.newPublicRecipe(recipe.getId())), Glide.with(this),
                ReportUi.serviceIfConfigured(requireContext()), UserDataSession.currentOwnerId(requireContext()));
        RecyclerView results = root.findViewById(R.id.recipe_search_results);
        results.setLayoutManager(new LinearLayoutManager(requireContext()));
        results.setAdapter(adapter);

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

        MaterialButton filters = root.findViewById(R.id.recipe_search_filters);
        updateFiltersLabel(filters, viewModel);
        filters.setOnClickListener(view -> open(RecipeSearchFiltersFragment.newInstance(viewModel.filterValues())));
        getParentFragmentManager().setFragmentResultListener(RecipeSearchFiltersFragment.RESULT,
                getViewLifecycleOwner(), (key, values) -> {
                    viewModel.applyFilters(values);
                    updateFiltersLabel(filters, viewModel);
                });
        root.findViewById(R.id.recipe_search_retry).setOnClickListener(view -> viewModel.reload());
        viewModel.state().observe(getViewLifecycleOwner(), search -> render(root, adapter, search));
    }

    private static void updateFiltersLabel(MaterialButton button, RecipeSearchViewModel viewModel) {
        button.setText(viewModel.hasFilters() ? R.string.search_filters_active : R.string.search_filters);
    }

    private void render(View root, RecipeSearchAdapter adapter, RecipeSearchViewModel.State search) {
        adapter.submitList(search.recipes);
        TextView status = root.findViewById(R.id.recipe_search_status);
        @StringRes int message = statusMessage(search);
        status.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) {
            status.setText(message);
        }
        root.findViewById(R.id.recipe_search_retry).setVisibility(
                search.status == RecipeSearchViewModel.Status.ERROR ? View.VISIBLE : View.GONE);
    }

    @StringRes
    private int statusMessage(RecipeSearchViewModel.State search) {
        switch (search.status) {
            case LOADING:
                return R.string.search_loading;
            case ERROR:
                return R.string.search_load_failed;
            case NOT_CONFIGURED:
                return R.string.search_unconfigured;
            case NO_CACHE:
                return R.string.search_no_cached_recipes;
            case CACHED:
                return search.recipes.isEmpty()
                        ? R.string.search_cached_no_matches : R.string.search_cached_status;
            case READY:
                return search.recipes.isEmpty() ? R.string.search_empty : 0;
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

    @Override
    public void onDestroyView() {
        RecyclerView results = requireView().findViewById(R.id.recipe_search_results);
        results.setAdapter(null);
        super.onDestroyView();
    }
}
