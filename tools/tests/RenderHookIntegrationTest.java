import fixture.DeltaTracker;
import fixture.GameRenderer;
import fixture.Probe;
import gg.vape.Vape;
import gg.vape.event.EventBus;
import gg.vape.event.EventHandler;
import gg.vape.event.EventListener;
import gg.vape.event.impl.*;
import gg.vape.mapping.EntityRendererEventMappingTask;
import gg.vape.mapping.MappedClasses;
import gg.vape.mapping.MappingMethod;
import gg.vape.mapping.RenderTickEventMappingTask;
import gg.vape.module.render.Freecam;
import gg.vape.module.render.freecam.FreecamModernController;
import gg.vape.module.render.hud.FreeLookHudModule;
import gg.vape.runtime.ClassBytecodeCache;
import gg.vape.unmap.ModeSelection;
import gg.vape.wrapper.impl.Minecraft;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

/** The actual transformers, event bus and both camera handlers with a fake renderer. */
public final class RenderHookIntegrationTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message + " trace=" + Probe.trace);
        checks++;
    }
    private static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < .002f, message + ": " + actual + " != " + expected);
    }
    private static ModeSelection option(FreeLookHudModule module, String name) throws Exception {
        Field field = FreeLookHudModule.class.getDeclaredField(name);
        field.setAccessible(true);
        return (ModeSelection)field.get(module);
    }
    private static final class ChildLoader extends ClassLoader {
        private final byte[] renderer;
        ChildLoader(byte[] renderer) { super(RenderHookIntegrationTest.class.getClassLoader()); this.renderer = renderer; }
        @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals("fixture.GameRenderer")) return super.loadClass(name, resolve);
            Class<?> result = findLoadedClass(name);
            if (result == null) result = defineClass(name, renderer, 0, renderer.length);
            if (resolve) resolveClass(result);
            return result;
        }
    }
    public static final class Recorder implements EventListener {
        @EventHandler public void preRender(EventPreRenderTick event) { Probe.trace.add("pre-render"); }
        @EventHandler public void preCamera(EventPreEntityRendererMouseUpdate event) { Probe.trace.add("pre-camera"); }
        @EventHandler public void postCamera(EventEntityRendererMouseUpdate event) { Probe.trace.add("post-camera"); }
        @EventHandler public void postLevel(EventPostEntityRendererMouseUpdate event) { Probe.trace.add("post-level"); }
    }
    private static void run(Method update, Object renderer, DeltaTracker delta) throws Exception {
        update.invoke(renderer, delta);
    }

    public static void main(String[] args) throws Exception {
        // PrimaryMappingTaskSet applies the Javassist renderer task before the
        // ASM render-tick task, each reading the prior task's committed bytes.
        MappedClasses.FW = GameRenderer.class;
        MappedClasses.uy = DeltaTracker.class;
        MappingMethod updateMapping = new MappingMethod(GameRenderer.class, "update", "(Lfixture/DeltaTracker;)V");
        Vape.INSTANCE.mappings.RY.J = updateMapping;
        Vape.INSTANCE.mappings.RY.C = updateMapping;
        Vape.INSTANCE.mappings.RY.a = new MappingMethod(GameRenderer.class, "renderLevel", "(Lfixture/DeltaTracker;)V");
        EntityRendererEventMappingTask javaTask = new EntityRendererEventMappingTask();
        javaTask.prepare(); javaTask.transform(); javaTask.serialize();
        check(javaTask.commit() == 0 && javaTask.isApplied(), "Javassist renderer task commits");
        RenderTickEventMappingTask asmTask = new RenderTickEventMappingTask();
        asmTask.prepare(); asmTask.transform(); asmTask.serialize();
        check(asmTask.commit() == 0 && asmTask.isApplied(), "ASM tick task commits on top of Javassist");
        byte[] transformed = ClassBytecodeCache.getClassBytecode(GameRenderer.class, true);
        Class<?> rendererType = new ChildLoader(transformed).loadClass("fixture.GameRenderer");
        Object renderer = rendererType.newInstance();
        Method update = rendererType.getMethod("update", DeltaTracker.class);
        Method level = rendererType.getMethod("renderLevel", DeltaTracker.class);
        DeltaTracker delta = new DeltaTracker();

        EventBus.getInstance().registerListener(new Recorder());
        Minecraft.settings.perspective = 2;
        FreeLookHudModule look = new FreeLookHudModule();
        look.setEnabled(true);
        look.activationMode.setValue(option(look, "toggleMode"));
        look.onBindActivated();
        check(Minecraft.pendingTasks() == 1 && !FreeLookHudModule.isActive(), "uncaptured input queues the activation");
        run(update, renderer, delta);
        check(FreeLookHudModule.isActive() && Minecraft.settings.perspective == 1, "injected pre-render drains activation and starts Freelook");
        check(Probe.trace.equals(Arrays.asList("pre-render", "pre-camera", "body", "post-camera")),
                "real transforms dispatch render and camera events in order");
        near(Minecraft.player.yaw, 40, "local player is restored after camera setup");
        Probe.trace.clear(); Probe.samples.clear();
        Minecraft.mouse.x += 10;
        run(update, renderer, delta);
        near(Probe.samples.get(0), 41.5f, "vanilla camera body receives Freelook's moved angle");
        near(Minecraft.player.yaw, 40, "camera hook restores player before later extraction");

        Probe.trace.clear(); Probe.samples.clear(); Probe.nested = true;
        run(update, renderer, delta);
        check(Probe.samples.size() == 2, "nested renderer executes inside the transformed outer frame");
        near(Probe.samples.get(1), -80, "nested camera keeps its own player orientation");
        near(Probe.nestedAfter, -80, "nested completion does not restore over the offscreen view");
        check(Probe.tasksDuringNested == 1 && Minecraft.pendingTasks() == 1,
                "a task queued in the nested pass is deferred");
        near(Minecraft.player.yaw, 40, "outer completion still restores the player");
        Probe.trace.clear();
        run(update, renderer, delta);
        check(!Probe.trace.isEmpty() && Probe.trace.get(0).equals("queued"), "deferred task runs before the next regular frame's handlers");
        Probe.trace.clear(); level.invoke(renderer, delta);
        check(Probe.trace.equals(Arrays.asList("level", "post-level")), "renderLevel retains its post-camera restoration callback");

        // Both real camera handlers now receive the same injected events.
        Freecam freecam = Vape.INSTANCE.mods.freecam;
        freecam.setEnabled(true);
        FreecamModernController controller = new FreecamModernController(freecam);
        controller.onEnable();
        // Enabling may happen off-thread; the controller captures game state on
        // its first client tick, before render events can move the camera.
        controller.onTick(new EventPreTick());
        EventBus.getInstance().registerListener(controller);
        Probe.trace.clear(); Probe.samples.clear(); Minecraft.mouse.x += 20;
        run(update, renderer, delta);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "Freecam takes precedence and Freelook restores its perspective");
        near(Probe.samples.get(0), 43, "Freecam alone supplies the camera orientation");
        near(Minecraft.player.yaw, 40, "Freecam restores the player's yaw after the shared camera hook");
        check(Minecraft.camera.writes == 1 && Minecraft.camera.frustumWrites == 1,
                "Freecam moves camera and prepared frustum exactly once");
        near((float)Minecraft.camera.frustum.y, 5.5f, "frustum follows the captured Freecam eye height");
        Probe.trace.clear(); Probe.samples.clear(); Probe.nested = true;
        int oldWrites = Minecraft.camera.writes, oldFrustumWrites = Minecraft.camera.frustumWrites;
        run(update, renderer, delta);
        near(Probe.samples.get(1), -80, "nested rendering is isolated from Freecam too");
        near(Probe.nestedAfter, -80, "Freecam does not restore a nested offscreen player");
        check(Minecraft.camera.writes == oldWrites + 1 && Minecraft.camera.frustumWrites == oldFrustumWrites + 1,
                "nested pass does not move Freecam camera or frustum");
        check(Minecraft.pendingTasks() == 1, "nested Freecam frame defers queued work");
        look.onBindActivated();
        run(update, renderer, delta);
        check(!FreeLookHudModule.isActive(), "Freelook cannot start while Freecam is enabled");
        EventBus.getInstance().unregisterListener(controller);
        controller.onDisable(); freecam.setEnabled(false);
        look.onBindActivated(); run(update, renderer, delta);
        check(FreeLookHudModule.isActive(), "Freelook can start again after Freecam stops");
        new ProfileChangeEvent(null, new gg.vape.config.Profile()).fire();
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "real profile-change event dispatch applies cleanup");
        look.onBindActivated(); run(update, renderer, delta);
        check(FreeLookHudModule.isActive(), "Freelook restarts after a profile change");
        // Repeat with the controllers in the opposite listener-registration order.
        EventBus.getInstance().unregisterListener(look);
        freecam.setEnabled(true); controller.onEnable();
        controller.onTick(new EventPreTick());
        EventBus.getInstance().registerListener(controller);
        EventBus.getInstance().registerListener(look);
        Probe.samples.clear(); run(update, renderer, delta);
        check(!FreeLookHudModule.isActive() && Minecraft.settings.perspective == 2,
                "Freecam wins even when registered before Freelook");
        near(Minecraft.player.yaw, 40, "opposite listener order still restores player orientation");
        EventBus.getInstance().unregisterListener(controller);
        controller.onDisable(); freecam.setEnabled(false);
        look.setEnabled(false);
        System.out.println("Render hook integration: " + checks + " transformed-bytecode/event-bus assertions passed (synthetic renderer)");
    }
}
