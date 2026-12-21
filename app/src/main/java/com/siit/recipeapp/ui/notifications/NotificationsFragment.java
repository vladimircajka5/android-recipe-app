package com.siit.recipeapp.ui.notifications;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.siit.recipeapp.RecipeApplication;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public class NotificationsFragment extends Fragment {
    private final AuthRepository auth = new FirebaseAuthRepository();
    private NotificationsViewModel model;
    private NotificationAdapter adapter;
    private LiveData<List<AppNotification>> notifications;
    private MaterialToolbar toolbar;
    private TabLayout tabs;
    private RecyclerView list;
    private View progress;
    private View emptyLayout;
    private View clearFilters;
    private TextView emptyTitle;
    private TextView emptyDescription;
    private MenuItem filterAction;
    private AlertDialog activeDialog;
    private String ownerId;
    private boolean admin;
    private final ActivityResultLauncher<String>
            notificationPermissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(), granted -> {});

    public NotificationsFragment() {
        super(R.layout.fragment_notifications);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        ownerId = UserDataSession.currentOwnerId(requireContext());
        admin = false;

        setupViews(view);

        if (!activeUser()) {
            render();
            return;
        }

        model = new ViewModelProvider(this).get(
                "notifications:" + ownerId,
                NotificationsViewModel.class);

        model.configureRole(UserRole.USER);

        setupTabs();
        observeNotifications();
        observeErrors();
        checkRole(view);
        requestNotificationPermission();
    }

    private void requestNotificationPermission() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        SharedPreferences preferences =
                requireContext().getSharedPreferences(
                        "app_settings",
                        Context.MODE_PRIVATE);
        boolean requested = preferences.getBoolean(
                "notification_permission_requested",
                false);
        if (requested) {
            return;
        }
        preferences.edit()
                .putBoolean("notification_permission_requested", true)
                .apply();
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

    private void setupViews(View view) {
        toolbar = view.findViewById(R.id.toolbar_notifications);
        tabs = view.findViewById(R.id.tabs_notifications);
        list = view.findViewById(R.id.list_notifications);
        progress = view.findViewById(R.id.progress_notifications);
        emptyLayout = view.findViewById(R.id.layout_notifications_empty);
        emptyTitle = view.findViewById(R.id.tv_notifications_empty_title);
        emptyDescription = view.findViewById(R.id.tv_notifications_empty_description);
        clearFilters = view.findViewById(R.id.btn_notifications_clear);
        toolbar.setNavigationOnClickListener(v -> getParentFragmentManager().popBackStack());
        filterAction = toolbar.getMenu().add(R.string.notifications_filter);
        filterAction.setIcon(R.drawable.ic_filter);
        filterAction.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        filterAction.setOnMenuItemClickListener(item -> {
            showTypeFilter();
            return true;
        });
        adapter = new NotificationAdapter(this::showDetails);

        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        clearFilters.setOnClickListener(v -> resetFilters());
    }

    private void setupTabs() {

        TabLayout.Tab selected = tabs.getTabAt(
                model.statusFilter);

        if (selected != null) {
            selected.select();
        }

        tabs.addOnTabSelectedListener(
                new TabLayout.OnTabSelectedListener() {

                    @Override
                    public void onTabSelected(TabLayout.Tab tab) {

                        if (model == null) {
                            return;
                        }

                        model.statusFilter = tab.getPosition();

                        render();

                        list.scrollToPosition(0);
                    }

                    @Override
                    public void onTabUnselected(TabLayout.Tab tab) {
                    }

                    @Override
                    public void onTabReselected(TabLayout.Tab tab) {
                        list.smoothScrollToPosition(0);
                    }
                });
    }

    private void observeNotifications() {

        if (notifications != null) {
            notifications.removeObservers(
                    getViewLifecycleOwner());
        }

        notifications = model.observeNotifications();

        notifications.observe(
                getViewLifecycleOwner(),
                entries -> render());
    }

    private void observeErrors() {

        model.observeError().observe(
                getViewLifecycleOwner(),
                message -> {

                    if (message != null && activeUser()) {

                        Toast.makeText(
                                requireContext(),
                                message,
                                Toast.LENGTH_SHORT
                        ).show();

                        model.clearError();
                    }
                });
    }

    private void checkRole(View view) {

        auth.getCurrentRole(new AuthRepository.RoleCallback() {

            @Override
            public void onSuccess(UserRole role) {

                if (getView() != view || !activeUser()) {
                    return;
                }

                admin = role == UserRole.ADMIN;

                model.configureRole(role);

                observeNotifications();
                render();
            }

            @Override
            public void onError(String message) {

                if (getView() != view || !activeUser()) {
                    return;
                }

                admin = false;

                Toast.makeText(
                        requireContext(),
                        R.string.notifications_role_error,
                        Toast.LENGTH_SHORT
                ).show();

                render();
            }
        });
    }

    private boolean activeUser() {

        return isAdded()
                && ownerId != null
                && auth.hasVerifiedSession()
                && ownerId.equals(
                UserDataSession.currentOwnerId(requireContext()));
    }

    private void render() {

        if (adapter == null || toolbar == null) {
            return;
        }

        boolean allowed = activeUser() && model != null;

        filterAction.setVisible(allowed);

        tabs.setVisibility(
                allowed ? View.VISIBLE : View.GONE);

        if (!allowed) {

            toolbar.setSubtitle(null);

            progress.setVisibility(View.GONE);
            list.setVisibility(View.GONE);
            emptyLayout.setVisibility(View.VISIBLE);

            emptyTitle.setText(R.string.notifications_title);

            emptyDescription.setText(
                    R.string.notifications_sign_in);

            clearFilters.setVisibility(View.GONE);

            adapter.submitList(Collections.emptyList());

            if (activeDialog != null) {
                activeDialog.dismiss();
            }

            return;
        }

        List<AppNotification> entries =
                notifications == null
                        ? null
                        : notifications.getValue();

        if (entries == null) {

            progress.setVisibility(View.VISIBLE);
            list.setVisibility(View.GONE);
            emptyLayout.setVisibility(View.GONE);

            return;
        }

        progress.setVisibility(View.GONE);

        List<AppNotification> filtered = new ArrayList<>();

        int unread = 0;

        for (AppNotification entry : entries) {

            if (entry.isAdminOnly() && !admin) {
                continue;
            }

            if (!entry.isRead()) {
                unread++;
            }

            if (model.statusFilter == NotificationsViewModel.UNREAD
                    && entry.isRead()) {
                continue;
            }

            if (model.statusFilter == NotificationsViewModel.READ
                    && !entry.isRead()) {
                continue;
            }

            if (model.typeFilter > 0
                    && entry.getType().ordinal()
                    != model.typeFilter - 1) {
                continue;
            }

            filtered.add(entry);
        }

        updateSubtitle(unread);

        adapter.submitList(filtered);

        boolean empty = filtered.isEmpty();

        list.setVisibility(empty ? View.GONE : View.VISIBLE);

        emptyLayout.setVisibility(empty ? View.VISIBLE : View.GONE);

        if (empty) {
            showEmptyState();
        }
    }

    private void updateSubtitle(int unread) {

        String summary = unread == 0
                ? getString(R.string.notifications_all_read)
                : getResources().getQuantityString(
                R.plurals.notifications_unread_count,
                unread,
                unread);

        if (model.typeFilter > 0) {

            String type = getResources()
                    .getStringArray(R.array.notification_types)
                    [model.typeFilter];

            summary = getString(
                    R.string.notifications_filter_summary,
                    type,
                    summary);
        }

        toolbar.setSubtitle(summary);
    }

    private void showEmptyState() {

        boolean filtered =
                model.statusFilter != NotificationsViewModel.ALL
                        || model.typeFilter != 0;

        emptyTitle.setText(filtered
                ? R.string.notifications_filtered_title
                : R.string.notifications_empty_title);

        emptyDescription.setText(filtered
                ? R.string.notifications_filtered_description
                : R.string.notifications_empty_description);

        clearFilters.setVisibility(
                filtered ? View.VISIBLE : View.GONE);
    }

    private void resetFilters() {

        if (model == null) {
            return;
        }

        model.statusFilter = NotificationsViewModel.ALL;
        model.typeFilter = 0;

        TabLayout.Tab first = tabs.getTabAt(0);

        if (first != null) {
            first.select();
        }

        render();
    }

    private void showTypeFilter() {

        if (!activeUser()
                || model == null
                || !isResumed()
                || activeDialog != null) {
            return;
        }

        AlertDialog dialog =
                new MaterialAlertDialogBuilder(requireContext(), R.style.AppDialogTheme)
                        .setTitle(R.string.notifications_filter_type)
                        .setSingleChoiceItems(
                                R.array.notification_types,
                                model.typeFilter,
                                (selectedDialog, which) -> {

                                    if (model != null && activeUser()) {
                                        model.typeFilter = which;
                                        render();
                                        list.scrollToPosition(0);
                                    }

                                    selectedDialog.dismiss();
                                })
                        .setNegativeButton(
                                R.string.notifications_close,
                                null)
                        .create();

        showDialog(dialog);
    }

    private void showDetails(AppNotification entry) {

        if (!activeUser()
                || !isResumed()
                || activeDialog != null
                || !ownerId.equals(entry.getOwnerId())
                || (entry.isAdminOnly() && !admin)) {
            return;
        }

        String type = getResources()
                .getStringArray(R.array.notification_types)
                [entry.getType().ordinal() + 1];

        String body = getString(
                R.string.notification_details,
                type,
                date(entry.getCreatedAt()),
                entry.getMessage(),
                getString(entry.isRead()
                        ? R.string.notifications_read
                        : R.string.notifications_unread),
                entry.getReadAt() == null
                        ? getString(R.string.notifications_not_read)
                        : date(entry.getReadAt()));

        AlertDialog dialog =
                new MaterialAlertDialogBuilder(requireContext(), R.style.AppDialogTheme)
                        .setTitle(entry.getTitle())
                        .setMessage(body)
                        .setNegativeButton(
                                R.string.notifications_close,
                                null)
                        .setPositiveButton(
                                entry.isRead()
                                        ? R.string.notifications_mark_unread
                                        : R.string.notifications_mark_read,
                                (ignored, which) -> {

                                    if (model != null && activeUser()) {
                                        model.setRead(
                                                entry,
                                                !entry.isRead());
                                    }
                                })
                        .create();

        showDialog(dialog);
    }

    private void showDialog(AlertDialog dialog) {

        activeDialog = dialog;

        dialog.setOnDismissListener(ignored -> {

            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });

        dialog.show();
    }

    private String date(long timestamp) {

        return DateFormat.getDateTimeInstance(
                        DateFormat.MEDIUM,
                        DateFormat.SHORT)
                .format(new Date(timestamp));
    }

    @Override
    public void onStart() {
        super.onStart();
        if (model != null && activeUser()) {
            model.startReportListener();
            RecipeApplication application = (RecipeApplication) requireActivity().getApplication();

            application.refreshProposalNotifications();
        }
        render();
    }

    @Override
    public void onStop() {

        if (model != null) {
            model.stopReportListener();
        }

        super.onStop();
    }

    @Override
    public void onDestroyView() {

        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }

        if (list != null) {
            list.setAdapter(null);
        }

        adapter = null;
        model = null;
        notifications = null;
        list = null;
        toolbar = null;
        tabs = null;
        progress = null;
        emptyLayout = null;
        emptyTitle = null;
        emptyDescription = null;
        clearFilters = null;
        filterAction = null;
        ownerId = null;
        admin = false;

        super.onDestroyView();
    }
}