package com.siit.recipeapp.ui.recipe;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.ui.animation.FavoriteMotion;
import com.siit.recipeapp.ui.cooking.CookingFragment;
import com.siit.recipeapp.ui.cooking.CookingIntroFragment;
import com.siit.recipeapp.ui.cooking.CookingSessionStore;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData.Amount;
import com.siit.recipeapp.ui.report.ReportFormFragment;
import com.siit.recipeapp.domain.service.RecipeService;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.ui.shopping.RecipeIngredientsToListFragment;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public class RecipeDetailFragment extends Fragment {
    private static final String ARG_PREVIEW_ID = "preview_recipe_id";
    private static final String ARG_SAVED_ID = "saved_recipe_id";
    private static final String ARG_PUBLIC_ID = "public_recipe_id";
    private static final String STATE_SERVINGS = "selected_servings";
    private RecipePhotoGallery photoGallery;
    private RecipeRatings ratings;
    private RecipeDiscussion discussion;

    private String favoriteRecipeId;
    private boolean favorite;
    private boolean favoriteReady;
    private Object favoriteBinding;
    private Runnable stopFavorites;

    // Modifikacije recepta
    private String modificationRecipeId;
    private String originalRecipeId;
    private Object modificationBinding;
    private Recipe originalRecipe;
    private List<Recipe> modifications;
    private Set<String> removedRecipeIds;
    private boolean originalLoaded;
    private boolean modificationsFailed;
    private boolean moderationFailed;
    private RecipeCardAdapter modificationsAdapter;
    private Runnable stopOriginal;
    private Runnable stopModifications;
    private Runnable stopModificationModeration;

    // Nula oznacava originalni broj porcija
    private int selectedServings;

    public RecipeDetailFragment() {
        super(R.layout.fragment_recipe_detail);
    }

    public static RecipeDetailFragment newPreview(String recipeId) {
        return withRecipeId(ARG_PREVIEW_ID, recipeId);
    }

    public static RecipeDetailFragment newSaved(String recipeId) {
        return withRecipeId(ARG_SAVED_ID, recipeId);
    }

    public static RecipeDetailFragment newPublicRecipe(String recipeId) {
        return withRecipeId(ARG_PUBLIC_ID, recipeId);
    }

    private static RecipeDetailFragment withRecipeId(String argument, String recipeId) {
        RecipeDetailFragment fragment = new RecipeDetailFragment();
        Bundle arguments = new Bundle();
        arguments.putString(argument, recipeId);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        if (state != null) {
            selectedServings = state.getInt(STATE_SERVINGS, 0);
        }
        photoGallery = new RecipePhotoGallery(this, root);
        root.findViewById(R.id.recipe_rating_stars).setEnabled(false);
        root.findViewById(R.id.recipe_add_comment).setEnabled(false);

        MaterialToolbar toolbar = root.findViewById(R.id.recipe_detail_preview_toolbar);
        toolbar.setVisibility(View.VISIBLE);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        hidePlaceholderControls(root);

        root.findViewById(R.id.recipe_detail_scroll).setVisibility(View.GONE);
        RecipeDetailViewModel viewModel = new ViewModelProvider(this).get(RecipeDetailViewModel.class);
        Bundle arguments = getArguments();
        if (arguments == null) {
            arguments = Bundle.EMPTY;
        }
        viewModel.load(arguments.getString(ARG_SAVED_ID), arguments.getString(ARG_PUBLIC_ID),
                arguments.getString(ARG_PREVIEW_ID));

        viewModel.state().observe(
                getViewLifecycleOwner(),
                detail -> {
                    renderDetail(root, toolbar, detail);

                    if (detail.recipe != null && detail.notice == 0) {
                        viewModel.recordView(detail.recipe);
                    }
                }
        );    }

    private void hidePlaceholderControls(View root) {
        root.findViewById(R.id.tv_recipe_detail_title).setVisibility(View.GONE);
        root.findViewById(R.id.tv_recipe_detail_region).setVisibility(View.GONE);
        root.findViewById(R.id.recipe_detail_actions).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_decrease).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_increase).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_reset_servings).setVisibility(View.GONE);
    }

    private void showPreviewRecipe(
            View root, MaterialToolbar toolbar, RecipeSearchPreviewData.Recipe recipe) {
        setupRecipeMenu(toolbar, recipe.id);
        setupFeedback(root, recipe.id);
        photoGallery.showPreview(recipe.photo);
        text(root, R.id.tv_recipe_detail_name).setText(recipe.title);
        text(root, R.id.tv_recipe_detail_author).setText(R.string.search_sample_author);
        text(root, R.id.tv_recipe_detail_duration).setText(getString(
                R.string.search_detail_duration, recipe.minutes));
        text(root, R.id.tv_recipe_detail_description).setVisibility(View.VISIBLE);
        text(root, R.id.tv_recipe_detail_description).setText(recipe.description);
        text(root, R.id.tv_recipe_detail_servings).setText(getResources().getQuantityString(
                R.plurals.search_detail_servings, recipe.servings, recipe.servings));
        ArrayList<String> ingredientRows = formatIngredientRows(recipe);
        text(root, R.id.tv_recipe_detail_ingredients_preview).setText(String.join("\n", ingredientRows));
        setupAddToShoppingList(root, recipe, ingredientRows);
        text(root, R.id.tv_recipe_detail_allergens).setText(formatAllergens(recipe));
        clearPreparationSteps(root);
        text(root, R.id.tv_recipe_detail_steps_preview).setVisibility(View.VISIBLE);
        text(root, R.id.tv_recipe_detail_steps_preview).setText(recipe.directions);
    }

    private void renderDetail(View root, MaterialToolbar toolbar, RecipeDetailViewModel.State detail) {
        if (detail.preview != null) {
            if (discussion == null) {
                showPreviewRecipe(root, toolbar, detail.preview);
            }
            toolbar.getMenu().findItem(R.id.recipe_detail_report).setVisible(detail.notice == 0);
        } else if (detail.recipe != null) {
            bindRecipe(root, detail.recipe);
            if (discussion == null) {
                setupFeedback(root, detail.recipe.getId());
            }
        } else if (discussion != null) {
            stopFeedback();
            photoGallery.stop();
        }

        boolean showContent = detail.notice == 0 && (detail.recipe != null || detail.preview != null);
        root.findViewById(R.id.recipe_detail_scroll).setVisibility(showContent ? View.VISIBLE : View.GONE);
        bindFavorite(root, showContent && detail.recipe != null ? detail.recipe.getId() : null);
        bindCooking(root, showContent ? detail.recipe : null);
        bindModify(root, showContent ? detail.recipe : null);
        bindModifications(root, showContent ? detail.recipe : null);
        TextView notice = text(root, R.id.recipe_removed_notice);
        if (detail.notice == 0) {
            notice.setVisibility(View.GONE);
        } else {
            notice.setText(detail.notice);
            notice.setVisibility(View.VISIBLE);
        }
    }

    private void bindRecipe(View root, Recipe recipe) {
        photoGallery.bind(recipe);
        bindSummary(root, recipe);
        bindRecipeInformation(root, recipe);
        bindScaling(root, recipe);
        bindAllergens(root, recipe);
        bindPreparationSteps(root, recipe);
    }

    private void bindSummary(View root, Recipe recipe) {
        text(root, R.id.tv_recipe_detail_name).setText(recipe.getTitle());
        bindAuthor(root, recipe);
        text(root, R.id.tv_recipe_detail_duration).setText(
                getString(R.string.search_detail_duration, recipe.getPreparationMinutes()));
        TextView description = text(root, R.id.tv_recipe_detail_description);
        String recipeDescription = recipe.getDescription();
        description.setText(recipeDescription);
        description.setVisibility(recipeDescription != null && !recipeDescription.isBlank()
                ? View.VISIBLE : View.GONE);
    }

    // ===== Omiljeni recepti =====

    private void bindFavorite(View root, String recipeId) {
        ImageButton button = root.findViewById(R.id.btn_recipe_detail_favorite);
        if (recipeId == null || recipeId.isBlank()
                || UserDataSession.currentOwnerId(requireContext()) == null) {
            stopObservingFavorites();
            button.setVisibility(View.GONE);
            button.setOnClickListener(null);
            return;
        }
        if (recipeId.equals(favoriteRecipeId)) return;

        stopObservingFavorites();
        favoriteRecipeId = recipeId;
        button.setVisibility(View.GONE);

        RecipeService service = AppRepositories.createRecipeService(requireContext());
        Object binding = new Object();
        favoriteBinding = binding;
        button.setOnClickListener(v -> {
            if (!favoriteReady || favoriteBinding != binding) return;

            boolean adding = !favorite;
            FavoriteMotion.play(button, adding);

            service.setFavorite(recipeId, adding).addOnFailureListener(error -> {
                if (favoriteBinding == binding && isAdded()) {
                    Toast.makeText(requireContext(), R.string.recipe_favorite_save_failed,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });

        stopFavorites = service.observeFavoriteIds(ids -> {
            if (favoriteBinding != binding) return;

            favorite = ids.contains(recipeId);
            favoriteReady = true;
            button.setVisibility(View.VISIBLE);
            button.setEnabled(true);
            button.setSelected(favorite);
            button.setImageResource(favorite ? R.drawable.ic_recipe_favorite_filled
                    : R.drawable.ic_recipe_favorite_outline);
            button.setContentDescription(getString(favorite ? R.string.recipe_favorite_remove
                    : R.string.recipe_favorite_add));
        }, error -> {
            if (favoriteBinding != binding) return;

            favoriteReady = false;
            button.setVisibility(View.GONE);
            Toast.makeText(requireContext(), R.string.recipe_favorites_load_failed,
                    Toast.LENGTH_SHORT).show();
        });
    }

    private void stopObservingFavorites() {
        favoriteBinding = null;
        favoriteRecipeId = null;
        favoriteReady = false;
        favorite = false;
        if (stopFavorites != null) {
            stopFavorites.run();
            stopFavorites = null;
        }
    }


    // ===== Podaci o receptu =====

    private void bindAuthor(View root, Recipe recipe) {
        TextView author = text(root, R.id.tv_recipe_detail_author);
        author.setText(getString(R.string.recipe_detail_author, recipe.getAuthorUsername()));
        String authorId = recipe.getAuthorId();
        if (authorId == null || authorId.isBlank()) {
            author.setOnClickListener(null);
            author.setClickable(false);
            return;
        }
        author.setTextColor(ContextCompat.getColor(requireContext(), R.color.app_primary));
        author.setPaintFlags(author.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        author.setOnClickListener(v -> getParentFragmentManager().beginTransaction()
                .replace(R.id.fragment_container,
                        UserRecipesFragment.newInstance(authorId, recipe.getAuthorUsername()))
                .addToBackStack(null)
                .commit());
    }

    private void bindRecipeInformation(View root, Recipe recipe) {
        setOptionalText(root, R.id.tv_recipe_detail_meal_type,
                recipe.getMealType() == null ? null : getString(
                        R.string.recipe_detail_meal_type_value, recipe.getMealType().getName()));
        setOptionalText(root, R.id.tv_recipe_detail_dish_type,
                recipe.getDishType() == null ? null : getString(
                        R.string.recipe_detail_dish_type_value, recipe.getDishType().getName()));
        setOptionalText(root, R.id.tv_recipe_detail_diet_type,
                recipe.getDietType() == null ? null : getString(
                        R.string.recipe_detail_diet_type_value, recipe.getDietType().getName()));

        String origin = formatLocation(recipe.getOrigin());
        setOptionalText(root, R.id.tv_recipe_detail_origin,
                origin.isEmpty() ? null : getString(R.string.recipe_detail_origin_value, origin));

        String authorLocation = formatLocation(recipe.getAuthorLocation());
        setOptionalText(root, R.id.tv_recipe_detail_region,
                authorLocation.isEmpty() ? null : getString(
                        R.string.recipe_detail_author_location_value, authorLocation));

        String story = recipe.getStory();
        setOptionalText(root, R.id.tv_recipe_detail_story, story);
        root.findViewById(R.id.tv_recipe_detail_story_title).setVisibility(
                story == null || story.isBlank() ? View.GONE : View.VISIBLE);

        bindVideo(root, recipe.getVideo());
    }

    private String formatLocation(Location location) {
        if (location == null) return "";

        List<String> parts = new ArrayList<>();
        for (String part : new String[]{location.getCity(), location.getRegion(), location.getCountry()}) {
            if (part != null && !part.isBlank()) parts.add(part);
        }
        return String.join(", ", parts);
    }

    private void setOptionalText(View root, int id, String value) {
        TextView view = text(root, id);
        view.setText(value);
        view.setVisibility(value == null || value.isBlank() ? View.GONE : View.VISIBLE);
    }

    private void bindVideo(View root, MediaAsset video) {
        View button = root.findViewById(R.id.btn_recipe_detail_video);
        button.setVisibility(View.GONE);
        button.setOnClickListener(null);
        if (video == null || video.getUri() == null) return;

        Uri uri = Uri.parse(video.getUri());
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || uri.getHost().isBlank()) return;

        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (ActivityNotFoundException error) {
                Toast.makeText(requireContext(), R.string.recipe_detail_video_unavailable,
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ===== Modifikacije =====

    private void bindModify(View root, Recipe recipe) {
        View button = root.findViewById(R.id.btn_recipe_detail_modify);
        boolean available = recipe != null
                && UserDataSession.currentOwnerId(requireContext()) != null;
        button.setVisibility(available ? View.VISIBLE : View.GONE);
        button.setOnClickListener(null);
        if (!available) return;

        button.setOnClickListener(v -> {
            boolean saved = getArguments() != null && getArguments().containsKey(ARG_SAVED_ID);
            getParentFragmentManager().beginTransaction()
                    .setReorderingAllowed(true)
                    .replace(R.id.fragment_container,
                            RecipeEditorFragment.newModification(recipe.getId(), saved))
                    .addToBackStack(null)
                    .commit();
        });
    }


    private void bindModifications(View root, Recipe recipe) {
        String recipeId = recipe == null ? null : recipe.getId();
        String originalId = recipe == null ? null : recipe.getOriginalRecipeId();
        if (originalId != null && originalId.isBlank()) originalId = null;

        setOptionalText(root, R.id.tv_recipe_detail_modification_description,
                originalId == null ? null : recipe.getModificationDescription());
        root.findViewById(R.id.tv_recipe_detail_modification_description_title).setVisibility(
                root.findViewById(R.id.tv_recipe_detail_modification_description).getVisibility());

        if (recipeId != null && recipeId.equals(modificationRecipeId)
                && Objects.equals(originalId, originalRecipeId)) return;
        stopObservingModifications();
        RecyclerView list = root.findViewById(R.id.rv_recipe_detail_modifications);
        list.setAdapter(null);
        root.findViewById(R.id.ll_recipe_detail_modifications).setVisibility(View.GONE);
        TextView originalLink = text(root, R.id.tv_recipe_detail_original);
        originalLink.setVisibility(View.GONE);
        originalLink.setOnClickListener(null);
        originalLink.setClickable(false);
        if (recipeId == null || recipeId.isBlank()) return;

        modificationRecipeId = recipeId;
        originalRecipeId = originalId;
        Object binding = new Object();
        modificationBinding = binding;

        RecipeService service = AppRepositories.createRecipeService(requireContext());
        ReportService reports = ReportUi.serviceIfConfigured(requireContext());
        int cardWidth = Math.round(176 * getResources().getDisplayMetrics().density);
        modificationsAdapter = new RecipeCardAdapter(modification -> openRelatedRecipe(modification.getId()),
                reports, service, cardWidth);
        list.setLayoutManager(new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        list.setAdapter(modificationsAdapter);
        list.setNestedScrollingEnabled(false);
        renderModifications(root);

        if (reports == null) {
            moderationFailed = true;
            renderModifications(root);
            return;
        }

        stopModificationModeration = reports.observeRemovedRecipeIds(ids -> {
            if (modificationBinding != binding || getView() != root) return;
            removedRecipeIds = ids;
            moderationFailed = false;
            renderModifications(root);
        }, error -> {
            if (modificationBinding != binding || getView() != root) return;
            moderationFailed = true;
            renderModifications(root);
        });

        stopModifications = service.observeModifications(recipeId, (values, cached) -> {
            if (modificationBinding != binding || getView() != root) return;
            modifications = values;
            modificationsFailed = false;
            renderModifications(root);
        }, error -> {
            if (modificationBinding != binding || getView() != root) return;
            modificationsFailed = true;
            renderModifications(root);
        });

        if (originalRecipeId != null) {
            stopOriginal = service.observePublicRecipe(originalRecipeId, (value, cached) -> {
                if (modificationBinding != binding || getView() != root) return;
                originalRecipe = value;
                originalLoaded = true;
                renderModifications(root);
            }, error -> {
                if (modificationBinding != binding || getView() != root) return;
                originalRecipe = null;
                originalLoaded = true;
                renderModifications(root);
            });
        }
    }

    private void renderModifications(View root) {
        bindOriginalLink(root);
        View section = root.findViewById(R.id.ll_recipe_detail_modifications);
        RecyclerView list = root.findViewById(R.id.rv_recipe_detail_modifications);
        TextView notice = text(root, R.id.tv_recipe_detail_modifications_notice);
        if (modificationsFailed || moderationFailed) {
            modificationsAdapter.setRecipes(new ArrayList<>());
            section.setVisibility(View.VISIBLE);
            list.setVisibility(View.GONE);
            notice.setText(R.string.recipe_modifications_load_failed);
            notice.setVisibility(View.VISIBLE);
            return;
        }
        if (modifications == null || removedRecipeIds == null) {
            section.setVisibility(View.GONE);
            return;
        }

        List<Recipe> visible = new ArrayList<>();
        for (Recipe modification : modifications) {
            if (!removedRecipeIds.contains(modification.getId())) visible.add(modification);
        }
        modificationsAdapter.setRecipes(visible);
        section.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
        list.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
        notice.setVisibility(View.GONE);
    }

    private void bindOriginalLink(View root) {
        TextView link = text(root, R.id.tv_recipe_detail_original);
        link.setVisibility(originalRecipeId == null ? View.GONE : View.VISIBLE);
        link.setOnClickListener(null);
        link.setClickable(false);
        link.setPaintFlags(link.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
        if (originalRecipeId == null) return;

        if (moderationFailed || (removedRecipeIds != null && removedRecipeIds.contains(originalRecipeId))
                || (originalLoaded && originalRecipe == null)) {
            link.setText(R.string.recipe_original_unavailable);
        } else if (!originalLoaded || removedRecipeIds == null) {
            link.setText(R.string.recipe_original_loading);
        } else {
            link.setText(getString(R.string.recipe_original_link, originalRecipe.getTitle()));
            link.setPaintFlags(link.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            String id = originalRecipeId;
            link.setOnClickListener(v -> openRelatedRecipe(id));
        }
    }

    private void openRelatedRecipe(String recipeId) {
        getParentFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, newPublicRecipe(recipeId))
                .addToBackStack(null)
                .commit();
    }

    private void stopObservingModifications() {
        modificationBinding = null;
        if (stopOriginal != null) stopOriginal.run();
        if (stopModifications != null) stopModifications.run();
        if (stopModificationModeration != null) stopModificationModeration.run();
        stopOriginal = null;
        stopModifications = null;
        stopModificationModeration = null;
        modificationRecipeId = null;
        originalRecipeId = null;
        originalRecipe = null;
        modifications = null;
        removedRecipeIds = null;
        originalLoaded = false;
        modificationsFailed = false;
        moderationFailed = false;
        modificationsAdapter = null;
    }


    // ===== Rezim kuvanja =====

    private void bindCooking(View root, Recipe recipe) {

        TextView button = root.findViewById(R.id.btn_recipe_detail_cook);

        boolean available = recipe != null && recipe.getSteps() != null
                && !recipe.getSteps().isEmpty();

        button.setVisibility(available ? View.VISIBLE : View.GONE);
        button.setOnClickListener(null);

        if (!available) return;

        CookingSessionStore session =
                new CookingSessionStore(requireContext(), recipe.getId());

        button.setText(session.exists()
                ? R.string.recipe_detail_continue_cooking
                : R.string.recipe_detail_cook);

        button.setOnClickListener(v -> {

            boolean saved = getArguments() != null
                    && getArguments().containsKey(ARG_SAVED_ID);

            Fragment fragment;

            if (session.exists()) {
                fragment = CookingFragment.newInstance(recipe.getId(), saved);
            } else {
                fragment = CookingIntroFragment.newInstance(
                        recipe.getId(), saved, displayedServings(recipe));
            }

            getParentFragmentManager().beginTransaction()
                    .setReorderingAllowed(true)
                    .replace(R.id.fragment_container, fragment)
                    .addToBackStack(null)
                    .commit();
        });
    }


    // ===== Skaliranje recepta =====

    private void bindScaling(View root, Recipe recipe) {
        View decrease = root.findViewById(R.id.btn_recipe_detail_decrease);
        View increase = root.findViewById(R.id.btn_recipe_detail_increase);
        View reset = root.findViewById(R.id.btn_recipe_detail_reset_servings);

        boolean valid = recipe.getServings() > 0;
        decrease.setVisibility(valid ? View.VISIBLE : View.GONE);
        increase.setVisibility(valid ? View.VISIBLE : View.GONE);
        reset.setVisibility(valid ? View.VISIBLE : View.GONE);

        decrease.setOnClickListener(v -> {
            int servings = displayedServings(recipe);
            if (servings > 1) {
                selectedServings = servings - 1;
                renderScaling(root, recipe);
            }
        });
        increase.setOnClickListener(v -> {
            int servings = displayedServings(recipe);
            if (servings > 0 && servings < Integer.MAX_VALUE) {
                selectedServings = servings + 1;
                renderScaling(root, recipe);
            }
        });
        reset.setOnClickListener(v -> {
            selectedServings = 0;
            renderScaling(root, recipe);
        });
        renderScaling(root, recipe);
    }

    private int displayedServings(Recipe recipe) {
        if (recipe.getServings() <= 0 || selectedServings <= 0) {
            return recipe.getServings();
        }
        return selectedServings;
    }

    private void renderScaling(View root, Recipe recipe) {
        int originalServings = recipe.getServings();
        int servings = displayedServings(recipe);
        if (servings == originalServings) selectedServings = 0;

        text(root, R.id.tv_recipe_detail_servings).setText(getResources().getQuantityString(
                R.plurals.search_detail_servings, servings, servings));
        root.findViewById(R.id.btn_recipe_detail_decrease).setEnabled(servings > 1);
        root.findViewById(R.id.btn_recipe_detail_increase).setEnabled(
                servings > 0 && servings < Integer.MAX_VALUE);
        root.findViewById(R.id.btn_recipe_detail_reset_servings).setEnabled(
                originalServings > 0 && servings != originalServings);

        double factor = originalServings > 0 ? (double) servings / originalServings : 1.0;
        bindIngredients(root, recipe, factor);
    }

    private void bindIngredients(View root, Recipe recipe, double factor) {
        SpannableStringBuilder ingredients = new SpannableStringBuilder();
        NumberFormat quantityFormat = NumberFormat.getNumberInstance();
        quantityFormat.setMaximumFractionDigits(6);
        for (RecipeIngredient ingredient : recipe.getIngredients()) {
            if (ingredients.length() > 0) {
                ingredients.append('\n');
            }
            int start = ingredients.length();
            if (ingredient.getQuantity() == null) {
                ingredients.append(ingredient.getIngredient().getName());
            } else {
                ingredients.append(getString(R.string.recipe_detail_saved_ingredient,
                        ingredient.getIngredient().getName(),
                        quantityFormat.format(ingredient.getQuantity() * factor),
                        ingredient.getUnit().getAbbreviation()));
            }
            if (ingredient.getIngredient().getKind() == IngredientKind.BRANDED
                    && ingredients.length() > start) {
                ingredients.setSpan(new ForegroundColorSpan(requireContext().getColor(R.color.app_primary)),
                        start, ingredients.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        text(root, R.id.tv_recipe_detail_ingredients_preview).setText(ingredients);
    }

    private void bindAllergens(View root, Recipe recipe) {
        List<String> allergens = new ArrayList<>();
        for (Allergen allergen : recipe.getAllergens()) {
            allergens.add(allergen.getName());
        }
        String allergenText = formatAllergenNames(allergens);
        if (RecipeService.hasUnknownAllergens(recipe.getIngredients())) {
            String warning = getString(R.string.recipe_editor_allergens_unknown);
            allergenText = allergens.isEmpty() ? warning : allergenText + "\n" + warning;
        }
        text(root, R.id.tv_recipe_detail_allergens).setText(allergenText);
    }

    private void bindPreparationSteps(View root, Recipe recipe) {
        clearPreparationSteps(root);
        text(root, R.id.tv_recipe_detail_steps_preview).setVisibility(View.GONE);
        LinearLayout steps = root.findViewById(R.id.ll_recipe_detail_saved_steps);

        for (RecipeStep step : recipe.getSteps()) {
            View row = getLayoutInflater().inflate(R.layout.item_recipe_detail_step, steps, false);
            text(row, R.id.tv_recipe_detail_step_title).setText(getString(
                    R.string.recipe_detail_step_title, step.getPosition(), step.getTitle()));
            text(row, R.id.tv_recipe_detail_step_description).setText(step.getDescription());

            TextView type = text(row, R.id.tv_recipe_detail_step_type);
            if (step.getPreparationType() != null) {
                String name = step.getPreparationType().name().replace('_', ' ')
                        .toLowerCase(Locale.ROOT);
                name = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
                type.setText(getString(R.string.recipe_detail_step_type, name));
            } else {
                type.setVisibility(View.GONE);
            }

            TextView duration = text(row, R.id.tv_recipe_detail_step_duration);
            if (step.getDurationMinutes() != null) {
                duration.setText(getString(R.string.recipe_detail_step_duration,
                        step.getDurationMinutes()));
            } else {
                duration.setVisibility(View.GONE);
            }

            LinearLayout photos = row.findViewById(R.id.ll_recipe_detail_step_photos);
            for (MediaAsset photo : step.getPhotos()) {
                if (photo == null || photo.getUri() == null || photo.getUri().isBlank()) continue;

                ImageView image = new ImageView(requireContext());
                int size = Math.round(160 * getResources().getDisplayMetrics().density);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
                params.setMarginEnd(Math.round(8 * getResources().getDisplayMetrics().density));
                image.setLayoutParams(params);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setContentDescription(getString(R.string.recipe_detail_photo_description));
                photos.addView(image);
                Glide.with(this).load(photo.getUri()).into(image);
            }
            row.findViewById(R.id.scroll_recipe_detail_step_photos).setVisibility(
                    photos.getChildCount() == 0 ? View.GONE : View.VISIBLE);
            steps.addView(row);
        }
    }

    private void clearPreparationSteps(View root) {
        LinearLayout steps = root.findViewById(R.id.ll_recipe_detail_saved_steps);
        for (int i = 0; i < steps.getChildCount(); i++) {
            LinearLayout photos = steps.getChildAt(i).findViewById(R.id.ll_recipe_detail_step_photos);
            for (int j = 0; j < photos.getChildCount(); j++) {
                Glide.with(this).clear(photos.getChildAt(j));
            }
        }
        steps.removeAllViews();
    }

    private void setupFeedback(View root, String recipeId) {
        ratings = new RecipeRatings(this, root, recipeId);
        ratings.start();
        root.findViewById(R.id.recipe_add_comment).setEnabled(true);
        discussion = new RecipeDiscussion(this, root, recipeId);
        discussion.start();
    }

    private void setupRecipeMenu(MaterialToolbar toolbar, String recipeId) {
        toolbar.inflateMenu(R.menu.recipe_detail_menu);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() != R.id.recipe_detail_report) {
                return false;
            }

            MainActivity activity = (MainActivity) requireActivity();
            activity.openProtectedFragment(ReportFormFragment.newForTarget(recipeId));
            return true;
        });
    }

    private void setupAddToShoppingList(View root, RecipeSearchPreviewData.Recipe recipe, ArrayList<String> ingredientRows) {
        View addButton = root.findViewById(R.id.recipe_detail_add_to_shopping);
        if (ingredientRows.isEmpty()) {
            return;
        }

        addButton.setVisibility(View.VISIBLE);
        addButton.setOnClickListener(view -> {
            MainActivity activity = (MainActivity) requireActivity();
            activity.openProtectedFragment(RecipeIngredientsToListFragment.newInstance(
                    getString(recipe.title), recipe.servings, ingredientRows));
        });
    }

    private ArrayList<String> formatIngredientRows(RecipeSearchPreviewData.Recipe recipe) {
        ArrayList<String> ingredients = new ArrayList<>();
        for (Amount amount : recipe.ingredients) {
            ingredients.add(getString(R.string.search_detail_ingredient,
                    RecipeSearchPreviewData.ingredientName(amount.ingredientId), amount.quantity));
        }
        return ingredients;
    }

    private String formatAllergens(RecipeSearchPreviewData.Recipe recipe) {
        List<String> names = new ArrayList<>();
        for (int allergen : recipe.allergens) {
            names.add(getString(allergen));
        }
        return formatAllergenNames(names);
    }

    private String formatAllergenNames(List<String> names) {
        return names.isEmpty() ? getString(R.string.search_detail_no_allergens)
                : getString(R.string.search_detail_allergens, String.join(", ", names));
    }

    private static TextView text(View root, int viewId) {
        return root.findViewById(viewId);
    }

    private void stopFeedback() {
        if (discussion != null) {
            discussion.stop();
            discussion = null;
        }
        if (ratings != null) {
            ratings.stop();
            ratings = null;
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SERVINGS, selectedServings);
    }

    @Override
    public void onDestroyView() {
        FavoriteMotion.reset(requireView().findViewById(R.id.btn_recipe_detail_favorite));
        stopObservingFavorites();
        stopObservingModifications();
        RecyclerView list = requireView().findViewById(R.id.rv_recipe_detail_modifications);
        list.setAdapter(null);
        stopFeedback();
        if (getView() != null) clearPreparationSteps(getView());
        photoGallery.stop();
        photoGallery = null;
        super.onDestroyView();
    }
}
