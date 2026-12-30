package com.siit.recipeapp.data.repository.firebase;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;

import androidx.annotation.Nullable;

import com.siit.recipeapp.data.model.recipe.RecipeComment;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// S2 Ucitava komentare i upisuje promene u Firestore
public final class FirebaseCommentRepository {
    public static final int MAX_BODY_LENGTH = 2000;

    public interface Observer {
        void onComments(List<RecipeComment> comments);
        void onError(FirebaseFirestoreException error);
    }

    private final FirebaseFirestore database;
    private final CollectionReference comments;
    private final String ownerId;

    public FirebaseCommentRepository(String recipeId, String ownerId) {
        database = FirebaseFirestore.getInstance();
        comments = database.collection("recipeFeedback").document(recipeId).collection("comments");
        this.ownerId = ownerId;
    }

    // ===== Ucitavanje komentara i priloga =====

    public ListenerRegistration observe(Observer observer) {
        return comments.addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                observer.onError(error);
                return;
            }
            if (snapshot == null) {
                return;
            }
            List<RecipeComment> result = new ArrayList<>();
            for (DocumentSnapshot document : snapshot.getDocuments()) {
                if (Boolean.TRUE.equals(document.getBoolean("deleted"))) {
                    continue;
                }
                String parentId = document.getString("parentId");
                String authorId = document.getString("authorId");
                String authorName = document.getString("authorName");
                String body = document.getString("body");
                Date createdAt = document.getDate("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                if (parentId == null || authorId == null || authorName == null || body == null || createdAt == null) {
                    continue;
                }
                result.add(new RecipeComment(document.getId(), parentId, authorId, authorName, body, createdAt, readPhotoIds(document)));
            }
            observer.onComments(result);
        });
    }

    private static List<String> readPhotoIds(DocumentSnapshot document) {
        List<String> ids = new ArrayList<>();
        Object value = document.get("photoIds");
        if (value instanceof List<?>) {
            for (Object item : (List<?>) value) {
                if (item instanceof String && SupabaseCommentPhotos.isPhotoId((String) item)) {
                    ids.add((String) item);
                }
                if (ids.size() == SupabaseCommentPhotos.MAX_PHOTOS) {
                    break;
                }
            }
        }
        return ids;
    }

    // ===== Objavljivanje, izmene i brisanje =====

    public Task<Void> post(String id, String parentId, String body, List<String> photoIds) {
        DocumentReference author = database.collection("users").document(ownerId);
        DocumentReference comment = comments.document(id);
        return database.runTransaction(transaction -> {
            DocumentSnapshot existing = transaction.get(comment);
            if (existing.exists()) {
                if (ownerId.equals(existing.getString("authorId"))
                        && parentId.equals(existing.getString("parentId"))
                        && body.equals(existing.getString("body"))
                        && photoIds.equals(readPhotoIds(existing))) {
                    return null;
                }
                throw new FirebaseFirestoreException("Comment ID already exists", FirebaseFirestoreException.Code.ALREADY_EXISTS);
            }
            String authorName = transaction.get(author).getString("username");
            if (authorName == null || authorName.isEmpty()) {
                throw new FirebaseFirestoreException("Missing comment author", FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }
            // Proverava pretke u istoj transakciji da bi odbio odgovor na obrisanu nit
            String ancestorId = parentId;
            while (!ancestorId.isEmpty()) {
                DocumentSnapshot ancestor = transaction.get(comments.document(ancestorId));
                ancestorId = ancestor.getString("parentId");
                if (ancestorId == null || Boolean.TRUE.equals(ancestor.getBoolean("deleted"))) {
                    throw new FirebaseFirestoreException("Discussion thread was removed", FirebaseFirestoreException.Code.NOT_FOUND);
                }
            }
            Map<String, Object> fields = new HashMap<>();
            fields.put("authorId", ownerId);
            fields.put("authorName", authorName);
            fields.put("parentId", parentId);
            fields.put("body", body);
            if (!photoIds.isEmpty()) {
                fields.put("photoIds", photoIds);
            }
            fields.put("deleted", false);
            fields.put("createdAt", FieldValue.serverTimestamp());
            fields.put("updatedAt", FieldValue.serverTimestamp());
            transaction.set(comment, fields);
            return null;
        });
    }

    public Task<Void> edit(String id, String body, @Nullable List<String> photoIds) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("body", body);
        fields.put("updatedAt", FieldValue.serverTimestamp());
        if (photoIds != null) {
            fields.put("photoIds", photoIds);
        }
        return comments.document(id).update(fields);
    }

    public Task<Void> delete(String id) {
        return comments.document(id).update("body", "", "deleted", true, "photoIds", FieldValue.delete(), "updatedAt", FieldValue.serverTimestamp());
    }
}
