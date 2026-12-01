package gg.vape.manager.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import gg.vape.Vape;
import gg.vape.friend.ExternalFriend;
import gg.vape.friend.Friend;
import gg.vape.friend.FriendEntry;
import gg.vape.friend.ui.OnlineFriendUiHelper;
import gg.vape.mapping.MappedClasses;
import gg.vape.notification.NotificationText;
import gg.vape.utils.RayTraceUtil;
import gg.vape.value.BooleanValue;
import gg.vape.value.ColorValue;
import gg.vape.wrapper.impl.Entity;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.EntityOtherPlayerMP;
import gg.vape.wrapper.impl.EntityPlayer;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RayTraceResult;
import java.awt.Color;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

public class FriendManager {
    public BooleanValue useFriends;
    public BooleanValue spoofAlias;
    private static String obfuscationMarker;
    public ColorValue friendColor;
    public BooleanValue useAlias;
    private final Set<FriendEntry> friends = new CopyOnWriteArraySet<FriendEntry>();
    public BooleanValue recolorVisuals;

    public static String getObfuscationMarker() {
        return obfuscationMarker;
    }

    public static void setObfuscationMarker(String marker) {
        obfuscationMarker = marker;
    }

    public void refreshPlayerNames() {
        if (!Minecraft.isOnGameThread()) {
            Minecraft.v(this::refreshPlayerNames);
            return;
        }
        if (Minecraft.theWorld().isNull()) {
            return;
        }
        for (Object playerObject : Minecraft.theWorld().X()) {
            if (playerObject == null) {
                return;
            }
            new EntityPlayer(playerObject).w$src$V$1iu649y();
        }
    }

    @Nullable
    public FriendEntry findTargetedFriend(String name, boolean respectEnabledSetting) {
        if (this.useFriends.getEffectiveValue().booleanValue() || !respectEnabledSetting) {
            ArrayList<FriendEntry> matches = this.getFriendsByName(name);
            if (matches.isEmpty()) {
                return null;
            }
            return matches.stream().filter(FriendEntry::isTargeted).findFirst().orElse(null);
        }
        return null;
    }

    static {
        FriendManager.setObfuscationMarker("p5mJgc");
    }

    public void removeFriend(FriendEntry friendEntry) {
        synchronized (this.friends) {
            if (friendEntry == null || !this.friends.remove(friendEntry)) return;
        }
        this.refreshPlayerNames();
        OnlineFriendUiHelper.refreshMinecraftFriends();
        if (friendEntry.isPersistent()) Vape.INSTANCE.saveAndStop();
    }

    /** Called when a retained friend's alias or targeting preference changes. */
    public void friendChanged(FriendEntry friendEntry) {
        if (friendEntry == null || !this.friends.contains(friendEntry)) return;
        this.refreshPlayerNames();
        OnlineFriendUiHelper.refreshMinecraftFriends();
        if (friendEntry.isPersistent()) Vape.INSTANCE.saveAndStop();
    }

    public JsonArray toJson() {
        JsonArray jsonArray = new JsonArray();
        synchronized (this.friends) {
            for (FriendEntry friendEntry : this.friends) {
                if (!friendEntry.isPersistent()) continue;
                jsonArray.add((JsonElement)friendEntry.toJson());
            }
        }
        return jsonArray;
    }

    private static Exception propagateException(Exception exception) {
        return exception;
    }

    public void toggleCrosshairTarget() {
        if (Minecraft.currentScreen().isNotNull()) {
            return;
        }
        RayTraceResult rayTraceResult = RayTraceUtil.o();
        if (rayTraceResult.isNull()) {
            return;
        }
        Entity entity = rayTraceResult.getEntity();
        if (entity.isNull()) {
            return;
        }
        if (entity.isInstance(MappedClasses.lG)) {
            EntityOtherPlayerMP entityOtherPlayerMP = new EntityOtherPlayerMP(entity);
            String name = entityOtherPlayerMP.getName();
            ArrayList<FriendEntry> matches = this.getFriendsByName(name);
            if (matches.isEmpty()) {
                this.addFriend(new Friend(name, name));
                Vape.INSTANCE.getNotificationManager().showInfo("\u00a7aAdded\u00a7r " + name + " " + NotificationText.localize("to friends"), "", 2000L);
            } else {
                this.removeFriend(matches.get(0));
                Vape.INSTANCE.getNotificationManager().showInfo("\u00a7cRemoved\u00a7r " + name + " " + NotificationText.localize("from friends"), "", 2000L);
            }
        }
    }

    @Nullable
    public FriendEntry findTargetedFriend(String name) {
        return this.findTargetedFriend(name, true);
    }

    public boolean isFriend(EntityLivingBase entityLivingBase) {
        boolean matchesName = this.isFriend(entityLivingBase.getName());
        boolean matchesUuid = this.isFriend(entityLivingBase.X$src$Ljava_util_UUID_$1o5dyg6().toString());
        return matchesName || matchesUuid;
    }

    public boolean isFriend(String name) {
        if (!this.useFriends.getEffectiveValue().booleanValue()) {
            return false;
        }
        ArrayList<FriendEntry> matches = this.getFriendsByName(name);
        return !matches.isEmpty() && matches.stream().anyMatch(FriendEntry::isTargeted);
    }

    public ArrayList<FriendEntry> getFriendsByName(String name) {
        ArrayList<FriendEntry> matches = new ArrayList<FriendEntry>();
        if (name == null) return matches;
        for (FriendEntry friendEntry : this.friends) {
            if (friendEntry.getName() == null || !friendEntry.getName().equalsIgnoreCase(name)) continue;
            matches.add(friendEntry);
        }
        return matches;
    }

    public void addFriend(FriendEntry friendEntry) {
        if (friendEntry == null || friendEntry.getName() == null) return;
        if (friendEntry.isPersistent() && friendEntry.getName().trim().isEmpty()) return;
        // A local entry and an online-synchronized entry may share a name.
        // Replacing one must not remove the other. Serialize this compound
        // operation so simultaneous additions cannot leave duplicates.
        synchronized (this.friends) {
            for (FriendEntry existing : this.getFriendsByName(friendEntry.getName())) {
                if ((friendEntry instanceof ExternalFriend) != (existing instanceof ExternalFriend)) continue;
                this.friends.remove(existing);
            }
            this.friends.add(friendEntry);
        }
        this.refreshPlayerNames();
        OnlineFriendUiHelper.refreshMinecraftFriends();
        if (friendEntry.isPersistent()) Vape.INSTANCE.saveAndStop();
    }

    private void onSpoofAliasChanged(BooleanValue ignored) {
        this.refreshPlayerNames();
    }

    public void loadFriends(JsonArray jsonArray) {
        if (jsonArray == null) return;
        // An empty serialized list is meaningful: remove local entries, but
        // preserve transient entries owned by the online-friend connection.
        synchronized (this.friends) {
            for (FriendEntry entry : this.friends) if (entry.isPersistent()) this.friends.remove(entry);
            for (JsonElement json : jsonArray) {
                try {
                    if (json == null || !json.isJsonObject()) continue;
                    Friend friend = new Friend("", "").loadJson(json.getAsJsonObject());
                    if (friend.getName() == null || friend.getName().trim().isEmpty()) continue;
                    for (FriendEntry existing : this.getFriendsByName(friend.getName())) {
                        if (existing.isPersistent()) this.friends.remove(existing);
                    }
                    this.friends.add(friend);
                } catch (RuntimeException invalid) {
                    // Ignore a malformed row without discarding valid neighbors.
                }
            }
        }
        this.refreshPlayerNames();
        OnlineFriendUiHelper.refreshMinecraftFriends();
    }

    public Set<FriendEntry> getFriends() {
        return this.friends;
    }

    public void clearFriends() {
        boolean hadPersistent = false;
        synchronized (this.friends) {
            for (FriendEntry entry : this.friends) if (entry.isPersistent()) hadPersistent = true;
            if (this.friends.isEmpty()) return;
            this.friends.clear();
        }
        this.refreshPlayerNames();
        OnlineFriendUiHelper.refreshMinecraftFriends();
        if (hadPersistent) Vape.INSTANCE.saveAndStop();
    }

    public FriendManager() {
        this.useFriends = BooleanValue.create(this, "Use friends", true, "If enabled, any usernames inside your Minecraft friends list will be excluded from certain modules\nFor example they will not be targeted by KillAura");
        this.useAlias = BooleanValue.create(this, "Use alias", true);
        this.spoofAlias = BooleanValue.create(this, "Spoof alias", false, "Replace the friend's name in chat, tablist, and regular nametags with their alias.");
        this.recolorVisuals = BooleanValue.create(this, "Recolor visuals", true, "Re-colors certain render modules to use \"Friends Color\" on friends");
        this.friendColor = ColorValue.create(this, "Friends Color", new Color(66, 244, 137));
        this.spoofAlias.addChangeListener(this::onSpoofAliasChanged);
        this.recolorVisuals.addDependentValues(this.friendColor);
        this.useAlias.addDependentValues(this.spoofAlias);
    }
}

