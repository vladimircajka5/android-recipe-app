package com.siit.recipeapp.ui.shopping;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.shopping.ShoppingList;
import com.siit.recipeapp.data.model.shopping.ShoppingListItem;
import com.siit.recipeapp.data.model.shopping.ShoppingListStatus;
import java.util.ArrayList;
import java.util.List;

// S2 Prikazuje aktivne i arhivirane liste i omogucava odabir liste
public final class ShoppingListsFragment extends Fragment {
    static final String PICK_RESULT = "recipe_shopping_list_picked";
    static final String PICKED_LIST_ID = "list_id";
    private static final String ARG_PICK_LIST = "pick_list";
    private static final String STATE_SHOWING_ARCHIVED = "showing_archived";

    private final List<ShoppingList> lists = new ArrayList<>();
    private final ShoppingAdapter adapter = new ShoppingAdapter();
    private ShoppingViewModel viewModel;
    private boolean showingArchived;

    public ShoppingListsFragment() {
        super(R.layout.fragment_shopping_lists);
    }

    static ShoppingListsFragment newPicker() {
        ShoppingListsFragment fragment = new ShoppingListsFragment();
        Bundle arguments = new Bundle();
        arguments.putBoolean(ARG_PICK_LIST, true);
        fragment.setArguments(arguments);
        return fragment;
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
        ListView list = root.findViewById(R.id.shopping_lists);
        list.setAdapter(adapter);
        root.findViewById(R.id.shopping_new_list).setOnClickListener(v ->
                ShoppingScreenHelper.open(this, new ShoppingListEditorFragment(), null, null));
        if (isPicker()) {
            setupPickerControls(root);
        } else {
            if (state != null) {
                showingArchived = state.getBoolean(STATE_SHOWING_ARCHIVED);
            }
            MaterialButtonToggleGroup mode = root.findViewById(R.id.shopping_list_mode);
            mode.check(showingArchived ? R.id.shopping_mode_archived : R.id.shopping_mode_active);
            mode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                boolean archiveSelected = checkedId == R.id.shopping_mode_archived;
                if (isChecked && showingArchived != archiveSelected) {
                    showingArchived = archiveSelected;
                    refresh();
                }
            });
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(STATE_SHOWING_ARCHIVED, showingArchived);
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    // ===== Odabir i otvaranje liste =====

    private boolean isPicker() {
        Bundle arguments = getArguments();
        return arguments != null && arguments.getBoolean(ARG_PICK_LIST);
    }

    private void setupPickerControls(View root) {
        root.findViewById(R.id.shopping_lists_title).setVisibility(View.GONE);
        root.findViewById(R.id.shopping_list_mode).setVisibility(View.GONE);
        MaterialToolbar toolbar = root.findViewById(R.id.shopping_list_picker_toolbar);
        toolbar.setVisibility(View.VISIBLE);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
    }

    private void onListSelected(ShoppingList list) {
        if (!isPicker()) {
            ShoppingScreenHelper.open(this, new ShoppingDetailFragment(), list.getId(), null);
            return;
        }
        Bundle result = new Bundle();
        result.putString(PICKED_LIST_ID, list.getId());
        getParentFragmentManager().setFragmentResult(PICK_RESULT, result);
        getParentFragmentManager().popBackStack();
    }

    // ===== Prikaz aktivnih i arhiviranih lista =====

    private void refresh() {
        View root = requireView();
        reloadVisibleLists();
        adapter.notifyDataSetChanged();

        TextView empty = root.findViewById(R.id.shopping_empty);
        if (isPicker()) {
            empty.setText(R.string.recipe_shopping_no_active_lists);
        } else {
            empty.setText(showingArchived ? R.string.shopping_archive_empty : R.string.shopping_empty);
        }
        MaterialButtonToggleGroup mode = root.findViewById(R.id.shopping_list_mode);
        mode.check(showingArchived ? R.id.shopping_mode_archived : R.id.shopping_mode_active);
        root.findViewById(R.id.shopping_new_list).setVisibility(showingArchived ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.shopping_empty).setVisibility(lists.isEmpty() ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.shopping_lists).setVisibility(lists.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void reloadVisibleLists() {
        lists.clear();
        ShoppingListStatus visibleStatus = showingArchived ? ShoppingListStatus.ARCHIVED : ShoppingListStatus.ACTIVE;
        for (ShoppingList list : viewModel.getLists()) {
            if (list.getStatus() == visibleStatus) {
                lists.add(list);
            }
        }
    }

    // ===== Brisanje liste =====

    private void confirmDeleteList(String listId) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.shopping_delete_list)
                .setMessage(R.string.shopping_delete_list_message)
                .setNegativeButton(R.string.shopping_cancel, null)
                .setPositiveButton(R.string.shopping_delete, (dialog, which) -> {
                    viewModel.removeList(listId);
                    refresh();
                })
                .show();
    }

    // ===== Adapter lista =====

    private final class ShoppingAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return lists.size();
        }
        @Override
        public Object getItem(int position) {
            return lists.get(position);
        }
        @Override
        public long getItemId(int position) {
            return position;
        }
        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            View row = recycled == null ? LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_shopping_list, parent, false) : recycled;
            ShoppingList list = lists.get(position);
            String listId = list.getId();
            row.setOnClickListener(view -> onListSelected(list));
            boolean showActions = !isPicker() && list.getStatus() == ShoppingListStatus.ACTIVE;
            row.findViewById(R.id.shopping_card_actions).setVisibility(showActions ? View.VISIBLE : View.GONE);
            row.findViewById(R.id.shopping_card_edit).setOnClickListener(view ->
                    ShoppingScreenHelper.open(ShoppingListsFragment.this, new ShoppingListEditorFragment(), listId, null));
            row.findViewById(R.id.shopping_card_archive).setOnClickListener(view -> {
                viewModel.archiveList(listId);
                refresh();
            });
            row.findViewById(R.id.shopping_card_delete).setOnClickListener(view -> confirmDeleteList(listId));
            ((TextView) row.findViewById(R.id.shopping_list_name)).setText(list.getName());
            ((TextView) row.findViewById(R.id.shopping_list_created)).setText(
                    getString(R.string.shopping_created_value, ShoppingScreenHelper.date(list.getCreatedAt())));
            List<ShoppingListItem> entries = viewModel.itemsFor(list.getId());
            int purchased = ShoppingScreenHelper.countPurchased(entries);
            ((TextView) row.findViewById(R.id.shopping_list_progress)).setText(
                    getString(R.string.shopping_progress, purchased, entries.size()));
            TextView planned = row.findViewById(R.id.shopping_list_planned);
            planned.setVisibility(list.getPlannedPurchaseAt() == null ? View.GONE : View.VISIBLE);
            if (list.getPlannedPurchaseAt() != null) {
                planned.setText(getString(R.string.shopping_planned_value,
                        ShoppingScreenHelper.date(list.getPlannedPurchaseAt())));
            }
            return row;
        }
    }
}
