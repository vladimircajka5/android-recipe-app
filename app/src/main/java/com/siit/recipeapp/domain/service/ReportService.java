package com.siit.recipeapp.domain.service;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ReportService {
    private static final Logger LOGGER = Logger.getLogger(ReportService.class.getName());
    private final ReportRepository repository;

    public ReportService(ReportRepository repository) {
        this.repository = repository;
    }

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

    public Task<Void> setNotificationRead(String id, boolean read) {
        return repository.setNotificationRead(id, read);
    }

    public Runnable observeReports(boolean adminQueue, ReportRepository.Observer<List<ContentReport>> observer) {
        return repository.observeReports(adminQueue, observer);
    }

    public Runnable observeReport(String id, ReportRepository.Observer<ContentReport> observer) {
        return repository.observeReport(id, observer);
    }

    public Runnable observeTargets(ReportRepository.Observer<List<ReportTarget>> observer) {
        return repository.observeTargets(observer);
    }

    public Runnable observeRemovedRecipeIds(Consumer<Set<String>> onChanged) {
        return repository.observeTargets(new ReportRepository.Observer<List<ReportTarget>>() {
            @Override
            public void onData(List<ReportTarget> targets) {
                Set<String> removedRecipeIds = new HashSet<>();
                for (ReportTarget target : targets) {
                    if (target.type == ReportTarget.Type.RECIPE && target.removed) {
                        removedRecipeIds.add(target.id);
                    }
                }
                onChanged.accept(removedRecipeIds);
            }

            @Override
            public void onError(Exception error) {
                LOGGER.log(Level.WARNING, "Could not load removed recipes", error);
            }
        });
    }
}
