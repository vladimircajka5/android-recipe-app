package com.siit.recipeapp.ui.profile;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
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
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.siit.recipeapp.R;
import com.siit.recipeapp.ui.common.DropdownAdapter;
import com.siit.recipeapp.RecipeApplication;
import com.siit.recipeapp.data.local.RecipeDatabase;
import com.siit.recipeapp.data.local.entity.UserProfileEntity;
import com.siit.recipeapp.data.model.account.Profile;
import com.siit.recipeapp.data.model.location.Location;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.ProfileImageRepository;
import com.siit.recipeapp.domain.service.ProfileService;
import com.siit.recipeapp.domain.validation.ProfileValidator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class EditProfileFragment extends Fragment {

    // Svojstva

    private final Map<String, String> countryOptions = new HashMap<>();
    private UserProfileEntity currentProfile;
    private String imageUrl = "";
    private Uri selectedPhoto;
    private boolean photoEdited;
    private boolean saving;

    // Veze

    private ProfileService profileService;
    private SaveViewModel saveViewModel;
    private ImageView ivAvatar;
    private View btnRemovePhoto;
    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), this::onPhotoPicked);


    // Constructor

    public EditProfileFragment() {
    }


    // ===== Zivotni ciklus =====

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_edit_profile, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        saveViewModel = new ViewModelProvider(this).get(SaveViewModel.class);
        if (savedInstanceState != null) {
            photoEdited = savedInstanceState.getBoolean("photoEdited");
            String photo = savedInstanceState.getString("selectedPhoto");
            selectedPhoto = photo == null ? null : Uri.parse(photo);
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        TextInputEditText etUsername = view.findViewById(R.id.et_edit_profile_username);
        TextView tvError = view.findViewById(R.id.tv_edit_profile_error);
        ivAvatar = view.findViewById(R.id.iv_edit_profile_avatar);
        btnRemovePhoto = view.findViewById(R.id.btn_edit_profile_remove_photo);
        MaterialAutoCompleteTextView etCountry = view.findViewById(R.id.et_edit_profile_country);
        TextInputEditText etRegion = view.findViewById(R.id.et_edit_profile_region);
        TextInputEditText etCity = view.findViewById(R.id.et_edit_profile_city);
        TextInputEditText etBio = view.findViewById(R.id.et_edit_profile_bio);
        Button btnCancel = view.findViewById(R.id.btn_edit_profile_cancel);
        Button btnSave = view.findViewById(R.id.btn_edit_profile_save);

        currentProfile = null;
        setupCountries(etCountry);
        btnSave.setEnabled(false);
        btnCancel.setOnClickListener(v -> getParentFragmentManager().popBackStack());
        ivAvatar.setOnClickListener(v -> openPhotoPicker());
        btnRemovePhoto.setOnClickListener(v -> removePhoto());
        refreshPhotoPreview();

        String userId = UserDataSession.currentOwnerId(requireContext());
        if (userId == null) {
            ivAvatar.setEnabled(false);
            btnRemovePhoto.setEnabled(false);
            showError(tvError, R.string.edit_profile_not_ready);
            return;
        }

        profileService = AppRepositories.createProfileService(requireContext().getApplicationContext());
        RecipeDatabase database = RecipeDatabase.getInstance(requireContext());

        OnBackPressedCallback back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                // Ne napustamo formu dok traje cuvanje.
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), back);

        // Ucitavanje podataka iz lokalne baze
        database.userProfileDao().observeProfile(userId).observe(getViewLifecycleOwner(), profile -> {
            if (profile == null) {
                btnSave.setEnabled(false);
                showError(tvError, R.string.edit_profile_not_ready);
                return;
            }

            if (currentProfile == null) {
                etUsername.setText(profile.username);
                if (savedInstanceState == null) {
                    etCountry.setText(findCountryOption(profile.country), false);
                    etRegion.setText(profile.region);
                    etCity.setText(profile.city);
                    etBio.setText(profile.biography);
                }
            }

            currentProfile = profile;
            btnSave.setEnabled(!saving);
        });

        // Ucitavanje trenutne profilne slike
        profileService.loadImageUrl(userId, new ProfileImageRepository.LoadCallback() {
            @Override
            public void onSuccess(String url) {
                if (!isAdded() || getView() != view) return;
                imageUrl = url == null ? "" : url;
                refreshPhotoPreview();
            }

            @Override
            public void onError(String message) {
                // Tekstualni profil i dalje moze da se uredjuje.
            }
        });

        // Stanje cuvanja ostaje sacuvano pri rotaciji ekrana.
        saveViewModel.getResult().observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            saving = result == SaveViewModel.SAVING;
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
            if (result == SaveViewModel.SUCCESS) {
                Toast.makeText(requireContext(), R.string.edit_profile_success, Toast.LENGTH_SHORT).show();
                getParentFragmentManager().popBackStack();
            } else {
                if (result == R.string.edit_profile_data_failed_after_photo) {
                    imageUrl = selectedPhoto == null ? "" : selectedPhoto.toString();
                    photoEdited = false;
                    selectedPhoto = null;
                    refreshPhotoPreview();
                    profileService.loadImageUrl(userId, new ProfileImageRepository.LoadCallback() {
                        @Override
                        public void onSuccess(String url) {
                            if (!isAdded() || getView() != view) return;
                            imageUrl = url == null ? "" : url;
                            refreshPhotoPreview();
                        }
                        @Override
                        public void onError(String message) { }
                    });
                }
                showError(tvError, result);
            }
        });

        btnSave.setOnClickListener(v -> {
            if (saving || currentProfile == null) return;
            tvError.setVisibility(View.GONE);
            String selectedCountry = etCountry.getText().toString().trim();
            String country = "";
            if (!selectedCountry.isEmpty()) {
                country = countryOptions.get(selectedCountry);
                if (country == null) {
                    showError(tvError, R.string.edit_profile_invalid_country);
                    return;
                }
            }

            Location location = new Location(
                    country,
                    etRegion.getText().toString().trim(),
                    etCity.getText().toString().trim(),
                    null,
                    null
            );
            Profile profile = new Profile(etBio.getText().toString().trim(), location);
            if (!ProfileValidator.isValid(profile)) {
                showError(tvError, R.string.edit_profile_invalid_data);
                return;
            }

            saveViewModel.save(profileService, userId, currentProfile.username, profile,
                    photoEdited, selectedPhoto);
        });

        ((RecipeApplication) requireActivity().getApplication()).syncSignedInUser();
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


    // ===== Profilna fotografija =====

    private void openPhotoPicker() {
        if (saving) return;
        pickPhoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
    }

    private void onPhotoPicked(Uri uri) {
        if (uri == null || !isAdded() || saving) return;
        try {
            requireContext().getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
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

        if (ivAvatar == null || btnRemovePhoto == null) {
            return;
        }

        String source = photoEdited
                ? (selectedPhoto == null ? "" : selectedPhoto.toString())
                : imageUrl;

        Glide.with(this)
                .load(source.isEmpty() ? null : source)
                .placeholder(R.drawable.ic_profile_photo_placeholder)
                .fallback(R.drawable.ic_profile_photo_placeholder)
                .error(R.drawable.ic_profile_photo_placeholder)
                .centerCrop()
                .into(ivAvatar);

        btnRemovePhoto.setVisibility(
                source.isEmpty() ? View.GONE : View.VISIBLE);

        btnRemovePhoto.setEnabled(!saving);
    }


    // ===== Privatne metode =====

    // Popunjavanje liste drzava
    private void setupCountries(MaterialAutoCompleteTextView etCountry) {

        List<String> countries = new ArrayList<>();

        for (String code : Locale.getISOCountries()) {

            Locale locale = new Locale.Builder()
                    .setRegion(code)
                    .build();

            String name = locale.getDisplayCountry(Locale.ENGLISH);

            int first = 0x1F1E6 + code.charAt(0) - 'A';
            int second = 0x1F1E6 + code.charAt(1) - 'A';

            String flag = new String(Character.toChars(first))
                    + new String(Character.toChars(second));

            String option = flag + " " + name;

            countries.add(option);
            countryOptions.put(option, name);
        }

        // Sortiranje po nazivu drzave
        countries.sort((a, b) ->
                countryOptions.get(a).compareToIgnoreCase(countryOptions.get(b)));

        DropdownAdapter<String> adapter = new DropdownAdapter<>(requireContext(), countries, true);

        etCountry.setAdapter(adapter);
        etCountry.setDropDownBackgroundResource(R.drawable.bg_dropdown);
        etCountry.setThreshold(1);

        etCountry.setOnClickListener(v -> etCountry.showDropDown());
    }

    // Prikaz postojece drzave iz baze
    private String findCountryOption(String country) {

        if (country == null || country.isEmpty()) {
            return "";
        }

        for (Map.Entry<String, String> entry : countryOptions.entrySet()) {
            if (country.equals(entry.getValue())) {
                return entry.getKey();
            }
        }

        return country;
    }

    private void showError(TextView tvError, int messageId) {
        tvError.setText(messageId);
        tvError.setVisibility(View.VISIBLE);
    }


    // ===== Cuvanje =====

    public static class SaveViewModel extends ViewModel {
        private static final int SAVING = -1;
        private static final int SUCCESS = 0;
        private final MutableLiveData<Integer> result = new MutableLiveData<>();

        public LiveData<Integer> getResult() {
            return result;
        }

        public void clearResult() {
            result.setValue(null);
        }

        public void save(ProfileService service, String ownerId, String username, Profile profile,
                         boolean photoEdited, Uri photo) {
            if (Integer.valueOf(SAVING).equals(result.getValue())) return;
            result.setValue(SAVING);
            new Thread(() -> {
                if (photoEdited) {
                    try {
                        service.saveProfilePhoto(ownerId, photo);
                    } catch (Exception error) {
                        Log.w("EditProfile", "Profile photo save failed", error);
                        result.postValue(R.string.edit_profile_photo_save_failed);
                        return;
                    }
                }
                try {
                    service.updateProfile(username, profile);
                    result.postValue(SUCCESS);
                } catch (RuntimeException error) {
                    Log.w("EditProfile", "Profile data save failed", error);
                    result.postValue(photoEdited ? R.string.edit_profile_data_failed_after_photo
                            : R.string.edit_profile_save_failed);
                }
            }).start();
        }
    }
}
