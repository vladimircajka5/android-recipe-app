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
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

// S1 Izvrsava zajednicke HTTP operacije nad Supabase fotografijama.
final class SupabaseStorage {

    // Konstante

    private static final String OBJECTS = "/storage/v1/object/";
    static final long MAX_BYTES = 15_000_000L;

    // Veze

    private final Context context;


    // Constructor

    SupabaseStorage(Context context) {
        this.context = context.getApplicationContext();
    }


    // ===== Dodavanje =====

    String upload(Uri source, String bucket, String path, String token) throws Exception {

        File file = File.createTempFile("storage-photo-", ".img", context.getCacheDir());

        try {
            new UploadFileStager(context).copyToFile(source, file, MAX_BYTES);

            BitmapFactory.Options image = new BitmapFactory.Options();
            image.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), image);
            if (image.outMimeType == null || !image.outMimeType.startsWith("image/")
                    || image.outWidth <= 0 || image.outHeight <= 0) {
                throw new IOException("The selected file is not a supported image.");
            }

            HttpURLConnection connection = connect(objectUrl(bucket, path), "POST", token);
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
            return publicUrl(bucket, path);
        } finally {
            file.delete();
        }
    }


    // ===== Brisanje =====

    void delete(String bucket, String path, String token) throws Exception {

        byte[] body = new JSONObject()
                .put("prefixes", new JSONArray().put(path))
                .toString()
                .getBytes(StandardCharsets.UTF_8);

        HttpURLConnection connection = connect(BuildConfig.SUPABASE_URL + OBJECTS + bucket, "DELETE", token);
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


    // ===== Zajednicke pomocne metode =====

    static boolean isConfigured() {
        return BuildConfig.SUPABASE_URL.matches("https://[a-z0-9-]+\\.supabase\\.co")
                && BuildConfig.SUPABASE_PUBLISHABLE_KEY.startsWith("sb_publishable_");
    }

    static void checkConfiguration() throws IOException {
        if (!isConfigured()) {
            throw new IOException("Supabase Storage is not configured.");
        }
    }

    static String requestToken(String ownerId) throws Exception {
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

    private static String objectUrl(String bucket, String path) {
        return BuildConfig.SUPABASE_URL + OBJECTS + bucket + "/" + Uri.encode(path, "/");
    }

    static String publicUrl(String bucket, String path) {
        return BuildConfig.SUPABASE_URL + OBJECTS + "public/" + bucket + "/"
                + Uri.encode(path, "/");
    }

    private static HttpURLConnection connect(String url, String method, String token) throws IOException {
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

    static void checkResponse(HttpURLConnection connection) throws IOException {
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IOException("Supabase Storage returned HTTP " + status);
        }
    }
}
