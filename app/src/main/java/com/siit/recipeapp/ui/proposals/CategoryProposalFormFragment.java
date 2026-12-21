package com.siit.recipeapp.ui.proposals;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.appbar.MaterialToolbar;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.remote.UserDataSession;

import java.util.UUID;

public class CategoryProposalFormFragment extends Fragment {

    public static final String RESULT_SUBMITTED =
            "category_proposal_submitted";

    private CategoryProposalFormViewModel model;

    private TextInputLayout elementLayout;
    private TextInputLayout nameLayout;

    private TextInputEditText elementField;
    private TextInputEditText nameField;
    private TextInputEditText explanationField;

    private MaterialButton submitButton;
    private TextView status;

    private String ownerId;
    private String draftId;

    private boolean completed;

    public CategoryProposalFormFragment() {
        super(R.layout.fragment_category_proposals_form);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        if (savedInstanceState == null) {

            ownerId = UserDataSession.currentOwnerId(
                    requireContext());

            draftId = UUID.randomUUID().toString();

        } else {

            ownerId = savedInstanceState.getString("owner_id");
            draftId = savedInstanceState.getString("draft_id");
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.toolbar_proposal_form);

        toolbar.setNavigationOnClickListener(v -> {
            if (isResumed() && !getParentFragmentManager().isStateSaved()) {
                getParentFragmentManager().popBackStack();
            }
        });

        elementLayout = view.findViewById(R.id.til_proposal_element);
        nameLayout = view.findViewById(R.id.til_proposal_name);
        elementField = view.findViewById(R.id.et_proposal_element);
        nameField = view.findViewById(R.id.et_proposal_name);
        explanationField = view.findViewById(R.id.et_proposal_explanation);
        submitButton = view.findViewById(R.id.btn_proposal_submit);
        status = view.findViewById(R.id.tv_proposal_form_status);

        if (!activeUser()) {

            setFormEnabled(false);

            showStatus(R.string.proposal_sign_in, true);
            return;
        }

        model = new ViewModelProvider(this).get(
                "proposal-form:" + ownerId,
                CategoryProposalFormViewModel.class);

        submitButton.setOnClickListener(v -> submit());

        model.observeState().observe(
                getViewLifecycleOwner(),
                this::renderState);
    }

    private void submit() {

        if (!activeUser() || model == null) {
            return;
        }

        String element = text(elementField);
        String name = text(nameField);
        String explanation = text(explanationField);

        elementLayout.setError(null);
        nameLayout.setError(null);

        boolean valid = true;

        if (element.isEmpty()) {
            elementLayout.setError(getString(R.string.proposal_element_required));
            valid = false;
        }

        if (name.isEmpty()) {
            nameLayout.setError(getString(R.string.proposal_name_required));
            valid = false;
        }

        if (!valid) {
            if (element.isEmpty()) {
                elementField.requestFocus();
            } else {
                nameField.requestFocus();
            }
            return;
        }
        model.submit(ownerId, draftId, element, name, explanation);
    }
    private void renderState(CategoryProposalFormViewModel.SubmissionState state) {

        if (!activeUser()) {
            setFormEnabled(false);
            showStatus(R.string.proposal_sign_in, true);
            return;
        }

        switch (state) {
            case IDLE:
                setFormEnabled(true);
                status.setVisibility(View.GONE);
                submitButton.setText(R.string.proposal_submit);
                break;

            case SUBMITTING:
                setFormEnabled(false);
                status.setVisibility(View.GONE);
                submitButton.setText(R.string.proposal_submitting);
                break;

            case ERROR:
                setFormEnabled(true);
                submitButton.setText(R.string.proposal_submit);
                showStatus(R.string.proposal_submit_error, true);
                break;

            case SUCCESS:
                setFormEnabled(false);
                showStatus(R.string.proposal_submitted, false);
                finishSubmission();
                break;
        }
    }

    private void showStatus(int message, boolean error) {

        status.setText(message);
        status.setTextColor(ContextCompat.getColor(
                        requireContext(),
                        error ? R.color.status_rejected : R.color.status_accepted));
        status.setVisibility(View.VISIBLE);
    }

    private void finishSubmission() {

        if (completed
                || !activeUser()
                || !isResumed()
                || getParentFragmentManager().isStateSaved()) {
            return;
        }

        completed = true;

        Toast.makeText(
                requireContext(),
                R.string.proposal_submitted,
                Toast.LENGTH_SHORT
        ).show();

        getParentFragmentManager().setFragmentResult(
                RESULT_SUBMITTED,
                new Bundle());

        getParentFragmentManager().popBackStack();
    }

    private void setFormEnabled(boolean enabled) {

        elementField.setEnabled(enabled);
        nameField.setEnabled(enabled);
        explanationField.setEnabled(enabled);
        submitButton.setEnabled(enabled);
    }

    private boolean activeUser() {

        return isAdded()
                && ownerId != null
                && ownerId.equals(
                UserDataSession.currentOwnerId(
                        requireContext()));
    }

    private String text(TextView field) {

        return field.getText() == null
                ? ""
                : field.getText().toString().trim();
    }

    @Override
    public void onResume() {

        super.onResume();

        if (!activeUser()) {

            setFormEnabled(false);
            showStatus(R.string.proposal_sign_in, true);

            return;
        }

        if (model != null
                && model.observeState().getValue()
                == CategoryProposalFormViewModel.SubmissionState.SUCCESS) {

            finishSubmission();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {

        super.onSaveInstanceState(outState);

        outState.putString("owner_id", ownerId);
        outState.putString("draft_id", draftId);
    }

    @Override
    public void onDestroyView() {

        elementLayout = null;
        nameLayout = null;

        elementField = null;
        nameField = null;
        explanationField = null;

        submitButton = null;
        status = null;
        model = null;

        super.onDestroyView();
    }
}