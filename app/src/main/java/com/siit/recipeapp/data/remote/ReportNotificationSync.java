package com.siit.recipeapp.data.remote;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.model.report.ContentRemovalNotice;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.ReportRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseReportRepository;
import com.siit.recipeapp.domain.report.ReportService;
import com.siit.recipeapp.domain.service.NotificationService;
import com.siit.recipeapp.notifications.SystemNotificationHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

// S2 Sinhronizuje odluke i uklanjanja sadrzaja sa korisnikovim inboxom
public final class ReportNotificationSync {
    private static final String TAG = "ReportNotificationSync";
    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String ownerId;
    private Runnable stopDecisions;
    private Runnable stopRemovals;
    private volatile int session;

    public ReportNotificationSync(Context context) {
        this.context = context.getApplicationContext();
    }

    // ===== Korisnicka sesija =====

    public void refreshSession() {
        String owner = UserDataSession.currentOwnerId(context);
        if (owner == null || !owner.equals(ownerId)) {
            disconnect();
            ownerId = owner;
            SystemNotificationHelper.clearOtherOwnersReportNotifications(context, owner);
        }
        if (owner == null || (stopDecisions != null && stopRemovals != null)) {
            return;
        }

        ReportService reports = new ReportService(new FirebaseReportRepository(owner));
        NotificationService inbox = AppRepositories.createNotificationService(
                AppRepositories.createNotificationRepository(context, owner, UserRole.USER));
        if (stopDecisions == null) {
            stopDecisions = reports.observeReports(false, observeInbox(inbox, owner, NotificationType.REPORT,
                    report -> toDecisionNotification(owner, report)));
        }
        if (stopRemovals == null) {
            stopRemovals = reports.observeRemovalNotices(observeInbox(inbox, owner, NotificationType.CONTENT_REMOVAL,
                    notice -> toRemovalNotification(owner, notice)));
        }
    }

    public void disconnect() {
        session++;
        ownerId = null;
        if (stopDecisions != null) {
            stopDecisions.run();
            stopDecisions = null;
        }
        if (stopRemovals != null) {
            stopRemovals.run();
            stopRemovals = null;
        }
    }

    // ===== Prijem i cuvanje obavestenja =====

    private <T> ReportRepository.Observer<List<T>> observeInbox(NotificationService inbox, String owner,
                                                                 NotificationType type,
                                                                 Function<T, AppNotification> mapNotification) {
        int request = session;
        return new ReportRepository.Observer<List<T>>() {
            private boolean hasServerSnapshot;

            @Override
            public void onData(List<T> data) {
                if (!isActive(owner, request)) {
                    return;
                }
                // Prvi odgovor servera posle povezivanja popunjava istoriju sanduceta
                boolean alert = hasServerSnapshot;
                hasServerSnapshot = true;
                List<AppNotification> notifications = new ArrayList<>();
                for (T item : data) {
                    AppNotification notification = mapNotification.apply(item);
                    if (notification != null) {
                        notifications.add(notification);
                    }
                }
                saveNotifications(inbox, owner, request, type, notifications, alert);
            }

            @Override
            public void onFromCache() {
                hasServerSnapshot = false;
            }

            @Override
            public void onError(Exception error) {
                if (!isActive(owner, request)) {
                    return;
                }
                if (type == NotificationType.REPORT) {
                    stopDecisions = null;
                } else {
                    stopRemovals = null;
                }
                Log.w(TAG, "Could not observe " + type + " notifications", error);
            }
        };
    }

    private void saveNotifications(NotificationService inbox, String owner, int request, NotificationType type,
                                   List<AppNotification> notifications, boolean alert) {
        executor.execute(() -> {
            if (!isActive(owner, request)) {
                return;
            }
            try {
                List<AppNotification> added = inbox.syncModerationNotifications(type, notifications);
                if (alert && !added.isEmpty()) {
                    mainHandler.post(() -> {
                        if (isActive(owner, request)) {
                            for (AppNotification notification : added) {
                                if (!notification.isRead()) {
                                    SystemNotificationHelper.showReportNotification(context, notification);
                                }
                            }
                        }
                    });
                }
            } catch (RuntimeException error) {
                Log.e(TAG, "Could not save moderation notifications", error);
            }
        });
    }

    private boolean isActive(String owner, int request) {
        return request == session && owner.equals(UserDataSession.currentOwnerId(context));
    }

    // ===== Mapiranje obavestenja =====

    @Nullable
    private AppNotification toDecisionNotification(String owner, ContentReport report) {
        if (report.status == ContentReport.Status.NEW || report.resolvedAt == null) {
            return null;
        }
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

    private AppNotification toRemovalNotification(String owner, ContentRemovalNotice notice) {
        String recipeTitle = notice.recipeTitle;
        boolean hasRecipeTitle = recipeTitle != null && !recipeTitle.isBlank();
        String message;
        switch (notice.targetType) {
            case RECIPE:
                message = hasRecipeTitle ? context.getString(R.string.notification_recipe_removal_message, recipeTitle)
                        : context.getString(R.string.notification_recipe_removal_generic);
                break;
            case PHOTO:
                message = hasRecipeTitle ? context.getString(R.string.notification_recipe_photo_removal_message, recipeTitle)
                        : context.getString(R.string.notification_photo_removal_message);
                break;
            default:
                message = context.getString(R.string.notification_comment_removal_message);
                break;
        }

        return new AppNotification("content_removal_" + notice.reportId, owner, NotificationType.CONTENT_REMOVAL,
                context.getString(R.string.notification_content_removal_title), message, notice.reportId,
                notice.createdAt, notice.readAt, false);
    }
}
