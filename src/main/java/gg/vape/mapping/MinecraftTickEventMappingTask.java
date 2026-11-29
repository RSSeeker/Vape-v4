package gg.vape.mapping;

import gg.vape.Vape;
import gg.vape.event.impl.EventClickMouse;
import gg.vape.event.impl.EventMouseOverUpdate;
import gg.vape.event.impl.EventPostTick;
import gg.vape.event.impl.EventPreTick;
import gg.vape.input.AttackClickContext;
import gg.vape.input.AttackKeyController;
import gg.vape.mapping.JavassistMappingTask;
import gg.vape.mapping.MappedClasses;
import gg.vape.mapping.MappingMethod;
import gg.vape.mapping.MinecraftTickCallbackExprEditor;
import gg.vape.wrapper.impl.ForgeVersion;
import javassist.CtBehavior;
import javassist.expr.MethodCall;

public class MinecraftTickEventMappingTask
extends JavassistMappingTask {
    private boolean attackLoopHookFound;

    private static Exception a(Exception exception) {
        return exception;
    }

    public MinecraftTickEventMappingTask() {
        super(MappedClasses.uP);
    }

    @Override
    public void transform() {
        try {
            MappingMethod mappingMethod = Vape.INSTANCE.getMappings().U.a;
            CtBehavior ctBehavior = this.F(Vape.INSTANCE.getMappings().U.v);
            boolean[] blArray = new boolean[]{false};
            ctBehavior.instrument(new MinecraftTickCallbackExprEditor(this, mappingMethod, blArray));
            if (!blArray[0]) {
                MappingMethod gameLoop = Vape.INSTANCE.getMappings().U.v;
                this.O(gameLoop, EventPreTick.class, "", "");
                this.j(gameLoop, EventPostTick.class, "", "");
            }
            if (ForgeVersion.MC_1_20_6.d()) {
                MappingMethod mappingMethod2 = Vape.INSTANCE.getMappings().U.q;
                // Install the exit first so a canceled entry returns before
                // entering the scope. A finally hook also clears it on errors.
                JavassistMappingTask.p(AttackClickContext.class);
                this.F(mappingMethod2).insertAfter("{ " + AttackClickContext.class.getName() + ".exit(); }", true);
                // Scope only this paired hook; older versions also dispatch
                // EventClickMouse but do not have the matching exit hook.
                this.H(this.F(mappingMethod2), EventClickMouse.class, "", "false",
                        AttackClickContext.class.getName() + ".enter();");
                // An arbitrary direct startAttack is not necessarily the key
                // just dequeued by vanilla. Arm ownership only at Minecraft's
                // own call site, and clear it even if startAttack throws.
                JavassistMappingTask.p(AttackKeyController.class);
                AttackClickCallExprEditor attackCalls = new AttackClickCallExprEditor(mappingMethod2);
                for (CtBehavior behavior : this.F(mappingMethod2).getDeclaringClass().getDeclaredBehaviors()) {
                    if (behavior.getMethodInfo2().getCodeAttribute() != null) behavior.instrument(attackCalls);
                }
                this.attackLoopHookFound = attackCalls.getMatches() > 0;
                if (!this.attackLoopHookFound) {
                    Vape.debugLog("Attack key loop call site not found; guarded weapon-swap clicks are disabled");
                }
                if (ForgeVersion.MC_26_1.d() && Vape.INSTANCE.getMappings().U.i != null && !Vape.INSTANCE.getMappings().U.i.hasResolutionFailed()) {
                    this.k(Vape.INSTANCE.getMappings().U.i, EventMouseOverUpdate.class, "$1");
                }
            }
        }
        catch (Exception exception) {
            throw new RuntimeException("Failed to create hooks", exception);
        }
    }

    @Override
    public int commit() {
        int result = super.commit();
        if (ForgeVersion.MC_1_20_6.d()) {
            AttackKeyController.setAttackLoopHookAvailable(result == 0 && this.B != null && this.attackLoopHookFound);
        }
        return result;
    }

    @Override
    public void rollback() {
        AttackKeyController.setAttackLoopHookAvailable(false);
        super.rollback();
    }

    public static boolean y(MethodCall methodCall, MappingMethod mappingMethod) {
        return MinecraftTickEventMappingTask.c(methodCall, mappingMethod);
    }
}
