package com.siit.recipeapp.data.remote;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

import com.siit.recipeapp.data.local.mapper.ProposalNotificationMapper;
import com.siit.recipeapp.data.model.account.UserRole;
import com.siit.recipeapp.data.model.notification.AppNotification;
import com.siit.recipeapp.data.model.proposal.CategoryProposal;
import com.siit.recipeapp.data.repository.AppRepositories;
import com.siit.recipeapp.data.repository.CategoryProposalRepository;
import com.siit.recipeapp.domain.service.CategoryProposalService;
import com.siit.recipeapp.domain.service.NotificationService;
import com.siit.recipeapp.notifications.SystemNotificationHelper;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ProposalNotificationSync {
    private static final String TAG = "ProposalNotificationSync";
    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private Runnable stopAuthorListener;
    private Runnable stopAdminListener;
    private ListenerRegistration roleListener;
    private String ownerId;
    private volatile int sessionVersion;
    private volatile int adminVersion;
    private long sessionStartedAt;

    public ProposalNotificationSync(Context context) {
        this.context = context.getApplicationContext();
    }

    public void refreshSession() {
        String currentOwner = UserDataSession.currentOwnerId(context);
        if (currentOwner != null
                && currentOwner.equals(ownerId)
                && stopAuthorListener != null) {
            return;
        }

        stop();
        SystemNotificationHelper.clearProposalNotifications(context);

        if (currentOwner == null) {
            return;
        }

        ownerId = currentOwner;
        sessionStartedAt = System.currentTimeMillis();
        int session = sessionVersion;

        CategoryProposalService proposalService =
                AppRepositories.createCategoryProposalService(
                        AppRepositories.createCategoryProposalRepository(currentOwner));

        NotificationService notificationService =
                createNotificationService(currentOwner, UserRole.USER);

        stopAuthorListener = proposalService.observeMyProposals(
                new CategoryProposalRepository.Observer<List<CategoryProposal>>() {

                    @Override
                    public void onData(List<CategoryProposal> proposals) {
                        if (!activeSession(currentOwner, session)) {
                            return;
                        }

                        for (CategoryProposal proposal : proposals) {
                            if (proposal.isPending() || !proposal.isOwnedBy(currentOwner)) {
                                continue;
                            }

                            AppNotification notification =
                                    ProposalNotificationMapper.forAuthor(context, proposal);

                            saveNotification(
                                    notificationService,
                                    notification,
                                    session,
                                    -1);
                        }
                    }

                    @Override
                    public void onError(Exception error) {
                        Log.w(TAG, "Could not load proposal decisions", error);

                        if (activeSession(currentOwner, session)) {
                            stopAuthorListener = null;
                        }
                    }
                });

        observeRole(currentOwner, session, proposalService);
    }

    private void observeRole(
            String currentOwner,
            int session,
            CategoryProposalService proposalService) {

        roleListener = FirebaseFirestore.getInstance()
                .collection("roles")
                .document(currentOwner)
                .addSnapshotListener(MetadataChanges.INCLUDE,
                        (document, error) -> {

                            if (!activeSession(currentOwner, session)) {
                                return;
                            }

                            if (error != null) {
                                stopAdminObserver();
                                Log.w(TAG, "Could not check administrator role", error);
                                return;
                            }
                            if (document == null
                                    || document.getMetadata().isFromCache()
                                    || document.getMetadata().hasPendingWrites()) {
                                return;
                            }
                            boolean admin = document.exists() && "ADMIN".equals(document.getString("role"));

                            if (admin) {
                                startAdminObserver(currentOwner, session, proposalService);

                            } else {
                                stopAdminObserver();
                            }
                        });
    }

    private void startAdminObserver(String currentOwner, int session, CategoryProposalService proposalService) {

        if (stopAdminListener != null) {
            return;
        }

        int adminRequest = ++adminVersion;

        NotificationService notificationService =
                createNotificationService(currentOwner, UserRole.ADMIN);

        stopAdminListener = proposalService.observeAllProposals(new CategoryProposalRepository.Observer<List<CategoryProposal>>() {

                    @Override
                    public void onData(List<CategoryProposal> proposals) {

                        if (!activeSession(currentOwner, session) || adminRequest != adminVersion) {
                            return;
                        }

                        for (CategoryProposal proposal : proposals) {

                            if (!proposal.isPending()) {
                                continue;
                            }

                            AppNotification notification =
                                    ProposalNotificationMapper.forAdministrator(context, currentOwner, proposal);

                            saveNotification(
                                    notificationService,
                                    notification,
                                    session,
                                    adminRequest);
                        }
                    }

                    @Override
                    public void onError(Exception error) {
                        Log.w(TAG, "Could not load administrator proposals", error);
                        if (activeSession(currentOwner, session) && adminRequest == adminVersion) {
                            stopAdminObserver();
                        }
                    }
                });
    }

    private NotificationService createNotificationService(String userId, UserRole role) {
        return AppRepositories.createNotificationService(
                AppRepositories.createNotificationRepository(context, userId, role));
    }

    private void saveNotification(
            NotificationService service,
            AppNotification notification,
            int session,
            int adminRequest) {

        long startedAt = sessionStartedAt;

        executor.execute(() -> {

            if (!activeSession(notification.getOwnerId(), session)
                    || (notification.isAdminOnly()
                    && adminRequest != adminVersion)) {
                return;
            }

            try {
                boolean inserted = service.saveNotification(notification);

                if (!inserted || notification.getCreatedAt() < startedAt) {
                    return;
                }

                mainHandler.post(() -> {
                    if (!activeSession(notification.getOwnerId(), session)) {
                        return;
                    }

                    if (notification.isAdminOnly() && adminRequest != adminVersion) {
                        return;
                    }
                    SystemNotificationHelper.showProposal(context, notification);
                });

            } catch (RuntimeException error) {
                Log.e(TAG, "Could not save proposal notification", error);
            }
        });
    }

    private boolean activeSession(String userId, int session) {

        return session == sessionVersion && userId.equals(UserDataSession.currentOwnerId(context));
    }

    private void stopAdminObserver() {
        adminVersion++;

        if (stopAdminListener != null) {
            stopAdminListener.run();
            stopAdminListener = null;
        }
    }
    public void stop() {
        sessionVersion++;
        stopAdminObserver();
        if (stopAuthorListener != null) {
            stopAuthorListener.run();
            stopAuthorListener = null;
        }
        if (roleListener != null) {
            roleListener.remove();
            roleListener = null;
        }
        ownerId = null;
    }
}