package com.siit.recipeapp.ui.comments;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.siit.recipeapp.R;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

// S2 Otvara dublju nit i pamti koji su odgovori skupljeni
public final class CommentThreadFragment extends Fragment {
    private static final String RECIPE_ID = "recipe_id";
    private static final String COMMENT_ID = "comment_id";
    private static final String COLLAPSED_REPLIES = "collapsed_replies";

    private final Set<String> collapsedReplies = new HashSet<>();
    private RecipeDiscussion discussion;

    public CommentThreadFragment() {
        super(R.layout.fragment_comment_thread);
    }

    static CommentThreadFragment newInstance(String recipeId, String commentId) {
        Bundle args = new Bundle();
        args.putString(RECIPE_ID, recipeId);
        args.putString(COMMENT_ID, commentId);
        CommentThreadFragment fragment = new CommentThreadFragment();
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) {
            ArrayList<String> restored = state.getStringArrayList(COLLAPSED_REPLIES);
            if (restored != null) {
                collapsedReplies.addAll(restored);
            }
        }
    }

    @Override
    public void onViewCreated(@NonNull View root, @Nullable Bundle state) {
        MaterialToolbar toolbar = root.findViewById(R.id.comment_thread_toolbar);
        toolbar.setNavigationOnClickListener(view -> getParentFragmentManager().popBackStack());
        Bundle args = requireArguments();
        discussion = new RecipeDiscussion(this, root, args.getString(RECIPE_ID), collapsedReplies,
                args.getString(COMMENT_ID));
        discussion.start();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putStringArrayList(COLLAPSED_REPLIES, new ArrayList<>(collapsedReplies));
    }

    @Override
    public void onDestroyView() {
        discussion.stop();
        discussion = null;
        super.onDestroyView();
    }
}
