package gg.vape.manager.client;

import gg.vape.friend.FriendModel;
import gg.vape.friend.OnlineFriend;
import gg.vape.friend.UserModel;
import gg.vape.friend.ui.OnlineFriendUiHelper;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

public class OnlineFriendManager {
    private final Set<OnlineFriend> friends = new CopyOnWriteArraySet<OnlineFriend>();


    public void removeFriend(OnlineFriend onlineFriend) {
        if (onlineFriend == null) return;
        OnlineFriend existing = onlineFriend.getUser() == null ? onlineFriend : this.getByUser(onlineFriend.getUser());
        if (existing != null && this.friends.remove(existing)) {
            if (gg.vape.Vape.INSTANCE.getFriendManager() != null) {
                gg.vape.Vape.INSTANCE.getFriendManager().removeFriend(existing.getExternalFriend());
            }
            OnlineFriendUiHelper.refreshFriendLists();
        }
    }

    public void clearFriends() {
        if (gg.vape.Vape.INSTANCE.getFriendManager() != null) {
            for (OnlineFriend friend : this.friends) {
                gg.vape.Vape.INSTANCE.getFriendManager().removeFriend(friend.getExternalFriend());
            }
        }
        this.friends.clear();
        OnlineFriendUiHelper.refreshFriendLists();
    }

    @Nullable
    public OnlineFriend getByDisplayName(String displayName) {
        for (OnlineFriend onlineFriend : this.friends) {
            if (displayName == null || onlineFriend.getDisplayName() == null
                    || !onlineFriend.getDisplayName().equalsIgnoreCase(displayName.trim())) continue;
            return onlineFriend;
        }
        return null;
    }

    public Set<OnlineFriend> getFriends() {
        return this.friends;
    }

    public void addFriend(OnlineFriend onlineFriend) {
        if (onlineFriend != null && this.friends.add(onlineFriend)) OnlineFriendUiHelper.refreshFriendLists();
    }

    @Nullable
    public OnlineFriend getByFriendModel(FriendModel friendModel) {
        return this.getByUser(friendModel.getUser());
    }

    @Nullable
    public OnlineFriend getByUser(UserModel userModel) {
        for (OnlineFriend onlineFriend : this.friends) {
            if (userModel == null || onlineFriend.getUser() == null || onlineFriend.getUser().getId() != userModel.getId()) continue;
            return onlineFriend;
        }
        return null;
    }
}

