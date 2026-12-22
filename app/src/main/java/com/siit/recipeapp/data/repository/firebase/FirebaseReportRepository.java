package com.siit.recipeapp.data.repository.firebase;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Query;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class FirebaseReportRepository implements ReportRepository {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final CollectionReference reports = db.collection("contentReports");
    private final CollectionReference targets = db.collection("reportTargets");
    private final String ownerId;

    public FirebaseReportRepository(String ownerId) {
        this.ownerId = ownerId;
    }

    @Override
    public Runnable observeReports(boolean adminQueue, Observer<List<ContentReport>> observer) {
        Query query = adminQueue ? reports : reports.whereEqualTo("reporterId", ownerId);
        ListenerRegistration registration = query.addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
            if (error != null) {
                observer.onError(error);
                return;
            }
            if (!isCurrentOwner() || snapshot.getMetadata().isFromCache()) {
                return;
            }

            List<ContentReport> result = new ArrayList<>();
            for (DocumentSnapshot document : snapshot.getDocuments()) {
                result.add(readReport(document));
            }
            result.sort(Comparator.comparing((ContentReport report) -> report.submittedAt,
                    Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(report -> report.id));
            observer.onData(result);
        });
        return registration::remove;
    }

    @Override
    public Runnable observeReport(String id, Observer<ContentReport> observer) {
        ListenerRegistration registration = reports.document(id).addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
            if (error != null) {
                observer.onError(error);
            } else if (isCurrentOwner() && !snapshot.getMetadata().isFromCache()) {
                observer.onData(snapshot.exists() ? readReport(snapshot) : null);
            }
        });
        return registration::remove;
    }

    @Override
    public Runnable observeTargets(Observer<List<ReportTarget>> observer) {
        ListenerRegistration registration = targets.addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                observer.onError(error);
                return;
            }
            List<ReportTarget> result = new ArrayList<>();
            for (DocumentSnapshot document : snapshot.getDocuments()) {
                result.add(readTarget(document));
            }
            result.sort(Comparator.comparing(target -> target.title, String.CASE_INSENSITIVE_ORDER));
            observer.onData(result);
        });
        return registration::remove;
    }

    @Override
    public Runnable observeTarget(String targetId, Observer<ReportTarget> observer) {
        RecipePhotoSource photo = RecipePhotoSource.parse(targetId);
        if (photo != null) {
            return observeRecipePhoto(targetId, photo, observer);
        }
        FeedbackSource feedback = FeedbackSource.parse(targetId);
        ListenerRegistration registration = targetDocument(targetId, feedback)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        observer.onError(error);
                        return;
                    }
                    observer.onData(availableTarget(targetId, feedback, snapshot));
                });
        return registration::remove;
    }

    @Override
    public Runnable observeRemovedRecipePhotos(String recipeId, Observer<Set<String>> observer) {
        ListenerRegistration listener = recipePhotosRemoved(recipeId).addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                observer.onError(error);
                return;
            }
            Set<String> removed = new HashSet<>();
            for (DocumentSnapshot document : snapshot.getDocuments()) {
                removed.add(document.getId());
            }
            observer.onData(removed);
        });
        return listener::remove;
    }

    private Runnable observeRecipePhoto(String id, RecipePhotoSource photo, Observer<ReportTarget> observer) {
        class TargetState {
            DocumentSnapshot recipe;
            DocumentSnapshot removal;

            void update() {
                if (recipe != null && removal != null) {
                    observer.onData(removal.exists() ? null : recipePhotoTarget(id, photo, recipe));
                }
            }
        }
        TargetState state = new TargetState();
        ListenerRegistration source = recipePhotoDocument(photo).addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                state.recipe = null;
                observer.onError(error);
                return;
            }
            state.recipe = snapshot;
            state.update();
        });
        ListenerRegistration removal = recipePhotosRemoved(photo.recipeId).document(id)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        state.removal = null;
                        observer.onError(error);
                        return;
                    }
                    state.removal = snapshot;
                    state.update();
                });
        return () -> {
            source.remove();
            removal.remove();
        };
    }

    @Override
    public Task<String> submit(String targetId, String reason) {
        if (ownerId == null) {
            return Tasks.forException(unavailable());
        }
        DocumentReference report = reports.document();
        RecipePhotoSource photo = RecipePhotoSource.parse(targetId);
        FeedbackSource feedback = FeedbackSource.parse(targetId);
        DocumentReference target = photo == null ? targetDocument(targetId, feedback) : recipePhotoDocument(photo);
        DocumentReference lock = pending(ownerId, targetId);
        return db.runTransaction(transaction -> {
            DocumentSnapshot pendingReport = transaction.get(lock);
            if (pendingReport.exists()) {
                return pendingReport.getString("reportId");
            }

            DocumentSnapshot source = transaction.get(target);
            ReportTarget content;
            Integer photoIndex = null;
            if (photo == null) {
                content = availableTarget(targetId, feedback, source);
            } else {
                if (transaction.get(recipePhotosRemoved(photo.recipeId).document(targetId)).exists()) {
                    throw unavailable();
                }
                if (photo.sample) {
                    content = recipePhotoTarget(targetId, photo, source);
                } else {
                    photoIndex = photo.findIndex(targetId, source);
                    content = makeRecipePhotoTarget(targetId, source, photoIndex);
                }
            }
            if (content == null) {
                throw unavailable();
            }
            DocumentSnapshot user = transaction.get(db.collection("users").document(ownerId));
            String username = user.getString("username");
            if (username == null) {
                throw unavailable();
            }

            Map<String, Object> fields = new HashMap<>();
            fields.put("reporterId", ownerId);
            fields.put("reporterName", username);
            fields.put("targetId", targetId);
            fields.put("targetType", content.type.name());
            fields.put("targetTitle", content.title);
            fields.put("targetContent", content.content);
            fields.put("targetImageKey", content.imageKey);
            if (photoIndex != null) {
                fields.put("targetPhotoIndex", photoIndex);
            }
            fields.put("reason", reason);
            fields.put("status", ContentReport.Status.NEW.name());
            fields.put("submittedAt", FieldValue.serverTimestamp());
            transaction.set(report, fields);
            transaction.set(lock, Map.of("reportId", report.getId()));
            return report.getId();
        });
    }

    @Override
    public Task<Void> withdraw(String id) {
        DocumentReference report = reports.document(id);
        return db.runTransaction(transaction -> {
            DocumentSnapshot existing = transaction.get(report);
            if (!isNew(existing) || !existing.getString("reporterId").equals(ownerId)) {
                throw unavailable();
            }
            transaction.delete(report);
            transaction.delete(pending(ownerId, existing.getString("targetId")));
            return null;
        });
    }

    @Override
    public Task<Void> decide(String id, ContentReport.Status status, String reason) {
        DocumentReference report = reports.document(id);
        return db.runTransaction(transaction -> {
            DocumentSnapshot existing = transaction.get(report);
            if (!isNew(existing)) {
                throw unavailable();
            }
            transaction.update(report, Map.of("status", status.name(), "decisionReason", reason,
                    "resolvedAt", FieldValue.serverTimestamp()));
            transaction.delete(pending(existing.getString("reporterId"), existing.getString("targetId")));
            return null;
        });
    }

    @Override
    public Task<Void> removeContent(String id) {
        return db.runTransaction(transaction -> {
            DocumentSnapshot report = transaction.get(reports.document(id));
            if (!"ACCEPTED".equals(report.getString("status"))) {
                throw unavailable();
            }
            String targetId = report.getString("targetId");
            RecipePhotoSource photo = RecipePhotoSource.parse(targetId);
            if (photo != null) {
                DocumentReference removal = recipePhotosRemoved(photo.recipeId).document(targetId);
                if (transaction.get(removal).exists()
                        || recipePhotoTarget(targetId, photo, transaction.get(recipePhotoDocument(photo))) == null) {
                    throw unavailable();
                }
                transaction.set(removal, Map.of("reportId", id));
                return null;
            }
            FeedbackSource feedback = FeedbackSource.parse(targetId);
            DocumentReference target = targetDocument(targetId, feedback);
            if (availableTarget(targetId, feedback, transaction.get(target)) == null) {
                throw unavailable();
            }
            if (feedback == null) {
                transaction.update(target, Map.of("removedByReportId", id, "title", "", "content", "", "imageKey", ""));
            } else if (feedback.photoId == null) {
                transaction.update(target, Map.of("moderationReportId", id, "deleted", true, "body", "",
                        "photoIds", FieldValue.delete(), "updatedAt", FieldValue.serverTimestamp()));
            } else {
                transaction.update(target, Map.of("moderationReportId", id,
                        "photoIds", FieldValue.arrayRemove(feedback.photoId),
                        "moderatedPhotoIds", FieldValue.arrayUnion(feedback.photoId),
                        "updatedAt", FieldValue.serverTimestamp()));
            }
            return null;
        });
    }

    private DocumentReference recipeDocument(String recipeId) {
        return db.collection("recipes").document(recipeId);
    }

    private CollectionReference recipePhotosRemoved(String recipeId) {
        return recipeDocument(recipeId).collection("removedPhotos");
    }

    private DocumentReference recipePhotoDocument(RecipePhotoSource photo) {
        return photo.sample ? targets.document(photo.recipeId) : recipeDocument(photo.recipeId);
    }

    private static ReportTarget recipePhotoTarget(String id, RecipePhotoSource photo, DocumentSnapshot recipe) {
        if (photo.sample) {
            if (!recipe.exists() || !"RECIPE".equals(recipe.getString("type"))
                    || !"".equals(recipe.getString("removedByReportId"))) {
                return null;
            }
            return new ReportTarget(id, ReportTarget.Type.PHOTO,
                    recipe.getString("title"), recipe.getString("content"), "pancakes", false);
        }
        return makeRecipePhotoTarget(id, recipe, photo.findIndex(id, recipe));
    }

    private static ReportTarget makeRecipePhotoTarget(String id, DocumentSnapshot recipe, @Nullable Integer index) {
        if (index == null) {
            return null;
        }
        String title = recipe.getString("title");
        String description = recipe.getString("description");
        return new ReportTarget(id, ReportTarget.Type.PHOTO, title, description == null ? "" : description,
                RecipePhotoSource.imageUrl(recipe, index), false);
    }

    private DocumentReference targetDocument(String id, FeedbackSource feedback) {
        if (feedback == null) {
            return targets.document(id);
        }
        return db.collection("recipeFeedback").document(feedback.recipeId)
                .collection("comments").document(feedback.commentId);
    }

    private static ReportTarget availableTarget(String id, FeedbackSource feedback, DocumentSnapshot source) {
        if (source == null || !source.exists()) {
            return null;
        }
        if (feedback == null) {
            return "".equals(source.getString("removedByReportId")) ? readTarget(source) : null;
        }
        if (!Boolean.FALSE.equals(source.getBoolean("deleted"))) {
            return null;
        }
        String author = source.getString("authorName");
        String body = source.getString("body");
        if (feedback.photoId == null) {
            return new ReportTarget(id, ReportTarget.Type.COMMENT, author, body, "", false);
        }
        Object photos = source.get("photoIds");
        if (!(photos instanceof List<?>) || !((List<?>) photos).contains(feedback.photoId)) {
            return null;
        }
        String imageKey = String.join("/", source.getString("authorId"), feedback.recipeId,
                feedback.commentId, feedback.photoId);
        return new ReportTarget(id, ReportTarget.Type.PHOTO, author, body, imageKey, false);
    }

    private static ReportTarget readTarget(DocumentSnapshot source) {
        return new ReportTarget(source.getId(), ReportTarget.Type.valueOf(source.getString("type")),
                source.getString("title"), source.getString("content"), source.getString("imageKey"),
                !"".equals(source.getString("removedByReportId")));
    }

    @Override
    public Task<Void> setNotificationRead(String id, boolean read) {
        return reports.document(id).update("notificationReadAt",
                read ? FieldValue.serverTimestamp() : FieldValue.delete());
    }

    private boolean isCurrentOwner() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && user.isEmailVerified() && user.getUid().equals(ownerId);
    }

    private DocumentReference pending(String reporterId, String targetId) {
        return db.collection("reportAccounts").document(reporterId).collection("pending").document(targetId);
    }

    private static boolean isNew(DocumentSnapshot report) {
        return "NEW".equals(report.getString("status"));
    }

    private static FirebaseFirestoreException unavailable() {
        return new FirebaseFirestoreException("The report or its target is no longer available.",
                FirebaseFirestoreException.Code.FAILED_PRECONDITION);
    }

    private static ContentReport readReport(DocumentSnapshot document) {
        ReportTarget target = new ReportTarget(document.getString("targetId"),
                ReportTarget.Type.valueOf(document.getString("targetType")),
                document.getString("targetTitle"), document.getString("targetContent"),
                document.getString("targetImageKey"), false);
        Date submittedAt = document.getDate("submittedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
        return new ContentReport(document.getId(), document.getString("reporterId"),
                document.getString("reporterName"), target, document.getString("reason"),
                ContentReport.Status.valueOf(document.getString("status")), submittedAt,
                document.getDate("resolvedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                document.getString("decisionReason"), document.getDate("notificationReadAt"));
    }

    private static final class RecipePhotoSource {
        final String recipeId;
        final boolean main;
        final boolean sample;

        private RecipePhotoSource(String recipeId, boolean main, boolean sample) {
            this.recipeId = recipeId;
            this.main = main;
            this.sample = sample;
        }

        @Nullable
        static RecipePhotoSource parse(String id) {
            if (ReportTarget.PANCAKES_PHOTO_ID.equals(id)) {
                return new RecipePhotoSource("pancakes", true, true);
            }
            if (!id.matches("recipe-photo~[A-Za-z0-9_-]{1,128}~(main|extra)~[a-f0-9]{64}")) {
                return null;
            }
            String[] parts = id.split("~");
            return new RecipePhotoSource(parts[1], "main".equals(parts[2]), false);
        }

        @Nullable
        Integer findIndex(String id, DocumentSnapshot recipe) {
            if (!recipe.exists() || !Boolean.FALSE.equals(recipe.getBoolean("deleted"))) {
                return null;
            }
            if (main) {
                return matches(id, imageUrl(recipe, -1)) ? -1 : null;
            }
            Object value = recipe.get("details.additionalPhotos");
            if (value instanceof List<?>) {
                List<?> photos = (List<?>) value;
                for (int index = 0; index < photos.size(); index++) {
                    if (matches(id, mediaUrl(photos.get(index)))) {
                        return index;
                    }
                }
            }
            return null;
        }

        private boolean matches(String id, @Nullable String url) {
            return url != null && id.equals(ReportTarget.recipePhotoTargetId(recipeId, main, url));
        }

        @Nullable
        static String imageUrl(DocumentSnapshot recipe, int index) {
            if (index == -1) {
                return mediaUrl(recipe.get("details.mainPhoto"));
            }
            List<?> photos = (List<?>) recipe.get("details.additionalPhotos");
            return mediaUrl(photos.get(index));
        }

        @Nullable
        private static String mediaUrl(Object media) {
            if (!(media instanceof Map<?, ?>)) {
                return null;
            }
            Object value = ((Map<?, ?>) media).get("uri");
            return value instanceof String && ((String) value).startsWith("https://") ? (String) value : null;
        }
    }

    private static final class FeedbackSource {
        private static final Pattern TARGET_ID = Pattern.compile(
                "(comment|photo)~([A-Za-z0-9_-]{1,128})~([A-Za-z0-9_-]{1,128})"
                        + "(?:~([a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}))?");

        final String recipeId;
        final String commentId;
        @Nullable final String photoId;

        private FeedbackSource(String recipeId, String commentId, @Nullable String photoId) {
            this.recipeId = recipeId;
            this.commentId = commentId;
            this.photoId = photoId;
        }

        @Nullable
        static FeedbackSource parse(String targetId) {
            Matcher match = TARGET_ID.matcher(targetId);
            if (!match.matches()) {
                return null;
            }
            boolean hasPhoto = match.group(4) != null;
            if (hasPhoto != "photo".equals(match.group(1))) {
                return null;
            }
            return new FeedbackSource(match.group(2), match.group(3), match.group(4));
        }
    }
}
