package com.siit.recipeapp;

import android.animation.ValueAnimator;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.ui.admin.AdminCatalogFragment;
import com.siit.recipeapp.ui.auth.LoginFragment;
import com.siit.recipeapp.ui.auth.RegisterFragment;
import com.siit.recipeapp.ui.auth.ForgotPasswordFragment;
import com.siit.recipeapp.ui.cooking.CookingFragment;
import com.siit.recipeapp.ui.cooking.CookingIntroFragment;
import com.siit.recipeapp.ui.home.HomeFragment;
import com.siit.recipeapp.ui.map.RecipeMapFragment;
import com.siit.recipeapp.ui.notifications.NotificationsFragment;
import com.siit.recipeapp.ui.proposals.CategoryProposalsFragment;
import com.siit.recipeapp.ui.report.ReportsFragment;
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
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.ui.splash.SplashFragment;

public class MainActivity extends AppCompatActivity {

    private BottomNavigationView bottomNavigation;
    private MaterialToolbar header;
    private DrawerLayout drawer;
    private OnBackPressedCallback drawerBack;
    private int roleRequestVersion;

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
        header = findViewById(R.id.toolbar_home);
        drawer = findViewById(R.id.app_drawer);
        setupHeader();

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

            drawer.closeDrawer(GravityCompat.END, false);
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

                        boolean showNavigation = !isAuthScreen
                                && !(fragment instanceof CookingFragment)
                                && !(fragment instanceof CookingIntroFragment);
                        updateNavigationVisibility(showNavigation);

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


    // ===== Zajednicki header i meni =====

    private void setupHeader() {
        ImageView icon = findViewById(R.id.iv_home_brand_icon);
        if (ValueAnimator.areAnimatorsEnabled()) {
            Glide.with(this).asGif().load(R.raw.animated_icon).into(icon);
        } else {
            Glide.with(this).asBitmap().load(R.raw.animated_icon).into(icon);
        }

        drawer.setScrimColor(0x66000000);
        drawer.setDrawerTitle(GravityCompat.END, getString(R.string.home_menu_title));
        drawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.END);

        // Meni mora biti unutar sistemskih traka, kao i glavni sadrzaj.
        View panel = findViewById(R.id.home_drawer_panel);
        ViewCompat.setOnApplyWindowInsetsListener(panel, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        header.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_home_notifications) {
                openFromHeader(new NotificationsFragment(), true);
                return true;
            }
            if (item.getItemId() == R.id.action_home_menu) {
                drawer.openDrawer(GravityCompat.END);
                return true;
            }
            return false;
        });

        findViewById(R.id.btn_home_menu_close).setOnClickListener(v -> drawer.closeDrawer(GravityCompat.END));
        findViewById(R.id.btn_home_search_recipes).setOnClickListener(v -> openFromHeader(new RecipeSearchFragment(), false));
        findViewById(R.id.btn_home_recipe_map).setOnClickListener(v -> openFromHeader(new RecipeMapFragment(), false));
        findViewById(R.id.btn_home_can_make).setOnClickListener(v -> openFromHeader(RecipeSearchFragment.newPantrySearch(), true));
        findViewById(R.id.btn_home_notifications).setOnClickListener(v -> openFromHeader(new NotificationsFragment(), true));
        findViewById(R.id.btn_home_proposals).setOnClickListener(v -> openFromHeader(new CategoryProposalsFragment(), true));
        findViewById(R.id.btn_home_reports).setOnClickListener(v -> openFromHeader(ReportsFragment.newInstance(false), true));
        findViewById(R.id.btn_home_catalog).setOnClickListener(v -> openFromHeader(new AdminCatalogFragment(), true));
        findViewById(R.id.btn_home_manage_reports).setOnClickListener(v -> openFromHeader(ReportsFragment.newInstance(true), true));

        drawerBack = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                drawer.closeDrawer(GravityCompat.END);
            }
        };

        drawer.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerSlide(@NonNull View drawerView, float slideOffset) {
                if (slideOffset > 0f && !drawerBack.isEnabled()) {
                    // Registrujemo poslednji da Back prvo zatvori otvoreni meni.
                    drawerBack.remove();
                    drawerBack.setEnabled(true);
                    getOnBackPressedDispatcher().addCallback(MainActivity.this, drawerBack);
                } else if (slideOffset == 0f) {
                    drawerBack.setEnabled(false);
                }
            }

            @Override
            public void onDrawerOpened(@NonNull View drawerView) {
                if (!drawerBack.isEnabled()) {
                    drawerBack.remove();
                    drawerBack.setEnabled(true);
                    getOnBackPressedDispatcher().addCallback(MainActivity.this, drawerBack);
                }
                refreshMenuAccess();
            }

            @Override
            public void onDrawerClosed(@NonNull View drawerView) {
                drawerBack.setEnabled(false);
            }
        });
    }

    private void updateNavigationVisibility(boolean visible) {
        int visibility = visible ? View.VISIBLE : View.GONE;
        header.setVisibility(visibility);
        bottomNavigation.setVisibility(visibility);
        drawer.closeDrawer(GravityCompat.END, false);
        drawerBack.setEnabled(false);
        drawer.setDrawerLockMode(visible ? DrawerLayout.LOCK_MODE_UNLOCKED
                : DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.END);

        roleRequestVersion++;
        findViewById(R.id.layout_home_admin).setVisibility(View.GONE);
        findViewById(R.id.tv_home_role_state).setVisibility(View.GONE);
    }

    private void openFromHeader(Fragment fragment, boolean requiresAccount) {
        if (header.getVisibility() != View.VISIBLE || getSupportFragmentManager().isStateSaved()) return;
        drawer.closeDrawer(GravityCompat.END, false);
        if (requiresAccount) {
            openProtectedFragment(fragment);
            return;
        }
        getSupportFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }

    private void refreshMenuAccess() {
        int request = ++roleRequestVersion;
        View adminSection = findViewById(R.id.layout_home_admin);
        TextView roleState = findViewById(R.id.tv_home_role_state);
        TextView access = findViewById(R.id.tv_home_access);
        boolean verified = authRepository.hasVerifiedSession();
        access.setText(verified ? R.string.home_dashboard_member : R.string.home_dashboard_guest);
        adminSection.setVisibility(View.GONE);

        String ownerId = UserDataSession.currentOwnerId(this);
        if (!verified || ownerId == null) {
            roleState.setVisibility(View.GONE);
            return;
        }

        roleState.setText(R.string.home_dashboard_checking_role);
        roleState.setVisibility(View.VISIBLE);
        authRepository.getCurrentRole(new AuthRepository.RoleCallback() {
            @Override
            public void onSuccess(UserRole role) {
                if (!sameRoleRequest(ownerId, request)) return;
                roleState.setVisibility(View.GONE);
                adminSection.setVisibility(role == UserRole.ADMIN ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(String message) {
                if (!sameRoleRequest(ownerId, request)) return;
                adminSection.setVisibility(View.GONE);
                roleState.setText(R.string.home_dashboard_role_error);
                roleState.setVisibility(View.VISIBLE);
            }
        });
    }

    private boolean sameRoleRequest(String ownerId, int request) {
        return !isFinishing() && !isDestroyed()
                && request == roleRequestVersion
                && header.getVisibility() == View.VISIBLE
                && authRepository.hasVerifiedSession()
                && ownerId.equals(UserDataSession.currentOwnerId(this));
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
