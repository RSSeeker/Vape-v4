import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.vape.Vape;
import gg.vape.config.Profile;
import gg.vape.event.impl.EventEntityRendererMouseUpdate;
import gg.vape.event.impl.EventPostTick;
import gg.vape.event.impl.EventPreEntityRendererMouseUpdate;
import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.input.BindActivationMode;
import gg.vape.input.KeyboardInput;
import gg.vape.input.MouseInput;
import gg.vape.manager.client.ProfilesManager;
import gg.vape.module.Mod;
import gg.vape.module.render.hud.FreeLookHudModule;
import gg.vape.unmap.ModeSelection;
import gg.vape.wrapper.impl.Minecraft;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

/** Real input states, binds, module, values, profile manager and event bus; game/UI are doubles. */
public final class FreeLookInputProfileTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }
    private static ModeSelection option(FreeLookHudModule module, String name) throws Exception {
        Field field = FreeLookHudModule.class.getDeclaredField(name);
        field.setAccessible(true);
        return (ModeSelection)field.get(module);
    }
    private static void frame() {
        new EventPreRenderTick(.5f).fire();
        new EventPreEntityRendererMouseUpdate().fire();
        new EventEntityRendererMouseUpdate(new fixture.DeltaTracker()).fire();
    }
    private static void tick() { new EventPostTick().fire(); }
    private static void key(int code, boolean down) { KeyboardInput.getState().setKeyState(code, down); }
    private static void mouse(int button, boolean down) { MouseInput.getState().setButtonState(button, down); }
    private static void worker(Runnable task) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        Thread thread = new Thread(() -> { try { task.run(); } catch (Throwable t) { failure.set(t); } }, "input/profile worker");
        thread.setDaemon(true); thread.start(); thread.join(3000);
        check(!thread.isAlive(), "input/profile work finishes without deadlock");
        if (failure.get() != null) throw new AssertionError("worker failed", failure.get());
    }
    private static Profile profile(String name, int key, String mode) {
        Profile result = new Profile(name, "4.21");
        JsonObject data = new JsonParser().parse("{\"modules\":[{\"name\":\"Freelook\",\"keybinds_2\":[" + key
                + "],\"bind_mode\":\"HELD\",\"values\":[{\"id\":\"Activate Freelook\",\"value\":\"" + mode
                + "\"}]}],\"enabled\":{},\"legit_enabled\":{\"Freelook\":true}}").getAsJsonObject();
        result.updateData(data);
        return result;
    }
    public static void main(String[] args) throws Exception {
        Minecraft.settings.perspective = 2;
        Minecraft.markGameThread();
        FreeLookHudModule look = new FreeLookHudModule();
        Vape.INSTANCE.mods.top.add(look);
        Mod combat = new Mod("Blocked combat", 0, gg.vape.module.Category.COMBAT);
        combat.setEnabled(true);
        check(!combat.isEnabled(), "combat GUI/bind activation is blocked");
        combat.setEnabled(true, true);
        check(!combat.isEnabled(), "profile visibility bypass cannot enable combat");
        Mod flagged = new Mod("Flagged automation") {
            @Override public boolean isBlatantMod() { return true; }
        };
        flagged.setEnabled(true, true);
        check(!flagged.isEnabled(), "flagged movement/automation cannot enable");
        check(!look.isRestrictedForConservativeBuild(), "local Freelook is not labeled combat automation");
        ProfilesManager profiles = Vape.INSTANCE.getProfilesManager();
        Profile hold = profile("Hold profile", 70, "Hold");
        Profile toggle = profile("Toggle profile", 71, "Toggle");
        Vape.INSTANCE.mods.top.add(combat);
        hold.getEnabledModuleStates().addProperty("Blocked combat", true);
        profiles.getProfiles().add(hold); profiles.getProfiles().add(toggle);
        profiles.setActiveProfile(hold);
        check(!combat.isEnabled(), "saved profile cannot restore a prohibited combat module");
        check(look.isEnabled() && look.getBind().getBoundInputs().equals(Arrays.asList(70)),
                "profile loads the original HUD module state and keyboard bind");
        check(!look.getBind().supportsActivationMode() && look.getBind().getActivationMode() == BindActivationMode.TOGGLE,
                "legacy generic HELD is ignored for Freelook's own Hold/Toggle modes");
        look.getBind().setActivationMode(BindActivationMode.HELD);
        check(look.getBind().getActivationMode() == BindActivationMode.TOGGLE, "generic HELD cannot be selected for Freelook");
        Mod ordinary = new Mod("Ordinary"); ordinary.getBind().setActivationMode(BindActivationMode.HELD);
        check(ordinary.getBind().supportsActivationMode() && ordinary.getBind().getActivationMode() == BindActivationMode.HELD,
                "other module binds retain generic HELD behavior");

        key(70, true); tick(); frame();
        check(FreeLookHudModule.isActive() && look.isEnabled() && Minecraft.settings.perspective == 1,
                "keyboard Hold starts via production key-state and event dispatch");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = false;
        key(70, false); tick(); frame();
        check(!KeyboardInput.isKeyDown(70) && !FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "a keyboard release swallowed by the overlay still ends Hold");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true;
        key(70, true); tick(); frame();
        check(FreeLookHudModule.isActive(), "Hold starts again after overlay closes");
        int before = Minecraft.player.writes;
        worker(() -> profiles.reloadActiveProfile(hold));
        check(Minecraft.player.writes == before && Minecraft.pendingTasks() > 0 && Minecraft.settings.perspective == 1,
                "same-mode profile reload defers camera writes from the worker");
        frame();
        check(!FreeLookHudModule.isActive() && look.isEnabled() && Minecraft.settings.perspective == 2,
                "same-mode reload ends the old session even when the HUD stays enabled");
        key(70, false); tick();

        profiles.setActiveProfile(toggle);
        check(look.isEnabled() && look.getBind().getBoundInputs().equals(Arrays.asList(71))
                && look.activationMode.getValue() == option(look, "toggleMode"), "profile switches to the real Toggle value and new bind");
        worker(() -> key(71, true));
        check(Minecraft.pendingTasks() > 0 && !FreeLookHudModule.isActive(), "off-thread keyboard press queues Toggle");
        worker(() -> profiles.reloadActiveProfile(toggle));
        frame();
        check(!FreeLookHudModule.isActive(), "profile reload invalidates stale queued Toggle work");
        key(71, false); key(71, true); frame();
        check(FreeLookHudModule.isActive(), "keyboard Toggle starts after profile reload");
        key(71, false); tick(); frame();
        check(FreeLookHudModule.isActive(), "keyboard release does not end Toggle");
        key(71, true); frame(); key(71, false);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2, "second keyboard press ends Toggle");

        look.getBind().setBoundInputs(Arrays.asList(70, -98));
        key(70, true); frame();
        check(!FreeLookHudModule.isActive(), "multi-bind waits for all inputs");
        mouse(2, true); frame();
        check(FreeLookHudModule.isActive(), "mouse press completes a keyboard/mouse Toggle chord");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = false;
        mouse(2, false); tick(); frame();
        check(!MouseInput.isButtonDown(2) && FreeLookHudModule.isActive(), "overlay mouse release updates state without ending Toggle");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true;
        frame(); mouse(2, true); frame(); mouse(2, false); key(70, false);
        check(!FreeLookHudModule.isActive(), "mouse chord toggles off after overlay closes");

        look.activationMode.setValue(option(look, "holdMode"));
        key(70, true); mouse(2, true); tick(); frame();
        check(FreeLookHudModule.isActive(), "mouse and keyboard chord starts Hold");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = false;
        mouse(2, false); tick(); frame();
        check(!FreeLookHudModule.isActive() && look.isEnabled() && Minecraft.settings.perspective == 2,
                "mouse release swallowed by overlay ends Hold without disabling its HUD module");
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true; key(70, false);

        // Mouse profile binds are handled before module binds and consume the press.
        look.activationMode.setValue(option(look, "toggleMode"));
        look.getBind().setBoundInputs(Arrays.asList(-99));
        hold.getBoundInputs().add(-99);
        mouse(1, true); frame(); mouse(1, false);
        check(profiles.getActiveProfileOrNull() == hold && !FreeLookHudModule.isActive(),
                "profile mouse bind takes precedence over the module bind");
        check(look.getBind().getBoundInputs().equals(Arrays.asList(70)), "profile switch restores its own Freelook bind");
        look.setEnabled(false);
        System.out.println("Freelook input/profile integration: " + checks + " assertions passed (game/UI doubles)");
    }
}
