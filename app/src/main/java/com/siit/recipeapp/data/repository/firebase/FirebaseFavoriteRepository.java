package com.siit.recipeapp.data.repository.firebase;

import android.content.Context;
import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.remote.UserDataSession;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

// Cuva i posmatra privatnu listu omiljenih recepata prijavljenog korisnika.
public class FirebaseFavoriteRepository {

    // Svojstva
    private final String ownerId;

    // Veze
    private final Context context;


    // Constructor
    public FirebaseFavoriteRepository(Context context) {
        this.context = context.getApplicationContext();
        this.ownerId = UserDataSession.currentOwnerId(this.context);
    }


    // ===== Posmatranje =====

    // Pracenje privatne kolekcije omiljenih recepata
    public Runnable observeFavoriteIds(Consumer<Set<String>> onLoaded, Consumer<Exception> onError) {

        // Vraceni Runnable sluzi za odjavu listenera kada ekran vise ne posmatra podatke.
        if (!isActiveOwner()) {
            onError.accept(new IllegalStateException("A verified session is required."));
            return () -> {};
        }

        // Snapshot listener dobija pocetnu listu i sve naredne izmene kolekcije.
        ListenerRegistration listener = favorites().addSnapshotListener((snapshot, error) -> {
            if (!isActiveOwner()) {
                onLoaded.accept(Collections.emptySet());
                return;
            }
            if (error != null || snapshot == null) {
                onError.accept(error != null ? error :
                        new IllegalStateException("Favorites unavailable."));
                return;
            }

            Set<String> ids = new HashSet<>();
            for (DocumentSnapshot document : snapshot.getDocuments()) {
                ids.add(document.getId());
            }
            onLoaded.accept(ids);
        });
        return () -> listener.remove();
    }


    // Pracenje stvarnih recepata iz privatne kolekcije omiljenih
    public Runnable observeFavoriteRecipes(BiConsumer<List<Recipe>, Boolean> onLoaded, Consumer<Exception> onError) {

        // Privatna kolekcija sadrzi samo ID-jeve; detalji dolaze iz javnog kataloga.
        FirebaseRecipeCatalogRepository catalog =
                FirebaseRecipeCatalogRepository.createIfConfigured(context);
        if (!isActiveOwner() || catalog == null) {
            onError.accept(new IllegalStateException("Favorites unavailable."));
            return () -> {};
        }

        FavoriteRecipesObservation observation = new FavoriteRecipesObservation(catalog, onLoaded, onError);
        observation.start();
        return () -> observation.stop();
    }


    // ===== Cuvanje =====

    // Dodavanje ili uklanjanje recepta iz omiljenih
    public Task<Void> setFavorite(String recipeId, boolean favorite) {
        if (!isActiveOwner()) {
            return Tasks.forException(new IllegalStateException("A verified session is required."));
        }
        if (recipeId == null || recipeId.isBlank() || recipeId.contains("/")
                || ".".equals(recipeId) || "..".equals(recipeId)) {
            return Tasks.forException(new IllegalArgumentException("Invalid recipe ID."));
        }

        // ID dokumenta je ID recepta, tako da jedan recept ima najvise jedan zapis u kolekciji.
        if (favorite) {
            return favorites().document(recipeId).set(Collections.singletonMap("recipeId", recipeId));
        }
        return favorites().document(recipeId).delete();
    }


    // ===== Privatne metode =====

    private boolean isActiveOwner() {
        // Repo pamti vlasnika pri kreiranju; stari listener ne sme citati podatke posle promene naloga.
        return ownerId != null && ownerId.equals(UserDataSession.currentOwnerId(context));
    }

    private CollectionReference favorites() {
        return FirebaseFirestore.getInstance().collection("users")
                .document(ownerId)
                .collection("favorites");
    }


    // ===== Pracenje liste omiljenih =====

    // Jedan zapis po omiljenom receptu, bez ponovnog ucitavanja ostalih pri promeni srca.
    private static final class FavoriteRecipe {
        // Poslednji poznati recept i njegov listener; incomplete oznacava nepotpun ili cache rezultat.
        private ListenerRegistration listener;
        private Recipe recipe;
        private boolean incomplete = true;
    }

    // Jedan listener prati ID-jeve, a pojedinacni listeneri prate sadrzaj svakog recepta.
    private final class FavoriteRecipesObservation {

        // Veze
        private final FirebaseRecipeCatalogRepository catalog;
        private final BiConsumer<List<Recipe>, Boolean> onLoaded;
        private final Consumer<Exception> onError;

        // Svojstva
        private final Map<String, FavoriteRecipe> entries = new HashMap<>();
        private ListenerRegistration favoriteListener;
        private boolean active = true;
        private boolean fromCache;

        // Constructor
        private FavoriteRecipesObservation(
                FirebaseRecipeCatalogRepository catalog,
                BiConsumer<List<Recipe>, Boolean> onLoaded,
                Consumer<Exception> onError) {
            this.catalog = catalog;
            this.onLoaded = onLoaded;
            this.onError = onError;
        }

        private void start() {

            // INCLUDE obuhvata i promene metapodataka, npr. prelazak sa cache-a na server.
            favoriteListener = favorites().addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                if (!active) return;
                if (!isActiveOwner() || error != null || snapshot == null) {
                    stop();
                    onError.accept(error != null ? error : new IllegalStateException("Favorites unavailable."));
                    return;
                }

                fromCache = snapshot.getMetadata().isFromCache();
                Set<String> ids = new HashSet<>();
                for (DocumentSnapshot document : snapshot.getDocuments()) {
                    ids.add(document.getId());
                }

                updateObservedRecipes(ids);
                publish();
            });
        }

        private void updateObservedRecipes(Set<String> ids) {

            // Kopija kljuceva omogucava brisanje iz originalne mape tokom iteracije.
            for (String id : new ArrayList<>(entries.keySet())) {
                if (!ids.contains(id)) {
                    FavoriteRecipe entry = entries.remove(id);
                    if (entry.listener != null) entry.listener.remove();
                }
            }

            // Postojeci listeneri ostaju aktivni; pokrecemo samo one koji nedostaju.
            for (String id : ids) {
                if (!entries.containsKey(id)) observeRecipe(id);
            }
        }

        private void observeRecipe(String id) {
            // Zapis se dodaje pre registracije listenera radi provere identiteta u callback-u.
            FavoriteRecipe entry = new FavoriteRecipe();
            entries.put(id, entry);
            entry.listener = catalog.observeRecipe(id, new FirebaseRecipeCatalogRepository.Observer<Recipe>() {
                @Override
                public void onData(Recipe recipe, boolean cached) {
                    if (!isCurrentEntry(id, entry)) return;
                    entry.recipe = recipe;
                    entry.incomplete = cached;
                    publish();
                }

                @Override
                public void onError(Exception error) {
                    if (!isCurrentEntry(id, entry)) return;
                    Log.w("Favorites", "Could not load recipe " + id, error);
                    entry.recipe = null;
                    entry.incomplete = true;
                    publish();
                }
            });
        }

        private boolean isCurrentEntry(String id, FavoriteRecipe entry) {
            // Ignorise zakasneli callback uklonjenog ili ponovo dodatog recepta.
            return active && isActiveOwner() && entries.get(id) == entry;
        }

        private void publish() {
            if (!active || !isActiveOwner()) return;

            List<Recipe> recipes = new ArrayList<>();
            // Lista je nepotpuna ako je kolekcija iz cache-a ili neki recept jos nije potvrdjen.
            boolean incomplete = fromCache;
            for (FavoriteRecipe entry : entries.values()) {
                if (entry.recipe != null) recipes.add(entry.recipe);
                if (entry.incomplete) incomplete = true;
            }
            recipes.sort((first, second) -> second.getCreatedAt().compareTo(first.getCreatedAt()));
            onLoaded.accept(recipes, incomplete);
        }

        private void stop() {
            // Prvo onemogucavamo callback-ove, zatim uklanjamo sve registrovane listenere.
            active = false;
            if (favoriteListener != null) favoriteListener.remove();
            for (FavoriteRecipe entry : entries.values()) {
                if (entry.listener != null) entry.listener.remove();
            }
            entries.clear();
        }
    }
}
