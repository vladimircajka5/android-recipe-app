package com.siit.recipeapp.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.textfield.TextInputEditText;
import com.siit.recipeapp.R;

// S1 Omogucava promenu lozinke prijavljenog korisnika.
public class ChangePasswordFragment extends Fragment {

    // Veze
    private AuthViewModel model;

    // Constructor
    public ChangePasswordFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_change_password, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        model = new ViewModelProvider(this).get(AuthViewModel.class);

        // ===== Povezivanje =====

        TextInputEditText etCurrent = view.findViewById(R.id.et_change_password_current);
        TextInputEditText etNew = view.findViewById(R.id.et_change_password_new);
        TextInputEditText etConfirm = view.findViewById(R.id.et_change_password_confirm);

        TextView tvError = view.findViewById(R.id.tv_change_password_error);

        Button btnCancel = view.findViewById(R.id.btn_change_password_cancel);
        Button btnSubmit = view.findViewById(R.id.btn_change_password_submit);

        // ===== Navigacija =====

        // Povratak na Profile
        btnCancel.setOnClickListener(v -> {
            getParentFragmentManager().popBackStack();
        });

        // ===== Stanje ekrana =====

        model.getBusy().observe(getViewLifecycleOwner(), busy -> {
            boolean enabled = !Boolean.TRUE.equals(busy);
            btnSubmit.setEnabled(enabled);
            btnCancel.setEnabled(enabled);
        });
        model.getPasswordSuccess().observe(getViewLifecycleOwner(), success -> {
            if (!Boolean.TRUE.equals(success)) return;
            model.clearResult();
            handleChangePasswordSuccess(view);
        });
        model.getError().observe(getViewLifecycleOwner(), message -> {
            if (message == null) return;
            model.clearResult();
            handleChangePasswordError(view, btnSubmit, btnCancel, tvError, message);
        });

        // ===== Funkcionalnosti =====

        // Promena lozinke
        btnSubmit.setOnClickListener(v -> {

            // Sakrij prethodnu gresku
            tvError.setVisibility(View.GONE);

            String currentPassword = etCurrent.getText().toString();
            String newPassword = etNew.getText().toString();
            String confirmPassword = etConfirm.getText().toString();

            // Promena lozinke i validacija kroz ViewModel i servis.
            model.changePassword(currentPassword, newPassword, confirmPassword);
        });
    }

    // ===== Privatne metode =====

    // Uspesna promena lozinke
    private void handleChangePasswordSuccess(View view) {

        if (!isAdded() || getView() != view) {
            return;
        }

        Toast.makeText(requireContext(),
                R.string.change_password_success,
                Toast.LENGTH_SHORT).show();

        getParentFragmentManager().popBackStack();
    }

    // Neuspesna promena lozinke
    private void handleChangePasswordError(
            View view,
            Button btnSubmit,
            Button btnCancel,
            TextView tvError,
            String message) {

        if (!isAdded() || getView() != view) {
            return;
        }

        btnSubmit.setEnabled(true);
        btnCancel.setEnabled(true);

        if ("CURRENT_REQUIRED".equals(message)) {
            tvError.setText(R.string.change_password_current_required);
        } else if ("INVALID_PASSWORD".equals(message)) {
            tvError.setText(R.string.change_password_invalid);
        } else if ("PASSWORD_MISMATCH".equals(message)) {
            tvError.setText(R.string.change_password_mismatch);
        } else if ("WRONG_PASSWORD".equals(message)) {
            tvError.setText(R.string.change_password_wrong_current);
        } else if ("NO_USER".equals(message)) {
            tvError.setText(R.string.change_password_no_user);
        } else {
            tvError.setText(R.string.change_password_failed);
        }

        tvError.setVisibility(View.VISIBLE);
    }
}
