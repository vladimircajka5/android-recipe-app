package com.siit.recipeapp.ui.report;

import android.content.Context;
import android.net.Uri;
import android.widget.ImageView;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;

import com.google.firebase.FirebaseApp;

import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport.Status;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseReportRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.comments.CommentPhotoLoader;

import java.text.DateFormat;
import java.util.Date;

public final class ReportUi {
    private ReportUi() {}

    @Nullable
    public static ReportService serviceIfConfigured(Context context) {
        return FirebaseApp.getApps(context).isEmpty() ? null : service(context);
    }

    static ReportService service(Context context) {
        return new ReportService(new FirebaseReportRepository(UserDataSession.currentOwnerId(context)));
    }

    static int statusLabel(Status status) {
        switch (status) {
            case NEW: return R.string.report_status_new;
            case ACCEPTED: return R.string.report_status_accepted;
            default: return R.string.report_status_rejected;
        }
    }

    static int typeLabel(ReportTarget.Type type) {
        switch (type) {
            case RECIPE: return R.string.report_type_recipe;
            case COMMENT: return R.string.report_type_comment;
            default: return R.string.report_type_photo;
        }
    }

    static String date(Date date) {
        return date == null ? "" : DateFormat.getDateTimeInstance().format(date);
    }

    public static void bindPhotoReport(MainActivity activity, View photo, @Nullable String targetId) {
        photo.setOnLongClickListener(targetId == null ? null : anchor -> {
            PopupMenu popup = new PopupMenu(activity, anchor);
            popup.getMenu().add(R.string.report_photo_action);
            popup.setOnMenuItemClickListener(item -> {
                activity.openProtectedFragment(ReportFormFragment.newForTarget(targetId));
                return true;
            });
            popup.show();
            return true;
        });
        photo.setLongClickable(targetId != null);
    }

    static void showImage(ImageView image, @Nullable ReportTarget target) {
        CommentPhotoLoader.clear(image);
        image.setVisibility(View.GONE);
        if (target == null) {
            return;
        }
        if (target.type == ReportTarget.Type.PHOTO) {
            Uri photo = SupabaseCommentPhotos.reportPhotoUri(target.imageKey);
            if (target.id.startsWith("recipe-photo~") && target.imageKey.startsWith("https://")) {
                photo = Uri.parse(target.imageKey);
            }
            if (photo != null) {
                image.setVisibility(View.VISIBLE);
                CommentPhotoLoader.load(image, photo);
            }
        }
    }
}
