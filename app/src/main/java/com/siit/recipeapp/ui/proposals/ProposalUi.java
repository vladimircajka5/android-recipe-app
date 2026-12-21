package com.siit.recipeapp.ui.proposals;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.proposal.CategoryProposal;
import com.siit.recipeapp.data.model.proposal.ProposalStatus;

import java.text.DateFormat;
import java.util.Date;

public final class ProposalUi {

    private ProposalUi() {
    }

    public static void bindSummary(
            View view,
            CategoryProposal proposal,
            String ownerId) {

        Context context = view.getContext();

        TextView status = view.findViewById(
                R.id.tv_proposal_status);

        TextView category = view.findViewById(
                R.id.tv_proposal_category);

        TextView ingredient = view.findViewById(
                R.id.tv_proposal_ingredient);

        TextView meta = view.findViewById(
                R.id.tv_proposal_meta);

        category.setText(proposal.getName());

        ingredient.setText(context.getString(
                R.string.proposal_card_ingredient,
                proposal.getElement()));

        String author = proposal.isOwnedBy(ownerId)
                ? context.getString(R.string.proposal_you)
                : proposal.getAuthorUsername();

        String date = DateFormat.getDateInstance(
                        DateFormat.MEDIUM)
                .format(new Date(proposal.getCreatedAt()));

        meta.setText(context.getString(
                R.string.proposal_card_meta,
                author,
                date));

        bindStatus(status, proposal.getStatus());
    }

    public static void bindStatus(
            TextView view,
            ProposalStatus status) {

        Context context = view.getContext();

        int textColor;
        int backgroundColor;

        switch (status) {

            case ACCEPTED:

                textColor = R.color.status_accepted;
                backgroundColor =
                        R.color.status_accepted_background;

                break;

            case REJECTED:

                textColor = R.color.status_rejected;
                backgroundColor =
                        R.color.status_rejected_background;

                break;

            case ALTERNATIVE:

                textColor = R.color.status_alternative;
                backgroundColor =
                        R.color.status_alternative_background;

                break;

            case PENDING:
            default:

                textColor = R.color.status_pending;
                backgroundColor =
                        R.color.status_pending_background;

                break;
        }

        view.setText(context.getResources()
                .getStringArray(R.array.proposal_statuses)
                [status.ordinal()]);

        view.setTextColor(
                ContextCompat.getColor(context, textColor));

        view.setBackgroundTintList(
                ColorStateList.valueOf(
                        ContextCompat.getColor(
                                context,
                                backgroundColor)));
    }
}