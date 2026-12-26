package com.siit.recipeapp.data.repository.supabase;

import android.content.Context;
import android.util.Log;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.siit.recipeapp.data.local.mapper.EntityMapper;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.entity.RecipeEntity;
import com.siit.recipeapp.data.local.entity.SyncTombstoneEntity;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.remote.FirestoreRecipeMapper;
import com.siit.recipeapp.data.remote.UserDataSession;

import java.util.HashSet;
import java.util.Set;

// Evidentira i naknadno brise fotografije koje vise ne pripadaju sacuvanim receptima.
public final class RecipePhotoCleanup {

    // Konstante

    public static final String COLLECTION = "recipePhotos";


    // Constructor

    private RecipePhotoCleanup() {
    }


    // ===== Evidentiranje =====

    // Evidenciju cuvamo zajedno sa promenama recepta u lokalnoj bazi.
    public static void enqueueRemoved(RecipeDatabase database, RecipeEntity previous, RecipeEntity current) {

        // Evidentiramo samo fotografije sopstvenih recepata.
        if (previous == null || !previous.ownerId.equals(previous.authorId)) return;

        // Razlika skupova daje URL-ove prisutne u staroj, ali ne i u novoj verziji.
        Set<String> removed = photoUrls(previous);
        removed.removeAll(photoUrls(current));

        for (String url : removed) {
            if (!SupabaseRecipePhotos.isOwnedPhoto(url, previous.ownerId, previous.id)) continue;

            // Tombstone je lokalni zahtev za kasnije brisanje, a ne Firestore dokument recepta.
            SyncTombstoneEntity entry = new SyncTombstoneEntity(
                    previous.ownerId, COLLECTION, previous.id + "/" + url, System.currentTimeMillis());
            database.syncDao().upsertTombstone(entry);
        }
    }


    // ===== Brisanje =====

    // Poziva se nakon uspesne sinhronizacije i citanja recepata sa servera.
    public static void process(Context context, RecipeDatabase database, String ownerId, QuerySnapshot snapshot) {

        // Poziva se na radnoj niti, jer Supabase brisanje ceka HTTP odgovor.
        SupabaseRecipePhotos storage = new SupabaseRecipePhotos(context);

        // Ostale tombstone zapise obradjuje FirestoreSyncManager.
        for (SyncTombstoneEntity entry : database.syncDao().getTombstones(ownerId)) {
            if (!COLLECTION.equals(entry.collection)) continue;
            if (!ownerId.equals(UserDataSession.currentOwnerId(context))) return;

            try {
                // Kljuc dokumenta je recipeId/URL; URL moze sadrzati dodatne kose crte.
                int separator = entry.documentId.indexOf('/');
                if (separator <= 0) continue;

                String recipeId = entry.documentId.substring(0, separator);
                String url = entry.documentId.substring(separator + 1);

                // Brisanje je dozvoljeno samo za odgovarajuci folder vlasnika i recepta.
                if (!SupabaseRecipePhotos.isOwnedPhoto(url, ownerId, recipeId)) continue;

                // Proveravamo i preuzete udaljene i trenutne lokalne kopije (ukljucujuci PENDING).
                if (usedRemotely(snapshot, ownerId, url) || usedLocally(database, ownerId, url)) {
                    continue;
                }

                // Tek nakon uspesnog HTTP brisanja uklanjamo odgovarajucu reviziju evidencije.
                storage.delete(url, ownerId, recipeId);
                database.syncDao().deleteSyncedTombstone(entry.key, ownerId, entry.localRevision);
            } catch (Exception error) {
                // Evidencija ostaje za sledecu sinhronizaciju.
                Log.w("RecipePhotos", "Could not remove unused recipe photo", error);
            }
        }
    }

    // Provera trenutnog stanja Room baze, ukljucujuci izmene koje jos nisu poslate.
    private static boolean usedLocally(RecipeDatabase database, String ownerId, String url) {
        for (RecipeEntity recipe : database.recipeDao().getOwnRecipes(ownerId)) {
            if (photoUrls(recipe).contains(url)) return true;
        }
        return false;
    }

    // Obrisani Firestore dokumenti ne predstavljaju aktivne recepte.
    private static boolean usedRemotely(QuerySnapshot snapshot, String ownerId, String url) {
        for (DocumentSnapshot document : snapshot.getDocuments()) {
            if (Boolean.TRUE.equals(document.getBoolean("deleted"))) continue;
            RecipeEntity recipe = FirestoreRecipeMapper.fromDocument(document, ownerId);
            if (photoUrls(recipe).contains(url)) return true;
        }
        return false;
    }


    // ===== Pomocne metode =====

    // Prikuplja jedinstvene URL-ove glavne, dodatnih i fotografija koraka.
    private static Set<String> photoUrls(RecipeEntity entity) {

        Set<String> urls = new HashSet<>();
        if (entity == null) return urls;

        // Detalji i mediji recepta u Room entitetu nalaze se u detailsJson.
        Recipe recipe = EntityMapper.recipe(entity);
        addPhoto(urls, recipe.getMainPhoto());

        for (MediaAsset photo : recipe.getAdditionalPhotos()) {
            addPhoto(urls, photo);
        }

        for (RecipeStep step : recipe.getSteps()) {
            for (MediaAsset photo : step.getPhotos()) {
                addPhoto(urls, photo);
            }
        }

        return urls;
    }

    private static void addPhoto(Set<String> urls, MediaAsset photo) {
        if (photo != null && photo.getUri() != null) {
            urls.add(photo.getUri());
        }
    }
}
