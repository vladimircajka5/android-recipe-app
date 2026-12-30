package com.siit.recipeapp.ui.search;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability;
import com.siit.recipeapp.ui.pantry.PantryFragment;
import com.siit.recipeapp.ui.search.RecipeSearchIngredientsViewModel.State;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

// S2 Prikazuje izbor namirnica iz kataloga ili ostave
public final class RecipeSearchIngredientsFragment extends Fragment {
    private RecipeSearchIngredientsViewModel viewModel;

    public RecipeSearchIngredientsFragment() {
        super(R.layout.fragment_recipe_search_ingredients);
    }

    static RecipeSearchIngredientsFragment newInstance(Bundle filter, boolean startInPantry) {
        RecipeSearchIngredientsFragment fragment = new RecipeSearchIngredientsFragment();
        Bundle args = new Bundle();
        args.putBundle(RecipeSearchIngredientsViewModel.FILTER, filter);
        args.putBoolean(RecipeSearchIngredientsViewModel.START_IN_PANTRY, startInPantry);
        fragment.setArguments(args);
        return fragment;
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        viewModel = new ViewModelProvider(this).get(RecipeSearchIngredientsViewModel.class);
        setupToolbar(root);
        setupFields(root);
        root.findViewById(R.id.search_ingredients_apply).setOnClickListener(view -> apply(root));
        root.findViewById(R.id.search_ingredients_edit_pantry).setOnClickListener(view ->
                ((MainActivity) requireActivity()).openProtectedFragment(new PantryFragment()));
        root.findViewById(R.id.search_ingredients_sign_in).setOnClickListener(view ->
                ((MainActivity) requireActivity()).requireVerifiedSession());
        root.findViewById(R.id.search_ingredients_select_all).setOnClickListener(view -> viewModel.selectAllPantry());
        root.findViewById(R.id.search_ingredients_retry).setOnClickListener(view -> viewModel.retryCatalog());
        viewModel.state().observe(getViewLifecycleOwner(), picker -> render(root, picker));
    }

    @Override
    public void onStart() {
        super.onStart();
        viewModel.start();
    }

    @Override
    public void onStop() {
        viewModel.stop();
        super.onStop();
    }

    // ===== Povezivanje kontrola =====

    private void setupToolbar(View root) {
        MaterialToolbar toolbar = root.findViewById(R.id.search_ingredients_toolbar);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        View resetAction = toolbar.getMenu().findItem(R.id.recipe_search_reset).getActionView();
        resetAction.findViewById(R.id.recipe_search_reset_button)
                .setOnClickListener(view -> publish(new Bundle()));
    }

    private void setupFields(View root) {
        EditText max = root.findViewById(R.id.search_ingredients_max_missing);
        max.setText(viewModel.maximumMissingText());
        onTextChanged(max, viewModel::setMaximumMissingText);

        Spinner source = root.findViewById(R.id.search_ingredients_source);
        ArrayAdapter<String> choices = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item,
                List.of(getString(R.string.search_ingredients_manual), getString(R.string.search_ingredients_pantry)));
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        source.setAdapter(choices);
        source.setSelection(viewModel.currentState().pantryMode ? 1 : 0);
        source.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                viewModel.setPantryMode(position == 1);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        EditText query = root.findViewById(R.id.search_ingredients_query);
        onTextChanged(query, text -> render(root, viewModel.currentState()));
    }

    private static void onTextChanged(EditText field, Consumer<String> onChange) {
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                onChange.accept(text.toString());
            }

            @Override
            public void afterTextChanged(Editable text) { }
        });
    }

    // ===== Prikaz namirnica =====

    private void render(View root, State picker) {
        boolean signedInPantry = picker.pantryMode && picker.hasPantryOwner;
        boolean signInNeeded = picker.pantryMode && !picker.hasPantryOwner;
        root.findViewById(R.id.search_ingredients_pantry_actions).setVisibility(signedInPantry ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.search_ingredients_sign_in).setVisibility(signInNeeded ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.search_ingredients_query_layout).setVisibility(signInNeeded ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.search_ingredients_retry).setVisibility(picker.catalogFailed ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.search_ingredients_select_all).setEnabled(signedInPantry && picker.canApply);

        root.findViewById(R.id.search_ingredients_apply).setEnabled(picker.canApply);
        root.findViewById(R.id.search_ingredients_selected).setVisibility(signInNeeded ? View.GONE : View.VISIBLE);
        updateSelectedCount(root);

        LinearLayout rows = root.findViewById(R.id.search_ingredients_choices);
        rows.removeAllViews();
        TextView status = root.findViewById(R.id.search_ingredients_status);
        status.setVisibility(View.VISIBLE);
        if (signInNeeded) {
            status.setText(R.string.search_pantry_sign_in_message);
        } else if (picker.catalogFailed) {
            status.setText(R.string.search_ingredients_load_failed);
        } else if (!picker.canApply) {
            status.setText(R.string.search_ingredients_loading);
        } else {
            EditText query = root.findViewById(R.id.search_ingredients_query);
            String needle = query.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (picker.pantryMode) {
                showPantryRows(root, rows, needle, picker);
            } else {
                showCatalogRows(root, rows, needle, picker.ingredients);
            }
            status.setText(picker.pantryMode && picker.pantry.isEmpty() ? R.string.pantry_empty : R.string.search_no_ingredients);
            status.setVisibility(rows.getChildCount() == 0 ? View.VISIBLE : View.GONE);
        }
    }

    private void showCatalogRows(View root, LinearLayout rows, String needle, List<Ingredient> ingredients) {
        for (Ingredient ingredient : ingredients) {
            if (matches(ingredient.getName(), needle)) {
                addRow(root, rows, ingredient.getId(), ingredient.getName(), true);
            }
        }
    }

    private void showPantryRows(View root, LinearLayout rows, String needle, State picker) {
        LocalDate today = LocalDate.now();
        for (PantryItem item : picker.pantry) {
            Ingredient ingredient = picker.ingredientsById.get(item.getIngredientId());
            String name = ingredient == null ? item.getIngredientId() : ingredient.getName();
            String brand = item.getBrand();
            if (brand != null && !brand.isBlank()) {
                name += " · " + brand;
            }
            if (!matches(name, needle)) {
                continue;
            }
            boolean expired = RecipeIngredientAvailability.isExpired(item, today);
            String details = quantityLabel(item, picker.products);
            if (item.getExpirationDate() != null) {
                details += " · " + getString(expired ? R.string.pantry_expired_value : R.string.pantry_expiry_value,
                        item.getExpirationDate());
            }
            addRow(root, rows, item.getId(), name + "\n" + details, !expired);
        }
    }

    private String quantityLabel(PantryItem item, Map<String, Product> products) {
        if (item.getQuantity() == null) {
            return getString(R.string.search_quantity_unknown);
        }
        NumberFormat format = NumberFormat.getNumberInstance();
        String quantity = format.format(item.getQuantity());
        if (item.getProductId() == null) {
            return quantity + " " + item.getUnitId();
        }
        Product product = products.get(item.getProductId());
        if (product == null || product.getPackageQuantity() == null) {
            return getString(R.string.pantry_package_count, quantity) + " · " + getString(R.string.search_quantity_unknown);
        }
        return getString(R.string.pantry_package_amount, quantity,
                format.format(product.getPackageQuantity()), product.getUnitId());
    }

    private void addRow(View root, LinearLayout rows, String id, String label, boolean enabled) {
        MaterialCheckBox row = new MaterialCheckBox(requireContext());
        row.setText(label);
        row.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        row.setEnabled(enabled);
        row.setChecked(enabled && viewModel.isSelected(id));
        row.setOnCheckedChangeListener((button, checked) -> {
            viewModel.setSelected(id, checked);
            updateSelectedCount(root);
        });
        rows.addView(row, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void updateSelectedCount(View root) {
        TextView selected = root.findViewById(R.id.search_ingredients_selected);
        selected.setText(getString(R.string.search_selected_ingredients, viewModel.selectedCount()));
    }

    private static boolean matches(String name, String needle) {
        return name.toLowerCase(Locale.ROOT).contains(needle);
    }

    // ===== Validacija i primena izbora =====

    private void apply(View root) {
        viewModel.refreshPantry();
        if (!viewModel.currentState().canApply) {
            return;
        }
        EditText max = root.findViewById(R.id.search_ingredients_max_missing);
        String text = max.getText().toString().trim();
        int maximum;
        try {
            maximum = text.isEmpty() ? 0 : Integer.parseInt(text);
            if (maximum < 0 || maximum > 999) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException invalid) {
            max.setError(getString(R.string.search_number_error));
            max.requestFocus();
            return;
        }
        publish(viewModel.appliedFilter(maximum));
    }

    private void publish(Bundle filter) {
        getParentFragmentManager().setFragmentResult(RecipeSearchIngredientFilter.RESULT, filter);
        getParentFragmentManager().popBackStack();
    }
}
