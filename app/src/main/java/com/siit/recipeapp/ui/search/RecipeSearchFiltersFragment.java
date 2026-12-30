package com.siit.recipeapp.ui.search;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.firebase.FirebaseApp;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.catalog.DietType;
import com.siit.recipeapp.data.model.catalog.DishType;
import com.siit.recipeapp.data.model.catalog.MealType;
import com.siit.recipeapp.data.model.recipe.PreparationType;
import com.siit.recipeapp.data.repository.CatalogRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseCatalogRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

// S2 Prikazuje filtere i cuva njihove neprimenjene vrednosti
public final class RecipeSearchFiltersFragment extends Fragment {
    static final String RESULT = "recipe_search_filters";
    static final String DRAFT_RESULT = "recipe_search_filters_draft";
    private static final String STATE_DRAFT = "draft";

    private int catalogsPending;
    private boolean catalogFailed;

    public RecipeSearchFiltersFragment() {
        super(R.layout.fragment_recipe_search_filters);
    }

    static RecipeSearchFiltersFragment newInstance(Bundle filters) {
        RecipeSearchFiltersFragment fragment = new RecipeSearchFiltersFragment();
        fragment.setArguments(new Bundle(filters));
        return fragment;
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        MaterialToolbar toolbar = root.findViewById(R.id.recipe_filters_toolbar);
        toolbar.setNavigationOnClickListener(view -> saveDraftAndClose(root));
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(),
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        saveDraftAndClose(root);
                    }
                });
        View resetAction = toolbar.getMenu().findItem(R.id.recipe_search_reset).getActionView();
        resetAction.findViewById(R.id.recipe_search_reset_button)
                .setOnClickListener(view -> publish(new Bundle()));

        Bundle draft = state == null ? requireArguments() : state.getBundle(STATE_DRAFT);
        if (draft == null) {
            draft = requireArguments();
        }
        restoreFields(root, draft);
        loadCatalogs(root);

        root.findViewById(R.id.recipe_filters_apply).setOnClickListener(view -> applyFilters(root));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        View root = getView();
        if (root != null) {
            state.putBundle(STATE_DRAFT, readDraft(root));
        }
        super.onSaveInstanceState(state);
    }

    // ===== Obnavljanje unosa =====

    private void restoreFields(View root, Bundle draft) {
        setChoices(root, R.id.recipe_filter_dish, List.of(), draft.getString(RecipeSearchFilters.DISH));
        setChoices(root, R.id.recipe_filter_diet, List.of(), draft.getString(RecipeSearchFilters.DIET));
        setChoices(root, R.id.recipe_filter_meal, List.of(), draft.getString(RecipeSearchFilters.MEAL));

        List<Choice> methods = new ArrayList<>();
        for (PreparationType method : PreparationType.values()) {
            methods.add(new Choice(method.name(), preparationLabel(method)));
        }
        setChoices(root, R.id.recipe_filter_method, methods, draft.getString(RecipeSearchFilters.METHOD));

        List<String> units = List.of(getString(R.string.search_minutes), getString(R.string.search_hours));
        setSpinner(root, R.id.recipe_filter_min_unit, units, draft.getInt(RecipeSearchFilters.MIN_UNIT));
        setSpinner(root, R.id.recipe_filter_max_unit, units, draft.getInt(RecipeSearchFilters.MAX_UNIT));
        field(root, R.id.recipe_filter_min_time).setText(draft.getString(RecipeSearchFilters.MIN_TIME, ""));
        field(root, R.id.recipe_filter_max_time).setText(draft.getString(RecipeSearchFilters.MAX_TIME, ""));

        ArrayList<String> excluded = draft.getStringArrayList(RecipeSearchFilters.ALLERGENS);
        showAllergens(root, List.of(), excluded == null ? List.of() : excluded);
    }

    private String preparationLabel(PreparationType method) {
        switch (method) {
            case BOILING:
                return getString(R.string.search_method_boiling);
            case BAKING:
                return getString(R.string.search_method_baking);
            case FRYING:
                return getString(R.string.search_method_frying);
            case STEWING:
                return getString(R.string.search_method_stewing);
            case GRILLING:
                return getString(R.string.search_method_grilling);
            case BREADING_AND_FRYING:
                return getString(R.string.search_method_breading);
            case STEAMING:
                return getString(R.string.search_method_steaming);
            case NO_HEAT:
                return getString(R.string.search_method_no_heat);
            case OTHER:
                return getString(R.string.search_method_other);
        }
        throw new IllegalArgumentException("Unknown preparation method");
    }

    // ===== Ucitavanje i prikaz kataloga =====

    private void loadCatalogs(View root) {
        catalogFailed = FirebaseApp.getApps(requireContext()).isEmpty();
        catalogsPending = catalogFailed ? 0 : 4;
        updateCatalogStatus(root);
        if (catalogFailed) {
            return;
        }

        CatalogRepository catalog = FirebaseCatalogRepository.forSearch();
        this.<DishType>loadChoices(root, R.id.recipe_filter_dish, catalog::getDishTypes,
                dish -> new Choice(dish.getId(), dish.getName()));
        this.<DietType>loadChoices(root, R.id.recipe_filter_diet, catalog::getDietTypes,
                diet -> new Choice(diet.getId(), diet.getName()));
        this.<MealType>loadChoices(root, R.id.recipe_filter_meal, catalog::getMealTypes,
                meal -> new Choice(meal.getId(), meal.getName()));
        catalog.getAllergens(catalogCallback(root, (List<Allergen> allergens) ->
                showAllergens(root, allergens, excludedAllergens(root))));
    }

    private <T> void loadChoices(View root, int viewId, Consumer<CatalogRepository.Callback<List<T>>> load,
                                 Function<T, Choice> toChoice) {
        load.accept(catalogCallback(root, values -> {
            List<Choice> choices = new ArrayList<>();
            for (T value : values) {
                choices.add(toChoice.apply(value));
            }
            setChoices(root, viewId, choices, selectedChoice(root, viewId));
        }));
    }

    private <T> CatalogRepository.Callback<List<T>> catalogCallback(View root, Consumer<List<T>> render) {
        return new CatalogRepository.Callback<List<T>>() {
            @Override
            public void onSuccess(List<T> results) {
                if (getView() == root) {
                    render.accept(results);
                    catalogFinished(root, false);
                }
            }

            @Override
            public void onError(Exception error) {
                if (getView() == root) {
                    catalogFinished(root, true);
                }
            }
        };
    }

    private void catalogFinished(View root, boolean failed) {
        catalogsPending--;
        catalogFailed |= failed;
        updateCatalogStatus(root);
    }

    private void updateCatalogStatus(View root) {
        TextView notice = root.findViewById(R.id.recipe_filters_catalog_status);
        if (catalogsPending > 0) {
            notice.setText(R.string.search_filters_loading);
            notice.setVisibility(View.VISIBLE);
        } else if (catalogFailed) {
            notice.setText(R.string.search_filters_load_failed);
            notice.setVisibility(View.VISIBLE);
        } else {
            notice.setVisibility(View.GONE);
        }
    }

    private void setChoices(View root, int viewId, List<Choice> choices, @Nullable String selectedId) {
        List<Choice> options = new ArrayList<>();
        options.add(new Choice(null, getString(R.string.search_any)));
        options.addAll(choices);

        int position = 0;
        if (selectedId != null) {
            for (int index = 1; index < options.size(); index++) {
                if (selectedId.equals(options.get(index).id)) {
                    position = index;
                    break;
                }
            }
            if (position == 0) {
                position = options.size();
                options.add(new Choice(selectedId, selectedId));
            }
        }
        setSpinner(root, viewId, options, position);
    }

    private static <T> void setSpinner(View root, int viewId, List<T> options, int position) {
        Spinner spinner = root.findViewById(viewId);
        spinner.setSaveEnabled(false);
        ArrayAdapter<T> adapter = new ArrayAdapter<>(root.getContext(), android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(position);
    }

    private void showAllergens(View root, List<Allergen> allergens, List<String> excluded) {
        LinearLayout list = root.findViewById(R.id.recipe_filter_allergens);
        list.removeAllViews();
        List<String> missing = new ArrayList<>(excluded);
        for (Allergen allergen : allergens) {
            addAllergen(list, allergen.getId(), allergen.getName(), excluded.contains(allergen.getId()));
            missing.remove(allergen.getId());
        }
        for (String id : missing) {
            addAllergen(list, id, id, true);
        }
    }

    private void addAllergen(LinearLayout list, String id, String name, boolean checked) {
        MaterialCheckBox box = new MaterialCheckBox(list.getContext());
        box.setText(name);
        box.setTag(id);
        box.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        box.setChecked(checked);
        list.addView(box);
    }

    private static ArrayList<String> excludedAllergens(View root) {
        LinearLayout list = root.findViewById(R.id.recipe_filter_allergens);
        ArrayList<String> selected = new ArrayList<>();
        for (int index = 0; index < list.getChildCount(); index++) {
            MaterialCheckBox box = (MaterialCheckBox) list.getChildAt(index);
            if (box.isChecked()) {
                selected.add((String) box.getTag());
            }
        }
        return selected;
    }

    // ===== Validacija i vracanje filtera =====

    private void applyFilters(View root) {
        Bundle draft = readDraft(root);
        EditText minField = field(root, R.id.recipe_filter_min_time);
        EditText maxField = field(root, R.id.recipe_filter_max_time);
        Integer min = readTime(minField);
        Integer max = readTime(maxField);
        if (minField.getError() != null || maxField.getError() != null) {
            return;
        }

        if (min != null && max != null
                && RecipeSearchFilters.toMinutes(min, draft.getInt(RecipeSearchFilters.MIN_UNIT))
                    > RecipeSearchFilters.toMinutes(max, draft.getInt(RecipeSearchFilters.MAX_UNIT))) {
            maxField.setError(getString(R.string.search_time_range_error));
            maxField.requestFocus();
            return;
        }
        publish(draft);
    }

    @Nullable
    private Integer readTime(EditText field) {
        field.setError(null);
        String value = field.getText().toString().trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            int number = Integer.parseInt(value);
            if (number >= 0 && number <= 999) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Neispravan broj i broj van opsega prikazuju istu poruku
        }
        field.setError(getString(R.string.search_number_error));
        field.requestFocus();
        return null;
    }

    private static Bundle readDraft(View root) {
        Bundle values = new Bundle();
        values.putString(RecipeSearchFilters.DISH, selectedChoice(root, R.id.recipe_filter_dish));
        values.putString(RecipeSearchFilters.DIET, selectedChoice(root, R.id.recipe_filter_diet));
        values.putString(RecipeSearchFilters.MEAL, selectedChoice(root, R.id.recipe_filter_meal));
        values.putString(RecipeSearchFilters.METHOD, selectedChoice(root, R.id.recipe_filter_method));
        values.putInt(RecipeSearchFilters.MIN_UNIT, selection(root, R.id.recipe_filter_min_unit));
        values.putInt(RecipeSearchFilters.MAX_UNIT, selection(root, R.id.recipe_filter_max_unit));
        values.putString(RecipeSearchFilters.MIN_TIME, field(root, R.id.recipe_filter_min_time).getText().toString().trim());
        values.putString(RecipeSearchFilters.MAX_TIME, field(root, R.id.recipe_filter_max_time).getText().toString().trim());
        values.putStringArrayList(RecipeSearchFilters.ALLERGENS, excludedAllergens(root));
        return values;
    }

    private void saveDraftAndClose(View root) {
        getParentFragmentManager().setFragmentResult(DRAFT_RESULT, readDraft(root));
        getParentFragmentManager().popBackStack();
    }

    private void publish(Bundle values) {
        getParentFragmentManager().setFragmentResult(RESULT, values);
        getParentFragmentManager().popBackStack();
    }

    @Nullable
    private static String selectedChoice(View root, int viewId) {
        Spinner spinner = root.findViewById(viewId);
        Choice choice = (Choice) spinner.getSelectedItem();
        return choice == null ? null : choice.id;
    }

    private static int selection(View root, int viewId) {
        Spinner spinner = root.findViewById(viewId);
        return Math.max(0, spinner.getSelectedItemPosition());
    }

    private static EditText field(View root, int viewId) {
        return root.findViewById(viewId);
    }

    private static final class Choice {
        private final String id;
        private final String label;

        Choice(@Nullable String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
