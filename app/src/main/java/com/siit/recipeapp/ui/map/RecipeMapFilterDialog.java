package com.siit.recipeapp.ui.map;

import android.content.Context;
import android.view.View;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import android.view.LayoutInflater;
import com.siit.recipeapp.ui.common.DropdownAdapter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.map.RecipeMapFilters;
import com.siit.recipeapp.data.model.map.RecipeMapPlace;
import com.siit.recipeapp.domain.service.RecipeMapService;

import java.util.ArrayList;
import java.util.List;

final class RecipeMapFilterDialog {

    private final Context context;
    private final RecipeMapService mapService;

    private AlertDialog dialog;

    RecipeMapFilterDialog(Context context, RecipeMapService mapService) {
        this.context = context;
        this.mapService = mapService;
    }

    void show(
            RecipeMapFilters filters,
            boolean canReadRatings,
            Runnable onApply,
            Runnable onClear) {

        if (dialog != null && dialog.isShowing()) {
            return;
        }

        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), 0, dp(24), dp(16));

        ScrollView scroll = new ScrollView(context);

        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(true);

        scroll.addView(form);

        List<String> dishes = mapService.types(true);
        List<String> meals = mapService.types(false);

        Spinner dish = addChoice(
                form,
                R.string.search_dish,
                typeLabels(dishes),
                index(dishes, filters.dish)
        );

        Spinner meal = addChoice(
                form,
                R.string.search_meal,
                typeLabels(meals),
                index(meals, filters.meal)
        );

        List<String> countries = new ArrayList<>();
        countries.add("");
        countries.addAll(mapService.countries(filters.source));

        Spinner country = addChoice(
                form,
                R.string.map_country,
                typeLabels(countries),
                index(countries, filters.country)
        );

        Spinner region = addChoice(
                form,
                R.string.map_region,
                List.of(context.getString(R.string.map_any)),
                0
        );

        List<RecipeMapPlace> regions = new ArrayList<>();

        updateRegions(
                region,
                regions,
                filters.source,
                countries.get(country.getSelectedItemPosition()),
                filters.region
        );

        int[] lastCountry = {country.getSelectedItemPosition()};

        country.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        if (position == lastCountry[0]) {
                            return;
                        }

                        lastCountry[0] = position;

                        updateRegions(
                                region,
                                regions,
                                filters.source,
                                countries.get(position),
                                ""
                        );
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                });

        List<Integer> times = List.of(
                0, 15, 30, 45, 60, 90, 120
        );

        List<String> timeLabels = new ArrayList<>();

        for (int minutes : times) {
            timeLabels.add(minutes == 0
                    ? context.getString(R.string.map_any)
                    : context.getString(
                    R.string.map_time_option, minutes));
        }

        Spinner time = addChoice(
                form,
                R.string.map_max_time,
                timeLabels,
                index(times, filters.maxMinutes)
        );

        List<Double> ratings = List.of(
                0.0, 3.0, 3.5, 4.0, 4.5, 5.0
        );

        List<String> ratingLabels = new ArrayList<>();

        for (double value : ratings) {
            ratingLabels.add(value == 0
                    ? context.getString(R.string.map_any)
                    : context.getString(
                    R.string.map_rating_option, value));
        }

        Spinner rating = addChoice(
                form,
                R.string.map_min_rating,
                ratingLabels,
                canReadRatings
                        ? index(ratings, filters.minRating)
                        : 0
        );

        rating.setEnabled(canReadRatings);

        rating.setAlpha(canReadRatings ? 1.0f : 0.55f);

        if (!canReadRatings) {
            TextView hint = new TextView(context);
            hint.setText(R.string.map_ratings_sign_in);
            hint.setTextSize(12);
            hint.setTextColor(ContextCompat.getColor(
                    context,
                    R.color.app_text_secondary
            ));

            form.addView(hint);
        }

        dialog = new MaterialAlertDialogBuilder(context, R.style.AppDialogTheme)
                .setTitle(R.string.map_filters)
                .setView(scroll)
                .setNegativeButton(R.string.map_cancel, null)
                .setNeutralButton(
                        R.string.map_clear,
                        (ignored, which) -> onClear.run()
                )
                .setPositiveButton(
                        R.string.map_apply,
                        (ignored, which) -> {

                            filters.dish = dishes.get(
                                    dish.getSelectedItemPosition());

                            filters.meal = meals.get(
                                    meal.getSelectedItemPosition());

                            filters.country = countries.get(
                                    country.getSelectedItemPosition());

                            RecipeMapPlace selectedRegion = regions.get(
                                    region.getSelectedItemPosition());

                            filters.region = selectedRegion.region;

                            if (!selectedRegion.region.isEmpty()) {
                                filters.country = selectedRegion.country;
                            }

                            filters.maxMinutes = times.get(
                                    time.getSelectedItemPosition());

                            filters.minRating = canReadRatings
                                    ? ratings.get(
                                    rating.getSelectedItemPosition())
                                    : 0.0;

                            onApply.run();
                        })
                .create();

        dialog.setOnDismissListener(ignored -> dialog = null);
        dialog.show();
    }

    private void updateRegions(
            Spinner spinner,
            List<RecipeMapPlace> options,
            int source,
            String country,
            String selectedRegion) {

        options.clear();
        options.add(new RecipeMapPlace("", ""));
        options.addAll(mapService.regions(source, country));

        List<String> labels = new ArrayList<>();

        int selection = 0;

        for (int i = 0; i < options.size(); i++) {
            RecipeMapPlace place = options.get(i);

            labels.add(i == 0
                    ? context.getString(R.string.map_any)
                    : place.label());

            if (i > 0
                    && place.country.equalsIgnoreCase(country)
                    && place.region.equalsIgnoreCase(selectedRegion)) {
                selection = i;
            }
        }

        configureSpinner(spinner, labels, selection);
    }

    private Spinner addChoice(
            LinearLayout form,
            int labelResource,
            List<String> labels,
            int selection) {

        View field = LayoutInflater.from(context)
                .inflate(
                        R.layout.item_map_filter,
                        form,
                        false
                );

        TextView label = field.findViewById(
                R.id.tv_map_filter_label
        );

        Spinner spinner = field.findViewById(
                R.id.spinner_map_filter
        );

        spinner.setId(View.generateViewId());

        label.setText(labelResource);
        label.setLabelFor(spinner.getId());

        spinner.setPrompt(
                context.getString(labelResource)
        );

        configureSpinner(
                spinner,
                labels,
                selection
        );

        form.addView(field);

        return spinner;
    }

    private void configureSpinner(
            Spinner spinner,
            List<String> labels,
            int selection) {

        DropdownAdapter<String> adapter =
                new DropdownAdapter<>(
                        context,
                        labels
                );

        spinner.setAdapter(adapter);
        spinner.setSelection(selection);
    }

    private List<String> typeLabels(List<String> values) {
        List<String> labels = new ArrayList<>(values);

        if (!labels.isEmpty()) {
            labels.set(0, context.getString(R.string.map_any));
        }

        return labels;
    }

    private int index(List<?> values, Object selected) {
        return Math.max(0, values.indexOf(selected));
    }

    private int dp(int value) {
        return Math.round(
                value * context.getResources()
                        .getDisplayMetrics().density
        );
    }

    void dismiss() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }
}