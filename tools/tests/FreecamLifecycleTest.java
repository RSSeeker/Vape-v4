import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.vape.Vape;
import gg.vape.config.ClientSettings;
import gg.vape.config.Profile;
import gg.vape.event.impl.EventPreTick;
import gg.vape.manager.client.ProfilesManager;
import gg.vape.module.render.Freecam;
import gg.vape.module.render.freecam.FreecamModernController;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.World;
import java.lang.reflect.Field;

/** Real Freecam/Mod/profile logic, with game and controller doubles. */
public final class FreecamLifecycleTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }
    private static Object controller(Freecam module) throws Exception {
        Field field = Freecam.class.getDeclaredField("controller");
        field.setAccessible(true);
        return field.get(module);
    }
    private static void tick() { new EventPreTick().fire(); }
    private static Profile profile(String name, boolean enabled) {
        Profile profile = new Profile(name, "4.21");
        JsonObject data = new JsonParser().parse("{\"enabled\":{\"Freecam\":" + enabled
                + "},\"legit_enabled\":{},\"modules\":[]}").getAsJsonObject();
        profile.updateData(data);
        return profile;
    }
    private static Freecam startLegacy() {
        ForgeVersion.version = 1;
        Freecam module = new Freecam();
        module.setEnabled(true, true);
        tick();
        check(module.isEnabled() && module.isLegacyContextCurrent() && module.fakePlayer != null
                && module.fakeEntityId != 0, "legacy tick captures its player and spawns a ghost");
        return module;
    }
    public static void main(String[] args) throws Exception {
        ForgeVersion.version = 110;
        Minecraft.markGameThread();
        Freecam module = Vape.INSTANCE.mods.freecam;
        Vape.INSTANCE.mods.top.add(module);
        FreecamModernController modern = (FreecamModernController)controller(module);
        check(!module.isEnabled(), "Freecam begins disabled");
        module.setEnabled(true, true);
        check(module.isEnabled() && modern.starts == 1 && !module.isModernCameraActive(),
                "enable registers one controller without activating its camera before a tick");
        tick();
        check(module.isModernCameraActive(), "the controller activates on the modeled client tick");
        module.setEnabled(false, true);
        check(!module.isEnabled() && !module.k() && !module.getBind().isActive() && module.disableRequested,
                "requested disable is immediately visible to UI and binds");
        check(!Vape.INSTANCE.mods.getEnabledNonHudModuleStates().has("Freecam"),
                "a profile snapshot does not save the pending-disable module as enabled");
        module.setEnabled(true, true);
        check(module.isEnabled() && !module.disableRequested && modern.starts == 1 && modern.stops == 0,
                "re-enable before cleanup cancels the request without restarting the controller");
        module.completeDisable();
        check(module.isEnabled() && modern.stops == 0, "a stale cleanup call cannot disable a re-enabled session");
        module.toggle();
        check(!module.isEnabled(), "toggle uses the requested state rather than Mod's underlying flag");
        module.toggle();
        check(module.isEnabled() && modern.starts == 1, "a second toggle cancels the pending disable");
        module.setEnabled(false, true);
        module.setVisibility(false);
        module.setEnabled(true, false);
        check(!module.isEnabled() && module.disableRequested, "a hidden module cannot cancel its disable without bypass");
        module.setVisibility(true);
        module.setEnabled(true, false);
        check(module.isEnabled() && modern.starts == 1, "visible re-enable retains the running session");
        int releases = module.rotationClaim.releases;
        module.setEnabled(false, true);
        tick();
        check(!module.isEnabled() && !module.disableRequested && modern.stops == 1
                && module.rotationClaim.releases == releases + 1, "client tick completes cleanup once and releases the claim");
        module.completeDisable(); tick();
        check(modern.stops == 1 && module.rotationClaim.releases == releases + 1,
                "duplicate cleanup and later ticks do not disable twice");

        ProfilesManager profiles = Vape.INSTANCE.getProfilesManager();
        Profile on = profile("Freecam on", true), off = profile("Freecam off", false);
        profiles.getProfiles().add(on); profiles.getProfiles().add(off);
        profiles.setActiveProfile(on);
        check(module.isEnabled(), "real profile application enables Freecam");
        tick();
        int profileStarts = modern.starts;
        profiles.setActiveProfile(off);
        check(!module.isEnabled() && module.disableRequested, "switching to an off profile takes effect before a tick");
        check(!Vape.INSTANCE.mods.getEnabledNonHudModuleStates().has("Freecam"),
                "the off profile captures the requested state");
        profiles.setActiveProfile(on);
        check(module.isEnabled() && !module.disableRequested && modern.starts == profileStarts,
                "switching back before cleanup retains the existing controller");
        tick();
        check(module.isModernCameraActive(), "the old pending disable cannot shut down the restored profile");
        profiles.setActiveProfile(off); tick();
        check(!module.isEnabled() && !module.disableRequested, "the off profile eventually performs real module cleanup");

        Minecraft.world = new Object(); Minecraft.player = new EntityLivingBase.State(40, 15);
        Freecam legacy = startLegacy();
        int oldId = legacy.fakeEntityId;
        Object replacement = new Object();
        Minecraft.theWorld().replace(oldId, replacement);
        int oldRemovals = World.removals;
        legacy.setEnabled(false, true); tick();
        check(Minecraft.player.writes > 0, "legacy disable restores the original player in its captured context");
        check(Minecraft.theWorld().V(oldId).getObject() == replacement && World.removals == oldRemovals,
                "cleanup does not remove a different entity that reused the ghost ID");
        check(ClientSettings.released == oldId && legacy.fakePlayer == null, "legacy reservation is released after ID reuse");

        Minecraft.world = new Object(); Minecraft.player = new EntityLivingBase.State(40, 15);
        legacy = startLegacy(); oldId = legacy.fakeEntityId;
        Minecraft.world = new Object(); Minecraft.player = new EntityLivingBase.State(99, -20);
        replacement = new Object(); Minecraft.theWorld().replace(oldId, replacement);
        oldRemovals = World.removals;
        legacy.setEnabled(false, true); tick();
        check(Minecraft.player.writes == 0 && Minecraft.player.yaw == 99,
                "legacy cleanup does not restore an old player into a replacement world");
        check(Minecraft.theWorld().V(oldId).getObject() == replacement && World.removals == oldRemovals
                && ClientSettings.released == oldId, "old-world cleanup releases the ID without touching the new world");

        Minecraft.world = new Object(); Minecraft.player = new EntityLivingBase.State(40, 15);
        legacy = startLegacy(); oldId = legacy.fakeEntityId;
        Minecraft.player = new EntityLivingBase.State(75, 25);
        legacy.setEnabled(false, true); tick();
        check(Minecraft.player.writes == 0 && Minecraft.player.yaw == 75,
                "same-world respawn never applies the old fake to the new player");
        check(Minecraft.theWorld().V(oldId).isNull() && ClientSettings.released == oldId,
                "same-world respawn still removes its own ghost and releases the ID");
        System.out.println("Freecam module/profile lifecycle: " + checks + " assertions passed (game/controller doubles)");
    }
}
