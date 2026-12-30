package com.siit.recipeapp.ui.pantry;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import androidx.activity.result.ActivityResultLauncher;
import androidx.core.content.ContextCompat;

import java.time.LocalDate;

// S2 Trazi dozvolu za obavestenja o roku trajanja
final class PantryExpiryPermission {
    private PantryExpiryPermission() {}

    static void request(Context context, LocalDate expiry, ActivityResultLauncher<String> launcher) {
        if (expiry.isBefore(LocalDate.now()) || ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return;
        }

        SharedPreferences settings = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE);
        if (!settings.getBoolean("notification_permission_requested", false)) {
            settings.edit().putBoolean("notification_permission_requested", true).apply();
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }
}
