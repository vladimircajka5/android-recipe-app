package com.siit.recipeapp.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.AdminAccount;

import java.util.List;

// S1 Prikazuje administratore i omogucava upravljanje njihovim ulogama.
public class AdminRoleFragment extends Fragment {

    // Svojstva
    private boolean busy;

    // Veze
    private AdminRoleViewModel model;

    // Constructor
    public AdminRoleFragment() {
        // Required empty public constructor
    }


    // ===== Lifecycle =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_admin_role, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        model = new ViewModelProvider(this).get(AdminRoleViewModel.class);
        busy = Boolean.TRUE.equals(model.getBusy().getValue());

        Button btnGrant = view.findViewById(R.id.btn_admin_grant);
        Button btnBack = view.findViewById(R.id.btn_admin_back);

        btnGrant.setOnClickListener(v -> grantAdmin(view));
        btnBack.setOnClickListener(v -> getParentFragmentManager().popBackStack());

        // Posmatranje stanja i rezultata operacija.
        model.getBusy().observe(getViewLifecycleOwner(), value -> setBusy(view, Boolean.TRUE.equals(value)));
        model.getAdmins().observe(getViewLifecycleOwner(), admins -> {
            if (admins == null) {
                showLoading(view);
            } else {
                renderAdmins(view, admins);
            }
        });
        model.getListError().observe(getViewLifecycleOwner(), message -> {
            if (message == null) return;
            TextView status = view.findViewById(R.id.tv_current_admins_status);
            status.setText(R.string.admin_list_failed);
            status.setVisibility(View.VISIBLE);
            status.setOnClickListener(v -> loadAdmins(view));
        });
        model.getActionResult().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            model.clearActionResult();
            showActionResult(view, result);
        });

        if (model.getAdmins().getValue() == null && model.getListError().getValue() == null) {
            loadAdmins(view);
        }
    }


    // ===== Administratori =====

    // Citanje trenutne liste administratora
    private void loadAdmins(View view) {

        model.loadAdmins();
    }

    private void showLoading(View view) {
        LinearLayout rows = view.findViewById(R.id.ll_current_admins);
        TextView status = view.findViewById(R.id.tv_current_admins_status);
        rows.removeAllViews();
        status.setText(R.string.admin_list_loading);
        status.setVisibility(View.VISIBLE);
        status.setOnClickListener(null);
    }

    // Prikaz korisnickih imena, email adresa i akcija
    private void renderAdmins(View view, List<AdminAccount> admins) {

        LinearLayout rows = view.findViewById(R.id.ll_current_admins);
        TextView status = view.findViewById(R.id.tv_current_admins_status);
        String ownerId = model.getOwnerId();

        rows.removeAllViews();
        status.setOnClickListener(null);

        if (admins.isEmpty()) {
            status.setText(R.string.admin_list_empty);
            status.setVisibility(View.VISIBLE);
            return;
        }

        status.setVisibility(View.GONE);

        for (AdminAccount admin : admins) {

            View row = getLayoutInflater().inflate(R.layout.item_current_admin, rows, false);
            TextView username = row.findViewById(R.id.tv_current_admin_username);
            TextView email = row.findViewById(R.id.tv_current_admin_email);
            View btnRevoke = row.findViewById(R.id.btn_current_admin_revoke);

            boolean ownAccount = admin.userId.equals(ownerId);

            username.setText(ownAccount
                    ? getString(R.string.admin_list_self, admin.username) : admin.username);
            email.setText(admin.email);

            row.findViewById(R.id.v_current_admin_divider).setVisibility(
                    rows.getChildCount() == 0 ? View.GONE : View.VISIBLE);

            btnRevoke.setVisibility(ownAccount ? View.INVISIBLE : View.VISIBLE);
            btnRevoke.setEnabled(!ownAccount && !busy);
            btnRevoke.setOnClickListener(ownAccount ? null : v -> confirmRevoke(view, admin));

            rows.addView(row);
        }
    }


    // ===== Dodela uloge =====

    private void grantAdmin(View view) {

        if (busy) return;

        TextInputEditText etUsername = view.findViewById(R.id.et_admin_username);
        TextView tvError = view.findViewById(R.id.tv_admin_error);
        tvError.setVisibility(View.GONE);

        String username = etUsername.getText() == null
                ? "" : etUsername.getText().toString().trim();

        // Validacija i dodela uloge kroz ViewModel i servis.
        model.grantAdmin(username);
    }

    // Prikaz greske pri dodeli uloge
    private void showGrantError(TextView tvError, String message) {

        if ("USER_NOT_FOUND".equals(message)) {
            tvError.setText(R.string.admin_grant_not_found);
        } else if ("ALREADY_ADMIN".equals(message)) {
            tvError.setText(R.string.admin_grant_already_admin);
        } else if ("SELF_ASSIGNMENT".equals(message)) {
            tvError.setText(R.string.admin_grant_self);
        } else if ("INVALID_USERNAME".equals(message)) {
            tvError.setText(R.string.admin_grant_invalid);
        } else {
            tvError.setText(R.string.admin_grant_failed);
        }

        tvError.setVisibility(View.VISIBLE);
    }


    // ===== Uklanjanje uloge =====

    private void confirmRevoke(View view, AdminAccount admin) {

        if (busy || !isCurrentView(view)) return;

        if (admin.userId.equals(model.getOwnerId())) return;

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.admin_revoke_title)
                .setMessage(getString(R.string.admin_revoke_confirmation, admin.username))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.admin_revoke_submit,
                        (dialog, which) -> revokeAdmin(view, admin))
                .show();
    }

    private void revokeAdmin(View view, AdminAccount admin) {

        if (busy || !isCurrentView(view)) return;

        model.revokeAdmin(admin.userId);
    }


    // ===== Rezultati izmene =====

    private void showActionResult(View view, AdminRoleViewModel.ActionResult result) {

        if (result.grant) {
            if (result.error == null) {
                TextInputEditText username = view.findViewById(R.id.et_admin_username);
                username.setText("");
                Toast.makeText(requireContext(), R.string.admin_grant_success, Toast.LENGTH_SHORT).show();
            } else {
                TextView error = view.findViewById(R.id.tv_admin_error);
                showGrantError(error, result.error);
            }
        } else {
            int message = result.error == null ? R.string.admin_revoke_success : R.string.admin_revoke_failed;
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
        }
    }


    // ===== Pomocne metode =====

    private boolean isCurrentView(View view) {
        return isAdded() && getView() == view;
    }

    private void setBusy(View view, boolean busy) {

        this.busy = busy;

        view.findViewById(R.id.btn_admin_grant).setEnabled(!busy);
        view.findViewById(R.id.et_admin_username).setEnabled(!busy);

        LinearLayout rows = view.findViewById(R.id.ll_current_admins);

        for (int i = 0; i < rows.getChildCount(); i++) {
            View button = rows.getChildAt(i).findViewById(R.id.btn_current_admin_revoke);
            button.setEnabled(!busy && button.getVisibility() == View.VISIBLE);
        }
    }
}
