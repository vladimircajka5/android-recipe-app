package com.siit.recipeapp.ui.report;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ContentReport.Status;
import com.siit.recipeapp.data.repository.ReportRepository;
import com.siit.recipeapp.domain.service.ReportService;

import java.util.ArrayList;
import java.util.List;

public final class ReportsFragment extends Fragment {
    private static final String ARG_ADMIN = "admin";
    private static final String STATE_FILTER = "filter";
    private int selectedFilter;
    private List<ContentReport> reports = List.of();
    private Runnable stopReports;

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

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        boolean admin = requireArguments().getBoolean(ARG_ADMIN);
        selectedFilter = state == null ? 0 : state.getInt(STATE_FILTER);
        ReportService service = ReportUi.service(requireContext());
        MaterialToolbar toolbar = root.findViewById(R.id.reports_toolbar);
        toolbar.setTitle(admin ? R.string.reports_admin_title : R.string.reports_my_title);
        toolbar.setSubtitle(admin ? R.string.reports_admin_subtitle : R.string.reports_my_subtitle);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        RecyclerView list = root.findViewById(R.id.reports_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        ReportListAdapter adapter = new ReportListAdapter(report ->
                open(ReportDetailFragment.newInstance(report.id, admin)));
        list.setAdapter(adapter);

        Spinner filter = root.findViewById(R.id.reports_filter);
        ArrayAdapter<CharSequence> filters = ArrayAdapter.createFromResource(requireContext(),
                admin ? R.array.report_admin_filters : R.array.report_user_filters,
                android.R.layout.simple_spinner_item);
        filters.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        filter.setAdapter(filters);
        filter.setSelection(selectedFilter);
        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedFilter = position;
                showReports(root, adapter, admin);
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        TextView notice = root.findViewById(R.id.reports_notice);
        notice.setText(R.string.report_loading);
        stopReports = service.observeReports(admin, new ReportRepository.Observer<List<ContentReport>>() {
            @Override public void onData(List<ContentReport> result) {
                if (getView() != root) return;
                reports = result;
                notice.setVisibility(View.GONE);
                showReports(root, adapter, admin);
            }

            @Override public void onError(Exception error) {
                if (getView() != root) return;
                reports = List.of();
                showReports(root, adapter, admin);
                notice.setVisibility(View.VISIBLE);
                notice.setText(R.string.report_load_failed);
            }
        });
    }

    private void showReports(View root, ReportListAdapter adapter, boolean admin) {
        List<ContentReport> visible = new ArrayList<>();
        for (ContentReport report : reports) {
            if (admin ? (selectedFilter == 0) == (report.status == Status.NEW)
                    : selectedFilter == 0 || report.status.ordinal() == selectedFilter - 1) {
                visible.add(report);
            }
        }
        adapter.showReports(visible);
        root.findViewById(R.id.reports_empty).setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void open(Fragment fragment) {
        getParentFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, fragment)
                .addToBackStack(null)
                .commit();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_FILTER, selectedFilter);
    }

    @Override
    public void onDestroyView() {
        if (stopReports != null) stopReports.run();
        stopReports = null;
        reports = List.of();
        super.onDestroyView();
    }
}
