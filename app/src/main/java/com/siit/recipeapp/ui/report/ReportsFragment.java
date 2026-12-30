package com.siit.recipeapp.ui.report;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.ui.report.ReportsViewModel.LoadStatus;

// S2 Prikazuje licne prijave i red za moderaciju
public final class ReportsFragment extends Fragment {
    private ReportsViewModel viewModel;
    private AlertDialog filterDialog;

    public ReportsFragment() {
        super(R.layout.fragment_reports);
    }

    public static ReportsFragment newInstance(boolean admin) {
        ReportsFragment fragment = new ReportsFragment();
        Bundle arguments = new Bundle();
        arguments.putBoolean(ReportsViewModel.ARG_ADMIN, admin);
        fragment.setArguments(arguments);
        return fragment;
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        viewModel = new ViewModelProvider(this).get(ReportsViewModel.class);
        boolean admin = viewModel.isAdmin();
        RecyclerView list = root.findViewById(R.id.reports_list);
        ReportListAdapter adapter = new ReportListAdapter(report -> {
            if (isResumed()) {
                ReportDetailDialogFragment.showReport(getParentFragmentManager(), report.id, admin);
            }
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        setupToolbar(root, list, admin);
        setupTabs(root, list, adapter);
        viewModel.state().observe(getViewLifecycleOwner(), result -> render(root, adapter, result));
        viewModel.start();
    }

    @Override
    public void onDestroyView() {
        if (filterDialog != null) {
            filterDialog.dismiss();
        }
        viewModel.stop();
        super.onDestroyView();
    }

    // ===== Traka, kartice i filteri =====

    private void setupToolbar(View root, RecyclerView list, boolean admin) {
        MaterialToolbar toolbar = root.findViewById(R.id.reports_toolbar);
        int filterOptions = admin ? R.array.report_admin_filters : R.array.report_user_filters;
        toolbar.setTitle(admin ? R.string.reports_admin_title : R.string.reports_my_title);
        toolbar.setSubtitle(getResources().getStringArray(filterOptions)[viewModel.selectedFilter()]);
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
                    .setSingleChoiceItems(filterOptions, viewModel.selectedFilter(), (dialog, which) -> {
                        toolbar.setSubtitle(getResources().getStringArray(filterOptions)[which]);
                        viewModel.selectFilter(which);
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

    private void setupTabs(View root, RecyclerView list, ReportListAdapter adapter) {
        TabLayout tabs = root.findViewById(R.id.reports_type_tabs);
        tabs.selectTab(tabs.getTabAt(viewModel.selectedTab()));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                viewModel.selectTab(tab.getPosition());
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

    // ===== Prikaz liste i statusa =====

    private void render(View root, ReportListAdapter adapter, ReportsViewModel.State state) {
        adapter.submitList(state.reports);
        boolean loaded = state.status == LoadStatus.READY;
        root.findViewById(R.id.reports_empty)
                .setVisibility(loaded && state.reports.isEmpty() ? View.VISIBLE : View.GONE);

        TextView notice = root.findViewById(R.id.reports_notice);
        if (loaded) {
            notice.setVisibility(View.GONE);
        } else {
            notice.setText(state.status == LoadStatus.ERROR ? R.string.report_load_failed : R.string.report_loading);
            notice.setVisibility(View.VISIBLE);
        }
    }
}
