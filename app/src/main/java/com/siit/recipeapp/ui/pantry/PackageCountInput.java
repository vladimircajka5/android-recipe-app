package com.siit.recipeapp.ui.pantry;

import android.widget.EditText;

import androidx.annotation.Nullable;

import com.siit.recipeapp.R;

// S2 Proverava uneti broj pakovanja
final class PackageCountInput {
    private PackageCountInput() {}

    @Nullable
    static Integer read(EditText field) {
        try {
            int count = Integer.parseInt(field.getText().toString().trim());
            if (count > 0) {
                field.setError(null);
                return count;
            }
        } catch (NumberFormatException ignored) {
            // Empty, fractional and out-of-range values get the same error.
        }

        field.setError(field.getContext().getString(R.string.product_package_count_invalid));
        return null;
    }
}
