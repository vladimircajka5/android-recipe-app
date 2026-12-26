package com.siit.recipeapp.data.repository.supabase;

import android.content.Context;
import android.net.Uri;

import java.util.UUID;

// Skladistenje profilnih fotografija u Supabase Storage-u.
public final class SupabaseProfilePhotos {

    // Konstante
    private static final String BUCKET = "profile-photos";

    // Veze
    private final SupabaseStorage storage;


    // Constructor
    public SupabaseProfilePhotos(Context context) {
        storage = new SupabaseStorage(context);
    }


    // ===== Dodavanje =====

    public String upload(Uri source, String ownerId) throws Exception {

        // Profilna fotografija dolazi iz Android biraca sadrzaja.
        if (source == null || !"content".equals(source.getScheme())) {
            throw new IllegalArgumentException("Select a photo from the device.");
        }
        SupabaseStorage.checkConfiguration();
        String token = SupabaseStorage.requestToken(ownerId);
        // Nova fotografija dobija poseban UUID kako bi stara mogla ostati do potvrde upisa profila.
        String path = photoFolder(ownerId) + UUID.randomUUID();
        return storage.upload(source, BUCKET, path, token);
    }


    // ===== Brisanje =====

    // Brisemo iskljucivo profilne fotografije iz foldera vlasnika.
    public void delete(String photoUrl, String ownerId) throws Exception {
        SupabaseStorage.checkConfiguration();
        String token = SupabaseStorage.requestToken(ownerId);
        String path = ownedPhotoPath(photoUrl, ownerId);
        storage.delete(BUCKET, path, token);
    }


    // ===== Pomocne metode =====

    public static boolean isConfigured() {
        return SupabaseStorage.isConfigured();
    }

    private static String photoFolder(String ownerId) {
        if (ownerId == null || !ownerId.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Invalid photo path.");
        }
        return ownerId + "/";
    }

    private static String publicUrl(String path) {
        return SupabaseStorage.publicUrl(BUCKET, path);
    }

    public static boolean isOwnedPhoto(String url, String ownerId) {
        try {
            ownedPhotoPath(url, ownerId);
            return true;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private static String ownedPhotoPath(String url, String ownerId) {
        // URL mora pripadati tacno folderu vlasnika i imati ispravan UUID naziv.
        String folder = photoFolder(ownerId);
        String prefix = publicUrl(folder);
        if (url != null && url.startsWith(prefix)) {
            String id = url.substring(prefix.length());
            if (id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                return folder + id;
            }
        }
        throw new IllegalArgumentException("Photo does not belong to this profile.");
    }
}
