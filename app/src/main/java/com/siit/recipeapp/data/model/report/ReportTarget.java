package com.siit.recipeapp.data.model.report;

import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class ReportTarget {
    public enum Type { RECIPE, COMMENT, PHOTO }


    public final String id;
    public final Type type;
    public final String title;
    public final String content;
    public final String imageKey;

    public static String commentTargetId(String recipeId, String commentId) {
        return "comment~" + recipeId + "~" + commentId;
    }

    public static String photoTargetId(String recipeId, String commentId, String photoId) {
        return "photo~" + recipeId + "~" + commentId + "~" + photoId;
    }

    public static String recipePhotoTargetId(String recipeId, boolean main, String url) {
        return recipePhotoTargetId(recipeId, main ? "main" : "extra", url);
    }

    @Nullable
    public static String recipeStepPhotoTargetId(String recipeId, String url) {
        return url.startsWith("https://") ? recipePhotoTargetId(recipeId, "step", url) : null;
    }

    private static String recipePhotoTargetId(String recipeId, String slot, String url) {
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
        return "recipe-photo~" + recipeId + "~" + slot + "~" + key;
    }

    public ReportTarget(String id, Type type, String title, String content,
                        String imageKey) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.content = content;
        this.imageKey = imageKey;
    }
}
