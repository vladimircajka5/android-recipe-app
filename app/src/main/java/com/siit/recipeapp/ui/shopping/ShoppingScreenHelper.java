package com.siit.recipeapp.ui.shopping;

import android.os.Bundle;
import androidx.fragment.app.Fragment;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;
import com.siit.recipeapp.data.model.shopping.ShoppingListItem;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

// S2 Deli navigaciju i formatiranje podataka izmedju ekrana kupovine
final class ShoppingScreenHelper {
    static final String LIST_ID = "shopping_list_id";
    static final String ITEM_ID = "shopping_item_id";
    private ShoppingScreenHelper() { }

    static String date(LocalDateTime value) {
        return value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault()));
    }

    static void open(Fragment source, Fragment destination, String listId, String itemId) {
        Bundle args = new Bundle();
        args.putString(LIST_ID, listId);
        args.putString(ITEM_ID, itemId);
        destination.setArguments(args);
        source.getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, destination).addToBackStack("shopping").commit();
    }

    static int countPurchased(List<ShoppingListItem> items) {
        int purchased = 0;
        for (ShoppingListItem item : items) {
            if (item.isPurchased()) {
                purchased++;
            }
        }
        return purchased;
    }

    static String amount(ShoppingListItem item) {
        String label = item.getUnitId();
        for (MeasurementUnit unit : MeasurementUnit.STANDARD_UNITS) {
            if (unit.getId().equals(item.getUnitId())) {
                label = unit.getAbbreviation();
            }
        }
        return Double.toString(item.getQuantity()) + " " + label;
    }
}
