package com.siit.recipeapp.data.remote;

import android.net.Uri;

import com.google.firebase.firestore.DocumentSnapshot;
import com.siit.recipeapp.data.local.SyncState;
import com.siit.recipeapp.data.local.entity.RecipeEntity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// Pretvara lokalni entitet recepta u Firestore dokument i obrnuto.
public final class FirestoreRecipeMapper {

    // Constructor

    private FirestoreRecipeMapper() {
    }


    // ===== Mapiranje =====

    // Pretvaranje lokalnog entiteta u Firestore dokument
    public static Map<String, Object> toMap(RecipeEntity entity) {

        try {
            // Slozeni podaci su u Room-u JSON tekst; Firestore ocekuje ugnjezdene mape i liste.
            JSONObject details = new JSONObject(entity.detailsJson);

            // Lokalne putanje fotografija ne smeju napustiti uredjaj.
            validateSharedMedia(details);

            Map<String, Object> values = new HashMap<>();

            // Osnovni podaci, autor i veza sa originalnim receptom
            values.put("id", entity.id);
            values.put("title", entity.title);
            values.put("description", entity.description);
            values.put("story", entity.story);
            values.put("servings", entity.servings);
            values.put("preparationMinutes", entity.preparationMinutes);
            values.put("createdAt", entity.createdAt.toString());

            values.put("authorId", entity.authorId);
            values.put("authorUsername", entity.authorUsername);
            values.put("originalRecipeId", entity.originalRecipeId);
            values.put("modificationDescription", entity.modificationDescription);

            // Rekurzivna konverzija JSON objekata i nizova u Firestore tipove
            values.put("details", jsonToMap(details));

            // Sinhronizacija koristi vreme izmene i oznaku brisanja.
            // Lokalne oznake syncState i localRevision ne salju se na Firestore.
            values.put("updatedAt", entity.updatedAt);
            values.put("deleted", false);

            return values;

        } catch (JSONException e) {
            throw new IllegalStateException("Cannot serialize Firestore recipe.", e);
        }
    }

    // Pretvaranje Firestore dokumenta u lokalni entitet
    public static RecipeEntity fromDocument(DocumentSnapshot document, String ownerId) {

        // Samo postojeci dokument sa eksplicitnim deleted=false moze postati lokalna kopija.
        if (!document.exists() || !Boolean.FALSE.equals(document.getBoolean("deleted"))) {
            throw new IllegalArgumentException("Recipe does not exist or has been deleted.");
        }

        // Firestore detalji moraju biti mapa, a ne proizvoljan tekst.
        Object details = document.get("details");

        if (!(details instanceof Map)) {
            throw new IllegalStateException("Invalid recipe details.");
        }

        RecipeEntity entity = new RecipeEntity();

        // Identitet se uzima iz ID-ja dokumenta, a ostala polja iz njegovih podataka.
        entity.id = document.getId();
        entity.title = document.getString("title");
        entity.description = document.getString("description");
        entity.story = document.getString("story");

        // Firestore celobrojne vrednosti cita kao Long, a Room ih cuva kao int.
        entity.servings = document.getLong("servings").intValue();
        entity.preparationMinutes = document.getLong("preparationMinutes").intValue();
        entity.createdAt = LocalDateTime.parse(document.getString("createdAt"));

        // Vlasnik lokalne kopije nije nuzno autor javnog recepta.
        entity.ownerId = ownerId;
        entity.authorId = document.getString("authorId");
        entity.authorUsername = document.getString("authorUsername");

        entity.originalRecipeId = document.getString("originalRecipeId");
        entity.modificationDescription = document.getString("modificationDescription");

        // Ugnjezdena Firestore mapa ponovo postaje JSON tekst za Room.
        entity.detailsJson = new JSONObject((Map<?, ?>) details).toString();

        // Kopija je preuzeta sa servera i sama po sebi ne ceka slanje.
        entity.updatedAt = document.getLong("updatedAt");
        entity.syncState = SyncState.SYNCED.name();

        return entity;
    }


    // ===== Konverzija JSON podataka =====

    // Pretvaranje JSON objekta u mapu
    private static Map<String, Object> jsonToMap(JSONObject json) throws JSONException {

        Map<String, Object> values = new HashMap<>();

        // Iteriramo kroz kljuceve jer JSON objekat nije obicna Java mapa.
        Iterator<String> keys = json.keys();

        while (keys.hasNext()) {
            String key = keys.next();

            values.put(key, convertValue(json.get(key)));
        }

        return values;
    }

    // Pretvaranje JSON niza u listu
    private static List<Object> jsonToList(JSONArray json) throws JSONException {

        List<Object> values = new ArrayList<>();

        for (int i = 0; i < json.length(); i++) {
            values.add(convertValue(json.get(i)));
        }

        return values;
    }

    // Pretvaranje pojedinacne JSON vrednosti
    private static Object convertValue(Object value) throws JSONException {

        // JSON null nije Java null; Firestore dobija obicnu null vrednost.
        if (value == null || value == JSONObject.NULL) return null;

        // Ugnjezdene objekte i nizove pretvaramo istim postupkom.
        if (value instanceof JSONObject) {
            return jsonToMap((JSONObject) value);
        }

        if (value instanceof JSONArray) {
            return jsonToList((JSONArray) value);
        }

        // String, broj i boolean vec su odgovarajuci tipovi vrednosti.
        return value;
    }


    // ===== Provera medija =====

    // Provera svih medija pre slanja na Firestore
    private static void validateSharedMedia(JSONObject details) throws JSONException {

        // Provera glavne fotografije, videa i svih dodatnih fotografija
        validateMedia(details.optJSONObject("mainPhoto"));
        validateMedia(details.optJSONObject("video"));

        validatePhotos(details.getJSONArray("additionalPhotos"));

        // Svaki korak moze imati sopstvenu galeriju fotografija.
        JSONArray steps = details.getJSONArray("steps");

        for (int i = 0; i < steps.length(); i++) {

            JSONObject step = steps.getJSONObject(i);

            validatePhotos(step.getJSONArray("photos"));
        }
    }

    // Provera liste fotografija
    private static void validatePhotos(JSONArray photos) throws JSONException {

        for (int i = 0; i < photos.length(); i++) {
            validateMedia(photos.getJSONObject(i));
        }
    }

    // Lokalna putanja ne sme biti poslata na udaljenu bazu
    private static void validateMedia(JSONObject media) throws JSONException {

        if (media == null) return;

        Uri uri = Uri.parse(media.getString("uri"));

        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
            throw new IllegalArgumentException("Recipe media must have a shared HTTPS URL.");
        }
    }

}
