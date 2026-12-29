package com.siit.recipeapp.ui.report;

import android.content.Context;
import android.net.Uri;
import android.widget.ImageView;
import android.widget.TextView;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;

import com.google.firebase.FirebaseApp;

import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseReportRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.ReviewSummaryUi;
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

    static void bindSummary(View root, ContentReport report, CharSequence subtitle) {
        TextView title = root.findViewById(R.id.review_summary_title);
        title.setText(report.target.title);
        TextView description = root.findViewById(R.id.review_summary_subtitle);
        description.setText(subtitle);
        TextView meta = root.findViewById(R.id.review_summary_meta);
        meta.setText(root.getContext().getString(R.string.review_summary_meta_format,
                report.reporterName, date(report.submittedAt)));

        TextView badge = root.findViewById(R.id.review_summary_status);
        switch (report.status) {
            case ACCEPTED:
                badge.setText(R.string.report_status_accepted);
                ReviewSummaryUi.tintStatus(badge, R.color.status_accepted, R.color.status_accepted_background);
                break;
            case REJECTED:
                badge.setText(R.string.report_status_rejected);
                ReviewSummaryUi.tintStatus(badge, R.color.status_rejected, R.color.status_rejected_background);
                break;
            case NEW:
                badge.setText(R.string.report_status_new);
                ReviewSummaryUi.tintStatus(badge, R.color.status_pending, R.color.status_pending_background);
                break;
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
        Uri photo = null;
        if (target != null && target.type == ReportTarget.Type.PHOTO && target.imageKey != null) {
            photo = target.id.startsWith("recipe-photo~") && target.imageKey.startsWith("https://")
                    ? Uri.parse(target.imageKey)
                    : SupabaseCommentPhotos.reportPhotoUri(target.imageKey);
        }
        image.setVisibility(photo == null ? View.GONE : View.VISIBLE);
        CommentPhotoLoader.load(image, photo);
    }
}
