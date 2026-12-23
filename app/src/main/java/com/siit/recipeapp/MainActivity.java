package com.siit.recipeapp;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.ui.auth.LoginFragment;
import com.siit.recipeapp.ui.auth.RegisterFragment;
import com.siit.recipeapp.ui.auth.ForgotPasswordFragment;
import com.siit.recipeapp.ui.cooking.CookingFragment;
import com.siit.recipeapp.ui.home.HomeFragment;
import com.siit.recipeapp.ui.profile.ProfileFragment;
import com.siit.recipeapp.ui.recipe.RecipeListFragment;
import com.siit.recipeapp.ui.shopping.RecipeIngredientsToListFragment;
import com.siit.recipeapp.ui.shopping.ShoppingListsFragment;
import com.siit.recipeapp.ui.shopping.ShoppingDetailFragment;
import com.siit.recipeapp.ui.shopping.ShoppingListEditorFragment;
import com.siit.recipeapp.ui.shopping.ShoppingItemEditorFragment;
import com.siit.recipeapp.ui.pantry.PantryFragment;
import com.siit.recipeapp.ui.search.RecipeSearchFragment;
import com.siit.recipeapp.ui.search.RecipeSearchIngredientsFragment;
import com.siit.recipeapp.ui.pantry.PantryEditorFragment;
import com.siit.recipeapp.ui.pantry.BarcodeScannerFragment;
import com.siit.recipeapp.ui.pantry.PantryProductReviewFragment;
import android.widget.Toast;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.ui.splash.SplashFragment;

public class MainActivity extends AppCompatActivity {

    private BottomNavigationView bottomNavigation;

    // Veze
    private final AuthRepository authRepository = new FirebaseAuthRepository();

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        int themeMode = getSharedPreferences("app_settings", MODE_PRIVATE)
                .getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_YES);

        AppCompatDelegate.setDefaultNightMode(themeMode);

        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        getWindow().setNavigationBarContrastEnforced(false);

        setContentView(R.layout.activity_main);


        bottomNavigation = findViewById(R.id.bottom_navigation);

        // Prilagodjavanje sistemskim trakama
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());

            int bottomPadding = bottomNavigation.getVisibility() == View.VISIBLE
                    ? 0 : systemBars.bottom;

            v.setPadding(systemBars.left, systemBars.top, systemBars.right, bottomPadding);
            return insets;
        });

        // Ukloni obojenu pozadinu iza aktivne ikonice
        bottomNavigation.setItemActiveIndicatorEnabled(false);

        // Promena tabova
        bottomNavigation.setOnItemSelectedListener(item -> {
            boolean requiresAccount =
                    item.getItemId() == R.id.nav_pantry
                            || item.getItemId() == R.id.nav_shopping;

            // ===== Provera pristupa =====

            // Gost moze da pristupi samo Home kartici
            if (item.getItemId() != R.id.nav_home
                    && !authRepository.hasVerifiedSession()) {

                showLoginRequiredDialog();
                return false;
            }

            Fragment fragment;

            if (item.getItemId() == R.id.nav_home) {
                fragment = new HomeFragment();
            } else if (item.getItemId() == R.id.nav_profile) {
                fragment = new ProfileFragment();
            } else if (item.getItemId() == R.id.nav_pantry) {
                fragment = new PantryFragment();
            } else if (item.getItemId() == R.id.nav_shopping) {
                fragment = new ShoppingListsFragment();
            } else if (item.getItemId() == R.id.nav_recipes) {
                fragment = new RecipeListFragment();
            } else {
                return false;
            }

            getSupportFragmentManager().popBackStackImmediate(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container, fragment)
                    .commit();

            return true;
        });

        // Prikazi ili sakrij navigaciju u zavisnosti od ekrana
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {

                    @Override
                    public void onFragmentResumed(
                            @NonNull FragmentManager fm,
                            @NonNull Fragment fragment) {

                        if (fragment.getId() != R.id.fragment_container) {
                            return;
                        }

                        boolean isAuthScreen =
                                fragment instanceof SplashFragment
                                        || fragment instanceof LoginFragment
                                        || fragment instanceof RegisterFragment
                                        || fragment instanceof ForgotPasswordFragment;

                        bottomNavigation.setVisibility(
                                isAuthScreen || fragment instanceof CookingFragment
                                        ? View.GONE : View.VISIBLE
                        );

                        ViewCompat.requestApplyInsets(findViewById(R.id.main));

                        if (fragment instanceof HomeFragment || fragment instanceof RecipeIngredientsToListFragment
                                || fragment instanceof RecipeSearchFragment || fragment instanceof RecipeSearchIngredientsFragment) {
                            bottomNavigation.getMenu()
                                    .findItem(R.id.nav_home)
                                    .setChecked(true);
                        } else if (fragment instanceof ProfileFragment) {
                            bottomNavigation.getMenu()
                                    .findItem(R.id.nav_profile)
                                    .setChecked(true);
                        } else if (fragment instanceof RecipeListFragment) {
                            bottomNavigation.getMenu()
                                    .findItem(R.id.nav_recipes)
                                    .setChecked(true);
                        } else if (fragment instanceof ShoppingListsFragment || fragment instanceof ShoppingDetailFragment
                                || fragment instanceof ShoppingListEditorFragment || fragment instanceof ShoppingItemEditorFragment) {
                            bottomNavigation.getMenu().findItem(R.id.nav_shopping).setChecked(true);
                        } else if (fragment instanceof PantryFragment || fragment instanceof PantryEditorFragment
                                || fragment instanceof BarcodeScannerFragment || fragment instanceof PantryProductReviewFragment) {
                            bottomNavigation.getMenu().findItem(R.id.nav_pantry).setChecked(true);
                        }
                    }
                },
                false
        );

        // Pocetni ekran
        showInitialScreen(savedInstanceState);
    }


    // ===== Privatne metode =====

    // Odredjivanje pocetnog ekrana
    // Prikaz splash ekrana pri pokretanju aplikacije
    private void showInitialScreen(Bundle savedInstanceState) {

        // Android je vec obnovio postojeci fragment
        if (savedInstanceState != null) {
            return;
        }

        getSupportFragmentManager()
                .beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, new SplashFragment())
                .commit();
    }


    // ===== Privatne metode =====

    // Dijalog za funkcionalnosti koje zahtevaju prijavu
    private void showLoginRequiredDialog() {

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.guest_access_title)
                .setMessage(R.string.guest_access_message)
                .setNegativeButton(R.string.guest_access_back, null)
                .setPositiveButton(R.string.guest_access_login,
                        (dialog, which) -> navigateToLogin())
                .show();
    }

    // Otvaranje Login ekrana
    private void navigateToLogin() {

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, new LoginFragment())
                .addToBackStack(null)
                .commit();
    }

    // Otvaranje ekrana koji zahteva prijavu
    public boolean requireVerifiedSession() {
        if (authRepository.hasVerifiedSession()) return true;
        showLoginRequiredDialog();
        return false;
    }

    public void openProtectedFragment(Fragment fragment) {
        if (!requireVerifiedSession()) return;

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }


// ===== Navigacija =====

    // Zavrsavanje splash ekrana
    public void finishSplash() {

        FragmentManager manager = getSupportFragmentManager();

        // Proveri da li je splash jos uvek aktivan
        Fragment currentFragment =
                manager.findFragmentById(R.id.fragment_container);

        if (!(currentFragment instanceof SplashFragment)
                || manager.isStateSaved()) {
            return;
        }

        Fragment initialFragment;

        // Provera sacuvane Firebase sesije
        if (authRepository.hasVerifiedSession()) {
            initialFragment = new HomeFragment();
        } else {
            initialFragment = new LoginFragment();
        }

        // Otvaranje odgovarajuceg pocetnog ekrana
        manager.beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, initialFragment)
                .commit();
    }

}
