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

    public static void bindDetails(View view, CategoryProposal proposal, String ownerId) {
        bindSummary(view, proposal, ownerId);

        Context context = view.getContext();
        TextView category = view.findViewById(R.id.tv_proposal_category);
        TextView ingredient = view.findViewById(R.id.tv_proposal_ingredient);
        TextView meta = view.findViewById(R.id.tv_proposal_meta);
        category.setMaxLines(Integer.MAX_VALUE);
        category.setEllipsize(null);

        ingredient.setMaxLines(Integer.MAX_VALUE);
        ingredient.setEllipsize(null);

        String author = proposal.isOwnedBy(ownerId) ? context.getString(R.string.proposal_you) : proposal.getAuthorUsername();

        meta.setText(context.getString(
                R.string.proposal_card_meta,
                author,
                formatDate(proposal.getCreatedAt())));

        bindOptionalSection(
                view,
                R.id.layout_proposal_explanation,
                R.id.tv_proposal_explanation,
                proposal.getExplanation());

        View result = view.findViewById(R.id.layout_proposal_result);

        if (proposal.isPending() || proposal.getReviewedAt() == null) {

            result.setVisibility(View.GONE);
            return;
        }

        result.setVisibility(View.VISIBLE);

        TextView reviewedDate = view.findViewById(R.id.tv_proposal_reviewed_date);

        reviewedDate.setText(context.getString(
                R.string.proposal_reviewed_date,
                formatDate(proposal.getReviewedAt())));

        bindOptionalSection(
                view,
                R.id.layout_proposal_alternative_result,
                R.id.tv_proposal_alternative_result,
                proposal.getAlternative());

        bindOptionalSection(
                view,
                R.id.layout_proposal_response_result,
                R.id.tv_proposal_response_result,
                proposal.getResponse());
    }

    private static void bindOptionalSection(View view, int layoutId, int textId, String value) {
        View section = view.findViewById(layoutId);
        TextView text = view.findViewById(textId);

        boolean available = value != null && !value.trim().isEmpty();

        section.setVisibility(available ? View.VISIBLE : View.GONE);

        text.setText(available ? value : "");
    }

    private static String formatDate(long timestamp) {

        return DateFormat.getDateTimeInstance(
                        DateFormat.MEDIUM,
                        DateFormat.SHORT)
                .format(new Date(timestamp));
    }
}