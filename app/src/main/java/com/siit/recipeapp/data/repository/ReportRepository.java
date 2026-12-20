package com.siit.recipeapp.data.repository;

import com.google.android.gms.tasks.Task;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ReportTarget;

import java.util.List;

public interface ReportRepository {
    interface Observer<T> {
        void onData(T data);
        void onError(Exception error);
    }

    Runnable observeReports(boolean adminQueue, Observer<List<ContentReport>> observer);
    Runnable observeReport(String id, Observer<ContentReport> observer);
    Runnable observeTargets(Observer<List<ReportTarget>> observer);
    Task<String> submit(String targetId, String reason);
    Task<Void> withdraw(String id);
    Task<Void> decide(String id, ContentReport.Status status, String reason);
    Task<Void> removeContent(String id);
    Task<Void> setNotificationRead(String id, boolean read);
}
