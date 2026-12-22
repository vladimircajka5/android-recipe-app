package com.siit.recipeapp.ui.admin;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.catalog.DietType;
import com.siit.recipeapp.data.model.catalog.DishType;
import com.siit.recipeapp.data.model.catalog.IngredientCategory;
import com.siit.recipeapp.data.model.catalog.MealType;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.CatalogRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

public class AdminCatalogFragment extends Fragment {

    private CatalogRepository repository;
    private AuthRepository authRepository;

    private MaterialToolbar toolbar;
    private TabLayout tabs;
    private TextInputEditText search;
    private RecyclerView list;
    private CatalogAdapter adapter;
    private MenuItem refreshAction;

    private final List<CatalogAdapter.Row> rows =
            new ArrayList<>();

    private boolean authorized;
    private boolean loaded;
    private boolean busy;

    private int requestVersion;
    private int selectedType;
    private String query = "";

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) {
            selectedType = savedInstanceState.getInt(
                    "catalog_type", 0);

            query = savedInstanceState.getString(
                    "catalog_query", "");
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {

        return inflater.inflate(
                R.layout.fragment_admin_catalog,
                container,
                false);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        repository = AppRepositories.createCatalogRepository();
        authRepository = new FirebaseAuthRepository();

        authorized = false;
        loaded = false;

        toolbar = view.findViewById(R.id.toolbar_catalog);
        tabs = view.findViewById(R.id.tabs_catalog);
        search = view.findViewById(R.id.et_catalog_search);
        list = view.findViewById(R.id.list_catalog);

        adapter = new CatalogAdapter(this::openEditor);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        list.setItemAnimator(null);

        setupToolbar(view);
        setupTabs(view);
        setupSearch(view);

        view.findViewById(R.id.btn_catalog_add).setOnClickListener(v -> openEditor(null));
        view.findViewById(R.id.btn_catalog_empty_action).setOnClickListener(v -> search.setText(""));

        checkAccess(view);
    }

    private void setupToolbar(View view) {
        toolbar.setNavigationOnClickListener(v -> getParentFragmentManager().popBackStack());
        refreshAction = toolbar.getMenu().add(R.string.admin_catalog_refresh);
        refreshAction.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        refreshAction.setOnMenuItemClickListener(item -> {
            if (!busy) {
                checkAccess(view);
            }
            return true;
        });
    }

    private void setupTabs(View view) {

        String[] types = getResources().getStringArray(R.array.admin_catalog_types);

        selectedType = Math.max(0, Math.min(selectedType, types.length - 1));

        for (int i = 0; i < types.length; i++) {
            tabs.addTab(tabs.newTab().setText(types[i]), i == selectedType);
        }

        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
                    @Override
                    public void onTabSelected(TabLayout.Tab tab) {

                        selectedType = tab.getPosition();
                        loaded = false;
                        query = "";
                        search.setText("");
                        search.clearFocus();
                        if (authorized) {
                            loadCatalog(view);
                        }
                    }

                    @Override
                    public void onTabUnselected(TabLayout.Tab tab) {
                    }
                    @Override
                    public void onTabReselected(TabLayout.Tab tab) {
                        if (adapter.getItemCount() > 0) {
                            list.smoothScrollToPosition(0);
                        }
                    }
                });
    }

    private void setupSearch(View view) {
        search.setText(query);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s.toString();
                if (authorized && loaded) {
                    renderList(view);
                    list.scrollToPosition(0);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private boolean isCurrent(View view, int version) {
        return isAdded() && getView() == view && requestVersion == version;
    }

    private void checkAccess(View view) {

        int version = ++requestVersion;

        authorized = false;
        loaded = false;

        clearList(view);
        showCatalogControls(view, false);
        setBusy(view, true);

        showStatus(view, R.string.admin_catalog_checking);

        if (!authRepository.hasVerifiedSession()) {
            setBusy(view, false);
            showStatus(view, R.string.admin_catalog_denied);
            return;
        }

        authRepository.getCurrentRole(new AuthRepository.RoleCallback() {
                    @Override
                    public void onSuccess(UserRole role) {
                        if (!isCurrent(view, version)) {
                            return;
                        }
                        authorized = role == UserRole.ADMIN;
                        if (authorized) {
                            showCatalogControls(view, true);
                            loadCatalog(view);
                        } else {
                            setBusy(view, false);
                            showStatus(
                                    view,
                                    R.string.admin_catalog_denied);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isCurrent(view, version)) {
                            return;
                        }
                        setBusy(view, false);
                        showStatus(
                                view,
                                R.string.admin_catalog_role_error);
                    }
                });
    }

    private void loadCatalog(View view) {
        if (!authorized) {
            return;
        }
        int version = ++requestVersion;

        loaded = false;
        clearList(view);
        hideStatus(view);
        setBusy(view, true);

        switch (selectedType) {
            case 0:
                repository.getIngredientCategories(listCallback(
                        view, version,
                        IngredientCategory::getId,
                        IngredientCategory::getName,
                        IngredientCategory::getDescription));
                break;

            case 1:
                repository.getAllergens(listCallback(
                        view, version,
                        Allergen::getId,
                        Allergen::getName,
                        Allergen::getDescription));
                break;

            case 2:
                repository.getMealTypes(listCallback(
                        view, version,
                        MealType::getId,
                        MealType::getName,
                        MealType::getDescription));
                break;

            case 3:
                repository.getDishTypes(listCallback(
                        view, version,
                        DishType::getId,
                        DishType::getName,
                        DishType::getDescription));
                break;

            case 4:
                repository.getDietTypes(listCallback(
                        view, version,
                        DietType::getId,
                        DietType::getName,
                        DietType::getDescription));
                break;
        }
    }

    private <T> CatalogRepository.Callback<List<T>> listCallback(
            View view,
            int version,
            Function<T, String> idOf,
            Function<T, String> nameOf,
            Function<T, String> descriptionOf) {

        return new CatalogRepository.Callback<List<T>>() {

            @Override
            public void onSuccess(List<T> entries) {

                if (!isCurrent(view, version)) {
                    return;
                }

                rows.clear();

                for (T entry : entries) {
                    rows.add(new CatalogAdapter.Row(
                            selectedType,
                            idOf.apply(entry),
                            nameOf.apply(entry),
                            descriptionOf.apply(entry)
                    ));
                }

                loaded = true;

                setBusy(view, false);
                hideStatus(view);
                renderList(view);
            }

            @Override
            public void onError(Exception error) {
                if (!isCurrent(view, version)) {
                    return;
                }
                Log.e("AdminCatalog", "Could not load catalog", error);

                loaded = false;
                setBusy(view, false);
                showStatus(view, R.string.admin_catalog_load_error);
            }
        };
    }

    private void renderList(View view) {
        String normalizedQuery = query.trim().toLowerCase(Locale.ROOT);

        List<CatalogAdapter.Row> filtered = new ArrayList<>();

        for (CatalogAdapter.Row row : rows) {
            if (normalizedQuery.isEmpty()
                    || row.name.toLowerCase(Locale.ROOT)
                    .contains(normalizedQuery)) {

                filtered.add(row);
            }
        }
        adapter.submitList(filtered);
        if (normalizedQuery.isEmpty()) {
            toolbar.setSubtitle(
                    getResources().getQuantityString(
                            R.plurals.admin_catalog_entry_count,
                            rows.size(),
                            rows.size()));
        } else {
            toolbar.setSubtitle(getString(
                    R.string.admin_catalog_results,
                    filtered.size(),
                    rows.size()));
        }

        boolean empty = filtered.isEmpty();
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.layout_catalog_empty).setVisibility(empty ? View.VISIBLE : View.GONE);

        if (empty) {
            showEmptyState(view, !normalizedQuery.isEmpty());
        }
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

    private void clearList(View view) {
        rows.clear();
        adapter.submitList(null);
        toolbar.setSubtitle(null);
        list.setVisibility(View.GONE);
        view.findViewById(R.id.layout_catalog_empty).setVisibility(View.GONE);
    }

    private void showCatalogControls(View view, boolean visible) {
        int visibility = visible ? View.VISIBLE : View.GONE;
        tabs.setVisibility(visibility);
        view.findViewById(R.id.til_catalog_search).setVisibility(visibility);
        view.findViewById(R.id.btn_catalog_add).setVisibility(visibility);
    }

    private void setBusy(View view, boolean busy) {
        this.busy = busy;

        view.findViewById(R.id.progress_catalog)
                .setVisibility(busy ? View.VISIBLE : View.GONE);

        refreshAction.setEnabled(!busy);
        search.setEnabled(authorized && loaded && !busy);
        view.findViewById(R.id.btn_catalog_add).setEnabled(authorized && loaded && !busy);
    }

    private void showStatus(View view, int message) {
        TextView status = view.findViewById(R.id.tv_catalog_status);

        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    private void hideStatus(View view) {
        view.findViewById(R.id.tv_catalog_status).setVisibility(View.GONE);
    }

    private void openEditor(@Nullable CatalogAdapter.Row row) {

        if (!authorized
                || busy
                || !loaded
                || !isResumed()
                || getParentFragmentManager().isStateSaved()) {
            return;
        }

        if (row != null && row.type != selectedType) {
            return;
        }

        CatalogEditorFragment fragment =
                CatalogEditorFragment.newInstance(
                        selectedType,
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
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        outState.putInt("catalog_type", selectedType);
        outState.putString("catalog_query", query);
    }

    @Override
    public void onDestroyView() {

        requestVersion++;

        authorized = false;
        loaded = false;
        busy = false;

        rows.clear();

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