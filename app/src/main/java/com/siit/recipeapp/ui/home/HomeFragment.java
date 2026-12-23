package com.siit.recipeapp.ui.home;

import android.animation.ValueAnimator;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.ui.admin.AdminCatalogFragment;
import com.siit.recipeapp.ui.auth.LoginFragment;
import com.siit.recipeapp.ui.notifications.NotificationsFragment;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData.Recipe;
import com.siit.recipeapp.ui.proposals.CategoryProposalsFragment;
import com.siit.recipeapp.ui.recipe.RecipeDetailFragment;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.ui.report.ReportsFragment;
import com.siit.recipeapp.ui.search.RecipeSearchFragment;
import com.siit.recipeapp.ui.map.RecipeMapFragment;
import com.siit.recipeapp.ui.search.RecipeSearchAdapter;
import com.google.android.material.tabs.TabLayout;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;

public class HomeFragment extends Fragment {
    private Set<String> removedRecipes = Set.of();
    private HomeViewModel viewModel;
    private RecipeSearchAdapter recipeAdapter;
    private RecyclerView recipeList;

    private static final String STATE_MODE = "home_feed_mode";

    private static final int[] TAB_MODES = {
            HomePreviewData.POPULAR,
            HomePreviewData.NEWEST,
            HomePreviewData.CAN_MAKE,
            HomePreviewData.VIEWED,
            HomePreviewData.COOKED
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
                ? HomePreviewData.POPULAR : HomePreviewData.NEWEST;
        if (savedInstanceState != null) {
            selectedMode = Math.max(
                    0,
                    Math.min(
                            HomePreviewData.MODE_COUNT - 1,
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
                R.layout.item_home_recipe
        );
        recipeList.setItemAnimator(null);

        viewModel.state().observe(
                getViewLifecycleOwner(),
                state -> {
                    removedRecipes = state.removedIds;
                    renderFeed(root);
                });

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
                            scrollFeedToTop(root);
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
                        scrollFeedToTop(root);
                    }
                });

        root.findViewById(R.id.btn_home_can_make)
                .setOnClickListener(v ->
                        openProtected(RecipeSearchFragment.newPantrySearch()));
    }

    private void scrollFeedToTop(View root) {
        if (recipeList != null) {
            recipeList.scrollToPosition(0);
        }
        root.findViewById(R.id.scroll_home).scrollTo(0, 0);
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

        LinearLayout recipes =
                root.findViewById(R.id.layout_home_recipes);

        TextView empty =
                root.findViewById(R.id.tv_home_feed_empty);

        TextView count =
                root.findViewById(R.id.tv_home_feed_count);

        View previewScroll =
                root.findViewById(R.id.scroll_home);

        View progress =
                root.findViewById(R.id.progress_home);

        View retry =
                root.findViewById(R.id.btn_home_retry);

        View signIn =
                root.findViewById(R.id.btn_home_feed_sign_in);

        boolean usesCatalog = HomeViewModel.usesCatalog(selectedMode);
        boolean popular = selectedMode == HomePreviewData.POPULAR;

        recipes.removeAllViews();

        empty.setVisibility(View.GONE);
        count.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        signIn.setVisibility(View.GONE);

        previewScroll.setVisibility(View.GONE);
        recipeList.setVisibility(View.GONE);

        ((TextView) root.findViewById(R.id.tv_home_access))
                .setText(auth.hasVerifiedSession()
                        ? R.string.home_dashboard_member
                        : R.string.home_dashboard_guest);

        ((TextView) root.findViewById(
                R.id.tv_home_feed_description))
                .setText(getResources().getStringArray(
                        R.array.home_dashboard_descriptions)[selectedMode]);

        if (!usesCatalog && recipeList.getAdapter() != null) {
            recipeList.setAdapter(null);
        }

        boolean requiresSignIn =
                (popular || HomePreviewData.isPersonalMode(selectedMode))
                        && !auth.hasVerifiedSession();

        if (requiresSignIn) {
            recipeList.setAdapter(null);
            signIn.setVisibility(View.VISIBLE);
            empty.setText(popular ? R.string.home_dashboard_popular_sign_in
                    : R.string.home_dashboard_personal_access);
            empty.setVisibility(View.VISIBLE);
            return;
        }

        HomeViewModel.State state = viewModel.state().getValue();
        if (state == null || state.status == HomeViewModel.Status.LOADING) {
            progress.setVisibility(View.VISIBLE);
            return;
        }

        if (state.status == HomeViewModel.Status.ERROR || state.status
                == HomeViewModel.Status.NOT_CONFIGURED) {

            empty.setText(
                    state.status == HomeViewModel.Status.ERROR
                            ? R.string.search_load_failed
                            : R.string.home_dashboard_unavailable);

            empty.setVisibility(View.VISIBLE);
            retry.setVisibility(View.VISIBLE);
            return;
        }
        if (usesCatalog) {
            renderPublicRecipes(root, state);
            return;
        }

        previewScroll.setVisibility(View.VISIBLE);

        List<HomePreviewData.Entry> entries = new ArrayList<>(HomePreviewData.select(selectedMode));

        entries.removeIf(entry -> removedRecipes.contains(entry.recipe.id));

        count.setVisibility(View.VISIBLE);

        count.setText(getResources().getQuantityString(
                R.plurals.home_dashboard_count,
                entries.size(),
                entries.size()));

        empty.setText(
                selectedMode == HomePreviewData.CAN_MAKE
                        ? R.string.home_dashboard_pantry_empty
                        : R.string.home_dashboard_empty);

        empty.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);

        for (HomePreviewData.Entry entry : entries) {
            addRecipe(recipes, root, entry);
        }
    }

    private void renderPublicRecipes(View root, HomeViewModel.State state) {
        boolean popular = selectedMode == HomePreviewData.POPULAR;
        TextView count = root.findViewById(R.id.tv_home_feed_count);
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
        count.setVisibility(View.VISIBLE);
        count.setText(getResources().getQuantityString(
                R.plurals.home_dashboard_count,
                size,
                size));

        if (size == 0) {
            int emptyMessage;

            switch (selectedMode) {
                case HomePreviewData.POPULAR:
                    emptyMessage = R.string.home_dashboard_popular_empty;
                    break;
                case HomePreviewData.VIEWED:
                    emptyMessage = R.string.home_dashboard_viewed_empty;
                    break;
                case HomePreviewData.CAN_MAKE:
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

    private void addRecipe(
            LinearLayout container,
            View root,
            HomePreviewData.Entry entry
    ) {
        Recipe recipe = entry.recipe;

        View card = LayoutInflater.from(container.getContext())
                .inflate(R.layout.item_home_recipe, container, false);

        TextView title = card.findViewById(R.id.search_result_title);
        TextView meta = card.findViewById(R.id.search_result_meta);
        TextView time = card.findViewById(R.id.tv_home_recipe_time);
        TextView servings = card.findViewById(R.id.tv_home_recipe_servings);
        TextView allergens = card.findViewById(R.id.search_result_allergens);

        ImageView photo = card.findViewById(R.id.search_result_photo);

        title.setText(recipe.title);

        String categories = String.join(
                " · ",
                getString(recipe.dish),
                getString(recipe.meal),
                getString(recipe.diet)
        );

        meta.setText(contextText(entry) + "\n" + categories);

        time.setText(getString(
                R.string.search_result_duration,
                recipe.minutes
        ));

        servings.setText(getResources().getQuantityString(
                R.plurals.search_detail_servings,
                recipe.servings,
                recipe.servings
        ));

        List<String> allergenNames = new ArrayList<>();

        for (int allergen : recipe.allergens) {
            allergenNames.add(getString(allergen));
        }

        allergens.setText(
                allergenNames.isEmpty()
                        ? getString(R.string.search_detail_no_allergens)
                        : getString(
                        R.string.search_detail_allergens,
                        String.join(", ", allergenNames)
                )
        );

        if (recipe.photo == 0) {
            card.findViewById(R.id.search_result_photo_slot)
                    .setVisibility(View.GONE);
        } else {
            photo.setImageResource(recipe.photo);
        }

        card.setOnClickListener(v -> {
            if (HomePreviewData.isPersonalMode(selectedMode)
                    && !auth.hasVerifiedSession()) {
                renderFeed(root);
                return;
            }

            open(RecipeDetailFragment.newPreview(recipe.id));
        });

        container.addView(card);
    }

    private String contextText(HomePreviewData.Entry entry) {
        switch (selectedMode) {
            case HomePreviewData.NEWEST:
                return getString(
                        R.string.home_dashboard_published,
                        date(entry.publishedAt));

            case HomePreviewData.VIEWED:
                return getString(
                        R.string.home_dashboard_viewed,
                        date(entry.viewedAt));

            case HomePreviewData.COOKED:
                return getString(
                        R.string.home_dashboard_cooked,
                        date(entry.cookingStartedAt));

            case HomePreviewData.CAN_MAKE:
                return getString(R.string.home_dashboard_available);

            case HomePreviewData.POPULAR:
            default:
                return getString(
                        R.string.home_dashboard_monthly_rating,
                        entry.monthlyAverage,
                        entry.monthlyRatingCount);
        }
    }

    private String date(long timestamp) {
        return DateFormat.getDateTimeInstance(
                        DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date(timestamp));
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

        removedRecipes = Set.of();
        roleRequestVersion++;
        super.onDestroyView();
    }
}
