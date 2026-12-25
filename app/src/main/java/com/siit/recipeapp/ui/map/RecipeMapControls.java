package com.siit.recipeapp.ui.map;

import android.content.Context;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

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

        setupSource();
        setupSearch();
    }

    private void setupSource() {
        Spinner source = root.findViewById(
                R.id.spinner_map_source);

        ArrayAdapter<CharSequence> adapter =
                ArrayAdapter.createFromResource(
                        context,
                        R.array.map_sources,
                        android.R.layout.simple_spinner_item
                );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        source.setAdapter(adapter);
        source.setSelection(filters.source);

        source.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        if (filters.source == position) {
                            return;
                        }
                        filters.source = position;
                        filters.clearLocation();
                        onChanged.run();
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                });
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
        List<String> suggestions = new ArrayList<>();

        for (RecipeMapPlace place : mapService.places(filters.source)) {
            suggestions.add(place.label());
        }

        locationField.setAdapter(new ArrayAdapter<>(
                context,
                android.R.layout.simple_dropdown_item_1line,
                suggestions
        ));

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
                String.join(" › ", path));

        int active = filters.count();

        MaterialButton filterButton = root.findViewById(
                R.id.btn_map_filters);

        filterButton.setText(active == 0
                ? context.getString(R.string.map_filters)
                : context.getString(
                R.string.map_filters_count, active));

        root.findViewById(R.id.btn_map_clear)
                .setEnabled(active > 0);

        root.findViewById(R.id.btn_map_up)
                .setVisibility(canGoUp()
                        ? View.VISIBLE
                        : View.GONE);
    }

    void showLocating() {
        TextView hint = text(R.id.tv_map_hint);

        hint.setVisibility(View.VISIBLE);
        hint.setText(R.string.map_locating);
    }

    void showMessage(int resource) {
        groups.removeAllViews();

        text(R.id.tv_map_count).setText("");
        text(R.id.tv_map_hint).setVisibility(View.GONE);

        TextView message = text(R.id.tv_map_empty);

        message.setText(resource);
        message.setVisibility(View.VISIBLE);

        text(R.id.tv_map_recipes_heading)
                .setVisibility(View.GONE);
    }

    void showResults(
            List<RecipeMapEntry> entries,
            List<RecipeMapCluster> clusters,
            boolean showCards,
            RecipeMapCluster.Level level) {

        groups.removeAllViews();

        text(R.id.tv_map_count).setText(
                recipeCount(entries.size())
        );

        TextView empty = text(R.id.tv_map_empty);

        empty.setText(R.string.map_empty);

        empty.setVisibility(entries.isEmpty()
                ? View.VISIBLE
                : View.GONE);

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
        button.setTextColor(color(R.color.app_text));
        button.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                        color(R.color.app_surface)));

        button.setStrokeColor(
                android.content.res.ColorStateList.valueOf(
                        color(R.color.app_outline)));

        button.setStrokeWidth(dp(1));
        button.setCornerRadius(dp(24));
        button.setMinHeight(dp(48));

        button.setIconResource(R.drawable.ic_recipe_map);

        button.setIconTint(
                android.content.res.ColorStateList.valueOf(
                        color(R.color.app_primary)));

        button.setOnClickListener(v -> action.run());

        groups.addView(
                button,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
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