import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.module.combat.AimAssist;
import gg.vape.module.combat.aimassist.AimAssistKissSubModule;
import gg.vape.module.combat.aimassist.AimAssistRotationSubModule;
import gg.vape.module.combat.aimassist.AimAssistTargetingSubModule;
import gg.vape.module.combat.aimassist.SimpleAimMath;
import gg.vape.rotation.RotationMath;
import gg.vape.module.combat.automace.AutoMaceRotationController;
import gg.vape.module.combat.automace.AimSelectionRules;
import gg.vape.rotation.AdaptiveRotationController;
import gg.vape.unmap.ModeSelection;
import gg.vape.utils.RotationUtil;
import gg.vape.value.ModeValue;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.Minecraft;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises real controller classes against deliberately small headless stubs. */
public final class RotationControllerTest {
    private static int checks;

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    private static void close(double actual, double expected, double tolerance, String message) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= tolerance,
                message + ": expected " + expected + ", got " + actual);
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void testAdaptivePending() {
        Minecraft.player.yaw = 0.0f;
        Minecraft.player.pitch = 0.0f;
        Minecraft.screen.open = false;
        AdaptiveRotationController controller = new AdaptiveRotationController(0.0f, 0.0f);
        for (int tick = 0; tick < 100; tick++) {
            controller.applyAiRotationDelta(0.04f, -0.04f);
            controller.update(Minecraft.thePlayer(), Minecraft.currentScreen());
            controller.applyPendingMovement(Minecraft.currentScreen());
        }
        close(controller.getCurrentYaw(), 3.9, 1.0E-4, "adaptive yaw fractional steps survive tick updates");
        close(controller.getCurrentPitch(), -3.9, 1.0E-4, "adaptive pitch fractional steps survive tick updates");
        check(!controller.isComplete(), "AI mode remains active");
        controller.pendingYawDelta = 13.75f;
        controller.applyAiRotationDelta(0.0375f, 0.0f);
        close(controller.pendingYawDelta, 1.0, 1.0E-6, "old whole commands are not replayed");
        controller.clearAiRotationMode();
        close(controller.pendingYawDelta, 0.0, 0.0, "clear discards pending yaw");
        controller.pendingYawDelta = 0.75f;
        controller.applyAiRotationDelta(0.0375f, 0.0f);
        close(controller.pendingYawDelta, 0.25, 1.0E-6, "new AI mode does not inherit PID remainder");
        controller.clearAiRotationMode();
        controller.setCurrentPitch(89.9f);
        controller.applyAiRotationDelta(0.0f, 1.5f);
        controller.applyPendingMovement(Minecraft.currentScreen());
        close(controller.getCurrentPitch(), 90.0, 1.0E-6, "adaptive pitch clamped");
    }

    private static void simpleFrame(AimAssistRotationSubModule simple, long elapsedNanos) throws Exception {
        field(AimAssistRotationSubModule.class, "lastRenderNanos").setLong(simple, System.nanoTime() - elapsedNanos);
        simple.onPreRenderTick(new EventPreRenderTick());
    }

    private static double simulateSimple(double seconds, int fps, double speed) {
        float yaw = 0.0f;
        RotationMath.StepQuantizer quantizer = new RotationMath.StepQuantizer();
        for (int i = 0; i < Math.round(seconds * fps); ++i)
            yaw += SimpleAimMath.step(90.0f - yaw, speed, 1.0 / fps, 0.15f, 1.0, quantizer);
        return yaw;
    }

    private static void testSimpleTargetLifecycle() throws Exception {
        close(SimpleAimMath.yawError(0, 0, 0, 0, 10), 0, 1.0E-5, "south cardinal yaw");
        close(SimpleAimMath.yawError(0, 0, 0, 10, 0), -90, 1.0E-5, "east cardinal yaw");
        close(Math.abs(SimpleAimMath.yawError(0, 0, 0, 0, -10)), 180, 1.0E-5, "north cardinal yaw");
        close(SimpleAimMath.yawError(0, 0, 0, -10, 0), 90, 1.0E-5, "west cardinal yaw");
        close(SimpleAimMath.yawError(0, 0, 179, 0.0174524, -0.9998477), 2, 0.001, "short path across 180");
        close(SimpleAimMath.pitchError(0, 1.62, 0, 0, 0, 0.9, 4), 10.2, 0.1, "pitch uses eye height");
        double low = simulateSimple(0.25, 60, 1), high = simulateSimple(0.25, 60, 10);
        check(high > low * 2, "speed setting changes acquisition strength");
        double at30 = simulateSimple(0.5, 30, 5), at60 = simulateSimple(0.5, 60, 5), at144 = simulateSimple(0.5, 144, 5);
        close(at30, at60, 0.4, "response comparable at 30 and 60 FPS");
        close(at144, at60, 0.4, "response comparable at 144 and 60 FPS");
        RotationMath.StepQuantizer q = new RotationMath.StepQuantizer();
        close(SimpleAimMath.step(0.01f, 5, 0.016, 0.15f, 1, q), 0, 0, "sub-step target settles");
        close(SimpleAimMath.step(Float.NaN, 5, 0.016, 0.15f, 1, q), 0, 0, "non-finite input does not move");
        close(SimpleAimMath.boundedLead(0.27, 0.2, -0.27, 0.27), 0.27, 1.0E-9, "prediction stays in hitbox");
        close(SimpleAimMath.boundedLead(-0.27, -0.2, -0.27, 0.27), -0.27, 1.0E-9, "negative lead stays in hitbox");
        close(SimpleAimMath.boundedLead(0, 0.1, -0.27, 0.27), 0.1, 1.0E-9, "in-bounds prediction remains");
        check(!RotationMath.isSampleDue(100, 90, 25), "worker search is throttled");
        check(RotationMath.isSampleDue(115, 90, 25), "worker resumes search when due");

        Minecraft.world.present = true; Minecraft.screen.open = false;
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true;
        gg.vape.config.ClientSettings.attackDown = true;
        Minecraft.player.x = 0; Minecraft.player.y = 64; Minecraft.player.z = 0;
        Minecraft.player.yaw = 0; Minecraft.player.pitch = 0;
        AimAssist parent = new AimAssist();
        EntityLivingBase first = new EntityLivingBase(); first.x=4; first.y=64;
        parent.selected = first;
        AimAssistRotationSubModule simple = new AimAssistRotationSubModule(parent, "Simple");
        AimAssistRotationSubModule.runWorkerTick(simple);
        check(simple.getTarget() == null, "disabled Simple ignores late worker iteration");
        simple.onEnable();
        AimAssistRotationSubModule.runWorkerTick(simple);
        check(simple.getTarget() == first, "worker acquires parent-selected target");
        for (int i=0;i<30;++i) simpleFrame(simple, 16666667L);
        check(Minecraft.player.yaw < -75 && Minecraft.player.yaw > -90.2, "Simple turns toward target");
        close(Minecraft.player.pitch, 0, 0, "vertical movement off by default");
        parent.vertical.value = true;
        for (int i=0;i<100;++i) simpleFrame(simple, 16666667L);
        check(Minecraft.player.pitch > 9.8 && Minecraft.player.pitch < 10.5, "vertical aim converges on body");
        close(Minecraft.player.yaw, -90, 0.16, "stationary yaw converges");
        float settledYaw=Minecraft.player.yaw, settledPitch=Minecraft.player.pitch;
        for (int i=0;i<80;++i) simpleFrame(simple, 16666667L);
        close(Minecraft.player.yaw, settledYaw, 0.001, "stationary yaw does not oscillate");
        close(Minecraft.player.pitch, settledPitch, 0.001, "stationary pitch does not oscillate");
        first.z=3;
        for (int i=0;i<60;++i) simpleFrame(simple,16666667L);
        check(Minecraft.player.yaw > -60 && Minecraft.player.yaw < -48, "Simple follows a moving target");
        EntityLivingBase second = new EntityLivingBase(); second.y=67; second.z=4;
        parent.selected=second;
        AimAssistRotationSubModule.runWorkerTick(simple);
        check(simple.getTarget()==second, "invalid target switches to next candidate");
        float before=Minecraft.player.yaw;
        simpleFrame(simple,16666667L);
        check(Minecraft.player.yaw>before,"target switch turns in new direction");
        parent.require.value=true; gg.vape.config.ClientSettings.attackDown=false;
        before=Minecraft.player.yaw; simpleFrame(simple,16666667L);
        close(Minecraft.player.yaw,before,0,"attack release stops movement");
        check(simple.getTarget()==null,"attack release clears target");
        gg.vape.config.ClientSettings.attackDown=true;
        AimAssistRotationSubModule.runWorkerTick(simple); Minecraft.screen.open=true;
        simpleFrame(simple,16666667L);
        close(Minecraft.player.yaw,before,0,"screen stops movement");
        Minecraft.screen.open=false; AimAssistRotationSubModule.runWorkerTick(simple);
        simpleFrame(simple,300000001L);
        close(Minecraft.player.yaw,before,0,"render stall does not replay movement");
        parent.allowed=false; simpleFrame(simple,16666667L);
        check(simple.getTarget()==null,"render clears target when restrictions change");
        parent.allowed=true; AimAssistRotationSubModule.runWorkerTick(simple); parent.selected=null;
        simpleFrame(simple,16666667L);
        check(simple.getTarget()==null,"render revalidates parent target filter");
        parent.selected=second; Minecraft.world.present=false; AimAssistRotationSubModule.runWorkerTick(simple);
        check(simple.getTarget()==null,"world loss clears target");
        Minecraft.world.present=true; AimAssistRotationSubModule.runWorkerTick(simple); simple.onDisable();
        check(simple.getTarget()==null,"disable clears target");
        AimAssistRotationSubModule.runWorkerTick(simple); simpleFrame(simple,16666667L);
        check(simple.getTarget()==null,"worker cannot reacquire after disable");
        simple.onEnable(); AimAssistRotationSubModule.runWorkerTick(simple);
        check(simple.getTarget()==second,"Simple reacquires after re-enable");
        simple.onDisable();
    }

    private static void testAdaptiveSnap() throws Exception {
        Minecraft.world.present = true;
        Minecraft.screen.open = false;
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true;
        AimAssist immediateParent = new AimAssist();
        immediateParent.selected = new EntityLivingBase();
        immediateParent.selected.x = 4;
        immediateParent.selected.z = 5;
        AimAssistTargetingSubModule immediate = new AimAssistTargetingSubModule(immediateParent, "Adaptive");
        immediate.onEnable();
        immediate.onPreRenderTick(new EventPreRenderTick());
        check(immediate.getTarget() == immediateParent.selected,
                "Adaptive acquires on the first eligible render without waiting for its worker");
        immediateParent.selected = new EntityLivingBase();
        immediateParent.selected.x = 3;
        immediateParent.selected.z = 4;
        immediate.onPreRenderTick(new EventPreRenderTick());
        check(immediate.getTarget() == immediateParent.selected,
                "Adaptive continuous mode switches on the next render, not after 700 samples");
        immediate.onDisable();
        AimAssist parent = new AimAssist();
        parent.horizontalSpeed.value = 25.0;
        parent.verticalSpeed.value = 25.0;
        parent.vertical.value = true;
        parent.selected = new EntityLivingBase();
        parent.selected.x = 4.0;
        parent.selected.z = 5.0;
        AimAssistTargetingSubModule adaptive = new AimAssistTargetingSubModule(parent, "Adaptive");
        field(AimAssistTargetingSubModule.class, "target").set(adaptive, parent.selected);
        field(AimAssistTargetingSubModule.class, "yawSnapped").setBoolean(adaptive, true);
        field(AimAssistTargetingSubModule.class, "pitchSnapped").setBoolean(adaptive, true);
        Minecraft.player.x = 0.0;
        Minecraft.player.y = 0.0;
        Minecraft.player.z = 0.0;
        Minecraft.player.yaw = 0.13f;
        Minecraft.player.pitch = 0.07f;
        adaptive.onPreRenderTick(new EventPreRenderTick());
        float yawSteps = (Minecraft.player.yaw - 0.13f) / 0.15f;
        float pitchSteps = (Minecraft.player.pitch - 0.07f) / 0.15f;
        check(Math.abs(yawSteps) > 0.5f, "adaptive snap moves toward the target");
        close(yawSteps, Math.round(yawSteps), 1.0E-4, "adaptive snap uses relative yaw steps");
        close(pitchSteps, Math.round(pitchSteps), 1.0E-4, "adaptive snap uses relative pitch steps");
        float before = Minecraft.player.yaw;
        field(AimAssistTargetingSubModule.class, "pendingYaw").setFloat(adaptive, 10.0f);
        field(AimAssistTargetingSubModule.class, "lastRenderNanos").setLong(adaptive, System.nanoTime() - 300000000L);
        adaptive.onPreRenderTick(new EventPreRenderTick());
        close(Minecraft.player.yaw, before, 0.0, "render stall discards accumulated adaptive movement");
        close(field(AimAssistTargetingSubModule.class, "pendingYaw").getFloat(adaptive), 0.0, 0.0,
                "render stall clears adaptive pending movement");
        Minecraft.screen.open = true;
        adaptive.onPreRenderTick(new EventPreRenderTick());
        close(Minecraft.player.yaw, before, 0.0, "adaptive snap stops while a screen is open");
        Minecraft.screen.open = false;
        adaptive.onDisable();
        check(adaptive.getTarget() == null, "adaptive disable clears target");
    }

    private static void testKissOutput() throws Exception {
        AimAssist parent = new AimAssist();
        AimAssistKissSubModule kiss = new AimAssistKissSubModule(parent, "Kiss");
        Method apply = AimAssistKissSubModule.class.getDeclaredMethod("applyRotation", float.class, float.class);
        apply.setAccessible(true);
        Minecraft.player.yaw = 0.13f;
        Minecraft.player.pitch = 10.07f;
        apply.invoke(kiss, 0.28f, 10.22f);
        close(Minecraft.player.yaw, 0.28, 1.0E-5, "off-grid current yaw gets a relative mouse step");
        close(Minecraft.player.pitch, 10.22, 1.0E-5, "off-grid current pitch gets a relative mouse step");
        Minecraft.player.yaw = 179.97f;
        Minecraft.player.pitch = 0.0f;
        apply.invoke(kiss, -179.88f, 0.0f);
        close(Minecraft.player.yaw, 180.12, 1.0E-4, "yaw crosses boundary along the short path");
        Minecraft.player.yaw = 0.0f;
        Minecraft.player.pitch = 89.89f;
        apply.invoke(kiss, 0.0f, 92.0f);
        close(Minecraft.player.pitch, 90.0, 1.0E-5, "pitch limit applied after quantization");
        field(AimAssistKissSubModule.class, "newInit").setBoolean(kiss, true);
        field(AimAssistKissSubModule.class, "newYawVel").setFloat(kiss, 20.0f);
        Minecraft.world.entities.clear();
        kiss.onPreRenderTick(new EventPreRenderTick());
        check(!field(AimAssistKissSubModule.class, "newInit").getBoolean(kiss), "target loss resets spring state");
        close(field(AimAssistKissSubModule.class, "newYawVel").getFloat(kiss), 0.0, 0.0,
                "target loss clears spring velocity");
        ModeValue mode = (ModeValue)field(AimAssistKissSubModule.class, "aimMode").get(kiss);
        ModeSelection old = (ModeSelection)field(AimAssistKissSubModule.class, "oldMode").get(kiss);
        mode.setValue(old);
        Minecraft.player.yaw = 0.0f;
        Minecraft.player.pitch = 0.0f;
        for (int i = 0; i < 10; i++) {
            apply.invoke(kiss, Minecraft.player.yaw + 0.04f, 0.0f);
        }
        close(Minecraft.player.yaw, 0.45, 1.0E-5, "old mode accumulates small incremental requests");
        Method reset = AimAssistKissSubModule.class.getDeclaredMethod("resetState");
        reset.setAccessible(true);
        reset.invoke(kiss);
        Minecraft.player.yaw = 0.0f;
        apply.invoke(kiss, 0.04f, 0.0f);
        close(Minecraft.player.yaw, 0.0, 0.0, "new tracking state discards old remainder");
    }

    private static void testKissDistanceRanking() {
        Minecraft.world.present = true;
        Minecraft.screen.open = false;
        Minecraft.world.entities.clear();
        Minecraft.player.x = 0.0;
        Minecraft.player.y = 0.0;
        Minecraft.player.z = 0.0;
        Minecraft.player.yaw = 0.0f;
        Minecraft.player.pitch = 0.0f;
        EntityLivingBase centeredButFar = new EntityLivingBase();
        centeredButFar.z = 4.0;
        EntityLivingBase closeButOffCenter = new EntityLivingBase();
        closeButOffCenter.x = 2.0;
        Minecraft.world.entities.add(centeredButFar);
        Minecraft.world.entities.add(closeButOffCenter);
        AimAssistKissSubModule kiss = new AimAssistKissSubModule(new AimAssist(), "Kiss");
        kiss.onPreRenderTick(new EventPreRenderTick());
        check(kiss.getTarget() != null && kiss.getTarget().getObject() == closeButOffCenter,
                "Kiss Distance mode selects the closest target, not the smallest yaw error");
        Minecraft.world.entities.clear();
        kiss.onPreRenderTick(new EventPreRenderTick());
        check(kiss.getTarget() == null, "Kiss target is cleared when no candidates remain");
    }

    private static void testAutoMaceSelectionRules() {
        double best = Double.MAX_VALUE;
        check(!AimSelectionRules.isBetterCandidate(2.0, best, false, false, 0, 6),
                "unreachable nearest candidate is rejected without taking the best rank");
        check(AimSelectionRules.isBetterCandidate(3.0, best, false, true, 4, 6),
                "farther reachable candidate is still eligible");
        best = 3.0;
        check(!AimSelectionRules.isBetterCandidate(4.0, best, true, false, 0, 6),
                "farther direct candidate does not replace a nearer reachable candidate");
        check(AimSelectionRules.isBetterCandidate(1.0, best, true, false, 0, 6),
                "nearer directly reachable candidate wins");
        check(!AimSelectionRules.isBetterCandidate(1.0, best, false, true, 7, 6),
                "impact beyond the aiming horizon is rejected");
        check(!AimSelectionRules.isBetterCandidate(Double.NaN, best, true, true, 1, 6),
                "non-finite distances are rejected");
    }

    private static void testAutoMaceControllerLifecycle() {
        Minecraft.player.yaw = 0.0f;
        Minecraft.player.pitch = 0.0f;
        AutoMaceRotationController controller = new AutoMaceRotationController(false);
        check(!controller.isSilent(), "AutoMace exposes the constructed visible mode");
        check(new AutoMaceRotationController(true).isSilent(), "AutoMace exposes the constructed silent mode");
        EntityLivingBase first = new EntityLivingBase();
        controller.setTargetEntity(first);
        controller.setPrediction(true, 1, 0, 0, 0, 4, 0, 4, true);
        controller.refreshTargetRotation();
        check(controller.isCommittedToAim(), "directly reachable target commits aim");
        controller.pendingYawDelta = 3.0f;
        controller.pendingPitchDelta = -2.0f;
        controller.setTargetEntity(new EntityLivingBase(first.getObject()));
        check(controller.isCommittedToAim(), "a new wrapper for the same entity preserves commitment");
        EntityLivingBase second = new EntityLivingBase();
        controller.setTargetEntity(second);
        check(!controller.isCommittedToAim(), "new entity clears the previous commitment");
        close(controller.pendingYawDelta, 0.0, 0.0, "new entity clears pending yaw");
        close(controller.pendingPitchDelta, 0.0, 0.0, "new entity clears pending pitch");
        controller.setPrediction(true, 6, 0, 0, 0, 4, 0, 4, false);
        controller.refreshTargetRotation();
        check(!controller.isCommittedToAim(), "far impact does not inherit immediate commitment");
        controller.pendingYawDelta = 4.0f;
        controller.clearTarget();
        close(controller.pendingYawDelta, 0.0, 0.0, "clearing target drops pending movement");
    }

    private static void testWorkerRenderConcurrency() throws Exception {
        final AimAssist parent = new AimAssist();
        parent.selected = new EntityLivingBase();
        parent.selected.x = 100.0;
        parent.selected.z = 10.0;
        final AimAssistRotationSubModule simple = new AimAssistRotationSubModule(parent, "Simple");
        simple.onEnable();
        final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        Thread worker = new Thread(new Runnable() { public void run() {
            try { for (int i = 0; i < 2000; i++) AimAssistRotationSubModule.runWorkerTick(simple); }
            catch (Throwable error) { failure.set(error); }
        }});
        Thread render = new Thread(new Runnable() { public void run() {
            try { for (int i = 0; i < 2000; i++) simple.onPreRenderTick(new EventPreRenderTick()); }
            catch (Throwable error) { failure.set(error); }
        }});
        worker.setDaemon(true);
        render.setDaemon(true);
        worker.start();
        render.start();
        worker.join(10000L);
        render.join(10000L);
        check(!worker.isAlive() && !render.isAlive(), "worker/render complete without deadlock");
        check(failure.get() == null, "worker/render raised " + failure.get());
        check(Float.isFinite(Minecraft.player.yaw) && Float.isFinite(Minecraft.player.pitch), "render remains finite");
    }

    public static void main(String[] args) throws Exception {
        testAdaptivePending();
        testSimpleTargetLifecycle();
        testAdaptiveSnap();
        testKissOutput();
        testKissDistanceRanking();
        testAutoMaceSelectionRules();
        testAutoMaceControllerLifecycle();
        testWorkerRenderConcurrency();
        System.out.println("Rotation controllers: " + checks + " headless integration assertions passed");
    }
}
