package com.siit.recipeapp.ui.report;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ContentReport.Status;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;

import java.util.ArrayList;
import java.util.List;

// S2 Prikazuje licne prijave i red za moderaciju
public final class ReportsFragment extends Fragment {
    private static final String ARG_ADMIN = "admin";
    private static final String STATE_FILTER = "filter";
    private static final String STATE_TAB = "type_tab";
    private static final List<ReportTarget.Type> TAB_TYPES = List.of(
            ReportTarget.Type.PHOTO, ReportTarget.Type.COMMENT, ReportTarget.Type.RECIPE);

    private int selectedFilter;
    private int selectedTab;
    private boolean loaded;
    private List<ContentReport> reports = List.of();
    private Runnable stopReports;
    private AlertDialog filterDialog;

    public ReportsFragment() {
        super(R.layout.fragment_reports);
    }

    public static ReportsFragment newInstance(boolean admin) {
        ReportsFragment fragment = new ReportsFragment();
        Bundle arguments = new Bundle();
        arguments.putBoolean(ARG_ADMIN, admin);
        fragment.setArguments(arguments);
        return fragment;
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) {
            selectedFilter = state.getInt(STATE_FILTER);
            selectedTab = state.getInt(STATE_TAB);
        }
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        boolean admin = requireArguments().getBoolean(ARG_ADMIN);
        RecyclerView list = root.findViewById(R.id.reports_list);
        ReportListAdapter adapter = new ReportListAdapter(report -> {
            if (isResumed()) {
                ReportDetailDialogFragment.showReport(getParentFragmentManager(), report.id, admin);
            }
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        setupToolbar(root, list, adapter, admin);
        setupTabs(root, list, adapter, admin);

        observeReports(root, adapter, admin);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_FILTER, selectedFilter);
        outState.putInt(STATE_TAB, selectedTab);
    }

    @Override
    public void onDestroyView() {
        if (filterDialog != null) {
            filterDialog.dismiss();
        }
        if (stopReports != null) {
            stopReports.run();
            stopReports = null;
        }
        reports = List.of();
        loaded = false;
        super.onDestroyView();
    }

    // ===== Pracenje prijava =====

    private void observeReports(View root, ReportListAdapter adapter, boolean admin) {
        TextView notice = root.findViewById(R.id.reports_notice);
        stopReports = ReportUi.service(requireContext()).observeReports(admin,
                new ReportRepository.Observer<List<ContentReport>>() {
                    @Override
                    public void onData(List<ContentReport> result) {
                        if (getView() == root) {
                            reports = result;
                            loaded = true;
                            notice.setVisibility(View.GONE);
                            showReports(root, adapter, admin);
                        }
                    }

                    @Override
                    public void onError(Exception error) {
                        if (getView() == root) {
                            reports = List.of();
                            loaded = false;
                            showReports(root, adapter, admin);
                            notice.setText(R.string.report_load_failed);
                            notice.setVisibility(View.VISIBLE);
                        }
                    }
                });
    }

    // ===== Traka, kartice i filteri =====

    private void setupToolbar(View root, RecyclerView list, ReportListAdapter adapter, boolean admin) {
        MaterialToolbar toolbar = root.findViewById(R.id.reports_toolbar);
        int filterOptions = admin ? R.array.report_admin_filters : R.array.report_user_filters;
        toolbar.setTitle(admin ? R.string.reports_admin_title : R.string.reports_my_title);
        toolbar.setSubtitle(getResources().getStringArray(filterOptions)[selectedFilter]);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        MenuItem filter = toolbar.getMenu().add(R.string.reports_filter_description);
        filter.setIcon(R.drawable.ic_filter);
        filter.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        filter.setOnMenuItemClickListener(item -> {
            if (filterDialog != null) {
                return true;
            }
            filterDialog = new MaterialAlertDialogBuilder(requireContext(), R.style.AppDialogTheme)
                    .setTitle(R.string.reports_filter_description)
                    .setSingleChoiceItems(filterOptions, selectedFilter, (dialog, which) -> {
                        selectedFilter = which;
                        toolbar.setSubtitle(getResources().getStringArray(filterOptions)[which]);
                        showReports(root, adapter, admin);
                        list.scrollToPosition(0);
                        dialog.dismiss();
                    })
                    .setNegativeButton(R.string.report_cancel, null)
                    .create();
            filterDialog.setOnDismissListener(dialog -> filterDialog = null);
            filterDialog.show();
            return true;
        });
    }

    private void setupTabs(View root, RecyclerView list, ReportListAdapter adapter, boolean admin) {
        TabLayout tabs = root.findViewById(R.id.reports_type_tabs);
        tabs.selectTab(tabs.getTabAt(selectedTab));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                selectedTab = tab.getPosition();
                showReports(root, adapter, admin);
                list.scrollToPosition(0);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                if (adapter.getItemCount() > 0) {
                    list.smoothScrollToPosition(0);
                }
            }
        });
    }

    private void showReports(View root, ReportListAdapter adapter, boolean admin) {
        ReportTarget.Type type = TAB_TYPES.get(selectedTab);
        List<ContentReport> visible = new ArrayList<>();
        for (ContentReport report : reports) {
            if (report.target.type == type && matchesStatus(report.status, admin)) {
                visible.add(report);
            }
        }
        adapter.submitList(visible);
        root.findViewById(R.id.reports_empty).setVisibility(loaded && visible.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean matchesStatus(Status status, boolean admin) {
        if (admin) {
            return (selectedFilter == 0) == (status == Status.NEW);
        }
        return selectedFilter == 0 || status.ordinal() == selectedFilter - 1;
    }
}
