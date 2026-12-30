package com.siit.recipeapp.ui.comments;

import android.net.Uri;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.RecipeComment;

import java.text.DateFormat;
import java.util.List;

// S2 Prikazuje redove diskusije i akcije za svaku dubinu niti
final class CommentAdapter extends ListAdapter<CommentAdapter.Row, CommentAdapter.Holder> {
    // ===== Akcije i podaci reda =====

    interface Actions {
        void reply(RecipeComment comment);
        void toggleReplies(String commentId);
        void continueThread(String commentId);
        void edit(RecipeComment comment);
        void delete(RecipeComment comment);
        void reportComment(RecipeComment comment);
        void previewPhoto(RecipeComment comment, Uri photo);
    }

    static final class Row {
        final RecipeComment comment;
        final int depth;
        final List<Uri> photos;
        final int replyCount;
        final boolean repliesExpanded;
        final boolean canContinue;

        Row(RecipeComment comment, int depth, List<Uri> photos, int replyCount,
            boolean repliesExpanded, boolean canContinue) {
            this.comment = comment;
            this.depth = depth;
            this.photos = photos;
            this.replyCount = replyCount;
            this.repliesExpanded = repliesExpanded;
            this.canContinue = canContinue;
        }
    }

    // ===== Poredjenje redova =====

    private static final DiffUtil.ItemCallback<Row> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull Row before, @NonNull Row after) {
            return before.comment.id.equals(after.comment.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull Row before, @NonNull Row after) {
            RecipeComment oldComment = before.comment;
            RecipeComment newComment = after.comment;
            return before.depth == after.depth
                    && before.replyCount == after.replyCount
                    && before.repliesExpanded == after.repliesExpanded
                    && before.canContinue == after.canContinue
                    && oldComment.authorId.equals(newComment.authorId)
                    && oldComment.authorName.equals(newComment.authorName)
                    && oldComment.body.equals(newComment.body)
                    && oldComment.createdAt.equals(newComment.createdAt)
                    && oldComment.photoIds.equals(newComment.photoIds)
                    && before.photos.equals(after.photos);
        }
    };

    private final DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
    private final String ownerId;
    private final Actions actions;

    CommentAdapter(String ownerId, Actions actions) {
        super(DIFF);
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
        this.ownerId = ownerId;
        this.actions = actions;
    }

    // ===== Povezivanje reda =====

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recipe_comment, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Row row = getItem(position);
        RecipeComment comment = row.comment;
        holder.author.setText(comment.authorName);
        holder.date.setText(format.format(comment.createdAt));
        holder.body.setText(comment.body);
        CommentPhotoStrip.show(holder.photoScroll, holder.photoStrip, row.photos, null,
                photo -> actions.previewPhoto(comment, photo));

        bindIndentation(holder, row.depth);

        boolean ownsComment = comment.authorId.equals(ownerId);
        holder.commentActions.setVisibility(ownsComment ? View.VISIBLE : View.GONE);
        holder.commentActions.setOnClickListener(ownsComment ? anchor -> showCommentActions(anchor, comment) : null);
        holder.reply.setOnClickListener(view -> actions.reply(comment));
        holder.report.setOnClickListener(view -> actions.reportComment(comment));
        bindReplies(holder.toggleReplies, row);
    }

    private void bindIndentation(Holder holder, int depth) {
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) holder.itemView.getLayoutParams();
        int indentation = Math.round(depth * 12 * holder.itemView.getResources().getDisplayMetrics().density);
        params.setMarginStart(indentation);
        holder.itemView.setLayoutParams(params);
    }

    // ===== Meni i odgovori =====

    private void showCommentActions(View anchor, RecipeComment comment) {
        PopupMenu menu = new PopupMenu(anchor.getContext(), anchor, Gravity.END);
        menu.inflate(R.menu.recipe_comment_actions);
        menu.setForceShowIcon(true);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.recipe_comment_edit) {
                actions.edit(comment);
                return true;
            }
            if (item.getItemId() == R.id.recipe_comment_delete) {
                actions.delete(comment);
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void bindReplies(MaterialButton button, Row row) {
        if (row.replyCount == 0) {
            button.setVisibility(View.GONE);
            button.setOnClickListener(null);
            return;
        }

        button.setVisibility(View.VISIBLE);
        if (row.canContinue) {
            button.setIconResource(R.drawable.ic_comment_continue_thread);
            button.setText(R.string.recipe_comment_continue_thread);
            button.setOnClickListener(view -> actions.continueThread(row.comment.id));
            return;
        }

        if (row.repliesExpanded) {
            button.setIconResource(R.drawable.ic_comment_hide_replies);
            button.setText(R.string.recipe_comment_hide_replies);
        } else {
            button.setIconResource(R.drawable.ic_comment_show_replies);
            button.setText(button.getResources().getQuantityString(
                    R.plurals.recipe_comment_show_replies, row.replyCount, row.replyCount));
        }
        button.setOnClickListener(view -> actions.toggleReplies(row.comment.id));
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView author;
        final TextView date;
        final TextView body;
        final View photoScroll;
        final LinearLayout photoStrip;
        final View reply;
        final View commentActions;
        final View report;
        final MaterialButton toggleReplies;

        Holder(View itemView) {
            super(itemView);
            author = itemView.findViewById(R.id.recipe_comment_author);
            date = itemView.findViewById(R.id.recipe_comment_date);
            body = itemView.findViewById(R.id.recipe_comment_body);
            photoScroll = itemView.findViewById(R.id.recipe_comment_photo_scroll);
            photoStrip = itemView.findViewById(R.id.recipe_comment_photos);
            reply = itemView.findViewById(R.id.recipe_comment_reply);
            commentActions = itemView.findViewById(R.id.recipe_comment_actions);
            report = itemView.findViewById(R.id.recipe_comment_report);
            toggleReplies = itemView.findViewById(R.id.recipe_comment_toggle_replies);
        }
    }
}
