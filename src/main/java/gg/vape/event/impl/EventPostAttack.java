package gg.vape.event.impl;

import gg.vape.event.impl.EventAttackBase;

public class EventPostAttack
extends EventAttackBase {
    public EventPostAttack(Object targetHandle) {
        super(targetHandle);
    }

    @Override
    public boolean fire() {
        try {
            return super.fire();
        } finally {
            gg.vape.input.AttackClickContext.exitControllerAttack();
        }
    }
}
