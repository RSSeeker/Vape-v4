import com.google.gson.JsonParser;
import gg.vape.Vape;
import gg.vape.config.ClientSettings;
import gg.vape.config.Profile;
import gg.vape.event.impl.EventEntityRendererMouseUpdate;
import gg.vape.event.impl.EventPreEntityRendererMouseUpdate;
import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.event.impl.EventPreTick;
import gg.vape.manager.client.ProfilesManager;
import gg.vape.module.render.Freecam;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.World;
import java.util.concurrent.atomic.AtomicReference;

/** Real Freecam, modern controller, Mod and profiles; Minecraft/GL are doubles. */
public final class FreecamRealIntegrationTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }
    private static void tick() { new EventPreTick().fire(); }
    private static Profile profile(String name, boolean enabled) {
        Profile result = new Profile(name, "4.21");
        result.updateData(new JsonParser().parse("{\"enabled\":{\"Freecam\":" + enabled
                + "},\"legit_enabled\":{},\"modules\":[]}").getAsJsonObject());
        return result;
    }
    private static void worker(Runnable task) throws Exception {
        AtomicReference<Throwable> error = new AtomicReference<Throwable>();
        Thread thread = new Thread(() -> { try { task.run(); } catch (Throwable t) { error.set(t); } }, "profile worker");
        thread.setDaemon(true); thread.start(); thread.join(3000);
        check(!thread.isAlive(), "profile operation completed without deadlock");
        if (error.get() != null) throw new AssertionError("profile worker failed", error.get());
    }
    public static void main(String[] args) throws Exception {
        ForgeVersion.version = 110;
        Minecraft.markGameThread();
        Freecam module = Vape.INSTANCE.mods.freecam;
        Vape.INSTANCE.mods.top.add(module);
        int worlds = Minecraft.worldReads, players = Minecraft.playerReads, writes = Minecraft.player.writes;
        worker(() -> module.setEnabled(true, true));
        check(module.isEnabled() && !module.isModernCameraActive() && module.initializationPending,
                "off-thread enable exposes module state without activating the camera");
        check(Minecraft.worldReads == worlds && Minecraft.playerReads == players && Minecraft.player.writes == writes,
                "off-thread enable neither reads nor writes the Minecraft world/player");
        tick();
        check(module.isModernCameraActive() && module.fakePlayer != null && module.fakeEntityId != 0,
                "the real controller captures the session and spawns its fake on a client tick");
        Object fake = module.fakePlayer.getObject(); int fakeId = module.fakeEntityId;
        check(Minecraft.theWorld().V(fakeId).getObject() == fake, "the fake is registered in the captured world");
        Minecraft.mouse.x = 10; Minecraft.mouse.y = 5;
        new EventPreRenderTick(.5f).fire();
        new EventPreEntityRendererMouseUpdate().fire();
        check(Math.abs(Minecraft.player.yaw - 41.5f) < .002f, "the real controller supplies camera rotation");
        new EventEntityRendererMouseUpdate(new fixture.DeltaTracker()).fire();
        check(Math.abs(Minecraft.player.yaw - 40f) < .002f && Math.abs(Minecraft.player.pitch - 15f) < .002f,
                "camera update restores the actual player's view even without a world-render phase");
        writes = Minecraft.player.writes;
        worker(() -> module.setEnabled(false, true));
        check(!module.isEnabled() && !module.isModernCameraActive() && Minecraft.player.writes == writes,
                "off-thread disable stops camera effects but defers game cleanup");
        worker(() -> module.setEnabled(true, true));
        module.completeDisable(); tick();
        check(module.isModernCameraActive() && module.fakeEntityId == fakeId && module.fakePlayer.getObject() == fake,
                "re-enable defeats stale cleanup and preserves the existing real controller session");

        ProfilesManager profiles = Vape.INSTANCE.getProfilesManager();
        Profile on = profile("On", true), off = profile("Off", false);
        profiles.getProfiles().add(on); profiles.getProfiles().add(off);
        worker(() -> profiles.setActiveProfile(on));
        check(module.isModernCameraActive() && module.fakePlayer.getObject() == fake,
                "on-profile application does not restart an existing session");
        writes = Minecraft.player.writes;
        worker(() -> profiles.setActiveProfile(off));
        check(!module.isEnabled() && Minecraft.player.writes == writes
                && !Vape.INSTANCE.mods.getEnabledNonHudModuleStates().has("Freecam"),
                "off-profile selection is immediately observable and does not write the player off-thread");
        worker(() -> profiles.setActiveProfile(on));
        tick();
        check(module.isModernCameraActive() && module.fakeEntityId == fakeId && module.fakePlayer.getObject() == fake,
                "rapid off/on profile changes retain one camera session and ghost");
        worker(() -> profiles.setActiveProfile(off));
        tick();
        check(!module.isEnabled() && module.fakePlayer == null && Minecraft.theWorld().V(fakeId).isNull()
                && ClientSettings.released == fakeId, "real controller cleanup removes its ghost on the client tick");
        check(Minecraft.player.lastWriteThread == Thread.currentThread(), "player restoration runs on the modeled game thread");

        module.setEnabled(true, true); tick();
        int oldId = module.fakeEntityId, removals = World.removals;
        Minecraft.world = new Object(); Minecraft.player = new EntityLivingBase.State(123, -20);
        Object replacement = new Object(); Minecraft.theWorld().replace(oldId, replacement);
        module.setEnabled(false, true); tick();
        check(!module.isEnabled() && Minecraft.player.writes == 0 && Minecraft.player.yaw == 123,
                "world replacement never receives old session rotation");
        check(Minecraft.theWorld().V(oldId).getObject() == replacement && World.removals == removals
                && ClientSettings.released == oldId, "world replacement retains its entity and releases the old ID");

        Minecraft.world = new Object(); Minecraft.player = new EntityLivingBase.State(40, 15);
        module.setEnabled(true, true); tick(); oldId = module.fakeEntityId;
        Minecraft.player = new EntityLivingBase.State(88, 9);
        tick();
        check(!module.isEnabled() && Minecraft.player.writes == 0 && Minecraft.player.yaw == 88,
                "a same-world respawn automatically disables without changing the new player");
        check(Minecraft.theWorld().V(oldId).isNull() && ClientSettings.released == oldId,
                "a same-world respawn removes only its own ghost");
        System.out.println("Freecam real module/controller/profile: " + checks + " assertions passed (game/GL doubles)");
    }
}
