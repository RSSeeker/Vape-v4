package gg.vape.module.render.hud;

import gg.vape.Vape;
import gg.vape.event.EventHandler;
import gg.vape.event.EventPriority;
import gg.vape.event.impl.EventEntityRendererMouseUpdate;
import gg.vape.event.impl.EventPostEntityRendererMouseUpdate;
import gg.vape.event.impl.EventPostRenderTick;
import gg.vape.event.impl.EventPostRenderWorldPass;
import gg.vape.event.impl.EventPostTick;
import gg.vape.event.impl.EventPreEntityRendererMouseUpdate;
import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.event.impl.EventPreRenderWorldPass;
import gg.vape.event.impl.EventRenderPlayerPost;
import gg.vape.event.impl.EventRenderPlayerPre;
import gg.vape.event.impl.EventWorldChange;
import gg.vape.event.impl.ProfileChangeEvent;
import gg.vape.module.control.SharedModuleControlClaims;
import gg.vape.module.render.Freecam;
import gg.vape.render.OffscreenRenderContext;
import gg.vape.rotation.RotationManager;
import gg.vape.unmap.Bendable;
import gg.vape.unmap.ModBendable;
import gg.vape.unmap.ModeOption;
import gg.vape.unmap.ModeSelection;
import gg.vape.utils.MathUtil;
import gg.vape.value.BooleanValue;
import gg.vape.value.ModeValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;
import java.util.concurrent.atomic.AtomicLong;

public class FreeLookHudModule
extends HudModule {
    private static volatile float savedPitch;
    private final ModeOption holdMode = new ModeOption("Hold");
    private final ModeOption forwardMode;
    private static volatile float renderPitch;
    private static float originalYaw;
    private final ModeOption thirdPersonMode;
    private final NumberValue sensitivity;
    private static volatile boolean active;
    private double mouseDY;
    private EntityLivingBase renderPlayer;
    private final ModeOption toggleMode = new ModeOption("Toggle");
    private static volatile float savedYaw;
    private double mouseLastY;
    private final BooleanValue customSensitivity;
    private final ModeOption firstPersonMode;
    private static volatile float renderYaw;
    // `enabled` is the temporary camera state, distinct from the HUD module's
    // enabled state. The saved getter names are historical: Pitch is yaw and
    // Yaw is pitch, and other modules rely on that contract.
    private boolean enabled = false;
    private final AtomicLong controlGeneration = new AtomicLong();
    // Profile loading can change values off-thread. Game writes are deferred
    // to the game thread; no new camera session may begin until cleanup runs.
    private boolean cleanupPending;
    private Object capturedWorld;
    private Object capturedPlayer;
    public final ModeValue startingPositionMode;
    private static float originalPitch;
    private static float pitchOffset;
    private static float yawOffset;
    private boolean mouseBaselinePending;
    private double mouseLastX;
    public final ModeValue activationMode = ModeValue.create((Object)this, "Activate Freelook", this.holdMode, this.holdMode, this.toggleMode);
    public final ModeValue perspectiveMode;
    private final ModeOption backwardMode;
    private int savedPerspective = -1;
    private double mouseDX;


    public static float getRenderYaw() {
        return renderYaw;
    }

    @Override
    protected Bendable C$src$Lgg_vape_unmap_Bendable_$1we4j6l() {
        // Freelook's own Hold/Toggle setting controls the camera. The generic
        // module-bind HELD mode would instead disable this HUD module on key
        // release and never deliver its Toggle activation callback.
        return new ModBendable(this, false);
    }

    @EventHandler
    public synchronized void onPostRenderTick(EventPostRenderTick event) {
        if (!OffscreenRenderContext.isRenderingOffscreen() && active) this.restorePlayerView();
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public synchronized void onPreRenderWorldPass(EventPreRenderWorldPass event) {
        this.applyWorldRotation();
    }

    private double getSensitivity() {
        if (!this.customSensitivity.getEffectiveValue().booleanValue()) {
            double base = (double)Minecraft.gameSettings().y() * 0.6 + 0.2;
            return base * base * base * 8.0;
        }
        // Keep the existing custom slider's multiplier semantics for profiles.
        return (Double)this.sensitivity.getValue();
    }

    private void applyRenderRotation() {
        if (!this.enabled || OffscreenRenderContext.isRenderingOffscreen()) {
            return;
        }
        // In 26.2 the camera has already captured its rotation during update;
        // extraction/rendering are separate and renderLevel can be skipped.
        // Do not put camera angles back onto the player after extraction.
        if (ForgeVersion.MC_26_2.d()) return;
        if (RotationManager.INSTANCE.hasAdaptiveController() && Vape.INSTANCE.getClientSettings().thirdPersonAimView.getEffectiveValue().booleanValue()) {
            return;
        }
        this.applyCameraRotation();
    }

    private static boolean isInputBlocked() {
        // The client GUI is an overlay, not necessarily a Minecraft screen.
        gg.vape.module.none.ClientSettings settings = gg.vape.module.none.ClientSettings.INSTANCE;
        return Minecraft.currentScreen().isNotNull() || (settings != null && !settings.isInputEnabled());
    }

    private static boolean isFreecamEnabled() {
        Freecam freecam = Vape.INSTANCE.getModManager().getMod(Freecam.class);
        return freecam != null && freecam.isEnabled();
    }

    @Override
    public void onBindActivated() {
        final Object world;
        final Object player;
        final long generation;
        synchronized (this) {
            if (!this.isEnabled() || this.cleanupPending || this.activationMode.getValue() != this.toggleMode
                    || isInputBlocked() || isFreecamEnabled()) return;
            world = Minecraft.theWorld().getObject();
            player = Minecraft.thePlayer().getObject();
            if (world == null || player == null) return;
            generation = this.controlGeneration.get();
        }
        runOnGameThread(() -> {
            synchronized (this) {
                if (!this.isEnabled() || this.cleanupPending || generation != this.controlGeneration.get()
                        || this.activationMode.getValue() != this.toggleMode
                        || isInputBlocked() || isFreecamEnabled()
                        || Minecraft.theWorld().getObject() != world
                        || Minecraft.thePlayer().getObject() != player) return;
                this.toggleFreelook();
            }
        });
    }

    @Override
    public void onDisable() {
        this.requestCleanup();
    }

    @EventHandler
    public void onWorldChange(EventWorldChange event) {
        this.requestCleanup();
    }

    @EventHandler
    public void onProfileChange(ProfileChangeEvent event) {
        // A profile can keep the HUD module enabled and the same activation
        // mode while replacing its bind or perspective. End the old session.
        this.requestCleanup();
    }

    private void requestCleanup() {
        final long generation;
        synchronized (this) {
            generation = this.controlGeneration.incrementAndGet();
            if (!this.cleanupPending && !this.enabled && !active && this.savedPerspective == -1) return;
            this.cleanupPending = true;
            this.enabled = false;
        }
        // Disable and value listeners can run during off-thread profile loads.
        // Keep the captured camera until the game thread can restore it, and
        // ignore superseded cleanups so they cannot stop a newer session.
        runOnGameThread(() -> {
            synchronized (this) {
                if (!this.cleanupPending || generation != this.controlGeneration.get()) return;
                this.deactivateFreelook();
                this.cleanupPending = false;
            }
        });
    }

    private static void runOnGameThread(Runnable task) {
        // Do not infer ownership from a thread name or the tick executor:
        // only the renderer-captured thread is trusted for camera writes.
        Thread gameThread = Minecraft.getGameThread();
        if (gameThread != null && gameThread == Thread.currentThread()
                && !OffscreenRenderContext.isRenderingOffscreen()) task.run();
        else Minecraft.v(task);
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public synchronized void onRenderPlayerPost(EventRenderPlayerPost event) {
        this.applyRenderRotation();
    }

    @EventHandler
    public synchronized void onPreMouseUpdate(EventPreEntityRendererMouseUpdate event) {
        if (OffscreenRenderContext.isRenderingOffscreen()) return;
        if (!active) {
            return;
        }
        if (!this.enabled) {
            return;
        }
        // This hook surrounds camera setup, not mouse input. Toggle mode can
        // keep its frozen view while a screen is open; Hold has already ended.
        this.applyCameraRotation();
    }

    @EventHandler
    public synchronized void onPostTick(EventPostTick event) {
        if (!this.isEnabled() || this.cleanupPending) return;
        if (Minecraft.theWorld().isNull() || Minecraft.thePlayer().isNull() || isFreecamEnabled()
                || (active && !this.isCapturedContext())) {
            if (this.enabled || active || this.savedPerspective != -1) this.requestCleanup();
            return;
        }
        if (this.activationMode.getValue() != this.holdMode) return;
        // A release while a screen is open must not leave the camera active.
        if (isInputBlocked() || !this.getBind().areBoundInputsDown()) {
            if (this.enabled || active || this.savedPerspective != -1) this.requestCleanup();
        } else {
            this.enabled = true;
        }
    }

    @EventHandler
    public synchronized void onPostMouseUpdate(EventPostEntityRendererMouseUpdate event) {
        if (!OffscreenRenderContext.isRenderingOffscreen() && active) this.restorePlayerView();
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public synchronized void onCameraUpdated(EventEntityRendererMouseUpdate event) {
        // 26.2 updates the camera separately from renderLevel, which can be
        // skipped. Restore immediately after camera setup as well as at the
        // existing post-render hook so the player is not left rotated.
        if (ForgeVersion.MC_26_2.d() && active && !OffscreenRenderContext.isRenderingOffscreen()) this.restorePlayerView();
    }

    public static boolean isActive() {
        return active;
    }

    private void toggleFreelook() {
        if (this.enabled) this.deactivateFreelook();
        else this.enabled = true;
    }

    private boolean isCapturedContext() {
        return this.capturedWorld != null && this.capturedPlayer != null
                && Minecraft.theWorld().getObject() == this.capturedWorld
                && Minecraft.thePlayer().getObject() == this.capturedPlayer;
    }

    /** Restore only the player that supplied the saved rotation, never a respawn. */
    private void restorePlayerView() {
        if (!active || !this.isCapturedContext()) return;
        EntityPlayerSP entityPlayerSP = Minecraft.thePlayer();
        entityPlayerSP.H(savedPitch);
        entityPlayerSP.D(savedPitch);
        entityPlayerSP.z(savedPitch);
        entityPlayerSP.o(savedPitch);
        entityPlayerSP.C(savedYaw);
        entityPlayerSP.l(savedYaw);
    }

    private void deactivateFreelook() {
        int perspective = this.savedPerspective;
        try {
            this.restorePlayerView();
        } catch (Throwable failure) {
            Vape.logThrowable(failure);
        } finally {
            this.enabled = false;
            active = false;
            this.savedPerspective = -1;
            this.capturedWorld = null;
            this.capturedPlayer = null;
            this.renderPlayer = null;
            this.mouseDX = this.mouseDY = 0.0;
            this.mouseBaselinePending = true;
        }
        if (perspective != -1) {
            try {
                if (Minecraft.gameSettings().isNotNull()) Minecraft.gameSettings().I(perspective);
            } catch (Throwable failure) {
                Vape.logThrowable(failure);
            }
        }
    }

    public synchronized void capturePlayerRotation(float pitch, float yaw) {
        if (active || this.cleanupPending) return;
        savedPitch = pitch;
        savedYaw = yaw;
    }

    public static float getRenderPitch() {
        return renderPitch;
    }

    private void applyWorldRotation() {
        if (!this.enabled || !active || OffscreenRenderContext.isRenderingOffscreen()) {
            return;
        }
        if (RotationManager.INSTANCE.hasAdaptiveController() && Vape.INSTANCE.getClientSettings().thirdPersonAimView.getEffectiveValue().booleanValue()) {
            return;
        }
        this.restorePlayerView();
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public synchronized void onRenderPlayerPre(EventRenderPlayerPre event) {
        this.applyWorldRotation();
    }

    private void applyCameraRotation() {
        if (!active || this.renderPlayer == null || !this.isCapturedContext()) {
            return;
        }
        if (SharedModuleControlClaims.renderPass.isRenderBlocked()) {
            return;
        }
        this.renderPlayer.H(renderPitch);
        this.renderPlayer.D(renderPitch);
        this.renderPlayer.C(renderYaw);
        this.renderPlayer.l(renderYaw);
    }

    public static float getSavedPitch() {
        return savedPitch;
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public synchronized void onPostRenderWorldPass(EventPostRenderWorldPass event) {
        this.applyRenderRotation();
    }

    public FreeLookHudModule() {
        super("Freelook", HudModuleGroup.GAME, "freelook2");
        this.customSensitivity = BooleanValue.create(this, "Use Custom Sensitivity", false, "Enable to set a separate sensitivity from Minecraft using a slider");
        this.sensitivity = NumberValue.create(this, "Sensitivity", "#.#", "", 0.001, 0.5, 1.0);
        this.thirdPersonMode = new ModeOption("3rd Person");
        this.firstPersonMode = new ModeOption("1st Person");
        this.perspectiveMode = ModeValue.create((Object)this, "Perspective", this.thirdPersonMode, this.thirdPersonMode, this.firstPersonMode);
        this.forwardMode = new ModeOption("Forward");
        this.backwardMode = new ModeOption("Backward");
        this.startingPositionMode = ModeValue.create((Object)this, "Starting Position", this.forwardMode, this.forwardMode, this.backwardMode);
        this.setSuffix("Enable, bind a key, then use Hold or Toggle to freely rotate the camera");
        this.setShowKeybindSetting(true);
        this.addValue(this.activationMode, this.perspectiveMode, this.startingPositionMode, this.customSensitivity, this.sensitivity);
        this.customSensitivity.addDependentValues(this.sensitivity);
        this.activationMode.addChangeListener(value -> this.requestCleanup());
    }

    public static float getSavedYaw() {
        return savedYaw;
    }

    private void updateMouseDelta() {
        if (this.mouseBaselinePending) {
            this.mouseBaselinePending = false;
            this.mouseDX = 0.0;
            this.mouseDY = 0.0;
            if (ForgeVersion.MC_1_16_5.d()) {
                this.mouseLastX = Minecraft.s().R();
                this.mouseLastY = Minecraft.s().b();
            }
            return;
        }
        if (ForgeVersion.MC_1_16_5.d()) {
            this.mouseDX = this.mouseLastX - Minecraft.s().R();
            this.mouseDY = this.mouseLastY - Minecraft.s().b();
            this.mouseLastX = Minecraft.s().R();
            this.mouseLastY = Minecraft.s().b();
            return;
        }
        this.mouseDX = -Minecraft.s().d();
        this.mouseDY = Minecraft.s().z();
    }

    @EventHandler
    public synchronized void onPreRenderTick(EventPreRenderTick event) {
        if (OffscreenRenderContext.isRenderingOffscreen() || !this.enabled || !this.isEnabled() || this.cleanupPending) return;
        if (isFreecamEnabled()) {
            this.controlGeneration.incrementAndGet();
            this.deactivateFreelook();
            return;
        }
        EntityPlayerSP player = event.getThePlayer();
        Object world = Minecraft.theWorld().getObject();
        Object localPlayer = Minecraft.thePlayer().getObject();
        if (world == null || localPlayer == null || player == null || player.getObject() != localPlayer
                || (active && (world != this.capturedWorld || localPlayer != this.capturedPlayer))) {
            this.controlGeneration.incrementAndGet();
            this.deactivateFreelook();
            return;
        }
        boolean screenOpen = isInputBlocked();
        if (screenOpen && (!active || this.activationMode.getValue() == this.holdMode)) {
            this.deactivateFreelook();
            return;
        }
        this.renderPlayer = player;
        boolean starting = !active;
        if (starting) {
            originalYaw = player.V();
            originalPitch = player.J();
            this.savedPerspective = Minecraft.gameSettings().x();
            yawOffset = ((ModeSelection)this.startingPositionMode.getValue()).equals(this.forwardMode) ? 0.0f : 180.0f;
            pitchOffset = 0.0f;
            this.mouseDX = this.mouseDY = 0.0;
            this.mouseBaselinePending = true;
            if (ForgeVersion.MC_1_16_5.d()) {
                this.mouseLastX = Minecraft.s().R();
                this.mouseLastY = Minecraft.s().b();
                this.mouseBaselinePending = false;
            }
            renderPitch = originalPitch - yawOffset;
            renderYaw = originalYaw;
            savedYaw = originalYaw;
            savedPitch = originalPitch;
            this.capturedWorld = world;
            this.capturedPlayer = localPlayer;
            active = true;
        }
        int perspective = ((ModeSelection)this.perspectiveMode.getValue()).equals(this.firstPersonMode) ? 0 : 1;
        if (Minecraft.gameSettings().x() != perspective) Minecraft.gameSettings().I(perspective);
        if (starting) return;
        if (screenOpen) {
            // Toggle mode stays pointed where it was; ignore UI mouse movement
            // and take a fresh baseline when gameplay resumes.
            this.mouseDX = this.mouseDY = 0.0;
            this.mouseBaselinePending = true;
            return;
        }
        this.updateMouseDelta();
        double yawDelta = this.mouseDX * this.getSensitivity() * 0.15;
        double pitchDelta = this.mouseDY * this.getSensitivity() * 0.15;
        yawOffset = (float)((double)yawOffset + yawDelta);
        pitchOffset = MathUtil.clamp((float)((double)pitchOffset + pitchDelta), originalYaw - 90.0f, originalYaw + 90.0f);
        renderPitch = originalPitch - yawOffset;
        renderYaw = originalYaw - pitchOffset;
    }
}
