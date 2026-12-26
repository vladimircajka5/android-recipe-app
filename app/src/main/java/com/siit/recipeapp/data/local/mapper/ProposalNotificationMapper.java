package com.siit.recipeapp.data.local.mapper;

import android.content.Context;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.model.proposal.CategoryProposal;

public final class ProposalNotificationMapper {

    private ProposalNotificationMapper() {
    }

    public static AppNotification forAdministrator(
            Context context,
            String adminId,
            CategoryProposal proposal) {

        String title = context.getString(
                R.string.notification_proposal_new_title);

        String message = context.getString(
                R.string.notification_proposal_new_message,
                proposal.getAuthorUsername(),
                proposal.getName(),
                proposal.getElement());

        return new AppNotification(
                "proposal_new_" + proposal.getId(),
                adminId,
                NotificationType.CATEGORY_PROPOSAL,
                title,
                message,
                proposal.getId(),
                proposal.getCreatedAt(),
                null,
                true
        );
    }

    public static AppNotification forAuthor(
            Context context,
            CategoryProposal proposal) {

        if (proposal.isPending()
                || proposal.getReviewedAt() == null) {

            throw new IllegalArgumentException(
                    "Proposal has not been reviewed.");
        }

        String title;
        String message;

        switch (proposal.getStatus()) {

            case ACCEPTED:

                title = context.getString(
                        R.string.notification_proposal_accepted_title);

                message = context.getString(
                        R.string.notification_proposal_accepted_message,
                        proposal.getName());

                break;

            case REJECTED:

                title = context.getString(
                        R.string.notification_proposal_rejected_title);

                message = context.getString(
                        R.string.notification_proposal_rejected_message,
                        proposal.getName());

                break;

            case ALTERNATIVE:

                title = context.getString(
                        R.string.notification_proposal_alternative_title);

                message = context.getString(
                        R.string.notification_proposal_alternative_message,
                        proposal.getAlternative(),
                        proposal.getName());

                break;

            default:

                throw new IllegalArgumentException(
                        "Unsupported proposal status.");
        }

        if (!proposal.getResponse().isEmpty()) {

            message += "\n\n" + context.getString(
                    R.string.notification_proposal_response,
                    proposal.getResponse());
        }

        return new AppNotification(
                "proposal_decision_" + proposal.getId(),
                proposal.getAuthorId(),
                NotificationType.CATEGORY_PROPOSAL,
                title,
                message,
                proposal.getId(),
                proposal.getReviewedAt(),
                null,
                false
        );
    }
}