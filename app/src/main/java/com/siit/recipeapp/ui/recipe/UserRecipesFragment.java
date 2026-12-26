package com.siit.recipeapp.ui.recipe;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.ui.profile.CountryFlag;
import com.siit.recipeapp.ui.profile.ProfileFragment;
import com.siit.recipeapp.ui.profile.PublicProfileFragment;

import java.util.ArrayList;
import java.util.List;

// S1 Prikazuje profil autora i njegove objavljene recepte.
public class UserRecipesFragment extends Fragment {

    // Argumenti

    public static final String ARG_USER_ID = "userId";
    public static final String ARG_USERNAME = "username";


    // Veze

    private UserRecipesViewModel model;
    private RecipeListPresentation presentation;


    // Constructor

    public UserRecipesFragment() {
    }

    public static UserRecipesFragment newInstance(String userId, String username) {
        UserRecipesFragment fragment = new UserRecipesFragment();
        Bundle args = new Bundle();
        args.putString(ARG_USER_ID, userId);
        args.putString(ARG_USERNAME, username);
        fragment.setArguments(args);
        return fragment;
    }


    // ===== Zivotni ciklus =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_user_recipes, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        model = new ViewModelProvider(this).get(UserRecipesViewModel.class);
        RecyclerView rvRecipes = view.findViewById(R.id.rv_user_recipes);
        ImageButton btnViewMode = view.findViewById(R.id.btn_recipe_list_view_mode);

        presentation = new RecipeListPresentation(rvRecipes, btnViewMode, Glide.with(this),
                model.getReportService(), model.getRecipeService(), recipe -> openRecipe(recipe));
        showListMessage(view, R.string.user_recipes_loading);

        model.profile().observe(getViewLifecycleOwner(), profile -> {
            if (profile != null) bindProfile(profile, view);
        });
        model.profileUnavailable().observe(getViewLifecycleOwner(), unavailable -> {
            if (Boolean.TRUE.equals(unavailable)) showUnavailable(view);
        });
        model.recipes().observe(getViewLifecycleOwner(), state -> {
            if (state != null) renderRecipes(view, state);
        });

        Bundle args = getArguments();
        if (args == null) {
            showUnavailable(view);
            return;
        }
        model.load(args.getString(ARG_USER_ID), args.getString(ARG_USERNAME));
    }

    @Override
    public void onDestroyView() {
        model.stop();
        if (presentation != null) {
            presentation.dispose();
        }

        presentation = null;
        super.onDestroyView();
    }


    // ===== Profil =====

    private void bindProfile(PublicProfile profile, View view) {
        TextView tvUsername = view.findViewById(R.id.tv_user_recipes_username);
        TextView tvRegion = view.findViewById(R.id.tv_user_recipes_region);
        ImageView ivAvatar = view.findViewById(R.id.iv_user_recipes_avatar);
        View cardAuthor = view.findViewById(R.id.card_user_recipes_author);

        tvUsername.setText(profile.username);

        List<String> parts = new ArrayList<>();
        Location location = profile.location;
        if (location != null) {
            if (location.getCountry() != null && !location.getCountry().isBlank()) {
                parts.add(CountryFlag.format(location.getCountry()));
            }
            if (location.getRegion() != null && !location.getRegion().isBlank()) {
                parts.add(location.getRegion().trim());
            }
            if (location.getCity() != null && !location.getCity().isBlank()) {
                parts.add(location.getCity().trim());
            }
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

        cardAuthor.setEnabled(true);
        cardAuthor.setOnClickListener(v -> openProfile(profile));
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

    private void renderRecipes(View view, RecipeListViewModel.ListState state) {
        RecyclerView rvRecipes = view.findViewById(R.id.rv_user_recipes);
        TextView tvEmpty = view.findViewById(R.id.tv_user_recipes_empty);
        presentation.setRecipes(state.recipes);
        tvEmpty.setText(state.message);
        tvEmpty.setVisibility(state.recipes.isEmpty() ? View.VISIBLE : View.GONE);
        rvRecipes.setVisibility(state.recipes.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showListMessage(View view, int message) {
        presentation.setRecipes(new ArrayList<>());
        view.findViewById(R.id.rv_user_recipes).setVisibility(View.GONE);
        TextView tvEmpty = view.findViewById(R.id.tv_user_recipes_empty);
        tvEmpty.setText(message);
        tvEmpty.setVisibility(View.VISIBLE);
    }

    // Otvaranje profila autora
    private void openProfile(PublicProfile profile) {

        String ownerId = model.getOwnerId();
        Fragment fragment;

        if (ownerId != null && ownerId.equals(profile.userId)) {
            fragment = new ProfileFragment();
        } else {
            fragment = PublicProfileFragment.newInstance(profile.userId, profile.username);
        }

        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }

    private void openRecipe(Recipe recipe) {
        getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, RecipeDetailFragment.newPublicRecipe(recipe.getId()))
                .addToBackStack(null)
                .commit();
    }

    private boolean isCurrentView(View view) {
        return isAdded() && getView() == view && presentation != null;
    }
}
