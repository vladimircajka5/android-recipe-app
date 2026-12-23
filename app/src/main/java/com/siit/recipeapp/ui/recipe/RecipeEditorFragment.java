package com.siit.recipeapp.ui.recipe;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.CurrentProfile;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.catalog.DietType;
import com.siit.recipeapp.data.model.catalog.DishType;
import com.siit.recipeapp.data.model.catalog.MealType;
import com.siit.recipeapp.data.model.ingredient.Ingredient;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.ingredient.MeasurementUnit;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.media.MediaPurpose;
import com.siit.recipeapp.data.model.media.MediaType;
import com.siit.recipeapp.data.model.recipe.PreparationType;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.CatalogService;
import com.siit.recipeapp.domain.service.IngredientService;
import com.siit.recipeapp.domain.service.ProfileService;
import com.siit.recipeapp.domain.service.RecipeService;
import com.siit.recipeapp.domain.validation.RecipeValidator;
import com.siit.recipeapp.ui.preview.IngredientPreviewCatalog;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

public class RecipeEditorFragment extends Fragment {

    // Argumenti

    private static final String ARG_RECIPE_ID = "recipeId";
    private static final String ARG_MODIFICATION = "modification";
    private static final String ARG_SAVED_SOURCE = "savedSource";


    // Svojstva

    private final List<DishType> dishTypes = new ArrayList<>();
    private final List<MealType> mealTypes = new ArrayList<>();
    private final List<DietType> dietTypes = new ArrayList<>();
    private final List<Allergen> allergens = new ArrayList<>();
    private final List<Ingredient> ingredients = new ArrayList<>();
    private final List<MeasurementUnit> units = new ArrayList<>();
    private final List<String> countries = new ArrayList<>();

    private Recipe original;
    private CurrentProfile author;
    private String draftId;
    private LocalDateTime createdAt;
    private boolean allergensLoaded;
    private boolean allergensFailed;
    private boolean ready;
    private boolean saving;
    private Bundle pendingState;
    private final ArrayList<Uri> pendingGalleryPhotos = new ArrayList<>();
    private final ArrayList<Uri> pendingStepPhotos = new ArrayList<>();
    private String stepPhotoTarget;


    // Veze

    private CatalogService catalogService;
    private IngredientService ingredientService;
    private ProfileService profileService;
    private RecipeService recipeService;
    private RecipeMediaGallery gallery;
    private final ActivityResultLauncher<PickVisualMediaRequest> pickGalleryPhotos =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(),
                    this::onGalleryPhotosPicked);
    private final ActivityResultLauncher<PickVisualMediaRequest> pickStepPhotos =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(),
                    this::onStepPhotosPicked);

    private EditText etName;
    private EditText etDescription;
    private EditText etServings;
    private EditText etPreparationTime;
    private Spinner spDishType;
    private Spinner spMealType;
    private Spinner spDietType;
    private MaterialAutoCompleteTextView etOriginCountry;
    private EditText etOriginRegion;
    private EditText etOriginCity;
    private EditText etStory;
    private EditText etModificationDescription;
    private TextInputLayout modificationInput;
    private TextView tvAllergens;
    private LinearLayout llIngredients;
    private LinearLayout llSteps;
    private Button btnSave;
    private Button btnCancel;


    // Constructor

    public RecipeEditorFragment() {
    }

    public static RecipeEditorFragment newInstance(String recipeId) {

        RecipeEditorFragment fragment = new RecipeEditorFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_RECIPE_ID, recipeId);
        fragment.setArguments(arguments);
        return fragment;
    }


    public static RecipeEditorFragment newModification(String recipeId, boolean saved) {
        RecipeEditorFragment fragment = newInstance(recipeId);
        fragment.requireArguments().putBoolean(ARG_MODIFICATION, true);
        fragment.requireArguments().putBoolean(ARG_SAVED_SOURCE, saved);
        return fragment;
    }

    private boolean isModification() {
        return getArguments() != null && getArguments().getBoolean(ARG_MODIFICATION);
    }

    private boolean isEditing() {
        return original != null && !isModification();
    }


    // ===== Lifecycle =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_recipe_editor, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        // ===== Povezivanje =====

        etName = view.findViewById(R.id.et_recipe_editor_name);
        etDescription = view.findViewById(R.id.et_recipe_editor_description);
        etServings = view.findViewById(R.id.et_recipe_editor_servings);
        etPreparationTime = view.findViewById(R.id.et_recipe_editor_time);
        spDishType = view.findViewById(R.id.sp_recipe_editor_dish_type);
        spMealType = view.findViewById(R.id.sp_recipe_editor_meal_type);
        spDietType = view.findViewById(R.id.sp_recipe_editor_diet_type);
        etOriginCountry = view.findViewById(R.id.et_recipe_editor_origin_country);
        etOriginRegion = view.findViewById(R.id.et_recipe_editor_origin_region);
        etOriginCity = view.findViewById(R.id.et_recipe_editor_origin_city);
        etStory = view.findViewById(R.id.et_recipe_editor_story);
        etModificationDescription = view.findViewById(R.id.et_recipe_editor_modification_description);
        modificationInput = view.findViewById(R.id.til_recipe_editor_modification_description);
        tvAllergens = view.findViewById(R.id.tv_recipe_editor_allergens);
        llIngredients = view.findViewById(R.id.ll_recipe_editor_ingredients);
        llSteps = view.findViewById(R.id.ll_recipe_editor_steps);
        btnSave = view.findViewById(R.id.btn_recipe_editor_save);
        btnCancel = view.findViewById(R.id.btn_recipe_editor_cancel);
        Button btnAddIngredient = view.findViewById(R.id.btn_recipe_editor_add_ingredient);
        Button btnAddStep = view.findViewById(R.id.btn_recipe_editor_add_step);

        catalogService = AppRepositories.createCatalogService(
                AppRepositories.createCatalogRepository());
        ingredientService = AppRepositories.createIngredientService(requireContext());
        profileService = AppRepositories.createProfileService(requireContext());
        recipeService = AppRepositories.createRecipeService(requireContext());
        gallery = new RecipeMediaGallery(view.findViewById(R.id.recipe_editor_gallery),
                true, this::openGalleryPhotoPicker);
        if (savedInstanceState != null) {
            ArrayList<Uri> restoredPhotos = savedInstanceState.getParcelableArrayList(
                    "pendingGalleryPhotos", Uri.class);
            if (restoredPhotos != null) {
                pendingGalleryPhotos.clear();
                pendingGalleryPhotos.addAll(restoredPhotos);
            }
            stepPhotoTarget = savedInstanceState.getString("stepPhotoTarget");
            ArrayList<Uri> restoredStepPhotos = savedInstanceState.getParcelableArrayList(
                    "pendingStepPhotos", Uri.class);
            if (restoredStepPhotos != null) {
                pendingStepPhotos.clear();
                pendingStepPhotos.addAll(restoredStepPhotos);
            }
        }

        // ===== Navigacija =====

        btnCancel.setOnClickListener(v -> getParentFragmentManager().popBackStack());

        // ===== Funkcionalnosti =====

        ready = false;
        saving = false;
        allergens.clear();
        allergensLoaded = false;
        allergensFailed = false;
        tvAllergens.setText(R.string.recipe_editor_allergens_loading);
        btnSave.setEnabled(false);
        btnAddIngredient.setOnClickListener(v -> {
            if (ready && !saving) addIngredient();
        });
        btnAddStep.setOnClickListener(v -> {
            if (ready && !saving) addStep();
        });
        btnSave.setOnClickListener(v -> {
            if (!ready || saving) return;
            if (!isEditing()) {
                saveRecipe(view);
            } else {
                new MaterialAlertDialogBuilder(requireContext())
                        .setMessage(R.string.recipe_editor_update_confirm)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.recipe_editor_update,
                                (dialog, which) -> saveRecipe(view))
                        .show();
            }
        });

        setupOriginCountries();
        Bundle state = savedInstanceState == null ? pendingState
                : savedInstanceState.getBundle("form");
        pendingState = state;
        loadEditor(view, state);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (ready && gallery != null) {
            pendingState = captureState();
        }
        outState.putBundle("form", pendingState);
        outState.putParcelableArrayList("pendingGalleryPhotos", pendingGalleryPhotos);
        outState.putString("stepPhotoTarget", stepPhotoTarget);
        outState.putParcelableArrayList("pendingStepPhotos", pendingStepPhotos);
    }

    @Override
    public void onPause() {
        if (gallery != null) gallery.pause();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        if (ready && gallery != null) pendingState = captureState();
        if (gallery != null) gallery.stop();
        gallery = null;
        ready = false;
        super.onDestroyView();
    }


    // ===== Fotografije recepta =====

    private void openGalleryPhotoPicker() {
        if (!ready || saving) return;

        pickGalleryPhotos.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void onGalleryPhotosPicked(List<Uri> uris) {
        if (uris.isEmpty() || !isAdded()) return;

        boolean accessFailed = false;
        for (Uri uri : uris) {
            try {
                requireContext().getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                pendingGalleryPhotos.add(uri);
            } catch (SecurityException error) {
                accessFailed = true;
            }
        }

        applyPendingGalleryPhotos();
        if (accessFailed) {
            showMessage(getString(R.string.recipe_media_photo_access_error));
        }
    }

    private void applyPendingGalleryPhotos() {
        if (!ready || gallery == null) return;

        for (Uri uri : pendingGalleryPhotos) {
            gallery.addPhoto(uri);
        }
        pendingGalleryPhotos.clear();
    }


    // ===== Ucitavanje recepta i autora =====

    private void loadEditor(View view, Bundle state) {

        String recipeId = getArguments() == null ? null
                : getArguments().getString(ARG_RECIPE_ID);

        boolean modification = isModification();
        boolean savedSource = getArguments() != null
                && getArguments().getBoolean(ARG_SAVED_SOURCE);

        // Ne dozvoli unos dok se ne ucitaju postojeci podaci.
        View content = view.findViewById(R.id.sv_recipe_editor);
        content.setVisibility(View.INVISIBLE);
        RecipeService recipes = recipeService;
        ProfileService profiles = profileService;
        IngredientService ingredientCatalog = ingredientService;
        Handler handler = new Handler(Looper.getMainLooper());

        new Thread(() -> {
            try {
                Recipe loaded = null;
                if (recipeId != null) {
                    loaded = modification && !savedSource
                            ? recipes.findPublicRecipe(recipeId) : recipes.findRecipe(recipeId);
                }
                CurrentProfile current = profiles.getCurrentProfile();

                if (current == null || (recipeId != null && (loaded == null
                        || (!modification && !current.getUserId().equals(loaded.getAuthorId()))))) {
                    throw new IllegalStateException();
                }

                List<Ingredient> loadedIngredients = ingredientCatalog.getIngredients();

                Recipe source = loaded;
                handler.post(() -> {
                    if (!isAdded() || getView() != view) return;
                    ingredients.clear();
                    ingredients.addAll(loadedIngredients);
                    units.clear();
                    units.addAll(IngredientPreviewCatalog.UNITS);
                    original = source;
                    author = current;
                    draftId = isEditing() ? original.getId() : UUID.randomUUID().toString();
                    createdAt = isEditing() ? original.getCreatedAt() : LocalDateTime.now();
                    if (original != null) fillRecipe(original);
                    if (state != null) restoreForm(state);
                    loadCatalogs(view, state);
                    ready = true;
                    applyPendingGalleryPhotos();
                    applyPendingStepPhotos();
                    content.setVisibility(View.VISIBLE);
                    btnSave.setEnabled(true);
                });
            } catch (Exception error) {
                handler.post(() -> {
                    if (!isAdded() || getView() != view) return;
                    content.setVisibility(View.VISIBLE);
                    showMessage(getString(R.string.recipe_editor_unavailable));
                });
            }
        }).start();
    }

    private void fillRecipe(Recipe recipe) {

        TextView title = requireView().findViewById(R.id.tv_recipe_editor_title);
        title.setText(isModification() ? R.string.recipe_editor_modify_title
                : R.string.recipe_editor_edit_title);
        btnSave.setText(isModification() ? R.string.recipe_editor_save_modification
                : R.string.recipe_editor_update);
        boolean showModification = isModification() || recipe.getOriginalRecipeId() != null;
        modificationInput.setVisibility(showModification ? View.VISIBLE : View.GONE);
        etModificationDescription.setText(isModification() ? "" : recipe.getModificationDescription());
        etName.setText(recipe.getTitle());
        etDescription.setText(recipe.getDescription());
        etServings.setText(String.valueOf(recipe.getServings()));
        etPreparationTime.setText(String.valueOf(recipe.getPreparationMinutes()));
        etStory.setText(recipe.getStory());

        Location origin = recipe.getOrigin();
        if (origin != null) {
            etOriginCountry.setText(origin.getCountry(), false);
            etOriginRegion.setText(origin.getRegion());
            etOriginCity.setText(origin.getCity());
        }

        gallery.setRecipe(recipe);
        fillIngredients(recipe.getIngredients());
        for (RecipeStep step : recipe.getSteps()) {
            View row = addStep();
            EditText titleInput = row.findViewById(R.id.et_recipe_step_title);
            EditText description = row.findViewById(R.id.et_recipe_step_description);
            EditText duration = row.findViewById(R.id.et_recipe_step_duration);
            Spinner type = row.findViewById(R.id.sp_recipe_step_type);
            titleInput.setText(step.getTitle());
            description.setText(step.getDescription());
            duration.setText(step.getDurationMinutes() == null ? ""
                    : String.valueOf(step.getDurationMinutes()));
            stepPhotos(row).photos.addAll(step.getPhotos());
            renderStepPhotos(row);
            type.setSelection(step.getPreparationType().ordinal());
        }
    }


    // ===== Katalozi =====

    private void loadCatalogs(View view, Bundle state) {

        DishType dish = original == null ? null : original.getDishType();
        MealType meal = original == null ? null : original.getMealType();
        DietType diet = original == null ? null : original.getDietType();

        String dishId = state != null ? state.getString("dish") : dish == null ? null : dish.getId();
        String mealId = state != null ? state.getString("meal") : meal == null ? null : meal.getId();
        String dietId = state != null ? state.getString("diet") : diet == null ? null : diet.getId();

        // Postojeci recept zadrzava sacuvane tipove i kada nema interneta.
        fillCatalog(spDishType, dishTypes, Collections.emptyList(), dish, dishId,
                DishType::getId, DishType::getName);
        fillCatalog(spMealType, mealTypes, Collections.emptyList(), meal, mealId,
                MealType::getId, MealType::getName);
        fillCatalog(spDietType, dietTypes, Collections.emptyList(), diet, dietId,
                DietType::getId, DietType::getName);

        catalogService.getDishTypes(values -> {
            if (getView() != view) return;
            fillCatalog(spDishType, dishTypes, values, dish,
                    selectedId(spDishType, dishTypes, DishType::getId, dishId),
                    DishType::getId, DishType::getName);
        }, error -> showCatalogError(view));

        catalogService.getMealTypes(values -> {
            if (getView() != view) return;
            fillCatalog(spMealType, mealTypes, values, meal,
                    selectedId(spMealType, mealTypes, MealType::getId, mealId),
                    MealType::getId, MealType::getName);
        }, error -> showCatalogError(view));

        catalogService.getDietTypes(values -> {
            if (getView() != view) return;
            fillCatalog(spDietType, dietTypes, values, diet,
                    selectedId(spDietType, dietTypes, DietType::getId, dietId),
                    DietType::getId, DietType::getName);
        }, error -> showCatalogError(view));

        catalogService.getAllergens(values -> {
            if (getView() != view) return;
            allergens.clear();
            allergens.addAll(values);
            allergensLoaded = true;
            updateAllergens();
        }, error -> {
            if (getView() != view) return;
            allergensFailed = true;
            updateAllergens();
        });
    }

    // Izbor se cuva po ID-u, ne po nazivu ili poziciji u udaljenoj listi.
    private <T> void fillCatalog(Spinner spinner, List<T> target, List<T> values,
                                 T previous, String selected, Function<T, String> id,
                                 Function<T, String> name) {

        target.clear();
        target.addAll(values);
        if (previous != null) {
            boolean found = false;
            for (T value : target) {
                if (id.apply(value).equals(id.apply(previous))) found = true;
            }
            if (!found) target.add(previous);
        }

        List<String> names = new ArrayList<>();
        names.add(getString(R.string.recipe_editor_select_type));
        int position = 0;
        for (int i = 0; i < target.size(); i++) {
            T value = target.get(i);
            names.add(name.apply(value));
            if (Objects.equals(id.apply(value), selected)) position = i + 1;
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(position);
    }

    private <T> T selectedValue(Spinner spinner, List<T> values) {
        int position = spinner.getSelectedItemPosition() - 1;
        return position >= 0 && position < values.size() ? values.get(position) : null;
    }

    private <T> String selectedId(Spinner spinner, List<T> values,
                                  Function<T, String> id, String fallback) {
        T value = selectedValue(spinner, values);
        return value == null ? fallback : id.apply(value);
    }

    private void showCatalogError(View view) {
        if (getView() == view) showMessage(getString(R.string.recipe_editor_catalog_error));
    }


    // ===== Poreklo recepta =====

    private void setupOriginCountries() {
        countries.clear();
        for (String code : Locale.getISOCountries()) {
            Locale locale = new Locale.Builder().setRegion(code).build();
            countries.add(locale.getDisplayCountry(Locale.ENGLISH));
        }
        Collections.sort(countries);
        etOriginCountry.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_dropdown_item_1line, countries));
        etOriginCountry.setThreshold(1);
        etOriginCountry.setOnClickListener(v -> etOriginCountry.showDropDown());
    }

    private Location readOrigin() {
        String country = text(etOriginCountry);
        String region = text(etOriginRegion);
        String city = text(etOriginCity);
        if (!country.isEmpty() && !countries.contains(country)) {
            throw new IllegalArgumentException(getString(R.string.recipe_editor_invalid_country));
        }
        if (country.isEmpty() && region.isEmpty() && city.isEmpty()) return null;

        Location previous = original == null ? null : original.getOrigin();
        if (previous != null && country.equals(orEmpty(previous.getCountry()))
                && region.equals(orEmpty(previous.getRegion()))
                && city.equals(orEmpty(previous.getCity()))) return previous;

        return new Location(country, region, city, null, null);
    }


    // ===== Sastojci =====

    private View addIngredient() {

        View row = getLayoutInflater().inflate(R.layout.item_recipe_editor_ingredient,
                llIngredients, false);
        row.setSaveFromParentEnabled(false);
        Spinner spIngredient = row.findViewById(R.id.sp_recipe_ingredient);
        Spinner spUnit = row.findViewById(R.id.sp_recipe_ingredient_unit);
        Button btnRemove = row.findViewById(R.id.btn_recipe_ingredient_remove);

        List<String> ingredientNames = new ArrayList<>();
        ingredientNames.add(getString(R.string.recipe_editor_select_ingredient));
        for (Ingredient ingredient : ingredients) {
            ingredientNames.add(ingredient.getName());
        }

        ArrayAdapter<String> ingredientAdapter = new ArrayAdapter<String>(requireContext(),
                android.R.layout.simple_spinner_item, ingredientNames) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView,
                                @NonNull ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                colorIngredient((TextView) view, position);
                return view;
            }

            @Override
            public View getDropDownView(int position, @Nullable View convertView,
                                        @NonNull ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                colorIngredient((TextView) view, position);
                return view;
            }
        };
        ingredientAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spIngredient.setAdapter(ingredientAdapter);

        List<String> unitNames = new ArrayList<>();
        unitNames.add(getString(R.string.recipe_editor_select_unit));
        for (MeasurementUnit unit : units) {
            unitNames.add(unit.toString());
        }

        ArrayAdapter<String> unitAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, unitNames);
        unitAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spUnit.setAdapter(unitAdapter);

        spIngredient.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateAllergens();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                updateAllergens();
            }
        });

        btnRemove.setOnClickListener(v -> {
            if (saving) return;
            llIngredients.removeView(row);
            updateAllergens();
        });
        llIngredients.addView(row);
        updateAllergens();
        return row;
    }


    // Brendirane namirnice imaju drugaciju boju teksta.
    private void colorIngredient(TextView view, int position) {
        boolean branded = position > 0 && position <= ingredients.size()
                && ingredients.get(position - 1).getKind() == IngredientKind.BRANDED;
        view.setTextColor(view.getContext().getColor(
                branded ? R.color.app_primary : R.color.app_text));
    }


    // Za prikaz alergena dovoljan je izbor namirnice.
    private void updateAllergens() {
        if (getView() == null) return;
        if (!allergensLoaded) {
            tvAllergens.setText(allergensFailed ? R.string.recipe_editor_allergens_error
                    : R.string.recipe_editor_allergens_loading);
            return;
        }

        List<RecipeIngredient> selected = new ArrayList<>();
        for (int i = 0; i < llIngredients.getChildCount(); i++) {
            View row = llIngredients.getChildAt(i);
            Spinner spinner = row.findViewById(R.id.sp_recipe_ingredient);
            Ingredient ingredient = selectedValue(spinner, ingredients);
            if (ingredient != null) {
                selected.add(new RecipeIngredient(null, ingredient, null));
            }
        }

        if (selected.isEmpty()) {
            tvAllergens.setText(R.string.recipe_editor_allergens_no_ingredients);
            return;
        }

        try {
            List<Allergen> detected = recipeService.detectAllergens(selected, allergens);
            boolean unknown = RecipeService.hasUnknownAllergens(selected);
            StringBuilder result = new StringBuilder();
            for (Allergen allergen : detected) {
                if (result.length() > 0) result.append(", ");
                result.append(allergen.getName());
            }
            if (unknown) {
                if (result.length() > 0) result.append('\n');
                result.append(getString(R.string.recipe_editor_allergens_unknown));
            } else if (detected.isEmpty()) {
                result.append(getString(R.string.recipe_editor_allergens_none));
            }
            tvAllergens.setText(result.toString());
        } catch (IllegalArgumentException error) {
            tvAllergens.setText(error.getMessage());
        }
    }

    private List<RecipeIngredient> readIngredients() {

        List<RecipeIngredient> result = new ArrayList<>();

        for (int i = 0; i < llIngredients.getChildCount(); i++) {
            View row = llIngredients.getChildAt(i);
            Spinner spIngredient = row.findViewById(R.id.sp_recipe_ingredient);
            Spinner spUnit = row.findViewById(R.id.sp_recipe_ingredient_unit);
            String quantityText = text(row.findViewById(R.id.et_recipe_ingredient_quantity));

            Ingredient ingredient = selectedValue(spIngredient, ingredients);
            MeasurementUnit unit = selectedValue(spUnit, units);
            Double quantity = quantityText.isEmpty() ? null
                    : Double.valueOf(quantityText.replace(',', '.'));

            RecipeIngredient value = new RecipeIngredient(quantity, ingredient, unit);
            if (!RecipeValidator.isIngredientValid(value)) {
                throw new IllegalArgumentException("Invalid ingredient in row " + (i + 1) + ".");
            }
            result.add(value);
        }

        return result;
    }

    private void fillIngredients(List<RecipeIngredient> savedIngredients) {

        // Zadrzi sacuvane namirnice i jedinice koje vise nisu u katalogu.
        for (RecipeIngredient value : savedIngredients) {
            Ingredient ingredient = value.getIngredient();
            MeasurementUnit unit = value.getUnit();

            if (findPosition(ingredients, ingredient.getId(), Ingredient::getId) == 0) {
                ingredients.add(ingredient);
            }
            if (unit != null && findPosition(units, unit.getId(), MeasurementUnit::getId) == 0) {
                units.add(unit);
            }
        }

        llIngredients.removeAllViews();
        for (RecipeIngredient value : savedIngredients) {
            View row = addIngredient();
            Spinner spIngredient = row.findViewById(R.id.sp_recipe_ingredient);
            Spinner spUnit = row.findViewById(R.id.sp_recipe_ingredient_unit);
            EditText quantity = row.findViewById(R.id.et_recipe_ingredient_quantity);

            spIngredient.setSelection(findPosition(ingredients,
                    value.getIngredient().getId(), Ingredient::getId));
            if (value.getUnit() != null) {
                spUnit.setSelection(findPosition(units,
                        value.getUnit().getId(), MeasurementUnit::getId));
            }
            quantity.setText(value.getQuantity() == null ? "" : String.valueOf(value.getQuantity()));
        }
    }

    private <T> int findPosition(List<T> values, String selectedId, Function<T, String> id) {
        for (int i = 0; i < values.size(); i++) {
            if (Objects.equals(id.apply(values.get(i)), selectedId)) {
                return i + 1;
            }
        }
        return 0;
    }


    // ===== Koraci pripreme =====

    private View addStep() {

        View row = getLayoutInflater().inflate(R.layout.item_recipe_editor_step, llSteps, false);
        row.setSaveFromParentEnabled(false);
        row.setTag(new StepPhotoState(UUID.randomUUID().toString()));
        Button btnAddPhotos = row.findViewById(R.id.btn_recipe_step_add_photos);
        btnAddPhotos.setOnClickListener(v -> openStepPhotoPicker(row));
        Spinner spType = row.findViewById(R.id.sp_recipe_step_type);
        TextInputLayout tilDuration = row.findViewById(R.id.til_recipe_step_duration);
        Button btnUp = row.findViewById(R.id.btn_recipe_step_up);
        Button btnDown = row.findViewById(R.id.btn_recipe_step_down);
        Button btnRemove = row.findViewById(R.id.btn_recipe_step_remove);

        ArrayAdapter<PreparationType> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, PreparationType.values());
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spType.setAdapter(adapter);
        spType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                PreparationType type = (PreparationType) parent.getItemAtPosition(position);
                boolean optional = type == PreparationType.NO_HEAT || type == PreparationType.OTHER;
                tilDuration.setHint(getString(optional ? R.string.recipe_editor_step_optional_duration
                        : R.string.recipe_editor_step_duration));
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        btnUp.setOnClickListener(v -> moveStep(row, -1));
        btnDown.setOnClickListener(v -> moveStep(row, 1));
        btnRemove.setOnClickListener(v -> {
            if (saving) return;
            llSteps.removeView(row);
            updateStepPositions();
        });
        llSteps.addView(row);
        updateStepPositions();
        return row;
    }

    private void moveStep(View row, int direction) {
        if (saving) return;
        int position = llSteps.indexOfChild(row);
        int newPosition = position + direction;
        if (position < 0 || newPosition < 0 || newPosition >= llSteps.getChildCount()) return;
        llSteps.removeView(row);
        llSteps.addView(row, newPosition);
        updateStepPositions();
    }

    private void updateStepPositions() {
        int count = llSteps.getChildCount();
        for (int i = 0; i < count; i++) {
            View row = llSteps.getChildAt(i);
            TextView label = row.findViewById(R.id.tv_recipe_step_position);
            Button up = row.findViewById(R.id.btn_recipe_step_up);
            Button down = row.findViewById(R.id.btn_recipe_step_down);
            label.setText(getString(R.string.recipe_editor_step_position, i + 1));
            up.setEnabled(i > 0);
            down.setEnabled(i < count - 1);
        }
    }

    private List<RecipeStep> readSteps() {
        List<RecipeStep> result = new ArrayList<>();
        for (int i = 0; i < llSteps.getChildCount(); i++) {
            View row = llSteps.getChildAt(i);
            String title = text(row.findViewById(R.id.et_recipe_step_title));
            String description = text(row.findViewById(R.id.et_recipe_step_description));
            String duration = text(row.findViewById(R.id.et_recipe_step_duration));
            Spinner type = row.findViewById(R.id.sp_recipe_step_type);
            RecipeStep step = new RecipeStep(i + 1, title, description,
                    duration.isEmpty() ? null : Integer.valueOf(duration),
                    (PreparationType) type.getSelectedItem());

            for (MediaAsset photo : stepPhotos(row).photos) {
                step.getPhotos().add(new MediaAsset(photo.getUri(), photo.getCaption(),
                        photo.getUploadedAt(), MediaType.IMAGE, MediaPurpose.RECIPE_STEP_PHOTO));
            }
            result.add(step);
        }
        return result;
    }


    // ===== Fotografije koraka =====

    private void openStepPhotoPicker(View row) {
        if (!ready || saving) return;
        stepPhotoTarget = stepPhotos(row).id;
        pickStepPhotos.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void onStepPhotosPicked(List<Uri> uris) {
        if (!isAdded() || stepPhotoTarget == null) return;
        if (uris.isEmpty()) {
            stepPhotoTarget = null;
            pendingStepPhotos.clear();
            return;
        }
        boolean accessFailed = false;
        for (Uri uri : uris) {
            try {
                requireContext().getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                pendingStepPhotos.add(uri);
            } catch (SecurityException error) {
                accessFailed = true;
            }
        }
        applyPendingStepPhotos();
        if (accessFailed) {
            showMessage(getString(R.string.recipe_media_photo_access_error));
        }
    }

    private void applyPendingStepPhotos() {
        if (!ready || stepPhotoTarget == null || pendingStepPhotos.isEmpty()) return;
        for (int i = 0; i < llSteps.getChildCount(); i++) {
            View row = llSteps.getChildAt(i);
            StepPhotoState state = stepPhotos(row);
            if (!state.id.equals(stepPhotoTarget)) continue;
            for (Uri uri : pendingStepPhotos) {
                state.photos.add(new MediaAsset(uri.toString(), null, LocalDateTime.now(),
                        MediaType.IMAGE, MediaPurpose.RECIPE_STEP_PHOTO));
            }
            renderStepPhotos(row);
            break;
        }
        pendingStepPhotos.clear();
        stepPhotoTarget = null;
    }

    private void renderStepPhotos(View row) {
        LinearLayout container = row.findViewById(R.id.ll_recipe_step_photos);
        container.removeAllViews();
        List<MediaAsset> photos = stepPhotos(row).photos;
        for (MediaAsset photo : photos) {
            View item = getLayoutInflater().inflate(R.layout.item_recipe_step_photo,
                    container, false);
            ImageView image = item.findViewById(R.id.iv_recipe_step_photo);
            Button remove = item.findViewById(R.id.btn_recipe_step_photo_remove);
            Glide.with(this).load(photo.getUri()).centerCrop().into(image);
            remove.setOnClickListener(v -> {
                if (saving) return;
                photos.remove(photo);
                renderStepPhotos(row);
            });
            container.addView(item);
        }
    }

    private StepPhotoState stepPhotos(View row) {
        return (StepPhotoState) row.getTag();
    }

    private static final class StepPhotoState {
        private final String id;
        private final List<MediaAsset> photos = new ArrayList<>();

        private StepPhotoState(String id) {
            this.id = id;
        }
    }


    // ===== Cuvanje recepta =====

    private void saveRecipe(View view) {

        if (!ready || saving) return;
        if (!allergensLoaded) {
            showMessage(getString(allergensFailed ? R.string.recipe_editor_allergens_error
                    : R.string.recipe_editor_allergens_loading));
            return;
        }
        try {
            DishType dish = selectedValue(spDishType, dishTypes);
            MealType meal = selectedValue(spMealType, mealTypes);
            DietType diet = selectedValue(spDietType, dietTypes);
            if (dish == null || meal == null || diet == null) {
                showMessage(getString(R.string.recipe_editor_select_types_error));
                return;
            }

            // Isti konstruktor za kreiranje i izmenu. Kod izmene cuvamo identitet.
            Recipe recipe = new Recipe(draftId, text(etName), Integer.parseInt(text(etServings)),
                    Integer.parseInt(text(etPreparationTime)), createdAt,
                    isEditing() ? original.getAuthorId() : author.getUserId(),
                    isEditing() ? original.getAuthorUsername() : author.getUsername());

            recipe.setAuthorLocation(isEditing() ? original.getAuthorLocation() : author.getLocation());
            recipe.setDescription(text(etDescription));
            recipe.setStory(text(etStory));
            recipe.setOrigin(readOrigin());
            recipe.setDishType(dish);
            recipe.setMealType(meal);
            recipe.setDietType(diet);
            recipe.setIngredients(readIngredients());
            recipe.setSteps(readSteps());
            gallery.applyTo(recipe);

            // Modifikacija je novi recept; obicna izmena zadrzava postojecu vezu.
            if (isModification()) {
                recipe.setOriginalRecipeId(original.getId());
            } else if (isEditing()) {
                recipe.setOriginalRecipeId(original.getOriginalRecipeId());
            }
            if (recipe.getOriginalRecipeId() != null) {
                String description = text(etModificationDescription);
                recipe.setModificationDescription(description.isEmpty() ? null : description);
            }

            saveInBackground(view, recipe);

        } catch (NumberFormatException error) {
            showMessage(getString(R.string.recipe_editor_numeric_error));
        } catch (IllegalArgumentException error) {
            showMessage(error.getMessage());
        }
    }

    private void saveInBackground(View view, Recipe recipe) {
        setSaving(true);
        RecipeService service = recipeService;
        List<Allergen> catalog = new ArrayList<>(allergens);
        Handler handler = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            try {
                service.saveRecipe(recipe, catalog);
                handler.post(() -> {
                    if (!isAdded() || getView() != view) return;
                    setSaving(false);
                    showMessage(getString(R.string.recipe_editor_save_local));
                    if (!getParentFragmentManager().isStateSaved()) {
                        getParentFragmentManager().popBackStack();
                    }
                });
            } catch (Exception error) {
                handler.post(() -> {
                    if (!isAdded() || getView() != view) return;
                    setSaving(false);
                    showMessage(error.getMessage());
                });
            }
        }).start();
    }

    private void setSaving(boolean value) {
        saving = value;
        btnSave.setEnabled(!value);
        btnCancel.setEnabled(!value);
        btnSave.setText(value ? R.string.recipe_editor_saving
                : isModification() ? R.string.recipe_editor_save_modification
                : isEditing() ? R.string.recipe_editor_update : R.string.recipe_editor_save);
    }


    // ===== Cuvanje stanja forme =====

    private Bundle captureState() {
        Bundle state = new Bundle();
        state.putString("id", draftId);
        state.putString("createdAt", createdAt.toString());
        state.putString("name", etName.getText().toString());
        state.putString("description", etDescription.getText().toString());
        state.putString("servings", etServings.getText().toString());
        state.putString("time", etPreparationTime.getText().toString());
        state.putString("country", etOriginCountry.getText().toString());
        state.putString("region", etOriginRegion.getText().toString());
        state.putString("city", etOriginCity.getText().toString());
        state.putString("story", etStory.getText().toString());
        state.putString("modificationDescription", etModificationDescription.getText().toString());
        state.putString("dish", selectedId(spDishType, dishTypes, DishType::getId, null));
        state.putString("meal", selectedId(spMealType, mealTypes, MealType::getId, null));
        state.putString("diet", selectedId(spDietType, dietTypes, DietType::getId, null));
        state.putBundle("gallery", gallery.saveState());

        ArrayList<Bundle> ingredientRows = new ArrayList<>();
        for (int i = 0; i < llIngredients.getChildCount(); i++) {
            View row = llIngredients.getChildAt(i);
            Spinner ingredient = row.findViewById(R.id.sp_recipe_ingredient);
            Spinner unit = row.findViewById(R.id.sp_recipe_ingredient_unit);
            EditText quantity = row.findViewById(R.id.et_recipe_ingredient_quantity);
            Bundle value = new Bundle();
            value.putString("ingredient", selectedId(ingredient, ingredients, Ingredient::getId, null));
            value.putString("unit", selectedId(unit, units, MeasurementUnit::getId, null));
            value.putString("quantity", quantity.getText().toString());
            ingredientRows.add(value);
        }
        state.putParcelableArrayList("ingredients", ingredientRows);

        ArrayList<Bundle> steps = new ArrayList<>();
        for (int i = 0; i < llSteps.getChildCount(); i++) {
            View row = llSteps.getChildAt(i);
            Bundle step = new Bundle();
            EditText title = row.findViewById(R.id.et_recipe_step_title);
            EditText description = row.findViewById(R.id.et_recipe_step_description);
            EditText duration = row.findViewById(R.id.et_recipe_step_duration);
            Spinner type = row.findViewById(R.id.sp_recipe_step_type);
            step.putString("title", title.getText().toString());
            step.putString("description", description.getText().toString());
            step.putString("duration", duration.getText().toString());
            StepPhotoState photoState = stepPhotos(row);
            step.putString("photoId", photoState.id);
            ArrayList<Bundle> photos = new ArrayList<>();
            for (MediaAsset photo : photoState.photos) {
                Bundle value = new Bundle();
                value.putString("url", photo.getUri());
                value.putString("caption", photo.getCaption());
                value.putString("date", photo.getUploadedAt() == null ? null
                        : photo.getUploadedAt().toString());
                photos.add(value);
            }
            step.putParcelableArrayList("photos", photos);
            step.putInt("type", type.getSelectedItemPosition());
            steps.add(step);
        }
        state.putParcelableArrayList("steps", steps);
        return state;
    }

    private void restoreForm(Bundle state) {
        draftId = state.getString("id", draftId);
        createdAt = LocalDateTime.parse(state.getString("createdAt", createdAt.toString()));
        etName.setText(state.getString("name"));
        etDescription.setText(state.getString("description"));
        etServings.setText(state.getString("servings"));
        etPreparationTime.setText(state.getString("time"));
        etOriginCountry.setText(state.getString("country"), false);
        etOriginRegion.setText(state.getString("region"));
        etOriginCity.setText(state.getString("city"));
        etStory.setText(state.getString("story"));
        etModificationDescription.setText(state.getString("modificationDescription", ""));
        gallery.restoreState(state.getBundle("gallery"));
        restoreIngredientRows(state);
        llSteps.removeAllViews();
        ArrayList<Bundle> steps = state.getParcelableArrayList("steps", Bundle.class);
        if (steps == null) return;
        for (Bundle step : steps) {
            View row = addStep();
            EditText title = row.findViewById(R.id.et_recipe_step_title);
            EditText description = row.findViewById(R.id.et_recipe_step_description);
            EditText duration = row.findViewById(R.id.et_recipe_step_duration);
            Spinner type = row.findViewById(R.id.sp_recipe_step_type);
            title.setText(step.getString("title"));
            description.setText(step.getString("description"));
            duration.setText(step.getString("duration"));
            StepPhotoState photoState = new StepPhotoState(
                    step.getString("photoId", UUID.randomUUID().toString()));
            row.setTag(photoState);
            ArrayList<Bundle> photos = step.getParcelableArrayList("photos", Bundle.class);
            if (photos != null) {
                for (Bundle photo : photos) {
                    String date = photo.getString("date");
                    photoState.photos.add(new MediaAsset(photo.getString("url"),
                            photo.getString("caption"), date == null ? null : LocalDateTime.parse(date),
                            MediaType.IMAGE, MediaPurpose.RECIPE_STEP_PHOTO));
                }
            }
            renderStepPhotos(row);
            type.setSelection(step.getInt("type"));
        }
    }


    private void restoreIngredientRows(Bundle state) {
        ArrayList<Bundle> rows = state.getParcelableArrayList("ingredients", Bundle.class);
        if (rows == null) return;

        llIngredients.removeAllViews();
        for (Bundle value : rows) {
            View row = addIngredient();
            Spinner ingredient = row.findViewById(R.id.sp_recipe_ingredient);
            Spinner unit = row.findViewById(R.id.sp_recipe_ingredient_unit);
            EditText quantity = row.findViewById(R.id.et_recipe_ingredient_quantity);
            ingredient.setSelection(findPosition(ingredients,
                    value.getString("ingredient"), Ingredient::getId));
            unit.setSelection(findPosition(units,
                    value.getString("unit"), MeasurementUnit::getId));
            quantity.setText(value.getString("quantity"));
        }
        updateAllergens();
    }


    // ===== Pomocne metode =====

    private String text(EditText input) {
        return input.getText().toString().trim();
    }

    private String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private void showMessage(String message) {
        Toast.makeText(requireContext(), message == null
                        ? getString(R.string.recipe_editor_operation_failed) : message,
                Toast.LENGTH_LONG).show();
    }
}
