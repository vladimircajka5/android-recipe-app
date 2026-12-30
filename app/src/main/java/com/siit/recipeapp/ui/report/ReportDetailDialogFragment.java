package com.siit.recipeapp.ui.report;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ContentReport;
import com.siit.recipeapp.data.model.report.ContentReport.Status;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;
import com.siit.recipeapp.domain.report.ReportService;
import com.siit.recipeapp.ui.ReviewSummaryUi;

import java.util.Objects;

// S2 Prikazuje detalje prijave i dostupne moderatorske akcije
public final class ReportDetailDialogFragment extends DialogFragment {
    private static final String TAG = "report_details";
    private static final String ARG_REPORT_ID = "report_id";
    private static final String ARG_ADMIN = "admin";
    private ContentReport report;
    private boolean busy;
    private Runnable stopReport;
    private Runnable stopTarget;
    private String observedTargetId;
    private boolean targetAvailable;
    private ReportService service;

    private View content;

    static void showReport(FragmentManager manager, String reportId, boolean admin) {
        if (manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) {
            return;
        }
        ReportDetailDialogFragment fragment = new ReportDetailDialogFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_REPORT_ID, reportId);
        arguments.putBoolean(ARG_ADMIN, admin);
        fragment.setArguments(arguments);
        fragment.show(manager, TAG);
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        getChildFragmentManager().setFragmentResultListener(ReportActionDialogFragment.RESULT,
                this, (key, result) -> {
                    if (content != null) {
                        perform(content, result.getString(ReportActionDialogFragment.ACTION),
                                result.getString(ReportActionDialogFragment.REASON, ""));
                    }
                });
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle state) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext(), R.style.AppDialogTheme);
        content = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_report_detail, null);
        service = ReportUi.service(requireContext());
        report = null;
        ReviewSummaryUi.showFullText(text(content, R.id.review_summary_title));
        setupActions(content);
        renderActions(content);
        return builder.setTitle(R.string.report_detail_title)
                .setView(content)
                .setNegativeButton(R.string.report_close, null)
                .create();
    }

    @Override
    public void onStart() {
        super.onStart();
        View root = content;
        renderActions(root);
        stopReport = service.observeReport(requireArguments().getString(ARG_REPORT_ID),
                new ReportRepository.Observer<ContentReport>() {
                    @Override
                    public void onData(ContentReport result) {
                        if (content != root) {
                            return;
                        }
                        report = result;
                        observeAdminTarget(root, result != null && result.status == Status.ACCEPTED
                                ? result.target.id : null);
                        if (report == null) {
                            setNotice(root, R.string.report_unavailable);
                        } else {
                            bindReport(root, report);
                        }
                        renderActions(root);
                    }

                    @Override
                    public void onError(Exception error) {
                        if (content != root || busy) {
                            return;
                        }
                        report = null;
                        observeAdminTarget(root, null);
                        renderActions(root);
                        setNotice(root, R.string.report_load_failed);
                    }
                });
    }

    @Override
    public void onStop() {
        if (stopReport != null) {
            stopReport.run();
            stopReport = null;
        }
        stopObservingTarget();
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        if (content != null) {
            ReportUi.showImage(content.findViewById(R.id.report_detail_photo), null);
            content = null;
        }
        super.onDestroyView();
    }

    // ===== Dostupnost prijavljenog sadrzaja =====

    private void observeAdminTarget(View root, @Nullable String targetId) {
        if (!admin() || Objects.equals(observedTargetId, targetId)) {
            return;
        }
        stopObservingTarget();
        if (targetId == null) {
            return;
        }
        observedTargetId = targetId;
        stopTarget = service.observeTarget(targetId, new ReportRepository.Observer<ReportTarget>() {
            @Override
            public void onData(ReportTarget target) {
                updateAvailability(target != null);
            }

            @Override
            public void onError(Exception error) {
                updateAvailability(false);
            }

            private void updateAvailability(boolean available) {
                if (content == root && targetId.equals(observedTargetId)) {
                    targetAvailable = available;
                    renderActions(root);
                }
            }
        });
    }

    private void stopObservingTarget() {
        if (stopTarget != null) {
            stopTarget.run();
        }
        stopTarget = null;
        observedTargetId = null;
        targetAvailable = false;
    }

    // ===== Prikaz prijave =====

    private void bindReport(View root, ContentReport report) {
        root.findViewById(R.id.report_detail_notice).setVisibility(View.GONE);
        ReportUi.bindSummary(root, report, getString(ReportUi.typeLabel(report.target.type)));
        text(root, R.id.report_detail_content).setText(report.target.content);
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
            text(root, R.id.report_detail_resolved).setText(
                    getString(R.string.report_decision_date, ReportUi.date(report.resolvedAt)));
        }
    }

    // ===== Akcije nad prijavom =====

    private void setupActions(View root) {
        bindAction(root, R.id.report_withdraw, ReportActionDialogFragment.WITHDRAW);
        bindAction(root, R.id.report_accept, ReportActionDialogFragment.ACCEPT);
        bindAction(root, R.id.report_reject, ReportActionDialogFragment.REJECT);
        bindAction(root, R.id.report_remove, ReportActionDialogFragment.REMOVE);
    }

    private void bindAction(View root, int id, String action) {
        root.findViewById(id).setOnClickListener(view ->
                ReportActionDialogFragment.showAction(getChildFragmentManager(), action));
    }

    private void renderActions(View root) {
        root.findViewById(R.id.report_detail_body).setVisibility(report == null ? View.GONE : View.VISIBLE);
        boolean admin = admin();
        boolean open = report != null && report.status == Status.NEW;
        renderAction(root, R.id.report_withdraw, !admin && open);
        renderAction(root, R.id.report_accept, admin && open);
        renderAction(root, R.id.report_reject, admin && open);
        renderAction(root, R.id.report_remove,
                admin && report != null && report.status == Status.ACCEPTED && targetAvailable);
    }

    private void renderAction(View root, int id, boolean visible) {
        View button = root.findViewById(id);
        button.setVisibility(visible ? View.VISIBLE : View.GONE);
        button.setEnabled(!busy);
    }

    private void perform(View root, String action, String reason) {
        if (action == null || report == null || busy) {
            return;
        }
        String id = report.id;
        Task<Void> operation;
        switch (action) {
            case ReportActionDialogFragment.WITHDRAW:
                operation = service.withdraw(id);
                break;
            case ReportActionDialogFragment.ACCEPT:
                operation = service.decide(id, Status.ACCEPTED, "");
                break;
            case ReportActionDialogFragment.REJECT:
                operation = service.decide(id, Status.REJECTED, reason);
                break;
            case ReportActionDialogFragment.REMOVE:
                operation = service.removeContent(id);
                break;
            default:
                return;
        }
        busy = true;
        renderActions(root);
        operation.addOnCompleteListener(result -> {
            busy = false;
            if (content != root) {
                return;
            }
            renderActions(root);
            if (!result.isSuccessful()) {
                setNotice(root, R.string.report_action_failed);
            } else if (ReportActionDialogFragment.WITHDRAW.equals(action)) {
                dismissAllowingStateLoss();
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
}
