package com.siit.recipeapp.ui.profile;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.ui.auth.AdminRoleFragment;
import com.siit.recipeapp.ui.auth.ChangePasswordFragment;
import com.siit.recipeapp.ui.auth.LoginFragment;

import java.util.ArrayList;
import java.util.List;

// S1 Prikazuje sopstveni profil i podesavanja naloga.
public class ProfileFragment extends Fragment {

    // Veze

    private ProfileViewModel model;


    // Constructor

    public ProfileFragment() {

    }

    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        model = new ViewModelProvider(this).get(ProfileViewModel.class);

        setupNavigation(view);
        observeProfile(view);
        setupTheme(view);
        model.loadProfile();
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }


    // ===== Navigacija =====

    private void setupNavigation(View view) {

        // Povezivanje kontrola
        View btnGrantAdmin = view.findViewById(R.id.btn_profile_grant_admin);
        View btnLogout = view.findViewById(R.id.btn_profile_logout);
        View btnEdit = view.findViewById(R.id.btn_profile_edit);
        View btnChangePassword = view.findViewById(R.id.btn_profile_change_password);
        View cardRecipes = view.findViewById(R.id.card_profile_recipes);

        // Odjava
        btnLogout.setOnClickListener(v -> {
            model.logout();
            FragmentManager fm = getParentFragmentManager();

            fm.popBackStack(
                    null,
                    FragmentManager.POP_BACK_STACK_INCLUSIVE
            );

            fm.beginTransaction()
                    .setReorderingAllowed(true)
                    .replace(R.id.fragment_container, new LoginFragment())
                    .commit();
        });

        // Izmena profila
        btnEdit.setOnClickListener(v -> {
            getParentFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container, new EditProfileFragment())
                    .addToBackStack(null)
                    .commit();
        });

        // Promena lozinke
        btnChangePassword.setOnClickListener(v -> {
            getParentFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container, new ChangePasswordFragment())
                    .addToBackStack(null)
                    .commit();
        });

        // Administratorske funkcionalnosti
        btnGrantAdmin.setOnClickListener(v -> {
            getParentFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container, new AdminRoleFragment())
                    .addToBackStack(null)
                    .commit();
        });

        // Sopstveni recepti
        cardRecipes.setOnClickListener(v -> {

            BottomNavigationView bottomNavigation =
                    requireActivity().findViewById(R.id.bottom_navigation);

            bottomNavigation.setSelectedItemId(R.id.nav_recipes);
        });
    }


    // ===== Tema =====

    private void setupTheme(View view) {

        // Promena teme
        MaterialSwitch switchTheme = view.findViewById(R.id.switch_profile_theme);

        int themeMode = requireActivity()
                .getSharedPreferences("app_settings", Context.MODE_PRIVATE)
                .getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_YES);

        // Prikazi trenutno izabranu temu
        switchTheme.setChecked(themeMode == AppCompatDelegate.MODE_NIGHT_NO);

        switchTheme.setOnCheckedChangeListener((buttonView, isChecked) -> {

            int mode;

            if (isChecked) {
                mode = AppCompatDelegate.MODE_NIGHT_NO;
            } else {
                mode = AppCompatDelegate.MODE_NIGHT_YES;
            }

            // Sacuvaj izbor teme
            requireActivity()
                    .getSharedPreferences("app_settings", Context.MODE_PRIVATE)
                    .edit()
                    .putInt("theme_mode", mode)
                    .apply();

            // Primeni novu temu
            AppCompatDelegate.setDefaultNightMode(mode);
        });
    }


    // ===== Profil =====

    private void observeProfile(View view) {

        View btnGrantAdmin = view.findViewById(R.id.btn_profile_grant_admin);
        ImageView ivAvatar = view.findViewById(R.id.iv_profile_avatar);

        // Provera administratorske uloge
        model.getAdmin().observe(getViewLifecycleOwner(), admin ->
                btnGrantAdmin.setVisibility(Boolean.TRUE.equals(admin) ? View.VISIBLE : View.GONE));

        // Ucitavanje korisnickih podataka i fotografije
        loadProfileData(view);
        model.getImageUrl().observe(getViewLifecycleOwner(), url -> loadProfileImage(ivAvatar, url));

        // Broj objavljenih recepata
        TextView tvCount = view.findViewById(R.id.tv_profile_recipe_count);
        model.getRecipeCount().observe(getViewLifecycleOwner(), count -> {
            if (count != null) tvCount.setText(String.valueOf(count));
        });
    }

    private void loadProfileImage(ImageView ivAvatar, String imageUrl) {

        if (imageUrl == null || imageUrl.isEmpty()) {
            ivAvatar.setImageResource(R.drawable.ic_avatar_placeholder);
            return;
        }

        Glide.with(this)
                .load(imageUrl)
                .placeholder(R.drawable.ic_avatar_placeholder)
                .error(R.drawable.ic_avatar_placeholder)
                .centerCrop()
                .into(ivAvatar);
    }


    // Ucitavanje profila iz lokalne baze
    private void loadProfileData(View view) {

        TextView tvUsername = view.findViewById(R.id.tv_profile_username);
        TextView tvRegion = view.findViewById(R.id.tv_profile_region);
        TextView tvBio = view.findViewById(R.id.tv_profile_bio);

        model.getProfile().observe(getViewLifecycleOwner(), profile -> {
            if (profile == null) {
                return;
            }

            tvUsername.setText(profile.getUsername());
            Location location = profile.getLocation();

            // Prikaz samo popunjenih polja lokacije
            List<String> locationParts = new ArrayList<>();

            if (location.getCountry() != null && !location.getCountry().trim().isEmpty()) {
                locationParts.add(CountryFlag.format(location.getCountry()));
            }

            if (location.getRegion() != null && !location.getRegion().trim().isEmpty()) {
                locationParts.add(location.getRegion().trim());
            }

            if (location.getCity() != null && !location.getCity().trim().isEmpty()) {
                locationParts.add(location.getCity().trim());
            }

            if (locationParts.isEmpty()) {
                tvRegion.setText(R.string.profile_region_empty);
            } else {
                tvRegion.setText(TextUtils.join(", ", locationParts));
            }

            String biography = profile.getBiography();

            if (biography == null || biography.isEmpty()) {
                tvBio.setText(R.string.profile_bio_empty);
            } else {
                tvBio.setText(biography);
            }
        });

    }
}
