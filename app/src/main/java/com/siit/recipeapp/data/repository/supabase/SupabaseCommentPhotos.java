package com.siit.recipeapp.data.repository.supabase;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.siit.recipeapp.BuildConfig;
import com.siit.recipeapp.data.local.UploadFileStager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class SupabaseCommentPhotos {
    public static final int MAX_PHOTOS = 5;

    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static final String BUCKET = "comment-photos";
    private static final String OBJECTS = "/storage/v1/object";
    private static final long MAX_BYTES = 15_000_000L;

    private SupabaseCommentPhotos() {}

    public static void runOnIo(Runnable action) {
        IO.execute(action);
    }

    public static boolean isConfigured() {
        return BuildConfig.SUPABASE_URL.matches("https://[a-z0-9-]+\\.supabase\\.co")
                && BuildConfig.SUPABASE_PUBLISHABLE_KEY.startsWith("sb_publishable_");
    }

    public static boolean isPhotoId(String id) {
        return id != null && id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    public static List<Uri> downloadUris(String ownerId, String recipeId, String commentId, List<String> ids) {
        List<Uri> uris = new ArrayList<>();
        if (!isConfigured()) {
            return uris;
        }
        for (String id : ids) {
            if (isPhotoId(id)) {
                uris.add(downloadUri(ownerId, recipeId, commentId, id));
            }
        }
        return uris;
    }

    public static boolean isDownload(Uri uri) {
        return isConfigured() && uri.toString().startsWith(BuildConfig.SUPABASE_URL + OBJECTS
                + "/authenticated/" + BUCKET + "/");
    }

    @Nullable
    public static Uri reportPhotoUri(String imageKey) {
        if (!isConfigured() || imageKey == null) {
            return null;
        }
        String[] parts = imageKey.split("/", -1);
        if (parts.length != 4 || parts[0].isEmpty() || parts[1].isEmpty()
                || parts[2].isEmpty() || !isPhotoId(parts[3])) {
            return null;
        }
        return downloadUri(parts[0], parts[1], parts[2], parts[3]);
    }

    @Nullable
    public static FirebaseUser verifiedUser() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && user.isEmailVerified() ? user : null;
    }

    public static String requestToken(String ownerId) throws Exception {
        FirebaseUser user = verifiedUser();
        if (user == null || !ownerId.equals(user.getUid())) {
            throw new IOException("The Firebase session changed");
        }
        String token = Tasks.await(user.getIdToken(false), 15, TimeUnit.SECONDS).getToken();
        if (token == null) {
            throw new IOException("Missing Firebase ID token");
        }
        return token;
    }

    @Nullable
    public static String existingPhotoId(Uri uri, String ownerId, String recipeId, String commentId) {
        String id = uri.getLastPathSegment();
        return isPhotoId(id) && uri.equals(downloadUri(ownerId, recipeId, commentId, id)) ? id : null;
    }

    public static void upload(Context context, Uri source, String token, String ownerId,
                              String recipeId, String commentId, String photoId) throws IOException {
        File file = File.createTempFile("comment-photo-", ".img", context.getCacheDir());
        try {
            new UploadFileStager(context).copyToFile(source, file, MAX_BYTES);
            BitmapFactory.Options image = new BitmapFactory.Options();
            image.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), image);
            if (image.outMimeType == null || !image.outMimeType.startsWith("image/")) {
                throw new IOException("The selected file is not a supported image");
            }
            HttpURLConnection connection = connect(BuildConfig.SUPABASE_URL + OBJECTS + "/" + BUCKET
                    + "/" + Uri.encode(path(ownerId, recipeId, commentId, photoId), "/"), "POST", token);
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
        } finally {
            file.delete();
        }
    }

    public static void remove(String token, String ownerId, String recipeId, String commentId, List<String> ids) {
        if (ids.isEmpty()) {
            return;
        }
        JSONArray paths = new JSONArray();
        for (String id : ids) {
            paths.put(path(ownerId, recipeId, commentId, id));
        }
        try {
            byte[] body = new JSONObject().put("prefixes", paths).toString().getBytes(StandardCharsets.UTF_8);
            HttpURLConnection connection = connect(BuildConfig.SUPABASE_URL + OBJECTS + "/" + BUCKET, "DELETE", token);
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
        } catch (IOException | JSONException | RuntimeException error) {
            Log.w("CommentPhotos", "Could not clean up stored photos", error);
        }
    }

    private static Uri downloadUri(String ownerId, String recipeId, String commentId, String photoId) {
        return Uri.parse(BuildConfig.SUPABASE_URL + OBJECTS + "/authenticated/" + BUCKET
                + "/" + Uri.encode(path(ownerId, recipeId, commentId, photoId), "/"));
    }

    private static String path(String ownerId, String recipeId, String commentId, String photoId) {
        return String.join("/", ownerId, recipeId, commentId, photoId);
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

    private static void checkResponse(HttpURLConnection connection) throws IOException {
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IOException("Supabase Storage returned HTTP " + status);
        }
    }
}
