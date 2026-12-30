package com.siit.recipeapp.ui.comments;

import android.util.Log;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.data.model.recipe.RecipeComment;
import com.siit.recipeapp.data.repository.firebase.FirebaseCommentRepository;

import java.util.List;

// S2 Prati komentare recepta i prosledjuje zahtev za brisanje
public final class RecipeDiscussionViewModel extends ViewModel {
    private static final String TAG = "RecipeDiscussion";
    private static final State LOADING = new State(Status.LOADING, List.of());

    enum Status {
        LOADING, READY, ERROR, SIGN_IN_REQUIRED
    }

    static final class State {
        final Status status;
        final List<RecipeComment> comments;

        State(Status status, List<RecipeComment> comments) {
            this.status = status;
            this.comments = comments;
        }
    }

    private final MutableLiveData<State> state = new MutableLiveData<>(LOADING);
    private FirebaseCommentRepository repository;
    private ListenerRegistration listener;

    LiveData<State> state() {
        return state;
    }

    State currentState() {
        return state.getValue();
    }

    // ===== Pracenje komentara =====

    void start(String recipeId, @Nullable String ownerId) {
        stop();
        if (ownerId == null) {
            state.setValue(new State(Status.SIGN_IN_REQUIRED, List.of()));
            return;
        }

        FirebaseCommentRepository source = new FirebaseCommentRepository(recipeId, ownerId);
        repository = source;
        listener = source.observe(new FirebaseCommentRepository.Observer() {
            @Override
            public void onComments(List<RecipeComment> comments) {
                if (repository == source) {
                    state.setValue(new State(Status.READY, List.copyOf(comments)));
                }
            }

            @Override
            public void onError(FirebaseFirestoreException error) {
                if (repository == source) {
                    Log.w(TAG, "Could not load recipe comments", error);
                    state.setValue(new State(Status.ERROR, currentState().comments));
                }
            }
        });
    }

    void stop() {
        repository = null;
        if (listener != null) {
            listener.remove();
            listener = null;
        }
        state.setValue(LOADING);
    }

    @Override
    protected void onCleared() {
        stop();
        super.onCleared();
    }

    // ===== Brisanje komentara =====

    Task<Void> deleteComment(String commentId) {
        if (repository == null) {
            return Tasks.forException(new IllegalStateException("Comment discussion is not active"));
        }
        return repository.delete(commentId);
    }
}
