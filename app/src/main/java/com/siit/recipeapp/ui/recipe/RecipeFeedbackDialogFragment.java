package com.siit.recipeapp.ui.recipe;

import android.app.Dialog;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;

public final class RecipeFeedbackDialogFragment extends DialogFragment {
    private static final String TAG = "recipe_feedback";

    static void showComment(FragmentManager manager) {
        if (manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) return;
        new RecipeFeedbackDialogFragment().showNow(manager, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle state) {
        return new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.recipe_comment_action)
                .setView(R.layout.dialog_recipe_comment)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_comment_post, null)
                .create();
    }

    @Override
    public void onStart() {
        super.onStart();
        AlertDialog dialog = (AlertDialog) requireDialog();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    }
}
