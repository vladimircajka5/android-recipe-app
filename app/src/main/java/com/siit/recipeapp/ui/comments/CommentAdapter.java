package com.siit.recipeapp.ui.comments;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.RecipeComment;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.List;

final class CommentAdapter extends RecyclerView.Adapter<CommentAdapter.Holder> {
    interface Actions {
        void reply(RecipeComment comment);
        void edit(RecipeComment comment);
        void delete(RecipeComment comment);
        void reportComment(RecipeComment comment);
        void previewPhoto(RecipeComment comment, Uri photo);
    }

    static final class Row {
        final RecipeComment comment;
        final int depth;
        final List<Uri> photos;

        Row(RecipeComment comment, int depth, List<Uri> photos) {
            this.comment = comment;
            this.depth = depth;
            this.photos = photos;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
    private final String ownerId;
    private final Actions actions;

    CommentAdapter(String ownerId, Actions actions) {
        this.ownerId = ownerId;
        this.actions = actions;
    }

    void show(List<Row> visibleRows) {
        rows.clear();
        rows.addAll(visibleRows);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recipe_comment, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Row row = rows.get(position);
        RecipeComment comment = row.comment;
        holder.author.setText(comment.authorName);
        holder.date.setText(format.format(comment.createdAt));
        holder.body.setText(comment.body);
        CommentPhotoStrip.show(holder.photoScroll, holder.photoStrip, row.photos, null,
                photo -> actions.previewPhoto(comment, photo));

        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) holder.itemView.getLayoutParams();
        int indentation = Math.round(Math.min(row.depth, 4) * 12 * holder.itemView.getResources().getDisplayMetrics().density);
        params.setMarginStart(indentation);
        holder.itemView.setLayoutParams(params);

        boolean ownsComment = comment.authorId.equals(ownerId);
        holder.edit.setVisibility(ownsComment ? View.VISIBLE : View.GONE);
        holder.delete.setVisibility(ownsComment ? View.VISIBLE : View.GONE);
        holder.reply.setOnClickListener(view -> actions.reply(comment));
        holder.edit.setOnClickListener(view -> actions.edit(comment));
        holder.delete.setOnClickListener(view -> actions.delete(comment));
        holder.report.setOnClickListener(view -> actions.reportComment(comment));
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView author;
        final TextView date;
        final TextView body;
        final View photoScroll;
        final LinearLayout photoStrip;
        final View reply;
        final View edit;
        final View delete;
        final View report;

        Holder(View itemView) {
            super(itemView);
            author = itemView.findViewById(R.id.recipe_comment_author);
            date = itemView.findViewById(R.id.recipe_comment_date);
            body = itemView.findViewById(R.id.recipe_comment_body);
            photoScroll = itemView.findViewById(R.id.recipe_comment_photo_scroll);
            photoStrip = itemView.findViewById(R.id.recipe_comment_photos);
            reply = itemView.findViewById(R.id.recipe_comment_reply);
            edit = itemView.findViewById(R.id.recipe_comment_edit);
            delete = itemView.findViewById(R.id.recipe_comment_delete);
            report = itemView.findViewById(R.id.recipe_comment_report);
        }
    }
}
