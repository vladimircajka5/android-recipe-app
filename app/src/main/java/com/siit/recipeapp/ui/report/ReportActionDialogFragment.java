package com.siit.recipeapp.ui.report;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;

// S2 Potvrdjuje akciju i cuva razlog odbijanja pri rotaciji
public final class ReportActionDialogFragment extends DialogFragment {
    static final String SUBMIT = "submit";
    static final String WITHDRAW = "withdraw";
    static final String ACCEPT = "accept";
    static final String REJECT = "reject";
    static final String REMOVE = "remove";
    static final String RESULT = "report_action_result";
    static final String ACTION = "action";
    static final String REASON = "reason";
    private static final String TAG = "report_action";
    private static final String ARG_ACTION = "action";
    private static final String STATE_REASON = "reason";
    private static final String STATE_ERROR = "reason_error";
    private TextInputEditText rejectionReason;
    private TextInputLayout reasonLayout;

    static void showAction(FragmentManager manager, String action) {
        if (manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) {
            return;
        }
        ReportActionDialogFragment dialog = new ReportActionDialogFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_ACTION, action);
        dialog.setArguments(arguments);
        dialog.showNow(manager, TAG);
    }

    // ===== Zivotni ciklus =====

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle state) {
        String action = requireArguments().getString(ARG_ACTION);
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(confirmationTitle(action))
                .setNegativeButton(R.string.report_cancel, null);
        if (REJECT.equals(action)) {
            View content = getLayoutInflater().inflate(R.layout.dialog_report_rejection, null);
            rejectionReason = content.findViewById(R.id.report_rejection_reason);
            reasonLayout = content.findViewById(R.id.report_rejection_reason_layout);
            if (state != null) {
                rejectionReason.setText(state.getString(STATE_REASON));
                if (state.getBoolean(STATE_ERROR)) {
                    reasonLayout.setError(getString(R.string.report_rejection_required));
                }
            }
            builder.setView(content);
        } else {
            builder.setMessage(confirmationMessage(action));
        }
        return builder.setPositiveButton(actionLabel(action), null).create();
    }

    @Override
    public void onStart() {
        super.onStart();
        AlertDialog dialog = (AlertDialog) requireDialog();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (rejectionReason != null && (rejectionReason.getText() == null
                    || rejectionReason.getText().toString().trim().isEmpty())) {
                reasonLayout.setError(getString(R.string.report_rejection_required));
                rejectionReason.requestFocus();
                return;
            }
            String reason = rejectionReason == null || rejectionReason.getText() == null
                    ? "" : rejectionReason.getText().toString().trim();
            if (reason.length() > 1000) {
                reasonLayout.setError(getString(R.string.report_reason_too_long));
                return;
            }
            Bundle result = new Bundle();
            result.putString(ACTION, requireArguments().getString(ARG_ACTION));
            result.putString(REASON, reason);
            getParentFragmentManager().setFragmentResult(RESULT, result);
            dismiss();
        });
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        if (rejectionReason != null && rejectionReason.getText() != null) {
            outState.putString(STATE_REASON, rejectionReason.getText().toString());
            outState.putBoolean(STATE_ERROR, reasonLayout.getError() != null);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        rejectionReason = null;
        reasonLayout = null;
        super.onDestroyView();
    }

    // ===== Naslovi i poruke =====

    private int confirmationTitle(String action) {
        if (WITHDRAW.equals(action)) {
            return R.string.report_withdraw_title;
        }
        if (ACCEPT.equals(action)) {
            return R.string.report_accept_title;
        }
        if (REJECT.equals(action)) {
            return R.string.report_reject_title;
        }
        if (REMOVE.equals(action)) {
            return R.string.report_remove_title;
        }
        return R.string.report_submit_title;
    }

    private int confirmationMessage(String action) {
        if (WITHDRAW.equals(action)) {
            return R.string.report_withdraw_message;
        }
        if (ACCEPT.equals(action)) {
            return R.string.report_accept_message;
        }
        if (REMOVE.equals(action)) {
            return R.string.report_remove_message;
        }
        return R.string.report_submit_message;
    }

    private int actionLabel(String action) {
        if (WITHDRAW.equals(action)) {
            return R.string.report_withdraw;
        }
        if (ACCEPT.equals(action)) {
            return R.string.report_accept;
        }
        if (REJECT.equals(action)) {
            return R.string.report_reject;
        }
        if (REMOVE.equals(action)) {
            return R.string.report_remove;
        }
        return R.string.report_submit;
    }
}
