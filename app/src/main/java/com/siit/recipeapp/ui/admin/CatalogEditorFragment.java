package com.siit.recipeapp.ui.admin;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.siit.recipeapp.R;

public class CatalogEditorFragment extends Fragment {

    private static final String ARG_NAME = "catalog_name";
    private static final String ARG_DESCRIPTION = "catalog_description";

    private CatalogEditorViewModel viewModel;
    private AlertDialog activeDialog;
    private boolean closing;

    public CatalogEditorFragment() {
        super(R.layout.fragment_catalog_editor);
    }

    public static CatalogEditorFragment newInstance(
            int type, String id, String name, String description) {

        Bundle arguments = new Bundle();
        arguments.putInt(CatalogEditorViewModel.ARG_TYPE, type);
        arguments.putString(CatalogEditorViewModel.ARG_ID, id);
        arguments.putString(ARG_NAME, name);
        arguments.putString(ARG_DESCRIPTION, description);

        CatalogEditorFragment fragment = new CatalogEditorFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(CatalogEditorViewModel.class);
        boolean editing = viewModel.editing();

        MaterialToolbar toolbar =
                view.findViewById(R.id.toolbar_catalog_editor);

        toolbar.setTitle(editing
                ? R.string.admin_catalog_edit_title
                : R.string.admin_catalog_add_title);

        toolbar.setSubtitle(getResources()
                .getStringArray(R.array.admin_catalog_types)[viewModel.catalogType()]);

        toolbar.setNavigationOnClickListener(v -> {
            if (isResumed()
                    && !getParentFragmentManager().isStateSaved()) {

                getParentFragmentManager().popBackStack();
            }
        });

        TextView editorDescription = view.findViewById(
                R.id.tv_catalog_editor_description);

        editorDescription.setText(editing
                ? R.string.admin_catalog_edit_description
                : R.string.admin_catalog_add_description);

        MaterialButton saveButton =
                view.findViewById(R.id.btn_catalog_save);

        saveButton.setText(editing
                ? R.string.admin_catalog_save_changes
                : R.string.admin_catalog_create);

        TextView deleteHint = view.findViewById(
                R.id.tv_catalog_delete_hint);

        deleteHint.setText(R.string.admin_catalog_delete_hint);

        TextInputEditText name = view.findViewById(R.id.et_catalog_name);
        TextInputEditText description =
                view.findViewById(R.id.et_catalog_description);

        Bundle arguments = requireArguments();

        name.setText(savedInstanceState == null
                ? arguments.getString(ARG_NAME, "")
                : savedInstanceState.getString(
                "draft_name", arguments.getString(ARG_NAME, "")));

        description.setText(savedInstanceState == null
                ? arguments.getString(ARG_DESCRIPTION, "")
                : savedInstanceState.getString(
                "draft_description",
                arguments.getString(ARG_DESCRIPTION, "")));

        saveButton.setOnClickListener(v -> viewModel.save(text(name), text(description)));
        view.findViewById(R.id.btn_catalog_delete).setOnClickListener(v -> confirmDelete());

        viewModel.state().observe(getViewLifecycleOwner(), state -> render(view, state));
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        TextInputEditText name = requireView().findViewById(R.id.et_catalog_name);
        name.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                viewModel.nameChanged();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void confirmDelete() {
        CatalogEditorViewModel.State state = viewModel.state().getValue();
        if (state == null || !state.editable() || !viewModel.editing()
                || !isResumed() || getParentFragmentManager().isStateSaved()) {
            return;
        }

        if (activeDialog != null && activeDialog.isShowing()) {
            return;
        }

        String originalName = requireArguments().getString(ARG_NAME, "");

        activeDialog = new MaterialAlertDialogBuilder(requireContext(), R.style.AppDialogTheme)
                .setTitle(R.string.admin_catalog_delete_title)
                .setMessage(getString(
                        R.string.admin_catalog_delete_message,
                        originalName))
                .setNegativeButton(R.string.admin_catalog_cancel, null)
                .setPositiveButton(
                        R.string.admin_catalog_delete,
                        (dialog, which) -> viewModel.delete())
                .create();

        activeDialog.setOnDismissListener(dialog -> activeDialog = null);
        activeDialog.show();
    }

    private void showEntryInUse() {
        if (!isResumed()
                || getParentFragmentManager().isStateSaved()) {
            return;
        }

        activeDialog = new MaterialAlertDialogBuilder(requireContext(), R.style.AppDialogTheme)
                .setTitle(R.string.admin_catalog_in_use_title)
                .setMessage(R.string.admin_catalog_in_use_message)
                .setPositiveButton(R.string.admin_catalog_ok, null)
                .create();

        activeDialog.setOnDismissListener(dialog -> activeDialog = null);
        activeDialog.show();
    }

    private String text(TextInputEditText field) {
        return field.getText() == null
                ? ""
                : field.getText().toString();
    }

    private void render(View view, CatalogEditorViewModel.State state) {
        boolean enabled = state.editable();
        boolean editing = viewModel.editing();
        view.findViewById(R.id.til_catalog_name).setEnabled(enabled);
        view.findViewById(R.id.til_catalog_description).setEnabled(enabled);
        view.findViewById(R.id.btn_catalog_save).setEnabled(enabled);
        view.findViewById(R.id.layout_catalog_delete)
                .setVisibility(state.authorized() && editing ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.btn_catalog_delete).setEnabled(enabled && editing);
        view.findViewById(R.id.progress_catalog_editor)
                .setVisibility(state.busy() ? View.VISIBLE : View.GONE);

        TextInputLayout nameLayout = view.findViewById(R.id.til_catalog_name);
        nameLayout.setError(null);
        clearStatus(view);
        switch (state.status) {
            case CHECKING:
                showStatus(view, R.string.admin_catalog_checking);
                break;
            case DENIED:
                showStatus(view, R.string.admin_catalog_denied);
                break;
            case ROLE_ERROR:
                showStatus(view, R.string.admin_catalog_role_error);
                break;
            case SAVING:
                showStatus(view, R.string.admin_catalog_saving);
                break;
            case DELETING:
                showStatus(view, R.string.admin_catalog_deleting);
                break;
            case NAME_REQUIRED:
                nameLayout.setError(getString(R.string.admin_catalog_name_required));
                view.findViewById(R.id.et_catalog_name).requestFocus();
                break;
            case INVALID_NAME:
                nameLayout.setError(state.nameError);
                break;
            case IN_USE:
                showStatus(view, R.string.admin_catalog_in_use_message);
                break;
            case DELETE_DENIED:
                showStatus(view, R.string.admin_catalog_delete_denied);
                break;
            case SAVE_ERROR:
                showStatus(view, R.string.admin_catalog_save_error);
                break;
            case DELETE_ERROR:
                showStatus(view, R.string.admin_catalog_delete_error);
                break;
            case SAVED:
            case DELETED:
            case READY:
                break;
        }
        handleResult();
    }

    private void showStatus(View view, int message) {
        TextView status = view.findViewById(R.id.tv_catalog_editor_status);
        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    private void clearStatus(View view) {
        TextView status = view.findViewById(R.id.tv_catalog_editor_status);
        status.setText("");
        status.setVisibility(View.GONE);
    }

    private void handleResult() {
        if (closing || !isResumed() || getParentFragmentManager().isStateSaved()) return;
        CatalogEditorViewModel.State state = viewModel.state().getValue();
        if (state == null) return;
        if (state.completed()) {
            closing = true;
            int message = state.status == CatalogEditorViewModel.Status.DELETED
                    ? R.string.admin_catalog_deleted : R.string.admin_catalog_saved;
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            getParentFragmentManager().popBackStack();
        } else if (state.status == CatalogEditorViewModel.Status.IN_USE && viewModel.takeInUseDialog()) {
            showEntryInUse();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        handleResult();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        View view = getView();

        if (view != null) {
            outState.putString("draft_name", text(
                    view.findViewById(R.id.et_catalog_name)));

            outState.putString("draft_description", text(
                    view.findViewById(R.id.et_catalog_description)));
        }
    }

    @Override
    public void onDestroyView() {
        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }

        super.onDestroyView();
    }
}
