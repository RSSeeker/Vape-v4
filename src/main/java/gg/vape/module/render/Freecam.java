package gg.vape.module.render;

import gg.vape.Vape;
import gg.vape.config.ClientSettings;
import gg.vape.event.EventBus;
import gg.vape.input.KeyboardInput;
import gg.vape.mapping.MappedClasses;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.control.SharedModuleControlClaims;
import gg.vape.module.render.freecam.FreecamController;
import gg.vape.module.render.freecam.FreecamLegacyController;
import gg.vape.module.render.freecam.FreecamModernController;
import gg.vape.rotation.RotationControlClaim;
import gg.vape.rotation.RotationManager;
import gg.vape.utils.PlayerSimulationUtil;
import gg.vape.value.BooleanValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.EntityOtherPlayerMP;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.NetworkManager;
import gg.vape.wrapper.impl.Packet;
import gg.vape.wrapper.impl.UseEntityPacketBridge;
import java.util.function.Predicate;

public class Freecam
extends Mod {
    public final BooleanValue moveFakePlayer;
    public double lastReportedX;
    public double lastReportedY;
    private final FreecamController<Freecam> controller;
    public final BooleanValue allowInteracting;
    private static final long MODULE_ID = -3715766461932661926L;
    public int positionUpdateTicks;
    public float lastReportedPitch;
    public NetworkManager networkManager;
    public float lastReportedYaw;
    public final BooleanValue spawnFakePlayer;
    public final NumberValue verticalSpeed;
    public final RotationControlClaim rotationClaim = SharedModuleControlClaims.rotation;
    public double lastReportedZ;
    public boolean initializationPending;
    // The requested state is visible immediately, while game objects are
    // cleaned up by the controller on the next client tick.
    public volatile boolean disableRequested;
    public EntityOtherPlayerMP fakePlayer;
    public final NumberValue horizontalSpeed;
    public Object bypassPacket;
    public int fakeEntityId;
    private Object legacyWorld;
    private Object legacyPlayer;

    public boolean shouldCancelPacket(Packet packet) {
        if (UseEntityPacketBridge.isUseEntityPacket(packet) && !this.allowInteracting.getEffectiveValue().booleanValue()) {
            return true;
        }
        if (!this.allowInteracting.getEffectiveValue().booleanValue()) {
            if (packet.isInstance(MappedClasses.DN)) {
                return true;
            }
            return packet.isInstance(MappedClasses.YB);
        }
        return false;
    }

    public void spawnLegacyFakePlayer() {
        this.legacyWorld = Minecraft.theWorld().getObject();
        this.legacyPlayer = Minecraft.thePlayer().getObject();
        this.fakePlayer = PlayerSimulationUtil.y();
        this.fakePlayer.M(0.0f);
        this.fakePlayer.k$src$V$5315b7(0.0f);
        this.fakePlayer.R(false);
        RotationManager rotationManager = RotationManager.INSTANCE;
        if (rotationManager.hasAdaptiveController()) {
            this.fakePlayer.H(rotationManager.getManagedYaw());
            this.fakePlayer.D(rotationManager.getManagedYaw());
            this.fakePlayer.z(rotationManager.getManagedYaw());
            this.fakePlayer.o(rotationManager.getManagedYaw());
            this.fakePlayer.C(rotationManager.getManagedPitch());
        }
        this.positionUpdateTicks = Minecraft.thePlayer().y$src$I$1ub55de();
        this.lastReportedX = Minecraft.thePlayer().o$src$D$1u5n7bh();
        this.lastReportedY = Minecraft.thePlayer().Q$src$D$1tp5din();
        this.lastReportedZ = Minecraft.thePlayer().X$src$D$1tszxo6();
        this.lastReportedYaw = Minecraft.thePlayer().g();
        this.lastReportedPitch = Minecraft.thePlayer().a$src$F$1txy325();
        if (this.spawnFakePlayer.getEffectiveValue().booleanValue()) {
            this.fakeEntityId = ClientSettings.reserveEntityId();
            this.fakePlayer.Q(this.fakeEntityId);
            Minecraft.theWorld().D(this.fakeEntityId, this.fakePlayer);
        }
    }

    public void removeFakePlayer() {
        int reservedId = this.fakeEntityId;
        try {
            if (reservedId != 0 && this.fakePlayer != null && Minecraft.theWorld().isNotNull()
                    && Minecraft.theWorld().V(reservedId).getObject() == this.fakePlayer.getObject()) {
                // On modern versions removal is by ID. Do not remove a real
                // entity if the world has already reused the reserved ID.
                Minecraft.theWorld().M(this.fakePlayer);
            }
        } finally {
            if (reservedId != 0) ClientSettings.releaseReservedEntityId(reservedId);
            this.fakeEntityId = 0;
            this.fakePlayer = null;
        }
    }

    public boolean isLegacyContextCurrent() {
        return this.legacyWorld != null && this.legacyPlayer != null
                && Minecraft.theWorld().getObject() == this.legacyWorld
                && Minecraft.thePlayer().getObject() == this.legacyPlayer;
    }

    private void discardLegacyFakePlayer() {
        if (this.legacyWorld != null && Minecraft.theWorld().getObject() == this.legacyWorld) {
            this.removeFakePlayer();
        } else {
            // The ghost belongs to an old world; only release the reservation.
            if (this.fakeEntityId != 0) ClientSettings.releaseReservedEntityId(this.fakeEntityId);
            this.fakeEntityId = 0;
            this.fakePlayer = null;
        }
    }

    /** Used by modern render hooks; an enabled module may not have captured a world yet. */
    public boolean isModernCameraActive() {
        return this.isEnabled() && this.controller instanceof FreecamModernController
                && ((FreecamModernController)this.controller).isCameraActive();
    }

    public boolean shouldSuppressModernViewBobbing() {
        return this.isEnabled() && this.controller instanceof FreecamModernController
                && ((FreecamModernController)this.controller).shouldSuppressViewBobbing();
    }

    @Override
    public void onDisable() {
        try {
            this.controller.onDisable();
        } finally {
            EventBus.getInstance().unregisterListener(this.controller);
        }
    }

    public Freecam() {
        super("Freecam", (int)MODULE_ID, Category.WORLD, "Lets you fly and clip through walls freely\nwithout moving your player server-sided.");
        this.allowInteracting = BooleanValue.create(this, "Allow Interacting", true, "Allows you to interact with blocks and entities while in freecam.");
        this.horizontalSpeed = NumberValue.create(this, "Speed", "#.#", "", 1.0, 3.0, 5.0, 0.1, "Horizontal speed multiplier");
        this.moveFakePlayer = BooleanValue.create(this, "Move Fake", false, "Move your fake entity with your arrow keys.");
        this.spawnFakePlayer = BooleanValue.create(this, "Spawn Fake", true, "Spawns an entity on where your player is server-sided.\nUsing this will allow for simulated physics.");
        this.verticalSpeed = NumberValue.create(this, "Vertical Speed", "#.#", "", 1.0, 3.0, 5.0, 0.1, "Vertical speed multiplier");
        this.spawnFakePlayer.addDependentValues(this.moveFakePlayer);
        this.addValue(this.horizontalSpeed, this.verticalSpeed);
        this.U(this.allowInteracting, ForgeVersion.MC_1_21_11.b());
        this.addValue(this.spawnFakePlayer, this.moveFakePlayer);
        this.rotationClaim.setPriority(this, 100);
        this.controller = ForgeVersion.MC_1_21_11.d() ? new FreecamModernController(this) : new FreecamLegacyController(this);
    }

    /** Complete a still-requested disable on the client tick thread. */
    public synchronized void completeDisable() {
        // A profile switch or a second toggle can cancel a pending disable
        // before the controller gets its next tick. Never tear down that session.
        if (!this.disableRequested || !super.isEnabled()) return;
        boolean legacy = this.controller instanceof FreecamLegacyController;
        try {
            if (legacy && this.fakePlayer != null && this.isLegacyContextCurrent()) {
                this.restorePlayerFromFake();
            }
        } finally {
            try {
                if (legacy) this.discardLegacyFakePlayer();
            } finally {
                try {
                    // Modern cleanup is owned by its controller. It must not
                    // copy a fake body into a new player after a respawn.
                    super.setEnabled(false, false);
                } finally {
                    this.disableRequested = false;
                    this.initializationPending = false;
                    this.legacyWorld = null;
                    this.legacyPlayer = null;
                    this.rotationClaim.release(this);
                }
            }
        }
    }

    @Override
    public void onEnable() {
        this.initializationPending = true;
        this.rotationClaim.acquire(this);
        EventBus.getInstance().registerListener(this.controller, new Predicate[0]);
        this.controller.onEnable();
    }

    public void restorePlayerFromFake() {
        EntityPlayerSP player = Minecraft.thePlayer();
        player.H(this.fakePlayer.z());
        player.u(this.fakePlayer.N());
        player.l(this.fakePlayer.h());
        player.n(this.fakePlayer.f());
        player.w(this.fakePlayer.H());
        player.A(this.fakePlayer.R());
        player.C(this.fakePlayer.z());
        player.L(this.fakePlayer.N());
        player.s(this.fakePlayer.h());
        player.H(this.fakePlayer.J());
        player.C(this.fakePlayer.V());
        player.U(this.fakePlayer.b$src$Z$fqlxe4());
        player.Y(this.fakePlayer.z());
        player.I(this.fakePlayer.N());
        player.z(this.fakePlayer.h());
        player.Z(this.fakePlayer.J());
        player.A(this.fakePlayer.V());
        player.D(this.fakePlayer.j());
        player.l(this.fakePlayer.D());
        player.B(this.fakePlayer.z(), this.fakePlayer.N(), this.fakePlayer.h());
        player.E(this.fakePlayer.t(), this.fakePlayer.q(), this.fakePlayer.T());
        player.E(this.positionUpdateTicks);
        player.z(false);
        this.removeFakePlayer();
    }

    public void updateLegacyFakePlayerMovement() {
        this.fakePlayer.M(0.0f);
        this.fakePlayer.k$src$V$5315b7(0.0f);
        if (this.moveFakePlayer.getEffectiveValue().booleanValue() && Minecraft.currentScreen().isNull()) {
            if (KeyboardInput.isKeyDown(38)) {
                this.fakePlayer.M(1.0f);
            } else if (KeyboardInput.isKeyDown(40)) {
                this.fakePlayer.M(-1.0f);
            }
            if (KeyboardInput.isKeyDown(37)) {
                this.fakePlayer.k$src$V$5315b7(1.0f);
            } else if (KeyboardInput.isKeyDown(39)) {
                this.fakePlayer.k$src$V$5315b7(-1.0f);
            }
        }
        PlayerSimulationUtil.t(this.fakePlayer, true);
    }

    @Override
    public synchronized boolean isEnabled() {
        return super.isEnabled() && !this.disableRequested;
    }

    @Override
    public boolean k() {
        return this.isEnabled();
    }

    @Override
    public void toggle() {
        if (this.isRequiresBind() && this.getBind().usesOwnKeybindStorage()
                && this.getBind().getBoundInputs().isEmpty()) return;
        this.setEnabled(!this.isEnabled());
    }

    @Override
    public synchronized void setEnabled(boolean enabled, boolean bypassVisibilityCheck) {
        if (enabled) {
            if (super.isEnabled()) {
                if (this.disableRequested) {
                    if (!bypassVisibilityCheck && !this.isVisible()) {
                        // Preserve Mod's hidden-module warning without
                        // reinitializing the still-live controller.
                        super.setEnabled(true, false);
                        return;
                    }
                    this.disableRequested = false;
                    Vape.INSTANCE.saveAndStop();
                }
                return;
            }
            this.disableRequested = false;
            super.setEnabled(true, bypassVisibilityCheck);
        } else if (super.isEnabled() && !this.disableRequested) {
            this.disableRequested = true;
            // A snapshot/profile switch must observe the requested state even
            // if Minecraft is paused and has not yet delivered a cleanup tick.
            Vape.INSTANCE.saveAndStop();
        }
    }

}
