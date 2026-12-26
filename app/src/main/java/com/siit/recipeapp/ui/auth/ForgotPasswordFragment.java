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

// S1 Omogucava slanje emaila za resetovanje lozinke.
public class ForgotPasswordFragment extends Fragment {

    // Veze
    private AuthViewModel model;

    // Constructor
    public ForgotPasswordFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_forgot_password, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        model = new ViewModelProvider(this).get(AuthViewModel.class);

        // ===== Povezivanje =====

        TextInputEditText etEmail = view.findViewById(R.id.et_forgot_password_email);
        TextView tvError = view.findViewById(R.id.tv_forgot_password_error);

        Button btnSubmit = view.findViewById(R.id.btn_forgot_password_submit);
        Button btnCancel = view.findViewById(R.id.btn_forgot_password_cancel);

        // ===== Navigacija =====

        // Povratak na Login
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
            handleResetPasswordSuccess(view);
        });
        model.getError().observe(getViewLifecycleOwner(), message -> {
            if (message == null) return;
            model.clearResult();
            handleResetPasswordError(view, btnSubmit, btnCancel, tvError, message);
        });

        // ===== Funkcionalnosti =====

        // Slanje emaila za resetovanje lozinke
        btnSubmit.setOnClickListener(v -> {

            // Sakrij prethodnu gresku
            tvError.setVisibility(View.GONE);

            String email = etEmail.getText().toString().trim();

            // Resetovanje lozinke i validacija kroz ViewModel i servis.
            model.sendPasswordResetEmail(email);
        });
    }

    // ===== Privatne metode =====

    // Uspesno slanje emaila
    private void handleResetPasswordSuccess(View view) {

        if (!isAdded() || getView() != view) {
            return;
        }

        Toast.makeText(requireContext(),
                R.string.forgot_password_sent,
                Toast.LENGTH_LONG).show();

        getParentFragmentManager().popBackStack();
    }

    // Neuspesno slanje emaila
    private void handleResetPasswordError(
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

        tvError.setText("INVALID_EMAIL".equals(message)
                ? R.string.forgot_password_invalid_email : R.string.forgot_password_failed);
        tvError.setVisibility(View.VISIBLE);
    }
}
