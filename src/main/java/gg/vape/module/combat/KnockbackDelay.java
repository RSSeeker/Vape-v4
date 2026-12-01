package gg.vape.module.combat;

import gg.vape.Vape;
import gg.vape.combat.AttackPacketTimingTracker;
import gg.vape.event.EventHandler;
import gg.vape.event.EventPriority;
import gg.vape.event.impl.EventPacketReceive;
import gg.vape.event.impl.EventPreTick;
import gg.vape.event.impl.EventWorldChange;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.control.SecondaryActionControlClaim;
import gg.vape.module.control.SharedModuleControlClaims;
import gg.vape.utils.MathUtil;
import gg.vape.utils.RotationUtil;
import gg.vape.utils.network.PacketDispatchGuard;
import gg.vape.value.BooleanValue;
import gg.vape.value.NumberValue;
import gg.vape.value.RandomValue;
import gg.vape.wrapper.impl.Entity;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.NetHandlerPlayClientImpl;
import gg.vape.wrapper.impl.NetworkManager;
import gg.vape.wrapper.impl.Packet;
import gg.vape.wrapper.impl.WorldClient;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Random;

public class KnockbackDelay extends Mod {
    private static final long MODULE_ID = 6243151782707490976L;
    private long delayMillis;
    private long releaseTime;
    private final RandomValue airDelay;
    // Keep the receive event, not just its original packet: later listeners
    // may replace the packet before this canceled event finishes dispatching.
    private final Queue<HeldPacket> heldPackets = new LinkedList<HeldPacket>();
    private final Object heldLock = new Object();
    private final NumberValue chance;
    private final RandomValue groundDelay;
    private long lastHitTime;
    private Entity target;
    private Object targetWorld;
    private Object targetPlayer;
    private long targetSerial;
    private final PacketDispatchGuard dispatchGuard = PacketDispatchGuard.b;
    private final BooleanValue waterCheck;
    private int hitCount;
    private final SecondaryActionControlClaim controlClaim;
    private NetworkManager heldNetwork;
    private NetHandlerPlayClientImpl heldHandler;
    private Object heldWorld;
    private Object heldPlayer;
    private long holdSerial;
    private volatile long sessionEpoch;
    private boolean flushScheduled;
    private boolean holdingClaim;

    public KnockbackDelay() {
        super("KnockbackDelay", (int)MODULE_ID, Category.UTILITY, "Delays incoming knockback packets");
        this.chance = NumberValue.createWithDescription(this, "Chance", "#", "%", 0.0, 40.0, 100.0, "Chance of delaying knockback");
        this.airDelay = RandomValue.create(this, "Air delay", "#", "", 0.0, 50.0, 100.0, 500.0);
        this.groundDelay = RandomValue.create(this, "Ground delay", "#", "", 0.0, 200.0, 250.0, 500.0);
        this.waterCheck = BooleanValue.create(this, "Water check", false, "Won't delay knockback if in water");
        this.controlClaim = SharedModuleControlClaims.secondaryAction;
        this.addValue(this.chance, this.airDelay, this.groundDelay, this.waterCheck);
        this.chance.setMaximumFractionDigits(0);
        this.controlClaim.setPriority(this, 5);
    }

    @Override
    public String getDetailedSuffix() {
        synchronized (this.heldLock) {
            if (!this.heldPackets.isEmpty()) return "\u00a7cHolding";
        }
        return this.groundDelay.getDisplayValue() + "ms";
    }

    private boolean shouldDelay() {
        EntityPlayerSP player = Minecraft.thePlayer();
        if (player.isNull() || this.waterCheck.getEffectiveValue() && player.h$src$Z$ftwoya()) return false;
        int roll = MathUtil.randomExclusiveUpper(new Random(), 0, 100);
        return (double)roll >= 100.0 - (Double)this.chance.getValue();
    }

    public EntityLivingBase findTargetInRange(double fov, double range) {
        EntityLivingBase candidate = RotationUtil.u(range, fov / 2.0);
        if (candidate != null && RotationUtil.o(Minecraft.thePlayer(), candidate, range, 90.0, true)) {
            return candidate;
        }
        return null;
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void onPacketReceive(EventPacketReceive event) {
        if (event.isCanceled() || !this.isEnabled()) return;
        WorldClient world = event.getWorld();
        EntityPlayerSP player = event.getThePlayer();
        if (world == null || world.isNull() || player == null || player.isNull()) {
            this.resetSession();
            return;
        }
        Packet packet = event.getPacket();
        if (packet == null || packet.isNull() || this.dispatchGuard.R(packet)) return;
        boolean retained = false;
        boolean flushDue = false;
        HeldBatch stale = null;
        try {
            synchronized (this.heldLock) {
                if (!this.isEnabled()) return;
                if (!this.heldPackets.isEmpty()) {
                    NetworkManager network = event.getNetworkManager();
                    NetHandlerPlayClientImpl handler = event.getNetHandler();
                    if (!this.matchesHeldContext(world, player, network, handler)) {
                        ++this.sessionEpoch;
                        stale = this.detachHeldLocked();
                        this.clearTargetLocked();
                    } else {
                        this.heldPackets.add(new HeldPacket(event, packet));
                        event.setCancelled(true);
                        retained = true;
                        flushDue = System.currentTimeMillis() >= this.releaseTime;
                    }
                } else if (this.target != null && this.targetWorld == world.getObject()
                        && this.targetPlayer == player.getObject()
                        && this.containsPlayerVelocity(packet, player) && this.shouldDelay()) {
                    this.lastHitTime = System.currentTimeMillis();
                    this.delayMillis = this.hitCount < 3 ? (long)this.airDelay.getRandomValue() : (long)this.groundDelay.getRandomValue();
                    if (this.delayMillis > 0L) {
                        NetworkManager network = event.getNetworkManager();
                        NetHandlerPlayClientImpl handler = event.getNetHandler();
                        if (network != null && network.isNotNull() && handler != null && handler.isNotNull()
                                && this.isPlayerHandler(player, handler)) {
                            this.heldNetwork = network;
                            this.heldHandler = handler;
                            this.heldWorld = world.getObject();
                            this.heldPlayer = player.getObject();
                            this.releaseTime = System.currentTimeMillis() + this.delayMillis;
                            this.heldPackets.add(new HeldPacket(event, packet));
                            event.setCancelled(true);
                            retained = true;
                            this.controlClaim.markClaimed();
                            this.holdingClaim = true;
                        }
                    }
                }
            }
            this.discardBatch(stale);
            if (flushDue) this.scheduleDueFlush();
        } finally {
            if (!retained) this.dispatchGuard.J(packet);
        }
    }

    private boolean matchesHeldContext(WorldClient world, EntityPlayerSP player,
            NetworkManager network, NetHandlerPlayClientImpl handler) {
        return world.getObject() == this.heldWorld && player.getObject() == this.heldPlayer
                && network != null && network.getObject() == this.heldNetwork.getObject()
                && handler != null && handler.getObject() == this.heldHandler.getObject()
                && this.isPlayerHandler(player, handler);
    }

    private boolean isPlayerHandler(EntityPlayerSP player, NetHandlerPlayClientImpl handler) {
        NetHandlerPlayClientImpl current = player.sendQueue();
        return current != null && current.isNotNull() && handler != null
                && handler.isNotNull() && current.getObject() == handler.getObject();
    }

    private boolean containsPlayerVelocity(Packet packet, EntityPlayerSP player) {
        boolean[] found = new boolean[]{false};
        Packet.n(packet, resolvedPacket -> this.checkVelocityPacket(found, player, resolvedPacket));
        return found[0];
    }

    @EventHandler
    public void onTick(EventPreTick event) {
        WorldClient world = event.getWorld();
        EntityPlayerSP player = event.getThePlayer();
        if (world == null || world.isNull() || player == null || player.isNull()) {
            this.resetSession();
            return;
        }
        HeldBatch stale = null;
        final long scanSerial;
        synchronized (this.heldLock) {
            if (!this.isEnabled()) return;
            if (!this.heldPackets.isEmpty() && (world.getObject() != this.heldWorld
                    || player.getObject() != this.heldPlayer || !this.isPlayerHandler(player, this.heldHandler))) {
                ++this.sessionEpoch;
                stale = this.detachHeldLocked();
                this.clearTargetLocked();
            }
            scanSerial = this.targetSerial;
        }
        this.discardBatch(stale);
        EntityLivingBase nextTarget = this.findTargetInRange(90.0, 5.0);
        synchronized (this.heldLock) {
            WorldClient currentWorld = Minecraft.theWorld();
            EntityPlayerSP currentPlayer = Minecraft.thePlayer();
            if (this.isEnabled() && scanSerial == this.targetSerial
                    && currentWorld != null && currentWorld.getObject() == world.getObject()
                    && currentPlayer != null && currentPlayer.getObject() == player.getObject()) {
                this.target = nextTarget;
                this.targetWorld = world.getObject();
                this.targetPlayer = player.getObject();
                this.hitCount = player.b$src$Z$fqlxe4() ? this.hitCount + 1 : 0;
            }
        }
        this.scheduleDueFlush();
    }

    @EventHandler
    public void onWorldChange(EventWorldChange event) {
        this.resetSession();
    }

    @Override
    public void onDisable() {
        HeldBatch batch;
        synchronized (this.heldLock) {
            batch = this.detachHeldLocked();
            this.clearTargetLocked();
        }
        this.scheduleReplay(batch);
    }

    private void resetSession() {
        HeldBatch stale;
        synchronized (this.heldLock) {
            ++this.sessionEpoch;
            stale = this.detachHeldLocked();
            this.clearTargetLocked();
        }
        this.discardBatch(stale);
    }

    private void clearTargetLocked() {
        // An old scan may still be running outside the lock.
        ++this.targetSerial;
        this.target = null;
        this.targetWorld = null;
        this.targetPlayer = null;
        this.hitCount = 0;
        this.lastHitTime = 0L;
    }

    private void scheduleDueFlush() {
        final NetworkManager network;
        final long serial;
        synchronized (this.heldLock) {
            if (this.heldPackets.isEmpty() || this.flushScheduled || System.currentTimeMillis() < this.releaseTime) return;
            this.flushScheduled = true;
            network = this.heldNetwork;
            serial = this.holdSerial;
        }
        try {
            // Always enqueue, including when this handler itself runs on the
            // Netty loop. Inline replay could precede later packet listeners.
            network.getChannel().eventLoop().execute(() -> {
                HeldBatch due = null;
                synchronized (this.heldLock) {
                    if (serial != this.holdSerial) return;
                    this.flushScheduled = false;
                    if (!this.heldPackets.isEmpty() && System.currentTimeMillis() >= this.releaseTime) {
                        due = this.detachHeldLocked();
                    }
                }
                this.replayBatch(due);
            });
        } catch (RuntimeException exception) {
            HeldBatch stale = null;
            synchronized (this.heldLock) {
                if (serial == this.holdSerial) stale = this.detachHeldLocked();
            }
            this.discardBatch(stale);
            Vape.logThrowable(exception);
        }
    }

    private HeldBatch detachHeldLocked() {
        if (this.heldPackets.isEmpty()) return null;
        HeldBatch batch = new HeldBatch(new ArrayList<HeldPacket>(this.heldPackets), this.heldNetwork,
                this.heldHandler, this.heldWorld, this.heldPlayer, this.sessionEpoch);
        this.heldPackets.clear();
        this.heldNetwork = null;
        this.heldHandler = null;
        this.heldWorld = null;
        this.heldPlayer = null;
        this.releaseTime = 0L;
        ++this.holdSerial;
        this.flushScheduled = false;
        if (this.holdingClaim) {
            this.controlClaim.clearClaimed();
            this.holdingClaim = false;
        }
        return batch;
    }

    private void scheduleReplay(HeldBatch batch) {
        if (batch == null) return;
        try {
            batch.network.getChannel().eventLoop().execute(() -> this.replayBatch(batch));
        } catch (RuntimeException exception) {
            this.discardBatch(batch);
            Vape.logThrowable(exception);
        }
    }

    private void replayBatch(HeldBatch batch) {
        if (batch == null) return;
        try {
            for (HeldPacket held : batch.packets) {
                // A later listener may have replaced the event's packet. Clear
                // our original marker and replay the final event packet.
                this.dispatchGuard.J(held.original);
                Packet packet = held.event.getPacket();
                if (packet == null || packet.isNull()) continue;
                if (this.isCurrentContext(batch)) this.dispatchGuard.l(packet, batch.handler);
                else this.dispatchGuard.J(packet);
            }
        } catch (RuntimeException exception) {
            this.discardBatch(batch);
            Vape.logThrowable(exception);
        }
    }

    private boolean isCurrentContext(HeldBatch batch) {
        WorldClient world = Minecraft.theWorld();
        EntityPlayerSP player = Minecraft.thePlayer();
        if (batch.epoch != this.sessionEpoch || world == null || world.getObject() != batch.world
                || player == null || player.getObject() != batch.player || !this.isPlayerHandler(player, batch.handler)) return false;
        NetworkManager currentNetwork = batch.handler.a();
        return currentNetwork != null && currentNetwork.isNotNull()
                && currentNetwork.getObject() == batch.network.getObject() && batch.network.getChannel().isOpen();
    }

    private void discardBatch(HeldBatch batch) {
        if (batch == null) return;
        for (HeldPacket held : batch.packets) {
            this.dispatchGuard.J(held.original);
            Packet current = held.event.getPacket();
            if (current != null && current != held.original) this.dispatchGuard.J(current);
        }
    }

    private void checkVelocityPacket(boolean[] found, EntityPlayerSP player, Packet packet) {
        Entity affectedEntity = AttackPacketTimingTracker.getVelocityPacketEntity(packet);
        if (!found[0] && affectedEntity != null && affectedEntity.equals(player)
                && System.currentTimeMillis() - this.lastHitTime > 475L) found[0] = true;
    }

    private static final class HeldPacket {
        private final EventPacketReceive event;
        private final Packet original;

        private HeldPacket(EventPacketReceive event, Packet original) {
            this.event = event;
            this.original = original;
        }
    }

    private static final class HeldBatch {
        private final List<HeldPacket> packets;
        private final NetworkManager network;
        private final NetHandlerPlayClientImpl handler;
        private final Object world;
        private final Object player;
        private final long epoch;

        private HeldBatch(List<HeldPacket> packets, NetworkManager network, NetHandlerPlayClientImpl handler,
                Object world, Object player, long epoch) {
            this.packets = packets;
            this.network = network;
            this.handler = handler;
            this.world = world;
            this.player = player;
            this.epoch = epoch;
        }
    }
}
