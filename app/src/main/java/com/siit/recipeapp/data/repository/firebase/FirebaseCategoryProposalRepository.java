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
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Query;

import com.siit.recipeapp.data.model.proposal.CategoryProposal;
import com.siit.recipeapp.data.model.proposal.ProposalStatus;
import com.siit.recipeapp.data.repository.CategoryProposalRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FirebaseCategoryProposalRepository
        implements CategoryProposalRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    private final CollectionReference proposals = db.collection("categoryProposals");

    private final String ownerId;

    public FirebaseCategoryProposalRepository(String ownerId) {
        this.ownerId = ownerId;
    }

    @Override
    public Runnable observeProposals(
            boolean adminQueue,
            Observer<List<CategoryProposal>> observer) {

        if (!isCurrentOwner()) {

            observer.onError(new IllegalStateException(
                    "A verified account is required."));

            return () -> {};
        }

        Query query = adminQueue
                ? proposals
                : proposals.whereEqualTo("authorId", ownerId);

        ListenerRegistration registration =
                query.addSnapshotListener(
                        MetadataChanges.INCLUDE,
                        (snapshot, error) -> {

                            if (!isCurrentOwner()) {
                                return;
                            }

                            if (error != null) {
                                observer.onError(error);
                                return;
                            }

                            if (snapshot == null
                                    || snapshot.getMetadata().isFromCache()
                                    || snapshot.getMetadata().hasPendingWrites()) {
                                return;
                            }

                            List<CategoryProposal> result =
                                    new ArrayList<>();

                            try {

                                for (DocumentSnapshot document
                                        : snapshot.getDocuments()) {

                                    result.add(readProposal(document));
                                }

                                result.sort(
                                        Comparator.comparingLong(
                                                        CategoryProposal::getCreatedAt)
                                                .reversed()
                                                .thenComparing(
                                                        CategoryProposal::getId));

                            } catch (RuntimeException exception) {

                                observer.onError(exception);
                                return;
                            }

                            observer.onData(result);
                        });

        return registration::remove;
    }

    @Override
    public Task<String> submit(
            String proposalId,
            String element,
            String name,
            String explanation) {

        if (!isCurrentOwner()) {
            return Tasks.forException(
                    new IllegalStateException(
                            "A verified account is required."));
        }

        DocumentReference proposalRef =
                proposals.document(proposalId);

        DocumentReference userRef =
                db.collection("users").document(ownerId);

        return db.runTransaction(transaction -> {

            if (!isCurrentOwner()) {
                throw new IllegalStateException(
                        "The user session has changed.");
            }

            DocumentSnapshot existing =
                    transaction.get(proposalRef);

            if (existing.exists()) {

                if (ownerId.equals(existing.getString("authorId"))
                        && element.equals(existing.getString("element"))
                        && name.equals(existing.getString("name"))
                        && explanation.equals(
                        existing.getString("explanation"))) {

                    return proposalId;
                }

                throw new IllegalStateException(
                        "This proposal ID is already in use.");
            }

            DocumentSnapshot user =
                    transaction.get(userRef);

            String username = user.getString("username");

            if (username == null || username.trim().isEmpty()) {
                throw new IllegalStateException(
                        "User profile is unavailable.");
            }

            Map<String, Object> fields = new HashMap<>();

            fields.put("authorId", ownerId);
            fields.put("authorUsername", username);
            fields.put("element", element);
            fields.put("name", name);
            fields.put("explanation", explanation);
            fields.put("status", ProposalStatus.PENDING.name());
            fields.put("createdAt", FieldValue.serverTimestamp());

            transaction.set(proposalRef, fields);

            return proposalId;
        });
    }

    private CategoryProposal readProposal(
            DocumentSnapshot document) {

        Date createdAt = document.getDate("createdAt");
        Date reviewedAt = document.getDate("reviewedAt");

        String status = document.getString("status");

        if (createdAt == null || status == null) {
            throw new IllegalArgumentException(
                    "Invalid proposal data.");
        }

        return new CategoryProposal(
                document.getId(),
                document.getString("authorId"),
                document.getString("authorUsername"),
                document.getString("element"),
                document.getString("name"),
                document.getString("explanation"),
                ProposalStatus.valueOf(status),
                createdAt.getTime(),
                reviewedAt == null
                        ? null
                        : reviewedAt.getTime(),
                document.getString("reviewedBy"),
                document.getString("response"),
                document.getString("alternative")
        );
    }

    private boolean isCurrentOwner() {

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && user.isEmailVerified()
                && ownerId != null
                && ownerId.equals(user.getUid());
    }
}