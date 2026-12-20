package com.siit.recipeapp.ui.recipe;

import android.app.Dialog;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.RecipeComment;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseCommentRepository;

import java.util.UUID;

public final class RecipeFeedbackDialogFragment extends DialogFragment {
    private static final String TAG = "recipe_feedback";
    private static final String RECIPE_ID = "recipeId";
    private static final String COMMENT_ID = "commentId";
    private static final String PARENT_ID = "parentId";
    private static final String BODY = "body";
    private static final String EDITING = "editing";

    static void showComment(FragmentManager manager, String recipeId, RecipeComment comment, boolean editing) {
        if (manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) return;

        Bundle args = new Bundle();
        args.putString(RECIPE_ID, recipeId);
        args.putString(COMMENT_ID, editing ? comment.id : UUID.randomUUID().toString());
        args.putString(PARENT_ID, editing || comment == null ? "" : comment.id);
        args.putString(BODY, editing ? comment.body : "");
        args.putBoolean(EDITING, editing);
        RecipeFeedbackDialogFragment editor = new RecipeFeedbackDialogFragment();
        editor.setArguments(args);
        editor.showNow(manager, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle state) {
        Bundle args = requireArguments();
        boolean editing = args.getBoolean(EDITING);
        boolean replying = !args.getString(PARENT_ID, "").isEmpty();
        int title = editing ? R.string.recipe_comment_edit_title
                : replying ? R.string.recipe_comment_reply_title : R.string.recipe_comment_action;
        int positive = editing ? R.string.recipe_comment_save : R.string.recipe_comment_post;
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        View form = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_recipe_comment, null);
        TextInputEditText input = form.findViewById(R.id.recipe_comment_text);
        input.setText(args.getString(BODY, ""));
        return builder
                .setTitle(title)
                .setView(form)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(positive, null)
                .create();
    }

    @Override
    public void onStart() {
        super.onStart();
        AlertDialog dialog = (AlertDialog) requireDialog();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> submit(dialog));
    }

    private void submit(AlertDialog dialog) {
        Button button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        TextInputLayout field = dialog.findViewById(R.id.recipe_comment_input);
        TextInputEditText input = dialog.findViewById(R.id.recipe_comment_text);
        String body = input.getText() == null ? "" : input.getText().toString().trim();
        if (body.isEmpty()) {
            field.setError(getString(R.string.recipe_comment_required));
            return;
        }
        if (body.length() > FirebaseCommentRepository.MAX_BODY_LENGTH) {
            field.setError(getString(R.string.recipe_comment_too_long, FirebaseCommentRepository.MAX_BODY_LENGTH));
            return;
        }
        String ownerId = UserDataSession.currentOwnerId(requireContext());
        if (ownerId == null) {
            field.setError(getString(R.string.recipe_discussion_sign_in));
            return;
        }

        Bundle args = requireArguments();
        FirebaseCommentRepository repository = new FirebaseCommentRepository(args.getString(RECIPE_ID), ownerId);
        String id = args.getString(COMMENT_ID);
        field.setError(null);
        input.setEnabled(false);
        button.setEnabled(false);
        Task<Void> save = args.getBoolean(EDITING) ? repository.edit(id, body)
                : repository.post(id, args.getString(PARENT_ID, ""), body);
        save.addOnCompleteListener(task -> {
            if (!isAdded() || getDialog() != dialog || !dialog.isShowing()) return;
            if (task.isSuccessful()) {
                dismissAllowingStateLoss();
            } else {
                Log.w(TAG, "Could not save recipe comment", task.getException());
                input.setEnabled(true);
                button.setEnabled(true);
                field.setError(getString(R.string.recipe_comment_save_failed));
            }
        });
    }
}
