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

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.AdminAccount;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.domain.validation.AuthValidator;

import java.util.List;

// Upravljanje administratorskim ulogama
public class AdminRoleFragment extends Fragment {

    // Svojstva
    private boolean busy;

    // Veze
    private final AuthRepository authRepository = new FirebaseAuthRepository();

    // Constructor
    public AdminRoleFragment() {
        // Required empty public constructor
    }


    // ===== Lifecycle =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_admin_role, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        busy = false;

        Button btnGrant = view.findViewById(R.id.btn_admin_grant);
        Button btnBack = view.findViewById(R.id.btn_admin_back);

        btnGrant.setOnClickListener(v -> grantAdmin(view));
        btnBack.setOnClickListener(v -> getParentFragmentManager().popBackStack());

        loadAdmins(view);
    }


    // ===== Administratori =====

    // Citanje trenutne liste administratora
    private void loadAdmins(View view) {

        setBusy(view, true);

        LinearLayout rows = view.findViewById(R.id.ll_current_admins);
        TextView status = view.findViewById(R.id.tv_current_admins_status);

        rows.removeAllViews();
        status.setText(R.string.admin_list_loading);
        status.setVisibility(View.VISIBLE);
        status.setOnClickListener(null);

        authRepository.getAdmins(new AuthRepository.AdminListCallback() {

            @Override
            public void onSuccess(List<AdminAccount> admins) {
                if (!isCurrentView(view)) return;

                renderAdmins(view, admins);
                setBusy(view, false);
            }

            @Override
            public void onError(String message) {
                if (!isCurrentView(view)) return;

                status.setText(R.string.admin_list_failed);
                status.setOnClickListener(v -> loadAdmins(view));
                setBusy(view, false);
            }
        });
    }

    // Prikaz korisnickih imena, email adresa i akcija
    private void renderAdmins(View view, List<AdminAccount> admins) {

        LinearLayout rows = view.findViewById(R.id.ll_current_admins);
        TextView status = view.findViewById(R.id.tv_current_admins_status);
        String ownerId = UserDataSession.currentOwnerId(requireContext());

        rows.removeAllViews();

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
            btnRevoke.setEnabled(!ownAccount);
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

        if (!AuthValidator.isValidUsername(username)) {
            tvError.setText(R.string.admin_grant_invalid);
            tvError.setVisibility(View.VISIBLE);
            return;
        }

        setBusy(view, true);

        authRepository.grantAdmin(username, new AuthRepository.AdminCallback() {

            @Override
            public void onSuccess() {
                if (!isCurrentView(view)) return;

                etUsername.setText("");
                Toast.makeText(requireContext(), R.string.admin_grant_success,
                        Toast.LENGTH_SHORT).show();

                loadAdmins(view);
            }

            @Override
            public void onError(String message) {
                if (!isCurrentView(view)) return;

                setBusy(view, false);
                showGrantError(tvError, message);
            }
        });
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

        if (admin.userId.equals(UserDataSession.currentOwnerId(requireContext()))) return;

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

        setBusy(view, true);

        authRepository.revokeAdmin(admin.userId, new AuthRepository.AdminCallback() {

            @Override
            public void onSuccess() {
                if (!isCurrentView(view)) return;

                Toast.makeText(requireContext(), R.string.admin_revoke_success,
                        Toast.LENGTH_SHORT).show();

                loadAdmins(view);
            }

            @Override
            public void onError(String message) {
                if (!isCurrentView(view)) return;

                setBusy(view, false);
                Toast.makeText(requireContext(), R.string.admin_revoke_failed,
                        Toast.LENGTH_SHORT).show();
            }
        });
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
