package com.siit.recipeapp.data.model.proposal;

import org.junit.Test;

import static org.junit.Assert.*;

public class CategoryProposalTest {

    private CategoryProposal createProposal() {

        return CategoryProposal.pending(
                "proposal-1",
                "user-1",
                "testUser",
                "Oat milk",
                "Plant-based drinks",
                null,
                1000L
        );
    }

    @Test
    public void newProposalIsPending() {

        CategoryProposal proposal = createProposal();

        assertTrue(proposal.isPending());

        assertEquals(
                ProposalStatus.PENDING,
                proposal.getStatus());

        assertNull(proposal.getReviewedAt());

        assertTrue(proposal.getExplanation().isEmpty());
    }

    @Test
    public void proposalBelongsToAuthor() {

        CategoryProposal proposal = createProposal();

        assertTrue(proposal.isOwnedBy("user-1"));
        assertFalse(proposal.isOwnedBy("user-2"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyCategoryNameIsRejected() {

        CategoryProposal.pending(
                "proposal-1",
                "user-1",
                "testUser",
                "Oat milk",
                "   ",
                null,
                1000L
        );
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyIngredientIsRejected() {

        CategoryProposal.pending(
                "proposal-1",
                "user-1",
                "testUser",
                "",
                "Plant-based drinks",
                null,
                1000L
        );
    }

    @Test
    public void proposalCanBeAccepted() {

        CategoryProposal proposal = createProposal();

        CategoryProposal accepted = proposal.review(
                ProposalStatus.ACCEPTED,
                "admin-1",
                "Category approved.",
                null,
                2000L
        );

        assertEquals(
                ProposalStatus.ACCEPTED,
                accepted.getStatus());

        assertEquals("admin-1", accepted.getReviewedBy());

        assertFalse(accepted.isPending());

        assertTrue(proposal.isPending());
    }

    @Test
    public void proposalCanBeRejected() {

        CategoryProposal rejected = createProposal().review(
                ProposalStatus.REJECTED,
                "admin-1",
                "The category already exists.",
                null,
                2000L
        );

        assertEquals(
                ProposalStatus.REJECTED,
                rejected.getStatus());

        assertTrue(rejected.getStatus().isResolved());
    }

    @Test
    public void alternativeCategoryCanBeSuggested() {

        CategoryProposal reviewed = createProposal().review(
                ProposalStatus.ALTERNATIVE,
                "admin-1",
                "Use an existing category.",
                "Beverages",
                2000L
        );

        assertEquals("Beverages", reviewed.getAlternative());
    }

    @Test(expected = IllegalArgumentException.class)
    public void alternativeCategoryIsRequired() {

        createProposal().review(
                ProposalStatus.ALTERNATIVE,
                "admin-1",
                null,
                "",
                2000L
        );
    }

    @Test(expected = IllegalStateException.class)
    public void proposalCannotBeReviewedTwice() {

        CategoryProposal accepted = createProposal().review(
                ProposalStatus.ACCEPTED,
                "admin-1",
                null,
                null,
                2000L
        );

        accepted.review(
                ProposalStatus.REJECTED,
                "admin-2",
                null,
                null,
                3000L
        );
    }
}