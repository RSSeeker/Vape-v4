package gg.vape.friend;

import gg.vape.friend.OnlineFriend;
import gg.vape.friend.ui.OnlineFriendListEntry;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;
import java.util.ArrayList;
import java.util.Map;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;

public class OnlineFriendCache {
    private final Map<Long, OnlineFriendListEntry> listEntriesByUserId;
    private final Map<Long, OnlineFriend> friendsByUserId = new ConcurrentHashMap<Long, OnlineFriend>();

    public OnlineFriendListEntry getOrCreateListEntry(OnlineFriend onlineFriend, Supplier<OnlineFriendListEntry> supplier) {
        long userId = onlineFriend.getUser().getId();
        return this.listEntriesByUserId.computeIfAbsent(userId, ignored -> supplier.get());
    }

    public OnlineFriendCache() {
        this.listEntriesByUserId = new ConcurrentHashMap<Long, OnlineFriendListEntry>();
    }

    @Nullable
    public OnlineFriendListEntry getListEntry(long userId) {
        return this.listEntriesByUserId.get(userId);
    }

    public Collection<OnlineFriend> getFriends() {
        return new ArrayList<OnlineFriend>(this.friendsByUserId.values());
    }


    public OnlineFriend getOrCreateFriend(long userId, Supplier<OnlineFriend> supplier) {
        return this.friendsByUserId.computeIfAbsent(userId, ignored -> supplier.get());
    }

    @Nullable
    public OnlineFriend getFriend(long userId) {
        return this.friendsByUserId.get(userId);
    }

    public void clear() {
        this.friendsByUserId.clear();
        this.listEntriesByUserId.clear();
    }
}

