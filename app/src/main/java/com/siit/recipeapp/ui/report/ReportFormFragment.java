package com.siit.recipeapp.ui.report;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;
import com.siit.recipeapp.domain.service.ReportService;

import java.util.List;

public final class ReportFormFragment extends Fragment {
    private static final String ARG_TARGET_ID = "target_id";

    private String selectedTargetId;
    private boolean submitting;
    private Runnable stopTargets;
    private ReportService service;

    public ReportFormFragment() {
        super(R.layout.fragment_report_form);
    }

    public static ReportFormFragment newForTarget(String targetId) {
        ReportFormFragment fragment = new ReportFormFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_TARGET_ID, targetId);
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        service = ReportUi.service(requireContext());
        selectedTargetId = null;
        String targetId = requireArguments().getString(ARG_TARGET_ID);
        MaterialToolbar toolbar = root.findViewById(R.id.report_form_toolbar);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        root.findViewById(R.id.report_cancel).setOnClickListener(view -> getParentFragmentManager().popBackStack());
        root.findViewById(R.id.report_submit).setEnabled(false);
        root.findViewById(R.id.report_submit).setOnClickListener(view -> confirmSubmission(root));
        setNotice(root, R.string.report_loading);
        getChildFragmentManager().setFragmentResultListener(ReportActionDialogFragment.RESULT,
                getViewLifecycleOwner(), (key, result) -> submit(root));
        stopTargets = service.observeTargets(new ReportRepository.Observer<List<ReportTarget>>() {
            @Override public void onData(List<ReportTarget> targets) {
                if (getView() == root) showTarget(root, targetId, targets);
            }

            @Override public void onError(Exception error) {
                if (getView() != root) return;
                bindTarget(root, null);
                setNotice(root, R.string.report_load_failed);
            }
        });
    }

    private void showTarget(View root, String targetId, List<ReportTarget> targets) {
        for (ReportTarget target : targets) {
            if (target.id.equals(targetId) && !target.removed) {
                bindTarget(root, target);
                return;
            }
        }
        bindTarget(root, null);
        setNotice(root, R.string.report_target_unavailable);
    }

    private void bindTarget(View root, ReportTarget target) {
        selectedTargetId = target == null ? null : target.id;
        root.findViewById(R.id.report_submit).setEnabled(target != null && !submitting);
        TextView title = root.findViewById(R.id.report_target_title);
        title.setText(target == null ? "" : target.title);
        title.setVisibility(target == null ? View.GONE : View.VISIBLE);
        ((TextView) root.findViewById(R.id.report_target_content)).setText(target == null ? "" : target.content);
        TextView type = root.findViewById(R.id.report_target_type);
        if (target != null) {
            type.setText(ReportUi.typeLabel(target.type));
            ReportUi.showImage(root.findViewById(R.id.report_target_photo), target);
            root.findViewById(R.id.report_form_notice).setVisibility(View.GONE);
        } else {
            type.setText("");
            root.findViewById(R.id.report_target_photo).setVisibility(View.GONE);
        }
    }

    private void confirmSubmission(View root) {
        if (selectedTargetId == null || submitting) return;
        String reason = reason(root);
        TextInputLayout layout = root.findViewById(R.id.report_reason_layout);
        if (reason.isEmpty() || reason.length() > 1000) {
            layout.setError(getString(reason.isEmpty() ? R.string.report_reason_required : R.string.report_reason_too_long));
            return;
        }
        layout.setError(null);
        ReportActionDialogFragment.showAction(getChildFragmentManager(), ReportActionDialogFragment.SUBMIT);
    }

    private void submit(View root) {
        if (selectedTargetId == null || submitting) return;
        submitting = true;
        root.findViewById(R.id.report_submit).setEnabled(false);
        service.submit(selectedTargetId, reason(root)).addOnSuccessListener(id -> {
            submitting = false;
            if (getView() != root || getParentFragmentManager().isStateSaved()) return;
            getParentFragmentManager().popBackStack();
            getParentFragmentManager().beginTransaction()
                    .setReorderingAllowed(true)
                    .replace(R.id.fragment_container, ReportDetailFragment.newInstance(id, false))
                    .addToBackStack(null)
                    .commit();
        }).addOnFailureListener(error -> {
            submitting = false;
            if (getView() != root) return;
            root.findViewById(R.id.report_submit).setEnabled(selectedTargetId != null);
            setNotice(root, R.string.report_action_failed);
        });
    }

    private String reason(View root) {
        TextInputEditText input = root.findViewById(R.id.report_reason);
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private void setNotice(View root, int label) {
        TextView notice = root.findViewById(R.id.report_form_notice);
        notice.setText(label);
        notice.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        if (stopTargets != null) stopTargets.run();
        stopTargets = null;
        super.onDestroyView();
    }
}
