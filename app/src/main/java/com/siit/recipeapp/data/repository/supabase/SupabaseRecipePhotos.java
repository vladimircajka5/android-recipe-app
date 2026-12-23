package com.siit.recipeapp.data.repository.supabase;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.Uri;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.siit.recipeapp.BuildConfig;
import com.siit.recipeapp.data.local.UploadFileStager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

// Skladistenje fotografija recepata u Supabase Storage-u.
public final class SupabaseRecipePhotos {

    // Svojstva

    private static final String BUCKET = "recipe-photos";
    private static final String OBJECTS = "/storage/v1/object/";
    private static final long MAX_BYTES = 15_000_000L;

    // Veze

    private final Context context;


    // Constructor

    public SupabaseRecipePhotos(Context context) {
        this.context = context.getApplicationContext();
    }


    // ===== Dodavanje =====

    public String upload(Uri source, String ownerId, String recipeId,
                         boolean stepPhoto) throws Exception {

        checkConfiguration();
        String token = requestToken(ownerId);
        String path = photoFolder(ownerId, recipeId, stepPhoto) + UUID.randomUUID();
        File file = File.createTempFile("recipe-photo-", ".img", context.getCacheDir());

        try {
            new UploadFileStager(context).copyToFile(source, file, MAX_BYTES);

            BitmapFactory.Options image = new BitmapFactory.Options();
            image.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), image);
            if (image.outMimeType == null || !image.outMimeType.startsWith("image/")
                    || image.outWidth <= 0 || image.outHeight <= 0) {
                throw new IOException("The selected file is not a supported image.");
            }

            HttpURLConnection connection = connect(objectUrl(path), "POST", token);
            try {
                connection.setRequestProperty("Content-Type", image.outMimeType);
                connection.setFixedLengthStreamingMode(file.length());
                try (OutputStream output = connection.getOutputStream()) {
                    Files.copy(file.toPath(), output);
                }
                checkResponse(connection);
            } finally {
                connection.disconnect();
            }
            return publicUrl(path);
        } finally {
            file.delete();
        }
    }


    // ===== Kopiranje =====

    // Prepoznaje samo URL-ove iz naseg skladista fotografija recepata.
    public static boolean isRecipePhoto(String url) {
        return url != null && url.startsWith(publicUrl(""));
    }

    // Preuzima javnu fotografiju i postavlja nezavisnu kopiju pod novim vlasnikom.
    public String copyPhoto(String source, String ownerId, String recipeId,
                            boolean stepPhoto) throws Exception {
        checkConfiguration();
        if (!isRecipePhoto(source)) {
            throw new IOException("Invalid source recipe photo.");
        }
        String path = source.substring(publicUrl("").length());
        if (!path.matches("[A-Za-z0-9_-]+/[A-Za-z0-9_-]+/(gallery|steps)/"
                + "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw new IOException("Invalid source recipe photo path.");
        }

        File file = File.createTempFile("recipe-photo-copy-", ".img", context.getCacheDir());
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(source).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(30_000);
            connection.setRequestMethod("GET");
            checkResponse(connection);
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
            return upload(Uri.fromFile(file), ownerId, recipeId, stepPhoto);
        } finally {
            if (connection != null) connection.disconnect();
            file.delete();
        }
    }


    // ===== Brisanje =====

    // Brisemo iskljucivo fotografije iz odgovarajuceg recepta i foldera vlasnika.
    public void delete(String photoUrl, String ownerId, String recipeId) throws Exception {
        checkConfiguration();
        String token = requestToken(ownerId);
        String path = ownedPhotoPath(photoUrl, ownerId, recipeId);
        byte[] body = new JSONObject().put("prefixes", new JSONArray().put(path))
                .toString().getBytes(StandardCharsets.UTF_8);

        HttpURLConnection connection = connect(BuildConfig.SUPABASE_URL + OBJECTS + BUCKET,
                "DELETE", token);
        try {
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            checkResponse(connection);
        } finally {
            connection.disconnect();
        }
    }


    // ===== Pomocne metode =====

    public static boolean isConfigured() {
        return BuildConfig.SUPABASE_URL.matches("https://[a-z0-9-]+\\.supabase\\.co")
                && BuildConfig.SUPABASE_PUBLISHABLE_KEY.startsWith("sb_publishable_");
    }

    private void checkConfiguration() throws IOException {
        if (!isConfigured()) {
            throw new IOException("Supabase Storage is not configured.");
        }
    }

    private String requestToken(String ownerId) throws Exception {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || !user.isEmailVerified() || !user.getUid().equals(ownerId)) {
            throw new IOException("A verified Firebase session is required.");
        }
        String token = Tasks.await(user.getIdToken(false), 15, TimeUnit.SECONDS).getToken();
        if (token == null || token.isEmpty()) {
            throw new IOException("Missing Firebase ID token.");
        }
        return token;
    }

    private static String photoFolder(String ownerId, String recipeId, boolean stepPhoto) {
        if (ownerId == null || !ownerId.matches("[A-Za-z0-9_-]+")
                || recipeId == null || !recipeId.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Invalid photo path.");
        }
        return ownerId + "/" + recipeId + "/" + (stepPhoto ? "steps/" : "gallery/");
    }

    private String objectUrl(String path) {
        return BuildConfig.SUPABASE_URL + OBJECTS + BUCKET + "/" + Uri.encode(path, "/");
    }

    private static String publicUrl(String path) {
        return BuildConfig.SUPABASE_URL + OBJECTS + "public/" + BUCKET + "/"
                + Uri.encode(path, "/");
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

    private HttpURLConnection connect(String url, String method, String token) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        connection.setRequestMethod(method);
        connection.setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setDoOutput(true);
        return connection;
    }

    private void checkResponse(HttpURLConnection connection) throws IOException {
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IOException("Supabase Storage returned HTTP " + status);
        }
    }
}
