package com.siit.recipeapp.ui.comments;

import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.model.recipe.RecipeComment;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.remote.UserDataSession;
import com.siit.recipeapp.data.repository.firebase.FirebaseCommentRepository;
import com.siit.recipeapp.data.repository.supabase.SupabaseCommentPhotos;
import com.siit.recipeapp.ui.report.ReportFormFragment;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// S2 Povezuje listu komentara, prikaz niti i akcije nad komentarima
public final class RecipeDiscussion implements CommentAdapter.Actions {
    private static final String TAG = "RecipeDiscussion";
    private static final int MAX_VISIBLE_LEVELS = 3;
    private static final Comparator<RecipeComment> OLDEST_FIRST =
            Comparator.comparing((RecipeComment comment) -> comment.createdAt).thenComparing(comment -> comment.id);

    private final Fragment fragment;
    private final View root;
    private final String recipeId;
    private final MainActivity activity;
    private final FirebaseCommentRepository repository;
    private final CommentAdapter adapter;
    private final String ownerId;
    private final RecyclerView list;
    private final TextView message;
    private final Spinner sort;
    private final Set<String> toggledReplies;
    @Nullable private final String focusedCommentId;
    @Nullable private final Runnable onRowsShown;
    private List<RecipeComment> comments = Collections.emptyList();
    private ListenerRegistration listener;
    private AlertDialog deletionDialog;
    private boolean loaded;
    private boolean openingThread;

    public RecipeDiscussion(Fragment fragment, View root, String recipeId, Set<String> expandedReplies,
                            Runnable onRowsShown) {
        this(fragment, root, recipeId, expandedReplies, null, onRowsShown);
    }

    RecipeDiscussion(Fragment fragment, View root, String recipeId, Set<String> collapsedReplies,
                     String focusedCommentId) {
        this(fragment, root, recipeId, collapsedReplies, focusedCommentId, null);
    }

    private RecipeDiscussion(Fragment fragment, View root, String recipeId, Set<String> toggledReplies,
                             @Nullable String focusedCommentId, @Nullable Runnable onRowsShown) {
        this.fragment = fragment;
        this.root = root;
        this.recipeId = recipeId;
        this.toggledReplies = toggledReplies;
        this.focusedCommentId = focusedCommentId;
        this.onRowsShown = onRowsShown;
        activity = (MainActivity) fragment.requireActivity();
        ownerId = UserDataSession.currentOwnerId(activity);
        repository = ownerId == null ? null : new FirebaseCommentRepository(recipeId, ownerId);
        adapter = new CommentAdapter(ownerId, this);
        list = root.findViewById(R.id.recipe_comment_list);
        message = root.findViewById(R.id.recipe_discussion_empty);
        sort = root.findViewById(R.id.recipe_comment_sort);
    }

    // ===== Pokretanje i zaustavljanje diskusije =====

    public void start() {
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setAdapter(adapter);
        if (sort != null) {
            bindDiscussionControls();
        }
        if (repository == null) {
            message.setText(R.string.recipe_discussion_sign_in);
            return;
        }
        message.setText(R.string.recipe_discussion_loading);
        observePostedReplies();
        observeComments();
    }

    public void stop() {
        fragment.getChildFragmentManager().clearFragmentResultListener(CommentEditorDialogFragment.REPLY_POSTED);
        if (listener != null) {
            listener.remove();
        }
        if (deletionDialog != null) {
            deletionDialog.dismiss();
        }
        list.setAdapter(null);
    }

    // ===== Pracenje objavljenih odgovora i promena komentara =====

    private void observePostedReplies() {
        fragment.getChildFragmentManager().setFragmentResultListener(
                CommentEditorDialogFragment.REPLY_POSTED, fragment.getViewLifecycleOwner(), (key, result) -> {
                    String parentId = result.getString(CommentEditorDialogFragment.PARENT_ID);
                    if (parentId != null && !areRepliesExpanded(parentId)) {
                        toggleReplies(parentId);
                    }
                });
    }

    private void observeComments() {
        listener = repository.observe(new FirebaseCommentRepository.Observer() {
            @Override
            public void onComments(List<RecipeComment> updated) {
                if (fragment.getView() != root) {
                    return;
                }
                comments = updated;
                loaded = true;
                render();
            }

            @Override
            public void onError(FirebaseFirestoreException error) {
                Log.w(TAG, "Could not load recipe comments", error);
                if (fragment.getView() != root) {
                    return;
                }
                loaded = false;
                message.setText(R.string.recipe_discussion_load_failed);
                message.setVisibility(View.VISIBLE);
            }
        });
    }

    private void bindDiscussionControls() {
        root.findViewById(R.id.recipe_add_comment).setOnClickListener(view -> openEditor(null, false));
        sort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (loaded) {
                    render();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    // ===== Prikaz diskusije i niti odgovora =====

    private void render() {
        List<CommentAdapter.Row> rows = buildRows();
        list.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);
        message.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        message.setText(focusedCommentId == null
                ? R.string.recipe_discussion_empty : R.string.recipe_comment_thread_unavailable);
        adapter.submitList(rows, rows.isEmpty() ? null : onRowsShown);
    }

    private List<CommentAdapter.Row> buildRows() {
        Map<String, List<RecipeComment>> children = new HashMap<>();
        for (RecipeComment comment : comments) {
            children.computeIfAbsent(comment.parentId, key -> new ArrayList<>()).add(comment);
        }
        for (List<RecipeComment> siblings : children.values()) {
            siblings.sort(OLDEST_FIRST);
        }
        List<RecipeComment> roots = visibleRoots(children);
        List<CommentAdapter.Row> rows = new ArrayList<>();
        Deque<CommentAdapter.Row> pending = new ArrayDeque<>();
        pushRows(pending, roots, 0, children);
        while (!pending.isEmpty()) {
            CommentAdapter.Row row = pending.pop();
            rows.add(row);
            if (row.repliesExpanded) {
                pushRows(pending, children.get(row.comment.id), row.depth + 1, children);
            }
        }
        return rows;
    }

    private List<RecipeComment> visibleRoots(Map<String, List<RecipeComment>> children) {
        if (focusedCommentId != null) {
            RecipeComment focused = findVisibleThreadRoot(focusedCommentId);
            return focused == null ? List.of() : List.of(focused);
        }

        List<RecipeComment> roots = children.getOrDefault("", Collections.emptyList());
        if (sort.getSelectedItemPosition() == 0) {
            Collections.reverse(roots);
        }
        return roots;
    }

    @Nullable
    private RecipeComment findVisibleThreadRoot(String commentId) {
        Map<String, RecipeComment> byId = new HashMap<>();
        for (RecipeComment comment : comments) {
            byId.put(comment.id, comment);
        }

        RecipeComment focused = byId.get(commentId);
        RecipeComment ancestor = focused;
        for (int i = 0; ancestor != null && i < byId.size(); i++) {
            if (ancestor.parentId.isEmpty()) {
                return focused;
            }
            ancestor = byId.get(ancestor.parentId);
        }
        return null;
    }

    private void pushRows(Deque<CommentAdapter.Row> pending, List<RecipeComment> siblings, int depth,
                          Map<String, List<RecipeComment>> children) {
        for (int i = siblings.size() - 1; i >= 0; i--) {
            RecipeComment comment = siblings.get(i);
            List<Uri> attachments = SupabaseCommentPhotos.downloadUris(comment.authorId, recipeId,
                    comment.id, comment.photoIds);
            int replyCount = children.getOrDefault(comment.id, Collections.emptyList()).size();
            boolean canContinue = replyCount > 0 && depth == MAX_VISIBLE_LEVELS - 1;
            boolean repliesExpanded = replyCount > 0 && !canContinue && areRepliesExpanded(comment.id);
            pending.push(new CommentAdapter.Row(comment, depth, attachments, replyCount,
                    repliesExpanded, canContinue));
        }
    }

    private boolean areRepliesExpanded(String commentId) {
        return focusedCommentId == null ? toggledReplies.contains(commentId) : !toggledReplies.contains(commentId);
    }

    @Override
    public void toggleReplies(String commentId) {
        if (!toggledReplies.remove(commentId)) {
            toggledReplies.add(commentId);
        }
        if (loaded) {
            render();
        }
    }

    @Override
    public void continueThread(String commentId) {
        FragmentManager manager = fragment.getParentFragmentManager();
        if (openingThread || manager.isStateSaved()) {
            return;
        }
        openingThread = true;
        manager.beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragment_container, CommentThreadFragment.newInstance(recipeId, commentId))
                .addToBackStack(null)
                .commit();
    }

    // ===== Pisanje i prijavljivanje komentara =====

    private void openEditor(RecipeComment comment, boolean editing) {
        if (!activity.requireVerifiedSession() || repository == null) {
            return;
        }
        CommentEditorDialogFragment.showComment(fragment.getChildFragmentManager(), recipeId, comment, editing);
    }

    @Override
    public void reply(RecipeComment comment) {
        openEditor(comment, false);
    }

    @Override
    public void reportComment(RecipeComment comment) {
        activity.openProtectedFragment(ReportFormFragment.newForTarget(
                ReportTarget.commentTargetId(recipeId, comment.id)));
    }

    @Override
    public void previewPhoto(RecipeComment comment, Uri uri) {
        String photoId = SupabaseCommentPhotos.existingPhotoId(uri, comment.authorId, recipeId, comment.id);
        String targetId = photoId != null && comment.photoIds.contains(photoId)
                ? ReportTarget.photoTargetId(recipeId, comment.id, photoId) : null;
        CommentPhotoPreviewFragment.show(fragment.getChildFragmentManager(), uri, targetId);
    }

    @Override
    public void edit(RecipeComment comment) {
        openEditor(comment, true);
    }

    // ===== Brisanje niti i fotografija =====

    @Override
    public void delete(RecipeComment comment) {
        if (repository == null || deletionDialog != null) {
            return;
        }
        deletionDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.recipe_comment_delete_title)
                .setMessage(R.string.recipe_comment_delete_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_comment_delete, (dialog, which) -> deleteThread(comment))
                .create();
        deletionDialog.setOnDismissListener(dialog -> deletionDialog = null);
        deletionDialog.show();
    }

    private void deleteThread(RecipeComment comment) {
        List<String> removed = subtreeIds(comment.id);
        List<RecipeComment> snapshot = comments;
        repository.delete(comment.id)
                .addOnSuccessListener(result ->
                        SupabaseCommentPhotos.runOnIo(() -> removePhotos(removed, snapshot)))
                .addOnFailureListener(error -> {
                    Log.w(TAG, "Could not delete recipe comment", error);
                    if (fragment.getView() == root) {
                        Toast.makeText(activity, R.string.recipe_comment_delete_failed, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void removePhotos(List<String> removed, List<RecipeComment> snapshot) {
        if (!SupabaseCommentPhotos.isConfigured()) {
            return;
        }
        try {
            String token = null;
            for (RecipeComment comment : snapshot) {
                if (removed.contains(comment.id) && ownerId.equals(comment.authorId) && !comment.photoIds.isEmpty()) {
                    if (token == null) {
                        token = SupabaseCommentPhotos.requestToken(ownerId);
                    }
                    SupabaseCommentPhotos.remove(token, ownerId, recipeId, comment.id, comment.photoIds);
                }
            }
        } catch (Exception error) {
            Log.w(TAG, "Could not clean up comment photos", error);
        }
    }

    private List<String> subtreeIds(String commentId) {
        Map<String, List<String>> children = new HashMap<>();
        for (RecipeComment comment : comments) {
            children.computeIfAbsent(comment.parentId, key -> new ArrayList<>()).add(comment.id);
        }
        List<String> ids = new ArrayList<>();
        ids.add(commentId);
        for (int i = 0; i < ids.size(); i++) {
            ids.addAll(children.getOrDefault(ids.get(i), Collections.emptyList()));
        }
        return ids;
    }

}
