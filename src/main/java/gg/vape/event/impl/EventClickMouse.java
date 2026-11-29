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
        if (gg.vape.input.AttackKeyController.cancelConsumedTrackedClick()) return true;
        return super.fire();
    }

    @Override
    public EventListeners getListeners() {
        return EVENT_LISTENERS;
    }

    public static EventListeners getEventListeners() {
        return EVENT_LISTENERS;
    }
}
