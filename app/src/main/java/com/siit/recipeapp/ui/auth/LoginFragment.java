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
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.transition.MaterialSharedAxis;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.ui.animation.EntranceMotion;
import com.siit.recipeapp.ui.home.HomeFragment;

// S1 Prikazuje prijavu korisnika i ulazak bez naloga.
public class LoginFragment extends Fragment {

    // Veze
    private AuthViewModel model;

    // Constructor
    public LoginFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_login, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        model = new ViewModelProvider(this).get(AuthViewModel.class);

        // ===== Povezivanje =====

        TextInputEditText etIdentifier = view.findViewById(R.id.et_login_identifier);
        TextInputEditText etPassword = view.findViewById(R.id.et_login_password);

        TextView tvError = view.findViewById(R.id.tv_login_error);
        TextView tvForgotPassword = view.findViewById(R.id.tv_login_forgot_password);

        Button btnRegister = view.findViewById(R.id.btn_login_register);
        Button btnLogin = view.findViewById(R.id.btn_login_lsumbit);
        Button btnGuest = view.findViewById(R.id.btn_login_guest);

        // ===== Vizuelni elementi =====

        etIdentifier.setText("Hollow Knight");
        etPassword.setText("123456");

        // ===== Navigacija =====

        // Otvaranje Register ekrana
        btnRegister.setOnClickListener(v -> {

            getParentFragmentManager()
                    .beginTransaction()
                    .setReorderingAllowed(true)
                    .replace(R.id.fragment_container, new RegisterFragment())
                    .addToBackStack(null)
                    .commit();
        });

        // Otvaranje Forgot Password ekrana
        tvForgotPassword.setOnClickListener(v -> {
            getParentFragmentManager()
                    .beginTransaction()
                    .replace(R.id.fragment_container, new ForgotPasswordFragment())
                    .addToBackStack(null)
                    .commit();
        });

        // Ulazak kao Guest
        btnGuest.setOnClickListener(v -> {
            FragmentManager manager = getParentFragmentManager();

            // Brisanje prethodnih fragmenata iz Back Stack-a
            manager.popBackStackImmediate(
                    null,
                    FragmentManager.POP_BACK_STACK_INCLUSIVE
            );

            manager.beginTransaction()
                    .replace(R.id.fragment_container, new HomeFragment())
                    .commit();
        });

        // ===== Animacije =====

        // Animirani ulazak Login ekrana
        EntranceMotion.playLogin(view);

        // ===== Stanje ekrana =====

        model.getBusy().observe(getViewLifecycleOwner(), busy -> btnLogin.setEnabled(!Boolean.TRUE.equals(busy)));
        model.getLoginRole().observe(getViewLifecycleOwner(), role -> {
            if (role == null) return;
            model.clearResult();
            showLoginSuccess(view, role);
        });
        model.getError().observe(getViewLifecycleOwner(), message -> {
            if (message == null) return;
            model.clearResult();
            handleLoginError(view, btnLogin, tvError, message);
        });

        // ===== Funkcionalnosti =====

        // Prijava preko emaila ili korisnickog imena
        btnLogin.setOnClickListener(v -> {

            // Sakrij prethodnu gresku
            tvError.setVisibility(View.GONE);

            String identifier = etIdentifier.getText().toString().trim();
            String password = etPassword.getText().toString();

            // Prijava i validacija kroz ViewModel i servis.
            model.login(identifier, password);
        });
    }

    // ===== Privatne metode =====

    // Prikaz poruke nakon uspesne prijave
    private void showLoginSuccess(View view, UserRole role) {

        if (!isAdded() || getView() != view) {
            return;
        }

        int messageId;

        if (role == UserRole.ADMIN) {
            messageId = R.string.login_admin_success;
        } else {
            messageId = R.string.login_success;
        }

        Toast.makeText(requireContext(),
                messageId,
                Toast.LENGTH_SHORT).show();

        navigateToHome();
    }

    // Neuspesna prijava
    private void handleLoginError(View view, Button btnLogin, TextView tvError, String message) {

        if (!isAdded() || getView() != view) {
            return;
        }

        btnLogin.setEnabled(true);

        if ("INVALID_DATA".equals(message)) {
            tvError.setText(R.string.login_invalid_data);
        } else if ("EMAIL_NOT_VERIFIED".equals(message)) {
            tvError.setText(R.string.login_email_not_verified);
        } else {
            tvError.setText(R.string.login_failed);
        }

        tvError.setVisibility(View.VISIBLE);
    }

    // Otvaranje Home ekrana
    private void navigateToHome() {

        FragmentManager manager = getParentFragmentManager();

        // Brisanje prethodnih fragmenata iz Back Stack-a
        manager.popBackStackImmediate(
                null,
                FragmentManager.POP_BACK_STACK_INCLUSIVE
        );

        manager.beginTransaction()
                .replace(R.id.fragment_container, new HomeFragment())
                .commit();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ===== Tranzicije =====

        // Odlazak na Register - nagore
        MaterialSharedAxis forward =
                new MaterialSharedAxis(MaterialSharedAxis.Y, true);

        forward.setDuration(300);
        setExitTransition(forward);

        // Povratak sa Register ekrana - nadole
        MaterialSharedAxis backward =
                new MaterialSharedAxis(MaterialSharedAxis.Y, false);

        backward.setDuration(300);
        setReenterTransition(backward);
    }

    // Uklanjanje animacije kada se ekran ukloni
    @Override
    public void onDestroyView() {

        View view = getView();

        if (view != null) {
            EntranceMotion.stopLogin(view);
        }

        super.onDestroyView();
    }
}