package com.siit.recipeapp.ui.profile;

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

import com.bumptech.glide.Glide;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.ProfileService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// Prikaz javnih podataka korisnika
public class PublicProfileFragment extends Fragment {

    // Argumenti

    private static final String ARG_USER_ID = "userId";
    private static final String ARG_USERNAME = "username";


    // Svojstva

    private List<Recipe> recipes;
    private Set<String> removedRecipeIds;
    private boolean fromCache;
    private boolean countFailed;


    // Veze

    private ProfileService profileService;
    private ReportService reportService;

    private Runnable stopRecipes;
    private Runnable stopModeration;


    // Constructor

    public PublicProfileFragment() {
        // Required empty public constructor
    }

    public static PublicProfileFragment newInstance(String userId, String username) {

        PublicProfileFragment fragment = new PublicProfileFragment();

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

        return inflater.inflate(R.layout.fragment_public_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        profileService = AppRepositories.createProfileService(requireContext());
        reportService = ReportUi.serviceIfConfigured(requireContext());

        recipes = null;
        removedRecipeIds = null;
        fromCache = false;
        countFailed = false;

        TextView tvCount = view.findViewById(R.id.tv_profile_recipe_count);
        View cardRecipes = view.findViewById(R.id.card_profile_recipes);

        tvCount.setText("—");
        cardRecipes.setEnabled(false);

        // Ucitavanje korisnickih podataka
        loadProfile(view);
    }

    @Override
    public void onDestroyView() {

        if (stopRecipes != null) {
            stopRecipes.run();
        }

        if (stopModeration != null) {
            stopModeration.run();
        }

        stopRecipes = null;
        stopModeration = null;

        super.onDestroyView();
    }


    // ===== Profil =====

    // Ucitavanje javnog profila
    private void loadProfile(View view) {

        Bundle args = requireArguments();

        String userId = args.getString(ARG_USER_ID);
        String username = args.getString(ARG_USERNAME);

        profileService.loadPublicProfile(userId, username, profile -> {

            if (!isCurrentView(view)) {
                return;
            }

            bindProfile(view, profile);
            observeRecipeCount(view, profile.userId);

            View cardRecipes = view.findViewById(R.id.card_profile_recipes);

            cardRecipes.setEnabled(true);
            cardRecipes.setOnClickListener(v ->
                    getParentFragmentManager().popBackStack());

        }, error -> {

            if (!isCurrentView(view)) {
                return;
            }

            TextView tvUsername = view.findViewById(R.id.tv_profile_username);
            tvUsername.setText(R.string.other_profile_unavailable);
        });
    }

    // Prikaz korisnickih podataka
    private void bindProfile(View view, PublicProfile profile) {

        TextView tvUsername = view.findViewById(R.id.tv_profile_username);
        TextView tvRegion = view.findViewById(R.id.tv_profile_region);
        TextView tvBio = view.findViewById(R.id.tv_profile_bio);
        ImageView ivAvatar = view.findViewById(R.id.iv_profile_avatar);

        tvUsername.setText(profile.username);

        // Lokacija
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

        if (parts.isEmpty()) {
            tvRegion.setText(R.string.profile_region_empty);
        } else {
            tvRegion.setText(TextUtils.join(", ", parts));
        }

        // Biografija
        if (profile.biography == null || profile.biography.isBlank()) {
            tvBio.setText(R.string.profile_bio_empty);
        } else {
            tvBio.setText(profile.biography);
        }

        // Profilna slika
        Glide.with(this)
                .load(profile.imageUrl)
                .placeholder(R.drawable.ic_avatar_placeholder)
                .fallback(R.drawable.ic_avatar_placeholder)
                .error(R.drawable.ic_avatar_placeholder)
                .centerCrop()
                .into(ivAvatar);
    }


    // ===== Recepti =====

    // Automatsko azuriranje broja objavljenih recepata
    private void observeRecipeCount(View view, String authorId) {

        if (reportService == null) {
            return;
        }

        stopRecipes = profileService.observePublishedRecipes(authorId, (values, cached) -> {

            if (!isCurrentView(view)) {
                return;
            }

            recipes = values;
            fromCache = cached;

            renderRecipeCount(view);

        }, error -> onCountError(view));

        stopModeration = reportService.observeRemovedRecipeIds(ids -> {

            if (!isCurrentView(view)) {
                return;
            }

            removedRecipeIds = ids;

            renderRecipeCount(view);

        }, error -> onCountError(view));
    }

    // Prikaz broja dostupnih recepata
    private void renderRecipeCount(View view) {

        if (countFailed || recipes == null || removedRecipeIds == null) {
            return;
        }

        int count = 0;

        for (Recipe recipe : recipes) {

            if (!removedRecipeIds.contains(recipe.getId())) {
                count++;
            }
        }

        TextView tvCount = view.findViewById(R.id.tv_profile_recipe_count);

        if (fromCache && count == 0) {
            tvCount.setText("—");
        } else {
            tvCount.setText(String.valueOf(count));
        }
    }

    // Greska pri ucitavanju broja recepata
    private void onCountError(View view) {

        if (!isCurrentView(view)) {
            return;
        }

        countFailed = true;

        TextView tvCount = view.findViewById(R.id.tv_profile_recipe_count);
        tvCount.setText("—");
    }


    // ===== Pomocne metode =====

    private boolean isCurrentView(View view) {
        return isAdded() && getView() == view;
    }
}