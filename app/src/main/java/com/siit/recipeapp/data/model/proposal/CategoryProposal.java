package com.siit.recipeapp.data.model.proposal;

import androidx.annotation.Nullable;

import java.util.Objects;

public final class CategoryProposal {

    private final String id;
    private final String authorId;
    private final String authorUsername;

    private final String element;
    private final String name;
    private final String explanation;

    private final ProposalStatus status;

    private final long createdAt;
    private final Long reviewedAt;

    private final String reviewedBy;
    private final String response;
    private final String alternative;

    public CategoryProposal(
            String id,
            String authorId,
            String authorUsername,
            String element,
            String name,
            @Nullable String explanation,
            ProposalStatus status,
            long createdAt,
            @Nullable Long reviewedAt,
            @Nullable String reviewedBy,
            @Nullable String response,
            @Nullable String alternative) {

        this.id = requireText(id, "Proposal ID");
        this.authorId = requireText(authorId, "Author ID");
        this.authorUsername = requireText(
                authorUsername, "Author username");

        this.element = requireText(element, "Ingredient");
        this.name = requireText(name, "Category name");

        this.explanation = optionalText(explanation);

        this.status = Objects.requireNonNull(status);

        if (createdAt <= 0) {
            throw new IllegalArgumentException(
                    "Invalid creation date.");
        }

        this.createdAt = createdAt;
        this.reviewedAt = reviewedAt;
        this.reviewedBy = optionalText(reviewedBy);
        this.response = optionalText(response);
        this.alternative = optionalText(alternative);

        validateDecision();
    }

    public static CategoryProposal pending(
            String id,
            String authorId,
            String authorUsername,
            String element,
            String name,
            @Nullable String explanation,
            long createdAt) {

        return new CategoryProposal(
                id,
                authorId,
                authorUsername,
                element,
                name,
                explanation,
                ProposalStatus.PENDING,
                createdAt,
                null,
                null,
                null,
                null
        );
    }

    public CategoryProposal review(
            ProposalStatus decision,
            String adminId,
            @Nullable String response,
            @Nullable String alternative,
            long reviewedAt) {

        if (!isPending()) {
            throw new IllegalStateException(
                    "This proposal has already been reviewed.");
        }

        if (decision == null || !decision.isResolved()) {
            throw new IllegalArgumentException(
                    "Select a valid decision.");
        }

        return new CategoryProposal(
                id,
                authorId,
                authorUsername,
                element,
                name,
                explanation,
                decision,
                createdAt,
                reviewedAt,
                adminId,
                response,
                alternative
        );
    }

    private void validateDecision() {

        if (status == ProposalStatus.PENDING) {

            if (reviewedAt != null
                    || !reviewedBy.isEmpty()
                    || !response.isEmpty()
                    || !alternative.isEmpty()) {

                throw new IllegalArgumentException(
                        "Pending proposals cannot contain a decision.");
            }

            return;
        }

        if (reviewedAt == null || reviewedAt < createdAt) {
            throw new IllegalArgumentException(
                    "Invalid review date.");
        }

        if (reviewedBy.isEmpty()) {
            throw new IllegalArgumentException(
                    "Administrator ID is required.");
        }

        if (status == ProposalStatus.ALTERNATIVE
                && alternative.isEmpty()) {

            throw new IllegalArgumentException(
                    "Alternative category is required.");
        }

        if (status != ProposalStatus.ALTERNATIVE
                && !alternative.isEmpty()) {

            throw new IllegalArgumentException(
                    "Alternative category is not applicable.");
        }
    }

    private static String requireText(
            String value,
            String field) {

        if (value == null || value.trim().isEmpty()) {

            throw new IllegalArgumentException(
                    field + " is required.");
        }

        return value.trim();
    }

    private static String optionalText(String value) {
        return value == null ? "" : value.trim();
    }

    public String getId() {
        return id;
    }

    public String getAuthorId() {
        return authorId;
    }

    public String getAuthorUsername() {
        return authorUsername;
    }

    public String getElement() {
        return element;
    }

    public String getName() {
        return name;
    }

    public String getExplanation() {
        return explanation;
    }

    public ProposalStatus getStatus() {
        return status;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    @Nullable
    public Long getReviewedAt() {
        return reviewedAt;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public String getResponse() {
        return response;
    }

    public String getAlternative() {
        return alternative;
    }

    public boolean isPending() {
        return status == ProposalStatus.PENDING;
    }

    public boolean isOwnedBy(String userId) {
        return authorId.equals(userId);
    }
}