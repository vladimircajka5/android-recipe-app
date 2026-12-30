package com.siit.recipeapp.data.model.report;

import androidx.annotation.Nullable;

public final class ContentRemovalNotice {
    public final String reportId;
    public final ReportTarget.Type targetType;
    @Nullable public final String recipeTitle;
    public final long createdAt;
    @Nullable public final Long readAt;

    public ContentRemovalNotice(String reportId, ReportTarget.Type targetType, @Nullable String recipeTitle,
                                long createdAt, @Nullable Long readAt) {
        this.reportId = reportId;
        this.targetType = targetType;
        this.recipeTitle = recipeTitle;
        this.createdAt = createdAt;
        this.readAt = readAt;
    }
}
