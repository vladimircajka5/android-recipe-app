package com.siit.recipeapp.ui.shopping;

import android.content.Context;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

import androidx.annotation.Nullable;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;

import java.util.ArrayList;
import java.util.List;

// S2 Priprema merne jedinice i proverava unos kolicine
final class ShoppingAmountFields {
    private static final List<MeasurementUnit> UNITS = MeasurementUnit.STANDARD_UNITS;

    private ShoppingAmountFields() {}

    static ArrayAdapter<String> unitChoices(Context context) {
        List<String> labels = new ArrayList<>();
        labels.add(context.getString(R.string.shopping_item_no_unit));
        for (MeasurementUnit unit : UNITS) {
            labels.add(unit.toString());
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    static void selectUnit(Spinner spinner, @Nullable String unitId) {
        for (int index = 0; index < UNITS.size(); index++) {
            if (UNITS.get(index).getId().equals(unitId)) {
                spinner.setSelection(index + 1);
                return;
            }
        }
        spinner.setSelection(0);
    }

    @Nullable
    static MeasurementUnit selectedUnit(Spinner spinner) {
        int position = spinner.getSelectedItemPosition();
        return position > 0 && position <= UNITS.size() ? UNITS.get(position - 1) : null;
    }

    @Nullable
    static Double parseQuantity(@Nullable CharSequence text) {
        if (text == null) {
            return null;
        }
        try {
            double amount = Double.parseDouble(text.toString().trim().replace(',', '.'));
            return Double.isFinite(amount) && amount > 0 ? amount : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
