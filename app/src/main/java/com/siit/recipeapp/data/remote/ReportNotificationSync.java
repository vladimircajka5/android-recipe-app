package com.siit.recipeapp.data.remote;

import android.content.Context;
import android.util.Log;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.ReportRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseReportRepository;
import com.siit.recipeapp.domain.service.NotificationService;
import com.siit.recipeapp.domain.service.ReportService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ReportNotificationSync {
    private static final String TAG = "ReportNotificationSync";
    private final Context context;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String ownerId;
    private Runnable stopListener;
    private volatile int session;

    public ReportNotificationSync(Context context) {
        this.context = context.getApplicationContext();
    }

    public void refreshSession() {
        String owner = UserDataSession.currentOwnerId(context);
        if (owner != null && owner.equals(ownerId) && stopListener != null) {
            return;
        }

        disconnect();
        int request = session;
        ownerId = owner;
        if (owner == null) {
            return;
        }

        ReportService reports = new ReportService(new FirebaseReportRepository(owner));
        NotificationService inbox = AppRepositories.createNotificationService(
                AppRepositories.createNotificationRepository(context, owner, UserRole.USER));
        stopListener = reports.observeReports(false, new ReportRepository.Observer<List<ContentReport>>() {
            @Override
            public void onData(List<ContentReport> data) {
                if (!isActive(owner, request)) {
                    return;
                }

                List<AppNotification> decisions = new ArrayList<>();
                for (ContentReport report : data) {
                    if (report.status != ContentReport.Status.NEW && report.resolvedAt != null) {
                        decisions.add(toNotification(owner, report));
                    }
                }
                saveDecisions(inbox, owner, request, decisions);
            }

            @Override
            public void onError(Exception error) {
                if (isActive(owner, request)) {
                    disconnect();
                    Log.w(TAG, "Could not observe report decisions", error);
                }
            }
        });
    }

    public void disconnect() {
        session++;
        if (stopListener != null) {
            stopListener.run();
            stopListener = null;
        }
    }

    private void saveDecisions(NotificationService inbox, String owner, int request,
                               List<AppNotification> decisions) {
        executor.execute(() -> {
            if (!isActive(owner, request)) {
                return;
            }
            try {
                inbox.replaceReportNotifications(decisions);
            } catch (RuntimeException error) {
                Log.e(TAG, "Could not save report decisions", error);
            }
        });
    }

    private boolean isActive(String owner, int request) {
        return request == session && owner.equals(UserDataSession.currentOwnerId(context));
    }

    private AppNotification toNotification(String owner, ContentReport report) {
        int status = report.status == ContentReport.Status.ACCEPTED
                ? R.string.report_status_accepted : R.string.report_status_rejected;
        String message = context.getString(R.string.report_notification_message,
                report.target.title, context.getString(status));
        if (report.decisionReason != null && !report.decisionReason.isBlank()) {
            message += "\n" + report.decisionReason;
        }

        return new AppNotification(
                "report_" + report.id, owner, NotificationType.REPORT,
                context.getString(R.string.report_notification_title), message, report.id,
                report.resolvedAt.getTime(),
                report.notificationReadAt == null ? null : report.notificationReadAt.getTime(), false);
    }
}
