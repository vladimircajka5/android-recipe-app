package com.siit.recipeapp.ui.recipe;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.catalog.DietType;
import com.siit.recipeapp.data.model.catalog.DishType;
import com.siit.recipeapp.data.model.catalog.MealType;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.CatalogService;

import java.util.ArrayList;
import java.util.List;

public class RecipeEditorFragment extends Fragment {

    // Svojstva

    private final List<DishType> dishTypes = new ArrayList<>();
    private final List<MealType> mealTypes = new ArrayList<>();
    private final List<DietType> dietTypes = new ArrayList<>();


    // Veze

    private CatalogService catalogService;

    private EditText etName;
    private EditText etDescription;
    private EditText etServings;
    private EditText etPreparationTime;

    private Spinner spDishType;
    private Spinner spMealType;
    private Spinner spDietType;


    // Constructor

    public RecipeEditorFragment() {
        // Required empty public constructor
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

        Button btnCancel = view.findViewById(R.id.btn_recipe_editor_cancel);
        Button btnSave = view.findViewById(R.id.btn_recipe_editor_save);

        catalogService = AppRepositories.createCatalogService(
                AppRepositories.createCatalogRepository()
        );


        // ===== Navigacija =====

        btnCancel.setOnClickListener(v -> {
            getParentFragmentManager().popBackStack();
        });


        // ===== Funkcionalnosti =====

        loadCatalogs(view);

        // Cuvanje jos nije implementirano
        btnSave.setEnabled(false);
    }


    // ===== Privatne metode =====

    // Ucitavanje tipova recepata
    private void loadCatalogs(View view) {

        dishTypes.clear();
        mealTypes.clear();
        dietTypes.clear();

        setSpinner(spDishType, new ArrayList<>());
        setSpinner(spMealType, new ArrayList<>());
        setSpinner(spDietType, new ArrayList<>());

        // Tipovi jela

        catalogService.getDishTypes(values -> {

            if (getView() != view) {
                return;
            }

            dishTypes.clear();
            dishTypes.addAll(values);

            List<String> names = new ArrayList<>();

            for (DishType type : dishTypes) {
                names.add(type.getName());
            }

            setSpinner(spDishType, names);

        }, error -> showCatalogError(view));


        // Tipovi obroka

        catalogService.getMealTypes(values -> {

            if (getView() != view) {
                return;
            }

            mealTypes.clear();
            mealTypes.addAll(values);

            List<String> names = new ArrayList<>();

            for (MealType type : mealTypes) {
                names.add(type.getName());
            }

            setSpinner(spMealType, names);

        }, error -> showCatalogError(view));


        // Tipovi ishrane

        catalogService.getDietTypes(values -> {

            if (getView() != view) {
                return;
            }

            dietTypes.clear();
            dietTypes.addAll(values);

            List<String> names = new ArrayList<>();

            for (DietType type : dietTypes) {
                names.add(type.getName());
            }

            setSpinner(spDietType, names);

        }, error -> showCatalogError(view));
    }

    // Popunjavanje padajuce liste
    private void setSpinner(Spinner spinner, List<String> names) {

        List<String> options = new ArrayList<>();

        options.add(getString(R.string.recipe_editor_select_type));
        options.addAll(names);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_item,
                options
        );

        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        spinner.setAdapter(adapter);
    }

    // Prikaz greske pri ucitavanju kataloga
    private void showCatalogError(View view) {

        if (getView() == view) {
            Toast.makeText(requireContext(),
                    R.string.recipe_editor_catalog_error,
                    Toast.LENGTH_SHORT).show();
        }
    }

}