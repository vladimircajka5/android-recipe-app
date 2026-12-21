package com.siit.recipeapp.ui.notifications;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.notification.NotificationType;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class NotificationsFragment extends Fragment {

    private final AuthRepository auth = new FirebaseAuthRepository();

    private final List<AppNotification> visible = new ArrayList<>();

    private NotificationsViewModel model;
    private NotificationAdapter adapter;

    private LiveData<List<AppNotification>> notifications;

    private ListView list;
    private View controls;
    private Spinner statusFilter;
    private Spinner typeFilter;
    private AlertDialog activeDialog;

    private String ownerId;
    private boolean admin;

    public NotificationsFragment() {
        super(R.layout.fragment_notifications);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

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

        setupFilters();
        observeNotifications();
        observeErrors();
        checkRole(view);
    }

    private void setupViews(View view) {

        list = view.findViewById(R.id.list_notifications);

        controls = getLayoutInflater().inflate(
                R.layout.notifications_controls,
                list,
                false);

        list.addHeaderView(controls, null, false);

        statusFilter = controls.findViewById(
                R.id.spinner_notification_status);

        typeFilter = controls.findViewById(
                R.id.spinner_notification_type);

        configureSpinner(
                statusFilter,
                R.array.notification_preview_statuses);

        configureSpinner(
                typeFilter,
                R.array.notification_preview_types);

        adapter = new NotificationAdapter();

        list.setAdapter(adapter);

        list.setOnItemClickListener(
                (parent, selected, position, id) -> {

                    int index =
                            position - list.getHeaderViewsCount();

                    if (activeUser()
                            && index >= 0
                            && index < visible.size()) {

                        showDetails(visible.get(index));
                    }
                });
    }

    private void setupFilters() {

        statusFilter.setSelection(model.statusFilter);
        typeFilter.setSelection(model.typeFilter);

        AdapterView.OnItemSelectedListener listener =
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View selected,
                            int position,
                            long id) {

                        if (model == null) {
                            return;
                        }

                        model.statusFilter = Math.max(
                                0,
                                statusFilter.getSelectedItemPosition());

                        model.typeFilter = Math.max(
                                0,
                                typeFilter.getSelectedItemPosition());

                        render();
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                };

        statusFilter.setOnItemSelectedListener(listener);
        typeFilter.setOnItemSelectedListener(listener);
    }

    private void observeNotifications() {

        if (notifications != null) {
            notifications.removeObservers(getViewLifecycleOwner());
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

                ((TextView) controls.findViewById(
                        R.id.tv_notifications_access))
                        .setText(admin
                                ? R.string.notification_preview_admin
                                : R.string.notification_preview_user);

                render();
            }

            @Override
            public void onError(String message) {

                if (getView() != view || !activeUser()) {
                    return;
                }

                admin = false;

                ((TextView) controls.findViewById(
                        R.id.tv_notifications_access))
                        .setText(R.string.notification_preview_role_error);

                render();
            }
        });
    }

    private void configureSpinner(
            Spinner spinner,
            int arrayResource) {

        ArrayAdapter<CharSequence> choices =
                ArrayAdapter.createFromResource(
                        requireContext(),
                        arrayResource,
                        android.R.layout.simple_spinner_item);

        choices.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinner.setAdapter(choices);
    }

    private boolean activeUser() {

        return isAdded()
                && ownerId != null
                && auth.hasVerifiedSession()
                && ownerId.equals(
                UserDataSession.currentOwnerId(requireContext()));
    }

    private void render() {

        if (controls == null || adapter == null) {
            return;
        }

        visible.clear();

        TextView empty = controls.findViewById(
                R.id.tv_notifications_empty);

        TextView summary = controls.findViewById(
                R.id.tv_notifications_summary);

        boolean allowed = activeUser() && model != null;

        statusFilter.setEnabled(allowed);
        typeFilter.setEnabled(allowed);

        if (!allowed) {

            admin = false;

            ((TextView) controls.findViewById(
                    R.id.tv_notifications_access))
                    .setText(R.string.notification_preview_sign_in);

            summary.setText("");

            empty.setText(R.string.notification_preview_sign_in);
            empty.setVisibility(View.VISIBLE);

            if (activeDialog != null) {
                activeDialog.dismiss();
            }

            adapter.notifyDataSetChanged();
            return;
        }

        List<AppNotification> entries = notifications == null
                ? null
                : notifications.getValue();

        if (entries == null) {

            summary.setText(R.string.notification_loading);
            empty.setVisibility(View.GONE);

            adapter.notifyDataSetChanged();
            return;
        }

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

            visible.add(entry);
        }

        summary.setText(getString(
                R.string.notification_preview_summary,
                visible.size(),
                unread));

        empty.setText(entries.isEmpty()
                ? R.string.notification_inbox_empty
                : R.string.notification_preview_empty);

        empty.setVisibility(
                visible.isEmpty() ? View.VISIBLE : View.GONE);

        adapter.notifyDataSetChanged();
    }

    private String typeName(NotificationType type) {

        return getResources().getStringArray(
                R.array.notification_preview_types)
                [type.ordinal() + 1];
    }

    private String date(long timestamp) {

        return DateFormat.getDateTimeInstance(
                        DateFormat.MEDIUM,
                        DateFormat.SHORT)
                .format(new Date(timestamp));
    }

    private void showDetails(AppNotification entry) {

        if (!isResumed()
                || getParentFragmentManager().isStateSaved()
                || (activeDialog != null && activeDialog.isShowing())) {
            return;
        }

        String body = getString(
                R.string.notification_details,
                typeName(entry.getType()),
                date(entry.getCreatedAt()),
                entry.getMessage(),
                getString(entry.isRead()
                        ? R.string.notification_preview_read
                        : R.string.notification_preview_unread),
                entry.getReadAt() == null
                        ? getString(R.string.notification_preview_not_read)
                        : date(entry.getReadAt()));

        AlertDialog dialog =
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(entry.getTitle())
                        .setMessage(body)
                        .setNegativeButton(
                                R.string.notification_preview_close,
                                null)
                        .setPositiveButton(
                                entry.isRead()
                                        ? R.string.notification_preview_mark_unread
                                        : R.string.notification_preview_mark_read,
                                (ignored, which) -> {

                                    if (model != null && activeUser()) {
                                        model.setRead(
                                                entry,
                                                !entry.isRead());
                                    }
                                })
                        .create();

        activeDialog = dialog;

        dialog.setOnDismissListener(ignored -> {

            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });

        dialog.show();
    }

    private final class NotificationAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return visible.size();
        }

        @Override
        public AppNotification getItem(int position) {
            return visible.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(
                int position,
                View convertView,
                ViewGroup parent) {

            View row = convertView;

            if (row == null) {

                row = LayoutInflater.from(parent.getContext())
                        .inflate(
                                R.layout.item_notification_preview,
                                parent,
                                false);
            }

            AppNotification entry = getItem(position);

            TextView title = row.findViewById(
                    R.id.tv_notification_title);

            TextView state = row.findViewById(
                    R.id.tv_notification_state);

            title.setText(entry.getTitle());

            title.setTypeface(
                    null,
                    entry.isRead()
                            ? Typeface.NORMAL
                            : Typeface.BOLD);

            state.setText(entry.isRead()
                    ? R.string.notification_preview_read
                    : R.string.notification_preview_unread);

            state.setTextColor(ContextCompat.getColor(
                    parent.getContext(),
                    entry.isRead()
                            ? R.color.app_text_secondary
                            : R.color.app_primary));

            ((TextView) row.findViewById(
                    R.id.tv_notification_type))
                    .setText(typeName(entry.getType()));

            ((TextView) row.findViewById(
                    R.id.tv_notification_message))
                    .setText(entry.getMessage());

            ((TextView) row.findViewById(
                    R.id.tv_notification_date))
                    .setText(date(entry.getCreatedAt()));

            return row;
        }
    }

    @Override
    public void onStart() {
        super.onStart();

        if (model != null && activeUser()) {
            model.startReportListener();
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

        visible.clear();

        adapter = null;
        model = null;
        notifications = null;
        list = null;
        controls = null;
        statusFilter = null;
        typeFilter = null;
        ownerId = null;
        admin = false;

        super.onDestroyView();
    }
}