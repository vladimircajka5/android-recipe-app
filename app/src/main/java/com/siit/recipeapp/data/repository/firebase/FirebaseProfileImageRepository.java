package com.siit.recipeapp.data.repository.firebase;

import android.net.Uri;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.siit.recipeapp.data.repository.ProfileImageRepository;

public class FirebaseProfileImageRepository implements ProfileImageRepository {
    // Veze
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore firestore = FirebaseFirestore.getInstance();

    // ===== Funkcionalnosti =====

    // Citanje URL-a slike
    @Override
    public void loadImageUrl(String userId, LoadCallback callback) {

        firestore.collection("users")
                .document(userId)
                .get()
                .addOnSuccessListener(document -> {

                    String imageUrl = document.getString("profileImageUrl");
                    callback.onSuccess(imageUrl);
                })
                .addOnFailureListener(error -> {
                    callback.onError("IMAGE_LOAD_FAILED");
                });
    }

    // Cuvanje URL-a slike
    @Override
    public void saveImageUrl(String imageUrl, SaveCallback callback) {

        FirebaseUser user = auth.getCurrentUser();

        if (user == null || !user.isEmailVerified()) {
            callback.onError("NO_USER");
            return;
        }

        String url = imageUrl.trim();

        // Prazan URL znaci uklanjanje profilne slike
        if (!url.isEmpty() && !isValidImageUrl(url)) {
            callback.onError("INVALID_URL");
            return;
        }

        firestore.collection("users")
                .document(user.getUid())
                .update("profileImageUrl", url)
                .addOnSuccessListener(unused -> {
                    callback.onSuccess();
                })
                .addOnFailureListener(error -> {
                    callback.onError("IMAGE_SAVE_FAILED");
                });
    }

    // Upis novog URL-a i citanje prethodnog u jednoj Firestore transakciji.
    // Poziva se van UI niti.
    @Override
    public String replaceImageUrl(String ownerId, String imageUrl) throws Exception {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || !user.isEmailVerified() || !user.getUid().equals(ownerId)) {
            throw new IllegalStateException("A verified Firebase session is required.");
        }

        String url = imageUrl.trim();
        if (!url.isEmpty() && !isValidImageUrl(url)) {
            throw new IllegalArgumentException("Invalid profile image URL.");
        }

        DocumentReference reference = firestore.collection("users").document(ownerId);
        return Tasks.await(firestore.runTransaction(transaction -> {
            String previous = transaction.get(reference).getString("profileImageUrl");
            transaction.update(reference, "profileImageUrl", url);
            return previous;
        }));
    }

    // ===== Privatne metode =====

    // Dozvoljavamo samo HTTPS URL-ove
    private boolean isValidImageUrl(String url) {

        if (url.length() > 2048) {
            return false;
        }

        Uri uri = Uri.parse(url);

        return "https".equalsIgnoreCase(uri.getScheme())
                && uri.getHost() != null
                && !uri.getHost().isEmpty()
                && uri.getUserInfo() == null;
    }
}
