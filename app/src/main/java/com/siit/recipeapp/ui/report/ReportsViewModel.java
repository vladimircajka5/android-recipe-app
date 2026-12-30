package com.siit.recipeapp.ui.report;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ContentReport.Status;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;
import com.siit.recipeapp.domain.report.ReportService;

import java.util.ArrayList;
import java.util.List;

// S2 Prati prijave i cuva izabranu karticu i filter
public final class ReportsViewModel extends AndroidViewModel {
    static final String ARG_ADMIN = "admin";
    private static final String STATE_FILTER = "filter";
    private static final String STATE_TAB = "type_tab";
    private static final List<ReportTarget.Type> TAB_TYPES = List.of(
            ReportTarget.Type.PHOTO, ReportTarget.Type.COMMENT, ReportTarget.Type.RECIPE);
    private static final List<Status> USER_STATUS_FILTERS = List.of(Status.NEW, Status.ACCEPTED, Status.REJECTED);

    enum LoadStatus {
        LOADING, READY, ERROR
    }

    static final class State {
        final LoadStatus status;
        final List<ContentReport> reports;

        State(LoadStatus status, List<ContentReport> reports) {
            this.status = status;
            this.reports = reports;
        }
    }

    private final SavedStateHandle savedState;
    private final boolean admin;
    private final MutableLiveData<State> state = new MutableLiveData<>(new State(LoadStatus.LOADING, List.of()));
    private LoadStatus status = LoadStatus.LOADING;
    private List<ContentReport> reports = List.of();
    private Object observation;
    private Runnable stopReports;

    public ReportsViewModel(@NonNull Application application, @NonNull SavedStateHandle savedState) {
        super(application);
        this.savedState = savedState;
        admin = Boolean.TRUE.equals(savedState.get(ARG_ADMIN));
    }

    boolean isAdmin() {
        return admin;
    }

    LiveData<State> state() {
        return state;
    }

    // ===== Pracenje prijava =====

    void start() {
        if (observation != null) {
            return;
        }
        ReportService service = ReportUi.serviceIfConfigured(getApplication());
        if (service == null) {
            updateReports(LoadStatus.ERROR, List.of());
            return;
        }

        Object binding = new Object();
        observation = binding;
        stopReports = service.observeReports(admin, new ReportRepository.Observer<List<ContentReport>>() {
            @Override
            public void onData(List<ContentReport> result) {
                if (observation == binding) {
                    updateReports(LoadStatus.READY, result);
                }
            }

            @Override
            public void onError(Exception error) {
                if (observation == binding) {
                    updateReports(LoadStatus.ERROR, List.of());
                }
            }
        });
    }

    void stop() {
        observation = null;
        if (stopReports != null) {
            stopReports.run();
            stopReports = null;
        }
        updateReports(LoadStatus.LOADING, List.of());
    }

    @Override
    protected void onCleared() {
        stop();
        super.onCleared();
    }

    private void updateReports(LoadStatus status, List<ContentReport> reports) {
        this.status = status;
        this.reports = reports;
        publishState();
    }

    // ===== Izbor kartice i filtera =====

    int selectedTab() {
        return selection(STATE_TAB);
    }

    int selectedFilter() {
        return selection(STATE_FILTER);
    }

    void selectTab(int tab) {
        savedState.set(STATE_TAB, tab);
        publishState();
    }

    void selectFilter(int filter) {
        savedState.set(STATE_FILTER, filter);
        publishState();
    }

    private int selection(String key) {
        Integer selected = savedState.get(key);
        return selected == null ? 0 : selected;
    }

    private void publishState() {
        ReportTarget.Type type = TAB_TYPES.get(selectedTab());
        int filter = selectedFilter();
        List<ContentReport> visible = new ArrayList<>();
        for (ContentReport report : reports) {
            if (report.target.type == type && matchesStatus(report.status, filter)) {
                visible.add(report);
            }
        }
        state.setValue(new State(status, List.copyOf(visible)));
    }

    private boolean matchesStatus(Status status, int filter) {
        if (admin) {
            return (filter == 0) == (status == Status.NEW);
        }
        return filter == 0 || status == USER_STATUS_FILTERS.get(filter - 1);
    }
}
