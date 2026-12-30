package com.siit.recipeapp.ui.pantry;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.ingredient.Product;
import com.siit.recipeapp.domain.service.OpenFoodFactsLookupService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

// S2 Cita bar-kod i otvara pregled proizvoda za ostavu
public final class BarcodeScannerFragment extends Fragment {
    private final ExecutorService cameraExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService lookupExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private AtomicBoolean handled;
    private final BarcodeScanner scanner = BarcodeScanning.getClient(new BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E).build());
    private PantryViewModel viewModel;
    private ProcessCameraProvider cameraProvider;
    private PreviewView previewView;
    private TextView status;

    private final androidx.activity.result.ActivityResultLauncher<String> permissionRequest =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startCamera();
                } else {
                    showManualOnly();
                }
            });

    public BarcodeScannerFragment() {
        super(R.layout.fragment_barcode_scanner);
    }

    // ===== Zivotni ciklus =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        viewModel = new ViewModelProvider(
                requireActivity(),
                new PantryViewModelFactory(requireContext())
        ).get(
                PantryViewModelFactory.key(requireContext()),
                PantryViewModel.class
        );
        // Returning from product review creates a new view on the same fragment.
        handled = new AtomicBoolean();
        previewView = root.findViewById(R.id.barcode_preview);
        status = root.findViewById(R.id.barcode_status);
        root.findViewById(R.id.barcode_cancel).setOnClickListener(v -> getParentFragmentManager().popBackStack());
        root.findViewById(R.id.barcode_manual_continue).setOnClickListener(v -> {
            submitManualBarcode(root);
        });
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            permissionRequest.launch(Manifest.permission.CAMERA);
        }
    }

    @Override
    public void onDestroyView() {
        handled = null;
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        previewView = null;
        status = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        scanner.close();
        cameraExecutor.shutdown();
        lookupExecutor.shutdown();
        super.onDestroy();
    }

    // ===== Rucni unos =====

    private void submitManualBarcode(View root) {
        EditText input = root.findViewById(R.id.barcode_manual_input);
        String barcode = input.getText().toString().trim();
        if (barcode.isEmpty()) {
            input.setError(getString(R.string.barcode_required));
            return;
        }
        if (handled.compareAndSet(false, true)) {
            handleBarcode(barcode);
        }
    }

    private void showManualOnly() {
        if (status != null) {
            status.setText(R.string.barcode_camera_unavailable);
        }
    }

    // ===== Kamera i analiza slike =====

    private void startCamera() {
        AtomicBoolean currentScan = handled;
        if (!isAdded() || currentScan == null || currentScan.get()) {
            return;
        }
        status.setText(R.string.barcode_camera_starting);
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(requireContext());
        future.addListener(() -> {
            if (handled != currentScan || currentScan.get()) {
                return;
            }
            try {
                cameraProvider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                analysis.setAnalyzer(cameraExecutor, proxy -> analyze(proxy, currentScan));
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(getViewLifecycleOwner(), CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis);
                status.setText(R.string.barcode_camera_ready);
            } catch (Exception error) {
                showManualOnly();
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analyze(@NonNull ImageProxy proxy, AtomicBoolean currentScan) {
        android.media.Image media = proxy.getImage();
        if (media == null || currentScan.get()) {
            proxy.close();
            return;
        }
        scanner.process(InputImage.fromMediaImage(media, proxy.getImageInfo().getRotationDegrees()))
                .addOnSuccessListener(mainHandler::post, codes -> {
                    if (handled != currentScan || codes.isEmpty()) {
                        return;
                    }
                    String code = codes.get(0).getRawValue();
                    if (code != null && currentScan.compareAndSet(false, true)) {
                        handleBarcode(code);
                    }
                }).addOnCompleteListener(task -> proxy.close());
    }

    // ===== Pretraga i dodavanje proizvoda =====

    private void handleBarcode(String barcode) {
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        if (status != null) {
            status.setText(R.string.barcode_lookup_loading);
        }
        Product existing = viewModel.findProductByBarcode(barcode);
        if (existing != null) {
            addKnownProduct(existing);
            return;
        }
        lookUpProduct(barcode);
    }

    private void addKnownProduct(Product existing) {
        if (viewModel.findItemByProductId(existing.getId()) == null) {
            Bundle args = new Bundle();
            args.putString(PantryProductReviewFragment.ARG_BARCODE, existing.getBarcode());
            args.putString(PantryProductReviewFragment.ARG_SAVED_PRODUCT_ID, existing.getId());
            openProductReview(args);
            return;
        }

        AtomicBoolean currentScan = handled;
        View content = getLayoutInflater().inflate(R.layout.dialog_barcode_package_count, null);
        EditText countField = content.findViewById(R.id.product_package_count);
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.barcode_duplicate_title)
                .setMessage(R.string.barcode_duplicate_message)
                .setView(content)
                .setNegativeButton(R.string.pantry_cancel, (window, which) -> window.cancel())
                .setOnCancelListener(window -> {
                    if (handled != currentScan) {
                        return;
                    }
                    currentScan.set(false);
                    if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED) {
                        startCamera();
                    } else {
                        showManualOnly();
                    }
                })
                .setPositiveButton(R.string.barcode_add_packages, null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            if (handled != currentScan) {
                dialog.dismiss();
                return;
            }
            Integer count = PackageCountInput.read(countField);
            if (count == null) {
                return;
            }
            try {
                viewModel.addPackages(existing, count, null);
            } catch (RuntimeException error) {
                android.util.Log.e("BarcodeScanner", "Could not add packages", error);
                Toast.makeText(requireContext(), R.string.pantry_save_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            Toast.makeText(requireContext(), R.string.barcode_packages_added, Toast.LENGTH_SHORT).show();
            getParentFragmentManager().popBackStack();
        });
    }

    private void lookUpProduct(String barcode) {
        AtomicBoolean currentScan = handled;
        lookupExecutor.execute(() -> {
            OpenFoodFactsLookupService.Result result = new OpenFoodFactsLookupService().lookup(barcode);
            mainHandler.post(() -> {
                if (handled == currentScan) {
                    openProductReview(barcode, result);
                }
            });
        });
    }

    // ===== Otvaranje pregleda proizvoda =====

    private void openProductReview(String barcode, OpenFoodFactsLookupService.Result result) {
        if (!isAdded()) {
            return;
        }
        Bundle args = new Bundle();
        args.putString(PantryProductReviewFragment.ARG_BARCODE, barcode);
        if (result != null) {
            args.putString(PantryProductReviewFragment.ARG_NAME, result.name);
            args.putString(PantryProductReviewFragment.ARG_BRAND, result.brand);
            if (result.packageQuantity != null) {
                args.putDouble(PantryProductReviewFragment.ARG_QUANTITY, result.packageQuantity);
            }
            args.putString(PantryProductReviewFragment.ARG_UNIT, result.unitId);
        }
        openProductReview(args);
    }

    private void openProductReview(Bundle args) {
        PantryProductReviewFragment review = new PantryProductReviewFragment();
        review.setArguments(args);
        getParentFragmentManager().beginTransaction().replace(R.id.fragment_container, review)
                .addToBackStack("pantry-product-review").commit();
    }
}
