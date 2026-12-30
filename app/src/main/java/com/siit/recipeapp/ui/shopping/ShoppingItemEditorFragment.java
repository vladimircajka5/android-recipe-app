package com.siit.recipeapp.ui.shopping;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;
import com.siit.recipeapp.data.model.shopping.ShoppingListItem;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// S2 Uredjuje namirnicu, kolicinu i jedinicu na listi
public final class ShoppingItemEditorFragment extends Fragment {

    private final List<Ingredient> ingredients = new ArrayList<>();
    private String selectedIngredientId;
    private String boundIngredientId;
    private ShoppingViewModel viewModel;
    private String listId;
    private String itemId;
    private boolean editing;
    private boolean loaded;

    public ShoppingItemEditorFragment() {
        super(R.layout.fragment_shopping_item_editor);
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        viewModel = new ViewModelProvider(
                requireActivity(),
                new ShoppingViewModelFactory(requireContext())
        ).get(
                ShoppingViewModelFactory.key(requireContext()),
                ShoppingViewModel.class
        );
        listId = requireArguments().getString(ShoppingScreenHelper.LIST_ID);
        String existingId = requireArguments().getString(ShoppingScreenHelper.ITEM_ID);
        editing = existingId != null;
        itemId = state != null ? state.getString("draft_id") : existingId;
        if (itemId == null) {
            itemId = UUID.randomUUID().toString();
        }
        setupEditorActions(root);
        ingredients.clear();
        ingredients.addAll(viewModel.getIngredients());
        ShoppingListItem current = null;
        if (editing) {
            for (ShoppingListItem item : viewModel.itemsFor(listId)) {
                if (itemId.equals(item.getId())) {
                    current = item;
                }
            }
        }
        if (viewModel.findList(listId) == null || (editing && (current == null || !listId.equals(current.getShoppingListId())))) {
            error(root, R.string.shopping_item_missing_item);
            root.findViewById(R.id.shopping_item_save).setEnabled(false);
            return;
        }
        bind(root, current, state);
        loaded = true;
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle state) {
        super.onViewStateRestored(state);
        // Restoring the text field can trigger its watcher; restore only a valid selection.
        if (!loaded) {
            return;
        }
        EditText field = requireView().findViewById(R.id.shopping_item_ingredient);
        for (Ingredient ingredient : ingredients) {
            if (ingredient.getId().equals(boundIngredientId)
                    && ingredient.getName().contentEquals(field.getText())) {
                selectedIngredientId = boundIngredientId;
            }
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        View root = getView();
        out.putString("draft_id", itemId);
        if (root == null || !loaded) {
            return;
        }
        out.putBoolean("draft_ready", true);
        out.putString("ingredient_id", selectedIngredientId);
        out.putString("ingredient_text", ((EditText) root.findViewById(R.id.shopping_item_ingredient)).getText().toString());
        Spinner unitSpinner = root.findViewById(R.id.shopping_item_unit);
        MeasurementUnit unit = ShoppingAmountFields.selectedUnit(unitSpinner);
        out.putString("unit_id", unit == null ? null : unit.getId());
        out.putString("quantity", ((EditText) root.findViewById(R.id.shopping_item_quantity)).getText().toString());
    }

    @Override
    public void onDestroyView() {
        loaded = false;
        super.onDestroyView();
    }

    // ===== Kontrole i obnavljanje unosa =====

    private void setupEditorActions(View root) {
        ((TextView) root.findViewById(R.id.shopping_item_editor_title)).setText(editing ? R.string.shopping_item_edit_title : R.string.shopping_item_add_title);
        root.findViewById(R.id.shopping_item_cancel).setOnClickListener(v -> getParentFragmentManager().popBackStack());
        root.findViewById(R.id.shopping_item_save).setOnClickListener(v -> save());
    }

    private void bind(View root, ShoppingListItem item, Bundle state) {
        MaterialAutoCompleteTextView ingredientField = root.findViewById(R.id.shopping_item_ingredient);
        Spinner unitSpinner = root.findViewById(R.id.shopping_item_unit);

        ingredientField.setAdapter(new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, ingredients));
        unitSpinner.setAdapter(ShoppingAmountFields.unitChoices(requireContext()));

        if (state != null && state.getBoolean("draft_ready")) {
            restoreDraft(root, ingredientField, unitSpinner, state);
        } else {
            showItem(root, ingredientField, unitSpinner, item);
        }

        boundIngredientId = selectedIngredientId;
        listenForIngredientChanges(root, ingredientField, unitSpinner);
    }

    private void restoreDraft(
            View root, MaterialAutoCompleteTextView ingredientField,
            Spinner unitSpinner, Bundle draft) {
        selectedIngredientId = draft.getString("ingredient_id");
        ingredientField.setText(draft.getString("ingredient_text", ""), false);
        ShoppingAmountFields.selectUnit(unitSpinner, draft.getString("unit_id"));

        EditText quantityField = root.findViewById(R.id.shopping_item_quantity);
        quantityField.setText(draft.getString("quantity"));

    }

    private void showItem(
            View root, MaterialAutoCompleteTextView ingredientField,
            Spinner unitSpinner, ShoppingListItem item) {
        EditText quantityField = root.findViewById(R.id.shopping_item_quantity);

        selectedIngredientId = item == null ? null : item.getIngredientId();
        for (Ingredient ingredient : ingredients) {
            if (ingredient.getId().equals(selectedIngredientId)) {
                ingredientField.setText(ingredient.getName(), false);
                break;
            }
        }

        ShoppingAmountFields.selectUnit(unitSpinner, item == null ? null : item.getUnitId());

        Double quantity = item == null ? null : item.getQuantity();
        quantityField.setText(quantity == null ? "" : Double.toString(quantity));
    }

    private void listenForIngredientChanges(
            View root, MaterialAutoCompleteTextView ingredientField, Spinner unitSpinner) {
        ingredientField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                selectedIngredientId = null;
            }

            @Override
            public void afterTextChanged(Editable text) { }
        });

        ingredientField.setOnItemClickListener((parent, row, position, id) -> {
            Ingredient chosen = (Ingredient) parent.getItemAtPosition(position);
            selectedIngredientId = chosen.getId();
            ShoppingAmountFields.selectUnit(unitSpinner, chosen.getDefaultUnitId());

            TextInputLayout input = root.findViewById(R.id.shopping_item_ingredient_input);
            input.setError(null);
        });
    }

    // ===== Validacija i cuvanje stavke =====

    private void save() {
        View root = getView();
        if (root == null || !loaded) {
            return;
        }
        TextInputLayout ingredientInput = root.findViewById(R.id.shopping_item_ingredient_input);
        TextInputLayout quantityInput = root.findViewById(R.id.shopping_item_quantity_input);
        ingredientInput.setError(null);
        quantityInput.setError(null);
        if (selectedIngredientId == null) {
            ingredientInput.setError(getString(R.string.shopping_item_select_ingredient));
            return;
        }
        EditText quantityField = root.findViewById(R.id.shopping_item_quantity);
        Double quantity = ShoppingAmountFields.parseQuantity(quantityField.getText());
        if (quantity == null) {
            quantityInput.setError(getString(R.string.shopping_item_quantity_invalid));
            return;
        }
        Spinner unitSpinner = root.findViewById(R.id.shopping_item_unit);
        MeasurementUnit unit = ShoppingAmountFields.selectedUnit(unitSpinner);
        if (unit == null) {
            quantityInput.setError(getString(R.string.shopping_item_quantity_needs_unit));
            return;
        }
        if (viewModel.findList(listId) == null) {
            error(root, R.string.shopping_missing_list);
            return;
        }
        ShoppingListItem existing = editing ? viewModel.findItem(itemId) : null;
        if (editing && existing == null) {
            error(root, R.string.shopping_item_missing_item);
            return;
        }
        ShoppingListItem item = new ShoppingListItem(itemId, listId, selectedIngredientId, quantity, unit.getId(),
                existing != null && existing.isPurchased());
        viewModel.saveItem(item);
        getParentFragmentManager().popBackStack();
    }

    private void error(View root, int text) {
        TextView error = root.findViewById(R.id.shopping_item_editor_error);
        error.setText(text);
        error.setVisibility(View.VISIBLE);
    }
}
