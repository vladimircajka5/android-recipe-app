package com.siit.recipeapp.ui.notifications;

import android.app.Application;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.ReportRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseReportRepository;
import com.siit.recipeapp.domain.service.NotificationService;
import com.siit.recipeapp.domain.service.ReportService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class NotificationsViewModel extends AndroidViewModel {

    private static final String TAG = "NotificationsViewModel";

    public static final int ALL = 0;
    public static final int UNREAD = 1;
    public static final int READ = 2;

    private final String ownerId;
    private final ReportService reportService;

    private final ExecutorService executor =
            Executors.newSingleThreadExecutor();

    private final MutableLiveData<Integer> error =
            new MutableLiveData<>();

    private NotificationService notificationService;
    private LiveData<List<AppNotification>> notifications;

    private Runnable stopReportListener;
    private UserRole currentRole;

    public int statusFilter = ALL;
    public int typeFilter = 0;

    public NotificationsViewModel(@NonNull Application application) {

        super(application);
        ownerId = UserDataSession.currentOwnerId(application);

        if (ownerId == null) {
            throw new IllegalStateException("A verified account is required.");
        }

        reportService = new ReportService(
                new FirebaseReportRepository(ownerId));

        configureRole(UserRole.USER);
    }

    public void configureRole(UserRole role) {

        if (!activeUser() || currentRole == role) {
            return;
        }
        currentRole = role;
        notificationService =
                AppRepositories.createNotificationService(
                        AppRepositories.createNotificationRepository(
                                getApplication(),
                                ownerId,
                                role
                        )
                );

        notifications = notificationService.observeNotifications();
    }

    public LiveData<List<AppNotification>> observeNotifications() {
        return notifications;
    }

    public LiveData<Integer> observeError() {
        return error;
    }

    public void clearError() {
        error.setValue(null);
    }

    public boolean activeUser() {
        return ownerId.equals(UserDataSession.currentOwnerId(getApplication()));
    }

    public void startReportListener() {

        if (!activeUser() || stopReportListener != null) {
            return;
        }

        stopReportListener = reportService.observeReports(
                false,
                new ReportRepository.Observer<List<ContentReport>>() {

                    @Override
                    public void onData(List<ContentReport> reports) {

                        if (!activeUser()) {
                            return;
                        }

                        List<AppNotification> decisions = new ArrayList<>();

                        for (ContentReport report : reports) {

                            if (report.resolvedAt == null) {
                                continue;
                            }

                            decisions.add(createReportNotification(report));
                        }

                        saveReportNotifications(decisions);
                    }

                    @Override
                    public void onError(Exception exception) {

                        Log.w(TAG, "Could not load report notifications", exception);
                        if (activeUser()) {
                            error.postValue(R.string.report_load_failed);
                        }
                    }
                }
        );
    }

    public void stopReportListener() {
        if (stopReportListener != null) {
            stopReportListener.run();
            stopReportListener = null;
        }
    }

    private AppNotification createReportNotification(ContentReport report) {

        Application application = getApplication();

        int status = report.status == ContentReport.Status.ACCEPTED
                ? R.string.report_status_accepted
                : R.string.report_status_rejected;

        String message = application.getString(
                R.string.report_notification_message,
                report.target.title,
                application.getString(status));

        if (report.decisionReason != null && !report.decisionReason.trim().isEmpty()) {

            message += "\n" + report.decisionReason;
        }

        return new AppNotification(
                "report_" + report.id,
                ownerId,
                NotificationType.REPORT,
                application.getString(
                        R.string.report_notification_title),
                message,
                report.id,
                report.resolvedAt.getTime(),
                report.notificationReadAt == null
                        ? null
                        : report.notificationReadAt.getTime(),
                false
        );
    }

    private void saveReportNotifications(List<AppNotification> decisions) {

        NotificationService service = notificationService;

        executor.execute(() -> {

            try {
                if (activeUser()) {
                    service.replaceReportNotifications(decisions);
                }

            } catch (RuntimeException exception) {

                Log.e(TAG, "Could not save report notifications", exception);
                error.postValue(R.string.notification_save_error);
            }
        });
    }

    public void setRead(AppNotification notification, boolean read) {

        if (!activeUser() || !ownerId.equals(notification.getOwnerId())) {
            return;
        }

        if (notification.getType() == NotificationType.REPORT) {

            String reportId = notification.getReferenceId();

            if (reportId == null || reportId.trim().isEmpty()) {
                error.setValue(R.string.notification_update_error);
                return;
            }

            reportService.setNotificationRead(reportId, read)
                    .addOnFailureListener(exception -> {
                        Log.w(TAG, "Could not update report notification", exception);
                        if (activeUser()) {
                            error.setValue(R.string.notification_update_error);
                        }
                    });

            return;
        }

        NotificationService service = notificationService;

        executor.execute(() -> {

            try {
                if (!activeUser()) {
                    return;
                }

                boolean updated = read
                        ? service.markAsRead(notification.getId())
                        : service.markAsUnread(notification.getId());

                if (!updated) {
                    error.postValue(R.string.notification_update_error);
                }

            } catch (RuntimeException exception) {

                Log.e(TAG, "Could not update notification", exception);
                error.postValue(R.string.notification_update_error);
            }
        });
    }

    @Override
    protected void onCleared() {
        stopReportListener();
        executor.shutdown();
        super.onCleared();
    }
}