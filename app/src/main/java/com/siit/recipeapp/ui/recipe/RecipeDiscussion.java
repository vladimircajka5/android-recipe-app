package com.siit.recipeapp.ui.recipe;

import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.siit.recipeapp.MainActivity;
import com.siit.recipeapp.R;
import com.siit.recipeapp.data.local.LocalCommentPhotos;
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

final class RecipeDiscussion implements CommentAdapter.Actions {
    private static final String TAG = "RecipeDiscussion";
    private static final Comparator<RecipeComment> OLDEST_FIRST =
            Comparator.comparing((RecipeComment comment) -> comment.createdAt).thenComparing(comment -> comment.id);

    private final RecipeDetailFragment fragment;
    private final View root;
    private final String recipeId;
    private final MainActivity activity;
    private final FirebaseCommentRepository repository;
    private final CommentAdapter adapter;
    private final LocalCommentPhotos photos;
    private final String ownerId;
    private final RecyclerView list;
    private final TextView message;
    private final Spinner sort;
    private List<RecipeComment> comments = Collections.emptyList();
    private Map<String, List<Uri>> photosByComment = Collections.emptyMap();
    private ListenerRegistration listener;
    private AlertDialog deletionDialog;
    private boolean loaded;

    RecipeDiscussion(RecipeDetailFragment fragment, View root, String recipeId) {
        this.fragment = fragment;
        this.root = root;
        this.recipeId = recipeId;
        activity = (MainActivity) fragment.requireActivity();
        ownerId = UserDataSession.currentOwnerId(activity);
        repository = ownerId == null ? null : new FirebaseCommentRepository(recipeId, ownerId);
        photos = ownerId == null ? null : new LocalCommentPhotos(activity, ownerId, recipeId);
        adapter = new CommentAdapter(ownerId, this);
        list = root.findViewById(R.id.recipe_comment_list);
        message = root.findViewById(R.id.recipe_discussion_empty);
        sort = root.findViewById(R.id.recipe_comment_sort);
    }

    void start() {
        list.setLayoutManager(new LinearLayoutManager(activity));
        list.setAdapter(adapter);
        fragment.getChildFragmentManager().setFragmentResultListener(RecipeFeedbackDialogFragment.COMMENT_SAVED,
                fragment.getViewLifecycleOwner(), (key, result) -> loadCommentPhotos());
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
        if (repository == null) {
            message.setText(R.string.recipe_discussion_sign_in);
            return;
        }
        message.setText(R.string.recipe_discussion_loading);
        listener = repository.observe(new FirebaseCommentRepository.Observer() {
            @Override
            public void onComments(List<RecipeComment> updated) {
                if (fragment.getView() != root) {
                    return;
                }
                comments = updated;
                loaded = true;
                render();
                loadCommentPhotos();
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

    private void loadCommentPhotos() {
        if (photos == null || !loaded) {
            return;
        }
        List<RecipeComment> snapshot = comments;
        LocalCommentPhotos.runOnIo(() -> {
            Map<String, List<Uri>> updated = new HashMap<>();
            for (RecipeComment comment : snapshot) {
                if (!comment.authorId.equals(ownerId)) {
                    continue;
                }
                List<Uri> attachments = photos.loadPhotos(comment.id);
                if (!attachments.isEmpty()) {
                    updated.put(comment.id, attachments);
                }
            }
            activity.runOnUiThread(() -> {
                if (fragment.getView() != root || !loaded || comments != snapshot) {
                    return;
                }
                if (photosByComment.equals(updated)) {
                    return;
                }
                photosByComment = updated;
                render();
            });
        });
    }

    private void render() {
        Map<String, List<RecipeComment>> children = new HashMap<>();
        for (RecipeComment comment : comments) {
            children.computeIfAbsent(comment.parentId, key -> new ArrayList<>()).add(comment);
        }
        for (List<RecipeComment> siblings : children.values()) {
            siblings.sort(OLDEST_FIRST);
        }
        List<RecipeComment> roots = children.getOrDefault("", Collections.emptyList());
        if (sort.getSelectedItemPosition() == 0) {
            Collections.reverse(roots);
        }

        List<CommentAdapter.Row> rows = new ArrayList<>();
        Deque<CommentAdapter.Row> pending = new ArrayDeque<>();
        pushRows(pending, roots, 0);
        while (!pending.isEmpty()) {
            CommentAdapter.Row row = pending.pop();
            rows.add(row);
            List<RecipeComment> replies = children.getOrDefault(row.comment.id, Collections.emptyList());
            pushRows(pending, replies, row.depth + 1);
        }
        adapter.show(rows);
        list.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);
        message.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        message.setText(R.string.recipe_discussion_empty);
    }

    private void pushRows(Deque<CommentAdapter.Row> pending, List<RecipeComment> siblings, int depth) {
        for (int i = siblings.size() - 1; i >= 0; i--) {
            RecipeComment comment = siblings.get(i);
            List<Uri> attachments = SupabaseCommentPhotos.downloadUris(comment.authorId, recipeId,
                    comment.id, comment.photoIds);
            if (attachments.isEmpty()) {
                attachments = photosByComment.getOrDefault(comment.id, Collections.emptyList());
            }
            pending.push(new CommentAdapter.Row(comment, depth, attachments));
        }
    }

    private void openEditor(RecipeComment comment, boolean editing) {
        if (!activity.requireVerifiedSession() || repository == null) {
            return;
        }
        RecipeFeedbackDialogFragment.showComment(fragment.getChildFragmentManager(), recipeId, comment, editing);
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

    @Override
    public void delete(RecipeComment comment) {
        if (repository == null || deletionDialog != null) {
            return;
        }
        deletionDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.recipe_comment_delete_title)
                .setMessage(R.string.recipe_comment_delete_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.recipe_comment_delete, (dialog, which) -> {
                        List<String> removed = subtreeIds(comment.id);
                        List<RecipeComment> snapshot = comments;
                        repository.delete(comment.id).addOnSuccessListener(result ->
                                LocalCommentPhotos.runOnIo(() -> removePhotos(removed, snapshot))).addOnFailureListener(error -> {
                            Log.w(TAG, "Could not delete recipe comment", error);
                            if (fragment.getView() == root) {
                                Toast.makeText(activity, R.string.recipe_comment_delete_failed, Toast.LENGTH_SHORT).show();
                            }
                        });
                })
                .create();
        deletionDialog.setOnDismissListener(dialog -> deletionDialog = null);
        deletionDialog.show();
    }

    private void removePhotos(List<String> removed, List<RecipeComment> snapshot) {
        if (photos != null) {
            removed.forEach(photos::remove);
        }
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
            Log.w(TAG, "Could not clean up shared comment photos", error);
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

    void stop() {
        if (listener != null) {
            listener.remove();
        }
        if (deletionDialog != null) {
            deletionDialog.dismiss();
        }
        list.setAdapter(null);
    }
}
