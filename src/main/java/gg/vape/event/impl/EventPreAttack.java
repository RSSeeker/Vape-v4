package gg.vape.event.impl;

import gg.vape.event.impl.EventAttackBase;

public class EventPreAttack
extends EventAttackBase {
    @Override
    public boolean fire() {
        gg.vape.input.AttackClickContext.enterControllerAttack();
        boolean proceeding = false;
        try {
            boolean canceled = super.fire();
            // A listener can disable a swap or change its target/slot after
            // the click event but before the controller sends the attack.
            if (!canceled && gg.vape.input.AttackClickContext.isCurrentClickInvalid()) canceled = true;
            proceeding = !canceled;
            return canceled;
        } finally {
            // A canceled entry has no matching post event.
            if (!proceeding) gg.vape.input.AttackClickContext.exitControllerAttack();
        }
    }

    public EventPreAttack(Object targetHandle) {
        super(targetHandle);
    }
}
