package com.siit.recipeapp.ui.comments;

import android.app.Application;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.android.gms.tasks.Task;
import com.siit.recipeapp.data.repository.firebase.FirebaseCommentRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// S2 Cuva komentar i uskladjuje njegove fotografije sa Supabase-om
public final class CommentViewModel extends AndroidViewModel {
    private static final String TAG = "RecipeDiscussion";
    enum Status { SAVING, SAVED, COMMENT_FAILED, PHOTO_UPLOAD_FAILED, PHOTO_STORAGE_UNAVAILABLE }

    private final MutableLiveData<Status> status = new MutableLiveData<>();

    public CommentViewModel(@NonNull Application application) {
        super(application);
    }

    LiveData<Status> status() {
        return status;
    }

    // ===== Izbor nacina cuvanja =====

    void saveComment(String recipeId, String ownerId, String commentId, String parentId,
                     String body, boolean editing, List<Uri> selectedPhotos, List<String> existingPhotoIds) {
        if (status.getValue() == Status.SAVING) {
            return;
        }
        if (!selectedPhotos.isEmpty() && !SupabaseCommentPhotos.isConfigured()) {
            status.setValue(Status.PHOTO_STORAGE_UNAVAILABLE);
            return;
        }

        List<Uri> photos = List.copyOf(selectedPhotos);
        List<String> previousIds = List.copyOf(existingPhotoIds);
        status.setValue(Status.SAVING);
        if (photos.equals(SupabaseCommentPhotos.downloadUris(ownerId, recipeId, commentId, previousIds))) {
            saveText(recipeId, ownerId, commentId, parentId, body, editing);
            return;
        }
        SupabaseCommentPhotos.runOnIo(() ->
                saveWithPhotos(recipeId, ownerId, commentId, parentId, body, editing, photos, previousIds));
    }

    // ===== Upis teksta =====

    private void saveText(String recipeId, String ownerId, String commentId, String parentId,
                          String body, boolean editing) {
        try {
            writeComment(recipeId, ownerId, commentId, parentId, body, editing, null)
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful()) {
                            status.postValue(Status.SAVED);
                        } else {
                            commentFailed(task.getException());
                        }
                    });
        } catch (RuntimeException error) {
            commentFailed(error);
        }
    }

    // ===== Otpremanje i ciscenje fotografija =====

    private void saveWithPhotos(String recipeId, String ownerId, String commentId, String parentId,
                                String body, boolean editing, List<Uri> photos, List<String> previousIds) {
        List<String> uploaded = new ArrayList<>();
        List<String> selectedIds = new ArrayList<>();
        String token = null;
        try {
            token = SupabaseCommentPhotos.requestToken(ownerId);
            for (Uri photo : photos) {
                String id = SupabaseCommentPhotos.existingPhotoId(photo, ownerId, recipeId, commentId);
                if (id == null) {
                    id = UUID.randomUUID().toString();
                    uploaded.add(id);
                    SupabaseCommentPhotos.upload(getApplication(), photo, token, ownerId, recipeId, commentId, id);
                }
                selectedIds.add(id);
            }
        } catch (Exception error) {
            if (token != null) {
                SupabaseCommentPhotos.remove(token, ownerId, recipeId, commentId, uploaded);
            }
            Log.w(TAG, "Could not upload comment photos", error);
            status.postValue(Status.PHOTO_UPLOAD_FAILED);
            return;
        }

        String accessToken = token;
        try {
            writeComment(recipeId, ownerId, commentId, parentId, body, editing, selectedIds)
                    .addOnCompleteListener(task -> SupabaseCommentPhotos.runOnIo(() -> {
                        if (!task.isSuccessful()) {
                            SupabaseCommentPhotos.remove(accessToken, ownerId, recipeId, commentId, uploaded);
                            commentFailed(task.getException());
                            return;
                        }

                        List<String> removed = new ArrayList<>(previousIds);
                        removed.removeAll(selectedIds);
                        SupabaseCommentPhotos.remove(accessToken, ownerId, recipeId, commentId, removed);
                        status.postValue(Status.SAVED);
                    }));
        } catch (RuntimeException error) {
            SupabaseCommentPhotos.remove(accessToken, ownerId, recipeId, commentId, uploaded);
            commentFailed(error);
        }
    }

    // ===== Upis u Firestore =====

    private Task<Void> writeComment(String recipeId, String ownerId, String commentId, String parentId,
                                    String body, boolean editing, @Nullable List<String> photoIds) {
        FirebaseCommentRepository repository = new FirebaseCommentRepository(recipeId, ownerId);
        if (editing) {
            return repository.edit(commentId, body, photoIds);
        }
        return repository.post(commentId, parentId, body, photoIds == null ? List.of() : photoIds);
    }

    private void commentFailed(Exception error) {
        Log.w(TAG, "Could not save the comment", error);
        status.postValue(Status.COMMENT_FAILED);
    }
}
