package com.siit.recipeapp.ui.proposals;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.proposal.CategoryProposal;
import com.siit.recipeapp.data.model.proposal.ProposalStatus;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.CategoryProposalRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.domain.service.CategoryProposalService;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class CategoryProposalsFragment extends Fragment {
    private static final String TAG = "CategoryProposals";
    private final AuthRepository auth = new FirebaseAuthRepository();
    private final List<CategoryProposal> entries = new ArrayList<>();
    private final List<CategoryProposal> visible = new ArrayList<>();
    private CategoryProposalService service;
    private Spinner scope;
    private Spinner filter;
    private View scopeLayout;
    private View newProposal;
    private View retry;
    private TextView access;
    private TextView empty;
    private ListView list;
    private ArrayAdapter<String> adapter;
    private AlertDialog activeDialog;
    private String ownerId;
    private boolean admin;
    private boolean loading;
    private boolean loadFailed;
    private boolean started;
    private boolean showAll;
    private int selectedStatus;
    private Runnable stopListener;
    private int requestVersion;
    private int roleVersion;

    private final Runnable connectionTimeout = () -> {
        if (started && loading && empty != null) {
            empty.setText(R.string.proposal_waiting);
            retry.setVisibility(View.VISIBLE);
        }
    };

    public CategoryProposalsFragment() {
        super(R.layout.fragment_category_proposals);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {

            showAll = savedInstanceState.getBoolean("show_all", false);
            selectedStatus = savedInstanceState.getInt("selected_status", 0);
        }

        getParentFragmentManager().setFragmentResultListener(
                CategoryProposalFormFragment.RESULT_SUBMITTED,
                this,
                (key, result) -> resetFilters());
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);
        ownerId = UserDataSession.currentOwnerId(requireContext());
        scope = view.findViewById(R.id.spinner_proposal_scope);
        filter = view.findViewById(R.id.spinner_proposal_status);
        scopeLayout = view.findViewById(R.id.layout_proposal_scope);
        newProposal = view.findViewById(R.id.btn_proposal_new);
        retry = view.findViewById(R.id.btn_proposals_retry);
        access = view.findViewById(R.id.tv_proposals_access);
        empty = view.findViewById(R.id.tv_proposals_empty);
        list = view.findViewById(R.id.list_proposals);

        setupList();
        setupFilters();

        newProposal.setOnClickListener(v -> openForm());

        retry.setOnClickListener(v -> refreshAccess());

        if (!activeUser()) {
            showSignInRequired();
            return;
        }

        service = AppRepositories.createCategoryProposalService(
                AppRepositories.createCategoryProposalRepository(ownerId));
    }

    private void setupList() {
        adapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_list_item_1,
                new ArrayList<String>());

        list.setAdapter(adapter);
        list.setOnItemClickListener(
                (parent, selected, position, id) -> {
                    if (activeUser() && position >= 0 && position < visible.size()) {
                        showDetails(visible.get(position));
                    }
                });
    }

    private void setupFilters() {

        ArrayAdapter<String> scopes = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item);

        scopes.add(getString(R.string.proposal_scope_my));
        scopes.add(getString(R.string.proposal_scope_all));

        scopes.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        scope.setAdapter(scopes);
        scope.setSaveEnabled(false);

        ArrayAdapter<CharSequence> statuses =
                ArrayAdapter.createFromResource(
                        requireContext(),
                        R.array.proposal_filters,
                        android.R.layout.simple_spinner_item);

        statuses.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        filter.setAdapter(statuses);
        filter.setSaveEnabled(false);

        selectedStatus = Math.max(0, Math.min(selectedStatus, statuses.getCount() - 1));

        filter.setSelection(selectedStatus);

        scope.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(AdapterView<?> parent, View selected, int position, long id) {
                        if (!admin || !started) {
                            return;
                        }
                        boolean selectedAll = position == 1;
                        if (selectedAll != showAll) {
                            showAll = selectedAll;
                            loadProposals();
                        }
                    }
                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                });

        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View selected,
                            int position,
                            long id) {
                        selectedStatus = position;

                        if (started && activeUser()) {
                            render();
                        }
                    }
                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                });
    }
    private void refreshAccess() {
        if (!started || !activeUser() || service == null) {
            showSignInRequired();
            return;
        }

        int request = ++roleVersion;
        admin = false;
        scopeLayout.setVisibility(View.GONE);
        access.setText(R.string.proposal_checking_role);
        loadProposals();
        auth.getCurrentRole(new AuthRepository.RoleCallback() {
            @Override
            public void onSuccess(UserRole role) {
                if (!started
                        || request != roleVersion
                        || !activeUser()) {
                    return;
                }

                admin = role == UserRole.ADMIN;
                if (admin) {
                    scope.setSelection(showAll ? 1 : 0);
                    scopeLayout.setVisibility(View.VISIBLE);
                    access.setText(R.string.proposal_admin_view);

                    if (showAll) {
                        loadProposals();
                    }
                } else {
                    showAll = false;
                    access.setText(R.string.proposal_user_view);
                }
            }
            @Override
            public void onError(String message) {

                if (!started
                        || request != roleVersion
                        || !activeUser()) {
                    return;
                }

                admin = false;
                showAll = false;
                scopeLayout.setVisibility(View.GONE);
                access.setText(R.string.proposal_role_error);
            }
        });
    }

    private void loadProposals() {
        stopObserving();

        if (!started || !activeUser() || service == null) {
            return;
        }
        int request = ++requestVersion;
        boolean adminQueue = admin && showAll;

        entries.clear();

        loading = true;
        loadFailed = false;
        render();

        empty.postDelayed(connectionTimeout, 10000L);

        CategoryProposalRepository.Observer<List<CategoryProposal>>
                observer =
                new CategoryProposalRepository.Observer<List<CategoryProposal>>() {

                    @Override
                    public void onData(
                            List<CategoryProposal> proposals) {

                        if (!started || request != requestVersion || !activeUser()) {
                            return;
                        }

                        empty.removeCallbacks(connectionTimeout);

                        entries.clear();
                        entries.addAll(proposals);
                        loading = false;
                        loadFailed = false;
                        render();
                    }

                    @Override
                    public void onError(Exception error) {
                        if (!started || request != requestVersion || !activeUser()) {
                            return;
                        }
                        Log.e(TAG, "Could not load proposals", error);
                        empty.removeCallbacks(connectionTimeout);
                        entries.clear();
                        loading = false;
                        loadFailed = true;
                        render();
                    }
                };

        stopListener = adminQueue ? service.observeAllProposals(observer) : service.observeMyProposals(observer);
    }

    private void render() {

        if (adapter == null || empty == null) {
            return;
        }

        visible.clear();

        adapter.setNotifyOnChange(false);
        adapter.clear();
        retry.setVisibility(View.GONE);

        if (!activeUser()) {
            showSignInRequired();
            adapter.notifyDataSetChanged();

            return;
        }

        if (loading) {
            empty.setText(R.string.proposal_loading);
            empty.setVisibility(View.VISIBLE);

            adapter.notifyDataSetChanged();

            return;
        }

        if (loadFailed) {
            empty.setText(R.string.proposal_load_error);
            empty.setVisibility(View.VISIBLE);
            retry.setVisibility(View.VISIBLE);

            adapter.notifyDataSetChanged();

            return;
        }

        for (CategoryProposal proposal : entries) {
            if ((!admin || !showAll)
                    && !proposal.isOwnedBy(ownerId)) {
                continue;
            }
            if (selectedStatus > 0
                    && proposal.getStatus().ordinal()
                    != selectedStatus - 1) {
                continue;
            }

            visible.add(proposal);

            adapter.add(getString(
                    R.string.proposal_row,
                    proposal.getName(),
                    statusName(proposal.getStatus()),
                    proposal.getElement(),
                    authorName(proposal)));
        }

        empty.setText(entries.isEmpty() ? R.string.proposal_no_entries : R.string.proposal_empty);

        empty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);

        adapter.notifyDataSetChanged();
    }

    private void showDetails(CategoryProposal proposal) {

        if (!activeUser()
                || !isResumed()
                || activeDialog != null
                || getParentFragmentManager().isStateSaved()) {
            return;
        }

        if (!admin && !proposal.isOwnedBy(ownerId)) {
            return;
        }

        View content = getLayoutInflater().inflate(R.layout.fragment_category_proposal_details, null);

        String date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(new Date(proposal.getCreatedAt()));

        TextView details = content.findViewById(R.id.tv_proposal_details);

        details.setText(getString(
                R.string.proposal_details_body,
                proposal.getElement(),
                proposal.getName(),
                provided(proposal.getExplanation()),
                authorName(proposal),
                date,
                statusName(proposal.getStatus()),
                provided(proposal.getResponse()),
                provided(proposal.getAlternative())
        ));

        content.findViewById(R.id.layout_proposal_review).setVisibility(View.GONE);

        AlertDialog dialog =
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.proposal_details_title)
                        .setView(content)
                        .setNegativeButton(R.string.proposal_close, null)
                        .create();

        activeDialog = dialog;

        dialog.setOnDismissListener(ignored -> {
            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });

        dialog.show();
    }

    private void openForm() {
        if (!activeUser() || !isResumed() || getParentFragmentManager().isStateSaved()) {
            return;
        }

        getParentFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, new CategoryProposalFormFragment())
                .addToBackStack(null)
                .commit();
    }

    private void resetFilters() {
        showAll = false;
        selectedStatus = 0;

        if (scope != null) {
            scope.setSelection(0);
        }

        if (filter != null) {
            filter.setSelection(0);
        }

        if (started && activeUser()) {
            loadProposals();
        }
    }

    private String statusName(ProposalStatus status) {
        return getResources().getStringArray(R.array.proposal_statuses)[status.ordinal()];
    }

    private String authorName(CategoryProposal proposal) {
        return proposal.isOwnedBy(ownerId) ? getString(R.string.proposal_you) : proposal.getAuthorUsername();
    }

    private String provided(String value) {
        return value == null || value.trim().isEmpty() ? getString(R.string.proposal_none) : value;
    }

    private boolean activeUser() {

        return isAdded()
                && ownerId != null
                && ownerId.equals(
                        UserDataSession.currentOwnerId(requireContext()));
    }

    private void showSignInRequired() {
        if (access == null) {
            return;
        }
        admin = false;
        access.setText(R.string.proposal_sign_in);
        scopeLayout.setVisibility(View.GONE);
        newProposal.setEnabled(false);
        filter.setEnabled(false);

        empty.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);

        entries.clear();
        visible.clear();
        if (adapter != null) {
            adapter.clear();
            adapter.notifyDataSetChanged();
        }
    }

    private void stopObserving() {
        requestVersion++;
        if (stopListener != null) {
            stopListener.run();
            stopListener = null;
        }
        if (empty != null) {
            empty.removeCallbacks(connectionTimeout);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        started = true;
        refreshAccess();
    }

    @Override
    public void onStop() {
        started = false;
        roleVersion++;
        stopObserving();
        if (activeDialog != null) {
            activeDialog.dismiss();
        }
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("show_all", showAll);
        outState.putInt("selected_status", selectedStatus);
    }

    @Override
    public void onDestroyView() {
        stopObserving();

        if (list != null) {
            list.setAdapter(null);
        }

        entries.clear();
        visible.clear();

        adapter = null;
        list = null;
        scope = null;
        filter = null;

        scopeLayout = null;
        newProposal = null;
        retry = null;

        access = null;
        empty = null;

        service = null;
        ownerId = null;
        admin = false;

        super.onDestroyView();
    }
}