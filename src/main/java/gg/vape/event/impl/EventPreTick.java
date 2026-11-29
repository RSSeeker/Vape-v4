package gg.vape.event.impl;

import gg.vape.event.impl.EventTickBase;

public class EventPreTick
extends EventTickBase {
    @Override
    public boolean fire() {
        PRE_TICK_EXECUTOR.runPending();
        // Vanilla can discard queued clicks without calling startAttack (for
        // example while using an item). Do not retain markers for an empty queue.
        gg.vape.input.AttackKeyController.pruneDiscardedTrackedClicks();
        return super.fire();
    }
}
