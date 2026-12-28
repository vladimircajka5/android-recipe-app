package com.siit.recipeapp.ui.proposals;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.proposal.CategoryProposal;
import com.siit.recipeapp.data.model.proposal.ProposalStatus;
import com.siit.recipeapp.ui.common.DropdownAdapter;

public class CategoryProposalsFragment extends Fragment {
    private CategoryProposalsViewModel viewModel;
    private MaterialToolbar toolbar;
    private TabLayout scopeTabs;
    private MenuItem filterAction;
    private RecyclerView list;
    private CategoryProposalAdapter adapter;
    private View newProposal;
    private View progress;
    private View emptyLayout;
    private MaterialButton retry;
    private TextView access;
    private TextView emptyTitle;
    private TextView empty;
    private AlertDialog activeDialog;
    private View reviewContent;

    public CategoryProposalsFragment() {
        super(R.layout.fragment_category_proposals);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        viewModel = new ViewModelProvider(this).get(CategoryProposalsViewModel.class);
        getParentFragmentManager().setFragmentResultListener(
                CategoryProposalFormFragment.RESULT_SUBMITTED, this,
                (key, result) -> viewModel.resetFilters());
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        toolbar = view.findViewById(R.id.toolbar_proposals);
        scopeTabs = view.findViewById(R.id.tabs_proposal_scope);
        list = view.findViewById(R.id.list_proposals);
        newProposal = view.findViewById(R.id.btn_proposal_new);
        retry = view.findViewById(R.id.btn_proposals_retry);
        progress = view.findViewById(R.id.progress_proposals);
        emptyLayout = view.findViewById(R.id.layout_proposals_empty);
        emptyTitle = view.findViewById(R.id.tv_proposals_empty_title);
        empty = view.findViewById(R.id.tv_proposals_empty);
        access = view.findViewById(R.id.tv_proposals_access);

        setupToolbar();
        setupList();
        setupTabs();

        newProposal.setOnClickListener(v -> openForm());

        viewModel.state().observe(getViewLifecycleOwner(), this::render);
        viewModel.alternatives().observe(getViewLifecycleOwner(), this::renderAlternatives);
        viewModel.reviewState().observe(getViewLifecycleOwner(), this::renderReview);
    }

    private void setupToolbar() {

        toolbar.setNavigationOnClickListener(v -> getParentFragmentManager().popBackStack());
        filterAction = toolbar.getMenu().add(R.string.proposal_filter_title);
        filterAction.setIcon(R.drawable.ic_filter);
        filterAction.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        filterAction.setOnMenuItemClickListener(item -> {
            showStatusFilter();
            return true;
        });
    }

    private void setupList() {
        adapter = new CategoryProposalAdapter(viewModel.ownerId(), this::showDetails);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
    }

    private void setupTabs() {
        scopeTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                viewModel.selectScope(tab.getPosition() == 1);
                list.scrollToPosition(0);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                if (adapter.getItemCount() > 0) list.smoothScrollToPosition(0);
            }
        });
    }

    private void showStatusFilter() {
        CategoryProposalsViewModel.State state = viewModel.state().getValue();
        if (state == null || !viewModel.active() || !isResumed() || activeDialog != null) return;

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext(), R.style.AppDialogTheme)
                .setTitle(R.string.proposal_filter_title)
                .setSingleChoiceItems(R.array.proposal_filters, state.filter,
                        (selectedDialog, which) -> {
                            if (viewModel.active() && list != null) {
                                viewModel.selectFilter(which);
                                list.scrollToPosition(0);
                            }
                            selectedDialog.dismiss();
                        })
                .setNegativeButton(R.string.proposal_close, null)
                .create();
        trackDialog(dialog);
        dialog.show();
    }

    private void trackDialog(AlertDialog dialog) {
        activeDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (activeDialog == dialog) {
                if (reviewContent != null) viewModel.clearAlternatives();
                activeDialog = null;
                reviewContent = null;
            }
        });
    }

    private void render(CategoryProposalsViewModel.State state) {
        boolean signedIn = state.status != CategoryProposalsViewModel.Status.SIGN_IN;
        toolbar.setSubtitle(getResources().getStringArray(R.array.proposal_filters)[state.filter]);
        newProposal.setEnabled(signedIn);
        filterAction.setVisible(signedIn);
        scopeTabs.setVisibility(state.admin ? View.VISIBLE : View.GONE);
        if (state.admin) {
            TabLayout.Tab tab = scopeTabs.getTabAt(state.showAll ? 1 : 0);
            if (tab != null && !tab.isSelected()) tab.select();
        }

        access.setVisibility(!signedIn || state.roleError ? View.VISIBLE : View.GONE);
        access.setText(signedIn ? R.string.proposal_role_error : R.string.proposal_sign_in);
        progress.setVisibility(View.GONE);
        emptyLayout.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        list.setVisibility(View.GONE);
        adapter.submitList(state.proposals);

        switch (state.status) {
            case SIGN_IN:
                dismissDialog();
                break;
            case LOADING:
                progress.setVisibility(View.VISIBLE);
                break;
            case WAITING:
            case ERROR:
                showEmptyState(R.string.proposal_error_title,
                        state.status == CategoryProposalsViewModel.Status.WAITING
                                ? R.string.proposal_waiting : R.string.proposal_load_error);
                retry.setText(R.string.proposal_retry);
                retry.setVisibility(View.VISIBLE);
                retry.setOnClickListener(v -> viewModel.refresh());
                break;
            case READY:
                showResults(state);
                break;
        }
    }

    private void showResults(CategoryProposalsViewModel.State state) {
        if (!state.proposals.isEmpty()) {
            list.setVisibility(View.VISIBLE);
        } else if (state.filter > 0) {
            showEmptyState(R.string.proposal_filtered_title, R.string.proposal_filtered_description);
            retry.setText(R.string.proposal_clear_filters);
            retry.setVisibility(View.VISIBLE);
            retry.setOnClickListener(v -> viewModel.selectFilter(0));
        } else {
            showEmptyState(R.string.proposal_empty_title, state.showAll
                    ? R.string.proposal_admin_empty_description
                    : R.string.proposal_empty_description);
        }
    }

    private void showEmptyState(int title, int description) {
        emptyTitle.setText(title);
        empty.setText(description);
        emptyLayout.setVisibility(View.VISIBLE);
    }

    private void showDetails(CategoryProposal proposal) {
        if (!viewModel.canOpen(proposal) || !isResumed() || activeDialog != null
                || getParentFragmentManager().isStateSaved()) return;

        MaterialAlertDialogBuilder builder =
                new MaterialAlertDialogBuilder(
                        requireContext(),
                        R.style.AppDialogTheme);

        View content = LayoutInflater.from(builder.getContext())
                .inflate(
                        R.layout.fragment_category_proposal_details,
                        null);

        ProposalUi.bindDetails(content, proposal, viewModel.ownerId());

        boolean canReview = viewModel.canReview(proposal);

        content.findViewById(R.id.layout_proposal_review)
                .setVisibility(canReview ? View.VISIBLE : View.GONE);

        builder.setTitle(R.string.proposal_details_title)
                .setView(content)
                .setNegativeButton(
                        canReview
                                ? R.string.proposal_cancel
                                : R.string.proposal_close,
                        null);

        if (canReview) {
            builder.setPositiveButton(R.string.proposal_apply, null);
        }

        AlertDialog dialog = builder.create();
        trackDialog(dialog);
        if (canReview) {
            reviewContent = content;
            dialog.setOnShowListener(ignored -> setupReview(content, dialog, proposal));
        }
        dialog.show();
    }

    private void setupReview(
            View content,
            AlertDialog dialog,
            CategoryProposal proposal) {

        RadioGroup decisions = content.findViewById(
                R.id.group_proposal_decision);

        TextInputLayout alternativeLayout =
                content.findViewById(
                        R.id.til_proposal_alternative);

        MaterialAutoCompleteTextView alternativeField =
                content.findViewById(
                        R.id.et_proposal_alternative);

        TextInputEditText responseField =
                content.findViewById(
                        R.id.et_proposal_response);

        TextView error = content.findViewById(
                R.id.tv_proposal_review_error);

        View apply = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        apply.setEnabled(false);
        alternativeField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (activeDialog != dialog) return;
                viewModel.selectAlternative(null);
                apply.setEnabled(false);
                error.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        alternativeField.setOnItemClickListener((parent, row, position, id) -> {
            if (activeDialog == dialog) {
                apply.setEnabled(viewModel.selectAlternative(text(alternativeField)));
            }
        });

        decisions.setOnCheckedChangeListener(
                (group, checkedId) -> {

                    error.setVisibility(View.GONE);

                    alternativeLayout.setError(null);

                    boolean alternative =
                            checkedId == R.id.radio_proposal_alternative;

                    alternativeLayout.setVisibility(
                            alternative ? View.VISIBLE : View.GONE);

                    alternativeField.dismissDropDown();
                    alternativeField.setText("", false);
                    alternativeField.setAdapter(null);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(R.string.proposal_apply);
                    if (alternative) {
                        viewModel.loadAlternatives();
                    } else {
                        viewModel.clearAlternatives();
                        apply.setEnabled(checkedId != View.NO_ID);
                    }
                });

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {

                    if (!viewModel.canReview(proposal)) {
                        return;
                    }

                    error.setVisibility(View.GONE);
                    alternativeLayout.setError(null);

                    int checkedId = decisions.getCheckedRadioButtonId();

                    ProposalStatus decision;

                    if (checkedId == R.id.radio_proposal_accept) {
                        decision = ProposalStatus.ACCEPTED;

                    } else if (checkedId == R.id.radio_proposal_reject) {
                        decision = ProposalStatus.REJECTED;

                    } else if (checkedId == R.id.radio_proposal_alternative) {
                        CategoryProposalsViewModel.Alternatives options =
                                viewModel.alternatives().getValue();
                        if (options == null || options.canRetry()) {
                            viewModel.loadAlternatives();
                            return;
                        }
                        decision = ProposalStatus.ALTERNATIVE;

                    } else {
                        error.setText(R.string.proposal_select_decision);
                        error.setVisibility(View.VISIBLE);

                        return;
                    }
                    String response = text(responseField);

                    String alternative =
                            decision == ProposalStatus.ALTERNATIVE ? text(alternativeField) : "";

                    if (decision == ProposalStatus.ALTERNATIVE && alternative.isEmpty()) {

                        alternativeLayout.setError(getString(R.string.proposal_alternative_required));
                        alternativeField.requestFocus();

                        return;
                    }

                    viewModel.submitDecision(proposal, decision, response, alternative);
                });
    }

    private void renderAlternatives(CategoryProposalsViewModel.Alternatives options) {
        if (options == null || activeDialog == null || reviewContent == null) return;
        RadioGroup group = reviewContent.findViewById(R.id.group_proposal_decision);
        if (group.getCheckedRadioButtonId() != R.id.radio_proposal_alternative) return;

        TextInputLayout layout = reviewContent.findViewById(R.id.til_proposal_alternative);
        MaterialAutoCompleteTextView field = reviewContent.findViewById(R.id.et_proposal_alternative);
        TextView apply = activeDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        apply.setText(options.canRetry() ? R.string.proposal_retry : R.string.proposal_apply);
        apply.setEnabled(options.canRetry());
        layout.setEnabled(options.status == CategoryProposalsViewModel.CatalogStatus.READY);

        switch (options.status) {
            case LOADING:
                layout.setHelperText(getString(R.string.admin_catalog_loading));
                break;
            case READY:
                layout.setHelperText(getString(R.string.proposal_alternative_required));
                field.setAdapter(new DropdownAdapter<>(field.getContext(), options.names, true));
                break;
            case EMPTY:
                layout.setHelperText(getString(R.string.admin_catalog_empty_title));
                break;
            case ERROR:
                layout.setHelperText(getString(R.string.admin_catalog_load_error));
                break;
        }
    }

    private void renderReview(CategoryProposalsViewModel.Review review) {
        if (review == null || !viewModel.active()) return;
        boolean hasDialog = activeDialog != null && reviewContent != null;
        if (review.status == CategoryProposalsViewModel.ReviewStatus.SAVING) {
            if (hasDialog) setReviewEnabled(activeDialog, reviewContent, false);
            return;
        }

        viewModel.consumeReview(review);
        switch (review.status) {
            case SUCCESS:
            case ALREADY_REVIEWED:
                boolean success = review.status == CategoryProposalsViewModel.ReviewStatus.SUCCESS;
                int message = success ? decisionMessage(review.decision) : R.string.proposal_changed;
                Toast.makeText(requireContext(), message,
                        success ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                if (hasDialog) dismissDialog();
                break;
            case CATEGORY_EXISTS:
            case ERROR:
                int errorMessage = review.status == CategoryProposalsViewModel.ReviewStatus.CATEGORY_EXISTS
                        ? R.string.proposal_category_exists : R.string.proposal_review_error;
                if (hasDialog) {
                    setReviewEnabled(activeDialog, reviewContent, true);
                    TextView error = reviewContent.findViewById(R.id.tv_proposal_review_error);
                    error.setText(errorMessage);
                    error.setVisibility(View.VISIBLE);
                } else {
                    Toast.makeText(requireContext(), errorMessage, Toast.LENGTH_LONG).show();
                }
                break;
        }
    }

    private void setReviewEnabled(
            AlertDialog dialog,
            View content,
            boolean enabled) {

        dialog.setCancelable(enabled);
        dialog.setCanceledOnTouchOutside(enabled);

        RadioGroup decisions = content.findViewById(
                R.id.group_proposal_decision);

        for (int i = 0; i < decisions.getChildCount(); i++) {

            decisions.getChildAt(i).setEnabled(enabled);
        }

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setEnabled(
                        enabled
                                && decisions.getCheckedRadioButtonId()
                                != View.NO_ID);

        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                .setEnabled(enabled);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setText(enabled
                        ? R.string.proposal_apply
                        : R.string.proposal_review_saving);

        content.findViewById(R.id.til_proposal_alternative)
                .setEnabled(enabled);

        content.findViewById(R.id.et_proposal_response)
                .setEnabled(enabled);
    }

    private int decisionMessage(ProposalStatus decision) {

        switch (decision) {

            case ACCEPTED:
                return R.string.proposal_accepted_message;

            case REJECTED:
                return R.string.proposal_rejected_message;

            case ALTERNATIVE:
                return R.string.proposal_alternative_message;

            default:
                return R.string.proposal_updated;
        }
    }

    private String text(TextView field) {

        return field.getText() == null
                ? ""
                : field.getText().toString().trim();
    }

    private void openForm() {
        if (!viewModel.active() || !isResumed() || getParentFragmentManager().isStateSaved()) {
            return;
        }

        getParentFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, new CategoryProposalFormFragment())
                .addToBackStack(null)
                .commit();
    }

    private void dismissDialog() {
        if (reviewContent != null) viewModel.clearAlternatives();
        if (activeDialog != null) activeDialog.dismiss();
        activeDialog = null;
        reviewContent = null;
    }

    @Override
    public void onStart() {
        super.onStart();
        viewModel.start();
    }

    @Override
    public void onStop() {
        viewModel.stop();
        dismissDialog();
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        dismissDialog();
        list.setAdapter(null);
        adapter = null;
        list = null;
        toolbar = null;
        scopeTabs = null;
        filterAction = null;
        newProposal = null;
        progress = null;
        emptyLayout = null;
        retry = null;
        access = null;
        emptyTitle = null;
        empty = null;
        super.onDestroyView();
    }
}
