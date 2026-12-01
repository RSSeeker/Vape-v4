package gg.vape.mapping;

import gg.vape.module.render.camera.FreecamTerrainHooks;
import javassist.CannotCompileException;
import javassist.CtBehavior;
import javassist.expr.ExprEditor;
import javassist.expr.FieldAccess;

/** Version-specific edits kept separate so actual rewritten bytecode can be tested. */
public final class FreecamTerrainInjection {
    private FreecamTerrainInjection() {}

    public static void injectGraph(CtBehavior update, String invalidateName) throws CannotCompileException {
        if (invalidateName == null || !invalidateName.matches("[A-Za-z_$][A-Za-z0-9_$]*")) {
            throw new CannotCompileException("Invalid occlusion-graph invalidate method");
        }
        String hooks = FreecamTerrainHooks.class.getName();
        update.insertBefore("{ int vapeCullFlags = " + hooks + ".graphCullFlags(this, $1);"
                + " if ((vapeCullFlags & 2) != 0) { this." + invalidateName + "(); }"
                + " $1 = (vapeCullFlags & 1) != 0; }");
    }

    /** Sodium 0.9.1+ receives the already-extracted smartCull boolean. */
    public static void injectSodiumRenderer(CtBehavior setup, boolean legacy) throws CannotCompileException {
        String hooks = FreecamTerrainHooks.class.getName();
        String input = legacy ? "true" : "$4";
        setup.insertBefore("{ int vapeCullFlags = " + hooks + ".sodiumCullFlags(this, " + input + ");"
                + " if ((vapeCullFlags & 2) != 0) { this.scheduleTerrainUpdate(); }"
                + (legacy ? "" : " $4 = (vapeCullFlags & 1) != 0;") + " }");
    }

    /** Sodium 0.9.0 derives its culling decision instead of using smartCull. */
    public static void injectSodiumLegacyCull(CtBehavior decision) throws CannotCompileException {
        decision.insertAfter("{ $_ = " + FreecamTerrainHooks.class.getName() + ".effectiveCull($_); }");
    }

    public static void injectCameraState(CtBehavior extract) throws CannotCompileException {
        String hooks = FreecamTerrainHooks.class.getName();
        extract.insertAfter("{ if ($1 != null) { $1.smartCull = " + hooks
                + ".effectiveCull($1.smartCull); } }");
    }

    public static int injectOptions(CtBehavior extractOptions) throws CannotCompileException {
        final int[] count = new int[1];
        final String hooks = FreecamTerrainHooks.class.getName();
        extractOptions.instrument(new ExprEditor() {
            @Override public void edit(FieldAccess field) throws CannotCompileException {
                if (field.isWriter() && "bobView".equals(field.getFieldName())
                        && "Z".equals(field.getSignature())) {
                    field.replace("{ $proceed(" + hooks + ".effectiveViewBobbing($1)); }");
                    ++count[0];
                }
            }
        });
        return count[0];
    }
}
