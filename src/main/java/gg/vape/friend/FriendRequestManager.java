package gg.vape.friend;

import gg.vape.Vape;
import gg.vape.friend.ui.FriendRequestListPanel;
import gg.vape.friend.ui.OnlineFriendUiHelper;
import gg.vape.friend.ui.OnlineFriendsFrame;
import gg.vape.manager.client.OnlineConnectionManager;
import gg.vape.manager.client.OnlineConnectionState;
import gg.vape.module.none.ClientSettings;
import gg.vape.notification.NotificationText;
import gg.vape.notification.NotificationType;
import gg.vape.protocol.ZeusConnectionManager;
import gg.vape.protocol.packet.FriendRequestUpdateStatus;
import io.netty.channel.Channel;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnmodifiableView;

/** Coordinates network request updates with a consistent local/UI snapshot. */
public class FriendRequestManager {
    private final Map<OnlineFriend, IncomingFriendRequest> incomingRequests = new LinkedHashMap<OnlineFriend, IncomingFriendRequest>();
    private final Map<OnlineFriend, OutgoingFriendRequest> outgoingRequests = new LinkedHashMap<OnlineFriend, OutgoingFriendRequest>();
    private final Set<Long> updatesInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public void removeRequest(FriendRequest request) {
        if (request == null) return;
        synchronized (this) {
            FriendRequest current = request instanceof IncomingFriendRequest ? this.incomingRequests.get(request.getFriend())
                    : request instanceof OutgoingFriendRequest ? this.outgoingRequests.get(request.getFriend()) : null;
            // A late response must not remove a newer request from the same person.
            if (current == null || current.getId() != request.getId()) return;
            if (current instanceof IncomingFriendRequest) this.incomingRequests.remove(current.getFriend());
            else this.outgoingRequests.remove(current.getFriend());
        }
        this.refreshRequestList();
    }

    public void removeRequestsForFriend(OnlineFriend friend) {
        FriendRequest incoming;
        FriendRequest outgoing;
        synchronized (this) {
            incoming = this.incomingRequests.get(friend);
            outgoing = this.outgoingRequests.get(friend);
        }
        this.removeRequest(incoming);
        this.removeRequest(outgoing);
    }

    public synchronized @UnmodifiableView Set<FriendRequest> getAllRequests() {
        LinkedHashSet<FriendRequest> result = new LinkedHashSet<FriendRequest>();
        result.addAll(this.incomingRequests.values());
        result.addAll(this.outgoingRequests.values());
        return result;
    }

    public synchronized boolean hasOutgoingRequest(OnlineFriend friend) {
        return this.outgoingRequests.containsKey(friend);
    }

    public void clear() {
        synchronized (this) {
            this.incomingRequests.clear();
            this.outgoingRequests.clear();
        }
        this.refreshRequestList();
    }

    private FriendRequestListPanel getRequestListPanel() {
        return ClientSettings.getFrame(OnlineFriendsFrame.class).getFriendRequestsPanel().getRequestListPanel();
    }

    private void refreshRequestList() {
        // Network callbacks must not mutate the UI tree. Take the model
        // snapshot when the UI task runs, so a stale queued update cannot
        // resurrect a request removed in the meantime. Do not hold the model
        // lock while acquiring the executor lock.
        ClientSettings.UI_EXECUTOR.execute(() -> this.getRequestListPanel().synchronizeRequests(this.getAllRequests()));
    }

    private boolean canSendUpdate() {
        Channel channel = ZeusConnectionManager.T().u().D();
        if (OnlineConnectionManager.INSTANCE.getConnectionState() == OnlineConnectionState.ONLINE
                && channel != null && channel.isActive()) return true;
        OnlineFriendUiHelper.showNotification(gg.vape.ui.notification.NotificationType.WARNING,
                "Online service is disconnected. Reconnect to manage requests.");
        return false;
    }

    public void declineIncomingRequest(IncomingFriendRequest request) {
        this.updateRequest(request, false);
    }

    public void cancelOutgoingRequest(OutgoingFriendRequest request) {
        this.updateRequest(request, false);
    }

    public void acceptIncomingRequest(IncomingFriendRequest request) {
        this.updateRequest(request, true);
    }

    private void updateRequest(FriendRequest request, boolean accept) {
        if (request == null || !this.canSendUpdate()) return;
        synchronized (this) {
            FriendRequest current = request instanceof IncomingFriendRequest ? this.incomingRequests.get(request.getFriend())
                    : this.outgoingRequests.get(request.getFriend());
            if (current == null || current.getId() != request.getId() || !this.updatesInFlight.add(request.getId())) return;
        }
        // Keep the row until confirmed. If the reply is lost, reconnecting
        // obtains authoritative state instead of pretending it succeeded.
        try {
            ZeusConnectionManager.T().u().Y(request.getId(), accept, response -> {
                this.updatesInFlight.remove(request.getId());
                FriendRequestUpdateStatus expected = accept ? FriendRequestUpdateStatus.ACCEPTED : FriendRequestUpdateStatus.DECLINED;
                if (response.getStatus() == expected) this.removeRequest(request);
                else this.showUnconfirmedUpdate();
            }, () -> {
                this.updatesInFlight.remove(request.getId());
                this.showUnconfirmedUpdate();
            });
        } catch (RuntimeException failure) {
            this.updatesInFlight.remove(request.getId());
            this.showUnconfirmedUpdate();
        }
    }

    private void showUnconfirmedUpdate() {
        OnlineFriendUiHelper.showNotification(gg.vape.ui.notification.NotificationType.WARNING,
                "Request update could not be confirmed. Reconnect and check its status.");
    }

    public void removeRequestById(long requestId) {
        for (FriendRequest request : this.getAllRequests()) {
            if (request.getId() == requestId) {
                this.removeRequest(request);
                return;
            }
        }
    }

    public synchronized @UnmodifiableView Set<FriendRequest> getIncomingRequests() {
        return new LinkedHashSet<FriendRequest>(this.incomingRequests.values());
    }

    public void addRequest(FriendRequest request) {
        if (request == null) return;
        synchronized (this) {
            FriendRequest previous;
            if (request instanceof IncomingFriendRequest) {
                previous = this.incomingRequests.get(request.getFriend());
                if (previous != null && previous.getId() == request.getId()) return;
                this.incomingRequests.put(request.getFriend(), (IncomingFriendRequest)request);
            } else if (request instanceof OutgoingFriendRequest) {
                previous = this.outgoingRequests.get(request.getFriend());
                if (previous != null && previous.getId() == request.getId()) return;
                this.outgoingRequests.put(request.getFriend(), (OutgoingFriendRequest)request);
            } else return;
        }
        this.refreshRequestList();
        if (request instanceof IncomingFriendRequest
                && OnlineConnectionManager.INSTANCE.getFriendRequestNotificationTimer().hasTimeElapsed(5000L)) {
            Vape.INSTANCE.getNotificationManager().show("Friend request",
                    NotificationText.localize("Incoming friend request from ") + request.getFriend().getDisplayName(),
                    NotificationType.FRIENDS_NEW_REQUEST, 4000L);
        }
    }

    @Nullable
    public synchronized FriendRequest getRequestForFriend(OnlineFriend friend) {
        FriendRequest incoming = this.incomingRequests.get(friend);
        return incoming != null ? incoming : this.outgoingRequests.get(friend);
    }
}
