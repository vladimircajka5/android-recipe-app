package com.siit.recipeapp.ui.map;

import android.content.Context;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.model.map.RecipeMapFilters;
import com.siit.recipeapp.domain.service.RecipeMapRatingService;
import com.siit.recipeapp.domain.service.RecipeMapService;
import com.siit.recipeapp.ui.recipe.RecipeDetailFragment;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.data.model.map.RecipeMapCluster;
import com.siit.recipeapp.domain.service.RecipeClusteringService;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

import java.util.ArrayList;
import java.util.List;

public class RecipeMapFragment extends Fragment {

    private static final String STATE_FILTERS = "recipe_map_filters";

    private final RecipeMapService mapService = new RecipeMapService();
    private final RecipeClusteringService clusteringService = new RecipeClusteringService();
    private RecipeMapFilters filters = new RecipeMapFilters();

    private RecipeMapViewModel viewModel;
    private RecipeMapControls controls;
    private RecipeMapFilterDialog filterDialog;
    private RecipeMapCards cards;
    private RecipeMapRatingService ratings;
    private RecipeMapGeocoder geocoder;

    private MapView mapView;
    private RecipeMapMarkers<RecipeMapCluster> markers;
    private RecipeMapZoom mapZoom;
    private List<RecipeMapEntry> resolvedRecipes = List.of();
    private List<RecipeMapEntry> displayedCards = List.of();
    private RecipeMapCluster.Level displayedLevel;
    private boolean locating;

    private OnBackPressedCallback levelBack;
    private AlertDialog markerDialog;

    private boolean dataReady;
    private boolean hasDisplayedData;

    public RecipeMapFragment() {
        super(R.layout.fragment_recipe_map);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Context context = requireContext().getApplicationContext();
        geocoder = new RecipeMapGeocoder(context);

        Configuration.getInstance().setUserAgentValue(
                "RecipeApp/1.0 (" + context.getPackageName() + ")"
        );

        Configuration.getInstance().setOsmdroidTileCache(
                context.getDir("osmdroid", Context.MODE_PRIVATE)
        );

        if (savedInstanceState != null) {
            filters = RecipeMapFilterState.restore(savedInstanceState.getBundle(STATE_FILTERS));
        }

        viewModel = new ViewModelProvider(this).get(RecipeMapViewModel.class);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        setupMap(view);

        ratings = viewModel.ratings();

        if (!ratings.isAvailable()) {
            filters.minRating = 0.0;
        }

        controls = new RecipeMapControls(view, mapService, filters, this::render);

        filterDialog = new RecipeMapFilterDialog(requireContext(), mapService);

        cards = new RecipeMapCards(
                view.findViewById(R.id.layout_map_recipes),
                Glide.with(this),
                ReportUi.serviceIfConfigured(requireContext()),
                ratings,
                this::openRecipe
        );

        setupNavigation(view);

        view.findViewById(R.id.btn_map_filters)
                .setOnClickListener(v -> showFilters());

        view.findViewById(R.id.btn_map_clear)
                .setOnClickListener(v -> controls.clearFilters());

        controls.refresh();
        controls.showMessage(R.string.map_loading);

        viewModel.state().observe(
                getViewLifecycleOwner(),
                this::onMapDataChanged
        );
    }

    private void setupMap(View view) {
        mapView = view.findViewById(R.id.map_recipe_view);

        mapView.setTileSource(TileSourceFactory.MAPNIK);
        mapView.setMultiTouchControls(true);
        mapView.setTilesScaledToDpi(true);

        mapView.setMinZoomLevel(2.0);
        mapView.setMaxZoomLevel(19.0);

        mapView.getController().setZoom(4.0);
        mapView.getController().setCenter(new GeoPoint(44.0, 16.0));

        RecipeMapMarkerStyle markerStyle = new RecipeMapMarkerStyle(requireContext());

        markers = new RecipeMapMarkers<>(mapView, markerStyle::apply);
        mapZoom = new RecipeMapZoom(mapView, this::onZoomChanged);

        mapView.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();

            if (action == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            } else if (action == MotionEvent.ACTION_UP
                    || action == MotionEvent.ACTION_CANCEL) {
                v.getParent().requestDisallowInterceptTouchEvent(false);
            }

            return false;
        });

        TextView attribution = view.findViewById(R.id.tv_map_attribution);

        attribution.setMovementMethod(LinkMovementMethod.getInstance());
    }

    private void setupNavigation(View view) {
        MaterialToolbar toolbar = view.findViewById(R.id.toolbar_recipe_map);

        toolbar.setNavigationOnClickListener(v -> goBack());

        view.findViewById(R.id.btn_map_up).setOnClickListener(v -> goBack());

        levelBack = new OnBackPressedCallback(controls.canGoUp()) {

            @Override
            public void handleOnBackPressed() {
                goBack();
            }
        };

        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), levelBack);
    }

    private void onMapDataChanged(RecipeMapViewModel.State state) {
        mapService.setEntries(state.entries);

        switch (state.status) {

            case READY:
            case CACHED:
                dataReady = true;
                render(!hasDisplayedData);
                break;

            case LOADING:
                showState(R.string.map_loading);
                break;

            case NO_CACHE:
                showState(R.string.map_no_cache);
                break;

            case NOT_CONFIGURED:
                showState(R.string.map_not_configured);
                break;

            case ERROR:
                showState(R.string.map_load_error);
                break;
        }
    }

    private void showState(int message) {
        dataReady = false;
        resetZoomResults();
        geocoder.cancel();
        dismissMarkerDialog();

        ratings.clear();
        markers.clear();
        cards.clear();

        controls.refresh();
        controls.showMessage(message);
    }

    private void render() {
        render(true);
    }

    private void render(boolean focusMap) {
        if (controls == null) {
            return;
        }

        controls.refresh();
        levelBack.setEnabled(controls.canGoUp());

        if (!dataReady) {
            return;
        }

        dismissMarkerDialog();
        resetZoomResults();
        List<RecipeMapEntry> entries = mapService.select(filters);

        if (filters.minRating > 0 && !entries.isEmpty()) {
            geocoder.cancel();
            markers.clear();
            cards.clear();
            controls.showMessage(R.string.map_loading_ratings);
        }

        ratings.filter(
                entries,
                filters.minRating,
                result -> resolveLocations(result, focusMap),
                () -> {
                    geocoder.cancel();
                    resetZoomResults();
                    markers.clear();
                    cards.clear();
                    controls.showMessage(R.string.map_rating_unavailable);
                }
        );
    }

    private void resolveLocations(List<RecipeMapEntry> entries, boolean focusMap) {
        int source = filters.source;

        geocoder.resolve(entries, source,
                (resolvedEntries, loading) -> {

                    if (mapView == null
                            || !dataReady
                            || source != filters.source) {
                        return;
                    }

                    boolean hasCoordinates = false;

                    for (RecipeMapEntry entry : resolvedEntries) {
                        if (entry.hasCoordinates(source)) {
                            hasCoordinates = true;
                            break;
                        }
                    }

                    boolean shouldFocus = !loading && hasCoordinates && (focusMap || !hasDisplayedData);
                    locating = loading;
                    showResults(resolvedEntries, shouldFocus);

                    if (loading) {
                        controls.showLocating();
                    } else if (hasCoordinates) {
                        hasDisplayedData = true;
                    }
                }
        );
    }

    private void resetZoomResults() {
        mapZoom.cancel();
        resolvedRecipes = List.of();
        displayedCards = List.of();
        displayedLevel = null;
        locating = false;
    }

    private void onZoomChanged() {

        if (mapView == null
                || !dataReady
                || !isResumed()
                || locating
                || resolvedRecipes.isEmpty()) {
            return;
        }

        RecipeMapCluster.Level minimumLevel =
                clusteringService.resolveLevel(filters);

        RecipeMapCluster.Level nextLevel =
                mapZoom.resolveLevel(minimumLevel);

        if (nextLevel != displayedLevel) {
            showResults(resolvedRecipes, false);
            return;
        }

        if (nextLevel == RecipeMapCluster.Level.RECIPE) {
            showRecipesInView(false);
        }
    }

    private void showRecipesInView(boolean forceUpdate) {

        List<RecipeMapEntry> visible =
                mapZoom.recipesInView(
                        resolvedRecipes,
                        filters.source
                );

        if (!forceUpdate && displayedCards.equals(visible)) {
            return;
        }

        displayedCards = List.copyOf(visible);

        controls.showResults(
                resolvedRecipes,
                List.of(),
                !visible.isEmpty(),
                RecipeMapCluster.Level.RECIPE
        );

        cards.render(visible);
    }

    private void showResults(List<RecipeMapEntry> entries, boolean focusMap) {
        if (mapView == null) {
            return;
        }

        dismissMarkerDialog();

        resolvedRecipes = List.copyOf(entries);

        RecipeMapCluster.Level minimumLevel = clusteringService.resolveLevel(filters);

        RecipeMapCluster.Level level = focusMap
                ? minimumLevel
                : mapZoom.resolveLevel(minimumLevel);

        displayedLevel = level;

        List<RecipeMapCluster> clusters =
                clusteringService.buildClusters(
                        entries,
                        filters.source,
                        level
                );

        markers.render(
                clusters,
                RecipeMapCluster::getPosition,
                this::onMarkerSelected,
                focusMap,
                mapZoom.maxAutoZoom(level)
        );
        if (level == RecipeMapCluster.Level.RECIPE) {
            showRecipesInView(true);
            return;
        }
        displayedCards = List.of();
        List<RecipeMapEntry> visibleCards = new ArrayList<>();

        for (RecipeMapCluster cluster : clusters) {
            for (RecipeMapEntry entry : cluster.getEntries()) {
                if (cluster.isRecipe() || !entry.hasCoordinates(filters.source)) {
                    visibleCards.add(entry);
                }
            }
        }

        controls.showResults(
                entries,
                clusters,
                !visibleCards.isEmpty(),
                level
        );

        cards.render(visibleCards);
    }

    private void showFilters() {
        if (!isResumed() || !dataReady) {
            return;
        }

        filterDialog.show(
                filters,
                ratings.isAvailable(),
                this::render,
                controls::clearFilters
        );
    }
    private void onMarkerSelected(List<RecipeMapCluster> clusters) {

        if (!isResumed()
                || !dataReady
                || clusters.isEmpty()
                || getParentFragmentManager().isStateSaved()) {
            return;
        }

        dismissMarkerDialog();

        if (clusters.size() == 1) {
            openCluster(clusters.get(0));
            return;
        }

        String[] labels = new String[clusters.size()];

        for (int i = 0; i < clusters.size(); i++) {
            labels[i] = getClusterLabel(clusters.get(i));
        }

        markerDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.map_choose_result)
                .setItems(labels, (dialog, position) ->
                        openCluster(clusters.get(position)))
                .setNegativeButton(R.string.map_cancel, null)
                .show();
    }

    private void openCluster(RecipeMapCluster cluster) {

        if (!isResumed()
                || !dataReady
                || getParentFragmentManager().isStateSaved()) {
            return;
        }

        if (cluster.isRecipe()) {
            openRecipe(cluster.getEntries().get(0));
            return;
        }

        controls.selectCluster(cluster);
    }

    private String getClusterLabel(RecipeMapCluster cluster) {

        if (cluster.isRecipe()) {
            return cluster.getLabel();
        }

        return getString(
                R.string.map_group,
                cluster.getPlace().label(),
                controls.recipeCount(cluster.getCount())
        );
    }

    private void openRecipe(RecipeMapEntry entry) {
        if (!isResumed()
                || !dataReady
                || getParentFragmentManager().isStateSaved()) {
            return;
        }

        getParentFragmentManager()
                .beginTransaction()
                .setReorderingAllowed(true)
                .replace(
                        R.id.fragment_container,
                        RecipeDetailFragment.newPublicRecipe(
                                entry.getId())
                )
                .addToBackStack(null)
                .commit();
    }

    private void goBack() {
        if (!isResumed()) {
            return;
        }

        if (controls.canGoUp()) {
            controls.goUp();
        } else if (!getParentFragmentManager().isStateSaved()) {
            getParentFragmentManager().popBackStack();
        }
    }

    private void dismissMarkerDialog() {
        if (markerDialog != null) {
            markerDialog.dismiss();
            markerDialog = null;
        }
    }

    @Override
    public void onStart() {
        super.onStart();

        if (!ratings.isAvailable()) {
            filters.minRating = 0.0;
        }

        viewModel.start();
    }

    @Override
    public void onResume() {
        super.onResume();
        mapView.onResume();
    }

    @Override
    public void onPause() {
        mapView.onPause();
        super.onPause();
    }

    @Override
    public void onStop() {
        viewModel.stop();
        geocoder.cancel();
        resetZoomResults();
        cards.clear();

        dataReady = false;

        super.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putBundle(STATE_FILTERS, RecipeMapFilterState.save(filters));
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        dismissMarkerDialog();
        geocoder.cancel();
        mapZoom.detach();

        filterDialog.dismiss();
        cards.clear();
        markers.clear();

        controls = null;
        filterDialog = null;
        cards = null;
        ratings = null;
        markers = null;
        mapView = null;
        levelBack = null;
        mapZoom = null;

        dataReady = false;
        hasDisplayedData = false;

        super.onDestroyView();
    }
}