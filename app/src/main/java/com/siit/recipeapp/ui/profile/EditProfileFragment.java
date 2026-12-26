package com.siit.recipeapp.ui.profile;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.siit.recipeapp.R;
import com.siit.recipeapp.ui.common.DropdownAdapter;
import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.location.Location;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// S1 Omogucava uredjivanje podataka i fotografije sopstvenog profila.
public class EditProfileFragment extends Fragment {

    // Svojstva

    private final Map<String, String> countryOptions = new HashMap<>();
    private Profile currentProfile;
    private String imageUrl = "";
    private Uri selectedPhoto;
    private boolean photoEdited;
    private boolean saving;

    // Veze

    private EditProfileViewModel saveViewModel;
    private ImageView ivAvatar;
    private View btnRemovePhoto;
    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> onPhotoPicked(uri));


    // Constructor

    public EditProfileFragment() {
    }


    // ===== Zivotni ciklus =====

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        saveViewModel = new ViewModelProvider(this).get(EditProfileViewModel.class);

        // Vrati izbor fotografije nakon ponovnog kreiranja ekrana.
        if (savedInstanceState != null) {
            photoEdited = savedInstanceState.getBoolean("photoEdited");
            String photo = savedInstanceState.getString("selectedPhoto");
            selectedPhoto = photo == null ? null : Uri.parse(photo);
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_edit_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Povezivanje kontrola
        TextView tvError = view.findViewById(R.id.tv_edit_profile_error);
        ivAvatar = view.findViewById(R.id.iv_edit_profile_avatar);
        btnRemovePhoto = view.findViewById(R.id.btn_edit_profile_remove_photo);
        MaterialAutoCompleteTextView etCountry = view.findViewById(R.id.et_edit_profile_country);
        Button btnCancel = view.findViewById(R.id.btn_edit_profile_cancel);
        Button btnSave = view.findViewById(R.id.btn_edit_profile_save);

        // Priprema forme i akcija
        currentProfile = null;
        setupCountries(etCountry);
        btnSave.setEnabled(false);
        btnCancel.setOnClickListener(v -> getParentFragmentManager().popBackStack());
        ivAvatar.setOnClickListener(v -> openPhotoPicker());
        btnRemovePhoto.setOnClickListener(v -> removePhoto());
        refreshPhotoPreview();

        String userId = saveViewModel.getOwnerId();
        if (userId == null) {
            ivAvatar.setEnabled(false);
            btnRemovePhoto.setEnabled(false);
            showError(tvError, R.string.edit_profile_not_ready);
            return;
        }

        OnBackPressedCallback back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                // Ne napustamo formu dok traje cuvanje.
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), back);

        // Posmatranje profila i rezultata cuvanja
        observeProfile(view, savedInstanceState == null);
        observeSaveResult(view, back);
        btnSave.setOnClickListener(v -> saveProfile(view));

        saveViewModel.loadProfile();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("photoEdited", photoEdited);
        if (selectedPhoto != null) outState.putString("selectedPhoto", selectedPhoto.toString());
    }

    @Override
    public void onDestroyView() {
        ivAvatar = null;
        btnRemovePhoto = null;
        super.onDestroyView();
    }


    // ===== Ucitavanje profila =====

    private void observeProfile(View view, boolean initializeForm) {
        TextInputEditText etUsername = view.findViewById(R.id.et_edit_profile_username);
        TextView tvError = view.findViewById(R.id.tv_edit_profile_error);
        MaterialAutoCompleteTextView etCountry = view.findViewById(R.id.et_edit_profile_country);
        TextInputEditText etRegion = view.findViewById(R.id.et_edit_profile_region);
        TextInputEditText etCity = view.findViewById(R.id.et_edit_profile_city);
        TextInputEditText etBio = view.findViewById(R.id.et_edit_profile_bio);
        Button btnSave = view.findViewById(R.id.btn_edit_profile_save);

        // Ucitavanje podataka iz lokalne baze
        saveViewModel.getProfile().observe(getViewLifecycleOwner(), profile -> {
            if (profile == null) {
                btnSave.setEnabled(false);
                showError(tvError, R.string.edit_profile_not_ready);
                return;
            }

            if (currentProfile == null) {
                etUsername.setText(profile.getUsername());
                if (initializeForm) {
                    etCountry.setText(findCountryOption(profile.getLocation().getCountry()), false);
                    etRegion.setText(profile.getLocation().getRegion());
                    etCity.setText(profile.getLocation().getCity());
                    etBio.setText(profile.getBiography());
                }
            }

            currentProfile = profile;
            btnSave.setEnabled(!saving);
        });

        // Ucitavanje trenutne profilne slike
        saveViewModel.getImageUrl().observe(getViewLifecycleOwner(), url -> {
            imageUrl = url == null ? "" : url;
            refreshPhotoPreview();
        });
    }


    // ===== Cuvanje profila =====

    private void observeSaveResult(View view, OnBackPressedCallback back) {
        TextView tvError = view.findViewById(R.id.tv_edit_profile_error);
        MaterialAutoCompleteTextView etCountry = view.findViewById(R.id.et_edit_profile_country);
        TextInputEditText etRegion = view.findViewById(R.id.et_edit_profile_region);
        TextInputEditText etCity = view.findViewById(R.id.et_edit_profile_city);
        TextInputEditText etBio = view.findViewById(R.id.et_edit_profile_bio);
        Button btnCancel = view.findViewById(R.id.btn_edit_profile_cancel);
        Button btnSave = view.findViewById(R.id.btn_edit_profile_save);

        // Stanje cuvanja ostaje sacuvano pri rotaciji ekrana.
        saveViewModel.getResult().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;

            // Omoguci kontrole tek kada se cuvanje zavrsi.
            saving = result == EditProfileViewModel.SAVING;
            back.setEnabled(saving);
            btnSave.setEnabled(!saving && currentProfile != null);
            btnCancel.setEnabled(!saving);
            ivAvatar.setEnabled(!saving);
            etCountry.setEnabled(!saving);
            etRegion.setEnabled(!saving);
            etCity.setEnabled(!saving);
            etBio.setEnabled(!saving);
            btnSave.setText(saving ? R.string.edit_profile_saving : R.string.edit_profile_save);
            refreshPhotoPreview();

            if (saving) return;

            saveViewModel.clearResult();
            if (result == EditProfileViewModel.SUCCESS) {
                Toast.makeText(requireContext(), R.string.edit_profile_success, Toast.LENGTH_SHORT).show();
                getParentFragmentManager().popBackStack();
            } else {
                // Fotografija je sacuvana, iako ostali podaci nisu.
                if (result == R.string.edit_profile_data_failed_after_photo) {
                    imageUrl = selectedPhoto == null ? "" : selectedPhoto.toString();
                    photoEdited = false;
                    selectedPhoto = null;
                    refreshPhotoPreview();
                    saveViewModel.loadPhoto();
                }
                showError(tvError, result);
            }
        });
    }

    // Priprema vrednosti iz forme i prosledjivanje ViewModel-u
    private void saveProfile(View view) {

        if (saving || currentProfile == null) return;

        TextView tvError = view.findViewById(R.id.tv_edit_profile_error);
        MaterialAutoCompleteTextView etCountry = view.findViewById(R.id.et_edit_profile_country);
        TextInputEditText etRegion = view.findViewById(R.id.et_edit_profile_region);
        TextInputEditText etCity = view.findViewById(R.id.et_edit_profile_city);
        TextInputEditText etBio = view.findViewById(R.id.et_edit_profile_bio);

        tvError.setVisibility(View.GONE);

        // Odabrana drzava mora postojati u listi opcija.
        String selectedCountry = etCountry.getText().toString().trim();
        String country = "";
        if (!selectedCountry.isEmpty()) {
            country = countryOptions.get(selectedCountry);
            if (country == null) {
                showError(tvError, R.string.edit_profile_invalid_country);
                return;
            }
        }


        // Formiranje profila iz unetih vrednosti
        Location location = new Location(
                country,
                etRegion.getText().toString().trim(),
                etCity.getText().toString().trim(),
                null,
                null);
        Profile profile = new Profile(
                currentProfile.getUserId(),
                currentProfile.getUsername(),
                etBio.getText().toString().trim(),
                location);
        saveViewModel.save(profile, photoEdited, selectedPhoto);
    }


    // ===== Profilna fotografija =====

    private void openPhotoPicker() {
        if (saving) return;

        PickVisualMediaRequest request = new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build();
        pickPhoto.launch(request);
    }

    private void onPhotoPicked(Uri uri) {
        if (uri == null || !isAdded() || saving) return;

        // Zadrzi dozvolu za citanje fotografije do zavrsetka cuvanja.
        try {
            requireContext()
                    .getContentResolver()
                    .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException error) {
            Toast.makeText(requireContext(), R.string.edit_profile_photo_access_error, Toast.LENGTH_SHORT).show();
            return;
        }
        selectedPhoto = uri;
        photoEdited = true;
        refreshPhotoPreview();
    }

    private void removePhoto() {
        if (saving) return;

        selectedPhoto = null;
        photoEdited = true;
        refreshPhotoPreview();
    }

    private void refreshPhotoPreview() {

        if (ivAvatar == null || btnRemovePhoto == null) return;

        String source = imageUrl;
        if (photoEdited) source = selectedPhoto == null ? "" : selectedPhoto.toString();

        Glide.with(this)
                .load(source.isEmpty() ? null : source)
                .placeholder(R.drawable.ic_profile_photo_placeholder)
                .fallback(R.drawable.ic_profile_photo_placeholder)
                .error(R.drawable.ic_profile_photo_placeholder)
                .centerCrop()
                .into(ivAvatar);

        btnRemovePhoto.setVisibility(source.isEmpty() ? View.GONE : View.VISIBLE);

        btnRemovePhoto.setEnabled(!saving);
    }


    // ===== Drzave =====

    // Popunjavanje liste drzava
    private void setupCountries(MaterialAutoCompleteTextView etCountry) {

        List<String> countries = new ArrayList<>();

        for (String code : Locale.getISOCountries()) {

            Locale locale = new Locale.Builder()
                    .setRegion(code)
                    .build();

            String name = locale.getDisplayCountry(Locale.ENGLISH);

            // Zastava i naziv drzave u listi
            String option = CountryFlag.formatCountry(code, name);

            countries.add(option);
            countryOptions.put(option, name);
        }

        // Sortiranje po nazivu drzave
        countries.sort((a, b) -> countryOptions.get(a).compareToIgnoreCase(countryOptions.get(b)));

        DropdownAdapter<String> adapter = new DropdownAdapter<>(requireContext(), countries, true);

        etCountry.setAdapter(adapter);
        etCountry.setDropDownBackgroundResource(R.drawable.bg_dropdown);
        etCountry.setThreshold(1);

        etCountry.setOnClickListener(v -> etCountry.showDropDown());
    }

    // Prikaz postojece drzave iz baze
    private String findCountryOption(String country) {

        if (country == null || country.isEmpty()) return "";

        for (Map.Entry<String, String> entry : countryOptions.entrySet()) {
            if (country.equals(entry.getValue())) {
                return entry.getKey();
            }
        }

        return country;
    }


    // ===== Zajednicke pomocne metode =====

    private void showError(TextView tvError, int messageId) {
        tvError.setText(messageId);
        tvError.setVisibility(View.VISIBLE);
    }
}
