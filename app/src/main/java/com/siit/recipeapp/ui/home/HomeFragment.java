package com.siit.recipeapp.ui.home;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.tabs.TabLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.ui.auth.LoginFragment;
import com.siit.recipeapp.ui.map.RecipeMapFragment;
import com.siit.recipeapp.ui.recipe.RecipeDetailFragment;
import com.siit.recipeapp.ui.report.ReportUi;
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

        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);
        recipeList = root.findViewById(R.id.list_home_recipes);
        recipeList.setLayoutManager(new LinearLayoutManager(requireContext()));

        recipeAdapter = new RecipeSearchAdapter(
                recipe -> open(
                        RecipeDetailFragment.newPublicRecipe(recipe.getId())),
                Glide.with(this),
                ReportUi.serviceIfConfigured(requireContext()),
                UserDataSession.currentOwnerId(requireContext()),
                false,
                AppRepositories.createRecipeService(requireContext())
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

        root.findViewById(R.id.card_home_search).setOnClickListener(openSearch);

        root.findViewById(R.id.card_home_map).setOnClickListener(openMap);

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

    }

    private void scrollFeedToTop() {
        if (recipeList != null) {
            recipeList.scrollToPosition(0);
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        View root = getView();

        if (root != null) {
            viewModel.start(selectedMode);
            renderFeed(root);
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

    private void open(Fragment fragment) {
        if (!isResumed() || getParentFragmentManager().isStateSaved()) {
            return;
        }

        getParentFragmentManager()
                .beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putInt(STATE_MODE, selectedMode);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        if (recipeList != null) {recipeList.setAdapter(null);}

        recipeList = null;
        recipeAdapter = null;
        super.onDestroyView();
    }
}
