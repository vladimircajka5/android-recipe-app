package com.siit.recipeapp.data.local;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;
import android.util.Log;

import com.siit.recipeapp.data.local.entity.CommentPhotoEntity;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

public final class LocalCommentPhotos {
    public static final int MAX_PHOTOS = 5;
    private static final long MAX_PHOTO_BYTES = 15L * 1024 * 1024;
    private static final String TAG = "LocalCommentPhotos";
    private static final Pattern PHOTO_FILE = Pattern.compile("[a-f0-9-]{36}\\.img");
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private final String ownerId;
    private final String recipeId;
    private final File recipeDirectory;
    private final RecipeDatabase database;
    private final LocalMediaStore media;

    public LocalCommentPhotos(Context context, String ownerId, String recipeId) {
        this.ownerId = ownerId;
        this.recipeId = recipeId;
        recipeDirectory = new File(new File(photoRoot(context), encode(ownerId)), encode(recipeId));
        database = RecipeDatabase.getInstance(context);
        media = new LocalMediaStore(context);
    }

    private static File photoRoot(Context context) {
        return new File(context.getNoBackupFilesDir(), "comment-photos");
    }

    private static boolean isPhotoFile(String name) {
        return PHOTO_FILE.matcher(name).matches();
    }

    private static String encode(String id) {
        return Base64.encodeToString(id.getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    public static void runOnIo(Runnable task) {
        IO.execute(task);
    }

    public ArrayList<Uri> loadPhotos(String commentId) {
        File directory = directory(commentId);
        ArrayList<Uri> result = new ArrayList<>();
        for (CommentPhotoEntity photo : database.commentPhotoDao().getPhotosForComment(ownerId, recipeId, commentId)) {
            if (isPhotoFile(photo.fileName)) {
                File file = new File(directory, photo.fileName);
                if (file.isFile()) {
                    result.add(Uri.fromFile(file));
                }
            }
        }
        return result;
    }

    public PhotoUpdate prepareUpdate(String commentId, List<Uri> selected) throws IOException {
        if (selected.size() > MAX_PHOTOS) {
            throw new IOException("Too many comment photos");
        }

        ArrayList<Uri> original = loadPhotos(commentId);
        PhotoUpdate update = new PhotoUpdate(commentId, original, !selected.equals(original));
        if (!update.changed) {
            return update;
        }

        File directory = directory(commentId);
        if (!directory.isDirectory()) {
            directory.mkdirs();
            if (!directory.isDirectory()) {
                throw new IOException("Could not create comment photo directory");
            }
        }

        try {
            for (Uri source : selected) {
                Uri local = source;
                if (!original.contains(source)) {
                    File destination = new File(directory, UUID.randomUUID() + ".img");
                    local = Uri.fromFile(destination);
                    update.copies.add(local);
                    media.copyToFile(source, destination, MAX_PHOTO_BYTES);
                }
                update.selected.add(local);
            }
            return update;
        } catch (IOException | RuntimeException error) {
            update.discardNewFiles();
            throw error;
        }
    }

    public void remove(String commentId) {
        try {
            database.commentPhotoDao().deleteForComment(ownerId, recipeId, commentId);
        } catch (RuntimeException error) {
            Log.w(TAG, "Could not remove comment photo records", error);
            return;
        }
        File directory = directory(commentId);
        File[] files = directory.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            delete(file);
        }
        delete(directory);
    }

    private File directory(String commentId) {
        return new File(recipeDirectory, encode(commentId));
    }

    private static void delete(File file) {
        if (file.exists() && !file.delete()) {
            Log.w(TAG, "Could not delete a local comment photo file");
        }
    }

    public final class PhotoUpdate {
        private final String commentId;
        private final List<Uri> original;
        private final List<Uri> selected = new ArrayList<>();
        private final List<Uri> copies = new ArrayList<>();
        private final boolean changed;

        private PhotoUpdate(String commentId, List<Uri> original, boolean changed) {
            this.commentId = commentId;
            this.original = original;
            this.changed = changed;
        }

        public void publish() throws IOException {
            if (!changed) {
                return;
            }
            List<CommentPhotoEntity> rows = new ArrayList<>();
            for (int position = 0; position < selected.size(); position++) {
                File file = new File(selected.get(position).getPath());
                if (!file.isFile()) {
                    throw new IOException("A prepared comment photo was removed");
                }
                rows.add(new CommentPhotoEntity(ownerId, recipeId, commentId, file.getName(), position));
            }

            try {
                database.runInTransaction(() -> {
                    database.commentPhotoDao().deleteForComment(ownerId, recipeId, commentId);
                    database.commentPhotoDao().insertAll(rows);
                });
            } catch (RuntimeException error) {
                throw new IOException("Could not save comment photo records", error);
            }
            for (Uri uri : original) {
                if (!selected.contains(uri)) {
                    delete(new File(uri.getPath()));
                }
            }
        }

        public void discardNewFiles() {
            for (Uri uri : copies) {
                delete(new File(uri.getPath()));
            }
        }
    }
}
