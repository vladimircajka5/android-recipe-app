package com.siit.recipeapp.ui.report;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.gms.tasks.Task;
import com.google.android.material.appbar.MaterialToolbar;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ContentReport.Status;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;
import com.siit.recipeapp.domain.service.ReportService;

import java.util.List;

public final class ReportDetailFragment extends Fragment {
    private static final String ARG_REPORT_ID = "report_id";
    private static final String ARG_ADMIN = "admin";
    private ContentReport report;
    private boolean busy;
    private Runnable stopReport;
    private Runnable stopTargets;
    private ReportService service;

    public ReportDetailFragment() {
        super(R.layout.fragment_report_detail);
    }

    public static ReportDetailFragment newInstance(String reportId, boolean admin) {
        ReportDetailFragment fragment = new ReportDetailFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_REPORT_ID, reportId);
        arguments.putBoolean(ARG_ADMIN, admin);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        report = null;
        service = ReportUi.service(requireContext());
        MaterialToolbar toolbar = root.findViewById(R.id.report_detail_toolbar);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        setNotice(root, R.string.report_loading);
        bindActions(root);
        getChildFragmentManager().setFragmentResultListener(ReportActionDialogFragment.RESULT,
                getViewLifecycleOwner(), (key, result) -> perform(root,
                        result.getString(ReportActionDialogFragment.ACTION),
                        result.getString(ReportActionDialogFragment.REASON, "")));
        stopReport = service.observeReport(requireArguments().getString(ARG_REPORT_ID),
                new ReportRepository.Observer<ContentReport>() {
                    @Override public void onData(ContentReport result) {
                        if (getView() != root) return;
                        report = result;
                        if (report == null) {
                            setNotice(root, R.string.report_unavailable);
                        } else {
                            bindReport(root, report);
                        }
                        bindActions(root);
                    }

                    @Override public void onError(Exception error) {
                        if (getView() != root || busy) return;
                        report = null;
                        bindActions(root);
                        setNotice(root, R.string.report_load_failed);
                    }
                });
        if (admin()) {
            stopTargets = service.observeTargets(new ReportRepository.Observer<List<ReportTarget>>() {
                @Override public void onData(List<ReportTarget> targets) {
                    if (getView() != root) return;
                    currentTargets = targets;
                    bindActions(root);
                }

                @Override public void onError(Exception error) {
                    if (getView() != root) return;
                    currentTargets = List.of();
                    bindActions(root);
                }
            });
        }
    }

    private List<ReportTarget> currentTargets = List.of();

    private void bindReport(View root, ContentReport report) {
        root.findViewById(R.id.report_detail_notice).setVisibility(View.GONE);
        text(root, R.id.report_detail_title).setText(report.target.title);
        text(root, R.id.report_detail_type).setText(ReportUi.typeLabel(report.target.type));
        text(root, R.id.report_detail_content).setText(report.target.content);
        text(root, R.id.report_detail_status).setText(ReportUi.statusLabel(report.status));
        text(root, R.id.report_detail_reporter).setText(report.reporterName);
        text(root, R.id.report_detail_date).setText(ReportUi.date(report.submittedAt));
        text(root, R.id.report_detail_reason).setText(report.reason);
        ReportUi.showImage(root.findViewById(R.id.report_detail_photo), report.target);

        boolean decided = report.status != Status.NEW;
        root.findViewById(R.id.report_decision_section).setVisibility(decided ? View.VISIBLE : View.GONE);
        if (decided) {
            TextView reason = text(root, R.id.report_detail_decision);
            if (report.status == Status.ACCEPTED) {
                reason.setText(R.string.report_status_accepted);
            } else {
                reason.setText(report.decisionReason);
            }
            text(root, R.id.report_detail_resolved).setText(ReportUi.date(report.resolvedAt));
        }
    }

    private void bindActions(View root) {
        root.findViewById(R.id.report_detail_body).setVisibility(report == null ? View.GONE : View.VISIBLE);
        boolean open = report != null && report.status == Status.NEW;
        boolean targetAvailable = report != null && currentTargets.stream()
                .anyMatch(target -> target.id.equals(report.target.id) && !target.removed);
        bindAction(root, R.id.report_withdraw, !admin() && open, ReportActionDialogFragment.WITHDRAW);
        bindAction(root, R.id.report_accept, admin() && open, ReportActionDialogFragment.ACCEPT);
        bindAction(root, R.id.report_reject, admin() && open, ReportActionDialogFragment.REJECT);
        bindAction(root, R.id.report_remove,
                admin() && report != null && report.status == Status.ACCEPTED && targetAvailable,
                ReportActionDialogFragment.REMOVE);
    }

    private void bindAction(View root, int id, boolean visible, String action) {
        View button = root.findViewById(id);
        button.setVisibility(visible ? View.VISIBLE : View.GONE);
        button.setEnabled(!busy);
        button.setOnClickListener(view -> ReportActionDialogFragment.showAction(getChildFragmentManager(), action));
    }

    private void perform(View root, String action, String reason) {
        if (action == null || report == null || busy) return;
        String id = report.id;
        Task<Void> operation;
        switch (action) {
            case ReportActionDialogFragment.WITHDRAW: operation = service.withdraw(id); break;
            case ReportActionDialogFragment.ACCEPT: operation = service.decide(id, Status.ACCEPTED, ""); break;
            case ReportActionDialogFragment.REJECT: operation = service.decide(id, Status.REJECTED, reason); break;
            case ReportActionDialogFragment.REMOVE: operation = service.removeContent(id); break;
            default: return;
        }
        busy = true;
        bindActions(root);
        operation.addOnCompleteListener(result -> {
            busy = false;
            if (getView() != root) return;
            bindActions(root);
            if (!result.isSuccessful()) {
                setNotice(root, R.string.report_action_failed);
            } else if (ReportActionDialogFragment.WITHDRAW.equals(action)) {
                if (!getParentFragmentManager().isStateSaved()) getParentFragmentManager().popBackStack();
            }
        });
    }

    private boolean admin() {
        return requireArguments().getBoolean(ARG_ADMIN);
    }

    private void setNotice(View root, int label) {
        TextView notice = text(root, R.id.report_detail_notice);
        notice.setText(label);
        notice.setVisibility(View.VISIBLE);
    }

    private static TextView text(View root, int id) {
        return root.findViewById(id);
    }

    @Override
    public void onDestroyView() {
        if (stopReport != null) stopReport.run();
        if (stopTargets != null) stopTargets.run();
        stopReport = null;
        stopTargets = null;
        currentTargets = List.of();
        super.onDestroyView();
    }
}
