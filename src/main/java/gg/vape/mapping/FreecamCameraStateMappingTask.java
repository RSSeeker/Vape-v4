package gg.vape.mapping;

import gg.vape.asm.helper.DescUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import javassist.CtBehavior;
import javassist.CtClass;

/** 26.2: adjust the freshly extracted camera snapshot, not global settings. */
public final class FreecamCameraStateMappingTask extends JavassistMappingTask {
    public FreecamCameraStateMappingTask() {
        super(MappedClasses.lt);
    }

    @Override public void transform() {
        try {
            Field cull = MappedClasses.zf.getDeclaredField("smartCull");
            if (cull.getType() != Boolean.TYPE || !Modifier.isPublic(cull.getModifiers())
                    || Modifier.isStatic(cull.getModifiers())) {
                throw new IllegalStateException("Unsupported camera culling state");
            }
            Method extract = MappedClasses.lt.getDeclaredMethod("extractRenderState", MappedClasses.zf, Float.TYPE);
            if (extract.getReturnType() != Void.TYPE || Modifier.isStatic(extract.getModifiers())) {
                throw new IllegalStateException("Unsupported camera extraction method");
            }
            CtClass target = this.x();
            String descriptor = DescUtils.getMethodDescriptor(false, extract.getReturnType(), extract.getParameterTypes());
            CtBehavior behavior = target.getMethod(extract.getName(), descriptor);
            FreecamTerrainInjection.injectCameraState(behavior);
        } catch (Exception failure) {
            throw new IllegalStateException("Could not install 26.2 Freecam camera-state hook", failure);
        }
    }
}
