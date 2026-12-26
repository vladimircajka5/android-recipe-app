package com.siit.recipeapp.data.repository.supabase;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.UUID;

// Skladistenje fotografija recepata u Supabase Storage-u.
public final class SupabaseRecipePhotos {

    // Konstante
    private static final String BUCKET = "recipe-photos";
    private static final long MAX_BYTES = SupabaseStorage.MAX_BYTES;

    // Veze
    private final Context context;
    private final SupabaseStorage storage;


    // Constructor
    public SupabaseRecipePhotos(Context context) {
        this.context = context.getApplicationContext();
        storage = new SupabaseStorage(context);
    }


    // ===== Dodavanje =====

    public String upload(Uri source, String ownerId, String recipeId, boolean stepPhoto) throws Exception {

        // Provera konfiguracije i Firebase identiteta pre formiranja putanje.
        SupabaseStorage.checkConfiguration();
        String token = SupabaseStorage.requestToken(ownerId);
        // Jedinstven naziv sprecuje prepisivanje postojece fotografije.
        String path = photoFolder(ownerId, recipeId, stepPhoto) + UUID.randomUUID();
        return storage.upload(source, BUCKET, path, token);
    }


    // ===== Kopiranje =====

    // Prepoznaje samo URL-ove iz naseg skladista fotografija recepata.
    public static boolean isRecipePhoto(String url) {
        return url != null && url.startsWith(publicUrl(""));
    }

    // Preuzima javnu fotografiju i postavlja nezavisnu kopiju pod novim vlasnikom.
    public String copyPhoto(String source, String ownerId, String recipeId, boolean stepPhoto) throws Exception {
        SupabaseStorage.checkConfiguration();
        if (!isRecipePhoto(source)) {
            throw new IOException("Invalid source recipe photo.");
        }
        // Dozvoljen je samo poznati format putanje naseg bucket-a.
        String path = source.substring(publicUrl("").length());
        if (!path.matches("[A-Za-z0-9_-]+/[A-Za-z0-9_-]+/(gallery|steps)/"
                + "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw new IOException("Invalid source recipe photo path.");
        }

        // Kopija se prvo preuzima u privremeni fajl, bez ucitavanja cele slike u memoriju.
        File file = File.createTempFile("recipe-photo-copy-", ".img", context.getCacheDir());
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(source).openConnection();
            // Ne pratimo preusmerenja na drugu adresu.
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(30_000);
            connection.setRequestMethod("GET");
            SupabaseStorage.checkResponse(connection);
            // Prenos po blokovima uz ogranicenje ukupne velicine.
            try (InputStream input = connection.getInputStream();
                 OutputStream output = Files.newOutputStream(file.toPath())) {
                byte[] buffer = new byte[8192];
                long written = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    written += count;
                    if (written > MAX_BYTES) {
                        throw new IOException("Source photo exceeds its size limit.");
                    }
                    output.write(buffer, 0, count);
                }
            }
            // Isti upload postupak kreira novu fotografiju u folderu novog vlasnika.
            return upload(Uri.fromFile(file), ownerId, recipeId, stepPhoto);
        } finally {
            if (connection != null) connection.disconnect();
            file.delete();
        }
    }


    // ===== Brisanje =====

    // Brisemo iskljucivo fotografije iz odgovarajuceg recepta i foldera vlasnika.
    public void delete(String photoUrl, String ownerId, String recipeId) throws Exception {
        SupabaseStorage.checkConfiguration();
        String token = SupabaseStorage.requestToken(ownerId);
        String path = ownedPhotoPath(photoUrl, ownerId, recipeId);
        storage.delete(BUCKET, path, token);
    }


    // ===== Pomocne metode =====

    public static boolean isConfigured() {
        return SupabaseStorage.isConfigured();
    }

    private static String photoFolder(String ownerId, String recipeId, boolean stepPhoto) {
        if (ownerId == null || !ownerId.matches("[A-Za-z0-9_-]+")
                || recipeId == null || !recipeId.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Invalid photo path.");
        }
        // Galerija recepta i fotografije koraka imaju odvojene foldere.
        return ownerId + "/" + recipeId + "/" + (stepPhoto ? "steps/" : "gallery/");
    }

    private static String publicUrl(String path) {
        return SupabaseStorage.publicUrl(BUCKET, path);
    }

    public static boolean isOwnedPhoto(String url, String ownerId, String recipeId) {
        try {
            ownedPhotoPath(url, ownerId, recipeId);
            return true;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private static String ownedPhotoPath(String url, String ownerId, String recipeId) {
        // Provera celog prefiksa i UUID naziva pre bilo kakvog brisanja.
        if (url != null) {
            for (boolean stepPhoto : new boolean[]{false, true}) {
                String folder = photoFolder(ownerId, recipeId, stepPhoto);
                String prefix = publicUrl(folder);
                if (url.startsWith(prefix)) {
                    String id = url.substring(prefix.length());
                    if (id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                        return folder + id;
                    }
                }
            }
        }
        throw new IllegalArgumentException("Photo does not belong to this recipe.");
    }
}
