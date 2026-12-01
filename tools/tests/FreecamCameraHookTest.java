import gg.vape.event.impl.*;
import gg.vape.module.control.SharedModuleControlClaims;
import gg.vape.module.render.Freecam;
import gg.vape.module.render.freecam.FreecamModernController;
import gg.vape.render.OffscreenRenderContext;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;

/** Real modern Freecam controller with small game and renderer doubles. */
public final class FreecamCameraHookTest {
    private static int checks;
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); checks++; }
    private static void near(double actual, double expected, String message) {
        check(Math.abs(actual - expected) < .002, message + ": " + actual + " != " + expected);
    }
    private static void runVersion(int version) {
        ForgeVersion.version = version;
        Minecraft.reset();
        Freecam module = new Freecam();
        FreecamModernController controller = new FreecamModernController(module);
        controller.onEnable();
        check(module.initializationPending && Minecraft.worldReads == 0 && Minecraft.playerReads == 0,
                "enabling does not read game state before the client tick");
        check(!controller.isCameraActive(), "camera stays inactive until state is captured");
        controller.onTick(new EventPreTick());
        Minecraft.mouse.x = 10; Minecraft.mouse.y = 5;
        controller.onPreRenderTick(new EventPreRenderTick());
        float bodyYaw = Minecraft.player.yaw, bodyPitch = Minecraft.player.pitch;
        controller.onPreEntityRendererMouseUpdate(new EventPreEntityRendererMouseUpdate());
        near(Minecraft.player.yaw, 41.5, "mouse movement enters the camera-update hook");
        near(Minecraft.player.pitch, 15.75, "camera pitch enters the camera-update hook");
        float capturedYaw = Minecraft.player.yaw, capturedPitch = Minecraft.player.pitch;
        controller.onEntityRendererMouseUpdate(new EventEntityRendererMouseUpdate(.5f));
        check(Minecraft.camera.writes == 1, "camera-position listener still runs");
        near(Minecraft.camera.position.x, 3, "camera retains its captured X position");
        near(Minecraft.camera.position.y, 5.5, "camera retains its captured eye height");
        near(Minecraft.camera.position.z, 8, "camera retains its captured Z position");
        check(Minecraft.camera.frustumWrites == (version == 110 ? 1 : 0),
                "only 26.2 moves the already-prepared frustum");
        if (version == 110) {
            near(Minecraft.camera.frustum.x, Minecraft.camera.position.x, "frustum X follows the camera");
            near(Minecraft.camera.frustum.y, Minecraft.camera.position.y, "frustum Y follows the camera");
            near(Minecraft.camera.frustum.z, Minecraft.camera.position.z, "frustum Z follows the camera");
        }
        if (version >= 61) {
            near(Minecraft.player.yaw, bodyYaw, "1.21.11+ restores player after camera update");
            near(Minecraft.player.pitch, bodyPitch, "1.21.11+ restores pitch if renderLevel is skipped");
        } else {
            near(Minecraft.player.yaw, capturedYaw, "older renderer retains the existing camera phase");
            near(Minecraft.player.pitch, capturedPitch, "older renderer retains its pitch phase");
        }
        controller.onPostEntityRendererMouseUpdate(new EventPostEntityRendererMouseUpdate());
        near(Minecraft.player.yaw, bodyYaw, "post-render restoration is retained");
        near(Minecraft.player.pitch, bodyPitch, "post-render pitch restoration is retained");
        OffscreenRenderContext.offscreen = true;
        Minecraft.player.yaw = -80; Minecraft.player.pitch = -20;
        int offscreenWrites = Minecraft.player.writes, offscreenCameraWrites = Minecraft.camera.writes;
        controller.onPreRenderTick(new EventPreRenderTick());
        controller.onPreEntityRendererMouseUpdate(new EventPreEntityRendererMouseUpdate());
        controller.onEntityRendererMouseUpdate(new EventEntityRendererMouseUpdate(.5f));
        controller.onPostEntityRendererMouseUpdate(new EventPostEntityRendererMouseUpdate());
        controller.onPostRenderTick(new EventPostRenderTick());
        check(Minecraft.player.writes == offscreenWrites && Minecraft.camera.writes == offscreenCameraWrites,
                "offscreen camera state is not overwritten by Freecam hooks");
        OffscreenRenderContext.offscreen = false;
        Minecraft.player.yaw = bodyYaw; Minecraft.player.pitch = bodyPitch;
        SharedModuleControlClaims.renderPass.blocked = true;
        int writes = Minecraft.player.writes;
        controller.onPreEntityRendererMouseUpdate(new EventPreEntityRendererMouseUpdate());
        check(Minecraft.player.writes == writes, "shared render-pass claim still blocks camera writes");
        SharedModuleControlClaims.renderPass.blocked = false;
        check(controller.isCameraActive(), "captured world and player make the camera active");
        module.disableRequested = true;
        check(!controller.isCameraActive(), "a pending disable cannot affect renderer culling");
        module.disableRequested = false;
        module.spawnFakePlayer.value = true; module.moveFakePlayer.value = true;
        check(controller.shouldSuppressViewBobbing(), "moving the fake body requests bob suppression");
        controller.onPreRenderTick(new EventPreRenderTick());
        if (version >= 110) {
            check(Minecraft.settings.bobbing && Minecraft.settings.writes == 0,
                    "26.2 never mutates the user's view-bobbing option");
        } else {
            check(!Minecraft.settings.bobbing, "older renderer temporarily suppresses view bobbing");
            controller.onPostRenderTick(new EventPostRenderTick());
            check(Minecraft.settings.bobbing, "older renderer restores the user's view-bobbing option");
        }
        controller.onDisable();
        check(Minecraft.settings.bobbing, "disabling leaves the original view-bobbing option intact");
    }
    private static void replacedContext() {
        ForgeVersion.version = 110; Minecraft.reset();
        Freecam module = new Freecam();
        FreecamModernController controller = new FreecamModernController(module);
        controller.onEnable();
        controller.onTick(new EventPreTick());
        Minecraft.player = new gg.vape.wrapper.impl.EntityPlayerSP();
        Minecraft.player.yaw = 123; Minecraft.player.pitch = -30;
        int writes = Minecraft.player.writes;
        check(!controller.isCameraActive(), "a respawn invalidates the captured camera immediately");
        controller.onPreRenderTick(new EventPreRenderTick());
        controller.onPreEntityRendererMouseUpdate(new EventPreEntityRendererMouseUpdate());
        controller.onEntityRendererMouseUpdate(new EventEntityRendererMouseUpdate(.5f));
        controller.onDisable();
        check(Minecraft.player.writes == writes && Minecraft.player.yaw == 123 && Minecraft.player.pitch == -30,
                "cleanup never writes old rotation to the replacement player");
        Minecraft.reset(); module = new Freecam(); controller = new FreecamModernController(module); controller.onEnable();
        controller.onTick(new EventPreTick());
        int priorRemovals = module.removals;
        module.fakeEntityId = 77; module.fakePlayer = new gg.vape.wrapper.impl.EntityOtherPlayerMP();
        Minecraft.world = new Object();
        controller.onDisable();
        check(module.removals == priorRemovals && module.fakePlayer == null && module.fakeEntityId == 0
                && gg.vape.config.ClientSettings.released == 77,
                "a fake from an old world is discarded without removing it from the replacement world");
    }
    public static void main(String[] args) {
        runVersion(61); runVersion(100); runVersion(110); replacedContext();
        System.out.println("Freecam shared hooks: " + checks + " headless controller assertions passed");
    }
}
