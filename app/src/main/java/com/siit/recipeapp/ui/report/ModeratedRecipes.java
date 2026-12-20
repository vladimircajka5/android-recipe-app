package com.siit.recipeapp.ui.report;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.google.firebase.FirebaseApp;
import com.siit.recipeapp.data.model.report.ReportTarget;
import com.siit.recipeapp.data.repository.ReportRepository;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public final class ModeratedRecipes {
    private ModeratedRecipes() {}

    public static void observe(Fragment fragment, Consumer<Set<String>> update) {
        if (FirebaseApp.getApps(fragment.requireContext()).isEmpty()) return;

        Runnable stop = ReportUi.service(fragment.requireContext())
                .observeTargets(new ReportRepository.Observer<List<ReportTarget>>() {
                    @Override public void onData(List<ReportTarget> targets) {
                        if (fragment.getView() == null) return;

                        Set<String> removed = new HashSet<>();
                        for (ReportTarget target : targets) {
                            if (target.type == ReportTarget.Type.RECIPE && target.removed) {
                                removed.add(target.id);
                            }
                        }
                        update.accept(removed);
                    }

                    @Override public void onError(Exception error) {
                        android.util.Log.w("RecipeModeration", "Could not load removed recipes", error);
                    }
                });
        fragment.getViewLifecycleOwner().getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override public void onDestroy(LifecycleOwner owner) {
                stop.run();
            }
        });
    }
}
