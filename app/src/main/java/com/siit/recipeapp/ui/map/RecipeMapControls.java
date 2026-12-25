package com.siit.recipeapp.ui.map;

import android.content.Context;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ImageButton;
import android.widget.HorizontalScrollView;
import android.content.res.ColorStateList;

import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.tabs.TabLayout;
import com.siit.recipeapp.ui.common.DropdownAdapter;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.map.RecipeMapEntry;
import com.siit.recipeapp.data.model.map.RecipeMapFilters;
import com.siit.recipeapp.data.model.map.RecipeMapPlace;
import com.siit.recipeapp.domain.service.RecipeMapService;
import com.siit.recipeapp.data.model.map.RecipeMapCluster;

import java.util.ArrayList;
import java.util.List;

final class RecipeMapControls {

    private final View root;
    private final Context context;
    private final RecipeMapService mapService;
    private final RecipeMapFilters filters;
    private final Runnable onChanged;

    private final MaterialAutoCompleteTextView locationField;
    private final TextInputLayout locationInput;
    private final LinearLayout groups;
    private final HorizontalScrollView groupScroll;

    RecipeMapControls(
            View root,
            RecipeMapService data,
            RecipeMapFilters filters,
            Runnable onChanged) {

        this.root = root;
        this.context = root.getContext();
        this.mapService = data;
        this.filters = filters;
        this.onChanged = onChanged;

        locationField = root.findViewById(
                R.id.edit_map_location);

        locationInput = root.findViewById(
                R.id.input_map_location);

        groups = root.findViewById(
                R.id.layout_map_groups);
        groupScroll = root.findViewById(
                R.id.scroll_map_groups
        );

        setupSource();
        setupSearch();
    }

    private void setupSource() {

        TabLayout tabs = root.findViewById(
                R.id.tabs_map_source
        );

        String[] sources = context.getResources()
                .getStringArray(R.array.map_sources);

        for (String label : sources) {
            tabs.addTab(
                    tabs.newTab().setText(label)
            );
        }

        TabLayout.Tab selected = tabs.getTabAt(filters.source);

        if (selected != null) {
            selected.select();
        }

        tabs.addOnTabSelectedListener(
                new TabLayout.OnTabSelectedListener() {

                    @Override
                    public void onTabSelected(TabLayout.Tab tab) {

                        int position = tab.getPosition();

                        if (filters.source == position) {
                            return;
                        }

                        filters.source = position;
                        filters.clearLocation();

                        onChanged.run();
                    }

                    @Override
                    public void onTabUnselected(TabLayout.Tab tab) {
                    }

                    @Override
                    public void onTabReselected(TabLayout.Tab tab) {
                    }
                }
        );
    }

    private void setupSearch() {
        locationInput.setEndIconOnClickListener(
                v -> findLocation());

        locationField.setOnItemClickListener(
                (parent, selected, position, id) -> findLocation());

        locationField.setOnEditorActionListener(
                (field, action, event) -> {

                    if (action == EditorInfo.IME_ACTION_SEARCH) {
                        findLocation();
                        return true;
                    }

                    return false;
                });
    }

    private void findLocation() {
        String query = locationField.getText()
                .toString().trim();

        if (query.isEmpty()) {
            filters.country = "";
            filters.region = "";
        } else {
            RecipeMapPlace place = mapService.findPlace(
                    filters.source, query);

            if (place == null) {
                locationInput.setError(context.getString(
                        R.string.map_location_not_found));
                return;
            }

            filters.country = place.country;
            filters.region = place.region;
        }

        locationField.dismissDropDown();

        InputMethodManager keyboard =
                (InputMethodManager) context.getSystemService(
                        Context.INPUT_METHOD_SERVICE);

        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(
                    locationField.getWindowToken(), 0);
        }

        locationField.clearFocus();
        onChanged.run();
    }

    void refresh() {
        groupScroll.scrollTo(0, 0);
        List<String> suggestions = new ArrayList<>();

        for (RecipeMapPlace place : mapService.places(filters.source)) {
            suggestions.add(place.label());
        }

        locationField.setAdapter(
                new DropdownAdapter<>(
                        context,
                        suggestions,
                        true
                )
        );

        String selected = new RecipeMapPlace(
                filters.country,
                filters.region
        ).label();

        locationField.setText(selected, false);
        locationInput.setError(null);

        List<String> path = new ArrayList<>();

        path.add(context.getString(R.string.map_world));

        if (!filters.country.isEmpty()) {
            path.add(filters.country);
        }

        if (!filters.region.isEmpty()) {
            path.add(filters.region);
        }

        text(R.id.tv_map_path).setText(
                String.join(" › ", path)
        );

        int active = filters.count();

        MaterialToolbar toolbar = root.findViewById(
                R.id.toolbar_recipe_map
        );

        toolbar.setSubtitle(
                active == 0
                        ? context.getString(R.string.map_subtitle)
                        : context.getString(
                        R.string.map_active_filters,
                        active
                )
        );

        ImageButton filterButton = root.findViewById(
                R.id.btn_map_filters
        );

        filterButton.setColorFilter(
                color(active == 0
                        ? R.color.app_text
                        : R.color.app_primary)
        );

        filterButton.setContentDescription(
                active == 0
                        ? context.getString(R.string.map_filters)
                        : context.getString(
                        R.string.map_filters_count,
                        active
                )
        );

        root.findViewById(R.id.btn_map_up)
                .setVisibility(canGoUp()
                        ? View.VISIBLE
                        : View.GONE);
    }

    private void showMapStatus(int resource) {

        View statusCard = root.findViewById(
                R.id.card_map_status
        );

        View progress = root.findViewById(
                R.id.progress_map
        );

        View icon = root.findViewById(
                R.id.iv_map_status
        );

        boolean loading = resource == R.string.map_loading
                || resource == R.string.map_loading_ratings;

        progress.setVisibility(loading
                ? View.VISIBLE
                : View.GONE);

        if (resource == 0) {
            statusCard.setVisibility(View.GONE);
            return;
        }

        icon.setVisibility(loading
                ? View.GONE
                : View.VISIBLE);

        text(R.id.tv_map_empty).setText(resource);

        statusCard.setVisibility(View.VISIBLE);
    }

    void showLocating() {

        root.findViewById(R.id.progress_map)
                .setVisibility(View.VISIBLE);

        TextView hint = text(R.id.tv_map_hint);

        hint.setVisibility(View.VISIBLE);
        hint.setText(R.string.map_locating);
    }

    void showMessage(int resource) {

        groups.removeAllViews();

        groupScroll.setVisibility(View.GONE);

        text(R.id.tv_map_count).setText("");

        text(R.id.tv_map_hint)
                .setVisibility(View.GONE);

        text(R.id.tv_map_recipes_heading)
                .setVisibility(View.GONE);

        showMapStatus(resource);
    }

    void showResults(
            List<RecipeMapEntry> entries,
            List<RecipeMapCluster> clusters,
            boolean showCards,
            RecipeMapCluster.Level level) {

        groups.removeAllViews();
        groupScroll.setVisibility(View.GONE);

        text(R.id.tv_map_count).setText(
                recipeCount(entries.size())
        );

        showMapStatus(entries.isEmpty()
                ? R.string.map_empty
                : 0);

        text(R.id.tv_map_recipes_heading)
                .setVisibility(showCards
                        ? View.VISIBLE
                        : View.GONE);

        TextView hint = text(R.id.tv_map_hint);

        if (entries.isEmpty()) {
            hint.setVisibility(View.GONE);
            return;
        }

        hint.setVisibility(View.VISIBLE);

        int coordinates = 0;

        for (RecipeMapEntry entry : entries) {
            if (entry.hasCoordinates(filters.source)) {
                coordinates++;
            }
        }

        boolean hasGroups = false;

        for (RecipeMapCluster cluster : clusters) {

            if (cluster.isRecipe()) {
                continue;
            }

            hasGroups = true;

            addGroup(
                    context.getString(
                            R.string.map_group,
                            level == RecipeMapCluster.Level.REGION
                                    && !filters.hasCountry()
                                    ? cluster.getPlace().label()
                                    : cluster.getLabel(),
                            recipeCount(cluster.getCount())
                    ),
                    () -> selectCluster(cluster)
            );
        }

        groupScroll.setVisibility(
                hasGroups ? View.VISIBLE : View.GONE
        );

        if (coordinates == 0) {
            hint.setText(R.string.map_no_coordinates);
        } else if (level == RecipeMapCluster.Level.RECIPE && !showCards) {
            hint.setText(R.string.map_no_recipes_in_view);
        } else if (coordinates < entries.size()) {
            hint.setText(R.string.map_partial_coordinates);
        } else if (!hasGroups) {
            hint.setText(R.string.map_choose_recipe);
        } else if (level == RecipeMapCluster.Level.COUNTRY) {
            hint.setText(R.string.map_choose_country);
        } else {
            hint.setText(R.string.map_choose_region);
        }
    }

    void selectCluster(RecipeMapCluster cluster) {
        if (cluster.isRecipe()) {
            return;
        }

        RecipeMapPlace place = cluster.getPlace();

        filters.country = place.country;
        filters.region = place.region;

        onChanged.run();
    }

    private void addGroup(String label, Runnable action) {

        MaterialButton button = new MaterialButton(context);

        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setMinWidth(0);
        button.setMinHeight(dp(48));

        button.setTextColor(color(R.color.app_text));

        button.setBackgroundTintList(
                ColorStateList.valueOf(
                        color(R.color.app_surface)
                )
        );

        button.setStrokeColor(
                ColorStateList.valueOf(
                        color(R.color.app_outline)
                )
        );

        button.setStrokeWidth(dp(1));
        button.setCornerRadius(dp(24));
        button.setElevation(0f);

        button.setIconResource(R.drawable.ic_recipe_map);

        button.setIconSize(dp(18));
        button.setIconPadding(dp(6));

        button.setIconTint(
                ColorStateList.valueOf(
                        color(R.color.app_primary)
                )
        );

        button.setPaddingRelative(
                dp(14),
                dp(4),
                dp(14),
                dp(4)
        );

        button.setOnClickListener(v -> action.run());

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        if (groups.getChildCount() > 0) {
            params.setMarginStart(dp(8));
        }

        groups.addView(button, params);
    }

    boolean canGoUp() {
        return !filters.country.isEmpty()
                || !filters.region.isEmpty();
    }

    void goUp() {
        if (!filters.region.isEmpty()) {
            filters.region = "";
        } else {
            filters.country = "";
        }

        onChanged.run();
    }

    void clearFilters() {
        filters.clear();
        onChanged.run();
    }

    String recipeCount(int count) {
        return context.getResources().getQuantityString(
                R.plurals.map_recipe_count,
                count,
                count
        );
    }

    private TextView text(int id) {
        return root.findViewById(id);
    }

    private int color(int id) {
        return ContextCompat.getColor(context, id);
    }

    private int dp(int value) {
        return Math.round(
                value * context.getResources()
                        .getDisplayMetrics().density
        );
    }
}