package com.siit.recipeapp.data.model.proposal;

public enum ProposalStatus {

    PENDING,
    ACCEPTED,
    REJECTED,
    ALTERNATIVE;

    public boolean isResolved() {
        return this != PENDING;
    }
}