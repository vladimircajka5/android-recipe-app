package com.siit.recipeapp.ui.shopping;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.shopping.ShoppingList;
import com.siit.recipeapp.data.model.shopping.ShoppingListItem;
import com.siit.recipeapp.data.model.shopping.ShoppingListStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// S2 Prikazuje stavke liste, napredak kupovine i akcije arhive
public final class ShoppingDetailFragment extends Fragment {
    private final List<ShoppingListItem> items = new ArrayList<>();
    private final Map<String, String> ingredientNames = new HashMap<>();
    private final ItemAdapter adapter = new ItemAdapter();
    private ShoppingViewModel viewModel;
    private String listId;

    public ShoppingDetailFragment() {
        super(R.layout.fragment_shopping_detail);
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        listId = requireArguments().getString(ShoppingScreenHelper.LIST_ID);
        viewModel = new ViewModelProvider(
                requireActivity(),
                new ShoppingViewModelFactory(requireContext())
        ).get(
                ShoppingViewModelFactory.key(requireContext()),
                ShoppingViewModel.class
        );
        ListView list = root.findViewById(R.id.shopping_items);
        list.setAdapter(adapter);
        setupListActions(root);

    }

    @Override
    public void onResume() {
        super.onResume();
        ingredientNames.clear();
        for (Ingredient ingredient : viewModel.getIngredients()) {
            ingredientNames.put(ingredient.getId(), ingredient.getName());
        }
        refresh(requireView());
    }

    // ===== Akcije nad listom i stavkama =====

    private void setupListActions(View root) {
        root.findViewById(R.id.shopping_add_item).setOnClickListener(v ->
                ShoppingScreenHelper.open(this, new ShoppingItemEditorFragment(), listId, null));
        root.findViewById(R.id.shopping_mark_all).setOnClickListener(view -> {
            viewModel.markAllPurchased(listId);
            refresh(root);
        });
        root.findViewById(R.id.shopping_back).setOnClickListener(v -> getParentFragmentManager().popBackStack());
        root.findViewById(R.id.shopping_reactivate_list).setOnClickListener(v -> {
            viewModel.reactivateList(listId);
            refresh(root);
        });
        root.findViewById(R.id.shopping_list_actions).setOnClickListener(anchor -> showArchivedListActions(anchor));
    }

    private void showArchivedListActions(View anchor) {
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.inflate(R.menu.shopping_list_actions);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() != R.id.shopping_copy_list) {
                return false;
            }

            ShoppingList copy = viewModel.copyList(listId);
            if (copy != null) {
                ShoppingScreenHelper.open(this, new ShoppingDetailFragment(), copy.getId(), null);
            }
            return true;
        });
        popup.show();
    }

    private void confirmDeleteItem(String itemId) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.shopping_item_delete_title)
                .setMessage(R.string.shopping_item_delete_message)
                .setNegativeButton(R.string.shopping_item_cancel, null)
                .setPositiveButton(R.string.shopping_item_delete, (dialog, which) -> {
                    viewModel.removeItem(itemId);
                    refresh(requireView());
                })
                .show();
    }

    // ===== Prikaz sadrzaja liste =====

    private void refresh(View root) {
        ShoppingList list = viewModel.findList(listId);
        boolean exists = list != null;
        boolean archived = exists && list.getStatus() == ShoppingListStatus.ARCHIVED;
        updateListActions(root, exists, archived);

        ((TextView) root.findViewById(R.id.shopping_detail_title)).setText(exists ? list.getName() : getString(R.string.shopping_missing_list));
        items.clear();
        if (exists) {
            items.addAll(viewModel.itemsFor(listId));
        }
        adapter.notifyDataSetChanged();
        int purchased = ShoppingScreenHelper.countPurchased(items);
        ((TextView) root.findViewById(R.id.shopping_detail_progress)).setText(getString(R.string.shopping_progress, purchased, items.size()));
        root.findViewById(R.id.shopping_mark_all).setEnabled(purchased < items.size());
        root.findViewById(R.id.shopping_items).setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        TextView empty = root.findViewById(R.id.shopping_items_empty);
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(exists ? R.string.shopping_items_empty : R.string.shopping_missing_list);
    }

    private void updateListActions(View root, boolean exists, boolean archived) {
        boolean active = exists && !archived;
        root.findViewById(R.id.shopping_add_item).setVisibility(active ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.shopping_mark_all).setVisibility(active ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.shopping_list_actions).setVisibility(archived ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.shopping_reactivate_list).setVisibility(archived ? View.VISIBLE : View.GONE);
    }

    // ===== Adapter stavki =====

    private final class ItemAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return items.size();
        }
        @Override
        public Object getItem(int position) {
            return items.get(position);
        }
        @Override
        public long getItemId(int position) {
            return position;
        }
        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            View row = recycled == null ? LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_shopping_ingredient, parent, false) : recycled;
            ShoppingListItem item = items.get(position);
            CheckBox purchased = row.findViewById(R.id.shopping_purchased);
            purchased.setOnCheckedChangeListener(null);
            purchased.setText(ingredientNames.getOrDefault(item.getIngredientId(), item.getIngredientId()));
            purchased.setChecked(item.isPurchased());
            ShoppingList current = viewModel.findList(listId);
            boolean active = current != null && current.getStatus() == ShoppingListStatus.ACTIVE;
            purchased.setEnabled(active);
            View edit = row.findViewById(R.id.shopping_item_card_edit);
            edit.setVisibility(active ? View.VISIBLE : View.GONE);
            edit.setOnClickListener(view -> ShoppingScreenHelper.open(
                    ShoppingDetailFragment.this, new ShoppingItemEditorFragment(), listId, item.getId()));
            View delete = row.findViewById(R.id.shopping_item_card_delete);
            delete.setVisibility(active ? View.VISIBLE : View.GONE);
            delete.setOnClickListener(view -> confirmDeleteItem(item.getId()));
            purchased.setOnCheckedChangeListener((button, checked) -> {
                viewModel.setPurchased(item.getId(), checked);
                refresh(requireView());
            });
            ((TextView) row.findViewById(R.id.shopping_item_amount)).setText(ShoppingScreenHelper.amount(item));
            return row;
        }
    }
}
