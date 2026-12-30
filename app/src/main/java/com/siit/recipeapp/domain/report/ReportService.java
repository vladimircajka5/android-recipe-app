package com.siit.recipeapp.domain.report;

import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.siit.recipeapp.data.model.report.ContentRemovalNotice;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;

import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

// S2 Proverava i prosledjuje akcije nad prijavama
public final class ReportService {

    private static final String TAG = "ReportService";
    private final ReportRepository repository;

    public ReportService(ReportRepository repository) {
        this.repository = repository;
    }

    // ===== Akcije nad prijavom =====

    public Task<String> submit(String targetId, String reason) {
        reason = reason.trim();
        if (reason.isEmpty() || reason.length() > 1000) {
            return Tasks.forException(new IllegalArgumentException("Report reason must be 1–1000 characters."));
        }
        return repository.submit(targetId, reason);
    }

    public Task<Void> decide(String id, ContentReport.Status decision, String reason) {
        reason = reason.trim();
        if (decision == ContentReport.Status.NEW
                || (decision == ContentReport.Status.REJECTED && reason.isEmpty())
                || reason.length() > 1000) {
            return Tasks.forException(new IllegalArgumentException("Invalid report decision."));
        }
        return repository.decide(id, decision, reason);
    }

    public Task<Void> withdraw(String id) {
        return repository.withdraw(id);
    }

    public Task<Void> removeContent(String id) {
        return repository.removeContent(id);
    }

    // ===== Pracenje prijava i sadrzaja =====

    public Runnable observeReports(boolean adminQueue, ReportRepository.Observer<List<ContentReport>> observer) {
        return repository.observeReports(adminQueue, observer);
    }

    public Runnable observeReport(String id, ReportRepository.Observer<ContentReport> observer) {
        return repository.observeReport(id, observer);
    }

    public Runnable observeTarget(String targetId, ReportRepository.Observer<ReportTarget> observer) {
        return repository.observeTarget(targetId, observer);
    }

    // ===== Obavestenja =====

    public Task<Void> setNotificationRead(String id, boolean read) {
        return repository.setNotificationRead(id, read);
    }

    public Task<Void> setRemovalNoticeRead(String id, boolean read) {
        return repository.setRemovalNoticeRead(id, read);
    }

    public Runnable observeRemovalNotices(ReportRepository.Observer<List<ContentRemovalNotice>> observer) {
        return repository.observeRemovalNotices(observer);
    }

    // ===== Moderirani recepti i fotografije =====

    public Runnable observeRemovedRecipePhotos(String recipeId, BiConsumer<Set<String>, Boolean> onChanged) {
        return repository.observeRemovedRecipePhotos(recipeId, new ReportRepository.Observer<Set<String>>() {
            private Set<String> lastKnownRemoved = Set.of();

            @Override
            public void onData(Set<String> removed) {
                lastKnownRemoved = removed;
                onChanged.accept(removed, true);
            }

            @Override
            public void onError(Exception error) {
                Log.w(TAG, "Could not load removed recipe photos", error);
                onChanged.accept(lastKnownRemoved, false);
            }
        });
    }

    public Runnable observeRemovedRecipeIds(Consumer<Set<String>> onChanged) {
        return observeRemovedRecipeIds(onChanged, error -> Log.w(TAG, "Could not load removed recipes", error));
    }

    public Runnable observeRemovedRecipeIds(Consumer<Set<String>> onChanged, Consumer<Exception> onError) {
        return repository.observeRemovedRecipeIds(new ReportRepository.Observer<Set<String>>() {
            @Override
            public void onData(Set<String> ids) {
                onChanged.accept(ids);
            }

            @Override
            public void onError(Exception error) {
                onError.accept(error);
            }
        });
    }
}
