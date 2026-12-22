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
import com.google.firebase.firestore.Source;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FirebaseCategoryProposalRepository implements CategoryProposalRepository {
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final CollectionReference proposals = db.collection("categoryProposals");
    private final CollectionReference categories = db.collection("ingredientCategories");
    private final String ownerId;

    public FirebaseCategoryProposalRepository(String ownerId) {
        this.ownerId = ownerId;
    }
    @Override
    public Runnable observeProposals(boolean adminQueue, Observer<List<CategoryProposal>> observer) {

        if (!isCurrentOwner()) {
            observer.onError(new IllegalStateException("A verified account is required."));

            return () -> {};
        }

        Query query = adminQueue ? proposals : proposals.whereEqualTo("authorId", ownerId);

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
                                for (DocumentSnapshot document : snapshot.getDocuments()) {
                                    result.add(readProposal(document));
                                }
                                result.sort(
                                        Comparator.comparingLong(CategoryProposal::getCreatedAt)
                                                .reversed()
                                                .thenComparing(CategoryProposal::getId));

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
            return Tasks.forException(new IllegalStateException("A verified account is required."));
        }

        DocumentReference proposalRef = proposals.document(proposalId);
        DocumentReference userRef = db.collection("users").document(ownerId);

        return db.runTransaction(transaction -> {

            if (!isCurrentOwner()) {
                throw new IllegalStateException("The user session has changed.");
            }

            DocumentSnapshot existing = transaction.get(proposalRef);

            if (existing.exists()) {

                if (ownerId.equals(existing.getString("authorId"))
                        && element.equals(existing.getString("element"))
                        && name.equals(existing.getString("name"))
                        && explanation.equals(
                        existing.getString("explanation"))) {

                    return proposalId;
                }

                throw new IllegalStateException("This proposal ID is already in use.");
            }

            DocumentSnapshot user = transaction.get(userRef);

            String username = user.getString("username");

            if (username == null || username.trim().isEmpty()) {
                throw new IllegalStateException("User profile is unavailable.");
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

    @Override
    public Task<ReviewResult> review(
            CategoryProposal proposal,
            ProposalStatus decision,
            String response,
            String alternative) {

        if (!isCurrentOwner()) {
            return Tasks.forException(
                    new IllegalStateException("A verified account is required."));
        }

        if (decision != ProposalStatus.ACCEPTED) {
            return saveDecision(proposal, decision, response, alternative, null);
        }

        return categories.get(Source.SERVER).onSuccessTask(snapshot -> {
                    Set<String> existingIds = new HashSet<>();
                    for (DocumentSnapshot document : snapshot.getDocuments()) {

                        existingIds.add(document.getId());
                        if (document.contains("archivedAt")) {
                            continue;
                        }
                        String existingName = document.getString("name");

                        if (existingName != null && existingName.trim()
                                .equalsIgnoreCase(proposal.getName().trim())) {

                            return Tasks.forResult(ReviewResult.CATEGORY_EXISTS);
                        }
                    }

                    String categoryId = generateCategoryId(proposal.getName(), existingIds);

                    return saveDecision(proposal, decision, response, alternative, categoryId);
                });
    }

    private String generateCategoryId(String name, Set<String> existingIds) {
        String normalized = name.trim().toLowerCase(Locale.ROOT);

        String encoded = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(normalized.getBytes(StandardCharsets.UTF_8));

        String baseId = "proposal_" + encoded;

        String categoryId = baseId;

        int suffix = 1;

        while (existingIds.contains(categoryId)) {
            categoryId = baseId + "_" + suffix;
            suffix++;
        }

        return categoryId;
    }

    private Task<ReviewResult> saveDecision(
            CategoryProposal proposal,
            ProposalStatus decision,
            String response,
            String alternative,
            String categoryId) {

        DocumentReference proposalRef = proposals.document(proposal.getId());

        return db.runTransaction(transaction -> {

            if (!isCurrentOwner()) {
                throw new IllegalStateException("The user session has changed.");
            }
            DocumentSnapshot snapshot = transaction.get(proposalRef);

            if (!snapshot.exists()) {
                throw new IllegalStateException("Proposal does not exist.");
            }

            CategoryProposal current = readProposal(snapshot);

            if (!current.isPending()) {
                return ReviewResult.ALREADY_REVIEWED;
            }

            if (!current.getName().equals(proposal.getName())) {
                throw new IllegalStateException("Proposal data has changed.");
            }
            DocumentReference categoryRef = null;

            if (decision == ProposalStatus.ACCEPTED) {
                if (categoryId == null || categoryId.isEmpty()) {
                    throw new IllegalArgumentException("Category ID is required.");
                }
                categoryRef = categories.document(categoryId);
                DocumentSnapshot category = transaction.get(categoryRef);

                if (category.exists()) {
                    return ReviewResult.CATEGORY_EXISTS;
                }
            }
            Map<String, Object> changes = new HashMap<>();

            changes.put("status", decision.name());

            changes.put("reviewedBy", ownerId);

            changes.put("reviewedAt", FieldValue.serverTimestamp());

            changes.put("response", response);
            changes.put("alternative", alternative);

            if (decision == ProposalStatus.ACCEPTED) {
                Map<String, Object> categoryData = new HashMap<>();
                categoryData.put("id", categoryId);
                categoryData.put("name", current.getName());

                categoryData.put("description", "");
                transaction.set(categoryRef, categoryData);
                changes.put("categoryId", categoryId);
            }

            transaction.update(proposalRef, changes);

            return ReviewResult.SUCCESS;
        });
    }

    private CategoryProposal readProposal(DocumentSnapshot document) {

        Date createdAt = document.getDate("createdAt");
        Date reviewedAt = document.getDate("reviewedAt");

        String status = document.getString("status");

        if (createdAt == null || status == null) {
            throw new IllegalArgumentException("Invalid proposal data.");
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
                reviewedAt == null ? null : reviewedAt.getTime(),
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