package com.siit.recipeapp.ui.recipe;

import android.app.Application;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.android.gms.tasks.Task;
import com.siit.recipeapp.data.local.LocalCommentPhotos;
import com.siit.recipeapp.data.repository.firebase.FirebaseCommentRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class CommentViewModel extends AndroidViewModel {
    private static final String TAG = "RecipeDiscussion";
    enum Status { SAVING, SAVED, COMMENT_FAILED, PHOTO_FAILED, PHOTO_COMMIT_FAILED, SHARED_UPLOAD_FAILED }

    private final MutableLiveData<Status> status = new MutableLiveData<>();

    public CommentViewModel(@NonNull Application application) {
        super(application);
    }

    LiveData<Status> status() {
        return status;
    }

    void saveComment(String recipeId, String ownerId, String commentId, String parentId,
                     String body, boolean editing, List<Uri> selectedPhotos, List<String> existingSharedIds) {
        if (status.getValue() == Status.SAVING) {
            return;
        }
        List<Uri> photos = new ArrayList<>(selectedPhotos);
        status.setValue(Status.SAVING);
        List<String> previousIds = new ArrayList<>(existingSharedIds);
        LocalCommentPhotos.runOnIo(() -> {
            if (SupabaseCommentPhotos.isConfigured() && (!photos.isEmpty() || !previousIds.isEmpty())) {
                saveWithSharedPhotos(recipeId, ownerId, commentId, parentId, body, editing, photos, previousIds);
                return;
            }
            LocalCommentPhotos store = new LocalCommentPhotos(getApplication(), ownerId, recipeId);
            LocalCommentPhotos.PhotoUpdate photoUpdate;
            try {
                // A build without storage configuration can still save text on an existing shared comment.
                List<Uri> localSelection = previousIds.isEmpty() ? photos : store.loadPhotos(commentId);
                photoUpdate = store.prepareUpdate(commentId, localSelection);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Could not copy a comment photo", error);
                status.postValue(Status.PHOTO_FAILED);
                return;
            }

            try {
                FirebaseCommentRepository repository = new FirebaseCommentRepository(recipeId, ownerId);
                Task<Void> write = editing ? repository.edit(commentId, body, null)
                        : repository.post(commentId, parentId, body, Collections.emptyList());
                write.addOnCompleteListener(task ->
                        LocalCommentPhotos.runOnIo(() -> finishSave(photoUpdate, task)));
            } catch (RuntimeException error) {
                failCommentSave(photoUpdate, error);
            }
        });
    }

    private void saveWithSharedPhotos(String recipeId, String ownerId, String commentId, String parentId,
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
            status.postValue(Status.SHARED_UPLOAD_FAILED);
            return;
        }

        String accessToken = token;
        try {
            FirebaseCommentRepository repository = new FirebaseCommentRepository(recipeId, ownerId);
            Task<Void> write = editing ? repository.edit(commentId, body, selectedIds)
                    : repository.post(commentId, parentId, body, selectedIds);
            write.addOnCompleteListener(task -> LocalCommentPhotos.runOnIo(() -> {
                if (!task.isSuccessful()) {
                    SupabaseCommentPhotos.remove(accessToken, ownerId, recipeId, commentId, uploaded);
                    Log.w(TAG, "Could not save the comment", task.getException());
                    status.postValue(Status.COMMENT_FAILED);
                    return;
                }
                previousIds.removeAll(selectedIds);
                SupabaseCommentPhotos.remove(accessToken, ownerId, recipeId, commentId, previousIds);
                new LocalCommentPhotos(getApplication(), ownerId, recipeId).remove(commentId);
                status.postValue(Status.SAVED);
            }));
        } catch (RuntimeException error) {
            SupabaseCommentPhotos.remove(accessToken, ownerId, recipeId, commentId, uploaded);
            Log.w(TAG, "Could not save the comment", error);
            status.postValue(Status.COMMENT_FAILED);
        }
    }

    private void finishSave(LocalCommentPhotos.PhotoUpdate photoUpdate, Task<Void> write) {
        if (!write.isSuccessful()) {
            failCommentSave(photoUpdate, write.getException());
            return;
        }
        try {
            photoUpdate.publish();
            status.postValue(Status.SAVED);
        } catch (IOException error) {
            photoUpdate.discardNewFiles();
            Log.w(TAG, "Could not link local photos to the saved comment", error);
            status.postValue(Status.PHOTO_COMMIT_FAILED);
        }
    }

    private void failCommentSave(LocalCommentPhotos.PhotoUpdate photoUpdate, Exception error) {
        photoUpdate.discardNewFiles();
        Log.w(TAG, "Could not save the comment", error);
        status.postValue(Status.COMMENT_FAILED);
    }
}
