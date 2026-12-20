package com.siit.recipeapp.ui.report;

import android.content.Context;
import android.widget.ImageView;
import android.view.View;

import androidx.annotation.Nullable;

import com.google.firebase.FirebaseApp;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport.Status;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseReportRepository;
import com.siit.recipeapp.domain.service.ReportService;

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

    static void showImage(ImageView image, ReportTarget target) {
        int resource = "pancakes".equals(target.imageKey) ? R.drawable.recipe_sample_pancakes : 0;
        image.setVisibility(resource == 0 ? View.GONE : View.VISIBLE);
        if (resource != 0) image.setImageResource(resource);
    }
}
