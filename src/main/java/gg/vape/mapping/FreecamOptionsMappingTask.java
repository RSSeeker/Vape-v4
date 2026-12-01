package gg.vape.mapping;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import javassist.CtClass;

/** 26.2: filter bobbing when options are copied for the current frame. */
public final class FreecamOptionsMappingTask extends JavassistMappingTask {
    public FreecamOptionsMappingTask() {
        super(MappedClasses.FW);
    }

    @Override public void transform() {
        try {
            Method extract = MappedClasses.FW.getDeclaredMethod("extractOptions");
            if (extract.getReturnType() != Void.TYPE || Modifier.isStatic(extract.getModifiers())) {
                throw new IllegalStateException("Unsupported options extraction method");
            }
            CtClass target = this.x();
            int writes = FreecamTerrainInjection.injectOptions(target.getMethod(extract.getName(), "()V"));
            if (writes != 1) throw new IllegalStateException("Expected one view-bobbing snapshot write, found " + writes);
        } catch (Exception failure) {
            throw new IllegalStateException("Could not install 26.2 Freecam options hook", failure);
        }
    }
}
