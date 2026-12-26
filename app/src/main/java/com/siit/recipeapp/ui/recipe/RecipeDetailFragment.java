package com.siit.recipeapp.ui.recipe;

import android.graphics.Paint;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.ingredient.IngredientKind;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.animation.FavoriteMotion;
import com.siit.recipeapp.ui.comments.RecipeDiscussion;
import com.siit.recipeapp.ui.cooking.CookingFragment;
import com.siit.recipeapp.ui.cooking.CookingIntroFragment;
import com.siit.recipeapp.ui.cooking.CookingSessionStore;
import com.siit.recipeapp.ui.preview.RecipeSearchPreviewData;
import com.siit.recipeapp.ui.report.ReportFormFragment;
import com.siit.recipeapp.ui.report.ReportUi;
import com.siit.recipeapp.ui.search.RecipeSearchAdapter;
import com.siit.recipeapp.ui.shopping.RecipeIngredientsToListFragment;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

// S1 Prikazuje detalje recepta i korisnicke akcije.
public class RecipeDetailFragment extends Fragment {
    // Argumenti

    private static final String ARG_PREVIEW_ID = "preview_recipe_id";
    private static final String ARG_SAVED_ID = "saved_recipe_id";
    private static final String ARG_PUBLIC_ID = "public_recipe_id";
    private static final String STATE_SERVINGS = "selected_servings";

    // Svojstva

    private RecipePhotoGallery photoGallery; // S2
    private Recipe stepPhotoRecipe;
    private Set<String> removedStepPhotos = Set.of();
    private boolean stepPhotoReportingAvailable;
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
    private RecipeSearchAdapter modificationsAdapter;
    private Runnable stopOriginal;
    private Runnable stopModifications;
    private Runnable stopModificationModeration;

    // Nula oznacava originalni broj porcija
    private int selectedServings;

    // Veze

    private RecipeDetailViewModel model;

    // Constructor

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


    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        super.onViewCreated(root, state);

        if (state != null) {
            selectedServings = state.getInt(STATE_SERVINGS, 0);
        }
        photoGallery = new RecipePhotoGallery(this, root, (removed, available) -> {
            if (stepPhotoReportingAvailable != available || !removedStepPhotos.equals(removed)) {
                removedStepPhotos = removed;
                stepPhotoReportingAvailable = available;
                if (stepPhotoRecipe != null) {
                    bindPreparationSteps(root, stepPhotoRecipe);
                }
            }
        });
        root.findViewById(R.id.recipe_rating_stars).setEnabled(false);
        root.findViewById(R.id.recipe_add_comment).setEnabled(false);

        bindSection(root, R.id.header_ingredients, R.id.content_ingredients, R.id.arrow_ingredients, state);
        bindSection(root, R.id.header_allergens, R.id.content_allergens, R.id.arrow_allergens, state);
        bindSection(root, R.id.header_info, R.id.content_info, R.id.arrow_info, state);
        bindSection(root, R.id.header_steps, R.id.content_steps, R.id.arrow_steps, state);
        bindSection(root, R.id.header_manage, R.id.content_manage, R.id.arrow_manage, state);
        bindSection(root, R.id.header_modifications, R.id.content_modifications, R.id.arrow_modifications, state);
        bindSection(root, R.id.header_discussion, R.id.content_discussion, R.id.arrow_discussion, state);
        hidePlaceholderControls(root);

        root.findViewById(R.id.recipe_detail_scroll).setVisibility(View.GONE);
        model = new ViewModelProvider(this).get(RecipeDetailViewModel.class);
        Bundle arguments = getArguments();
        if (arguments == null) {
            arguments = Bundle.EMPTY;
        }
        if (arguments.getString(ARG_SAVED_ID) != null) {
            model.refreshSaved(arguments.getString(ARG_SAVED_ID));
        } else {
            model.load(null, arguments.getString(ARG_PUBLIC_ID), arguments.getString(ARG_PREVIEW_ID));
        }

        observeDeleteResult(root);

        model.state().observe(
                getViewLifecycleOwner(),
                detail -> {
                    renderDetail(root, detail);

                    if (detail.recipe != null && detail.notice == 0) {
                        model.recordView(detail.recipe); // S3
                    }
                }
        );
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SERVINGS, selectedServings);
        if (getView() != null) {
            int[] sections = {
                    R.id.content_ingredients, R.id.content_allergens, R.id.content_info, R.id.content_steps,
                    R.id.content_manage, R.id.content_modifications, R.id.content_discussion};
            for (int id : sections) {
                outState.putBoolean("section_" + id, requireView().findViewById(id).getVisibility() == View.VISIBLE);
            }
        }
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
        resetStepPhotoModeration();
        super.onDestroyView();
    }


    // ===== Prikaz recepta =====

    private void hidePlaceholderControls(View root) {
        root.findViewById(R.id.tv_recipe_detail_region).setVisibility(View.GONE);
        root.findViewById(R.id.recipe_detail_actions).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_decrease).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_increase).setVisibility(View.GONE);
        root.findViewById(R.id.btn_recipe_detail_reset_servings).setVisibility(View.GONE);
    }

    private void showPreviewRecipe(View root, RecipeSearchPreviewData.Recipe recipe) {
        setupFeedback(root, recipe.id);
        photoGallery.showPreview(recipe.photo);
        text(root, R.id.tv_recipe_detail_name).setText(recipe.title);
        String author = getString(R.string.search_sample_author).replaceFirst("^By\\s+", "");
        text(root, R.id.tv_recipe_detail_author).setText(author);
        text(root, R.id.tv_recipe_detail_duration).setText(getString(
                R.string.detail_minutes, recipe.minutes));
        text(root, R.id.tv_recipe_detail_description).setVisibility(View.VISIBLE);
        text(root, R.id.tv_recipe_detail_description).setText(recipe.description);
        text(root, R.id.tv_recipe_detail_servings).setText(String.valueOf(recipe.servings));
        bindIngredients(root, recipe.ingredients, 1.0);
        setOptionalText(root, R.id.tv_recipe_detail_meal_type,
                getString(recipe.meal));
        setOptionalText(root, R.id.tv_recipe_detail_dish_type,
                getString(recipe.dish));
        setOptionalText(root, R.id.tv_recipe_detail_diet_type,
                getString(recipe.diet));
        stripeInfoRows(root);
        setupAddToShoppingList(root, getString(recipe.title), recipe.servings, recipe.ingredients, 1.0);
        text(root, R.id.tv_recipe_detail_allergens).setText(formatAllergens(recipe));
        resetStepPhotoModeration();
        clearPreparationSteps(root);
        text(root, R.id.tv_recipe_detail_steps_preview).setVisibility(View.VISIBLE);
        text(root, R.id.tv_recipe_detail_steps_preview).setText(recipe.directions);
    }

    private void renderDetail(View root, RecipeDetailViewModel.State detail) {
        if (detail.preview != null) {
            if (discussion == null) {
                showPreviewRecipe(root, detail.preview);
            }
        } else if (detail.recipe != null) {
            bindRecipe(root, detail.recipe);
            if (discussion == null) {
                setupFeedback(root, detail.recipe.getId());
            }
        } else if (discussion != null) {
            stopFeedback();
            photoGallery.stop();
            resetStepPhotoModeration();
        }

        boolean showContent = detail.notice == 0 && (detail.recipe != null || detail.preview != null);
        root.findViewById(R.id.recipe_detail_scroll).setVisibility(showContent ? View.VISIBLE : View.GONE);
        String recipeId = showContent && detail.recipe != null ? detail.recipe.getId() : null;
        bindRecipeReport(root, recipeId); // S2
        bindFavorite(root, recipeId);
        bindCooking(root, showContent ? detail.recipe : null);
        bindModify(root, showContent ? detail.recipe : null);
        bindManagement(root, showContent ? detail.recipe : null);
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
        if (stepPhotoRecipe == null || !Objects.equals(stepPhotoRecipe.getId(), recipe.getId())) {
            resetStepPhotoModeration();
        }
        stepPhotoRecipe = recipe;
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
                getString(R.string.detail_minutes, recipe.getPreparationMinutes()));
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
                || model.getOwnerId() == null) {
            stopObservingFavorites();
            button.setVisibility(recipeId == null ? View.GONE : View.VISIBLE);
            button.setImageResource(R.drawable.ic_recipe_favorite_outline);
            button.setEnabled(true);
            View.OnClickListener login = v -> ((MainActivity) requireActivity()).requireVerifiedSession();
            button.setOnClickListener(recipeId == null ? null : login);
            return;
        }
        if (recipeId.equals(favoriteRecipeId)) return;

        stopObservingFavorites();
        favoriteRecipeId = recipeId;
        button.setVisibility(View.VISIBLE);
        button.setEnabled(false);

        Object binding = new Object();
        favoriteBinding = binding;
        button.setOnClickListener(v -> {
            if (!favoriteReady || favoriteBinding != binding) return;

            boolean adding = !favorite;
            FavoriteMotion.play(button, adding);

            model.setFavorite(recipeId, adding).addOnFailureListener(error -> {
                if (favoriteBinding == binding && isAdded()) {
                    Toast.makeText(requireContext(), R.string.recipe_favorite_save_failed,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });

        stopFavorites = model.observeFavoriteIds(ids -> {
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
            button.setEnabled(false);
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
        author.setText(recipe.getAuthorUsername());
        String authorId = recipe.getAuthorId();
        if (authorId == null || authorId.isBlank()) {
            author.setOnClickListener(null);
            author.setClickable(false);
            author.setPaintFlags(author.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
            author.setTextColor(requireContext().getColor(R.color.app_text));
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
                recipe.getMealType() == null ? null : recipe.getMealType().getName());
        setOptionalText(root, R.id.tv_recipe_detail_dish_type,
                recipe.getDishType() == null ? null : recipe.getDishType().getName());
        setOptionalText(root, R.id.tv_recipe_detail_diet_type,
                recipe.getDietType() == null ? null : recipe.getDietType().getName());

        String origin = formatLocation(recipe.getOrigin());
        setOptionalText(root, R.id.tv_recipe_detail_origin,
                origin.isEmpty() ? null : origin);

        String authorLocation = formatLocation(recipe.getAuthorLocation());
        setOptionalText(root, R.id.tv_recipe_detail_region,
                authorLocation.isEmpty() ? null : authorLocation);

        String story = recipe.getStory();
        setOptionalText(root, R.id.tv_recipe_detail_story, story);
        root.findViewById(R.id.tv_recipe_detail_story_title).setVisibility(
                story == null || story.isBlank() ? View.GONE : View.VISIBLE);

        stripeInfoRows(root);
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


    // ===== Modifikacije =====

    private void bindModify(View root, Recipe recipe) {
        View row = root.findViewById(R.id.recipe_detail_modification_row);
        View button = root.findViewById(R.id.btn_recipe_detail_modify);
        boolean available = recipe != null
                && model.getOwnerId() != null;
        row.setVisibility(available ? View.VISIBLE : View.GONE);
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
        originalLink.setMovementMethod(null);
        originalLink.setText(null);
        originalLink.setClickable(false);
        if (recipeId == null || recipeId.isBlank()) return;

        modificationRecipeId = recipeId;
        originalRecipeId = originalId;
        Object binding = new Object();
        modificationBinding = binding;

        ReportService reports = ReportUi.serviceIfConfigured(requireContext());
        modificationsAdapter = new RecipeSearchAdapter(modification -> openRelatedRecipe(modification.getId()),
                Glide.with(this), reports, model.getOwnerId(), false, model.getRecipeService());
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

        stopModifications = model.observeModifications(recipeId, (values, cached) -> {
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
            stopOriginal = model.observePublicRecipe(originalRecipeId, (value, cached) -> {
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
        section.setVisibility(View.VISIBLE);
        if (modificationsFailed || moderationFailed) {
            modificationsAdapter.submitRecipes(new ArrayList<>());
            list.setVisibility(View.GONE);
            notice.setText(R.string.recipe_modifications_load_failed);
            notice.setVisibility(View.VISIBLE);
            return;
        }
        if (modifications == null || removedRecipeIds == null) {
            list.setVisibility(View.GONE);
            notice.setVisibility(View.GONE);
            return;
        }

        List<Recipe> visible = new ArrayList<>();
        for (Recipe modification : modifications) {
            if (!removedRecipeIds.contains(modification.getId())) visible.add(modification);
        }
        modificationsAdapter.submitRecipes(visible);
        list.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
        notice.setVisibility(View.GONE);
    }

    private void bindOriginalLink(View root) {
        TextView link = text(root, R.id.tv_recipe_detail_original);
        link.setVisibility(originalRecipeId == null ? View.GONE : View.VISIBLE);
        link.setOnClickListener(null);
        link.setMovementMethod(null);
        link.setClickable(false);
        if (originalRecipeId == null) return;

        if (moderationFailed || (removedRecipeIds != null && removedRecipeIds.contains(originalRecipeId))
                || (originalLoaded && (originalRecipe == null || originalRecipe.getTitle() == null
                || originalRecipe.getTitle().isBlank()))) {
            link.setText(R.string.recipe_original_unavailable);
        } else if (!originalLoaded || removedRecipeIds == null) {
            link.setText(R.string.recipe_original_loading);
        } else {
            // Samo naziv originalnog recepta predstavlja link.
            String title = originalRecipe.getTitle();
            String label = getString(R.string.recipe_original_link, title);
            SpannableString text = new SpannableString(label);
            String id = originalRecipeId;

            text.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    openRelatedRecipe(id);
                }
            }, label.length() - title.length(), label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

            link.setText(text);
            link.setMovementMethod(LinkMovementMethod.getInstance());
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
        View row = root.findViewById(R.id.recipe_detail_cooking_row_steps);
        View button = root.findViewById(R.id.btn_recipe_detail_cook_steps);
        boolean available = recipe != null && recipe.getSteps() != null
                && !recipe.getSteps().isEmpty();
        row.setVisibility(available ? View.VISIBLE : View.GONE);
        button.setOnClickListener(null);
        if (!available) return;

        CookingSessionStore session = new CookingSessionStore(requireContext(), recipe.getId());
        int description = session.exists() ? R.string.recipe_detail_continue_cooking : R.string.recipe_detail_cook;
        text(root, R.id.tv_recipe_detail_cook_label_steps).setText(description);
        button.setContentDescription(getString(description));
        button.setTooltipText(getString(description));
        button.setOnClickListener(v -> {
            boolean saved = getArguments() != null && getArguments().containsKey(ARG_SAVED_ID);
            Fragment fragment = session.exists()
                    ? CookingFragment.newInstance(recipe.getId(), saved)
                    : CookingIntroFragment.newInstance(recipe.getId(), saved, displayedServings(recipe));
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

        text(root, R.id.tv_recipe_detail_servings).setText(String.valueOf(servings));
        root.findViewById(R.id.btn_recipe_detail_decrease).setEnabled(servings > 1);
        root.findViewById(R.id.btn_recipe_detail_increase).setEnabled(
                servings > 0 && servings < Integer.MAX_VALUE);
        root.findViewById(R.id.btn_recipe_detail_reset_servings).setEnabled(
                originalServings > 0 && servings != originalServings);

        double factor = originalServings > 0 ? (double) servings / originalServings : 1.0;
        bindIngredients(root, recipe.getIngredients(), factor);
        // S2 Prosledjivanje skaliranih kolicina listi za kupovinu.
        setupAddToShoppingList(root, recipe.getTitle(), servings, recipe.getIngredients(), factor);
    }

    private void bindIngredients(View root, List<RecipeIngredient> ingredients, double factor) {
        LinearLayout rows = root.findViewById(R.id.ll_recipe_detail_ingredients);
        rows.removeAllViews();
        text(root, R.id.tv_recipe_detail_ingredients_preview).setVisibility(View.GONE);
        NumberFormat quantityFormat = NumberFormat.getNumberInstance();
        quantityFormat.setMaximumFractionDigits(6);
        for (RecipeIngredient ingredient : ingredients) {
            String amount = "";
            if (ingredient.getQuantity() != null) {
                amount = quantityFormat.format(ingredient.getQuantity() * factor);
                if (ingredient.getUnit() != null) amount += " " + ingredient.getUnit().getAbbreviation();
            }
            addIngredientRow(rows, ingredient.getIngredient().getName(), amount,
                    ingredient.getIngredient().getKind() == IngredientKind.BRANDED);
        }
    }

    private void addIngredientRow(LinearLayout rows, String name, String quantity, boolean branded) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(8), dp(8));
        if (rows.getChildCount() % 2 == 0) {
            row.setBackgroundColor(requireContext().getColor(R.color.app_surface));
        }
        TextView nameView = new TextView(requireContext());
        nameView.setText(name);
        nameView.setTextSize(14);
        nameView.setTextColor(requireContext().getColor(branded ? R.color.app_primary : R.color.app_text));
        row.addView(nameView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView amountView = new TextView(requireContext());
        amountView.setText(quantity);
        amountView.setTextSize(14);
        amountView.setTextColor(requireContext().getColor(R.color.app_text));
        amountView.setGravity(Gravity.END);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMarginStart(dp(12));
        row.addView(amountView, params);
        rows.addView(row);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void stripeInfoRows(View root) {
        LinearLayout rows = root.findViewById(R.id.recipe_detail_info_rows);
        int index = 0;
        for (int i = 0; i < rows.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) rows.getChildAt(i);
            View value = row.getChildAt(2);
            row.setVisibility(value.getVisibility());
            if (row.getVisibility() != View.VISIBLE) continue;
            row.setBackgroundColor(index++ % 2 == 0
                    ? requireContext().getColor(R.color.app_surface) : android.graphics.Color.TRANSPARENT);
        }
    }

    private void bindAllergens(View root, Recipe recipe) {
        List<String> allergens = new ArrayList<>();
        for (Allergen allergen : recipe.getAllergens()) {
            allergens.add(allergen.getName());
        }
        String allergenText = formatAllergenNames(allergens);
        if (model.hasUnknownAllergens(recipe)) {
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
                type.setText(name);
            } else {
                type.setVisibility(View.GONE);
            }

            TextView duration = text(row, R.id.tv_recipe_detail_step_duration);
            if (step.getDurationMinutes() != null) {
                duration.setText(getString(R.string.detail_minutes,
                        step.getDurationMinutes()));
            } else {
                duration.setVisibility(View.GONE);
            }

            LinearLayout photos = row.findViewById(R.id.ll_recipe_detail_step_photos);
            for (MediaAsset photo : step.getPhotos()) {
                if (photo == null || photo.getUri() == null || photo.getUri().isBlank()) continue;
                String targetId = ReportTarget.recipeStepPhotoTargetId(recipe.getId(), photo.getUri());
                if (targetId != null && removedStepPhotos.contains(targetId)) continue;

                ImageView image = new ImageView(requireContext());
                int size = Math.round(160 * getResources().getDisplayMetrics().density);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
                params.setMarginEnd(Math.round(8 * getResources().getDisplayMetrics().density));
                image.setLayoutParams(params);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setContentDescription(getString(R.string.recipe_detail_photo_description));
                photos.addView(image);
                Glide.with(this).load(photo.getUri()).into(image);
                ReportUi.bindPhotoReport((MainActivity) requireActivity(), image,
                        stepPhotoReportingAvailable ? targetId : null);
            }
            row.findViewById(R.id.scroll_recipe_detail_step_photos).setVisibility(
                    photos.getChildCount() == 0 ? View.GONE : View.VISIBLE);
            steps.addView(row);
        }
    }

    private void resetStepPhotoModeration() {
        stepPhotoRecipe = null;
        removedStepPhotos = Set.of();
        stepPhotoReportingAvailable = false;
    }

    // Uklanjanje prethodnog prikaza koraka i Glide zahteva.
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

    // Upravljanje sopstvenim receptom
    private void bindManagement(View root, Recipe recipe) {
        String owner = model.getOwnerId();
        boolean own = recipe != null && owner != null && owner.equals(recipe.getAuthorId());
        View actions = root.findViewById(R.id.recipe_detail_actions);
        actions.setVisibility(own ? View.VISIBLE : View.GONE);
        if (!own) return;

        root.findViewById(R.id.btn_recipe_detail_edit).setOnClickListener(v ->
                getParentFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container, RecipeEditorFragment.newInstance(recipe.getId()))
                        .addToBackStack(null).commit());
        root.findViewById(R.id.btn_recipe_detail_delete).setEnabled(!model.isDeleting());
        root.findViewById(R.id.btn_recipe_detail_delete).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setMessage(getString(R.string.recipe_editor_delete_confirm, recipe.getTitle()))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(
                                R.string.recipe_editor_delete,
                                (dialog, which) -> deleteRecipe(root, recipe.getId()))
                        .show());
    }

    private void deleteRecipe(View root, String id) {
        root.findViewById(R.id.btn_recipe_detail_delete).setEnabled(false);
        model.deleteRecipe(id);
    }

    private void observeDeleteResult(View root) {
        model.deleteResult().observe(getViewLifecycleOwner(), result -> {
            if (result == null || getView() != root) return;
            model.consumeDeleteResult();
            if (result.success) {
                Toast.makeText(requireContext(), R.string.recipe_editor_deleted, Toast.LENGTH_SHORT).show();
                if (!getParentFragmentManager().isStateSaved()) getParentFragmentManager().popBackStack();
                return;
            }

            root.findViewById(R.id.btn_recipe_detail_delete).setEnabled(true);
            String message = result.message;
            if (message == null) message = getString(R.string.recipe_editor_operation_failed);
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
        });
    }

    // Prosirivanje i skupljanje odeljaka
    private void bindSection(View root, int headerId, int contentId, int arrowId, Bundle state) {
        View header = root.findViewById(headerId);
        View content = root.findViewById(contentId);
        View arrow = root.findViewById(arrowId);
        if (state != null && state.getBoolean("section_" + contentId)) content.setVisibility(View.VISIBLE);
        updateSection(header, content, arrow);
        View.OnClickListener toggle = v -> {
            content.setVisibility(content.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            updateSection(header, content, arrow);
        };
        header.setOnClickListener(toggle);
        arrow.setOnClickListener(toggle);
    }

    private void updateSection(View header, View content, View arrow) {
        boolean expanded = content.getVisibility() == View.VISIBLE;
        arrow.setRotation(expanded ? 180f : 0f);
        String description = getString(expanded ? R.string.detail_collapse : R.string.detail_expand);
        header.setTooltipText(description);
        arrow.setContentDescription(description);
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

    // ===== S2 Discussion i Report =====

    private void setupFeedback(View root, String recipeId) {
        ratings = new RecipeRatings(this, root, recipeId);
        ratings.start();
        root.findViewById(R.id.recipe_add_comment).setEnabled(true);
        discussion = new RecipeDiscussion(this, root, recipeId);
        discussion.start();
    }

    private void bindRecipeReport(View root, @Nullable String recipeId) {
        View button = root.findViewById(R.id.btn_recipe_detail_report);
        boolean available = recipeId != null && !recipeId.isBlank();
        button.setVisibility(available ? View.VISIBLE : View.GONE);
        button.setOnClickListener(available ? view -> {
            MainActivity activity = (MainActivity) requireActivity();
            activity.openProtectedFragment(ReportFormFragment.newForTarget(recipeId));
        } : null);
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


    // ===== S2 Shopping List =====

    private void setupAddToShoppingList(
            View root,
            String name,
            int servings,
            List<RecipeIngredient> ingredients,
            double factor) {
        View addButton = root.findViewById(R.id.recipe_detail_add_to_shopping);
        addButton.setVisibility(ingredients.isEmpty() ? View.GONE : View.VISIBLE);
        addButton.setOnClickListener(ingredients.isEmpty() ? null : view -> {
            List<RecipeIngredient> scaled = new ArrayList<>();
            for (RecipeIngredient row : ingredients) {
                Double quantity = row.getQuantity();
                Double amount = quantity == null ? null : quantity * factor;
                scaled.add(new RecipeIngredient(amount, row.getIngredient(), row.getUnit()));
            }
            MainActivity activity = (MainActivity) requireActivity();
            activity.openProtectedFragment(RecipeIngredientsToListFragment.newInstance(name, servings, scaled));
        });
    }
}
