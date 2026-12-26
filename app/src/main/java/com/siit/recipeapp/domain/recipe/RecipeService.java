package com.siit.recipeapp.domain.recipe;

import android.net.Uri;
import android.util.Log;

import androidx.lifecycle.LiveData;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.ListenerRegistration;

import com.siit.recipeapp.data.model.catalog.Allergen;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeIngredient;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.repository.RecipeRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseFavoriteRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseRecipeCatalogRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseRecipePhotos;
import com.siit.recipeapp.domain.service.LocationGeocodingService;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.domain.service.LocationGeocodingService.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

// S1 Upravlja receptima, omiljenim receptima, alergenima i fotografijama.
public class RecipeService {

    // Veze

    private final RecipeRepository repository;
    private final SupabaseRecipePhotos photos;
    private final FirebaseFavoriteRepository favorites;
    private final FirebaseRecipeCatalogRepository recipeCatalog;
    private final Supplier<LocationGeocodingService> geocodingFactory;


    // Constructor

    public RecipeService(
            RecipeRepository repository,
            SupabaseRecipePhotos photos,
            FirebaseFavoriteRepository favorites,
            FirebaseRecipeCatalogRepository recipeCatalog,
            Supplier<LocationGeocodingService> geocodingFactory) {

        this.repository = repository;
        this.photos = photos;
        this.favorites = favorites;
        this.recipeCatalog = recipeCatalog;
        this.geocodingFactory = geocodingFactory;
    }


    // ===== Citanje recepata =====

    // Pronalazenje recepta
    public Recipe findRecipe(String id) {
        return repository.findRecipe(id);
    }

    // Pracenje promena sopstvenih recepata
    public LiveData<List<Recipe>> observeOwnRecipes() {
        return repository.observeOwnRecipes();
    }


    // ===== Omiljeni recepti =====

    public Runnable observeFavoriteIds(Consumer<Set<String>> onLoaded, Consumer<Exception> onError) {
        return favorites.observeFavoriteIds(onLoaded, onError);
    }

    public Runnable observeFavoriteRecipes(BiConsumer<List<Recipe>, Boolean> onLoaded, Consumer<Exception> onError) {
        return favorites.observeFavoriteRecipes(onLoaded, onError);
    }

    public Task<Void> setFavorite(String recipeId, boolean favorite) {
        return favorites.setFavorite(recipeId, favorite);
    }


    // ===== Modifikacije =====

    public Recipe findPublicRecipe(String recipeId) throws Exception {

        if (recipeCatalog == null) throw new IllegalStateException("Recipe catalog is unavailable.");

        return recipeCatalog.findPublicRecipe(recipeId);
    }

    public Runnable observeModifications(
            String originalRecipeId,
            BiConsumer<List<Recipe>, Boolean> onLoaded,
            Consumer<Exception> onError) {
        if (recipeCatalog == null) {
            onError.accept(new IllegalStateException("Recipe catalog is unavailable."));
            return () -> {};
        }
        ListenerRegistration listener = recipeCatalog.observeModifications(
                originalRecipeId,
                catalogObserver(onLoaded, onError));
        return () -> listener.remove();
    }

    public Runnable observePublicRecipe(
            String recipeId,
            BiConsumer<Recipe, Boolean> onLoaded,
            Consumer<Exception> onError) {
        if (recipeCatalog == null) {
            onError.accept(new IllegalStateException("Recipe catalog is unavailable."));
            return () -> {};
        }
        ListenerRegistration listener = recipeCatalog.observeRecipe(recipeId, catalogObserver(onLoaded, onError));
        return () -> listener.remove();
    }


    // ===== Alergeni =====

    // Odredjivanje alergena na osnovu sastojaka
    public List<Allergen> detectAllergens(List<RecipeIngredient> ingredients, List<Allergen> catalog) {

        List<Allergen> allergens = new ArrayList<>();

        for (RecipeIngredient ingredient : ingredients) {
            List<String> ids = ingredient.getIngredient().getAllergenIds();

            // Nepoznati alergeni nisu isto sto i prazna lista.
            if (ids == null) continue;

            for (String id : ids) {
                Allergen allergen = findAllergen(id, catalog);
                // Svaki alergen se dodaje samo jednom.
                if (!allergens.contains(allergen)) {
                    allergens.add(allergen);
                }
            }
        }

        return allergens;
    }

    public static boolean hasUnknownAllergens(List<RecipeIngredient> ingredients) {
        for (RecipeIngredient ingredient : ingredients) {
            if (ingredient.getIngredient().getAllergenIds() == null) {
                return true;
            }
        }
        return false;
    }

    private Allergen findAllergen(String id, List<Allergen> catalog) {
        for (Allergen allergen : catalog) {
            if (allergen.getId().equals(id)) {
                return allergen;
            }
        }
        throw new IllegalArgumentException("Allergen not found: " + id);
    }


    // ===== Fotografije =====

    // Postavljanje fotografije u udaljeno skladiste
    public String uploadPhoto(Uri source, String ownerId, String recipeId, boolean stepPhoto) throws Exception {
        return photos.upload(source, ownerId, recipeId, stepPhoto);
    }

    // Brisanje fotografije iz udaljenog skladista
    public void deletePhoto(String photoUrl, String ownerId, String recipeId) throws Exception {
        photos.delete(photoUrl, ownerId, recipeId);
    }


    // ===== Cuvanje =====

    // Validacija, postavljanje novih fotografija i cuvanje recepta
    public void saveRecipe(Recipe recipe, List<Allergen> catalog) throws Exception {

        // Validacija pre postavljanja fotografija
        String error = RecipeValidator.getDraftValidationError(recipe);
        if (error != null) throw new IllegalArgumentException(error);

        // Odredjivanje alergena i evidencija novih fotografija
        recipe.setAllergens(detectAllergens(recipe.getIngredients(), catalog));
        Map<MediaAsset, String> uploaded = new LinkedHashMap<>();

        try {
            // Postavljanje fotografija i provera konacnih podataka
            uploadRecipePhotos(recipe, uploaded);
            error = RecipeValidator.getValidationError(recipe);
            if (error != null) throw new IllegalArgumentException(error);

            // S3 Odredjivanje koordinata lokacija
            resolveRecipeLocations(recipe);

            // Cuvanje recepta
            repository.saveRecipe(recipe);

        } catch (Exception failure) {
            rollbackRecipePhotos(recipe, uploaded);
            throw failure;
        }
    }

    private void uploadRecipePhotos(Recipe recipe, Map<MediaAsset, String> uploaded) throws Exception {

        // Glavna i dodatne fotografije
        uploadRecipePhoto(recipe.getMainPhoto(), recipe, false, uploaded);
        for (MediaAsset photo : recipe.getAdditionalPhotos()) {
            uploadRecipePhoto(photo, recipe, false, uploaded);
        }

        // Fotografije koraka pripreme
        for (RecipeStep step : recipe.getSteps()) {
            for (MediaAsset photo : step.getPhotos()) {
                uploadRecipePhoto(photo, recipe, true, uploaded);
            }
        }
    }

    private void uploadRecipePhoto(
            MediaAsset photo,
            Recipe recipe,
            boolean stepPhoto,
            Map<MediaAsset, String> uploaded) throws Exception {

        String source = photo.getUri();
        Uri uri = Uri.parse(source);
        String url;

        // Nova lokalna fotografija ili kopija fotografije originalnog recepta
        if ("content".equals(uri.getScheme())) {
            url = uploadPhoto(uri, recipe.getAuthorId(), recipe.getId(), stepPhoto);
        } else if (recipe.getOriginalRecipeId() != null && SupabaseRecipePhotos.isRecipePhoto(source)
                && !SupabaseRecipePhotos.isOwnedPhoto(source, recipe.getAuthorId(), recipe.getId())) {
            url = photos.copyPhoto(source, recipe.getAuthorId(), recipe.getId(), stepPhoto);
        } else {
            return;
        }

        // Cuvanje prethodne reference za slucaj neuspesnog cuvanja
        uploaded.put(photo, source);
        photo.setUri(url);
    }

    private void rollbackRecipePhotos(Recipe recipe, Map<MediaAsset, String> uploaded) {

        // Uklanjanje samo novopostavljenih fotografija i vracanje prethodnih referenci.
        for (Map.Entry<MediaAsset, String> entry : uploaded.entrySet()) {
            MediaAsset photo = entry.getKey();
            try {
                deletePhoto(photo.getUri(), recipe.getAuthorId(), recipe.getId());
            } catch (Exception cleanupError) {
                Log.w("RecipePhotos", "Could not remove uploaded photo", cleanupError);
            } finally {
                photo.setUri(entry.getValue());
            }
        }
    }


    // ===== Brisanje =====

    // Brisanje recepta
    public void deleteRecipe(String id) {

        if (id == null || id.trim().isEmpty()) throw new IllegalArgumentException("Invalid recipe ID.");

        repository.deleteRecipe(id);
    }


    // ===== Zajednicke pomocne metode =====

    // Prosledjivanje rezultata i gresaka posmatranja kataloga.
    private <T> FirebaseRecipeCatalogRepository.Observer<T> catalogObserver(
            BiConsumer<T, Boolean> onLoaded,
            Consumer<Exception> onError) {
        return new FirebaseRecipeCatalogRepository.Observer<T>() {
            @Override
            public void onData(T value, boolean fromCache) {
                onLoaded.accept(value, fromCache);
            }

            @Override
            public void onError(Exception error) {
                onError.accept(error);
            }
        };
    }


    // ===== S3 Geokodiranje recepata =====

    private void resolveRecipeLocations(Recipe recipe) throws InterruptedException {
        Location origin = recipe.getOrigin();
        Location authorLocation = recipe.getAuthorLocation();

        boolean resolveOrigin = origin != null
                && !LocationGeocodingService.hasCoordinates(origin);

        boolean resolveAuthor = authorLocation != null
                && !LocationGeocodingService.hasCoordinates(authorLocation);

        if (!resolveOrigin && !resolveAuthor) return;

        LocationGeocodingService geocodingService;

        try {
            geocodingService = geocodingFactory.get();
        } catch (RuntimeException error) {
            Log.w("RecipeService", "Geocoding service unavailable", error);
            return;
        }

        if (!geocodingService.isAvailable()) return;

        // Pokretanje oba potrebna zahteva pre cekanja rezultata.
        CompletableFuture<Location> originResult = CompletableFuture.completedFuture(origin);
        if (resolveOrigin) originResult = resolveSafely(geocodingService, origin, Level.PLACE);

        CompletableFuture<Location> authorResult = CompletableFuture.completedFuture(authorLocation);
        if (resolveAuthor) authorResult = resolveSafely(geocodingService, authorLocation, Level.REGION);

        try {
            recipe.setOrigin(originResult.get());
            recipe.setAuthorLocation(authorResult.get());

        } catch (ExecutionException error) {
            Log.w("RecipeService", "Could not resolve recipe locations", error);
        }
    }

    private CompletableFuture<Location> resolveSafely(
            LocationGeocodingService service,
            Location location,
            Level level) {
        try {
            return service.resolve(location, level)
                    .exceptionally(error -> {
                        Log.w("RecipeService", "Could not resolve location", error);
                        return location;
                    });
        } catch (RuntimeException error) {
            Log.w("RecipeService", "Could not start geocoding", error);

            return CompletableFuture.completedFuture(location);
        }
    }

}
