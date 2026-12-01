package gg.vape.mapping;

import gg.vape.asm.helper.DescUtils;
import gg.vape.reflect.MappingRegistry;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import javassist.CtBehavior;
import javassist.CtClass;

/** 1.21.11: choose the graph's culling argument without changing game settings. */
public final class FreecamTerrainGraphMappingTask extends JavassistMappingTask {
    public FreecamTerrainGraphMappingTask() {
        super(MappedClasses.SECTION_OCCLUSION_GRAPH);
    }

    static Method graphUpdate(Class<?> owner, Class<?> camera, Class<?> frustum) {
        Method result = null;
        for (Method method : owner.getDeclaredMethods()) {
            Class<?>[] p = method.getParameterTypes();
            if (Modifier.isStatic(method.getModifiers()) || method.getReturnType() != Void.TYPE
                    || p.length != 5 || p[0] != Boolean.TYPE || p[1] != camera || p[2] != frustum
                    || p[3] != List.class || !p[4].getName().equals("it.unimi.dsi.fastutil.longs.LongOpenHashSet")) continue;
            if (result != null) return null;
            result = method;
        }
        return result;
    }

    static Method graphInvalidate(Class<?> owner) {
        Method result = null;
        for (Method method : owner.getDeclaredMethods()) {
            if (Modifier.isStatic(method.getModifiers()) || method.getReturnType() != Void.TYPE
                    || method.getParameterTypes().length != 0
                    || !(method.getName().equals("scheduleTerrainUpdate") || MappingRegistry.matches(method, "invalidate"))) continue;
            if (result != null) return null;
            result = method;
        }
        return result;
    }

    @Override public void transform() {
        try {
            Method update = graphUpdate(MappedClasses.SECTION_OCCLUSION_GRAPH, MappedClasses.lt, MappedClasses.qh);
            Method invalidate = graphInvalidate(MappedClasses.SECTION_OCCLUSION_GRAPH);
            if (update == null || invalidate == null) {
                throw new IllegalStateException("Unsupported 1.21.11 occlusion-graph layout");
            }
            CtClass target = this.x();
            String descriptor = DescUtils.getMethodDescriptor(false, update.getReturnType(), update.getParameterTypes());
            CtBehavior behavior = target.getMethod(update.getName(), descriptor);
            FreecamTerrainInjection.injectGraph(behavior, invalidate.getName());
        } catch (Exception failure) {
            throw new IllegalStateException("Could not install 1.21.11 Freecam terrain hook", failure);
        }
    }
}
