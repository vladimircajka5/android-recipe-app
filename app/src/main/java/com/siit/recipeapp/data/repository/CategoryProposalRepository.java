package com.siit.recipeapp.data.repository;

import com.google.android.gms.tasks.Task;
import com.siit.recipeapp.data.model.proposal.CategoryProposal;
import com.siit.recipeapp.data.model.proposal.ProposalStatus;

import java.util.List;

public interface CategoryProposalRepository {

    enum ReviewResult {
        SUCCESS,
        ALREADY_REVIEWED,
        CATEGORY_EXISTS
    }

    interface Observer<T> {
        void onData(T data);
        void onError(Exception error);
    }

    Runnable observeProposals(boolean adminQueue, Observer<List<CategoryProposal>> observer);

    Task<String> submit(
            String proposalId,
            String element,
            String name,
            String explanation);

    Task<ReviewResult> review(
            CategoryProposal proposal,
            ProposalStatus decision,
            String response,
            String alternative);
}