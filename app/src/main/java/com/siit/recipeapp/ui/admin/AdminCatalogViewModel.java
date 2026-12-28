package com.siit.recipeapp.ui.admin;

import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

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

public final class AdminCatalogViewModel extends ViewModel {

    private static final String TYPE = "catalog_type";
    private static final String QUERY = "catalog_query";

    enum Status { CHECKING, DENIED, ROLE_ERROR, LOADING, READY, LOAD_ERROR }

    static final class State {
        final Status status;
        final List<CatalogRow> rows;
        final int total;
        final boolean searching;

        State(Status status, List<CatalogRow> rows, int total, boolean searching) {
            this.status = status;
            this.rows = rows;
            this.total = total;
            this.searching = searching;
        }

        boolean busy() {
            return status == Status.CHECKING || status == Status.LOADING;
        }

        boolean authorized() {
            return status == Status.LOADING || status == Status.READY || status == Status.LOAD_ERROR;
        }
    }

    private final CatalogRepository repository = AppRepositories.createCatalogRepository();
    private final AuthRepository auth = new FirebaseAuthRepository();
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final SavedStateHandle saved;
    private List<CatalogRow> allRows = List.of();
    private int requestVersion;
    private int selectedType;
    private String query;
    private String owner;
    private boolean returningFromEditor;

    public AdminCatalogViewModel(SavedStateHandle saved) {
        this.saved = saved;
        Integer type = saved.get(TYPE);
        selectedType = type == null || type < 0 || type > 4 ? 0 : type;
        String restored = saved.get(QUERY);
        query = restored == null ? "" : restored;
    }

    LiveData<State> state() {
        return state;
    }

    int selectedType() {
        return selectedType;
    }

    String query() {
        return query;
    }

    void open() {
        if (returningFromEditor || state.getValue() == null || !sameOwner()) {
            returningFromEditor = false;
            refresh();
        }
    }

    boolean beginEdit(CatalogRow row) {
        State current = state.getValue();
        if (current == null || current.status != Status.READY || returningFromEditor
                || (row != null && !current.rows.contains(row))) {
            return false;
        }
        if (!sameOwner()) {
            refresh();
            return false;
        }
        returningFromEditor = true;
        return true;
    }

    void refresh() {
        int version = ++requestVersion;
        owner = auth.getOwnerId();
        allRows = List.of();
        if (owner == null) {
            publish(Status.DENIED);
            return;
        }
        publish(Status.CHECKING);
        auth.getCurrentRole(new AuthRepository.RoleCallback() {
            @Override
            public void onSuccess(UserRole role) {
                if (!isCurrent(version)) return;
                if (role == UserRole.ADMIN) {
                    loadCatalog();
                } else {
                    publish(Status.DENIED);
                }
            }

            @Override
            public void onError(String message) {
                if (isCurrent(version)) publish(Status.ROLE_ERROR);
            }
        });
    }

    void selectType(int type) {
        if (type < 0 || type > 4 || type == selectedType) return;
        selectedType = type;
        saved.set(TYPE, type);
        query = "";
        saved.set(QUERY, query);
        State current = state.getValue();
        if (current != null && current.authorized()) {
            if (sameOwner()) loadCatalog();
            else refresh();
        }
    }

    void search(String value) {
        if (value.equals(query)) return;
        query = value;
        saved.set(QUERY, query);
        State current = state.getValue();
        if (current != null && current.status == Status.READY) publish(Status.READY);
    }

    private boolean sameOwner() {
        return owner != null && owner.equals(auth.getOwnerId());
    }

    private boolean isCurrent(int version) {
        if (version != requestVersion) return false;
        if (sameOwner()) return true;
        allRows = List.of();
        publish(Status.DENIED);
        return false;
    }

    private void loadCatalog() {
        int version = ++requestVersion;
        allRows = List.of();
        publish(Status.LOADING);
        switch (selectedType) {
            case 0:
                repository.getIngredientCategories(listCallback(
                        version,
                        IngredientCategory::getId,
                        IngredientCategory::getName,
                        IngredientCategory::getDescription));
                break;

            case 1:
                repository.getAllergens(listCallback(
                        version,
                        Allergen::getId,
                        Allergen::getName,
                        Allergen::getDescription));
                break;

            case 2:
                repository.getMealTypes(listCallback(
                        version,
                        MealType::getId,
                        MealType::getName,
                        MealType::getDescription));
                break;

            case 3:
                repository.getDishTypes(listCallback(
                        version,
                        DishType::getId,
                        DishType::getName,
                        DishType::getDescription));
                break;

            case 4:
                repository.getDietTypes(listCallback(
                        version,
                        DietType::getId,
                        DietType::getName,
                        DietType::getDescription));
                break;
        }
    }

    private <T> CatalogRepository.Callback<List<T>> listCallback(
            int version,
            Function<T, String> idOf,
            Function<T, String> nameOf,
            Function<T, String> descriptionOf) {

        return new CatalogRepository.Callback<List<T>>() {
            @Override
            public void onSuccess(List<T> entries) {
                if (!isCurrent(version)) return;
                List<CatalogRow> rows = new ArrayList<>();
                for (T entry : entries) {
                    rows.add(new CatalogRow(selectedType, idOf.apply(entry),
                            nameOf.apply(entry), descriptionOf.apply(entry)));
                }
                allRows = List.copyOf(rows);
                publish(Status.READY);
            }

            @Override
            public void onError(Exception error) {
                if (!isCurrent(version)) return;
                Log.e("AdminCatalog", "Could not load catalog", error);
                publish(Status.LOAD_ERROR);
            }
        };
    }

    private void publish(Status status) {
        String key = query.trim().toLowerCase(Locale.ROOT);
        List<CatalogRow> visible = allRows;
        if (!key.isEmpty()) {
            List<CatalogRow> matches = new ArrayList<>();
            for (CatalogRow row : allRows) {
                if (row.name.toLowerCase(Locale.ROOT).contains(key)) matches.add(row);
            }
            visible = List.copyOf(matches);
        }
        state.setValue(new State(status, visible, allRows.size(), !key.isEmpty()));
    }

    @Override
    protected void onCleared() {
        requestVersion++;
        super.onCleared();
    }
}
