package com.siit.recipeapp.ui.cooking;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import androidx.core.widget.NestedScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.media.MediaAsset;
import com.siit.recipeapp.data.model.recipe.Recipe;
import com.siit.recipeapp.data.model.recipe.RecipeStep;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.ui.recipe.RecipeDetailViewModel;
import com.siit.recipeapp.domain.service.ReportService;
import com.siit.recipeapp.ui.report.ReportUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// S1 Prikazuje korake pripreme i upravlja navigacijom tokom kuvanja.
public class CookingFragment extends Fragment implements SensorEventListener {

    // Konstante i argumenti

    private static final String ARG_RECIPE_ID = "recipe_id";
    private static final String ARG_SAVED = "saved_recipe";
    private static final float MIN_LIGHT_BASELINE = 0.5f;
    private static final float LIGHT_NEAR_RATIO = 0.60f;
    private static final float LIGHT_FAR_RATIO = 0.80f;
    private static final long MIN_LIGHT_GESTURE_NS = 120_000_000L;
    private static final long LONG_PROXIMITY_NS = 3_000_000_000L;


    // Svojstva

    private Recipe recipe;
    private final List<RecipeStep> steps = new ArrayList<>();

    // Senzor blizine
    private SensorManager sensorManager;
    private Sensor proximitySensor;
    private boolean proximityFarSeen;
    private long proximityStart = -1;
    private int proximityPage;
    private Sensor navigationSensor;
    private float lightBaseline = -1f;
    private boolean lightCovered;
    private AlertDialog exitDialog;
    private boolean finishConfirmation;
    private boolean closing;
    private final List<String> photoUrls = new ArrayList<>();
    private int photoIndex;
    private Runnable stopPhotoModeration;
    private Set<String> removedPhotos = Set.of();
    private boolean photoReportingAvailable;

    // Veze

    private RecipeDetailViewModel model;
    private CookingViewModel cookingModel;

    // Osvezavanje prikaza tajmera na glavnoj niti.
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable timerTick = new Runnable() {
        @Override
        public void run() {
            renderTimers();
            if (isResumed()) timerHandler.postDelayed(this, 1000L);
        }
    };
    private final ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (isAdded()) Toast.makeText(requireContext(), granted
                                ? R.string.cooking_timer_retry_start : R.string.cooking_timer_notification_required,
                        Toast.LENGTH_SHORT).show();
            });


    // Constructor

    public CookingFragment() {
        super(R.layout.fragment_cooking);
    }

    public static CookingFragment newInstance(String recipeId, boolean saved) {
        CookingFragment fragment = new CookingFragment();
        Bundle arguments = new Bundle();
        arguments.putString(ARG_RECIPE_ID, recipeId);
        arguments.putBoolean(ARG_SAVED, saved);
        fragment.setArguments(arguments);
        return fragment;
    }


    // ===== Lifecycle =====

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        super.onViewCreated(root, state);
        Bundle arguments = requireArguments();
        String recipeId = arguments.getString(ARG_RECIPE_ID);
        boolean saved = arguments.getBoolean(ARG_SAVED);
        // Obnavljanje prethodno sacuvane sesije
        cookingModel = new ViewModelProvider(this).get(CookingViewModel.class);
        cookingModel.openSession(recipeId);

        configureControls(root);

        // Ucitavanje recepta
        model = new ViewModelProvider(this).get(RecipeDetailViewModel.class);
        model.state().observe(getViewLifecycleOwner(), detail -> bindRecipe(root, detail));
        model.load(saved ? recipeId : null, saved ? null : recipeId, null);

        observePhotoModeration(root, recipeId); // S2
    }


    @Override
    public void onResume() {
        super.onResume();
        timerHandler.removeCallbacks(timerTick);
        renderTimers();
        timerHandler.postDelayed(timerTick, 1000L);

        startNavigationSensor();
    }

    @Override
    public void onPause() {
        timerHandler.removeCallbacks(timerTick);
        if (sensorManager != null) sensorManager.unregisterListener(this);
        proximityFarSeen = false;
        proximityStart = -1;
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        timerHandler.removeCallbacks(timerTick);
        if (exitDialog != null) {
            exitDialog.dismiss();
            exitDialog = null;
        }
        finishConfirmation = false;
        proximityStart = -1;
        // S2 Prekid pracenja moderacije fotografija
        if (stopPhotoModeration != null) {
            stopPhotoModeration.run();
            stopPhotoModeration = null;
        }
        removedPhotos = Set.of();
        photoReportingAvailable = false;
        clearPhotos(requireView());
        super.onDestroyView();
    }


    // ===== Inicijalizacija i ucitavanje =====

    private void configureControls(View root) {
        root.findViewById(R.id.btn_cooking_timer_start).setOnClickListener(v -> startCurrentTimer());
        root.findViewById(R.id.btn_cooking_timer_cancel).setOnClickListener(v -> cancelCurrentTimer());

        CookingSwipeScrollView scroll = root.findViewById(R.id.scroll_cooking_content);
        scroll.setSwipeActions(() -> nextPage(), () -> previousPage());

        root.findViewById(R.id.btn_cooking_minimize).setOnClickListener(v -> minimizeCooking());
        root.findViewById(R.id.btn_cooking_stop).setOnClickListener(v -> confirmExit());
        root.findViewById(R.id.btn_cooking_finish).setOnClickListener(v -> confirmFinish());
        root.findViewById(R.id.btn_cooking_photo_previous).setOnClickListener(v -> changePhoto(-1));
        root.findViewById(R.id.btn_cooking_photo_next).setOnClickListener(v -> changePhoto(1));
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(),
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        minimizeCooking();
                    }
                });

        root.findViewById(R.id.btn_cooking_previous).setOnClickListener(v -> previousPage());
        root.findViewById(R.id.btn_cooking_next).setOnClickListener(v -> nextPage());
    }

    private void bindRecipe(View root, RecipeDetailViewModel.State detail) {
        if (closing) return;

        // Ucitavanje ili nedostupan recept
        if (detail.notice != 0 || detail.recipe == null) {
            recipe = null;
            steps.clear();
            showNotice(root, detail.notice == 0 ? R.string.cooking_loading : detail.notice);
            return;
        }

        // Priprema uredjenih koraka
        recipe = detail.recipe;
        steps.clear();
        if (recipe.getSteps() != null) {
            for (RecipeStep step : recipe.getSteps()) {
                if (step != null) steps.add(step);
            }
        }
        steps.sort((first, second) -> Integer.compare(first.getPosition(), second.getPosition()));
        if (steps.isEmpty()) {
            recipe = null;
            showNotice(root, R.string.cooking_no_steps);
            return;
        }

        // Obnova napretka i prikaz
        int page = Math.max(1, Math.min(cookingModel.getPage(), steps.size()));
        cookingModel.savePage(page);
        model.recordCookingStart(recipe); // S3 Evidentiranje ulaska u rezim kuvanja
        renderPage();
    }


    // ===== Navigacija =====

    private boolean canNavigate() {
        return !closing && isResumed() && getView() != null && recipe != null
                && (exitDialog == null || !exitDialog.isShowing());
    }

    private void sensorNext() {
        if (!canNavigate()) return;

        RecipeStep step = currentTimedStep();

        if (step != null && cookingModel.getTimers().getBundle(timerKey(step)) == null) {
            startCurrentTimer();
            return;
        }

        if (cookingModel.getPage() == steps.size()) confirmFinish();
        else nextPage();
    }

    private void previousPage() {
        if (!canNavigate() || cookingModel.getPage() <= 1) return;
        proximityStart = -1;
        cookingModel.savePage(cookingModel.getPage() - 1);
        renderPage();
        scrollToTop();
    }

    private void nextPage() {
        if (!canNavigate() || cookingModel.getPage() >= steps.size()) return;
        proximityStart = -1;
        cookingModel.savePage(cookingModel.getPage() + 1);
        renderPage();
        scrollToTop();
    }

    private void scrollToTop() {
        CookingSwipeScrollView scroll = requireView().findViewById(R.id.scroll_cooking_content);
        scroll.scrollTo(0, 0);
        NestedScrollView stepScroll = requireView().findViewById(R.id.scroll_cooking_step);
        stepScroll.scrollTo(0, 0);
    }

    private void confirmExit() {
        if (exitDialog != null && exitDialog.isShowing()) return;
        proximityStart = -1;
        if (recipe == null) {
            closeCooking(R.string.cooking_stopped);
            return;
        }
        exitDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.cooking_stop_title)
                .setMessage(R.string.cooking_stop_message)
                .setNegativeButton(R.string.cooking_exit_cancel, null)
                .setPositiveButton(R.string.cooking_stop, (dialog, which) -> closeCooking(R.string.cooking_stopped))
                .create();
        exitDialog.setOnDismissListener(dialog -> exitDialog = null);
        exitDialog.show();
    }

    private void confirmFinish() {
        if (!canNavigate()) return;
        proximityStart = -1;
        finishConfirmation = true;
        exitDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.cooking_timer_finish_title)
                .setMessage(R.string.cooking_timer_finish_message)
                .setNegativeButton(R.string.cooking_timer_finish_cancel, null)
                .setPositiveButton(R.string.cooking_timer_finish_confirm, (dialog, which) -> finishCooking())
                .create();
        exitDialog.setOnDismissListener(dialog -> {
            finishConfirmation = false;
            proximityStart = -1;
            exitDialog = null;
        });
        exitDialog.show();
    }

    // Privremeni izlaz; AlarmManager i dalje izvrsava zakazane tajmere.
    private void minimizeCooking() {
        if (closing || getParentFragmentManager().isStateSaved()) return;
        closing = true;
        proximityStart = -1;
        getParentFragmentManager().popBackStack();
    }

    // Potvrda zavrsetka kuvanja
    private void finishCooking() {

        if (closing || recipe == null || getParentFragmentManager().isStateSaved()) return;

        closeCooking(R.string.cooking_finished);
    }

    private void closeCooking(int message) {

        if (closing || getParentFragmentManager().isStateSaved()) return;

        closing = true;
        proximityStart = -1;

        timerHandler.removeCallbacks(timerTick);
        cookingModel.finishSession();

        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();

        getParentFragmentManager().popBackStack();
    }


    // ===== Senzorska navigacija =====

    private void startNavigationSensor() {
        // Reset stanja i izbor dostupnog senzora
        proximityFarSeen = false;
        proximityStart = -1;
        lightBaseline = -1f;
        lightCovered = false;
        navigationSensor = null;
        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager == null) return;

        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        Sensor lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
        boolean virtualProximity = proximitySensor == null
                || proximitySensor.getName().toLowerCase(Locale.ROOT).contains("protos");

        if (virtualProximity && registerNavigationSensor(lightSensor)) return;
        if (registerNavigationSensor(proximitySensor)) return;
        registerNavigationSensor(lightSensor);
    }

    private boolean registerNavigationSensor(Sensor sensor) {
        if (sensor == null) return false;
        boolean registered = sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
        if (registered) navigationSensor = sensor;
        return registered;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!isResumed() || navigationSensor == null || event.values.length == 0) return;
        if (event.sensor.getType() != navigationSensor.getType()) return;

        boolean near;
        boolean light = event.sensor.getType() == Sensor.TYPE_LIGHT;
        if (light) {
            Boolean covered = detectLightCover(event.values[0]);
            if (covered == null) return;
            near = covered;
        } else {
            float threshold = Math.min(5f, event.sensor.getMaximumRange());
            near = event.values[0] < threshold;
        }
        handleSensorGesture(near, event.timestamp, light);
    }

    private Boolean detectLightCover(float lux) {
        // Pocetna referentna osvetljenost
        if (lightBaseline < 0) {
            if (lux < MIN_LIGHT_BASELINE) return null;
            lightBaseline = lux;
            return false;
        }
        // Razliciti pragovi pokrivanja i otkrivanja sprecavaju visestruke pokrete.
        if (lightCovered) {
            if (lux >= lightBaseline * LIGHT_FAR_RATIO) {
                lightCovered = false;
                lightBaseline = lux;
            }
        } else {
            if (lux <= lightBaseline * LIGHT_NEAR_RATIO) {
                lightCovered = true;
            } else {
                lightBaseline = lightBaseline * 0.9f + lux * 0.1f;
            }
        }
        return lightCovered;
    }

    private boolean canHandleSensorGesture() {
        if (canNavigate()) return true;
        return !closing && isResumed() && getView() != null && recipe != null
                && finishConfirmation && exitDialog != null && exitDialog.isShowing();
    }

    private void handleSensorGesture(boolean near, long timestamp, boolean light) {
        // Pocetak pokreta
        if (near) {
            if (proximityFarSeen && proximityStart < 0 && canHandleSensorGesture()) {
                proximityStart = timestamp;
                proximityPage = cookingModel.getPage();
            }
            proximityFarSeen = false;
            return;
        }
        // Kraj pokreta i provera trajanja
        long start = proximityStart;
        proximityStart = -1;
        proximityFarSeen = true;
        if (start < 0 || !canHandleSensorGesture() || proximityPage != cookingModel.getPage()) return;
        long duration = timestamp - start;
        if (duration < 0 || (light && duration < MIN_LIGHT_GESTURE_NS)) return;
        boolean longGesture = duration > LONG_PROXIMITY_NS;
        if (finishConfirmation && exitDialog != null && exitDialog.isShowing()) {
            int button = longGesture ? AlertDialog.BUTTON_NEGATIVE : AlertDialog.BUTTON_POSITIVE;
            exitDialog.getButton(button).performClick();
            return;
        }
        if (longGesture) previousPage();
        else sensorNext();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // Promena preciznosti ne utice na navigaciju.
    }


    // ===== Tajmeri =====

    private RecipeStep currentTimedStep() {
        int page = cookingModel.getPage();
        if (recipe == null || page <= 0 || page > steps.size()) return null;
        RecipeStep step = steps.get(page - 1);
        Integer minutes = step.getDurationMinutes();
        return minutes != null && minutes > 0 ? step : null;
    }

    private String timerKey(RecipeStep step) {
        return String.valueOf(step.getPosition());
    }

    private boolean startCurrentTimer() {
        RecipeStep step = currentTimedStep();
        if (!canNavigate() || step == null) return false;
        String key = timerKey(step);
        Bundle previous = cookingModel.getTimers().getBundle(key);
        if (previous != null && cookingModel.remainingMillis(previous.getLong("deadline")) > 0) return true;

        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
            return false;
        }
        if (!cookingModel.canSchedule()) {
            proximityStart = -1;
            exitDialog = new MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.cooking_timer_exact_permission)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.cooking_timer_settings, (dialog, which) -> {
                        try {
                            startActivity(cookingModel.permissionIntent());
                        } catch (RuntimeException exception) {
                            Toast.makeText(requireContext(), R.string.cooking_timer_start_failed,
                                    Toast.LENGTH_SHORT).show();
                        }
                    }).create();
            exitDialog.setOnDismissListener(dialog -> exitDialog = null);
            exitDialog.show();
            return false;
        }

        // Zakazivanje i cuvanje tajmera
        try {
            cookingModel.startTimer(recipe, step);
            renderTimers();
            String message = getString(R.string.cooking_timer_started, cookingModel.getPage());
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            return true;
        } catch (RuntimeException exception) {
            Toast.makeText(requireContext(), R.string.cooking_timer_start_failed, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private void cancelCurrentTimer() {
        RecipeStep step = currentTimedStep();
        if (!canNavigate() || step == null) return;
        Bundle timer = cookingModel.getTimers().getBundle(timerKey(step));
        if (timer == null || cookingModel.remainingMillis(timer.getLong("deadline")) == 0) return;
        cookingModel.cancelTimer(timer);
        renderTimers();
    }

    private void renderTimers() {
        View root = getView();
        if (root == null || cookingModel == null) return;

        RecipeStep step = currentTimedStep();
        View panel = root.findViewById(R.id.ll_cooking_timer);
        panel.setVisibility(step == null ? View.GONE : View.VISIBLE);
        if (step != null) renderCurrentTimer(root, step);

        renderActiveTimers(root);
    }

    private void renderCurrentTimer(View root, RecipeStep step) {
        Bundle timer = cookingModel.getTimers().getBundle(timerKey(step));
        long deadline = timer == null ? -1L : timer.getLong("deadline");
        long remaining = cookingModel.remainingMillis(deadline);
        boolean running = remaining > 0;
        boolean finished = timer != null && deadline > 0 && !running;
        long display = step.getDurationMinutes() * 60_000L;
        int status = R.string.cooking_timer_ready;
        if (finished) {
            display = 0;
            status = R.string.cooking_timer_done;
        }
        if (running) {
            display = remaining;
            status = R.string.cooking_timer_running;
        }
        text(root, R.id.tv_cooking_timer_remaining).setText(formatTimer(display));
        text(root, R.id.tv_cooking_timer_status).setText(status);
        Button start = root.findViewById(R.id.btn_cooking_timer_start);
        start.setVisibility(running ? View.GONE : View.VISIBLE);
        start.setText(finished ? R.string.cooking_timer_restart : R.string.cooking_timer_start);
        root.findViewById(R.id.btn_cooking_timer_cancel).setVisibility(running ? View.VISIBLE : View.GONE);
    }

    private void renderActiveTimers(View root) {
        StringBuilder active = new StringBuilder();
        List<String> keys = new ArrayList<>(cookingModel.getTimers().keySet());
        keys.sort((first, second) -> Integer.compare(Integer.parseInt(first), Integer.parseInt(second)));
        for (String key : keys) {
            Bundle timer = cookingModel.getTimers().getBundle(key);
            if (timer == null) continue;
            long remaining = cookingModel.remainingMillis(timer.getLong("deadline"));
            if (remaining == 0) continue;
            if (active.length() > 0) active.append('\n');
            active.append(getString(R.string.cooking_timer_active_item, timer.getInt("page"),
                    timer.getString("title"), formatTimer(remaining)));
        }
        root.findViewById(R.id.ll_cooking_active_timers).setVisibility(
                active.length() == 0 ? View.GONE : View.VISIBLE);
        text(root, R.id.tv_cooking_active_timers).setText(active);
    }

    private String formatTimer(long millis) {
        long seconds = (millis + 999L) / 1000L;
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }


    // ===== Prikaz =====

    private void showNotice(View root, int message) {
        clearPhotos(root);
        text(root, R.id.tv_cooking_notice).setText(message);
        root.findViewById(R.id.tv_cooking_notice).setVisibility(View.VISIBLE);
        root.findViewById(R.id.ll_cooking_content).setVisibility(View.GONE);
        root.findViewById(R.id.ll_cooking_navigation).setVisibility(View.GONE);
        root.findViewById(R.id.btn_cooking_finish).setEnabled(false);
        renderTimers();
    }

    private void renderPage() {
        int page = cookingModel.getPage();
        View root = requireView();
        root.findViewById(R.id.tv_cooking_notice).setVisibility(View.GONE);
        root.findViewById(R.id.ll_cooking_content).setVisibility(View.VISIBLE);
        root.findViewById(R.id.ll_cooking_navigation).setVisibility(View.VISIBLE);
        text(root, R.id.tv_cooking_recipe_name).setText(recipe.getTitle());

        bindStep(root, steps.get(page - 1));

        root.findViewById(R.id.btn_cooking_finish).setEnabled(true);
        root.findViewById(R.id.btn_cooking_previous).setVisibility(page > 1 ? View.VISIBLE : View.INVISIBLE);
        root.findViewById(R.id.btn_cooking_next).setVisibility(page < steps.size() ? View.VISIBLE : View.INVISIBLE);
        renderTimers();
    }

    private void bindStep(View root, RecipeStep step) {
        text(root, R.id.tv_cooking_step_counter).setText(getString(
                R.string.cooking_step_counter, cookingModel.getPage(), steps.size()));
        text(root, R.id.tv_cooking_step_title).setText(step.getTitle());
        text(root, R.id.tv_cooking_step_description).setText(step.getDescription());

        TextView type = text(root, R.id.tv_cooking_step_type);
        if (step.getPreparationType() == null) {
            type.setVisibility(View.GONE);
        } else {
            String name = step.getPreparationType().name().replace('_', ' ').toLowerCase(Locale.ROOT);
            name = name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
            type.setText(name);
            type.setVisibility(View.VISIBLE);
        }

        TextView duration = text(root, R.id.tv_cooking_step_duration);
        if (step.getDurationMinutes() == null) {
            duration.setVisibility(View.GONE);
        } else {
            duration.setText(getString(R.string.search_result_duration, step.getDurationMinutes()));
            duration.setVisibility(View.VISIBLE);
        }
        root.findViewById(R.id.card_cooking_metadata).setVisibility(
                step.getPreparationType() == null && step.getDurationMinutes() == null ? View.GONE : View.VISIBLE);
        bindPhotos(root, step, null);
    }

    private void bindPhotos(View root, RecipeStep step, @Nullable String selectedPhoto) {
        clearPhotos(root);
        if (step.getPhotos() != null) {
            for (MediaAsset photo : step.getPhotos()) {
                if (photo == null || photo.getUri() == null || photo.getUri().isBlank()) continue;
                // S2 Izostavljanje moderisanih fotografija
                String targetId = ReportTarget.recipeStepPhotoTargetId(recipe.getId(), photo.getUri());
                if (targetId == null || !removedPhotos.contains(targetId)) {
                    photoUrls.add(photo.getUri());
                }
            }
        }
        boolean hasPhotos = !photoUrls.isEmpty();
        root.findViewById(R.id.scroll_cooking_photos).setVisibility(hasPhotos ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.cooking_step_divider).setVisibility(hasPhotos ? View.GONE : View.VISIBLE);
        int arrows = photoUrls.size() > 1 ? View.VISIBLE : View.GONE;
        root.findViewById(R.id.btn_cooking_photo_previous).setVisibility(arrows);
        root.findViewById(R.id.btn_cooking_photo_next).setVisibility(arrows);
        if (hasPhotos) {
            photoIndex = Math.max(0, photoUrls.indexOf(selectedPhoto));
            showPhoto(root);
        }
    }

    private void changePhoto(int direction) {
        if (photoUrls.size() < 2 || getView() == null) return;
        photoIndex = (photoIndex + direction + photoUrls.size()) % photoUrls.size();
        showPhoto(requireView());
    }

    private void showPhoto(View root) {
        ImageView image = root.findViewById(R.id.iv_cooking_step_photo);
        String url = photoUrls.get(photoIndex);
        Glide.with(this).load(url).into(image);
        // S2 Prijavljivanje fotografije
        ReportUi.bindPhotoReport((MainActivity) requireActivity(), image,
                photoReportingAvailable ? ReportTarget.recipeStepPhotoTargetId(recipe.getId(), url) : null);
    }

    private void clearPhotos(View root) {
        ImageView image = root.findViewById(R.id.iv_cooking_step_photo);
        Glide.with(this).clear(image);
        ReportUi.bindPhotoReport((MainActivity) requireActivity(), image, null);
        photoUrls.clear();
        photoIndex = 0;
    }

    private TextView text(View root, int id) {
        return root.findViewById(id);
    }

    // ===== S2 Report =====

    private void observePhotoModeration(View root, String recipeId) {
        ReportService reports = ReportUi.serviceIfConfigured(requireContext());
        if (reports != null) {
            stopPhotoModeration = reports.observeRemovedRecipePhotos(recipeId, (removed, available) -> {
                if (getView() != root || closing
                        || (photoReportingAvailable == available && removedPhotos.equals(removed))) {
                    return;
                }
                removedPhotos = removed;
                photoReportingAvailable = available;
                if (recipe != null && !steps.isEmpty()) {
                    String selectedPhoto = photoUrls.isEmpty() ? null : photoUrls.get(photoIndex);
                    bindPhotos(root, steps.get(cookingModel.getPage() - 1), selectedPhoto);
                }
            });
        }
    }
}
