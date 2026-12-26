package com.siit.recipeapp.data.repository.firebase;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;
import com.siit.recipeapp.data.model.account.AdminAccount;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.repository.AuthRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Upravlja Firebase nalozima, profilima i administratorskim ulogama.
public class FirebaseAuthRepository implements AuthRepository {

    // Veze
    private final FirebaseAuth auth;
    private final FirebaseFirestore firestore;

    // Constructor
    public FirebaseAuthRepository() {
        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
    }


    // ===== Registracija =====

    // Registracija korisnika
    @Override
    public void register(String username, String email, String password, RegisterCallback callback) {

        // Normalizovan kljuc omogucava jedinstveno ime nezavisno od velikih slova.
        String usernameKey = username.trim().toLowerCase(Locale.ROOT);

        if (!isValidUsernameKey(usernameKey)) {
            callback.onError("Enter a valid username.");
            return;
        }

        // Auth vraca Task<AuthResult>; listener se poziva tek po uspesnom kreiranju naloga.
        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result ->
                        completeRegistration(result.getUser(), username, email, usernameKey, callback))
                .addOnFailureListener(error -> callback.onError(error.getMessage()));
    }


    private void completeRegistration(
            FirebaseUser user,
            String username,
            String email,
            String usernameKey,
            RegisterCallback callback) {

        // Firebase nalog je kreiran; sada rezervisemo korisnicko ime.
        if (user == null) {
            callback.onError("Unable to create user.");
            return;
        }

        DocumentReference usernameRef = firestore
                .collection("usernames")
                .document(usernameKey);

        DocumentReference userRef = firestore
                .collection("users")
                .document(user.getUid());

        // Korisnicko ime
        Map<String, Object> usernameData = new HashMap<>();
        usernameData.put("uid", user.getUid());
        usernameData.put("email", user.getEmail());

        // Korisnicki profil
        Map<String, Object> userData = new HashMap<>();
        userData.put("uid", user.getUid());
        userData.put("username", username.trim());
        userData.put("usernameKey", usernameKey);
        userData.put("email", email);
        userData.put("biography", "");
        userData.put("region", "");
        userData.put("profileImageUrl", "");
        userData.put("createdAt", FieldValue.serverTimestamp());

        // Transakcija cita rezervaciju pre upisa i ponavlja se pri konkurentnoj izmeni.
        // Ili se oba dokumenta upisuju, ili nijedan.
        firestore.runTransaction(transaction -> {

            DocumentSnapshot existing = transaction.get(usernameRef);

            if (existing.exists()) {
                throw new FirebaseFirestoreException(
                        "Username is already taken.",
                        FirebaseFirestoreException.Code.ALREADY_EXISTS
                );
            }

            transaction.set(usernameRef, usernameData);
            transaction.set(userRef, userData);

            return null;

        }).addOnSuccessListener(unused -> sendVerification(user, callback))
                .addOnFailureListener(error -> rollbackRegistration(user, error, callback));
    }

    // Nalog i profil postoje cak i kada slanje aktivacionog mejla ne uspe.
    private void sendVerification(FirebaseUser user, RegisterCallback callback) {
        user.sendEmailVerification()
                .addOnCompleteListener(emailTask -> {
                    auth.signOut();
                    callback.onSuccess(emailTask.isSuccessful());
                });
    }

    // Auth i Firestore nisu jedna transakcija; neuspeo Firestore upis zahteva pokusaj brisanja Auth naloga.
    private void rollbackRegistration(FirebaseUser user, Exception error, RegisterCallback callback) {
        user.delete().addOnCompleteListener(deleteTask -> {
            auth.signOut();

            if (deleteTask.isSuccessful()) {
                callback.onError(error.getMessage());
            } else {
                callback.onError(
                        "Registration failed. The account could not "
                                + "be cleaned up automatically."
                );
            }
        });
    }


    // ===== Prijava =====

    @Override
    public void login(String identifier, String password, OperationCallback callback) {

        String value = identifier.trim();

        // Prijava preko emaila
        if (value.contains("@")) {
            loginWithEmail(value, password, callback);
            return;
        }

        // Firebase Auth prihvata email, zato prvo citamo email iz rezervacije imena.
        String usernameKey = value.toLowerCase(Locale.ROOT);

        firestore.collection("usernames")
                .document(usernameKey)
                .get()
                .addOnSuccessListener(document -> {

                    String email = document.getString("email");

                    if (email == null || email.isEmpty()) {
                        callback.onError("LOGIN_FAILED");
                        return;
                    }

                    loginWithEmail(email, password, callback);
                })
                .addOnFailureListener(error -> callback.onError("LOGIN_FAILED"));
    }


    // Prijava u Firebase pomocu emaila
    private void loginWithEmail(String email, String password, OperationCallback callback) {

        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {

                    FirebaseUser user = result.getUser();

                    if (user == null) {
                        auth.signOut();
                        callback.onError("LOGIN_FAILED");
                        return;
                    }

                    // reload osvezava podatke o nalogu sa servera pre provere verifikacije.
                    user.reload().addOnCompleteListener(task -> {

                        if (!task.isSuccessful()) {
                            auth.signOut();
                            callback.onError("LOGIN_FAILED");
                        } else if (!user.isEmailVerified()) {
                            // Ponovi slanje aktivacionog mejla i odjavi neverifikovanog korisnika.
                            user.sendEmailVerification().addOnCompleteListener(emailTask -> {
                                auth.signOut();

                                if (emailTask.isSuccessful()) {
                                    callback.onError("VERIFICATION_RESENT");
                                } else {
                                    callback.onError("VERIFICATION_SEND_FAILED");
                                }
                            });
                        } else {
                            callback.onSuccess();
                        }
                    });
                })
                .addOnFailureListener(error -> callback.onError("LOGIN_FAILED"));
    }


    // Slanje emaila za resetovanje lozinke
    @Override
    public void sendPasswordResetEmail(String email, OperationCallback callback) {
        auth.sendPasswordResetEmail(email.trim())
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(error ->
                        callback.onError("Unable to send password reset email."));
    }

    // Odjava korisnika
    @Override
    public void logout() {
        auth.signOut();
    }


    // ===== Promena lozinke =====

    @Override
    public void changePassword(String currentPassword, String newPassword, OperationCallback callback) {

        FirebaseUser user = auth.getCurrentUser();

        // Provera da li je korisnik prijavljen
        if (user == null || user.getEmail() == null) {
            callback.onError("NO_USER");
            return;
        }

        // Priprema podataka za ponovnu autentifikaciju
        AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), currentPassword);

        // Osetljiva operacija zahteva ponovnu autentifikaciju pre izmene lozinke.
        user.reauthenticate(credential)
                .addOnSuccessListener(unused -> {

                    // Postavljanje nove lozinke
                    user.updatePassword(newPassword)
                            .addOnSuccessListener(result -> callback.onSuccess())
                            .addOnFailureListener(error -> callback.onError("CHANGE_FAILED"));
                })
                .addOnFailureListener(error -> {

                    // Neuspesna provera trenutne lozinke
                    if (error instanceof FirebaseAuthInvalidCredentialsException) {
                        callback.onError("WRONG_PASSWORD");
                    } else {
                        callback.onError("CHANGE_FAILED");
                    }
                });
    }


    // ===== Sesija =====

    // Provera postojece prijave
    @Override
    public boolean hasVerifiedSession() {
        return getOwnerId() != null;
    }

    @Override
    public String getOwnerId() {
        // Cita trenutno poznatu Auth sesiju, bez novog mreznog zahteva.
        FirebaseUser user = auth.getCurrentUser();
        return isVerified(user) ? user.getUid() : null;
    }


    // ===== Administratorske uloge =====

    // Citanje uloge trenutno prijavljenog korisnika
    @Override
    public void getCurrentRole(RoleCallback callback) {

        FirebaseUser user = auth.getCurrentUser();

        if (!isVerified(user)) {
            callback.onError("NO_USER");
            return;
        }

        // Uloga se cita sa servera, bez oslanjanja na lokalni Firestore cache.
        firestore.collection("roles")
                .document(user.getUid())
                .get(Source.SERVER)
                .addOnSuccessListener(document -> {

                    String role = document.getString("role");

                    if ("ADMIN".equals(role)) {
                        callback.onSuccess(UserRole.ADMIN);
                    } else {
                        callback.onSuccess(UserRole.USER);
                    }
                })
                .addOnFailureListener(error -> callback.onError("ROLE_FAILED"));
    }


    // Dodela administratorske uloge drugom korisniku
    @Override
    public void grantAdmin(String username, OperationCallback callback) {

        FirebaseUser currentUser = auth.getCurrentUser();

        if (!isVerified(currentUser)) {
            callback.onError("NO_USER");
            return;
        }

        String usernameKey = username.trim().toLowerCase(Locale.ROOT);

        if (!isValidUsernameKey(usernameKey)) {
            callback.onError("INVALID_USERNAME");
            return;
        }

        // Osvezi ID token pre upisa uloge; pravo upisa i dalje proveravaju Firestore pravila.
        currentUser.getIdToken(true)
                .addOnSuccessListener(token -> findAdminTarget(usernameKey, currentUser, callback))
                .addOnFailureListener(error -> callback.onError("GRANT_FAILED"));
    }

    private void findAdminTarget(String usernameKey, FirebaseUser currentUser, OperationCallback callback) {
        firestore.collection("usernames")
                .document(usernameKey)
                .get(Source.SERVER)
                .addOnSuccessListener(document -> {
                    String targetUid = document.getString("uid");

                    if (targetUid == null || targetUid.isEmpty()) {
                        callback.onError("USER_NOT_FOUND");
                        return;
                    }

                    if (targetUid.equals(currentUser.getUid())) {
                        callback.onError("SELF_ASSIGNMENT");
                        return;
                    }

                    grantRole(targetUid, callback);
                })
                .addOnFailureListener(error -> callback.onError("GRANT_FAILED"));
    }

    private void grantRole(String targetUid, OperationCallback callback) {
        DocumentReference roleRef = firestore.collection("roles").document(targetUid);
        roleRef.get(Source.SERVER)
                .addOnSuccessListener(roleDocument -> {
                    if (roleDocument.exists()) {
                        callback.onError("ALREADY_ADMIN");
                        return;
                    }

                    Map<String, Object> roleData = new HashMap<>();
                    roleData.put("role", "ADMIN");

                    // Firestore pravila proveravaju pravo dodele.
                    roleRef.set(roleData)
                            .addOnSuccessListener(unused -> callback.onSuccess())
                            .addOnFailureListener(error -> callback.onError("GRANT_FAILED"));
                })
                .addOnFailureListener(error -> callback.onError("GRANT_FAILED"));
    }


    // Citanje administratora i njihovih profila
    @Override
    public void getAdmins(AdminListCallback callback) {

        if (!hasVerifiedSession()) {
            callback.onError("NO_USER");
            return;
        }

        firestore.collection("roles")
                .whereEqualTo("role", "ADMIN")
                .get(Source.SERVER)
                .addOnSuccessListener(roles -> {

                    // Kolekcija roles sadrzi uloge, pa za svaki UID ucitavamo zaseban profil.
                    List<Task<DocumentSnapshot>> requests = new ArrayList<>();

                    for (DocumentSnapshot role : roles.getDocuments()) {
                        requests.add(firestore.collection("users")
                                .document(role.getId()).get(Source.SERVER));
                    }

                    // Lista se vraca tek kada sva citanja profila uspeju, bez blokiranja glavne niti.
                    Tasks.whenAllSuccess(requests)
                            .addOnSuccessListener(results -> {

                                List<AdminAccount> admins = new ArrayList<>();

                                for (Object result : results) {
                                    DocumentSnapshot profile = (DocumentSnapshot) result;

                                    String username = profile.getString("username");
                                    String email = profile.getString("email");

                                    admins.add(new AdminAccount(profile.getId(),
                                            username == null ? profile.getId() : username,
                                            email == null ? "" : email));
                                }

                                // Prikaz administratora po korisnickom imenu.
                                admins.sort((first, second) ->
                                        first.username.compareToIgnoreCase(second.username));

                                callback.onSuccess(admins);
                            })
                            .addOnFailureListener(error -> callback.onError("ADMIN_LIST_FAILED"));
                })
                .addOnFailureListener(error -> callback.onError("ADMIN_LIST_FAILED"));
    }

    // Brisanje administratorske uloge, bez brisanja korisnika
    @Override
    public void revokeAdmin(String userId, OperationCallback callback) {

        FirebaseUser currentUser = auth.getCurrentUser();

        if (!isVerified(currentUser)) {
            callback.onError("NO_USER");
            return;
        }

        if (userId == null || userId.isBlank() || userId.contains("/")) {
            callback.onError("USER_NOT_FOUND");
            return;
        }

        if (currentUser.getUid().equals(userId)) {
            callback.onError("SELF_ASSIGNMENT");
            return;
        }

        // Firestore pravila proveravaju administratorsku ulogu i ciljni nalog.
        firestore.collection("roles")
                .document(userId)
                .delete()
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(error -> callback.onError("REVOKE_FAILED"));
    }


    // ===== Zajednicke pomocne metode =====

    private boolean isVerified(FirebaseUser user) {
        return user != null && user.isEmailVerified();
    }

    private boolean isValidUsernameKey(String key) {
        return !key.isEmpty() && !key.contains("/") && !key.equals(".") && !key.equals("..");
    }
}
