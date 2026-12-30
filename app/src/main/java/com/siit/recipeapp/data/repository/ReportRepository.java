package com.siit.recipeapp.data.repository;

import com.google.android.gms.tasks.Task;
import com.siit.recipeapp.data.model.report.ContentRemovalNotice;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ReportTarget;

import java.util.List;
import java.util.Set;

public interface ReportRepository {
    interface Observer<T> {
        void onData(T data);
        void onError(Exception error);
        default void onFromCache() {}
    }

    Runnable observeReports(boolean adminQueue, Observer<List<ContentReport>> observer);
    Runnable observeReport(String id, Observer<ContentReport> observer);
    Runnable observeRemovedRecipeIds(Observer<Set<String>> observer);
    Runnable observeTarget(String targetId, Observer<ReportTarget> observer);
    Runnable observeRemovedRecipePhotos(String recipeId, Observer<Set<String>> observer);
    Task<String> submit(String targetId, String reason);
    Task<Void> withdraw(String id);
    Task<Void> decide(String id, ContentReport.Status status, String reason);
    Task<Void> removeContent(String id);
    Task<Void> setNotificationRead(String id, boolean read);
    Runnable observeRemovalNotices(Observer<List<ContentRemovalNotice>> observer);
    Task<Void> setRemovalNoticeRead(String id, boolean read);
}
