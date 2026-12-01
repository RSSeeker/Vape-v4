package gg.vape.mapping;

import gg.vape.Vape;
import gg.vape.module.render.Freecam;
import gg.vape.module.render.camera.FreecamTerrainHooks;
import gg.vape.render.OffscreenRenderContext;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import javassist.ClassPath;
import javassist.ClassPool;
import javassist.CtClass;

/** Exercises the real callbacks and rewritten bytecode with synthetic game classes. */
public final class FreecamTerrainInjectionTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    /** Models Windows resolving render/freecam.class to the sibling Freecam.class. */
    private static final class CaseCollisionPath implements ClassPath {
        private int probes;
        @Override public InputStream openClassfile(String name) {
            if (!"gg.vape.module.render.freecam".equals(name)) return null;
            ++this.probes;
            return FreecamTerrainInjectionTest.class.getClassLoader()
                    .getResourceAsStream("gg/vape/module/render/Freecam.class");
        }
        @Override public URL find(String name) {
            if (!"gg.vape.module.render.freecam".equals(name)) return null;
            ++this.probes;
            return FreecamTerrainInjectionTest.class.getClassLoader()
                    .getResource("gg/vape/module/render/Freecam.class");
        }
    }

    private static final class PatchedLoader extends ClassLoader {
        private final Map<String, byte[]> classes;
        PatchedLoader(Map<String, byte[]> classes) {
            super(FreecamTerrainInjectionTest.class.getClassLoader());
            this.classes = classes;
        }
        @Override protected synchronized Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            byte[] bytes = this.classes.get(name);
            if (bytes == null) return super.loadClass(name, resolve);
            Class<?> result = findLoadedClass(name);
            if (result == null) result = defineClass(name, bytes, 0, bytes.length);
            if (resolve) resolveClass(result);
            return result;
        }
    }

    public static void main(String[] args) throws Exception {
        Class<?> camera = Class.forName("fixture.Camera"), frustum = Class.forName("fixture.Frustum");
        for (String name : new String[]{"fixture.LayoutGraph", "fixture.FabricGraph", "fixture.VanillaGraph"}) {
            Class<?> graph = Class.forName(name);
            check(FreecamTerrainGraphMappingTask.graphUpdate(graph, camera, frustum) != null,
                    name + " selects the five-argument graph update");
            check(FreecamTerrainGraphMappingTask.graphInvalidate(graph) != null,
                    name + " selects the mapped invalidate method");
        }
        check(FreecamTerrainGraphMappingTask.graphUpdate(Class.forName("fixture.AmbiguousGraph"), camera, frustum) == null,
                "ambiguous graph layouts are rejected rather than guessed");
        Class<?> sodiumRenderer = Class.forName("fixture.SodiumRenderer");
        Class<?> modernManager = Class.forName("fixture.SodiumModernManager");
        Class<?> legacyManager = Class.forName("fixture.SodiumLegacyManager");
        check(FreecamSodiumMappingTask.layout(sodiumRenderer, modernManager, camera) == 1,
                "Sodium snapshot layout is selected by its exact method shapes");
        check(FreecamSodiumMappingTask.layout(sodiumRenderer, legacyManager, camera) == 2,
                "Sodium 0.9.0 spectator/decision layout is selected separately");
        check(FreecamSodiumMappingTask.layout(sodiumRenderer, Class.forName("fixture.SodiumAmbiguousManager"), camera) == 0,
                "ambiguous Sodium layouts are not guessed");
        check(FreecamSodiumMappingTask.layout(sodiumRenderer, Object.class, camera) == 0,
                "unknown Sodium layouts are ignored");

        CaseCollisionPath collision = new CaseCollisionPath();
        ClassPool collisionPool = new ClassPool(false);
        collisionPool.insertClassPath(collision);
        boolean rejected = false;
        try {
            collisionPool.get("gg.vape.module.render.freecam").getDeclaredMethods();
        } catch (RuntimeException expected) {
            rejected = expected.getMessage() != null && expected.getMessage().contains("Freecam found");
        }
        check(rejected && collision.probes > 0, "the fixture models Windows' Freecam/freecam collision");
        ClassPool pool = ClassPool.getDefault();
        CaseCollisionPath guard = new CaseCollisionPath();
        pool.insertClassPath(guard);
        CtClass graphCode = pool.get("fixture.Graph");
        FreecamTerrainInjection.injectGraph(graphCode.getDeclaredMethod("update"), "invalidate");
        CtClass asyncGraphCode = pool.get("fixture.AsyncGraph");
        FreecamTerrainInjection.injectGraph(asyncGraphCode.getDeclaredMethod("update"), "invalidate");
        CtClass cameraCode = pool.get("fixture.Camera");
        FreecamTerrainInjection.injectCameraState(cameraCode.getDeclaredMethod("extractRenderState"));
        CtClass rendererCode = pool.get("fixture.GameRenderer");
        check(FreecamTerrainInjection.injectOptions(rendererCode.getDeclaredMethod("extractOptions")) == 1,
                "exactly one options snapshot write is patched");
        CtClass sodiumCode = pool.get("fixture.SodiumRenderer");
        FreecamTerrainInjection.injectSodiumRenderer(sodiumCode.getDeclaredMethod("setupTerrain"), false);
        CtClass sodiumLegacyCode = pool.get("fixture.SodiumLegacyRenderer");
        FreecamTerrainInjection.injectSodiumRenderer(sodiumLegacyCode.getDeclaredMethod("setupTerrain"), true);
        CtClass sodiumManagerCode = pool.get("fixture.SodiumLegacyManager");
        FreecamTerrainInjection.injectSodiumLegacyCull(sodiumManagerCode.getDeclaredMethod("shouldUseOcclusionCulling"));
        check(guard.probes == 0, "injected callback resolution avoids the colliding package on Windows");
        Map<String, byte[]> patched = new HashMap<String, byte[]>();
        patched.put("fixture.Graph", graphCode.toBytecode());
        patched.put("fixture.AsyncGraph", asyncGraphCode.toBytecode());
        patched.put("fixture.Camera", cameraCode.toBytecode());
        patched.put("fixture.GameRenderer", rendererCode.toBytecode());
        patched.put("fixture.SodiumRenderer", sodiumCode.toBytecode());
        patched.put("fixture.SodiumLegacyRenderer", sodiumLegacyCode.toBytecode());
        patched.put("fixture.SodiumLegacyManager", sodiumManagerCode.toBytecode());
        PatchedLoader loader = new PatchedLoader(patched);

        Freecam freecam = Vape.INSTANCE.mods.freecam;
        Class<?> graphClass = loader.loadClass("fixture.Graph");
        Object graph = graphClass.newInstance();
        Method update = graphClass.getMethod("update", Boolean.TYPE);
        Field lastCull = graphClass.getField("lastCull"), invalidations = graphClass.getField("invalidations");
        update.invoke(graph, true);
        check(lastCull.getBoolean(graph) && invalidations.getInt(graph) == 0, "inactive Freecam leaves graph culling alone");
        freecam.ready = true; update.invoke(graph, true);
        check(!lastCull.getBoolean(graph) && invalidations.getInt(graph) == 1, "active Freecam disables smart culling and rebuilds the graph");
        update.invoke(graph, true);
        check(!lastCull.getBoolean(graph) && invalidations.getInt(graph) == 1, "unchanged culling does not repeatedly rebuild the graph");
        OffscreenRenderContext.offscreen = true; update.invoke(graph, true);
        check(lastCull.getBoolean(graph) && invalidations.getInt(graph) == 2, "offscreen passes preserve and rebuild their original culling mode");
        OffscreenRenderContext.offscreen = false; update.invoke(graph, true);
        check(!lastCull.getBoolean(graph) && invalidations.getInt(graph) == 3, "the main pass rebuilds after an offscreen pass used the same graph");
        freecam.ready = false; update.invoke(graph, true);
        check(lastCull.getBoolean(graph) && invalidations.getInt(graph) == 4, "disabling Freecam restores and rebuilds normal culling");
        update.invoke(graph, false);
        check(!lastCull.getBoolean(graph) && invalidations.getInt(graph) == 5, "the game's own culling change also invalidates");
        Object fresh = graphClass.newInstance(); freecam.ready = true; update.invoke(fresh, true);
        check(!lastCull.getBoolean(fresh) && invalidations.getInt(fresh) == 1, "a new graph is rebuilt if Freecam is already active");

        // Model the vanilla graph's in-flight asynchronous rebuild: invalidation
        // remains pending until the old worker has completed, then the next
        // update must schedule a rebuild with the new mode.
        Class<?> asyncType = loader.loadClass("fixture.AsyncGraph");
        Object async = asyncType.newInstance();
        Method asyncUpdate = asyncType.getMethod("update", Boolean.TYPE), complete = asyncType.getMethod("complete");
        Field scheduled = asyncType.getField("scheduled"), jobCull = asyncType.getField("jobCull"), graphCull = asyncType.getField("graphCull");
        freecam.ready = false; asyncUpdate.invoke(async, true);
        check(jobCull.getBoolean(async), "initial worker is built with vanilla culling");
        freecam.ready = true; asyncUpdate.invoke(async, true);
        check(scheduled.getBoolean(async), "transition remains scheduled while the previous worker is running");
        complete.invoke(async); asyncUpdate.invoke(async, true);
        check(!jobCull.getBoolean(async), "a fresh worker uses Freecam culling after the stale job completes");
        complete.invoke(async);
        check(!graphCull.getBoolean(async), "the completed graph uses Freecam culling");
        freecam.ready = false; asyncUpdate.invoke(async, true); complete.invoke(async);
        check(graphCull.getBoolean(async), "disabling schedules a normal-culling rebuild");
        freecam.ready = true;

        Class<?> stateClass = Class.forName("fixture.CameraState");
        Object state = stateClass.newInstance(), cameraObject = loader.loadClass("fixture.Camera").newInstance();
        Method extract = cameraObject.getClass().getMethod("extractRenderState", stateClass, Float.TYPE);
        Field smartCull = stateClass.getField("smartCull");
        freecam.ready = false; extract.invoke(cameraObject, state, .5f);
        check(smartCull.getBoolean(state), "inactive camera extraction preserves vanilla culling");
        freecam.ready = true; extract.invoke(cameraObject, state, .5f);
        check(!smartCull.getBoolean(state), "active camera extraction disables culling only in the snapshot");
        OffscreenRenderContext.offscreen = true; extract.invoke(cameraObject, state, .5f);
        check(smartCull.getBoolean(state), "offscreen camera extraction stays untouched");
        OffscreenRenderContext.offscreen = false;

        Class<?> viewport = Class.forName("net.caffeinemc.mods.sodium.client.render.viewport.Viewport");
        Class<?> fog = Class.forName("net.caffeinemc.mods.sodium.client.util.FogParameters");
        Class<?> matrix = Class.forName("org.joml.Matrix4f");
        Class<?> sodiumType = loader.loadClass("fixture.SodiumRenderer");
        Object sodium = sodiumType.newInstance();
        Method setup = sodiumType.getMethod("setupTerrain", cameraObject.getClass(), viewport, fog, Boolean.TYPE, Boolean.TYPE, matrix);
        Method finishSodium = sodiumType.getMethod("complete");
        Field sodiumCull = sodiumType.getField("lastCull"), sodiumDirty = sodiumType.getField("dirty");
        Field sodiumJob = sodiumType.getField("jobCull"), sodiumGraph = sodiumType.getField("graphCull");
        Field sodiumUpdates = sodiumType.getField("invalidations");
        freecam.ready = false; setup.invoke(sodium, cameraObject, null, null, true, false, null);
        check(sodiumCull.getBoolean(sodium) && sodiumJob.getBoolean(sodium) && sodiumUpdates.getInt(sodium) == 0,
                "inactive Sodium snapshot keeps the original culling and schedules its first worker");
        freecam.ready = true; setup.invoke(sodium, cameraObject, null, null, false, false, null);
        check(!sodiumCull.getBoolean(sodium) && sodiumDirty.getBoolean(sodium) && sodiumUpdates.getInt(sodium) == 1,
                "Freecam invalidates Sodium even when the camera snapshot is already false");
        finishSodium.invoke(sodium); setup.invoke(sodium, cameraObject, null, null, false, false, null);
        check(!sodiumJob.getBoolean(sodium), "Sodium retries the new mode after a stale worker completes");
        finishSodium.invoke(sodium);
        check(!sodiumGraph.getBoolean(sodium), "the replacement Sodium graph uses unculled terrain");
        setup.invoke(sodium, cameraObject, null, null, false, false, null);
        check(sodiumUpdates.getInt(sodium) == 1, "unchanged Sodium mode does not repeatedly invalidate");
        OffscreenRenderContext.offscreen = true; setup.invoke(sodium, cameraObject, null, null, true, false, null);
        check(sodiumCull.getBoolean(sodium) && sodiumUpdates.getInt(sodium) == 2,
                "offscreen Sodium pass restores and invalidates its own culling mode");
        OffscreenRenderContext.offscreen = false; setup.invoke(sodium, cameraObject, null, null, false, false, null);
        check(!sodiumCull.getBoolean(sodium) && sodiumUpdates.getInt(sodium) == 3,
                "returning from offscreen invalidates Sodium again");
        Object freshSodium = sodiumType.newInstance();
        setup.invoke(freshSodium, cameraObject, null, null, false, false, null);
        check(sodiumUpdates.getInt(freshSodium) == 1, "a first Sodium frame already in Freecam invalidates the graph");
        freecam.ready = false; setup.invoke(sodium, cameraObject, null, null, true, false, null);
        check(sodiumCull.getBoolean(sodium) && sodiumUpdates.getInt(sodium) == 4,
                "disabling Freecam restores and invalidates Sodium culling");

        Class<?> legacyType = loader.loadClass("fixture.SodiumLegacyRenderer");
        Object legacy = legacyType.newInstance();
        Method legacySetup = legacyType.getMethod("setupTerrain", cameraObject.getClass(), viewport, fog, Boolean.TYPE, Boolean.TYPE, matrix);
        Field spectator = legacyType.getField("spectator"), legacyUpdates = legacyType.getField("invalidations");
        Object legacyManagerObject = loader.loadClass("fixture.SodiumLegacyManager").newInstance();
        Method decision = legacyManagerObject.getClass().getMethod("decision", cameraObject.getClass(), Boolean.TYPE);
        legacySetup.invoke(legacy, cameraObject, null, null, false, false, null);
        check((Boolean)decision.invoke(legacyManagerObject, cameraObject, false), "legacy Sodium keeps normal culling when inactive");
        freecam.ready = true; legacySetup.invoke(legacy, cameraObject, null, null, false, false, null);
        check(!spectator.getBoolean(legacy) && legacyUpdates.getInt(legacy) == 1,
                "legacy Sodium invalidates without changing its spectator flag");
        check(!(Boolean)decision.invoke(legacyManagerObject, cameraObject, false), "legacy Sodium decision disables culling for Freecam");
        OffscreenRenderContext.offscreen = true; legacySetup.invoke(legacy, cameraObject, null, null, false, false, null);
        check((Boolean)decision.invoke(legacyManagerObject, cameraObject, false) && legacyUpdates.getInt(legacy) == 2,
                "legacy offscreen passes preserve their original decision");
        OffscreenRenderContext.offscreen = false; freecam.ready = true;

        Object renderer = loader.loadClass("fixture.GameRenderer").newInstance();
        Method frame = renderer.getClass().getMethod("frame");
        Field userBob = renderer.getClass().getField("userBob"), snapshot = renderer.getClass().getField("state");
        Object options = snapshot.get(renderer);
        Field bob = options.getClass().getField("bobView"), other = options.getClass().getField("unrelated");
        freecam.bob = true; frame.invoke(renderer);
        check(userBob.getBoolean(renderer) && !bob.getBoolean(options) && other.getBoolean(options),
                "moving the fake body changes only this frame's bobbing snapshot");
        freecam.bob = false; frame.invoke(renderer);
        check(bob.getBoolean(options), "ordinary Freecam preserves view bobbing");
        freecam.bob = true; OffscreenRenderContext.offscreen = true; frame.invoke(renderer);
        check(bob.getBoolean(options), "offscreen options remain unchanged");
        OffscreenRenderContext.offscreen = false; freecam.ready = false; frame.invoke(renderer);
        check(bob.getBoolean(options) && userBob.getBoolean(renderer), "disabling restores the next snapshot without changing the user's option");
        userBob.setBoolean(renderer, false); frame.invoke(renderer);
        check(!bob.getBoolean(options), "the user's disabled option stays disabled");

        // Opt-in telemetry must track the actual injected entry points without
        // altering culling, and disable/re-enable starts a fresh collection.
        FreecamTerrainHooks.setDiagnosticsEnabled(false);
        freecam.ready = true; extract.invoke(cameraObject, state, .5f);
        String report = FreecamTerrainHooks.diagnosticsSummary();
        check(report.contains("cameraSnapshots=0") && report.contains("sodiumSetups=0"),
                "diagnostics are disabled initially");
        FreecamTerrainHooks.setDiagnosticsEnabled(true);
        Object monitored = sodiumType.newInstance();
        extract.invoke(cameraObject, state, .5f);
        setup.invoke(monitored, cameraObject, null, null, true, false, null);
        decision.invoke(legacyManagerObject, cameraObject, false);
        report = FreecamTerrainHooks.diagnosticsSummary();
        check(report.contains("freecamActive=true") && report.contains("cameraSnapshots=1 cameraForcedOff=1 cameraLast=true->false"),
                "injected camera extraction reports its original and effective culling values");
        check(report.contains("sodiumSetups=1 sodiumRebuildRequests=1 sodiumGraphMode=true->false")
                        && report.contains("sodiumLegacyDecisions=1 sodiumLegacyLast=true->false"),
                "both Sodium hook layouts report their own decisions");
        FreecamTerrainHooks.setDiagnosticsEnabled(true);
        check(FreecamTerrainHooks.diagnosticsSummary().contains("cameraSnapshots=1"),
                "repeated enable calls do not reset counts every frame");
        OffscreenRenderContext.offscreen = true;
        extract.invoke(cameraObject, state, .5f);
        setup.invoke(monitored, cameraObject, null, null, true, false, null);
        decision.invoke(legacyManagerObject, cameraObject, false);
        report = FreecamTerrainHooks.diagnosticsSummary();
        check(report.contains("freecamActive=false") && report.contains("cameraSnapshots=2 cameraForcedOff=1 cameraLast=true->true")
                        && report.contains("sodiumSetups=2 sodiumRebuildRequests=2 sodiumGraphMode=true->true")
                        && report.contains("sodiumLegacyDecisions=2 sodiumLegacyLast=true->true"),
                "offscreen telemetry observes preserved culling and the graph transition");
        OffscreenRenderContext.offscreen = false;
        FreecamTerrainHooks.setDiagnosticsEnabled(false);
        extract.invoke(cameraObject, state, .5f);
        check(FreecamTerrainHooks.diagnosticsSummary().contains("cameraSnapshots=2"),
                "disabled telemetry stops accumulating");
        FreecamTerrainHooks.setDiagnosticsEnabled(true);
        report = FreecamTerrainHooks.diagnosticsSummary();
        check(report.contains("cameraSnapshots=0") && report.contains("sodiumSetups=0")
                        && report.contains("sodiumLegacyDecisions=0") && !report.contains("cameraLast="),
                "re-enabling clears old counts and last decisions");
        FreecamTerrainHooks.setDiagnosticsEnabled(false);
        check(Vape.failures == 0, "callbacks completed without hiding an exception");
        System.out.println("Freecam terrain hooks: " + checks + " synthetic bytecode and state assertions passed");

        if (args.length > 0) {
            int before = checks;
            pool.appendClassPath(args[0]);
            CtClass referenceCamera = pool.get("net.minecraft.client.Camera");
            javassist.CtMethod referenceExtract = referenceCamera.getDeclaredMethod("extractRenderState");
            check("(Lnet/minecraft/client/renderer/state/level/CameraRenderState;F)V".equals(referenceExtract.getSignature()),
                    "reference Camera has the expected 26.2 extraction descriptor");
            CtClass referenceState = pool.get("net.minecraft.client.renderer.state.level.CameraRenderState");
            check("Z".equals(referenceState.getDeclaredField("smartCull").getSignature())
                            && javassist.Modifier.isPublic(referenceState.getDeclaredField("smartCull").getModifiers()),
                    "reference camera state exposes the expected smartCull field");
            FreecamTerrainInjection.injectCameraState(referenceExtract);
            check(referenceCamera.toBytecode().length > 0, "reference Camera rewrites and serializes");
            CtClass referenceRenderer = pool.get("net.minecraft.client.renderer.GameRenderer");
            check(FreecamTerrainInjection.injectOptions(referenceRenderer.getDeclaredMethod("extractOptions")) == 1,
                    "reference GameRenderer has exactly one bobView snapshot write");
            check(referenceRenderer.toBytecode().length > 0, "reference GameRenderer rewrites and serializes");
            System.out.println("Freecam 26.2 reference: " + (checks - before)
                    + " offline class-layout and rewrite assertions passed (no Minecraft launch)");
        }
    }
}
