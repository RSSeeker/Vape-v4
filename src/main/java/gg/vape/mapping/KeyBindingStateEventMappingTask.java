package gg.vape.mapping;

import gg.vape.Vape;
import gg.vape.event.impl.EventKeyBindingState;
import gg.vape.input.AttackKeyController;
import gg.vape.mapping.JavassistMappingTask;
import gg.vape.mapping.MappedClasses;
import gg.vape.wrapper.impl.ForgeVersion;

public class KeyBindingStateEventMappingTask
extends JavassistMappingTask {
    private static final String c;

    public KeyBindingStateEventMappingTask() {
        super(MappedClasses.DR);
    }

    @Override
    public void transform() {
        if (ForgeVersion.MC_1_21_11.d()) {
            this.O(Vape.INSTANCE.getMappings().hJ.s, EventKeyBindingState.class, c, "");
        }
        if (ForgeVersion.MC_1_20_6.d()) {
            try {
                // consumeClick is also used to discard attack input while an
                // item is in use. Observe every actual dequeue, not just the
                // ones which happen to call Minecraft.startAttack afterwards.
                JavassistMappingTask.p(AttackKeyController.class);
                this.F(Vape.INSTANCE.getMappings().hJ.p).insertAfter("{ "
                        + AttackKeyController.class.getName() + ".observeKeyConsumption($0, $_); }");
            } catch (Exception exception) {
                throw new RuntimeException("Failed to hook attack-key consumption", exception);
            }
        }
    }

    @Override
    public int commit() {
        int result = super.commit();
        if (ForgeVersion.MC_1_20_6.d()) {
            AttackKeyController.setConsumptionHookAvailable(result == 0 && this.B != null);
        }
        return result;
    }

    @Override
    public void rollback() {
        AttackKeyController.setConsumptionHookAvailable(false);
        super.rollback();
    }

    static {
        try {
            c = "$0, $1";
        }
        catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}

