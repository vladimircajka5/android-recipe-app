package com.siit.recipeapp.domain.service;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

import com.siit.recipeapp.data.model.proposal.CategoryProposal;
import com.siit.recipeapp.data.repository.CategoryProposalRepository;
import com.siit.recipeapp.data.model.proposal.ProposalStatus;

import java.util.List;
import java.util.Objects;

public final class CategoryProposalService {

    public static final int MAX_ELEMENT_LENGTH = 120;
    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_EXPLANATION_LENGTH = 1000;
    public static final int MAX_RESPONSE_LENGTH = 1000;

    private final CategoryProposalRepository repository;

    public CategoryProposalService(
            CategoryProposalRepository repository) {

        this.repository = Objects.requireNonNull(repository);
    }

    public Runnable observeMyProposals(
            CategoryProposalRepository.Observer
                    <List<CategoryProposal>> observer) {

        return repository.observeProposals(false, observer);
    }

    public Runnable observeAllProposals(CategoryProposalRepository.Observer<List<CategoryProposal>> observer) {
        return repository.observeProposals(true, observer);
    }

    public Task<String> submit(String proposalId, String element, String name, @Nullable String explanation) {

        try {

            String cleanId = validateId(proposalId);
            String cleanElement = validateRequiredText(element, "Ingredient", MAX_ELEMENT_LENGTH);
            String cleanName = validateRequiredText(name, "Category name", MAX_NAME_LENGTH);
            String cleanExplanation = explanation == null ? "" : explanation.trim();

            if (cleanExplanation.length() > MAX_EXPLANATION_LENGTH) {
                throw new IllegalArgumentException("Explanation is too long.");
            }

            return repository.submit(cleanId, cleanElement, cleanName, cleanExplanation);

        } catch (IllegalArgumentException exception) {
            return Tasks.forException(exception);
        }
    }

    public Task<CategoryProposalRepository.ReviewResult> review(
            CategoryProposal proposal,
            ProposalStatus decision,
            @Nullable String response,
            @Nullable String alternative) {

        try {
            if (proposal == null) {
                throw new IllegalArgumentException("Proposal is required.");
            }
            validateId(proposal.getId());

            if (!proposal.isPending()) {
                return Tasks.forResult(CategoryProposalRepository.ReviewResult.ALREADY_REVIEWED);
            }

            if (decision == null || !decision.isResolved()) {
                throw new IllegalArgumentException("Select a valid decision.");
            }

            String cleanResponse = response == null ? "" : response.trim();

            if (cleanResponse.length() > MAX_RESPONSE_LENGTH) {
                throw new IllegalArgumentException("Response is too long.");
            }
            String cleanAlternative = "";

            if (decision == ProposalStatus.ALTERNATIVE) {
                cleanAlternative = validateRequiredText(alternative, "Alternative category", MAX_NAME_LENGTH);
            }
            return repository.review(
                    proposal,
                    decision,
                    cleanResponse,
                    cleanAlternative);

        } catch (IllegalArgumentException exception) {
            return Tasks.forException(exception);
        }
    }

    private String validateId(String id) {

        if (id == null || !id.matches("[a-zA-Z0-9_-]{1,128}")) {
            throw new IllegalArgumentException(
                    "Invalid proposal ID.");
        }

        return id;
    }

    private String validateRequiredText(
            String value,
            String field,
            int maxLength) {

        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    field + " is required.");
        }

        String cleaned = value.trim();

        if (cleaned.length() > maxLength) {
            throw new IllegalArgumentException(
                    field + " is too long.");
        }

        return cleaned;
    }
}