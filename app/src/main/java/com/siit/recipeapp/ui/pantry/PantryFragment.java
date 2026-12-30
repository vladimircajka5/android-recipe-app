package com.siit.recipeapp.ui.pantry;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// S2 Prikazuje stanje ostave i omogucava pretragu namirnica
public final class PantryFragment extends Fragment {
    private final List<PantryItem> items = new ArrayList<>();
    private final Map<String, Ingredient> ingredients = new HashMap<>();
    private final Map<String, MeasurementUnit> units = new HashMap<>();
    private final Map<String, Product> products = new HashMap<>();
    private final PantryAdapter adapter = new PantryAdapter();
    private PantryViewModel viewModel;

    public PantryFragment() {
        super(R.layout.fragment_pantry);
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        setupListControls(view);
        viewModel =new ViewModelProvider(
                requireActivity(),
                new PantryViewModelFactory(requireContext())
        ).get(
                PantryViewModelFactory.key(requireContext()),
                PantryViewModel.class
        );
        ingredients.clear();
        for (Ingredient ingredient : viewModel.getIngredients()) {
            ingredients.put(ingredient.getId(), ingredient);
        }
        units.clear();
        for (MeasurementUnit unit : MeasurementUnit.STANDARD_UNITS) {
            units.put(unit.getId(), unit);
        }

        viewModel.observeItems().observe(getViewLifecycleOwner(), updatedItems -> {
            items.clear();
            items.addAll(updatedItems);
            updateVisible();
        });
    }

    @Override
    public void onResume() {
        super.onResume();

        ingredients.clear();
        for (Ingredient ingredient : viewModel.getIngredients()) {
            ingredients.put(ingredient.getId(), ingredient);
        }

        products.clear();
        for (Product product : viewModel.getProducts()) {
            products.put(product.getId(), product);
        }

        updateVisible();
    }

    // ===== Kontrole pretrage =====

    private void setupListControls(View view) {
        ListView list = view.findViewById(R.id.pantry_list);
        list.setAdapter(adapter);
        view.findViewById(R.id.pantry_add).setOnClickListener(v -> openEditor(null));
        view.findViewById(R.id.pantry_scan).setOnClickListener(v -> openScanner());
        EditText filter = view.findViewById(R.id.pantry_filter);
        filter.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateVisible();
            }
            @Override
            public void afterTextChanged(Editable s) { }
        });
    }

    // ===== Prikaz namirnica =====

    private void updateVisible() {
        View root = getView();
        if (root == null) {
            return;
        }
        String query = ((EditText) root.findViewById(R.id.pantry_filter)).getText().toString().trim().toLowerCase(Locale.ROOT);
        adapter.visible.clear();
        for (PantryItem item : items) {
            Ingredient ingredient = ingredients.get(item.getIngredientId());
            String searchable = (ingredient == null ? "" : ingredient.getName()) + " "
                    + (item.getBrand() == null ? "" : item.getBrand());
            if (searchable.toLowerCase(Locale.ROOT).contains(query)) {
                adapter.visible.add(item);
            }
        }
        adapter.notifyDataSetChanged();
        boolean empty = adapter.visible.isEmpty();
        root.findViewById(R.id.pantry_list).setVisibility(empty ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.pantry_message).setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            showMessage(root, items.isEmpty() ? R.string.pantry_empty : R.string.pantry_no_matches);
        }
    }

    private void showMessage(View root, int message) {
        TextView text = root.findViewById(R.id.pantry_message);
        text.setText(message);
        text.setVisibility(View.VISIBLE);
    }

    private String formatQuantity(PantryItem item) {
        Double quantity = item.getQuantity();
        Product product = item.getProductId() == null ? null : products.get(item.getProductId());
        if (product == null) {
            if (quantity == null) {
                return getString(R.string.pantry_quantity_unknown);
            }
            MeasurementUnit unit = units.get(item.getUnitId());
            return quantity + " " + (unit == null ? "" : unit.getAbbreviation());
        }

        String count = "1";
        if (quantity != null) {
            count = quantity % 1.0 == 0
                    ? Long.toString(quantity.longValue()) : Double.toString(quantity);
        }
        if (product.getPackageQuantity() == null) {
            return getString(R.string.pantry_package_count, count);
        }

        MeasurementUnit packageUnit = units.get(product.getUnitId());
        String abbreviation = packageUnit == null ? "" : packageUnit.getAbbreviation();
        return getString(R.string.pantry_package_amount, count,
                Double.toString(product.getPackageQuantity()), abbreviation);
    }

    // ===== Akcije nad ostavom =====

    private void openScanner() {
        getParentFragmentManager().beginTransaction().replace(R.id.fragment_container, new BarcodeScannerFragment())
                .addToBackStack("pantry-scanner").commit();
    }

    private void confirmDeleteItem(String itemId) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.pantry_delete_title)
                .setMessage(R.string.pantry_delete_message)
                .setNegativeButton(R.string.pantry_cancel, null)
                .setPositiveButton(R.string.pantry_delete, (dialog, which) -> viewModel.removeItem(itemId))
                .show();
    }

    private void openEditor(String id) {
        PantryEditorFragment editor = new PantryEditorFragment();
        Bundle args = new Bundle();
        args.putString(PantryEditorFragment.ARG_ITEM_ID, id);
        editor.setArguments(args);
        getParentFragmentManager().beginTransaction().replace(R.id.fragment_container, editor)
                .addToBackStack("pantry-editor").commit();
    }


    // ===== Adapter liste =====

    private final class PantryAdapter extends BaseAdapter {
        private final List<PantryItem> visible = new ArrayList<>();
        @Override
        public int getCount() {
            return visible.size();
        }
        @Override
        public Object getItem(int position) {
            return visible.get(position);
        }
        @Override
        public long getItemId(int position) {
            return position;
        }
        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            View row = recycled == null ? LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pantry, parent, false) : recycled;
            PantryItem item = visible.get(position);
            row.setOnClickListener(view -> openEditor(item.getId()));
            row.findViewById(R.id.pantry_card_delete).setOnClickListener(view -> confirmDeleteItem(item.getId()));
            Ingredient ingredient = ingredients.get(item.getIngredientId());
            TextView name = row.findViewById(R.id.pantry_item_name);
            name.setText(ingredient == null ? item.getIngredientId() : ingredient.getName());
            TextView brand = row.findViewById(R.id.pantry_item_brand);
            brand.setVisibility(item.getBrand() == null ? View.GONE : View.VISIBLE);
            brand.setText(item.getBrand() == null ? "" : getString(R.string.pantry_brand_value, item.getBrand()));
            TextView quantity = row.findViewById(R.id.pantry_item_quantity);
            quantity.setText(formatQuantity(item));
            TextView expiry = row.findViewById(R.id.pantry_item_expiry);
            LocalDate expirationDate = item.getExpirationDate();
            expiry.setVisibility(expirationDate == null ? View.GONE : View.VISIBLE);
            if (expirationDate != null) {
                int text = expirationDate.isBefore(LocalDate.now())
                        ? R.string.pantry_expired_value : R.string.pantry_expiry_value;
                expiry.setText(getString(text, expirationDate.toString()));
            }
            return row;
        }
    }
}
