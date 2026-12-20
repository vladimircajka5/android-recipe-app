package com.siit.recipeapp.data.repository.firebase;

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
import java.util.List;
import java.util.Map;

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
            if (!isCurrentOwner() || snapshot.getMetadata().isFromCache()) return;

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
                result.add(new ReportTarget(document.getId(),
                        ReportTarget.Type.valueOf(document.getString("type")),
                        document.getString("title"), document.getString("content"),
                        document.getString("imageKey"), !document.getString("removedByReportId").isEmpty()));
            }
            result.sort(Comparator.comparing(target -> target.title, String.CASE_INSENSITIVE_ORDER));
            observer.onData(result);
        });
        return registration::remove;
    }

    @Override
    public Task<String> submit(String targetId, String reason) {
        if (ownerId == null) return Tasks.forException(unavailable());
        DocumentReference report = reports.document();
        DocumentReference target = targets.document(targetId);
        DocumentReference lock = pending(ownerId, targetId);
        return db.runTransaction(transaction -> {
            DocumentSnapshot pendingReport = transaction.get(lock);
            if (pendingReport.exists()) return pendingReport.getString("reportId");

            DocumentSnapshot content = transaction.get(target);
            if (!content.exists() || !"".equals(content.getString("removedByReportId"))) {
                throw unavailable();
            }
            DocumentSnapshot user = transaction.get(db.collection("users").document(ownerId));
            String username = user.getString("username");
            if (username == null) throw unavailable();

            Map<String, Object> fields = new HashMap<>();
            fields.put("reporterId", ownerId);
            fields.put("reporterName", username);
            fields.put("targetId", targetId);
            fields.put("targetType", content.getString("type"));
            fields.put("targetTitle", content.getString("title"));
            fields.put("targetContent", content.getString("content"));
            fields.put("targetImageKey", content.getString("imageKey"));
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
            if (!isNew(existing) || !existing.getString("reporterId").equals(ownerId)) throw unavailable();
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
            if (!isNew(existing)) throw unavailable();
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
            if (!"ACCEPTED".equals(report.getString("status"))) throw unavailable();
            DocumentReference target = targets.document(report.getString("targetId"));
            DocumentSnapshot current = transaction.get(target);
            if (!current.exists() || !"".equals(current.getString("removedByReportId"))) throw unavailable();
            transaction.update(target, Map.of("removedByReportId", id, "title", "", "content", "", "imageKey", ""));
            return null;
        });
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
}
