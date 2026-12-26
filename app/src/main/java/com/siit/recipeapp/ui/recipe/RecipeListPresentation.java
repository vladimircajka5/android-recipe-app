package com.siit.recipeapp.ui.recipe;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.ImageButton;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.RequestManager;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.domain.recipe.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.search.RecipeSearchAdapter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

// S1 Upravlja prikazom liste recepata.
public class RecipeListPresentation {

    // Konstante

    private static final String SETTINGS = "app_settings";
    private static final String RECIPE_DETAILED_VIEW = "recipe_detailed_view";


    // Svojstva

    private boolean detailedView;
    private boolean keepAtTop;
    private List<List<Object>> displayedRecipeState;


    // Veze

    private final RecyclerView recyclerView;
    private final LinearLayoutManager layoutManager;
    private final ImageButton viewModeButton;
    private final SharedPreferences settings;

    private final RecipeCardAdapter adapter;
    private final RecipeSearchAdapter detailedAdapter;


    // Constructor

    public RecipeListPresentation(
            RecyclerView recyclerView,
            ImageButton viewModeButton,
            RequestManager images,
            ReportService reportService,
            RecipeService recipeService,
            Consumer<Recipe> onClick) {

        this.recyclerView = recyclerView;
        this.viewModeButton = viewModeButton;

        Context context = recyclerView.getContext();

        settings = context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE);

        adapter = new RecipeCardAdapter(onClick, reportService, recipeService);

        // S2 Detaljni prikaz koristi postojeci adapter pretrage.
        detailedAdapter = new RecipeSearchAdapter(onClick, images, reportService,
                UserDataSession.currentOwnerId(context), false, recipeService);

        layoutManager = new LinearLayoutManager(context);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setItemAnimator(null);

        detailedView = settings.getBoolean(RECIPE_DETAILED_VIEW, false);

        updateViewMode();

        viewModeButton.setOnClickListener(v -> toggleViewMode());

        adapter.registerAdapterDataObserver(dataObserver);
        detailedAdapter.registerAdapterDataObserver(dataObserver);
        recyclerView.addOnScrollListener(scrollListener);
    }


    // ===== Funkcionalnosti =====

    // Promena prikazanih recepata
    public void setRecipes(List<Recipe> recipes) {

        List<List<Object>> state = new ArrayList<>();

        for (Recipe recipe : recipes) {
            state.add(cardState(recipe));
        }

        if (state.equals(displayedRecipeState)) return;

        displayedRecipeState = state;

        adapter.setRecipes(recipes);
        detailedAdapter.submitRecipes(recipes);
    }

    // Pri otvaranju My Recipes ne obnavljamo staru poziciju skrolovanja.
    public void startAtTop(boolean enabled) {
        keepAtTop = enabled;
        recyclerView.setSaveFromParentEnabled(!enabled);
        recyclerView.setPreserveFocusAfterLayout(!enabled);
        scrollToTopIfNeeded();
    }

    // Oslobadjanje resursa
    public void dispose() {

        adapter.unregisterAdapterDataObserver(dataObserver);
        detailedAdapter.unregisterAdapterDataObserver(dataObserver);
        recyclerView.removeOnScrollListener(scrollListener);

        viewModeButton.setOnClickListener(null);
        recyclerView.setAdapter(null);
    }


    // ===== Prikaz =====

    // Promena tipa kartice
    private void toggleViewMode() {

        detailedView = !detailedView;

        settings.edit()
                .putBoolean(RECIPE_DETAILED_VIEW, detailedView)
                .apply();

        updateViewMode();
    }

    // Azuriranje adaptera i ikonice
    private void updateViewMode() {

        recyclerView.setAdapter(detailedView ? detailedAdapter : adapter);
        scrollToTopIfNeeded();

        int icon = detailedView
                ? R.drawable.ic_view_simple
                : R.drawable.ic_view_detailed;

        int description = detailedView
                ? R.string.recipe_list_show_simple
                : R.string.recipe_list_show_detailed;

        viewModeButton.setImageResource(icon);

        String text = viewModeButton.getContext().getString(description);

        viewModeButton.setContentDescription(text);
        viewModeButton.setTooltipText(text);
    }


    // ===== Pocetna pozicija liste =====

    // Oba adaptera mogu naknadno dobiti podatke iz lokalne baze ili sa servera.
    private final RecyclerView.AdapterDataObserver dataObserver = new RecyclerView.AdapterDataObserver() {
        @Override
        public void onChanged() {
            scrollToTopIfNeeded();
        }

        @Override
        public void onItemRangeInserted(int positionStart, int itemCount) {
            scrollToTopIfNeeded();
        }

        @Override
        public void onItemRangeRemoved(int positionStart, int itemCount) {
            scrollToTopIfNeeded();
        }

        @Override
        public void onItemRangeMoved(int fromPosition, int toPosition, int itemCount) {
            scrollToTopIfNeeded();
        }

        @Override
        public void onItemRangeChanged(int positionStart, int itemCount) {
            scrollToTopIfNeeded();
        }
    };

    // Nakon rucnog skrolovanja korisnik zadrzava svoju poziciju.
    private final RecyclerView.OnScrollListener scrollListener = new RecyclerView.OnScrollListener() {
        @Override
        public void onScrollStateChanged(RecyclerView view, int newState) {
            if (keepAtTop && newState != RecyclerView.SCROLL_STATE_IDLE) {
                keepAtTop = false;
                recyclerView.setPreserveFocusAfterLayout(true);
            }
        }
    };

    // Prva kartica treba da bude poravnata sa gornjom ivicom liste.
    private void scrollToTopIfNeeded() {
        RecyclerView.Adapter<?> current = recyclerView.getAdapter();
        if (keepAtTop && current != null && current.getItemCount() > 0) {
            layoutManager.scrollToPositionWithOffset(0, 0);
        }
    }


    // ===== Pomocne metode =====

    // Stanje podataka koji se prikazuju na kartici
    private List<Object> cardState(Recipe recipe) {

        List<Object> state = new ArrayList<>(Arrays.asList(
                recipe.getId(),
                recipe.getTitle(),
                recipe.getAuthorUsername(),
                recipe.getPreparationMinutes(),
                recipe.getServings(),
                recipe.getMainPhoto() == null ? null : recipe.getMainPhoto().getUri(),
                recipe.getDishType() == null ? null : recipe.getDishType().getName(),
                recipe.getMealType() == null ? null : recipe.getMealType().getName(),
                recipe.getDietType() == null ? null : recipe.getDietType().getName()
        ));

        List<List<String>> ingredientAllergens = new ArrayList<>();

        for (RecipeIngredient ingredient : recipe.getIngredients()) {

            List<String> ids = ingredient.getIngredient().getAllergenIds();

            ingredientAllergens.add(ids == null ? null : new ArrayList<>(ids));
        }

        state.add(ingredientAllergens);

        List<List<String>> allergens = new ArrayList<>();

        for (Allergen allergen : recipe.getAllergens()) {
            allergens.add(Arrays.asList(allergen.getId(), allergen.getName()));
        }

        state.add(allergens);

        return state;
    }
}
