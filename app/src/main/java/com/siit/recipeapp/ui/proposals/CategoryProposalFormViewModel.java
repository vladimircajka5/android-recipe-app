package com.siit.recipeapp.ui.proposals;

import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.domain.service.CategoryProposalService;

public final class CategoryProposalFormViewModel extends ViewModel {
    private static final String TAG = "CategoryProposalForm";
    public enum SubmissionState {
        IDLE,
        SUBMITTING,
        SUCCESS,
        ERROR
    }
    private final MutableLiveData<SubmissionState> state = new MutableLiveData<>(SubmissionState.IDLE);
    public LiveData<SubmissionState> observeState() {
        return state;
    }

    public void submit(
            String ownerId,
            String proposalId,
            String element,
            String name,
            String explanation) {

        if (state.getValue() == SubmissionState.SUBMITTING
                || state.getValue() == SubmissionState.SUCCESS) {
            return;
        }

        CategoryProposalService service =
                AppRepositories.createCategoryProposalService(
                        AppRepositories.createCategoryProposalRepository(ownerId));

        state.setValue(SubmissionState.SUBMITTING);

        service.submit(proposalId, element, name, explanation)
                .addOnSuccessListener(id -> state.setValue(SubmissionState.SUCCESS))
                .addOnFailureListener(error -> {

                    Log.e(TAG, "Could not submit proposal", error);
                    state.setValue(SubmissionState.ERROR);
                });
    }
}