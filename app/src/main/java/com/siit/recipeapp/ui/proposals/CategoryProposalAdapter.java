package com.siit.recipeapp.ui.proposals;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.proposal.CategoryProposal;

import java.util.Objects;

public final class CategoryProposalAdapter extends
        ListAdapter<CategoryProposal,
                CategoryProposalAdapter.ProposalHolder> {

    public interface OnProposalClickListener {

        void onProposalClick(CategoryProposal proposal);
    }

    private final String ownerId;
    private final OnProposalClickListener listener;

    public CategoryProposalAdapter(
            String ownerId,
            OnProposalClickListener listener) {

        super(DIFF_CALLBACK);

        this.ownerId = ownerId;
        this.listener = listener;
    }

    private static final DiffUtil.ItemCallback<CategoryProposal>
            DIFF_CALLBACK =
            new DiffUtil.ItemCallback<CategoryProposal>() {

                @Override
                public boolean areItemsTheSame(
                        @NonNull CategoryProposal oldItem,
                        @NonNull CategoryProposal newItem) {

                    return oldItem.getId().equals(newItem.getId());
                }

                @Override
                public boolean areContentsTheSame(
                        @NonNull CategoryProposal oldItem,
                        @NonNull CategoryProposal newItem) {

                    return oldItem.getStatus() == newItem.getStatus()

                            && oldItem.getName().equals(
                            newItem.getName())

                            && oldItem.getElement().equals(
                            newItem.getElement())

                            && oldItem.getAuthorId().equals(
                            newItem.getAuthorId())

                            && oldItem.getAuthorUsername().equals(
                            newItem.getAuthorUsername())

                            && oldItem.getExplanation().equals(
                            newItem.getExplanation())

                            && oldItem.getResponse().equals(
                            newItem.getResponse())

                            && oldItem.getAlternative().equals(
                            newItem.getAlternative())

                            && oldItem.getCreatedAt()
                            == newItem.getCreatedAt()

                            && Objects.equals(
                            oldItem.getReviewedAt(),
                            newItem.getReviewedAt());
                }
            };

    @NonNull
    @Override
    public ProposalHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(
                        R.layout.item_category_proposal,
                        parent,
                        false);

        return new ProposalHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ProposalHolder holder,
            int position) {

        CategoryProposal proposal = getItem(position);

        ProposalUi.bindSummary(
                holder.itemView,
                proposal,
                ownerId);

        holder.itemView.setOnClickListener(
                view -> listener.onProposalClick(proposal));
    }

    static final class ProposalHolder
            extends RecyclerView.ViewHolder {

        ProposalHolder(@NonNull View itemView) {
            super(itemView);
        }
    }
}