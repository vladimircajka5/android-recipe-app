package com.siit.recipeapp.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;

public final class ReviewSummaryUi {
    private ReviewSummaryUi() {
    }

    public static void tintStatus(TextView badge, @ColorRes int textColor, @ColorRes int backgroundColor) {
        Context context = badge.getContext();
        badge.setTextColor(ContextCompat.getColor(context, textColor));
        badge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, backgroundColor)));
    }

    public static void showFullText(TextView text) {
        text.setMaxLines(Integer.MAX_VALUE);
        text.setEllipsize(null);
    }
}
