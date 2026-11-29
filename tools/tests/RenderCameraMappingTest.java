import gg.vape.mapping.MappedClasses;
import gg.vape.mapping.MappingMethod;
import gg.vape.mapping.mappings.MEntityRenderer;
import gg.vape.mapping.mappings.MActiveRenderInfo;
import gg.vape.mapping.runtime.RuntimeNameMappingRegistry;
import gg.vape.wrapper.impl.ForgeVersion;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;

/** Real mapper and reflection against deliberately tiny, named renderer fixtures. */
public final class RenderCameraMappingTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message); checks++;
    }
    public static void main(String[] args) throws Exception {
        int version = Integer.parseInt(args[0]);
        for (Field field : MappedClasses.class.getFields()) {
            if (field.getType() == Class.class) field.set(null, Object.class);
        }
        MappedClasses.FW = Class.forName("fixture.GameRenderer");
        MappedClasses.uy = Class.forName("fixture.DeltaTracker");
        MappedClasses.lt = Class.forName("fixture.Camera");
        MappedClasses.qh = Class.forName("fixture.Frustum");
        MappedClasses.qP = Class.forName("fixture.Vec3");
        RuntimeNameMappingRegistry.initializeRegistry();
        MEntityRenderer renderer;
        PrintStream previous = System.err;
        try (PrintStream sink = new PrintStream(new ByteArrayOutputStream())) {
            System.setErr(sink);
            renderer = new MEntityRenderer();
        } finally { System.setErr(previous); }
        MappingMethod cameraUpdate = renderer.C;
        check(cameraUpdate != null && !cameraUpdate.hasResolutionFailed(), "camera setup method resolves");
        String expectedName = version < 100 ? "updateCamera" : "update";
        check(expectedName.equals(cameraUpdate.getResolvedName()), "camera setup name");
        Class<?>[] params = cameraUpdate.getResolvedParameterTypes();
        check(params.length == (version == 100 ? 2 : 1), "version-specific camera setup arity");
        check(params[0] == MappedClasses.uy && (params.length == 1 || params[1] == Boolean.TYPE), "camera setup parameter types");
        String expectedDescriptor = version == 100 ? "(Lfixture/DeltaTracker;Z)V" : "(Lfixture/DeltaTracker;)V";
        check(expectedDescriptor.equals(cameraUpdate.getDescriptor()), "bytecode descriptor follows the selected version");
        check(renderer.a != null && !renderer.a.hasResolutionFailed(), "renderLevel hook target resolves");
        check(renderer.J != null && !renderer.J.hasResolutionFailed(), "render tick hook target resolves");
        Object instance = MappedClasses.FW.newInstance(), delta = MappedClasses.uy.newInstance();
        MEntityRenderer.a(renderer, instance, delta);
        check(MappedClasses.FW.getField("cameraCalls").getInt(instance) == 1, "camera wrapper invokes the selected overload");
        if (version == 110) {
            check(renderer.J.getResolvedName().equals(cameraUpdate.getResolvedName())
                    && renderer.J.getDescriptor().equals(cameraUpdate.getDescriptor()),
                    "26.2 pre-render and camera hooks target the same update method");
        }
        MActiveRenderInfo cameraMapping;
        try (PrintStream sink = new PrintStream(new ByteArrayOutputStream())) {
            System.setErr(sink);
            cameraMapping = new MActiveRenderInfo();
        } finally { System.setErr(previous); }
        Object camera = MappedClasses.lt.newInstance();
        Object frustum = MappedClasses.lt.getField("frustum").get(camera);
        boolean moved = cameraMapping.repositionCullFrustum(camera, 12.5, -4, 98);
        if (version == 110) {
            check(moved && MappedClasses.qh.getField("calls").getInt(frustum) == 1,
                    "26.2 frustum methods resolve and run after a camera move");
            check(MappedClasses.qh.getField("x").getDouble(frustum) == 12.5
                    && MappedClasses.qh.getField("y").getDouble(frustum) == -4
                    && MappedClasses.qh.getField("z").getDouble(frustum) == 98,
                    "frustum receives the moved camera coordinates");
            MappedClasses.lt.getField("captured").set(camera, frustum);
            check(cameraMapping.repositionCullFrustum(camera, 1, 2, 3)
                    && MappedClasses.qh.getField("calls").getInt(frustum) == 1,
                    "captured debug frustums remain frozen");
            check(!cameraMapping.repositionCullFrustum(null, 1, 2, 3), "null cameras are ignored");
            Class<?> savedFrustumType = MappedClasses.qh;
            MappedClasses.qh = null;
            MActiveRenderInfo unavailable;
            try (PrintStream sink = new PrintStream(new ByteArrayOutputStream())) {
                System.setErr(sink);
                unavailable = new MActiveRenderInfo();
            } finally { System.setErr(previous); MappedClasses.qh = savedFrustumType; }
            check(!unavailable.repositionCullFrustum(camera, 1, 2, 3),
                    "missing frustum class disables the optional adjustment safely");
            MappedClasses.qh = String.class;
            try (PrintStream sink = new PrintStream(new ByteArrayOutputStream())) {
                System.setErr(sink);
                unavailable = new MActiveRenderInfo();
            } finally { System.setErr(previous); MappedClasses.qh = savedFrustumType; }
            check(!unavailable.repositionCullFrustum(camera, 1, 2, 3),
                    "unresolved frustum methods disable the optional adjustment safely");
        } else {
            check(!moved && MappedClasses.qh.getField("calls").getInt(frustum) == 0,
                    "older versions do not use the 26.2 frustum path");
        }
        System.out.println("Camera mapping family " + ForgeVersion.c() + ": " + checks
                + " synthetic renderer assertions passed (not a Minecraft launch)");
    }
}
