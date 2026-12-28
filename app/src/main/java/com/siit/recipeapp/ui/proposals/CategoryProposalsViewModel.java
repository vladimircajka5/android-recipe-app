package com.siit.recipeapp.ui.proposals;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.catalog.IngredientCategory;
import com.siit.recipeapp.data.model.proposal.CategoryProposal;
import com.siit.recipeapp.data.model.proposal.ProposalStatus;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.AuthRepository;
import com.siit.recipeapp.data.repository.CatalogRepository;
import com.siit.recipeapp.data.repository.CategoryProposalRepository;
import com.siit.recipeapp.data.repository.firebase.FirebaseAuthRepository;
import com.siit.recipeapp.domain.service.CategoryProposalService;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

public final class CategoryProposalsViewModel extends ViewModel {
    private static final String TAG = "CategoryProposals";
    private static final String SCOPE = "show_all";
    private static final String FILTER = "selected_status";
    private static final long WAIT_MS = 10_000L;

    enum Status { SIGN_IN, LOADING, WAITING, READY, ERROR }

    static final class State {
        final Status status;
        final List<CategoryProposal> proposals;
        final boolean admin;
        final boolean showAll;
        final boolean roleError;
        final int filter;

        State(Status status, List<CategoryProposal> proposals, boolean admin,
              boolean showAll, boolean roleError, int filter) {
            this.status = status;
            this.proposals = proposals;
            this.admin = admin;
            this.showAll = showAll;
            this.roleError = roleError;
            this.filter = filter;
        }
    }

    enum CatalogStatus { LOADING, READY, EMPTY, ERROR }

    static final class Alternatives {
        final CatalogStatus status;
        final List<String> names;

        Alternatives(CatalogStatus status, List<String> names) {
            this.status = status;
            this.names = names;
        }

        boolean canRetry() {
            return status == CatalogStatus.ERROR || status == CatalogStatus.EMPTY;
        }
    }

    enum ReviewStatus { SAVING, SUCCESS, ALREADY_REVIEWED, CATEGORY_EXISTS, ERROR }

    static final class Review {
        final ReviewStatus status;
        final ProposalStatus decision;

        Review(ReviewStatus status, ProposalStatus decision) {
            this.status = status;
            this.decision = decision;
        }
    }

    private final SavedStateHandle saved;
    private final AuthRepository auth = new FirebaseAuthRepository();
    private final String ownerId = auth.getOwnerId();
    private final CategoryProposalService service;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final MutableLiveData<Review> review = new MutableLiveData<>();
    private final MutableLiveData<Alternatives> alternatives = new MutableLiveData<>();
    private int catalogVersion;
    private String selectedAlternative;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private List<CategoryProposal> entries = List.of();
    private Status status = Status.LOADING;
    private int filter;
    private boolean showAll;
    private boolean admin;
    private boolean roleError;
    private boolean started;
    private boolean cleared;
    private int roleVersion;
    private int requestVersion;
    private Runnable stopListener;

    private final Runnable timeout = () -> {
        if (active() && status == Status.LOADING) {
            status = Status.WAITING;
            publish();
        }
    };

    public CategoryProposalsViewModel(SavedStateHandle saved) {
        this.saved = saved;
        Integer index = saved.get(FILTER);
        filter = index != null && index >= 0 && index <= ProposalStatus.values().length
                ? index : 0;
        showAll = Boolean.TRUE.equals(saved.get(SCOPE));
        service = ownerId == null ? null : AppRepositories.createCategoryProposalService(
                AppRepositories.createCategoryProposalRepository(ownerId));
    }

    LiveData<State> state() {
        return state;
    }

    LiveData<Review> reviewState() {
        return review;
    }

    String ownerId() {
        return ownerId;
    }

    boolean active() {
        return started && sameUser();
    }

    private boolean sameUser() {
        return ownerId != null && ownerId.equals(auth.getOwnerId());
    }

    void start() {
        if (started) return;
        started = true;
        refresh();
    }

    void refresh() {
        if (!started) return;
        if (!sameUser()) {
            signInRequired();
            return;
        }
        int version = ++roleVersion;
        admin = false;
        roleError = false;
        // Personal proposals are available while the server checks the role.
        loadProposals();
        auth.getCurrentRole(new AuthRepository.RoleCallback() {
            @Override
            public void onSuccess(UserRole role) {
                if (version != roleVersion || !active()) return;
                admin = role == UserRole.ADMIN;
                if (!admin) saveScope(false);
                if (admin && showAll) loadProposals();
                else publish();
            }

            @Override
            public void onError(String message) {
                if (version != roleVersion || !active()) return;
                roleError = true;
                saveScope(false);
                publish();
            }
        });
    }

    private void saveScope(boolean all) {
        showAll = all;
        saved.set(SCOPE, all);
    }

    void selectScope(boolean all) {
        if (!active() || !admin || all == showAll) return;
        saveScope(all);
        loadProposals();
    }

    void selectFilter(int index) {
        if (!active() || index < 0 || index > ProposalStatus.values().length) return;
        filter = index;
        saved.set(FILTER, index);
        publish();
    }

    void resetFilters() {
        saveScope(false);
        filter = 0;
        saved.set(FILTER, 0);
        if (active()) loadProposals();
    }

    private void loadProposals() {
        stopObserving();
        if (!active()) return;
        int version = requestVersion;
        entries = List.of();
        status = Status.LOADING;
        publish();
        handler.postDelayed(timeout, WAIT_MS);

        CategoryProposalRepository.Observer<List<CategoryProposal>> observer =
                new CategoryProposalRepository.Observer<List<CategoryProposal>>() {
                    @Override
                    public void onData(List<CategoryProposal> proposals) {
                        if (version != requestVersion || !active()) return;
                        handler.removeCallbacks(timeout);
                        entries = List.copyOf(proposals);
                        status = Status.READY;
                        publish();
                    }

                    @Override
                    public void onError(Exception error) {
                        if (version != requestVersion || !active()) return;
                        handler.removeCallbacks(timeout);
                        Log.e(TAG, "Could not load proposals", error);
                        entries = List.of();
                        status = Status.ERROR;
                        publish();
                    }
                };

        stopListener = admin && showAll
                ? service.observeAllProposals(observer)
                : service.observeMyProposals(observer);
    }

    private void publish() {
        boolean all = admin && showAll;
        List<CategoryProposal> visible = new ArrayList<>();
        for (CategoryProposal proposal : entries) {
            if (!all && !proposal.isOwnedBy(ownerId)) continue;
            if (filter != 0 && proposal.getStatus().ordinal() != filter - 1) continue;
            visible.add(proposal);
        }
        state.setValue(new State(status, List.copyOf(visible), admin, all, roleError, filter));
    }

    boolean canOpen(CategoryProposal proposal) {
        if (!active() || status != Status.READY || review.getValue() != null) return false;
        State current = state.getValue();
        if (current == null) return false;
        for (CategoryProposal visible : current.proposals) {
            if (visible.getId().equals(proposal.getId())
                    && visible.getStatus() == proposal.getStatus()) return true;
        }
        return false;
    }

    boolean canReview(CategoryProposal proposal) {
        return active() && admin && proposal.isPending();
    }

    LiveData<Alternatives> alternatives() {
        return alternatives;
    }

    void loadAlternatives() {
        if (!active() || !admin || review.getValue() != null) return;
        int version = ++catalogVersion;
        selectedAlternative = null;
        alternatives.setValue(new Alternatives(CatalogStatus.LOADING, List.of()));
        AppRepositories.createCatalogRepository().getIngredientCategories(
                new CatalogRepository.Callback<List<IngredientCategory>>() {
                    @Override
                    public void onSuccess(List<IngredientCategory> categories) {
                        if (version != catalogVersion || !active() || !admin) return;
                        TreeSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                        for (IngredientCategory category : categories) {
                            String name = category.getName();
                            if (name.length() <= CategoryProposalService.MAX_NAME_LENGTH) {
                                names.add(name);
                            }
                        }
                        CatalogStatus result = names.isEmpty() ? CatalogStatus.EMPTY : CatalogStatus.READY;
                        alternatives.setValue(new Alternatives(result, List.copyOf(names)));
                    }

                    @Override
                    public void onError(Exception error) {
                        if (version != catalogVersion || !active() || !admin) return;
                        Log.e(TAG, "Could not load alternative categories", error);
                        alternatives.setValue(new Alternatives(CatalogStatus.ERROR, List.of()));
                    }
                });
    }

    void clearAlternatives() {
        catalogVersion++;
        selectedAlternative = null;
        alternatives.setValue(null);
    }

    boolean selectAlternative(String name) {
        Alternatives current = alternatives.getValue();
        selectedAlternative = null;
        if (name == null || !active() || !admin || current == null
                || current.status != CatalogStatus.READY || !current.names.contains(name)) {
            return false;
        }
        selectedAlternative = name;
        return true;
    }

    void submitDecision(CategoryProposal proposal, ProposalStatus decision,
                        String response, String alternative) {
        if (!canReview(proposal) || review.getValue() != null) return;
        if (decision == ProposalStatus.ALTERNATIVE
                && (selectedAlternative == null || !selectedAlternative.equals(alternative))) return;
        review.setValue(new Review(ReviewStatus.SAVING, decision));
        service.review(proposal, decision, response, alternative)
                .addOnSuccessListener(result -> {
                    switch (result) {
                        case SUCCESS:
                            finishReview(ReviewStatus.SUCCESS, decision);
                            break;
                        case ALREADY_REVIEWED:
                            finishReview(ReviewStatus.ALREADY_REVIEWED, decision);
                            break;
                        case CATEGORY_EXISTS:
                            finishReview(ReviewStatus.CATEGORY_EXISTS, decision);
                            break;
                    }
                })
                .addOnFailureListener(error -> {
                    Log.e(TAG, "Could not save proposal decision", error);
                    finishReview(ReviewStatus.ERROR, decision);
                });
    }

    private void finishReview(ReviewStatus result, ProposalStatus decision) {
        if (cleared) return;
        if (!sameUser()) {
            signInRequired();
            return;
        }
        review.setValue(new Review(result, decision));
        if (result == ReviewStatus.ALREADY_REVIEWED && active()) loadProposals();
    }

    void consumeReview(Review result) {
        if (result == review.getValue() && result.status != ReviewStatus.SAVING) {
            review.setValue(null);
        }
    }

    private void signInRequired() {
        stop();
        review.setValue(null);
        status = Status.SIGN_IN;
        roleError = false;
        publish();
    }

    private void stopObserving() {
        requestVersion++;
        handler.removeCallbacks(timeout);
        if (stopListener != null) {
            stopListener.run();
            stopListener = null;
        }
    }

    void stop() {
        started = false;
        clearAlternatives();
        admin = false;
        roleVersion++;
        stopObserving();
        entries = List.of();
    }

    @Override
    protected void onCleared() {
        cleared = true;
        stop();
        super.onCleared();
    }
}
