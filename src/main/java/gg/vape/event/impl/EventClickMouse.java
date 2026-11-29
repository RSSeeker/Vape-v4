package gg.vape.event.impl;

import gg.vape.event.Event;
import gg.vape.event.EventListeners;

public class EventClickMouse
extends Event {
    private static final EventListeners EVENT_LISTENERS = new EventListeners();

    @Override
    public boolean fire() {
        // This hook runs even if the swap module has since been disabled.
        // A released key can still leave a queued click in vanilla's counter.
        gg.vape.input.AttackClickContext.prepareNextClick(null);
        gg.vape.input.AttackKeyController.TrackedClick click =
                gg.vape.input.AttackKeyController.takeConsumedTrackedClick();
        boolean handedOff = false;
        try {
            if (click != null && click.isInvalid()) return true;
            boolean canceled = super.fire();
            // Listeners may disable a module or invalidate its slot/target.
            if (canceled || click != null && click.isInvalid()) return true;
            if (click != null) {
                // Keep ownership cancellable through pre-attack listeners and
                // until the paired startAttack frame has actually unwound.
                gg.vape.input.AttackClickContext.prepareNextClick(click.getOwner(), click::isInvalid,
                        () -> gg.vape.input.AttackKeyController.finishConsumedTrackedClick(click));
                handedOff = true;
            }
            return false;
        } finally {
            if (!handedOff) gg.vape.input.AttackKeyController.finishConsumedTrackedClick(click);
        }
    }

    @Override
    public EventListeners getListeners() {
        return EVENT_LISTENERS;
    }

    public static EventListeners getEventListeners() {
        return EVENT_LISTENERS;
    }
}
