package com.siit.recipeapp.ui.admin;

import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import com.google.firebase.firestore.FirebaseFirestoreException;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.CatalogRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.domain.service.CatalogService;

import java.util.UUID;

public final class CatalogEditorViewModel extends ViewModel {

    static final String ARG_TYPE = "catalog_type";
    static final String ARG_ID = "catalog_id";
    private static final String ENTRY_ID = "entry_id";
    private static final String RESULT = "completed_operation";

    enum Status {
        CHECKING, DENIED, ROLE_ERROR, READY, SAVING, DELETING,
        SAVED, DELETED, NAME_REQUIRED, INVALID_NAME, IN_USE,
        DELETE_DENIED, SAVE_ERROR, DELETE_ERROR
    }

    static final class State {
        final Status status;
        final String nameError;

        State(Status status, String nameError) {
            this.status = status;
            this.nameError = nameError;
        }

        boolean busy() {
            return status == Status.CHECKING || status == Status.SAVING || status == Status.DELETING;
        }

        boolean completed() {
            return status == Status.SAVED || status == Status.DELETED;
        }

        boolean authorized() {
            return status != Status.CHECKING && status != Status.DENIED && status != Status.ROLE_ERROR;
        }

        boolean editable() {
            return authorized() && !busy() && !completed();
        }
    }

    private final SavedStateHandle saved;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final AuthRepository auth = new FirebaseAuthRepository();
    private final CatalogRepository repository = AppRepositories.createCatalogRepository();
    private final CatalogService service = AppRepositories.createCatalogService(repository);
    private final int catalogType;
    private final String entryId;
    private final boolean editing;
    private final String owner;
    private boolean cleared;
    private boolean pendingInUse;

    public CatalogEditorViewModel(SavedStateHandle saved) {
        this.saved = saved;
        Integer type = saved.get(ARG_TYPE);
        if (type == null || type < 0 || type > 4) {
            throw new IllegalArgumentException("Invalid catalog type.");
        }
        catalogType = type;
        String originalId = saved.get(ARG_ID);
        editing = originalId != null;
        String draftId = saved.get(ENTRY_ID);
        if (draftId == null) {
            draftId = editing ? originalId : UUID.randomUUID().toString();
            saved.set(ENTRY_ID, draftId);
        }
        entryId = draftId;
        owner = auth.getOwnerId();
        String result = saved.get(RESULT);
        if (Status.SAVED.name().equals(result)) {
            publish(Status.SAVED);
        } else if (Status.DELETED.name().equals(result)) {
            publish(Status.DELETED);
        } else {
            checkAccess();
        }
    }

    LiveData<State> state() {
        return state;
    }

    boolean editing() {
        return editing;
    }

    int catalogType() {
        return catalogType;
    }

    private void publish(Status status) {
        state.setValue(new State(status, null));
    }

    private boolean sameOwner() {
        if (cleared) return false;
        if (owner != null && owner.equals(auth.getOwnerId())) return true;
        publish(Status.DENIED);
        return false;
    }

    private void checkAccess() {
        if (!sameOwner()) return;
        publish(Status.CHECKING);
        auth.getCurrentRole(new AuthRepository.RoleCallback() {
            @Override
            public void onSuccess(UserRole role) {
                if (sameOwner()) publish(role == UserRole.ADMIN ? Status.READY : Status.DENIED);
            }

            @Override
            public void onError(String message) {
                if (sameOwner()) publish(Status.ROLE_ERROR);
            }
        });
    }

    void nameChanged() {
        State current = state.getValue();
        if (current != null && (current.status == Status.NAME_REQUIRED
                || current.status == Status.INVALID_NAME)) {
            publish(Status.READY);
        }
    }

    private boolean canSubmit() {
        State current = state.getValue();
        return current != null && current.editable() && sameOwner();
    }

    void save(String rawName, String rawDescription) {
        if (!canSubmit()) return;
        String name = rawName.trim();
        String description = rawDescription.trim();
        if (name.isEmpty()) {
            publish(Status.NAME_REQUIRED);
            return;
        }
        pendingInUse = false;
        publish(Status.SAVING);
        CatalogRepository.Callback<Void> callback = operationCallback(false);
        switch (catalogType) {
            case 0:
                service.saveIngredientCategory(
                        entryId, name, description, callback);
                break;
            case 1:
                service.saveAllergen(
                        entryId, name, description, callback);
                break;
            case 2:
                service.saveMealType(
                        entryId, name, description, callback);
                break;
            case 3:
                service.saveDishType(
                        entryId, name, description, callback);
                break;
            case 4:
                service.saveDietType(
                        entryId, name, description, callback);
                break;
        }
    }

    void delete() {
        if (!editing || !canSubmit()) return;
        pendingInUse = false;
        publish(Status.DELETING);
        CatalogRepository.Callback<Void> callback = operationCallback(true);
        switch (catalogType) {
            case 0:
                repository.deleteIngredientCategory(entryId, callback);
                break;
            case 1:
                repository.deleteAllergen(entryId, callback);
                break;
            case 2:
                repository.deleteMealType(entryId, callback);
                break;
            case 3:
                repository.deleteDishType(entryId, callback);
                break;
            case 4:
                repository.deleteDietType(entryId, callback);
                break;
        }
    }

    private CatalogRepository.Callback<Void> operationCallback(boolean deleting) {
        return new CatalogRepository.Callback<Void>() {
            @Override
            public void onSuccess(Void unused) {
                if (!sameOwner()) return;
                Status result = deleting ? Status.DELETED : Status.SAVED;
                saved.set(RESULT, result.name());
                publish(result);
            }

            @Override
            public void onError(Exception error) {
                if (!sameOwner()) return;
                Log.e("AdminCatalog", "Catalog operation failed", error);
                if (deleting && error instanceof CatalogRepository.EntryInUseException) {
                    pendingInUse = true;
                    publish(Status.IN_USE);
                } else if (!deleting && error instanceof IllegalArgumentException) {
                    state.setValue(new State(Status.INVALID_NAME, error.getMessage()));
                } else if (deleting && error instanceof FirebaseFirestoreException
                        && ((FirebaseFirestoreException) error).getCode()
                        == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    publish(Status.DELETE_DENIED);
                } else {
                    publish(deleting ? Status.DELETE_ERROR : Status.SAVE_ERROR);
                }
            }
        };
    }

    boolean takeInUseDialog() {
        boolean pending = pendingInUse;
        pendingInUse = false;
        return pending;
    }

    @Override
    protected void onCleared() {
        cleared = true;
        super.onCleared();
    }
}
