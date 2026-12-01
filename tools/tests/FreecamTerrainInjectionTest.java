package gg.vape.mapping;

import gg.vape.Vape;
import gg.vape.module.render.Freecam;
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
        check(guard.probes == 0, "injected callback resolution avoids the colliding package on Windows");
        Map<String, byte[]> patched = new HashMap<String, byte[]>();
        patched.put("fixture.Graph", graphCode.toBytecode());
        patched.put("fixture.AsyncGraph", asyncGraphCode.toBytecode());
        patched.put("fixture.Camera", cameraCode.toBytecode());
        patched.put("fixture.GameRenderer", rendererCode.toBytecode());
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
