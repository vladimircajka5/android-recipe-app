package com.siit.recipeapp.data.model.recipe;

import java.util.Date;

public final class RecipeComment {
    public final String id;
    public final String parentId;
    public final String authorId;
    public final String authorName;
    public final String body;
    public final Date createdAt;

    public RecipeComment(String id, String parentId, String authorId, String authorName,
                         String body, Date createdAt) {
        this.id = id;
        this.parentId = parentId;
        this.authorId = authorId;
        this.authorName = authorName;
        this.body = body;
        this.createdAt = createdAt;
    }
}
