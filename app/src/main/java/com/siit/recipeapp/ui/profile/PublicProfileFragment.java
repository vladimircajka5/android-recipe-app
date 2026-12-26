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
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.PublicProfile;
import com.siit.recipeapp.data.model.location.Location;

import java.util.ArrayList;
import java.util.List;

// S1 Prikazuje javne podatke i broj objavljenih recepata korisnika.
public class PublicProfileFragment extends Fragment {

    // Argumenti

    private static final String ARG_USER_ID = "userId";
    private static final String ARG_USERNAME = "username";


    // Veze

    private PublicProfileViewModel model;


    // Constructor

    public PublicProfileFragment() {
    }

    public static PublicProfileFragment newInstance(String userId, String username) {

        PublicProfileFragment fragment = new PublicProfileFragment();

        Bundle args = new Bundle();
        args.putString(ARG_USER_ID, userId);
        args.putString(ARG_USERNAME, username);

        fragment.setArguments(args);

        return fragment;
    }


    // ===== Zivotni ciklus =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {

        return inflater.inflate(R.layout.fragment_public_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        model = new ViewModelProvider(this).get(PublicProfileViewModel.class);

        TextView tvCount = view.findViewById(R.id.tv_profile_recipe_count);
        View cardRecipes = view.findViewById(R.id.card_profile_recipes);
        tvCount.setText("—");
        cardRecipes.setEnabled(false);

        // Prikaz korisnickih podataka
        model.getProfile().observe(getViewLifecycleOwner(), profile -> {
            if (profile == null) return;

            bindProfile(view, profile);
            cardRecipes.setEnabled(true);
            cardRecipes.setOnClickListener(v -> getParentFragmentManager().popBackStack());
        });

        model.getUnavailable().observe(getViewLifecycleOwner(), unavailable -> {
            if (!Boolean.TRUE.equals(unavailable)) return;

            TextView tvUsername = view.findViewById(R.id.tv_profile_username);
            tvUsername.setText(R.string.other_profile_unavailable);
        });

        // Broj objavljenih recepata
        model.getRecipeCount().observe(getViewLifecycleOwner(), count ->
                tvCount.setText(count == null ? "—" : String.valueOf(count)));

        Bundle args = requireArguments();
        model.loadProfile(args.getString(ARG_USER_ID), args.getString(ARG_USERNAME));
    }

    @Override
    public void onDestroyView() {
        model.stopObserving();
        super.onDestroyView();
    }


    // ===== Profil =====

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
}
