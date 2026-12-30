package com.siit.recipeapp.ui.comments;

import android.app.Dialog;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.RecipeComment;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseCommentRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// S2 Uredjuje tekst i priloge komentara ili odgovora
public final class CommentEditorDialogFragment extends DialogFragment {
    private static final String TAG = "recipe_feedback";
    private static final String RECIPE_ID = "recipeId";
    private static final String COMMENT_ID = "commentId";
    static final String PARENT_ID = "parentId";
    static final String REPLY_POSTED = "recipe_comment_reply_posted";
    private static final String BODY = "body";
    private static final String EDITING = "editing";
    private static final String SELECTED_PHOTOS = "selectedPhotos";
    private static final String PHOTO_IDS = "sharedPhotoIds";

    private final ArrayList<Uri> selectedPhotos = new ArrayList<>();
    private CommentViewModel saveModel;
    private String ownerId;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhotos = registerForActivityResult(
            new ActivityResultContracts.PickMultipleVisualMedia(SupabaseCommentPhotos.MAX_PHOTOS),
            this::onPhotosPicked);

    static void showComment(FragmentManager manager, String recipeId, RecipeComment comment, boolean editing) {
        if (manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) {
            return;
        }

        Bundle args = new Bundle();
        args.putString(RECIPE_ID, recipeId);
        args.putString(COMMENT_ID, editing ? comment.id : UUID.randomUUID().toString());
        args.putString(PARENT_ID, editing || comment == null ? "" : comment.id);
        args.putString(BODY, editing ? comment.body : "");
        args.putBoolean(EDITING, editing);
        args.putStringArrayList(PHOTO_IDS, editing ? new ArrayList<>(comment.photoIds) : new ArrayList<>());
        CommentEditorDialogFragment editor = new CommentEditorDialogFragment();
        editor.setArguments(args);
        editor.showNow(manager, TAG);
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        saveModel = new ViewModelProvider(this).get(CommentViewModel.class);
        ownerId = UserDataSession.currentOwnerId(requireContext());
        Bundle args = requireArguments();
        if (state != null) {
            ArrayList<Uri> restored = state.getParcelableArrayList(SELECTED_PHOTOS, Uri.class);
            if (restored != null) {
                selectedPhotos.addAll(restored);
            }
        } else if (ownerId != null && args.getBoolean(EDITING)) {
            ArrayList<String> photoIds = args.getStringArrayList(PHOTO_IDS);
            if (photoIds != null) {
                selectedPhotos.addAll(SupabaseCommentPhotos.downloadUris(ownerId, args.getString(RECIPE_ID),
                        args.getString(COMMENT_ID), photoIds));
            }
        }
        saveModel.status().observe(this, status -> {
            Dialog dialog = getDialog();
            if (dialog != null && dialog.isShowing()) {
                renderStatus((AlertDialog) dialog, status);
            }
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        state.putParcelableArrayList(SELECTED_PHOTOS, selectedPhotos);
        super.onSaveInstanceState(state);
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
        boolean photoStorageAvailable = SupabaseCommentPhotos.isConfigured();
        dialog.findViewById(R.id.recipe_comment_photo_storage_notice)
                .setVisibility(photoStorageAvailable ? View.GONE : View.VISIBLE);
        View attachPhotos = dialog.findViewById(R.id.recipe_comment_attach_photo);
        attachPhotos.setVisibility(photoStorageAvailable ? View.VISIBLE : View.GONE);
        attachPhotos.setOnClickListener(view ->
                pickPhotos.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        renderPhotos(dialog);
        renderStatus(dialog, saveModel.status().getValue());
    }

    // ===== Validacija i cuvanje teksta =====

    private void submit(AlertDialog dialog) {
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
        if (ownerId == null || !ownerId.equals(UserDataSession.currentOwnerId(requireContext()))) {
            field.setError(getString(R.string.recipe_discussion_sign_in));
            return;
        }

        Bundle args = requireArguments();
        field.setError(null);
        ArrayList<String> photoIds = args.getStringArrayList(PHOTO_IDS);
        saveModel.saveComment(args.getString(RECIPE_ID), ownerId, args.getString(COMMENT_ID),
                args.getString(PARENT_ID, ""), body, args.getBoolean(EDITING), selectedPhotos,
                photoIds == null ? List.of() : photoIds);
    }

    // ===== Izbor i prikaz fotografija =====

    private void onPhotosPicked(List<Uri> selected) {
        for (Uri uri : selected) {
            if (selectedPhotos.size() == SupabaseCommentPhotos.MAX_PHOTOS) {
                break;
            }
            if (!selectedPhotos.contains(uri)) {
                selectedPhotos.add(uri);
            }
        }
        Dialog dialog = getDialog();
        if (dialog != null && dialog.isShowing()) {
            renderPhotos((AlertDialog) dialog);
        }
    }

    private void renderPhotos(AlertDialog dialog) {
        View scroll = dialog.findViewById(R.id.recipe_comment_draft_scroll);
        LinearLayout strip = dialog.findViewById(R.id.recipe_comment_draft_photos);
        CommentPhotoStrip.show(scroll, strip, selectedPhotos, uri -> {
            selectedPhotos.remove(uri);
            renderPhotos(dialog);
        }, null);
        updatePhotoControls(dialog, saveModel.status().getValue() == CommentViewModel.Status.SAVING);
    }

    private void updatePhotoControls(AlertDialog dialog, boolean saving) {
        CommentPhotoStrip.setRemoveEnabled(dialog.findViewById(R.id.recipe_comment_draft_photos), !saving);
        dialog.findViewById(R.id.recipe_comment_attach_photo)
                .setEnabled(!saving && ownerId != null && selectedPhotos.size() < SupabaseCommentPhotos.MAX_PHOTOS);
    }

    // ===== Status cuvanja =====

    private void renderStatus(AlertDialog dialog, @Nullable CommentViewModel.Status status) {
        if (status == CommentViewModel.Status.SAVED) {
            String parentId = requireArguments().getString(PARENT_ID, "");
            if (!parentId.isEmpty()) {
                Bundle result = new Bundle();
                result.putString(PARENT_ID, parentId);
                getParentFragmentManager().setFragmentResult(REPLY_POSTED, result);
            }
            dismissAllowingStateLoss();
            return;
        }
        boolean saving = status == CommentViewModel.Status.SAVING;
        setCancelable(!saving);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!saving);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!saving);
        dialog.findViewById(R.id.recipe_comment_text).setEnabled(!saving);
        updatePhotoControls(dialog, saving);

        TextInputLayout field = dialog.findViewById(R.id.recipe_comment_input);
        if (status == CommentViewModel.Status.COMMENT_FAILED) {
            field.setError(getString(R.string.recipe_comment_save_failed));
        } else if (status == CommentViewModel.Status.PHOTO_UPLOAD_FAILED) {
            field.setError(getString(R.string.recipe_comment_photo_upload_failed));
        } else if (status == CommentViewModel.Status.PHOTO_STORAGE_UNAVAILABLE) {
            field.setError(getString(R.string.recipe_comment_photo_storage_unavailable));
        }
    }
}
