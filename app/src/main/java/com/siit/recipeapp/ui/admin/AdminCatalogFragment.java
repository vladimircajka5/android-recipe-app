package com.siit.recipeapp.ui.admin;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.siit.recipeapp.R;

public class AdminCatalogFragment extends Fragment {

    private AdminCatalogViewModel viewModel;
    private MaterialToolbar toolbar;
    private TabLayout tabs;
    private TextInputEditText search;
    private RecyclerView list;
    private CatalogAdapter adapter;
    private MenuItem refreshAction;

    public AdminCatalogFragment() {
        super(R.layout.fragment_admin_catalog);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(AdminCatalogViewModel.class);

        toolbar = view.findViewById(R.id.toolbar_catalog);
        tabs = view.findViewById(R.id.tabs_catalog);
        search = view.findViewById(R.id.et_catalog_search);
        list = view.findViewById(R.id.list_catalog);

        adapter = new CatalogAdapter(this::openEditor);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        list.setItemAnimator(null);

        setupToolbar();
        setupTabs();
        setupSearch();

        view.findViewById(R.id.btn_catalog_add).setOnClickListener(v -> openEditor(null));
        view.findViewById(R.id.btn_catalog_empty_action).setOnClickListener(v -> search.setText(""));

        viewModel.open();
        viewModel.state().observe(getViewLifecycleOwner(), state -> render(view, state));
    }

    private void setupToolbar() {
        toolbar.setNavigationOnClickListener(v -> getParentFragmentManager().popBackStack());
        refreshAction = toolbar.getMenu().add(R.string.admin_catalog_refresh);
        refreshAction.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        refreshAction.setOnMenuItemClickListener(item -> {
            viewModel.refresh();
            return true;
        });
    }

    private void setupTabs() {
        String[] types = getResources().getStringArray(R.array.admin_catalog_types);
        for (int i = 0; i < types.length; i++) {
            tabs.addTab(tabs.newTab().setText(types[i]), i == viewModel.selectedType());
        }

        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                viewModel.selectType(tab.getPosition());
                search.setText("");
                search.clearFocus();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                if (adapter.getItemCount() > 0) list.smoothScrollToPosition(0);
            }
        });
    }

    private void setupSearch() {
        search.setSaveEnabled(false);
        search.setText(viewModel.query());
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                viewModel.search(s.toString());
                list.scrollToPosition(0);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void render(View view, AdminCatalogViewModel.State state) {
        boolean ready = state.status == AdminCatalogViewModel.Status.READY;
        showCatalogControls(view, state.authorized());
        view.findViewById(R.id.progress_catalog)
                .setVisibility(state.busy() ? View.VISIBLE : View.GONE);
        refreshAction.setEnabled(!state.busy());
        search.setEnabled(ready);
        view.findViewById(R.id.btn_catalog_add).setEnabled(ready);
        view.findViewById(R.id.tv_catalog_status).setVisibility(View.GONE);
        if (!ready) {
            adapter.submitList(null);
            toolbar.setSubtitle(null);
            list.setVisibility(View.GONE);
            view.findViewById(R.id.layout_catalog_empty).setVisibility(View.GONE);
        }

        switch (state.status) {
            case CHECKING:
                showStatus(view, R.string.admin_catalog_checking);
                break;
            case DENIED:
                showStatus(view, R.string.admin_catalog_denied);
                break;
            case ROLE_ERROR:
                showStatus(view, R.string.admin_catalog_role_error);
                break;
            case LOAD_ERROR:
                showStatus(view, R.string.admin_catalog_load_error);
                break;
            case READY:
                renderList(view, state);
                break;
            case LOADING:
                break;
        }
    }

    private void renderList(View view, AdminCatalogViewModel.State state) {
        adapter.submitList(state.rows);
        toolbar.setSubtitle(state.searching
                ? getString(R.string.admin_catalog_results, state.rows.size(), state.total)
                : getResources().getQuantityString(
                        R.plurals.admin_catalog_entry_count, state.total, state.total));

        boolean empty = state.rows.isEmpty();
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.layout_catalog_empty)
                .setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) showEmptyState(view, state.searching);
    }

    private void showEmptyState(View view, boolean searching) {
        ImageView icon = view.findViewById(R.id.iv_catalog_empty);

        TextView title = view.findViewById(R.id.tv_catalog_empty_title);

        TextView description = view.findViewById(R.id.tv_catalog_empty_description);

        icon.setImageResource(searching
                ? R.drawable.ic_home_search
                : R.drawable.ic_action_edit);

        title.setText(searching
                ? R.string.admin_catalog_no_matches
                : R.string.admin_catalog_empty_title);

        description.setText(searching
                ? R.string.admin_catalog_no_matches_description
                : R.string.admin_catalog_empty_description);

        view.findViewById(R.id.btn_catalog_empty_action)
                .setVisibility(searching ? View.VISIBLE : View.GONE);
    }

    private void showCatalogControls(View view, boolean visible) {
        int visibility = visible ? View.VISIBLE : View.GONE;
        tabs.setVisibility(visibility);
        view.findViewById(R.id.til_catalog_search).setVisibility(visibility);
        view.findViewById(R.id.btn_catalog_add).setVisibility(visibility);
    }

    private void showStatus(View view, int message) {
        TextView status = view.findViewById(R.id.tv_catalog_status);

        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    private void openEditor(@Nullable CatalogRow row) {
        if (!isResumed() || getParentFragmentManager().isStateSaved()
                || !viewModel.beginEdit(row)) {
            return;
        }

        CatalogEditorFragment fragment =
                CatalogEditorFragment.newInstance(
                        viewModel.selectedType(),
                        row == null ? null : row.id,
                        row == null ? "" : row.name,
                        row == null ? "" : row.description
                );

        getParentFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }

    @Override
    public void onDestroyView() {
        if (list != null) {
            list.setAdapter(null);
        }

        toolbar = null;
        tabs = null;
        search = null;
        list = null;
        adapter = null;
        refreshAction = null;

        super.onDestroyView();
    }
}
