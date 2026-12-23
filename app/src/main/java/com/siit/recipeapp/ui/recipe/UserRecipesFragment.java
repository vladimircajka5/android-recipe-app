package com.siit.recipeapp.ui.recipe;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.ProfileService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.profile.CountryFlag;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class UserRecipesFragment extends Fragment {

    // Argumenti

    public static final String ARG_USER_ID = "userId";
    public static final String ARG_USERNAME = "username";


    // Svojstva

    private List<Recipe> recipes;
    private Set<String> removedRecipeIds;
    private boolean fromCache;
    private boolean listFailed;


    // Veze

    private ProfileService profileService;
    private RecipeCardAdapter adapter;
    private ReportService reportService;
    private Runnable stopRecipes;
    private Runnable stopModeration;


    // Constructor

    public UserRecipesFragment() {
        // Required empty public constructor
    }

    public static UserRecipesFragment newInstance(String userId, String username) {
        UserRecipesFragment fragment = new UserRecipesFragment();
        Bundle args = new Bundle();
        args.putString(ARG_USER_ID, userId);
        args.putString(ARG_USERNAME, username);
        fragment.setArguments(args);
        return fragment;
    }


    // ===== Lifecycle =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_user_recipes, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        profileService = AppRepositories.createProfileService(requireContext());
        reportService = ReportUi.serviceIfConfigured(requireContext());
        recipes = null;
        removedRecipeIds = null;
        listFailed = false;
        fromCache = false;

        RecyclerView rvRecipes = view.findViewById(R.id.rv_user_recipes);
        adapter = new RecipeCardAdapter(this::openRecipe, reportService,
                AppRepositories.createRecipeService(requireContext()));
        rvRecipes.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvRecipes.setAdapter(adapter);
        showListMessage(view, R.string.user_recipes_loading);

        Bundle args = getArguments();
        if (args == null) {
            showUnavailable(view);
            return;
        }

        profileService.loadPublicProfile(args.getString(ARG_USER_ID), args.getString(ARG_USERNAME),
                profile -> {
                    if (!isCurrentView(view)) return;
                    bindProfile(profile, view);
                    observeRecipes(profile.userId, view);
                }, error -> showUnavailable(view));
    }

    @Override
    public void onDestroyView() {
        if (stopRecipes != null) stopRecipes.run();
        if (stopModeration != null) stopModeration.run();
        stopRecipes = null;
        stopModeration = null;
        RecyclerView rvRecipes = requireView().findViewById(R.id.rv_user_recipes);
        rvRecipes.setAdapter(null);
        adapter = null;
        super.onDestroyView();
    }


    // ===== Profil =====

    private void bindProfile(PublicProfile profile, View view) {
        TextView tvUsername = view.findViewById(R.id.tv_user_recipes_username);
        TextView tvRegion = view.findViewById(R.id.tv_user_recipes_region);
        TextView tvBiography = view.findViewById(R.id.tv_user_recipes_biography);
        ImageView ivAvatar = view.findViewById(R.id.iv_user_recipes_avatar);

        tvUsername.setText(profile.username);
        tvBiography.setText(profile.biography);
        tvBiography.setVisibility(profile.biography == null || profile.biography.isBlank()
                ? View.GONE : View.VISIBLE);

        List<String> parts = new ArrayList<>();
        Location location = profile.location;
        if (location.getCountry() != null && !location.getCountry().isBlank()) {
            parts.add(CountryFlag.format(location.getCountry()));
        }
        if (location.getRegion() != null && !location.getRegion().isBlank()) {
            parts.add(location.getRegion().trim());
        }
        if (location.getCity() != null && !location.getCity().isBlank()) {
            parts.add(location.getCity().trim());
        }
        tvRegion.setText(parts.isEmpty() ? getString(R.string.profile_region_empty)
                : TextUtils.join(", ", parts));

        Glide.with(this)
                .load(profile.imageUrl == null || profile.imageUrl.isBlank() ? null : profile.imageUrl)
                .placeholder(R.drawable.ic_avatar_placeholder)
                .fallback(R.drawable.ic_avatar_placeholder)
                .error(R.drawable.ic_avatar_placeholder)
                .centerCrop()
                .into(ivAvatar);
    }

    private void showUnavailable(View view) {
        if (!isCurrentView(view)) return;
        TextView tvUsername = view.findViewById(R.id.tv_user_recipes_username);
        TextView tvRegion = view.findViewById(R.id.tv_user_recipes_region);
        tvUsername.setText(R.string.other_profile_unavailable);
        tvRegion.setText("");
        showListMessage(view, R.string.user_recipes_load_failed);
    }


    // ===== Recepti =====

    private void observeRecipes(String authorId, View view) {
        if (reportService == null) {
            showListMessage(view, R.string.user_recipes_load_failed);
            return;
        }

        stopRecipes = profileService.observePublishedRecipes(authorId, (values, cached) -> {
            if (!isCurrentView(view)) return;
            recipes = values;
            fromCache = cached;
            renderRecipes(view);
        }, error -> onListError(view));

        stopModeration = reportService.observeRemovedRecipeIds(ids -> {
            if (!isCurrentView(view)) return;
            removedRecipeIds = ids;
            renderRecipes(view);
        }, error -> onListError(view));
    }

    private void renderRecipes(View view) {
        if (listFailed || recipes == null || removedRecipeIds == null) return;
        List<Recipe> visible = new ArrayList<>();
        for (Recipe recipe : recipes) {
            if (!removedRecipeIds.contains(recipe.getId())) {
                visible.add(recipe);
            }
        }

        if (fromCache && visible.isEmpty()) {
            showListMessage(view, R.string.user_recipes_not_cached);
            return;
        }

        RecyclerView rvRecipes = view.findViewById(R.id.rv_user_recipes);
        TextView tvEmpty = view.findViewById(R.id.tv_user_recipes_empty);
        TextView tvCount = view.findViewById(R.id.tv_user_recipes_count);
        adapter.setRecipes(visible);
        tvCount.setText(getString(R.string.user_recipes_count, visible.size()));
        tvCount.setVisibility(View.VISIBLE);
        tvEmpty.setText(R.string.user_recipes_empty);
        tvEmpty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        rvRecipes.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void onListError(View view) {
        if (!isCurrentView(view)) return;
        listFailed = true;
        showListMessage(view, R.string.user_recipes_load_failed);
    }

    private void showListMessage(View view, int message) {
        adapter.setRecipes(new ArrayList<>());
        view.findViewById(R.id.rv_user_recipes).setVisibility(View.GONE);
        view.findViewById(R.id.tv_user_recipes_count).setVisibility(View.GONE);
        TextView tvEmpty = view.findViewById(R.id.tv_user_recipes_empty);
        tvEmpty.setText(message);
        tvEmpty.setVisibility(View.VISIBLE);
    }

    private void openRecipe(Recipe recipe) {
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, RecipeDetailFragment.newPublicRecipe(recipe.getId()))
                .addToBackStack(null)
                .commit();
    }

    private boolean isCurrentView(View view) {
        return isAdded() && getView() == view && adapter != null;
    }
}
