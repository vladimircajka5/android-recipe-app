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
import com.google.firebase.firestore.Transaction;
import com.siit.recipeapp.data.model.report.ContentRemovalNotice;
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
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// S2 Cuva prijave u Firestore-u i primenjuje moderatorske odluke
public final class FirebaseReportRepository implements ReportRepository {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final CollectionReference reports = db.collection("contentReports");
    private final CollectionReference recipeModeration = db.collection("reportTargets");
    private final String ownerId;

    public FirebaseReportRepository(String ownerId) {
        this.ownerId = ownerId;
    }

    // ===== Pracenje prijava =====

    @Override
    public Runnable observeReports(boolean adminQueue, Observer<List<ContentReport>> observer) {
        Query query = adminQueue ? reports : reports.whereEqualTo("reporterId", ownerId);
        return observeServerQuery(query, observer, documents -> {
            List<ContentReport> result = new ArrayList<>();
            for (DocumentSnapshot document : documents) {
                result.add(readReport(document));
            }
            result.sort(Comparator.comparing((ContentReport report) -> report.submittedAt,
                    Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(report -> report.id));
            return result;
        });
    }

    private <T> Runnable observeServerQuery(Query query, Observer<T> observer,
                                            Function<List<DocumentSnapshot>, T> readDocuments) {
        ListenerRegistration registration = query.addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
            if (error != null) {
                observer.onError(error);
                return;
            }
            if (!isCurrentOwner() || snapshot == null) {
                return;
            }
            if (snapshot.getMetadata().isFromCache()) {
                observer.onFromCache();
                return;
            }
            observer.onData(readDocuments.apply(snapshot.getDocuments()));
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

    // ===== Pracenje sadrzaja i moderacije =====

    @Override
    public Runnable observeRemovedRecipeIds(Observer<Set<String>> observer) {
        ListenerRegistration registration = recipeModeration.whereNotEqualTo("removedByReportId", "")
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        observer.onError(error);
                        return;
                    }
                    Set<String> removed = new HashSet<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        if (isRecipeRemoved(document)) {
                            removed.add(document.getId());
                        }
                    }
                    observer.onData(removed);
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
        if (feedback == null) {
            return observeWholeRecipe(targetId, observer);
        }
        ListenerRegistration registration = feedbackDocument(feedback)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        observer.onError(error);
                        return;
                    }
                    observer.onData(availableFeedbackTarget(targetId, feedback, snapshot));
                });
        return registration::remove;
    }

    private Runnable observeWholeRecipe(String recipeId, Observer<ReportTarget> observer) {
        class TargetState {
            DocumentSnapshot recipe;
            DocumentSnapshot moderation;

            void update() {
                if (recipe != null && moderation != null) {
                    observer.onData(wholeRecipeTarget(recipeId, recipe, moderation));
                }
            }
        }

        TargetState state = new TargetState();
        ListenerRegistration recipe = recipeDocument(recipeId).addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                state.recipe = null;
                observer.onError(error);
                return;
            }
            state.recipe = snapshot;
            state.update();
        });
        ListenerRegistration removal = recipeModeration.document(recipeId).addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                state.moderation = null;
                observer.onError(error);
                return;
            }
            state.moderation = snapshot;
            state.update();
        });
        return () -> {
            recipe.remove();
            removal.remove();
        };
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
        ListenerRegistration source = recipeDocument(photo.recipeId).addSnapshotListener((snapshot, error) -> {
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

    // ===== Transakcije prijava =====

    @Override
    public Task<String> submit(String targetId, String reason) {
        if (ownerId == null) {
            return Tasks.forException(unavailable());
        }
        DocumentReference report = reports.document();
        RecipePhotoSource photo = RecipePhotoSource.parse(targetId);
        FeedbackSource feedback = FeedbackSource.parse(targetId);
        DocumentReference lock = pending(ownerId, targetId);
        return db.runTransaction(transaction -> {
            DocumentSnapshot pendingReport = transaction.get(lock);
            if (pendingReport.exists()) {
                return pendingReport.getString("reportId");
            }

            ReportTarget content;
            RecipePhotoLocation photoLocation = null;
            if (photo != null) {
                DocumentSnapshot source = transaction.get(recipeDocument(photo.recipeId));
                if (transaction.get(recipePhotosRemoved(photo.recipeId).document(targetId)).exists()) {
                    throw unavailable();
                }
                photoLocation = photo.find(targetId, source);
                content = makeRecipePhotoTarget(targetId, source, photoLocation);
            } else if (feedback != null) {
                content = availableFeedbackTarget(targetId, feedback, transaction.get(feedbackDocument(feedback)));
            } else {
                DocumentSnapshot recipe = transaction.get(recipeDocument(targetId));
                DocumentSnapshot moderation = transaction.get(recipeModeration.document(targetId));
                content = wholeRecipeTarget(targetId, recipe, moderation);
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
            if (photoLocation != null) {
                fields.put("targetPhotoIndex", photoLocation.photoIndex);
                if (photoLocation.stepIndex != null) {
                    fields.put("targetStepIndex", photoLocation.stepIndex);
                }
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
                DocumentSnapshot recipe = transaction.get(recipeDocument(photo.recipeId));
                if (transaction.get(removal).exists() || recipePhotoTarget(targetId, photo, recipe) == null) {
                    throw unavailable();
                }
                transaction.set(removal, Map.of("reportId", id));
                writeRemovalNotice(transaction, report, recipe, report.getString("targetTitle"));
                return null;
            }
            FeedbackSource feedback = FeedbackSource.parse(targetId);
            if (feedback == null) {
                DocumentReference removal = recipeModeration.document(targetId);
                DocumentSnapshot recipe = transaction.get(recipeDocument(targetId));
                DocumentSnapshot moderation = transaction.get(removal);
                if (!"RECIPE".equals(report.getString("targetType"))
                        || wholeRecipeTarget(targetId, recipe, moderation) == null) {
                    throw unavailable();
                }
                transaction.set(removal, Map.of("type", "RECIPE", "removedByReportId", id));
                writeRemovalNotice(transaction, report, recipe, report.getString("targetTitle"));
                return null;
            }

            DocumentReference target = feedbackDocument(feedback);
            DocumentSnapshot comment = transaction.get(target);
            if (availableFeedbackTarget(targetId, feedback, comment) == null) {
                throw unavailable();
            }
            if (feedback.photoId == null) {
                transaction.update(target, Map.of("moderationReportId", id, "deleted", true, "body", "",
                        "photoIds", FieldValue.delete(), "updatedAt", FieldValue.serverTimestamp()));
            } else {
                transaction.update(target, Map.of("moderationReportId", id,
                        "photoIds", FieldValue.arrayRemove(feedback.photoId),
                        "moderatedPhotoIds", FieldValue.arrayUnion(feedback.photoId),
                        "updatedAt", FieldValue.serverTimestamp()));
            }
            writeRemovalNotice(transaction, report, comment, "");
            return null;
        });
    }

    // ===== Obavestenja o moderaciji =====

    private void writeRemovalNotice(Transaction transaction, DocumentSnapshot report, DocumentSnapshot content,
                                    @Nullable String recipeTitle) throws FirebaseFirestoreException {
        String authorId = content.getString("authorId");
        if (authorId == null || authorId.isBlank()) {
            throw unavailable();
        }
        transaction.set(removalNotices(authorId).document(report.getId()), Map.of(
                "targetType", report.getString("targetType"),
                "recipeTitle", recipeTitle == null ? "" : recipeTitle,
                "createdAt", FieldValue.serverTimestamp()));
    }

    private CollectionReference removalNotices(String authorId) {
        return db.collection("users").document(authorId).collection("contentRemovalNotices");
    }

    @Override
    public Runnable observeRemovalNotices(Observer<List<ContentRemovalNotice>> observer) {
        return observeServerQuery(removalNotices(ownerId), observer, documents -> {
            List<ContentRemovalNotice> notices = new ArrayList<>();
            for (DocumentSnapshot document : documents) {
                Date createdAt = document.getDate("createdAt");
                if (createdAt != null) {
                    Date readAt = document.getDate("readAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                    notices.add(new ContentRemovalNotice(document.getId(),
                            ReportTarget.Type.valueOf(document.getString("targetType")),
                            document.getString("recipeTitle"), createdAt.getTime(),
                            readAt == null ? null : readAt.getTime()));
                }
            }
            return notices;
        });
    }

    @Override
    public Task<Void> setNotificationRead(String id, boolean read) {
        return reports.document(id).update("notificationReadAt",
                read ? FieldValue.serverTimestamp() : FieldValue.delete());
    }

    @Override
    public Task<Void> setRemovalNoticeRead(String id, boolean read) {
        return removalNotices(ownerId).document(id).update("readAt",
                read ? FieldValue.serverTimestamp() : FieldValue.delete());
    }

    // ===== Ucitan sadrzaj prijave =====

    private DocumentReference recipeDocument(String recipeId) {
        return db.collection("recipes").document(recipeId);
    }

    private CollectionReference recipePhotosRemoved(String recipeId) {
        return recipeDocument(recipeId).collection("removedPhotos");
    }

    private static ReportTarget recipePhotoTarget(String id, RecipePhotoSource photo, DocumentSnapshot recipe) {
        return makeRecipePhotoTarget(id, recipe, photo.find(id, recipe));
    }

    @Nullable
    private static ReportTarget makeRecipePhotoTarget(String id, DocumentSnapshot recipe,
                                                      @Nullable RecipePhotoLocation photo) {
        if (photo == null) {
            return null;
        }
        String title = recipe.getString("title");
        String description = recipe.getString("description");
        return new ReportTarget(id, ReportTarget.Type.PHOTO, title, description == null ? "" : description,
                photo.url);
    }

    private DocumentReference feedbackDocument(FeedbackSource feedback) {
        return db.collection("recipeFeedback").document(feedback.recipeId)
                .collection("comments").document(feedback.commentId);
    }

    @Nullable
    private static ReportTarget wholeRecipeTarget(
            String id, DocumentSnapshot recipe, DocumentSnapshot moderation) {
        if (!Boolean.FALSE.equals(recipe.getBoolean("deleted")) || isRecipeRemoved(moderation)) {
            return null;
        }
        String title = recipe.getString("title");
        String description = recipe.getString("description");
        return new ReportTarget(id, ReportTarget.Type.RECIPE, title,
                description == null ? "" : description, "");
    }

    @Nullable
    private static ReportTarget availableFeedbackTarget(String id, FeedbackSource feedback, DocumentSnapshot source) {
        if (source == null || !source.exists() || !Boolean.FALSE.equals(source.getBoolean("deleted"))) {
            return null;
        }
        String author = source.getString("authorName");
        String body = source.getString("body");
        if (feedback.photoId == null) {
            return new ReportTarget(id, ReportTarget.Type.COMMENT, author, body, "");
        }
        Object photos = source.get("photoIds");
        if (!(photos instanceof List<?>) || !((List<?>) photos).contains(feedback.photoId)) {
            return null;
        }
        String imageKey = String.join("/", source.getString("authorId"), feedback.recipeId,
                feedback.commentId, feedback.photoId);
        return new ReportTarget(id, ReportTarget.Type.PHOTO, author, body, imageKey);
    }

    private static boolean isRecipeRemoved(DocumentSnapshot moderation) {
        String reportId = moderation.getString("removedByReportId");
        return "RECIPE".equals(moderation.getString("type")) && reportId != null && !reportId.isEmpty();
    }

    // ===== Provera sesije i mapiranje prijave =====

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
                document.getString("targetImageKey"));
        Date submittedAt = document.getDate("submittedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
        return new ContentReport(document.getId(),
                document.getString("reporterName"), target, document.getString("reason"),
                ContentReport.Status.valueOf(document.getString("status")), submittedAt,
                document.getDate("resolvedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                document.getString("decisionReason"), document.getDate("notificationReadAt"));
    }

    // ===== Izvori prijavljenog sadrzaja =====

    private static final class RecipePhotoLocation {
        @Nullable final Integer stepIndex;
        final int photoIndex;
        final String url;

        private RecipePhotoLocation(@Nullable Integer stepIndex, int photoIndex, String url) {
            this.stepIndex = stepIndex;
            this.photoIndex = photoIndex;
            this.url = url;
        }
    }

    private static final class RecipePhotoSource {
        final String recipeId;
        final String slot;

        private RecipePhotoSource(String recipeId, String slot) {
            this.recipeId = recipeId;
            this.slot = slot;
        }

        @Nullable
        static RecipePhotoSource parse(String id) {
            if (!id.matches("recipe-photo~[A-Za-z0-9_-]{1,128}~(main|extra|step)~[a-f0-9]{64}")) {
                return null;
            }
            String[] parts = id.split("~");
            return new RecipePhotoSource(parts[1], parts[2]);
        }

        @Nullable
        RecipePhotoLocation find(String id, DocumentSnapshot recipe) {
            if (!recipe.exists() || !Boolean.FALSE.equals(recipe.getBoolean("deleted"))) {
                return null;
            }
            if ("main".equals(slot)) {
                String url = mediaUrl(recipe.get("details.mainPhoto"));
                return matches(id, url) ? new RecipePhotoLocation(null, -1, url) : null;
            }
            if ("extra".equals(slot)) {
                return findPhoto(id, recipe.get("details.additionalPhotos"), null);
            }
            Object value = recipe.get("details.steps");
            if (value instanceof List<?>) {
                List<?> steps = (List<?>) value;
                for (int index = 0; index < steps.size(); index++) {
                    if (steps.get(index) instanceof Map<?, ?>) {
                        Map<?, ?> step = (Map<?, ?>) steps.get(index);
                        RecipePhotoLocation photo = findPhoto(id, step.get("photos"), index);
                        if (photo != null) {
                            return photo;
                        }
                    }
                }
            }
            return null;
        }

        @Nullable
        private RecipePhotoLocation findPhoto(String id, Object value, @Nullable Integer stepIndex) {
            if (value instanceof List<?>) {
                List<?> photos = (List<?>) value;
                for (int index = 0; index < photos.size(); index++) {
                    String url = mediaUrl(photos.get(index));
                    if (matches(id, url)) {
                        return new RecipePhotoLocation(stepIndex, index, url);
                    }
                }
            }
            return null;
        }

        private boolean matches(String id, @Nullable String url) {
            if (url == null) {
                return false;
            }
            String existingId = "step".equals(slot) ? ReportTarget.recipeStepPhotoTargetId(recipeId, url)
                    : ReportTarget.recipePhotoTargetId(recipeId, "main".equals(slot), url);
            return id.equals(existingId);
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
