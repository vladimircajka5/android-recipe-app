package com.siit.recipeapp.data.model.report;

public final class ReportTarget {
    public enum Type { RECIPE, COMMENT, PHOTO }

    public final String id;
    public final Type type;
    public final String title;
    public final String content;
    public final String imageKey;
    public final boolean removed;

    public ReportTarget(String id, Type type, String title, String content,
                        String imageKey, boolean removed) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.content = content;
        this.imageKey = imageKey;
        this.removed = removed;
    }
}
