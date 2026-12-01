package gg.vape.friend;

import gg.vape.friend.ui.OnlineFriendUiHelper;
import gg.vape.protocol.ZeusConnectionManager;
import gg.vape.protocol.packet.FriendRequestResponsePacket;
import gg.vape.protocol.packet.FriendRequestResponseStatus;
import gg.vape.ui.notification.NotificationMessage;
import gg.vape.ui.notification.NotificationType;

public class FriendRequestService {
    public static void sendFriendRequest(String username) {
        String name = username == null ? "" : username.trim();
        if (name.isEmpty() || name.length() > 16) {
            OnlineFriendUiHelper.showNotification(NotificationType.WARNING, "Enter an online username (1–16 characters).");
            return;
        }
        io.netty.channel.Channel channel = ZeusConnectionManager.T().u().D();
        if (gg.vape.manager.client.OnlineConnectionManager.INSTANCE.getConnectionState()
                != gg.vape.manager.client.OnlineConnectionState.ONLINE || channel == null || !channel.isActive()) {
            OnlineFriendUiHelper.showNotification(NotificationType.WARNING, "Online service is disconnected. Reconnect to send a request.");
            return;
        }
        ZeusConnectionManager.T().u().Z(name, FriendRequestService::lambda$sendFriendRequest$0,
                () -> OnlineFriendUiHelper.showNotification(NotificationType.WARNING,
                        "Invite could not be confirmed. Reconnect and check your requests."));
    }

    private static void lambda$sendFriendRequest$0(FriendRequestResponsePacket friendRequestResponsePacket) {
        String responseMessage;
        NotificationType notificationType;
        if (friendRequestResponsePacket.getStatus() == FriendRequestResponseStatus.SENT) {
            notificationType = NotificationType.FRIENDINVITESENT;
            responseMessage = "Friend invite sent";
        } else if (friendRequestResponsePacket.getStatus() == FriendRequestResponseStatus.ALREADY_SENT) {
            notificationType = NotificationType.WARNING;
            responseMessage = "You've already sent a friend request to this person";
        } else if (friendRequestResponsePacket.getStatus() == FriendRequestResponseStatus.SELF_REQUEST) {
            notificationType = NotificationType.WARNING;
            responseMessage = "You cannot friend yourself";
        } else if (friendRequestResponsePacket.getStatus() == FriendRequestResponseStatus.ALREADY_FRIENDS) {
            notificationType = NotificationType.WARNING;
            responseMessage = "You're already friends";
        } else if (friendRequestResponsePacket.getStatus() == FriendRequestResponseStatus.INVALID_USER) {
            notificationType = NotificationType.WARNING;
            responseMessage = "Failed to find user";
        } else {
            notificationType = NotificationType.WARNING;
            responseMessage = "Unknown error";
        }
        OnlineFriendUiHelper.showNotification(new NotificationMessage(notificationType, responseMessage));
    }
}
