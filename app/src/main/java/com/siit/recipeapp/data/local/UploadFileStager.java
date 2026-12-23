package com.siit.recipeapp.data.local;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public final class UploadFileStager {
    private final Context context;

    public UploadFileStager(Context context) {
        this.context = context.getApplicationContext();
    }

    public void copyToFile(Uri source, File destination, long maxBytes) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        try (InputStream input = resolver.openInputStream(source);
             OutputStream output = new FileOutputStream(destination)) {
            if (input == null) {
                throw new IOException("Unable to open selected media");
            }
            byte[] buffer = new byte[8192];
            int count;
            long written = 0;
            while ((count = input.read(buffer)) != -1) {
                written += count;
                if (written > maxBytes) {
                    throw new IOException("Selected media exceeds its size limit");
                }
                output.write(buffer, 0, count);
            }
        } catch (IOException | RuntimeException error) {
            if (destination.exists() && !destination.delete()) {
                error.addSuppressed(new IOException("Could not remove partially copied media"));
            }
            throw error;
        }
    }
}