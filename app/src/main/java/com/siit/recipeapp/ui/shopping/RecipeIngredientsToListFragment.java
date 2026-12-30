package com.siit.recipeapp.ui.shopping;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.local.mapper.RecipeDetailsMapper;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.shopping.ShoppingList;
import com.siit.recipeapp.data.model.shopping.ShoppingListStatus;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// S2 Prenosi odabrane sastojke recepta na listu za kupovinu
public final class RecipeIngredientsToListFragment extends Fragment {
    private static final String ARG_RECIPE_NAME = "recipe_name";
    private static final String ARG_SERVINGS = "servings";
    private static final String ARG_INGREDIENTS = "recipe_ingredients";
    private static final String STATE_MODE = "ingredient_mode";
    private static final String STATE_CHECKED = "checked_ingredients";
    private static final String STATE_DESTINATION = "destination_id";

    private ShoppingViewModel viewModel;
    private List<RecipeIngredient> ingredients;
    private List<RecipeIngredient> missingIngredients = List.of();
    private boolean[] checkedIngredients;
    private int ingredientMode = R.id.recipe_shopping_selected;
    private String destinationId;
    private AlertDialog amountDialog;

    public RecipeIngredientsToListFragment() {
        super(R.layout.fragment_recipe_ingredients_to_list);
    }

    public static RecipeIngredientsToListFragment newInstance(String recipeName, int servings,
                                                              List<RecipeIngredient> ingredients) {
        RecipeIngredientsToListFragment fragment = new RecipeIngredientsToListFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_RECIPE_NAME, recipeName);
        arguments.putInt(ARG_SERVINGS, servings);
        arguments.putString(ARG_INGREDIENTS, RecipeDetailsMapper.serializeIngredients(ingredients));
        fragment.setArguments(arguments);
        return fragment;
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        ingredients = RecipeDetailsMapper.deserializeIngredients(requireArguments().getString(ARG_INGREDIENTS, "[]"));
        if (state != null) {
            checkedIngredients = state.getBooleanArray(STATE_CHECKED);
            ingredientMode = state.getInt(STATE_MODE, R.id.recipe_shopping_selected);
            destinationId = state.getString(STATE_DESTINATION);
        }
        if (checkedIngredients == null || checkedIngredients.length != ingredients.size()) {
            checkedIngredients = new boolean[ingredients.size()];
        }
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        viewModel = new ViewModelProvider(requireActivity(), new ShoppingViewModelFactory(requireContext()))
                .get(ShoppingViewModelFactory.key(requireContext()), ShoppingViewModel.class);
        MaterialToolbar toolbar = root.findViewById(R.id.recipe_shopping_toolbar);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());

        TextView title = root.findViewById(R.id.recipe_shopping_name);
        title.setText(requireArguments().getString(ARG_RECIPE_NAME));
        TextView servings = root.findViewById(R.id.recipe_shopping_servings);
        int count = requireArguments().getInt(ARG_SERVINGS);
        servings.setText(getResources().getQuantityString(R.plurals.search_detail_servings, count, count));

        setupIngredientSelection(root);
        setupDestination(root);
        root.findViewById(R.id.recipe_shopping_add).setOnClickListener(view -> addIngredients(root));
    }

    @Override
    public void onResume() {
        super.onResume();
        showIngredientMode(requireView());
        showDestination(requireView());
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        state.putBooleanArray(STATE_CHECKED, checkedIngredients);
        state.putInt(STATE_MODE, ingredientMode);
        state.putString(STATE_DESTINATION, destinationId);
        super.onSaveInstanceState(state);
    }

    @Override
    public void onDestroyView() {
        if (amountDialog != null) {
            amountDialog.dismiss();
            amountDialog = null;
        }
        super.onDestroyView();
    }

    // ===== Izbor sastojaka =====

    private void setupIngredientSelection(View root) {
        LinearLayout choices = root.findViewById(R.id.recipe_shopping_ingredient_choices);
        for (int index = 0; index < ingredients.size(); index++) {
            int position = index;
            MaterialCheckBox choice = new MaterialCheckBox(requireContext());
            choice.setText(ingredientLabel(ingredients.get(position)));
            choice.setChecked(checkedIngredients[position]);
            choice.setOnCheckedChangeListener((button, checked) -> {
                checkedIngredients[position] = checked;
                updateAddButton(root);
            });
            choices.addView(choice);
        }

        RadioGroup modes = root.findViewById(R.id.recipe_shopping_modes);
        modes.check(ingredientMode);
        modes.setOnCheckedChangeListener((group, checkedId) -> {
            ingredientMode = checkedId;
            showIngredientMode(root);
        });
    }

    private void showIngredientMode(View root) {
        boolean selecting = ingredientMode == R.id.recipe_shopping_selected;
        if (ingredientMode == R.id.recipe_shopping_missing) {
            missingIngredients = viewModel.quantitiesToBuy(ingredients);
        }
        List<RecipeIngredient> chosen = chosenIngredients();
        root.findViewById(R.id.recipe_shopping_ingredient_choices).setVisibility(selecting ? View.VISIBLE : View.GONE);
        TextView summary = root.findViewById(R.id.recipe_shopping_all_rows);
        summary.setVisibility(!selecting && !chosen.isEmpty() ? View.VISIBLE : View.GONE);
        if (!selecting) {
            List<String> labels = new ArrayList<>();
            for (RecipeIngredient row : chosen) {
                labels.add(ingredientLabel(row));
            }
            summary.setText(String.join("\n", labels));
        }
        root.findViewById(R.id.recipe_shopping_missing_message).setVisibility(
                ingredientMode == R.id.recipe_shopping_missing && chosen.isEmpty() ? View.VISIBLE : View.GONE);
        updateAddButton(root);
    }

    private List<RecipeIngredient> chosenIngredients() {
        if (ingredientMode == R.id.recipe_shopping_all) {
            return ingredients;
        }
        if (ingredientMode == R.id.recipe_shopping_missing) {
            return missingIngredients;
        }
        List<RecipeIngredient> chosen = new ArrayList<>();
        for (int index = 0; index < checkedIngredients.length; index++) {
            if (checkedIngredients[index]) {
                chosen.add(ingredients.get(index));
            }
        }
        return chosen;
    }

    private String ingredientLabel(RecipeIngredient row) {
        String name = row.getIngredient().getName();
        if (needsAmount(row)) {
            return name;
        }
        NumberFormat format = NumberFormat.getNumberInstance();
        format.setMaximumFractionDigits(6);
        return getString(R.string.search_detail_ingredient, name,
                format.format(row.getQuantity()) + " " + row.getUnit().getAbbreviation());
    }

    // ===== Izbor liste =====

    private void setupDestination(View root) {
        root.findViewById(R.id.recipe_shopping_choose_list).setOnClickListener(view ->
                getParentFragmentManager().beginTransaction()
                        .setReorderingAllowed(true)
                        .replace(R.id.fragment_container, ShoppingListsFragment.newPicker())
                        .addToBackStack(null)
                        .commit());
        getParentFragmentManager().setFragmentResultListener(ShoppingListsFragment.PICK_RESULT,
                getViewLifecycleOwner(), (key, result) -> {
                    destinationId = result.getString(ShoppingListsFragment.PICKED_LIST_ID);
                    showDestination(root);
                });
    }

    private void showDestination(View root) {
        ShoppingList list = destinationId == null ? null : viewModel.findList(destinationId);
        if (list == null || list.getStatus() != ShoppingListStatus.ACTIVE) {
            destinationId = null;
        }
        TextView destination = root.findViewById(R.id.recipe_shopping_destination);
        MaterialButton button = root.findViewById(R.id.recipe_shopping_choose_list);
        destination.setText(destinationId == null ? getString(R.string.recipe_shopping_no_list) : list.getName());
        button.setText(destinationId == null ? R.string.recipe_shopping_choose_list : R.string.recipe_shopping_change_list);
        updateAddButton(root);
    }

    private void updateAddButton(View root) {
        root.findViewById(R.id.recipe_shopping_add)
                .setEnabled(destinationId != null && !chosenIngredients().isEmpty());
    }

    // ===== Dopuna kolicina i cuvanje =====

    private void addIngredients(View root) {
        showDestination(root);
        showIngredientMode(root);
        List<RecipeIngredient> chosen = chosenIngredients();
        if (destinationId == null || chosen.isEmpty() || amountDialog != null) {
            return;
        }
        if (chosen.stream().anyMatch(RecipeIngredientsToListFragment::needsAmount)) {
            askForAmounts(chosen);
        } else {
            saveIngredients(chosen);
        }
    }

    private static boolean needsAmount(RecipeIngredient row) {
        Double quantity = row.getQuantity();
        return quantity == null || !Double.isFinite(quantity) || quantity <= 0
                || row.getUnit() == null || row.getUnit().getId() == null || row.getUnit().getId().isBlank();
    }

    private void askForAmounts(List<RecipeIngredient> chosen) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        LinearLayout form = new LinearLayout(builder.getContext());
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        form.setPadding(padding, padding, padding, 0);
        ScrollView scroll = new ScrollView(builder.getContext());
        scroll.addView(form);

        ArrayAdapter<String> adapter = ShoppingAmountFields.unitChoices(builder.getContext());

        Map<Integer, View> fields = new LinkedHashMap<>();
        for (int index = 0; index < chosen.size(); index++) {
            RecipeIngredient row = chosen.get(index);
            if (!needsAmount(row)) {
                continue;
            }
            View field = LayoutInflater.from(builder.getContext())
                    .inflate(R.layout.item_recipe_shopping_amount, form, false);
            ((TextView) field.findViewById(R.id.recipe_shopping_amount_name)).setText(row.getIngredient().getName());
            TextInputEditText quantity = field.findViewById(R.id.recipe_shopping_amount_quantity);
            if (row.getQuantity() != null && Double.isFinite(row.getQuantity()) && row.getQuantity() > 0) {
                quantity.setText(Double.toString(row.getQuantity()));
            }
            Spinner unit = field.findViewById(R.id.recipe_shopping_amount_unit);
            unit.setAdapter(adapter);
            ShoppingAmountFields.selectUnit(unit, row.getUnit() == null ? null : row.getUnit().getId());
            fields.put(index, field);
            form.addView(field);
        }

        AlertDialog dialog = builder.setTitle(R.string.recipe_shopping_enter_amounts)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_shopping_add, null)
                .create();
        amountDialog = dialog;
        dialog.setOnDismissListener(ignored -> amountDialog = null);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            List<RecipeIngredient> completed = new ArrayList<>(chosen);
            for (Map.Entry<Integer, View> entry : fields.entrySet()) {
                int index = entry.getKey();
                View field = entry.getValue();
                TextInputLayout input = field.findViewById(R.id.recipe_shopping_amount_input);
                TextInputEditText quantity = field.findViewById(R.id.recipe_shopping_amount_quantity);
                Double value = ShoppingAmountFields.parseQuantity(quantity.getText());
                if (value == null) {
                    input.setError(getString(R.string.shopping_item_quantity_invalid));
                    quantity.requestFocus();
                    return;
                }
                Spinner unitSpinner = field.findViewById(R.id.recipe_shopping_amount_unit);
                MeasurementUnit unit = ShoppingAmountFields.selectedUnit(unitSpinner);
                if (unit == null) {
                    input.setError(getString(R.string.shopping_item_quantity_needs_unit));
                    unitSpinner.requestFocus();
                    return;
                }
                input.setError(null);
                completed.set(index, new RecipeIngredient(
                        value, completed.get(index).getIngredient(), unit));
            }
            if (saveIngredients(completed)) {
                dialog.dismiss();
            }
        });
    }

    private boolean saveIngredients(List<RecipeIngredient> chosen) {
        try {
            viewModel.addRecipeIngredients(destinationId, chosen);
        } catch (IllegalArgumentException | IllegalStateException error) {
            Toast.makeText(requireContext(), R.string.recipe_shopping_save_failed, Toast.LENGTH_LONG).show();
            showDestination(requireView());
            return false;
        }
        Toast.makeText(requireContext(), R.string.recipe_shopping_added, Toast.LENGTH_SHORT).show();
        getParentFragmentManager().popBackStack();
        return true;
    }
}
