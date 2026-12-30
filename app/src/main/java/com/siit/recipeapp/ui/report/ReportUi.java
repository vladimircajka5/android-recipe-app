package com.siit.recipeapp.ui.report;

import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.firebase.FirebaseApp;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseReportRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;
import com.siit.recipeapp.domain.report.ReportService;
import com.siit.recipeapp.ui.ReviewSummaryUi;
import com.siit.recipeapp.ui.comments.CommentPhotoLoader;

import java.text.DateFormat;
import java.util.Date;

// S2 Povezuje prikaz prijava i oznake za prijavljivanje fotografija
public final class ReportUi {
    private ReportUi() {}

    // ===== Pristup servisu =====

    @Nullable
    public static ReportService serviceIfConfigured(Context context) {
        return FirebaseApp.getApps(context).isEmpty() ? null : service(context);
    }

    static ReportService service(Context context) {
        return new ReportService(new FirebaseReportRepository(UserDataSession.currentOwnerId(context)));
    }

    // ===== Prikaz kartice i detalja =====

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
            case RECIPE:
                return R.string.report_type_recipe;
            case COMMENT:
                return R.string.report_type_comment;
            default:
                return R.string.report_type_photo;
        }
    }

    static String date(Date date) {
        return date == null ? "" : DateFormat.getDateTimeInstance().format(date);
    }

    // ===== Fotografije =====

    public static void bindPhotoReportFlag(MainActivity activity, View flag, @Nullable String targetId) {
        flag.setVisibility(targetId == null ? View.GONE : View.VISIBLE);
        flag.setOnClickListener(targetId == null ? null : view ->
                activity.openProtectedFragment(ReportFormFragment.newForTarget(targetId)));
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
