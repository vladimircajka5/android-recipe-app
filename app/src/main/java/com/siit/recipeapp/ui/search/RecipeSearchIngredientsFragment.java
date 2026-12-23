package com.siit.recipeapp.ui.search;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.local.LocalDataSeeder;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.data.model.pantry.PantryItem;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.room.RoomIngredientRepository;
import com.siit.recipeapp.data.repository.room.RoomPantryRepository;
import com.siit.recipeapp.data.repository.room.RoomProductRepository;
import com.siit.recipeapp.domain.service.RecipeIngredientAvailability;
import com.siit.recipeapp.ui.pantry.PantryFragment;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;

public final class RecipeSearchIngredientsFragment extends Fragment {
    private static final String TAG = "SearchIngredientPicker";
    private static final String START_IN_PANTRY = "start_in_pantry";
    private static final String FILTER = "ingredient_filter";
    private static final String PANTRY_MODE = "pantry_mode";
    private static final String MANUAL_IDS = "manual_ids";
    private static final String PANTRY_IDS = "pantry_ids";
    private static final String PANTRY_OWNER = "pantry_owner";

    private final Set<String> manualIds = new HashSet<>();
    private final Set<String> pantryIds = new HashSet<>();
    private FirebaseAuth auth;
    private final FirebaseAuth.AuthStateListener authListener = firebase -> {
        View root = getView();
        if (root != null && auth != null) {
            observeOwner(root);
        }
    };
    private boolean pantryMode;
    private String pantryOwner;

    private RecipeDatabase database;
    private LiveData<List<PantryItem>> pantrySource;
    private List<PantryItem> pantry;
    private List<Ingredient> ingredients;
    private Map<String, Ingredient> ingredientsById = Map.of();
    private Map<String, Product> products;
    private boolean catalogFailed;

    public RecipeSearchIngredientsFragment() {
        super(R.layout.fragment_recipe_search_ingredients);
    }

    static RecipeSearchIngredientsFragment newInstance(Bundle filter, boolean startInPantry) {
        RecipeSearchIngredientsFragment fragment = new RecipeSearchIngredientsFragment();
        Bundle args = new Bundle();
        args.putBundle(FILTER, filter);
        args.putBoolean(START_IN_PANTRY, startInPantry);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        RecipeSearchIngredientFilter filter = initialFilter();
        if (state == null) {
            pantryMode = filter.usesPantry() || requireArguments().getBoolean(START_IN_PANTRY);
            pantryOwner = filter.ownerId;
            (filter.usesPantry() ? pantryIds : manualIds).addAll(filter.selectedIds);
        } else {
            pantryMode = state.getBoolean(PANTRY_MODE);
            pantryOwner = state.getString(PANTRY_OWNER);
            manualIds.addAll(state.getStringArrayList(MANUAL_IDS));
            pantryIds.addAll(state.getStringArrayList(PANTRY_IDS));
        }
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        database = RecipeDatabase.getInstance(requireContext());
        setupToolbar(root);
        setupFields(root);
        root.findViewById(R.id.search_ingredients_edit_pantry).setOnClickListener(view ->
                ((MainActivity) requireActivity()).openProtectedFragment(new PantryFragment()));
        root.findViewById(R.id.search_ingredients_sign_in).setOnClickListener(view ->
                ((MainActivity) requireActivity()).requireVerifiedSession());
        root.findViewById(R.id.search_ingredients_select_all).setOnClickListener(view -> selectAll(root));
        root.findViewById(R.id.search_ingredients_retry).setOnClickListener(view -> loadCatalog(root));

        new RoomProductRepository(database).observeProducts().observe(getViewLifecycleOwner(), values -> {
            Map<String, Product> byId = new HashMap<>();
            for (Product product : values) {
                byId.put(product.getId(), product);
            }
            products = byId;
            render(root);
        });
        loadCatalog(root);
        observeOwner(root);
    }

    private void setupToolbar(View root) {
        MaterialToolbar toolbar = root.findViewById(R.id.search_ingredients_toolbar);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.search_ingredients_apply) {
                apply(root);
                return true;
            }
            if (item.getItemId() == R.id.search_ingredients_clear) {
                publish(new Bundle());
                return true;
            }
            return false;
        });
    }

    private void setupFields(View root) {
        EditText max = root.findViewById(R.id.search_ingredients_max_missing);
        max.setText(Integer.toString(initialFilter().maxMissing));

        Spinner source = root.findViewById(R.id.search_ingredients_source);
        ArrayAdapter<String> choices = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item,
                List.of(getString(R.string.search_ingredients_manual), getString(R.string.search_ingredients_pantry)));
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        source.setAdapter(choices);
        source.setSelection(pantryMode ? 1 : 0);
        source.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                pantryMode = position == 1;
                render(root);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        EditText query = root.findViewById(R.id.search_ingredients_query);
        query.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                render(root);
            }

            @Override
            public void afterTextChanged(Editable text) { }
        });
    }

    private RecipeSearchIngredientFilter initialFilter() {
        return new RecipeSearchIngredientFilter(requireArguments().getBundle(FILTER));
    }

    private void loadCatalog(View root) {
        catalogFailed = false;
        render(root);
        RecipeDatabase db = database;
        Executor main = ContextCompat.getMainExecutor(requireContext());
        db.getTransactionExecutor().execute(() -> {
            try {
                LocalDataSeeder.seedIngredients(db);
            } catch (RuntimeException error) {
                Log.w(TAG, "Could not load ingredient catalog", error);
                main.execute(() -> {
                    if (getView() == root) {
                        catalogFailed = true;
                        render(root);
                    }
                });
                return;
            }
            main.execute(() -> {
                if (getView() == root) {
                    new RoomIngredientRepository(db).observeIngredients().observe(getViewLifecycleOwner(),
                            values -> onCatalogChanged(root, values));
                }
            });
        });
    }

    private void onCatalogChanged(View root, List<Ingredient> values) {
        Map<String, Ingredient> byId = new HashMap<>();
        List<Ingredient> predefined = new ArrayList<>();
        for (Ingredient ingredient : values) {
            byId.put(ingredient.getId(), ingredient);
            if (ingredient.getKind() == IngredientKind.GENERIC) {
                predefined.add(ingredient);
            }
        }
        predefined.sort(Comparator.comparing(Ingredient::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Ingredient::getId));
        ingredients = predefined;
        ingredientsById = byId;
        render(root);
    }

    private void observeOwner(View root) {
        String owner = UserDataSession.currentOwnerId(requireContext());
        if (!Objects.equals(owner, pantryOwner)) {
            if (pantrySource != null) {
                pantrySource.removeObservers(getViewLifecycleOwner());
                pantrySource = null;
            }
            pantryOwner = owner;
            pantry = null;
            pantryIds.clear();
        }
        if (owner != null && pantrySource == null) {
            pantrySource = new RoomPantryRepository(database, requireContext().getApplicationContext()).observeItems();
            pantrySource.observe(getViewLifecycleOwner(), items -> {
                pantry = items;
                pantryIds.retainAll(usableIds(LocalDate.now()));
                render(root);
            });
        }
        render(root);
    }

    private void render(View root) {
        boolean signedInPantry = pantryMode && pantryOwner != null;
        boolean signInNeeded = pantryMode && pantryOwner == null;
        root.findViewById(R.id.search_ingredients_pantry_actions).setVisibility(signedInPantry ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.search_ingredients_sign_in).setVisibility(signInNeeded ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.search_ingredients_query_layout).setVisibility(signInNeeded ? View.GONE : View.VISIBLE);
        root.findViewById(R.id.search_ingredients_retry).setVisibility(catalogFailed ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.search_ingredients_select_all).setEnabled(ready());

        MaterialToolbar toolbar = root.findViewById(R.id.search_ingredients_toolbar);
        toolbar.getMenu().findItem(R.id.search_ingredients_apply).setEnabled(ready());
        toolbar.getMenu().findItem(R.id.search_ingredients_clear).setVisible(initialFilter().enabled);
        updateSelectedCount(root);

        LinearLayout rows = root.findViewById(R.id.search_ingredients_choices);
        rows.removeAllViews();
        TextView status = root.findViewById(R.id.search_ingredients_status);
        status.setVisibility(View.VISIBLE);
        if (signInNeeded) {
            status.setText(R.string.search_pantry_sign_in_message);
        } else if (catalogFailed) {
            status.setText(R.string.search_ingredients_load_failed);
        } else if (!ready()) {
            status.setText(R.string.search_ingredients_loading);
        } else {
            EditText query = root.findViewById(R.id.search_ingredients_query);
            String needle = query.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (pantryMode) {
                showPantryRows(root, rows, needle);
            } else {
                for (Ingredient ingredient : ingredients) {
                    if (matches(ingredient.getName(), needle)) {
                        addRow(root, rows, ingredient.getId(), ingredient.getName(), true);
                    }
                }
            }
            status.setText(pantryMode && pantry.isEmpty() ? R.string.pantry_empty : R.string.search_no_ingredients);
            status.setVisibility(rows.getChildCount() == 0 ? View.VISIBLE : View.GONE);
        }
    }

    private void showPantryRows(View root, LinearLayout rows, String needle) {
        LocalDate today = LocalDate.now();
        pantryIds.retainAll(usableIds(today));
        updateSelectedCount(root);
        for (PantryItem item : pantry) {
            Ingredient ingredient = ingredientsById.get(item.getIngredientId());
            String name = ingredient == null ? item.getIngredientId() : ingredient.getName();
            String brand = item.getBrand();
            if (brand != null && !brand.isBlank()) {
                name += " · " + brand;
            }
            if (!matches(name, needle)) {
                continue;
            }
            boolean expired = RecipeIngredientAvailability.isExpired(item, today);
            String details = quantityLabel(item);
            if (item.getExpirationDate() != null) {
                details += " · " + getString(expired ? R.string.pantry_expired_value : R.string.pantry_expiry_value,
                        item.getExpirationDate());
            }
            addRow(root, rows, item.getId(), name + "\n" + details, !expired);
        }
    }

    private String quantityLabel(PantryItem item) {
        if (item.getQuantity() == null) {
            return getString(R.string.search_quantity_unknown);
        }
        NumberFormat format = NumberFormat.getNumberInstance();
        String quantity = format.format(item.getQuantity());
        if (item.getProductId() == null) {
            return quantity + " " + item.getUnitId();
        }
        Product product = products.get(item.getProductId());
        if (product == null || product.getPackageQuantity() == null) {
            return getString(R.string.pantry_package_count, quantity) + " · " + getString(R.string.search_quantity_unknown);
        }
        return getString(R.string.pantry_package_amount, quantity,
                format.format(product.getPackageQuantity()), product.getUnitId());
    }

    private void addRow(View root, LinearLayout rows, String id, String label, boolean enabled) {
        MaterialCheckBox row = new MaterialCheckBox(requireContext());
        row.setText(label);
        row.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        row.setEnabled(enabled);
        Set<String> selected = selectedIds();
        row.setChecked(enabled && selected.contains(id));
        row.setOnCheckedChangeListener((button, checked) -> {
            if (checked) {
                selected.add(id);
            } else {
                selected.remove(id);
            }
            updateSelectedCount(root);
        });
        rows.addView(row, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private Set<String> selectedIds() {
        return pantryMode ? pantryIds : manualIds;
    }

    private void updateSelectedCount(View root) {
        TextView selected = root.findViewById(R.id.search_ingredients_selected);
        selected.setVisibility(pantryMode && pantryOwner == null ? View.GONE : View.VISIBLE);
        selected.setText(getString(R.string.search_selected_ingredients, selectedIds().size()));
    }

    private Set<String> usableIds(LocalDate today) {
        Set<String> ids = new HashSet<>();
        for (PantryItem item : pantry) {
            if (!RecipeIngredientAvailability.isExpired(item, today)) {
                ids.add(item.getId());
            }
        }
        return ids;
    }

    private void selectAll(View root) {
        pantryIds.addAll(usableIds(LocalDate.now()));
        render(root);
    }

    private boolean ready() {
        return ingredients != null && !catalogFailed
                && (!pantryMode || (pantryOwner != null && pantry != null && products != null));
    }

    private static boolean matches(String name, String needle) {
        return name.toLowerCase(Locale.ROOT).contains(needle);
    }

    private void apply(View root) {
        observeOwner(root);
        if (!ready()) {
            return;
        }
        EditText max = root.findViewById(R.id.search_ingredients_max_missing);
        String text = max.getText().toString().trim();
        int maximum;
        try {
            maximum = text.isEmpty() ? 0 : Integer.parseInt(text);
            if (maximum < 0 || maximum > 999) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException invalid) {
            max.setError(getString(R.string.search_number_error));
            max.requestFocus();
            return;
        }
        publish(RecipeSearchIngredientFilter.values(pantryMode ? pantryOwner : null, selectedIds(), maximum));
    }

    private void publish(Bundle filter) {
        getParentFragmentManager().setFragmentResult(RecipeSearchIngredientFilter.RESULT, filter);
        getParentFragmentManager().popBackStack();
    }

    @Override
    public void onStart() {
        super.onStart();
        observeOwner(requireView());
        if (!FirebaseApp.getApps(requireContext()).isEmpty()) {
            auth = FirebaseAuth.getInstance();
            auth.addAuthStateListener(authListener);
        }
    }

    @Override
    public void onStop() {
        if (auth != null) {
            auth.removeAuthStateListener(authListener);
            auth = null;
        }
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(PANTRY_MODE, pantryMode);
        state.putString(PANTRY_OWNER, pantryOwner);
        state.putStringArrayList(MANUAL_IDS, new ArrayList<>(manualIds));
        state.putStringArrayList(PANTRY_IDS, new ArrayList<>(pantryIds));
    }

    @Override
    public void onDestroyView() {
        pantrySource = null;
        pantry = null;
        ingredients = null;
        ingredientsById = Map.of();
        products = null;
        super.onDestroyView();
    }
}
