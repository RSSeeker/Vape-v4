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
            near(Minecraft.player.yaw, bodyYaw, "26.2 restores player after camera update");
            near(Minecraft.player.pitch, bodyPitch, "26.2 restores pitch if renderLevel is skipped");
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
        controller.onDisable();
    }
    public static void main(String[] args) {
        runVersion(61); runVersion(100); runVersion(110);
        System.out.println("Freecam shared hooks: " + checks + " headless controller assertions passed");
    }
}
