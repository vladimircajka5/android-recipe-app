package com.siit.recipeapp.data.remote;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.siit.recipeapp.data.local.mapper.EntityMapper;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.SyncState;
import com.siit.recipeapp.data.local.entity.IngredientEntity;
import com.siit.recipeapp.data.local.entity.PantryEntity;
import com.siit.recipeapp.data.local.entity.ProductEntity;
import com.siit.recipeapp.data.local.entity.RecipeEntity;
import com.siit.recipeapp.data.local.entity.ShoppingListEntity;
import com.siit.recipeapp.data.local.entity.ShoppingListItemEntity;
import com.siit.recipeapp.data.local.entity.SyncTombstoneEntity;
import com.siit.recipeapp.data.local.entity.UserProfileEntity;
import com.siit.recipeapp.data.repository.supabase.RecipePhotoCleanup;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class FirestoreSyncManager {
    private interface TaskOperation {
        com.google.android.gms.tasks.Task<Void> run();
    }
    public interface Callback {
        void onComplete();
        void onError(@NonNull Exception exception);
    }

    private final Context context;
    private final RecipeDatabase database;
    private final FirebaseFirestore firestore;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public FirestoreSyncManager(Context context, RecipeDatabase database) {
        this.context = context.getApplicationContext();
        this.database = database;
        this.firestore = FirebaseFirestore.getInstance();
    }

    public void sync(String userId, Callback callback) {
        executor.execute(() -> {
            try {
                if (userId == null || userId.trim().isEmpty()) {
                    callback.onError(new IllegalArgumentException(
                            "A signed-in user is required."));
                    return;
                }

                if (!userId.equals(UserDataSession.currentOwnerId(context))) {
                    callback.onError(new IllegalStateException(
                            "Account changed before synchronization."));
                    return;
                }

                if (!isOnline()) {
                    callback.onComplete();
                    return;
                }

                pushPending(userId, callback);
            } catch (Exception error) {
                callback.onError(error);
            }
        });
    }

    private void pushPending(String userId, Callback callback) {
        List<PantryEntity> pantry = database.pantryDao().getPending(userId);
        List<ShoppingListEntity> lists = database.shoppingDao().getPendingLists(userId);
        List<ShoppingListItemEntity> items = database.shoppingDao().getPendingItems(userId);
        List<SyncTombstoneEntity> tombstones = database.syncDao().getTombstones(userId);
        UserProfileEntity profile = database.userProfileDao().getPending(userId);


        com.google.android.gms.tasks.Task<Void> task = com.google.android.gms.tasks.Tasks.forResult(null);

        if (profile != null) {
            task = next(task, () -> firestore
                    .collection("users")
                    .document(userId)
                    .update(profileMap(profile)));

            task = markAfter(task, () ->
                    database.userProfileDao().markSynced(
                            userId,
                            profile.localRevision
                    ));
        }

        for (SyncTombstoneEntity tombstone : tombstones) {

            if ("recipes".equals(tombstone.collection)
                    || RecipePhotoCleanup.COLLECTION.equals(tombstone.collection)) {
                continue;
            }


            task = next(task, () -> firestore
                    .collection("users").document(userId)
                    .collection(tombstone.collection)
                    .document(tombstone.documentId)
                    .set(tombstoneMap(tombstone)));
            task = markAfter(task, () ->
                    database.syncDao().deleteSyncedTombstone(
                            tombstone.key,
                            userId,
                            tombstone.localRevision));
        }
        for (PantryEntity item : pantry) {
            task = next(task, () -> firestore
                    .collection("users").document(userId).collection("pantry")
                    .document(item.id).set(pantryMap(item)));
            task = markAfter(task, () ->
                    database.pantryDao().markSynced(
                            item.id,
                            userId,
                            item.localRevision
                    ));
        }
        for (ShoppingListEntity list : lists) {
            task = next(task, () -> firestore
                    .collection("users").document(userId).collection("shoppingLists")
                    .document(list.id).set(listMap(list)));
            task = markAfter(task, () ->
                    database.shoppingDao().markListSynced(
                            list.id,
                            userId,
                            list.localRevision
                    ));
        }
        for (ShoppingListItemEntity item : items) {
            task = next(task, () -> firestore
                    .collection("users").document(userId).collection("shoppingItems")
                    .document(item.id).set(itemMap(item)));
            task = markAfter(task, () ->
                    database.shoppingDao().markItemSynced(
                            item.id,
                            userId,
                            item.localRevision
                    ));
        }

        task.addOnSuccessListener(executor, ignored -> pullRemote(userId, callback))
                .addOnFailureListener(executor, callback::onError);
    }

    private com.google.android.gms.tasks.Task<Void> next(
            com.google.android.gms.tasks.Task<Void> previous, TaskOperation operation) {
        return previous.continueWithTask(executor, result -> {
            if (!result.isSuccessful()) {
                return com.google.android.gms.tasks.Tasks.forException(
                        result.getException() == null
                                ? new IllegalStateException("Synchronization failed")
                                : result.getException());
            }
            return operation.run();
        });
    }
    private com.google.android.gms.tasks.Task<Void> markAfter(
            com.google.android.gms.tasks.Task<Void> task, Runnable action) {
        return task.continueWithTask(executor, previous -> {
            if (!previous.isSuccessful()) {
                return com.google.android.gms.tasks.Tasks.forException(
                        previous.getException() == null
                                ? new IllegalStateException("Synchronization failed")
                                : previous.getException());
            }
            action.run();
            return com.google.android.gms.tasks.Tasks.forResult(null);
        });
    }

    private void pullRemote(String userId, Callback callback) {
        com.google.android.gms.tasks.Task<QuerySnapshot> pantryTask = firestore
                .collection("users").document(userId).collection("pantry").get();

        com.google.android.gms.tasks.Task<QuerySnapshot> listsTask = firestore
                .collection("users").document(userId).collection("shoppingLists").get();

        com.google.android.gms.tasks.Task<QuerySnapshot> itemsTask = firestore
                .collection("users").document(userId).collection("shoppingItems").get();

        com.google.android.gms.tasks.Task<DocumentSnapshot> profileTask = firestore
                .collection("users").document(userId).get();

        com.google.android.gms.tasks.Tasks
                .whenAllSuccess(pantryTask, listsTask, itemsTask, profileTask)
                .addOnSuccessListener(executor, results -> {
                    try {
                        database.runInTransaction(() -> {
                            if (!userId.equals(
                                    UserDataSession.currentOwnerId(context))) {
                                throw new IllegalStateException(
                                        "Account changed during synchronization.");
                            }

                            mergePantry(userId, (QuerySnapshot) results.get(0));
                            mergeLists(userId, (QuerySnapshot) results.get(1));
                            mergeItems(userId, (QuerySnapshot) results.get(2));
                            mergeProfile(userId, (DocumentSnapshot) results.get(3));
                        });
                    } catch (Exception error) {
                        callback.onError(error);
                        return;
                    }

                    syncRecipes(userId, callback);
                })
                .addOnFailureListener(executor, callback::onError);
    }

    private void mergePantry(String userId, QuerySnapshot snapshot) {
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            PantryEntity local = database.pantryDao()
                    .findById(document.getId());

            if (local != null) {
                requireSameOwner(userId, local.ownerId);
            }

            if (!canApplyRemote(
                    userId,
                    "pantry",
                    document,
                    local == null ? null : local.syncState,
                    local == null ? 0 : local.updatedAt)) {
                continue;
            }

            if (Boolean.TRUE.equals(document.getBoolean("deleted"))) {
                if (local != null) {
                    database.pantryDao().deleteById(local.id);
                }
                continue;
            }

            PantryEntity remote = pantryEntity(document);

            remote.ownerId = userId;
            restoreReferences(document, remote.ingredientId, remote.productId);
            database.pantryDao().upsert(remote);
        }
    }

    private void mergeLists(String userId, QuerySnapshot snapshot) {
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            ShoppingListEntity local = database.shoppingDao()
                    .findList(document.getId());

            if (local != null) {
                requireSameOwner(userId, local.ownerId);
            }

            if (!canApplyRemote(
                    userId,
                    "shoppingLists",
                    document,
                    local == null ? null : local.syncState,
                    local == null ? 0 : local.updatedAt)) {
                continue;
            }

            if (Boolean.TRUE.equals(document.getBoolean("deleted"))) {
                if (local != null) {
                    if (hasPendingItems(userId, local.id)) {
                        continue;
                    }

                    database.shoppingDao().deleteItemsForList(local.id);
                    database.shoppingDao().deleteList(local.id);
                }
                continue;
            }

            ShoppingListEntity remote = listEntity(document);
            remote.ownerId = userId;

            database.shoppingDao().upsertList(remote);
        }
    }

    private void mergeItems(String userId, QuerySnapshot snapshot) {
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            ShoppingListItemEntity local = database.shoppingDao()
                    .findItem(document.getId());

            if (local != null
                    && database.shoppingDao()
                    .findItemForOwner(local.id, userId) == null) {
                throw new IllegalStateException(
                        "Shopping item ID is not owned by this account.");
            }

            if (!canApplyRemote(
                    userId,
                    "shoppingItems",
                    document,
                    local == null ? null : local.syncState,
                    local == null ? 0 : local.updatedAt)) {
                continue;
            }

            if (Boolean.TRUE.equals(document.getBoolean("deleted"))) {
                if (local != null) {
                    database.shoppingDao().deleteItem(local.id);
                }
                continue;
            }

            ShoppingListItemEntity remote = itemEntity(document);

            if (remote.shoppingListId == null
                    || hasPendingDeletion(
                    userId, "shoppingLists", remote.shoppingListId)) {
                continue;
            }

            ShoppingListEntity parent = database.shoppingDao()
                    .findListForOwner(remote.shoppingListId, userId);

            if (parent == null) {
                continue;
            }
            restoreReferences(document, remote.ingredientId, null);
            database.shoppingDao().upsertItem(remote);
        }
    }

    private void mergeProfile(String userId, DocumentSnapshot document) {
        if (!document.exists()) {
            return;
        }

        UserProfileEntity local = database.userProfileDao()
                .getProfile(userId);

        if (local != null
                && SyncState.PENDING.name().equals(local.syncState)) {
            return;
        }

        long remoteUpdatedAt = longValue(document, "updatedAt");

        if (local != null && remoteUpdatedAt < local.updatedAt) {
            return;
        }

        String username = document.getString("username");

        if (username == null || username.trim().isEmpty()) {
            throw new IllegalStateException(
                    "User profile is missing its username.");
        }

        UserProfileEntity profile = new UserProfileEntity();

        profile.ownerId = userId;
        profile.username = username;
        profile.biography = document.getString("biography");
        profile.country = document.getString("country");
        profile.region = document.getString("region");
        profile.city = document.getString("city");
        profile.latitude = document.getDouble("latitude");
        profile.longitude = document.getDouble("longitude");

        // Preuzimanje ne menja sliku sacuvanu na ovom uredjaju
        profile.localImageUri = local == null
                ? null
                : local.localImageUri;

        profile.syncState = SyncState.SYNCED.name();
        profile.updatedAt = remoteUpdatedAt;

        database.userProfileDao().upsert(profile);
    }
    private boolean canApplyRemote(
            String userId,
            String collection,
            DocumentSnapshot document,
            String localState,
            long localUpdatedAt) {

        if (SyncState.PENDING.name().equals(localState)) {
            return false;
        }

        if (hasPendingDeletion(userId, collection, document.getId())) {
            return false;
        }

        return longValue(document, "updatedAt") >= localUpdatedAt;
    }

    private boolean hasPendingDeletion(
            String userId, String collection, String documentId) {

        return database.syncDao().findTombstone(
                collection + "/" + documentId,
                userId
        ) != null;
    }

    private boolean hasPendingItems(String userId, String listId) {
        for (ShoppingListItemEntity item :
                database.shoppingDao().itemsForOwner(listId, userId)) {

            if (SyncState.PENDING.name().equals(item.syncState)) {
                return true;
            }
        }

        return false;
    }

    private void requireSameOwner(String userId, String localOwnerId) {
        if (!userId.equals(localOwnerId)) {
            throw new IllegalStateException(
                    "Local record ID belongs to another owner.");
        }
    }

    private Map<String, Object> pantryMap(PantryEntity item) {
        Map<String, Object> values = new HashMap<>();
        values.put("id", item.id);
        values.put("ownerId", item.ownerId);
        values.put("ingredientId", item.ingredientId);
        values.put("productId", item.productId);
        values.put("brand", item.brand);
        values.put("quantity", item.quantity);
        values.put("unitId", item.unitId);
        values.put("expirationDate", item.expirationDate == null ? null : item.expirationDate.toString());
        values.put("updatedAt", item.updatedAt);
        values.put("ingredientSnapshot", ingredientSnapshot(item.ingredientId));
        values.put("productSnapshot", productSnapshot(item.productId));
        return values;
    }

    private Map<String, Object> tombstoneMap(SyncTombstoneEntity tombstone) {
        Map<String, Object> values = new HashMap<>();
        values.put("id", tombstone.documentId);
        values.put("ownerId", tombstone.ownerId);
        values.put("deleted", true);
        values.put("updatedAt", tombstone.updatedAt);
        return values;
    }

    private Map<String, Object> listMap(ShoppingListEntity list) {
        Map<String, Object> values = new HashMap<>();
        values.put("id", list.id);
        values.put("ownerId", list.ownerId);
        values.put("name", list.name);
        values.put("createdAt", list.createdAt == null ? null : list.createdAt.toString());
        values.put("plannedPurchaseAt", list.plannedPurchaseAt == null ? null : list.plannedPurchaseAt.toString());
        values.put("permanent", list.permanent);
        values.put("status", list.status);
        values.put("updatedAt", list.updatedAt);
        return values;
    }

    private Map<String, Object> itemMap(ShoppingListItemEntity item) {
        Map<String, Object> values = new HashMap<>();
        values.put("id", item.id);
        values.put("shoppingListId", item.shoppingListId);
        values.put("ingredientId", item.ingredientId);
        values.put("quantity", item.quantity);
        values.put("unitId", item.unitId);
        values.put("purchased", item.purchased);
        values.put("updatedAt", item.updatedAt);
        values.put("ingredientSnapshot", ingredientSnapshot(item.ingredientId));
        return values;
    }

    private PantryEntity pantryEntity(DocumentSnapshot document) {
        PantryEntity result = new PantryEntity();
        result.id = document.getId();
        result.ownerId = document.getString("ownerId");
        result.ingredientId = document.getString("ingredientId");
        result.productId = document.getString("productId");
        result.brand = document.getString("brand");
        result.quantity = document.getDouble("quantity");
        result.unitId = document.getString("unitId");
        String expiration = document.getString("expirationDate");
        result.expirationDate = expiration == null ? null : java.time.LocalDate.parse(expiration);
        result.updatedAt = longValue(document, "updatedAt");
        result.syncState = SyncState.SYNCED.name();
        return result;
    }

    private ShoppingListEntity listEntity(DocumentSnapshot document) {
        ShoppingListEntity result = new ShoppingListEntity();
        result.id = document.getId();
        result.ownerId = document.getString("ownerId");
        result.name = document.getString("name");
        String created = document.getString("createdAt");
        String planned = document.getString("plannedPurchaseAt");
        result.createdAt = created == null ? null : java.time.LocalDateTime.parse(created);
        result.plannedPurchaseAt = planned == null ? null : java.time.LocalDateTime.parse(planned);
        result.permanent = Boolean.TRUE.equals(document.getBoolean("permanent"));
        result.status = document.getString("status");
        result.updatedAt = longValue(document, "updatedAt");
        result.syncState = SyncState.SYNCED.name();
        return result;
    }

    private ShoppingListItemEntity itemEntity(DocumentSnapshot document) {
        ShoppingListItemEntity result = new ShoppingListItemEntity();
        result.id = document.getId();
        result.shoppingListId = document.getString("shoppingListId");
        result.ingredientId = document.getString("ingredientId");
        Double quantity = document.getDouble("quantity");
        result.quantity = quantity == null ? 0 : quantity;
        result.unitId = document.getString("unitId");
        result.purchased = Boolean.TRUE.equals(document.getBoolean("purchased"));
        result.updatedAt = longValue(document, "updatedAt");
        result.syncState = SyncState.SYNCED.name();
        return result;
    }

    private long longValue(DocumentSnapshot document, String field) {
        Long value = document.getLong(field);
        return value == null ? 0L : value;
    }

    private boolean isOnline() {
        ConnectivityManager manager = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = manager == null ? null : manager.getActiveNetwork();
        NetworkCapabilities capabilities = network == null ? null : manager.getNetworkCapabilities(network);
        return capabilities != null && capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private Map<String, Object> profileMap(UserProfileEntity profile) {
        Map<String, Object> values = new HashMap<>();

        values.put("biography", profile.biography);
        values.put("country", profile.country);
        values.put("region", profile.region);
        values.put("city", profile.city);
        values.put("latitude", profile.latitude);
        values.put("longitude", profile.longitude);
        values.put("updatedAt", profile.updatedAt);

        return values;
    }

    private Map<String, Object> ingredientSnapshot(String ingredientId) {
        IngredientEntity ingredient = database.catalogDao()
                .findIngredient(ingredientId);

        if (ingredient == null) {
            throw new IllegalStateException(
                    "Referenced ingredient is missing: " + ingredientId);
        }

        Map<String, Object> values = new HashMap<>();
        values.put("id", ingredient.id);
        values.put("name", ingredient.name);
        values.put("categoryId", ingredient.categoryId);
        values.put("defaultUnitId", ingredient.defaultUnitId);
        values.put("kind", ingredient.kind);

        return values;
    }

    private Map<String, Object> productSnapshot(String productId) {
        if (productId == null) {
            return null;
        }

        ProductEntity product = database.catalogDao().findProduct(productId);

        if (product == null) {
            throw new IllegalStateException(
                    "Referenced product is missing: " + productId);
        }

        Map<String, Object> values = new HashMap<>();
        values.put("id", product.id);
        values.put("barcode", product.barcode);
        values.put("brandName", product.brandName);
        values.put("packageQuantity", product.packageQuantity);
        values.put("unitId", product.unitId);
        values.put("displayColor", product.displayColor);
        values.put("ingredientId", product.ingredientId);

        return values;
    }

    private void restoreReferences(
            DocumentSnapshot document,
            String ingredientId,
            String productId) {

        if (ingredientId == null || ingredientId.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Remote item is missing its ingredient reference.");
        }

        if (database.catalogDao().findIngredient(ingredientId) == null) {
            IngredientEntity ingredient = document.get(
                    "ingredientSnapshot", IngredientEntity.class);

            if (ingredient == null
                    || !ingredientId.equals(ingredient.id)
                    || ingredient.name == null
                    || ingredient.name.trim().isEmpty()) {
                throw new IllegalStateException(
                        "Ingredient data must be resent from the source device.");
            }

            // Proverava da zapis moze da se pretvori u postojeci model.
            EntityMapper.ingredient(ingredient);

            database.catalogDao().upsertIngredient(ingredient);
        }

        if (productId == null) {
            return;
        }

        if (database.catalogDao().findProduct(productId) == null) {
            ProductEntity product = document.get(
                    "productSnapshot", ProductEntity.class);

            if (product == null
                    || !productId.equals(product.id)
                    || !ingredientId.equals(product.ingredientId)) {
                throw new IllegalStateException(
                        "Product data must be resent from the source device.");
            }

            EntityMapper.product(product);

            database.catalogDao().upsertProduct(product);
        }
    }

    // ===== Sinhronizacija recepata =====

    // Recepti se sinhronizuju nakon ostalih lokalnih podataka.
    private void syncRecipes(String userId, Callback callback) {

        try {
            requireRecipeSession(userId);

            // Citamo lokalne promene i evidenciju brisanja koje server jos nije potvrdio.
            List<RecipeEntity> recipes = database.recipeDao().getPendingRecipes(userId);
            List<SyncTombstoneEntity> tombstones = database.syncDao().getTombstones(userId);

            // Zavrsen pocetni Task sluzi kao osnova lanca asinhronih operacija.
            // next pokrece naredni zahtev tek nakon uspeha prethodnog, bez blokiranja niti.
            Task<Void> task = Tasks.forResult(null);

            // Prvo saljemo brisanja; evidenciju fotografija obradjuje tek RecipePhotoCleanup.
            for (SyncTombstoneEntity tombstone : tombstones) {
                if (!"recipes".equals(tombstone.collection)) continue;

                task = next(task, () -> pushRecipeDeletion(userId, tombstone));

                // Brisemo samo tombstone cija je revizija upravo poslata.
                task = markAfter(task, () -> database.syncDao().deleteSyncedTombstone(
                        tombstone.key,
                        userId,
                        tombstone.localRevision
                ));
            }

            // Saljemo nove i izmenjene recepte redom.
            for (RecipeEntity recipe : recipes) {
                task = next(task, () -> pushRecipe(userId, recipe));

                // Ako korisnik u medjuvremenu izmeni recept, nova revizija ostaje PENDING.
                task = markAfter(task, () -> database.recipeDao().markSynced(
                        userId,
                        recipe.id,
                        recipe.localRevision
                ));
            }

            // Preuzimanje pocinje tek kada su svi prethodni zahtevi uspesni.
            // Pri gresci neposlate ili nepotvrdjene promene ostaju za sledecu sinhronizaciju.
            task.addOnSuccessListener(executor, ignored -> pullRecipes(userId, callback))
                    .addOnFailureListener(executor, error -> callback.onError(error));

        } catch (Exception error) {
            callback.onError(error);
        }
    }

    // Slanje novog ili izmenjenog recepta u javnu kolekciju recipes
    private Task<Void> pushRecipe(String userId, RecipeEntity recipe) {

        DocumentReference reference = firestore.collection("recipes").document(recipe.id);

        // Transakcija cita trenutno stanje dokumenta pre upisa; Firebase je moze ponoviti.
        return firestore.<RecipeEntity>runTransaction(transaction -> {
            requireRecipeSession(userId);
            DocumentSnapshot remote = transaction.get(reference);

            if (remote.exists()) {

                // Ne smemo prepisati tudji recept niti vratiti recept koji je vec obrisan.
                if (!userId.equals(remote.getString("authorId"))) {
                    throw new IllegalStateException("Cannot replace another user's recipe.");
                }

                if (Boolean.TRUE.equals(remote.getBoolean("deleted"))) return null;
            }

            // Room entitet se pretvara u mapu koju Firestore moze da sacuva kao dokument.
            transaction.set(reference, FirestoreRecipeMapper.toMap(recipe));

            // Vracamo staru verziju radi pronalazenja fotografija uklonjenih iz recepta.
            if (!remote.exists()) return null;
            return FirestoreRecipeMapper.fromDocument(remote, userId);

        }).onSuccessTask(executor, previous -> {

            // Evidencija se upisuje tek nakon uspesne transakcije, izvan njenog tela.
            RecipePhotoCleanup.enqueueRemoved(database, previous, recipe);
            return Tasks.forResult(null);
        });
    }

    // Evidentiranje udaljenog brisanja recepta
    private Task<Void> pushRecipeDeletion(String userId, SyncTombstoneEntity tombstone) {

        DocumentReference reference = firestore.collection("recipes").document(tombstone.documentId);

        return firestore.<RecipeEntity>runTransaction(transaction -> {
            requireRecipeSession(userId);
            DocumentSnapshot remote = transaction.get(reference);

            if (remote.exists()) {
                if (!userId.equals(remote.getString("authorId"))) {
                    throw new IllegalStateException("Cannot delete another user's recipe.");
                }

                // Ponovljeno slanje vec potvrdjenog brisanja ne menja dokument.
                if (Boolean.TRUE.equals(remote.getBoolean("deleted"))) return null;
            }

            // Dokument ostaje na serveru kao oznaka brisanja za ostale uredjaje.
            Map<String, Object> values = new HashMap<>();
            values.put("id", tombstone.documentId);
            values.put("authorId", userId);
            values.put("updatedAt", tombstone.updatedAt);
            values.put("deleted", true);

            transaction.set(reference, values);

            if (!remote.exists()) return null;
            return FirestoreRecipeMapper.fromDocument(remote, userId);

        }).onSuccessTask(executor, previous -> {

            // Posle brisanja nijedna fotografija iz prethodne verzije vise ne pripada receptu.
            RecipePhotoCleanup.enqueueRemoved(database, previous, null);
            return Tasks.forResult(null);
        });
    }

    // Preuzimanje sopstvenih recepata sa udaljene baze
    private void pullRecipes(String userId, Callback callback) {

        try {
            requireRecipeSession(userId);

            // Citanje direktno sa servera je neophodno i za proveru upotrebe fotografija.
            firestore.collection("recipes")
                    .whereEqualTo("authorId", userId)
                    .get(Source.SERVER)
                    .addOnSuccessListener(executor, snapshot -> applyRecipeSnapshot(userId, snapshot, callback))
                    .addOnFailureListener(executor, error -> callback.onError(error));

        } catch (Exception error) {
            callback.onError(error);
        }
    }

    // Obrada preuzetih dokumenata na radnoj niti
    private void applyRecipeSnapshot(String userId, QuerySnapshot snapshot, Callback callback) {

        try {
            // Lokalne promene i evidencija fotografija moraju se sacuvati zajedno.
            database.runInTransaction(() -> {
                requireRecipeSession(userId);
                mergeRecipes(userId, snapshot);
            });

            // Mrezno brisanje fotografija ne pripada Room transakciji.
            RecipePhotoCleanup.process(context, database, userId, snapshot);

        } catch (Exception error) {
            callback.onError(error);
            return;
        }

        callback.onComplete();
    }

    // Objedinjavanje lokalnih i udaljenih recepata
    private void mergeRecipes(String userId, QuerySnapshot snapshot) {

        for (DocumentSnapshot document : snapshot.getDocuments()) {
            RecipeEntity local = database.recipeDao().findRecipe(userId, document.getId());

            // Potvrdjeno udaljeno brisanje ima prednost i nad lokalnom izmenom.
            if (Boolean.TRUE.equals(document.getBoolean("deleted"))) {
                if (local != null) {
                    RecipePhotoCleanup.enqueueRemoved(database, local, null);
                    database.recipeDao().deleteLocalRecipe(userId, document.getId());
                }
                continue;
            }

            // Neposlate lokalne izmene ne prepisujemo starijim podacima sa servera.
            if (local != null && SyncState.PENDING.name().equals(local.syncState)) continue;

            // Dok brisanje ceka slanje, ne vracamo lokalno obrisan recept.
            if (hasPendingDeletion(userId, "recipes", document.getId())) continue;

            // Kreiranje ili osvezavanje lokalne kopije iz Firestore dokumenta.
            RecipeEntity remote = FirestoreRecipeMapper.fromDocument(document, userId);
            RecipePhotoCleanup.enqueueRemoved(database, local, remote);
            database.recipeDao().upsertRecipe(remote);
        }
    }

    // Proverava sesiju i unutar transakcija, jer se nalog moze promeniti dok zahtev traje.
    private void requireRecipeSession(String userId) {
        if (userId == null || !userId.equals(UserDataSession.currentOwnerId(context))) {
            throw new IllegalStateException("Account changed during recipe synchronization.");
        }
    }
}
