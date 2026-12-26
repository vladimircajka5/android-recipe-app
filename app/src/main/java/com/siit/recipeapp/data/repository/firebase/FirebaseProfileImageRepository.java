package com.siit.recipeapp.data.repository.firebase;

import android.net.Uri;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.siit.recipeapp.data.repository.ProfileImageRepository;

// Cuva referencu profilne fotografije u Firestore bazi.
public class FirebaseProfileImageRepository implements ProfileImageRepository {
    // Veze
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore firestore = FirebaseFirestore.getInstance();


    // ===== Zamena fotografije =====

    // Upis novog URL-a i citanje prethodnog u jednoj Firestore transakciji.
    // Poziva se van UI niti.
    @Override
    public String replaceImageUrl(String ownerId, String imageUrl) throws Exception {
        // Promena je dozvoljena samo vlasniku verifikovane sesije.
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || !user.isEmailVerified() || !user.getUid().equals(ownerId)) {
            throw new IllegalStateException("A verified Firebase session is required.");
        }

        // Prazan URL oznacava uklanjanje profilne fotografije.
        String url = imageUrl.trim();
        if (!url.isEmpty() && !isValidImageUrl(url)) {
            throw new IllegalArgumentException("Invalid profile image URL.");
        }

        DocumentReference reference = firestore.collection("users").document(ownerId);
        // Tasks.await blokira radnu nit do potvrde transakcije.
        // Prethodni URL koristimo za ciscenje stare fotografije nakon uspesnog upisa.
        return Tasks.await(firestore.runTransaction(transaction -> {
            String previous = transaction.get(reference).getString("profileImageUrl");
            transaction.update(reference, "profileImageUrl", url);
            return previous;
        }));
    }

    // ===== Privatne metode =====

    // Dozvoljavamo samo HTTPS URL-ove
    private boolean isValidImageUrl(String url) {

        if (url.length() > 2048) return false;

        Uri uri = Uri.parse(url);

        return "https".equalsIgnoreCase(uri.getScheme())
                && uri.getHost() != null
                && !uri.getHost().isEmpty()
                && uri.getUserInfo() == null;
    }
}
