package gg.vape.mapping;

import gg.vape.Vape;
import gg.vape.asm.helper.DescUtils;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import javassist.CtBehavior;

/** Optional 26.2 Sodium terrain hooks; no Sodium dependency is required. */
public final class FreecamSodiumMappingTask extends JavassistMappingTask {
    private static final String RENDERER = "net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer";
    private static final String MANAGER = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager";
    private static final String VIEWPORT = "net.caffeinemc.mods.sodium.client.render.viewport.Viewport";
    private static final String FOG = "net.caffeinemc.mods.sodium.client.util.FogParameters";
    private static final String MATRIX = "org.joml.Matrix4f";
    private final Method method;
    private final int kind;
    private static final int MODERN_RENDERER = 1, LEGACY_RENDERER = 2, LEGACY_DECISION = 3;

    private FreecamSodiumMappingTask(Method method, int kind) {
        super(method.getDeclaringClass());
        this.method = method;
        this.kind = kind;
    }

    /** Only register known shapes; an absent or changed Sodium is optional. */
    public static void register(List<MappingTask> tasks, Class<?> camera) {
        if (tasks == null || camera == null || camera.getClassLoader() == null) return;
        try {
            ClassLoader loader = camera.getClassLoader();
            Class<?> renderer = Class.forName(RENDERER, false, loader);
            Class<?> manager = Class.forName(MANAGER, false, loader);
            int layout = layout(renderer, manager, camera);
            if (layout == 0) {
                Vape.debugLog("Freecam Sodium terrain: unsupported renderer layout; no Sodium-specific hook installed");
                return;
            }
            Method setup = findSetup(renderer, camera);
            tasks.add(new FreecamSodiumMappingTask(setup, layout == 1 ? MODERN_RENDERER : LEGACY_RENDERER));
            if (layout == 2) tasks.add(new FreecamSodiumMappingTask(findLegacyDecision(manager, camera), LEGACY_DECISION));
            Vape.debugLog("Freecam Sodium terrain: registered " + (layout == 1 ? "snapshot" : "legacy-decision") + " mapping tasks");
        } catch (ClassNotFoundException absent) {
            // Vanilla or a renderer with a different package: leave it alone.
        } catch (Throwable failure) {
            // A mod's optional types may be absent or incompatible. Do not
            // prevent other Minecraft mapping tasks from being installed.
            Vape.debugLog("Freecam Sodium terrain: could not inspect optional renderer (" + failure.getClass().getSimpleName() + ")");
        }
    }

    /** 1 = smartCull snapshot, 2 = legacy spectator/decision, 0 = unknown. */
    static int layout(Class<?> renderer, Class<?> manager, Class<?> camera) {
        if (renderer == null || manager == null || camera == null || findSetup(renderer, camera) == null
                || findSchedule(renderer) == null) return 0;
        boolean modern = findPrepare(manager, camera, false) != null;
        boolean legacy = findPrepare(manager, camera, true) != null && findLegacyDecision(manager, camera) != null;
        if (modern == legacy) return 0; // refuse ambiguous or unknown layouts
        return modern ? 1 : 2;
    }

    private static boolean named(Class<?> type, String name) {
        return type != null && name.equals(type.getName());
    }

    static Method findSetup(Class<?> renderer, Class<?> camera) {
        Method found = null;
        for (Method method : renderer.getDeclaredMethods()) {
            Class<?>[] p = method.getParameterTypes();
            if (!method.getName().equals("setupTerrain") || method.getReturnType() != Void.TYPE
                    || Modifier.isStatic(method.getModifiers()) || !Modifier.isPublic(method.getModifiers())
                    || p.length != 6 || p[0] != camera || !named(p[1], VIEWPORT) || !named(p[2], FOG)
                    || p[3] != Boolean.TYPE || p[4] != Boolean.TYPE || !named(p[5], MATRIX)) continue;
            if (found != null) return null;
            found = method;
        }
        return found;
    }

    private static Method findSchedule(Class<?> renderer) {
        try {
            Method method = renderer.getDeclaredMethod("scheduleTerrainUpdate");
            return method.getReturnType() == Void.TYPE && !Modifier.isStatic(method.getModifiers())
                    && Modifier.isPublic(method.getModifiers()) ? method : null;
        } catch (NoSuchMethodException absent) {
            return null;
        }
    }

    private static Method findPrepare(Class<?> manager, Class<?> camera, boolean legacy) {
        Method found = null;
        for (Method method : manager.getDeclaredMethods()) {
            Class<?>[] p = method.getParameterTypes();
            int offset = legacy ? 1 : 0;
            if (!method.getName().equals("prepareRenderTrees") || method.getReturnType() != Void.TYPE
                    || Modifier.isStatic(method.getModifiers()) || !Modifier.isPublic(method.getModifiers())
                    || p.length != 3 + offset || (legacy && p[0] != camera)
                    || !named(p[offset], VIEWPORT) || !named(p[offset + 1], FOG)
                    || p[offset + 2] != Boolean.TYPE) continue;
            if (found != null) return null;
            found = method;
        }
        return found;
    }

    static Method findLegacyDecision(Class<?> manager, Class<?> camera) {
        try {
            Method method = manager.getDeclaredMethod("shouldUseOcclusionCulling", camera, Boolean.TYPE);
            return method.getReturnType() == Boolean.TYPE && !Modifier.isStatic(method.getModifiers()) ? method : null;
        } catch (NoSuchMethodException absent) {
            return null;
        }
    }

    @Override public void transform() {
        try {
            String descriptor = DescUtils.getMethodDescriptor(false, this.method.getReturnType(), this.method.getParameterTypes());
            CtBehavior behavior = this.x().getMethod(this.method.getName(), descriptor);
            if (this.kind == LEGACY_DECISION) FreecamTerrainInjection.injectSodiumLegacyCull(behavior);
            else FreecamTerrainInjection.injectSodiumRenderer(behavior, this.kind == LEGACY_RENDERER);
        } catch (Exception failure) {
            throw new IllegalStateException("Could not install Freecam Sodium terrain hook", failure);
        }
    }
}
