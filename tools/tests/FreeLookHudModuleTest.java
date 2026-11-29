import gg.vape.Vape;
import gg.vape.event.impl.*;
import gg.vape.module.control.SharedModuleControlClaims;
import gg.vape.module.render.hud.FreeLookHudModule;
import gg.vape.module.render.hud.HudModuleGroup;
import gg.vape.render.OffscreenRenderContext;
import gg.vape.unmap.ModeSelection;
import gg.vape.value.BooleanValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.EntityLivingBase.State;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;

/** Real Freelook handlers and HUD identity; Minecraft, input and executor are doubles. */
public final class FreeLookHudModuleTest {
    private static int checks;
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); checks++; }
    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < .002f, message + ": " + actual + " != " + expected);
    }
    private static Object field(FreeLookHudModule module, String name) throws Exception {
        Field field = FreeLookHudModule.class.getDeclaredField(name); field.setAccessible(true); return field.get(module);
    }
    private static ModeSelection option(FreeLookHudModule module, String name) throws Exception {
        return (ModeSelection)field(module, name);
    }
    private static void offThread(Runnable task) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        Thread thread = new Thread(() -> { try { task.run(); } catch (Throwable t) { failure.set(t); } }, "profile/input worker");
        thread.setDaemon(true); thread.start(); thread.join(3000);
        check(!thread.isAlive(), "off-thread operation completed without a lock cycle");
        if (failure.get() != null) throw new AssertionError("worker failed", failure.get());
    }
    private static void frame(FreeLookHudModule module) { module.onPreRenderTick(new EventPreRenderTick()); }
    private static void tick(FreeLookHudModule module) { module.onPostTick(new EventPostTick()); }
    private static void toggle(FreeLookHudModule module) {
        module.onBindActivated(); Minecraft.runPendingGameThreadTasks();
    }
    private static void startHold(FreeLookHudModule module) {
        module.getBind().down = true; tick(module); frame(module); frame(module);
    }
    private static void startToggle(FreeLookHudModule module) { toggle(module); frame(module); frame(module); }

    public static void main(String[] args) throws Exception {
        FreeLookHudModule module = new FreeLookHudModule();
        check(module.getName().equals("Freelook") && module.getGroup() == HudModuleGroup.GAME
                && module.getKey().equals("freelook2") && module.shouldShowKeybindSetting(),
                "original HUD identity and keybind setting retained");
        check(module.values.size() == 5 && module.values.contains(module.perspectiveMode),
                "perspective control is registered with the existing settings");
        check(!module.getBind().supportsActivationMode(),
                "the camera's Hold/Toggle setting replaces generic module-bind activation modes");
        Minecraft.settings.perspective = 2;
        module.setEnabled(true); module.getBind().down = true; tick(module); frame(module);
        check(FreeLookHudModule.isActive(), "hold starts the camera after the bind is down");
        check(Minecraft.settings.perspective == 1, "default third-person perspective applies on the first frame");
        near(FreeLookHudModule.getSavedPitch(), 40, "historical saved Pitch getter is yaw");
        near(FreeLookHudModule.getSavedYaw(), 15, "historical saved Yaw getter is pitch");
        Minecraft.mouse.x += 10; Minecraft.mouse.y += 5; frame(module);
        near(FreeLookHudModule.getRenderPitch(), 41.5f, "first horizontal mouse delta advances camera yaw");
        near(FreeLookHudModule.getRenderYaw(), 15.75f, "first vertical mouse delta advances camera pitch");
        float yaw = FreeLookHudModule.getRenderPitch(), pitch = FreeLookHudModule.getRenderYaw();
        frame(module);
        near(FreeLookHudModule.getRenderPitch(), yaw, "stationary mouse does not snap yaw backwards");
        near(FreeLookHudModule.getRenderYaw(), pitch, "stationary mouse does not snap pitch backwards");
        Minecraft.mouse.x += 10; Minecraft.mouse.y += 5; frame(module);
        near(FreeLookHudModule.getRenderPitch(), 43, "consecutive mouse deltas accumulate");
        int writes = Minecraft.player.writes;
        SharedModuleControlClaims.renderPass.blocked = true;
        module.onPreMouseUpdate(new EventPreEntityRendererMouseUpdate());
        check(Minecraft.player.writes == writes, "shared render claim blocks camera writes");
        SharedModuleControlClaims.renderPass.blocked = false;
        module.onPreMouseUpdate(new EventPreEntityRendererMouseUpdate());
        near(Minecraft.player.yaw, 43, "camera rotation is applied during camera setup");
        module.onCameraUpdated(new EventEntityRendererMouseUpdate());
        near(Minecraft.player.yaw, 40, "26.2 restores player immediately after camera setup");
        near(Minecraft.player.pitch, 15, "26.2 restores player pitch even if renderLevel is skipped");
        module.onPreRenderWorldPass(new EventPreRenderWorldPass());
        module.onRenderPlayerPre(new EventRenderPlayerPre());
        module.onRenderPlayerPost(new EventRenderPlayerPost());
        module.onPostRenderWorldPass(new EventPostRenderWorldPass());
        near(Minecraft.player.yaw, 40, "26.2 extraction does not reapply camera angles to the player");
        near(Minecraft.player.pitch, 15, "26.2 player stays restored if drawing is skipped after extraction");
        OffscreenRenderContext.offscreen = true;
        Minecraft.player.yaw = -75; Minecraft.player.pitch = -25; writes = Minecraft.player.writes;
        frame(module); module.onPreMouseUpdate(new EventPreEntityRendererMouseUpdate());
        module.onCameraUpdated(new EventEntityRendererMouseUpdate());
        module.onPreRenderWorldPass(new EventPreRenderWorldPass());
        module.onRenderPlayerPre(new EventRenderPlayerPre()); module.onRenderPlayerPost(new EventRenderPlayerPost());
        module.onPostRenderWorldPass(new EventPostRenderWorldPass());
        module.onPostMouseUpdate(new EventPostEntityRendererMouseUpdate()); module.onPostRenderTick(new EventPostRenderTick());
        check(Minecraft.player.yaw == -75 && Minecraft.player.pitch == -25 && Minecraft.player.writes == writes,
                "nested offscreen rendering keeps its own temporary camera and player state");
        OffscreenRenderContext.offscreen = false;
        Minecraft.player.yaw = 40; Minecraft.player.pitch = 15;
        module.onPreMouseUpdate(new EventPreEntityRendererMouseUpdate());
        Minecraft.screenOpen = true; module.getBind().down = false; tick(module);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "releasing while a screen is open restores the saved perspective");
        near(Minecraft.player.yaw, 40, "release restores any temporary camera rotation");
        Minecraft.screenOpen = false; module.setEnabled(false);
        Minecraft.player.yaw = 73; writes = Minecraft.player.writes;
        module.setEnabled(true); module.getBind().down = true; tick(module); module.setEnabled(false);
        check(!FreeLookHudModule.isActive() && Minecraft.player.yaw == 73 && Minecraft.player.writes == writes,
                "disabling before camera capture does not write stale rotations");
        module.setEnabled(true); Minecraft.player.yaw = 40; startHold(module);
        Minecraft.screenOpen = true; frame(module);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "opening a screen ends Hold even before the next tick");
        Minecraft.screenOpen = false;
        startHold(module);
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = false; frame(module);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "opening the client overlay ends Hold even without a Minecraft screen");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true;

        module.activationMode.setValue(option(module, "toggleMode"));
        offThread(() -> module.onBindActivated());
        check(Minecraft.pendingTasks() == 1, "off-thread toggle activation is queued for the game thread");
        module.setEnabled(false); module.setEnabled(true); Minecraft.runPendingGameThreadTasks(); frame(module);
        check(!FreeLookHudModule.isActive(), "queued activation cannot survive disable and re-enable");
        Object originalWorld = Minecraft.world;
        offThread(() -> module.onBindActivated()); Minecraft.world = new Object(); Minecraft.runPendingGameThreadTasks(); frame(module);
        check(!FreeLookHudModule.isActive(), "queued activation cannot cross a world change");
        Minecraft.world = originalWorld;
        offThread(() -> module.onBindActivated()); module.onWorldChange(new EventWorldChange()); Minecraft.runPendingGameThreadTasks(); frame(module);
        check(!FreeLookHudModule.isActive(), "world-generation change invalidates even an ABA world transition");
        offThread(() -> module.onBindActivated());
        module.activationMode.setValue(option(module, "holdMode"));
        module.activationMode.setValue(option(module, "toggleMode"));
        Minecraft.runPendingGameThreadTasks(); frame(module);
        check(!FreeLookHudModule.isActive(), "changing activation modes invalidates a pending toggle");
        offThread(() -> module.onBindActivated()); Minecraft.screenOpen = true; Minecraft.runPendingGameThreadTasks();
        Minecraft.screenOpen = false; frame(module);
        check(!FreeLookHudModule.isActive(), "a queued toggle is ignored if a screen opens first");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = false;
        module.onBindActivated(); Minecraft.runPendingGameThreadTasks(); frame(module);
        check(!FreeLookHudModule.isActive(), "the overlay cannot activate Toggle using a captured mouse bind");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true;

        startToggle(module);
        check(FreeLookHudModule.isActive() && Minecraft.settings.perspective == 1, "Toggle starts the camera normally");
        Minecraft.mouse.x += 20; frame(module); yaw = FreeLookHudModule.getRenderPitch();
        Minecraft.screenOpen = true; Minecraft.mouse.x += 200; frame(module);
        near(FreeLookHudModule.getRenderPitch(), yaw, "Toggle camera freezes while a screen is open");
        module.onPreMouseUpdate(new EventPreEntityRendererMouseUpdate());
        near(Minecraft.player.yaw, yaw, "frozen toggle camera remains applied during screen rendering");
        module.onCameraUpdated(new EventEntityRendererMouseUpdate());
        Minecraft.screenOpen = false; frame(module);
        near(FreeLookHudModule.getRenderPitch(), yaw, "closing a screen re-baselines mouse movement");
        Minecraft.mouse.x += 10; frame(module);
        near(FreeLookHudModule.getRenderPitch(), yaw + 1.5f, "normal motion resumes after the fresh baseline");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = false;
        Minecraft.mouse.x += 200; frame(module);
        near(FreeLookHudModule.getRenderPitch(), yaw + 1.5f, "Toggle freezes while the client overlay is open");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true; frame(module);
        toggle(module);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2, "second toggle restores perspective");
        startToggle(module);
        module.onProfileChange(new ProfileChangeEvent());
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2 && module.isEnabled(),
                "profile changes end the old session without disabling the HUD module");
        startToggle(module);
        Vape.INSTANCE.mods.freecam.enabled = true; frame(module);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "Freecam takes precedence and ends the Freelook session");
        toggle(module); frame(module);
        check(!FreeLookHudModule.isActive(), "Freelook cannot start while Freecam owns the camera");
        Vape.INSTANCE.mods.freecam.enabled = false;
        startToggle(module);
        module.activationMode.setValue(option(module, "holdMode"));
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "switching activation mode cleans up an active camera");

        module.startingPositionMode.setValue(option(module, "backwardMode"));
        module.perspectiveMode.setValue(option(module, "firstPersonMode"));
        module.getBind().down = true; tick(module); frame(module);
        near(FreeLookHudModule.getRenderPitch(), -140, "backward starting position applies on the first frame");
        check(Minecraft.settings.perspective == 0, "first-person option is honored on the first frame");
        Minecraft.mouse.y += 10000; frame(module);
        near(FreeLookHudModule.getRenderYaw(), 90, "camera pitch clamps at positive 90 degrees");
        Minecraft.mouse.y -= 20000; frame(module);
        near(FreeLookHudModule.getRenderYaw(), -90, "camera pitch clamps at negative 90 degrees");
        module.getBind().down = false; tick(module);
        check(Minecraft.settings.perspective == 2, "release restores the prior first/front/back perspective");

        module.startingPositionMode.setValue(option(module, "forwardMode"));
        module.perspectiveMode.setValue(option(module, "thirdPersonMode"));
        module.activationMode.setValue(option(module, "toggleMode"));
        startToggle(module); Minecraft.mouse.x += 10; frame(module);
        module.onPreMouseUpdate(new EventPreEntityRendererMouseUpdate());
        State respawn = new State(123, -30); Minecraft.player = respawn; tick(module);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "respawning stops the old camera and restores perspective");
        check(respawn.yaw == 123 && respawn.pitch == -30 && respawn.writes == 0,
                "saved rotation is never written to the replacement player");
        startToggle(module); State newWorldPlayer = new State(-12, 7);
        Minecraft.world = new Object(); Minecraft.player = newWorldPlayer; module.onWorldChange(new EventWorldChange());
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2 && newWorldPlayer.writes == 0,
                "world change restores perspective without touching the new player");
        Minecraft.world = null; module.onBindActivated(); Minecraft.runPendingGameThreadTasks(); frame(module);
        check(!FreeLookHudModule.isActive(), "no camera activates without a world");

        Minecraft.world = new Object(); Minecraft.player = new State(10, 0);
        Minecraft.settings.sensitivity = 0f; startToggle(module);
        Minecraft.mouse.x += 100; frame(module);
        near(FreeLookHudModule.getRenderPitch(), 10.96f, "zero game sensitivity still uses vanilla nonzero factor");
        ((BooleanValue)field(module, "customSensitivity")).setValue(true);
        ((NumberValue)field(module, "sensitivity")).setValue(.5);
        Minecraft.mouse.x += 10; frame(module);
        near(FreeLookHudModule.getRenderPitch(), 11.71f, "existing custom sensitivity is a direct multiplier");
        ((BooleanValue)field(module, "customSensitivity")).setValue(false);
        Minecraft.settings.sensitivity = .5f;
        module.onPreMouseUpdate(new EventPreEntityRendererMouseUpdate());
        writes = Minecraft.player.writes;
        offThread(() -> module.setEnabled(false));
        check(Minecraft.player.writes == writes && Minecraft.settings.perspective == 1,
                "off-thread disable performs no game writes before queued cleanup");
        module.capturePlayerRotation(999, 999);
        module.setEnabled(true); module.onBindActivated(); frame(module);
        check(Minecraft.pendingTasks() == 1, "a new camera cannot start while cleanup is pending");
        Minecraft.runPendingGameThreadTasks();
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "game-thread cleanup completes after off-thread disable");
        near(Minecraft.player.yaw, 10, "pending cleanup retains the original saved yaw");
        check(Minecraft.player.lastWriteThread == Minecraft.gameThread && Minecraft.settings.lastWriteThread == Minecraft.gameThread,
                "player and perspective restoration run on the game thread");
        startToggle(module);
        offThread(() -> module.setEnabled(false));
        Runnable stale = Minecraft.takeTask();
        final ModeSelection hold = option(module, "holdMode");
        offThread(() -> module.activationMode.setValue(hold));
        Runnable latest = Minecraft.takeTask();
        check(stale != null && latest != null, "successive invalidations each schedule cleanup");
        latest.run(); module.setEnabled(true); startHold(module);
        stale.run();
        check(FreeLookHudModule.isActive() && Minecraft.settings.perspective == 1,
                "out-of-order stale cleanup cannot stop a newer camera session");
        module.getBind().down = false; tick(module);

        ForgeVersion.version = 61; startHold(module);
        module.onPreMouseUpdate(new EventPreEntityRendererMouseUpdate());
        writes = Minecraft.player.writes;
        module.onCameraUpdated(new EventEntityRendererMouseUpdate());
        check(Minecraft.player.writes == writes, "pre-26.2 retains its existing post-render restoration hook");
        module.onPostMouseUpdate(new EventPostEntityRendererMouseUpdate());
        check(Minecraft.player.writes > writes, "pre-26.2 post-render hook restores the player");
        module.onPostRenderWorldPass(new EventPostRenderWorldPass());
        near(Minecraft.player.yaw, FreeLookHudModule.getRenderPitch(), "pre-26.2 still reapplies the camera after world extraction");
        module.onPostMouseUpdate(new EventPostEntityRendererMouseUpdate());
        module.getBind().down = false; tick(module);
        Minecraft.player = new State(10, 0); ForgeVersion.version = 15;
        startHold(module); Minecraft.mouse.dx = 10; Minecraft.mouse.dy = -5; frame(module);
        near(FreeLookHudModule.getRenderPitch(), 11.5f, "legacy relative horizontal deltas accumulate");
        near(FreeLookHudModule.getRenderYaw(), .75f, "legacy relative vertical deltas accumulate");
        module.setEnabled(false);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2, "disabling restores active legacy camera");
        check(Vape.failures == 0, "no cleanup errors were recorded by the doubles");
        System.out.println("Freelook: " + checks + " headless camera, input and lifecycle assertions passed");
    }
}
