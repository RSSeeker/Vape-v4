package gg.vape.module.combat.aimassist;

import gg.vape.event.EventHandler;
import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.module.Mod;
import gg.vape.module.SubModule;
import gg.vape.module.combat.AimAssist;
import gg.vape.module.none.ClientSettings;
import gg.vape.rotation.PlayerMouseRotationApplier;
import gg.vape.rotation.RotationManager;
import gg.vape.rotation.RotationMath;
import gg.vape.utils.SensitivityUtil;
import gg.vape.wrapper.impl.AxisAlignedBB;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.Minecraft;
import org.jetbrains.annotations.Nullable;

/** Simple target selection on the worker; bounded, time-scaled movement on the render thread. */
public class AimAssistRotationSubModule extends SubModule<AimAssist> {
    private static final long SEARCH_INTERVAL_NANOS = 25000000L;
    private static final long RETARGET_INTERVAL_NANOS = 700000000L;
    private final RotationMath.StepQuantizer yawQuantizer = new RotationMath.StepQuantizer();
    private final RotationMath.StepQuantizer pitchQuantizer = new RotationMath.StepQuantizer();
    private final RotationMath.TargetPredictor predictor = new RotationMath.TargetPredictor(2.0, 20.0, 0.2);
    @Nullable private EntityLivingBase target;
    private Object trackingWorld;
    private Object trackingPlayer;
    private Object motionTarget;
    private long lastSearchNanos;
    private long lastRetargetNanos;
    private long lastRenderNanos;
    private boolean threadStarted;
    // Protected by this module's monitor, including worker and lifecycle calls.
    private boolean active;

    public AimAssistRotationSubModule(Mod parent, String name) {
        super(parent, name);
    }

    private void resetRotationState() {
        this.yawQuantizer.reset();
        this.pitchQuantizer.reset();
        this.predictor.reset();
        this.motionTarget = null;
    }

    private void clearTarget() {
        this.target = null;
        this.lastSearchNanos = 0L;
        this.lastRetargetNanos = 0L;
        this.resetRotationState();
    }

    public static void runWorkerTick(AimAssistRotationSubModule rotationModule) {
        rotationModule.tick();
    }

    private synchronized void tick() {
        if (!this.active) return;
        AimAssist aimAssist = this.getParent();
        if (Minecraft.theWorld().isNull() || Minecraft.thePlayer().isNull()) {
            this.trackingWorld = this.trackingPlayer = null;
            this.clearTarget();
            return;
        }
        Object world = Minecraft.theWorld().getObject();
        Object player = Minecraft.thePlayer().getObject();
        if (this.trackingWorld != world || this.trackingPlayer != player) {
            this.trackingWorld = world;
            this.trackingPlayer = player;
            this.clearTarget();
        }
        if (!aimAssist.canAim() || Minecraft.currentScreen().isNotNull()
                || !ClientSettings.INSTANCE.inputEnabled
                || aimAssist.getRequireMouseDown().getEffectiveValue()
                && !gg.vape.config.ClientSettings.isAttackButtonDown()) {
            this.clearTarget();
            return;
        }
        // Recheck all parent filters, not just distance/death, while locked on.
        if (this.target != null && (this.target.isNull() || !aimAssist.isValidTarget(this.target))) {
            this.clearTarget();
        }
        long now = System.nanoTime();
        boolean requireMouse = aimAssist.getRequireMouseDown().getEffectiveValue();
        boolean periodicRetarget = !requireMouse && (this.lastRetargetNanos == 0L
                || now < this.lastRetargetNanos || now - this.lastRetargetNanos >= RETARGET_INTERVAL_NANOS);
        if ((this.target == null || periodicRetarget)
                && RotationMath.isSampleDue(now, this.lastSearchNanos, SEARCH_INTERVAL_NANOS)) {
            this.lastSearchNanos = now;
            EntityLivingBase next = aimAssist.findBestTarget();
            if (this.target == null || next == null || this.target.getObject() != next.getObject()) {
                this.resetRotationState();
            }
            this.target = next;
            this.lastRetargetNanos = now;
        }
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    @EventHandler
    public synchronized void onPreRenderTick(EventPreRenderTick event) {
        if (!this.active) return;
        long now = System.nanoTime();
        long previous = this.lastRenderNanos;
        this.lastRenderNanos = now;
        if (RotationMath.isStaleFrame(now, previous)) {
            this.resetRotationState();
            return;
        }
        EntityPlayerSP player = Minecraft.thePlayer();
        AimAssist aimAssist = this.getParent();
        if (event.getWorld().isNull() || player.isNull()
                || this.trackingWorld != event.getWorld().getObject() || this.trackingPlayer != player.getObject()
                || !aimAssist.canAim() || Minecraft.currentScreen().isNotNull() || !ClientSettings.INSTANCE.inputEnabled
                || aimAssist.getRequireMouseDown().getEffectiveValue()
                && !gg.vape.config.ClientSettings.isAttackButtonDown()) {
            this.clearTarget();
            return;
        }
        if (this.target == null) {
            // Keep the worker's search throttle while no target is available.
            this.resetRotationState();
            return;
        }
        if (this.target.isNull() || !aimAssist.isValidTarget(this.target)) {
            this.clearTarget();
            return;
        }
        if (this.motionTarget != this.target.getObject()) {
            this.resetRotationState();
            this.motionTarget = this.target.getObject();
        }
        double seconds = previous == 0L || now <= previous ? 1.0 / 60.0 : (now - previous) / 1.0E9;
        seconds = Math.min(seconds, 0.05);

        // Interpolate the current hitbox along with the entity. The eye-to-box
        // geometry works for tall, crouching and elevated targets as well.
        AxisAlignedBB box = this.target.R$src$Lgg_vape_wrapper_impl_AxisAlignedBB_$r19dfl();
        double ox = this.target.c() - this.target.z();
        double oy = this.target.A() - this.target.N();
        double oz = this.target.Z() - this.target.h();
        double minX = box.getMinX() + ox, maxX = box.getMaxX() + ox;
        double minY = box.getMinY() + oy, maxY = box.getMaxY() + oy;
        double minZ = box.getMinZ() + oz, maxZ = box.getMaxZ() + oz;
        double centerX = (minX + maxX) * 0.5, centerY = (minY + maxY) * 0.5, centerZ = (minZ + maxZ) * 0.5;
        double eyeX = player.c(), eyeY = player.A() + player.X(), eyeZ = player.Z();
        double[] predicted = this.predictor.predict(centerX, centerY, centerZ, now, 0.03);
        double insetX = Math.min(0.03, Math.max(0.0, (maxX - minX) * 0.1));
        double insetY = Math.min(0.03, Math.max(0.0, (maxY - minY) * 0.1));
        double insetZ = Math.min(0.03, Math.max(0.0, (maxZ - minZ) * 0.1));
        double aimX = centerX, aimY = centerY, aimZ = centerZ;
        if (aimAssist.targetArea.getValue() == aimAssist.closestAreaMode) {
            aimX = clamp(eyeX, minX + insetX, maxX - insetX);
            aimY = clamp(eyeY, minY + insetY, maxY - insetY);
            aimZ = clamp(eyeZ, minZ + insetZ, maxZ - insetZ);
        }
        // A little horizontal lead helps follow movement, but even in Closest
        // mode it must not move the aim point outside the observed hitbox.
        aimX = SimpleAimMath.boundedLead(aimX, predicted[0] - centerX, minX + insetX, maxX - insetX);
        aimZ = SimpleAimMath.boundedLead(aimZ, predicted[2] - centerZ, minZ + insetZ, maxZ - insetZ);
        float yawError = SimpleAimMath.yawError(eyeX, eyeZ, RotationManager.getViewYaw(player), aimX, aimZ);
        float pitchError = SimpleAimMath.pitchError(eyeX, eyeY, eyeZ, RotationManager.getViewPitch(player),
                aimX, aimY, aimZ);
        float mouseStep = SensitivityUtil.gcdDegrees();
        double yawStrength = 1.0;
        if (aimAssist.getStrafeIncrease().getEffectiveValue()) {
            float strafe = player.movementInput().T();
            if (strafe != 0.0f && Math.signum(strafe) == Math.signum(yawError)) yawStrength = 1.6;
        }
        float yawDelta = SimpleAimMath.step(yawError, aimAssist.getHorizontalSpeed().getValue(),
                seconds, mouseStep, yawStrength, this.yawQuantizer);
        float pitchDelta = 0.0f;
        if (aimAssist.getAimVertically().getEffectiveValue()) {
            pitchDelta = SimpleAimMath.step(pitchError, aimAssist.getVerticalSpeed().getValue(),
                    seconds, mouseStep, 1.0, this.pitchQuantizer);
        } else {
            this.pitchQuantizer.reset();
        }
        if (yawDelta != 0.0f || pitchDelta != 0.0f) {
            PlayerMouseRotationApplier.applyTrackedMouseDelta(
                    SensitivityUtil.degreesToMouseDelta(yawDelta), -SensitivityUtil.degreesToMouseDelta(pitchDelta));
        }
    }

    @Nullable
    public synchronized EntityLivingBase getTarget() {
        return this.target;
    }

    @Override
    public synchronized void onDisable() {
        this.active = false;
        this.clearTarget();
        this.trackingWorld = this.trackingPlayer = null;
        this.lastRenderNanos = 0L;
    }

    @Override
    public synchronized void onEnable() {
        this.active = true;
        this.clearTarget();
        this.lastRenderNanos = 0L;
        if (!this.threadStarted) {
            this.threadStarted = true;
            new AimAssistRotationWorkerThread(this).start();
        }
    }
}
