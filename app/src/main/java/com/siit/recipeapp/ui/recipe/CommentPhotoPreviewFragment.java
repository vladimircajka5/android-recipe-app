package com.siit.recipeapp.ui.recipe;

import android.app.Dialog;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.ui.report.ReportFormFragment;

public final class CommentPhotoPreviewFragment extends DialogFragment {
    private static final String TAG = "comment_photo_preview";
    private static final String ARG_URI = "photo_uri";
    private static final String ARG_TARGET = "target_id";

    static void show(FragmentManager manager, Uri uri, @Nullable String targetId) {
        if (manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) {
            return;
        }
        Bundle args = new Bundle();
        args.putParcelable(ARG_URI, uri);
        args.putString(ARG_TARGET, targetId);
        CommentPhotoPreviewFragment preview = new CommentPhotoPreviewFragment();
        preview.setArguments(args);
        preview.showNow(manager, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle state) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        View content = LayoutInflater.from(builder.getContext()).inflate(R.layout.item_recipe_reportable_photo, null);
        ImageView image = content.findViewById(R.id.recipe_reportable_photo_image);
        image.getLayoutParams().height = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(getString(R.string.recipe_comment_photo_description));
        Uri uri = requireArguments().getParcelable(ARG_URI, Uri.class);
        CommentPhotoLoader.load(image, uri);

        String targetId = requireArguments().getString(ARG_TARGET);
        if (targetId != null) {
            View flag = content.findViewById(R.id.recipe_reportable_photo_flag);
            flag.setVisibility(View.VISIBLE);
            flag.setOnClickListener(view -> {
                MainActivity activity = (MainActivity) requireActivity();
                dismiss();
                activity.openProtectedFragment(ReportFormFragment.newForTarget(targetId));
            });
        }
        return builder.setView(content).setNegativeButton(R.string.recipe_photo_preview_close, null).create();
    }

    @Override
    public void onDestroyView() {
        Dialog dialog = getDialog();
        if (dialog != null) {
            ImageView image = dialog.findViewById(R.id.recipe_reportable_photo_image);
            if (image != null) {
                CommentPhotoLoader.clear(image);
            }
        }
        super.onDestroyView();
    }
}
