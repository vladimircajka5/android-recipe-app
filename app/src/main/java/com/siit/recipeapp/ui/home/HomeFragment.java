package com.siit.recipeapp.ui.home;

import android.animation.ValueAnimator;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.tabs.TabLayout;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.ui.admin.AdminCatalogFragment;
import com.siit.recipeapp.ui.auth.LoginFragment;
import com.siit.recipeapp.ui.map.RecipeMapFragment;
import com.siit.recipeapp.ui.notifications.NotificationsFragment;
import com.siit.recipeapp.ui.proposals.CategoryProposalsFragment;
import com.siit.recipeapp.ui.recipe.RecipeDetailFragment;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.ui.report.ReportsFragment;
import com.siit.recipeapp.ui.search.RecipeSearchAdapter;
import com.siit.recipeapp.ui.search.RecipeSearchFragment;


public class HomeFragment extends Fragment {
    private HomeViewModel viewModel;
    private RecipeSearchAdapter recipeAdapter;
    private RecyclerView recipeList;

    private static final String STATE_MODE = "home_feed_mode";

    private static final int[] TAB_MODES = {
            HomeFeedMode.POPULAR,
            HomeFeedMode.NEWEST,
            HomeFeedMode.CAN_MAKE,
            HomeFeedMode.VIEWED,
            HomeFeedMode.COOKED
    };

    private final AuthRepository auth = new FirebaseAuthRepository();

    private int selectedMode;
    private int roleRequestVersion;

    public HomeFragment() {
        super(R.layout.fragment_home);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        selectedMode = auth.hasVerifiedSession()
                ? HomeFeedMode.POPULAR : HomeFeedMode.NEWEST;
        if (savedInstanceState != null) {
            selectedMode = Math.max(
                    0,
                    Math.min(
                            HomeFeedMode.MODE_COUNT - 1,
                            savedInstanceState.getInt(
                                    STATE_MODE, selectedMode)));
        }
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(root, savedInstanceState);

        loadHeaderAnimation(root);
        setupDrawer(root);
        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);
        recipeList = root.findViewById(R.id.list_home_recipes);
        recipeList.setLayoutManager(new LinearLayoutManager(requireContext()));

        recipeAdapter = new RecipeSearchAdapter(
                recipe -> open(
                        RecipeDetailFragment.newPublicRecipe(recipe.getId())),
                Glide.with(this),
                ReportUi.serviceIfConfigured(requireContext()),
                UserDataSession.currentOwnerId(requireContext()),
                false
        );
        recipeList.setItemAnimator(null);

        viewModel.state().observe(
                getViewLifecycleOwner(),
                state -> renderFeed(root)
                );

        root.findViewById(R.id.btn_home_retry)
                .setOnClickListener(v -> viewModel.retry());

        View.OnClickListener openSearch =
                v -> open(new RecipeSearchFragment());

        View.OnClickListener openMap = v -> open(new RecipeMapFragment());

        root.findViewById(R.id.btn_home_search_recipes).setOnClickListener(openSearch);

        root.findViewById(R.id.card_home_search).setOnClickListener(openSearch);

        root.findViewById(R.id.btn_home_recipe_map).setOnClickListener(openMap);

        root.findViewById(R.id.card_home_map).setOnClickListener(openMap);

        root.findViewById(R.id.btn_home_notifications)
                .setOnClickListener(v ->
                        openProtected(new NotificationsFragment()));

        root.findViewById(R.id.btn_home_proposals)
                .setOnClickListener(v ->
                        openProtected(new CategoryProposalsFragment()));

        root.findViewById(R.id.btn_home_catalog)
                .setOnClickListener(v ->
                        openProtected(new AdminCatalogFragment()));

        root.findViewById(R.id.btn_home_reports)
                .setOnClickListener(v -> openProtected(ReportsFragment.newInstance(false)));

        root.findViewById(R.id.btn_home_manage_reports)
                .setOnClickListener(v -> openProtected(ReportsFragment.newInstance(true)));

        root.findViewById(R.id.btn_home_feed_sign_in)
                .setOnClickListener(v -> {
                    if (!auth.hasVerifiedSession()) {
                        open(new LoginFragment());
                    } else {
                        viewModel.start(selectedMode);
                        renderFeed(root);
                    }
                });
        setupFeedTabs(root);
        renderFeed(root);
    }

    private void setupFeedTabs(View root) {

        TabLayout tabs = root.findViewById(R.id.tabs_home_feed);

        String[] labels = getResources().getStringArray(R.array.home_dashboard_modes);

        for (int mode : TAB_MODES) {
            TabLayout.Tab tab = tabs.newTab().setText(labels[mode]).setTag(mode);
            tabs.addTab(tab, mode == selectedMode);
        }

        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                    @Override
                    public void onTabSelected(TabLayout.Tab tab) {

                        Object tag = tab.getTag();

                        if (!(tag instanceof Integer)) {
                            return;
                        }

                        int mode = (Integer) tag;

                        boolean changed = selectedMode != mode;

                        selectedMode = mode;
                        if (changed) {
                            scrollFeedToTop();
                        }
                        if (isResumed()) {
                            viewModel.start(selectedMode);
                        }

                        renderFeed(root);
                    }
                    @Override
                    public void onTabUnselected(TabLayout.Tab tab) {
                    }
                    @Override
                    public void onTabReselected(TabLayout.Tab tab) {
                        scrollFeedToTop();
                    }
                });

        root.findViewById(R.id.btn_home_can_make)
                .setOnClickListener(v ->
                        openProtected(RecipeSearchFragment.newPantrySearch()));
    }

    private void scrollFeedToTop() {
        if (recipeList != null) {
            recipeList.scrollToPosition(0);
        }
    }

    private void loadHeaderAnimation(View root) {
        ImageView icon = root.findViewById(R.id.iv_home_brand_icon);
        if (ValueAnimator.areAnimatorsEnabled()) {
            Glide.with(this).asGif().load(R.raw.animated_icon).into(icon);
        } else {
            Glide.with(this).asBitmap().load(R.raw.animated_icon).into(icon);
        }
    }

    private void setupDrawer(View root) {
        DrawerLayout drawer = root.findViewById(R.id.drawer_home);
        MaterialToolbar toolbar = root.findViewById(R.id.toolbar_home);

        drawer.setScrimColor(0x66000000);
        drawer.setDrawerTitle(
                GravityCompat.END, getString(R.string.home_menu_title));

        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_home_notifications) {
                openProtected(new NotificationsFragment());
                return true;
            }

            if (item.getItemId() == R.id.action_home_menu) {
                drawer.openDrawer(GravityCompat.END);
                return true;
            }
            return false;
        });

        root.findViewById(R.id.btn_home_menu_close)
                .setOnClickListener(v ->
                        drawer.closeDrawer(GravityCompat.END));

        OnBackPressedCallback closeDrawerOnBack =
                new OnBackPressedCallback(false) {
                    @Override
                    public void handleOnBackPressed() {
                        drawer.closeDrawer(GravityCompat.END);
                    }
                };

        requireActivity().getOnBackPressedDispatcher().addCallback(
                getViewLifecycleOwner(), closeDrawerOnBack);

        drawer.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerSlide(
                    @NonNull View drawerView, float slideOffset) {
                closeDrawerOnBack.setEnabled(slideOffset > 0f);
            }

            @Override
            public void onDrawerOpened(@NonNull View drawerView) {
                closeDrawerOnBack.setEnabled(true);
                refreshAccess(root);
            }

            @Override
            public void onDrawerClosed(@NonNull View drawerView) {
                closeDrawerOnBack.setEnabled(false);
            }
        });
    }
    private void closeMenu(View root) {
        DrawerLayout drawer = root.findViewById(R.id.drawer_home);
        drawer.closeDrawer(GravityCompat.END, false);
    }

    @Override
    public void onResume() {
        super.onResume();

        View root = getView();

        if (root != null) {
            viewModel.start(selectedMode);
            renderFeed(root);
            refreshAccess(root);
        }
    }

    @Override
    public void onStop() {
        if (viewModel != null) {viewModel.stop();}
        if (recipeList != null) {recipeList.setAdapter(null);}
        super.onStop();
    }

    private void renderFeed(View root) {

        TextView empty = root.findViewById(R.id.tv_home_feed_empty);
        View progress = root.findViewById(R.id.progress_home);
        View retry = root.findViewById(R.id.btn_home_retry);
        View signIn = root.findViewById(R.id.btn_home_feed_sign_in);

        boolean verified = auth.hasVerifiedSession();
        boolean popular = selectedMode == HomeFeedMode.POPULAR;

        empty.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        signIn.setVisibility(View.GONE);
        recipeList.setVisibility(View.GONE);

        ((TextView) root.findViewById(R.id.tv_home_access))
                .setText(verified
                        ? R.string.home_dashboard_member
                        : R.string.home_dashboard_guest);

        updateFeedDescription(root);

        if (HomeFeedMode.requiresAccount(selectedMode) && !verified) {

            recipeList.setAdapter(null);

            signIn.setVisibility(View.VISIBLE);

            empty.setText(popular
                    ? R.string.home_dashboard_popular_sign_in
                    : R.string.home_dashboard_personal_access);

            empty.setVisibility(View.VISIBLE);
            return;
        }

        HomeViewModel.State state = viewModel.state().getValue();

        if (state == null
                || state.status == HomeViewModel.Status.LOADING) {

            progress.setVisibility(View.VISIBLE);
            return;
        }

        if (state.status == HomeViewModel.Status.ERROR
                || state.status == HomeViewModel.Status.NOT_CONFIGURED) {

            empty.setText(state.status == HomeViewModel.Status.ERROR
                    ? R.string.search_load_failed
                    : R.string.home_dashboard_unavailable);

            empty.setVisibility(View.VISIBLE);
            retry.setVisibility(View.VISIBLE);
            return;
        }

        renderPublicRecipes(root, state);
    }

    private void updateFeedDescription(View root) {

        TextView description = root.findViewById(R.id.tv_home_feed_description);

        if (selectedMode == HomeFeedMode.NEWEST) {
            description.setVisibility(View.GONE);
            return;
        }

        String[] descriptions = getResources().getStringArray(
                R.array.home_dashboard_descriptions
        );

        description.setText(descriptions[selectedMode]);
        description.setVisibility(View.VISIBLE);
    }

    private void renderPublicRecipes(View root, HomeViewModel.State state) {
        boolean popular = selectedMode == HomeFeedMode.POPULAR;
        TextView empty = root.findViewById(R.id.tv_home_feed_empty);
        View retry = root.findViewById(R.id.btn_home_retry);

        int size = state.recipes.size();
        if (recipeList.getAdapter() == null) {
            recipeList.setAdapter(recipeAdapter);
        }
        recipeAdapter.submitRecipes(state.recipes);

        if (state.status == HomeViewModel.Status.NO_CACHE) {
            empty.setText(popular ? R.string.home_dashboard_popular_offline
                    : R.string.search_no_cached_recipes);
            empty.setVisibility(View.VISIBLE);
            retry.setVisibility(View.VISIBLE);
            return;
        }

        if (size == 0) {
            int emptyMessage;

            switch (selectedMode) {
                case HomeFeedMode.POPULAR:
                    emptyMessage = R.string.home_dashboard_popular_empty;
                    break;
                case HomeFeedMode.VIEWED:
                    emptyMessage = R.string.home_dashboard_viewed_empty;
                    break;
                case HomeFeedMode.COOKED:
                    emptyMessage = R.string.home_dashboard_cooked_empty;
                    break;
                case HomeFeedMode.CAN_MAKE:
                    emptyMessage = R.string.home_dashboard_pantry_empty;
                    break;
                default:
                    emptyMessage = R.string.home_dashboard_newest_empty;
                    break;
            }
            empty.setText(emptyMessage);
            empty.setVisibility(View.VISIBLE);

            return;
        }

        if (state.status == HomeViewModel.Status.CACHED) {
            empty.setText(R.string.search_cached_status);
            empty.setVisibility(View.VISIBLE);
        }
        recipeList.setVisibility(View.VISIBLE);
    }

    private void refreshAccess(View root) {
        int request = ++roleRequestVersion;

        View adminSection = root.findViewById(R.id.layout_home_admin);
        TextView roleState = root.findViewById(R.id.tv_home_role_state);

        adminSection.setVisibility(View.GONE);

        String ownerId = UserDataSession.currentOwnerId(requireContext());

        if (!auth.hasVerifiedSession() || ownerId == null) {
            roleState.setVisibility(View.GONE);
            return;
        }

        roleState.setText(R.string.home_dashboard_checking_role);
        roleState.setVisibility(View.VISIBLE);

        auth.getCurrentRole(new AuthRepository.RoleCallback() {
            @Override
            public void onSuccess(UserRole role) {
                if (!sameRoleRequest(root, ownerId, request)) {
                    return;
                }

                roleState.setVisibility(View.GONE);
                adminSection.setVisibility(
                        role == UserRole.ADMIN ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(String message) {
                if (!sameRoleRequest(root, ownerId, request)) {
                    return;
                }

                adminSection.setVisibility(View.GONE);
                roleState.setText(R.string.home_dashboard_role_error);
                roleState.setVisibility(View.VISIBLE);
            }
        });
    }

    private boolean sameRoleRequest(
            View root,
            String ownerId,
            int request) {

        return isAdded()
                && getView() == root
                && request == roleRequestVersion
                && auth.hasVerifiedSession()
                && ownerId.equals(
                UserDataSession.currentOwnerId(requireContext()));
    }

    private void open(Fragment fragment) {
        if (!isResumed() || getParentFragmentManager().isStateSaved()) {
            return;
        }

        View root = getView();
        if (root != null) {
            closeMenu(root);
        }

        getParentFragmentManager()
                .beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }

    private void openProtected(Fragment fragment) {
        if (!isResumed() || getParentFragmentManager().isStateSaved()) {
            return;
        }

        View root = getView();
        if (root != null) {
            closeMenu(root);
        }

        ((MainActivity) requireActivity()).openProtectedFragment(fragment);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putInt(STATE_MODE, selectedMode);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        View root = requireView();

        Glide.with(this).clear(
                (ImageView) root.findViewById(R.id.iv_home_brand_icon));

        if (recipeList != null) {recipeList.setAdapter(null);}

        recipeList = null;
        recipeAdapter = null;
        roleRequestVersion++;
        super.onDestroyView();
    }
}
