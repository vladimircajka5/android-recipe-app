package com.siit.recipeapp.data.model.report;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class ReportTarget {
    public enum Type { RECIPE, COMMENT, PHOTO }

    public static final String PANCAKES_PHOTO_ID = "sample-photo~pancakes";

    public final String id;
    public final Type type;
    public final String title;
    public final String content;
    public final String imageKey;
    public final boolean removed;

    public static String commentTargetId(String recipeId, String commentId) {
        return "comment~" + recipeId + "~" + commentId;
    }

    public static String photoTargetId(String recipeId, String commentId, String photoId) {
        return "photo~" + recipeId + "~" + commentId + "~" + photoId;
    }

    public static String recipePhotoTargetId(String recipeId, boolean main, String url) {
        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
        StringBuilder key = new StringBuilder(64);
        for (byte value : digest) {
            key.append(Character.forDigit((value & 0xFF) >>> 4, 16));
            key.append(Character.forDigit(value & 0x0F, 16));
        }
        return "recipe-photo~" + recipeId + "~" + (main ? "main" : "extra") + "~" + key;
    }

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
