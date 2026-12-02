package gg.vape.input;

import gg.vape.event.impl.EventTickBase;
import gg.vape.event.impl.SyntheticAttackRequestEvent;
import gg.vape.input.KeyBindingHelper;
import gg.vape.module.Mod;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.KeyBinding;
import gg.vape.wrapper.impl.Minecraft;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class AttackKeyController {
    // Minecraft's key press is a counter: releasing the key does not remove
    // an already queued click. Track swap-owned presses until startAttack so
    // an aborted/disabled sequence cannot later attack with a restored slot.
    private static final List<TrackedClick> TRACKED_CLICKS = new ArrayList<TrackedClick>();
    private static final List<TrackedClick> IN_FLIGHT_CLICKS = new ArrayList<TrackedClick>();
    private static final ThreadLocal<ObservedConsumption> OBSERVED_CONSUMPTION = new ThreadLocal<ObservedConsumption>();
    private static final ThreadLocal<Boolean> ATTACK_KEY_INVOCATION = new ThreadLocal<Boolean>();
    private static volatile boolean consumptionHookAvailable;
    private static volatile boolean attackLoopHookAvailable;

    /** Called only after the corresponding game-class transformation commits. */
    public static void setConsumptionHookAvailable(boolean available) {
        consumptionHookAvailable = available;
    }

    public static void setAttackLoopHookAvailable(boolean available) {
        attackLoopHookAvailable = available;
    }

    private static final class ObservedConsumption {
        final TrackedClick click; // null means a physical/untracked press
        ObservedConsumption(TrackedClick click) { this.click = click; }
    }

    public static final class TrackedClick {
        private final Mod owner;
        final Object key;
        final Object boundInput;
        int clicksAhead;
        final BooleanSupplier stillValid;
        volatile boolean cancelled;

        TrackedClick(Mod owner, Object key, Object boundInput, int clicksAhead, BooleanSupplier stillValid) {
            this.owner = owner;
            this.key = key;
            this.boundInput = boundInput;
            this.clicksAhead = clicksAhead;
            this.stillValid = stillValid;
        }

        public Mod getOwner() { return this.owner; }

        public boolean isInvalid() {
            if (this.cancelled) return true;
            KeyBinding current = Minecraft.a_w3_0_S().F();
            return current.getObject() != this.key || !Objects.equals(current.getBoundInputHandle(), this.boundInput)
                    || !this.stillValid.getAsBoolean() || this.cancelled;
        }
    }

    public static void releaseAttackKey() {
        if (AttackKeyController.shouldRunOnClientTick()) {
            EventTickBase.PRE_TICK_EXECUTOR.execute(AttackKeyController::releaseAttackKeyNow);
            return;
        }
        AttackKeyController.releaseAttackKeyNow();
    }

    private static void releaseAttackKeyNow() {
        KeyBinding attackKey = Minecraft.a_w3_0_S().F();
        KeyBindingHelper.updateKeyBinding(attackKey, false, false);
    }

    /** Keep releases ordered with tracked presses on the actual game thread. */
    public static void releaseTrackedAttackKey() {
        if (ForgeVersion.MC_1_20_6.d()) {
            if (AttackClickContext.isInsideClick() || Minecraft.isOnGameThread()) releaseAttackKeyNow();
            else Minecraft.v(AttackKeyController::releaseAttackKeyNow);
        } else {
            releaseAttackKey();
        }
    }

    public static boolean requestSyntheticAttack(Mod module) {
        if (AttackKeyController.shouldRunOnClientTick()) {
            EventTickBase.PRE_TICK_EXECUTOR.execute(() -> AttackKeyController.requestSyntheticAttackNow(module));
            return true;
        }
        return AttackKeyController.requestSyntheticAttackNow(module);
    }

    /**
     * A queued request is not the same as a completed attack. Recheck the
     * caller's state at execution time and report whether the key was pressed,
     * including event cancellation. Completion may run inline or on the tick
     * executor; callers must invalidate old requests on disable/world changes.
     */
    public static void requestValidatedSyntheticAttack(Mod module, BooleanSupplier stillValid,
                                                        Consumer<Boolean> completed) {
        AttackKeyController.requestTrackedSyntheticAttack(module, stillValid, null, completed);
    }

    /** The consumption guard survives module disable and runs after vanilla dequeues the click. */
    public static void requestTrackedSyntheticAttack(Mod module, BooleanSupplier stillValid,
                                                      BooleanSupplier validAtConsumption,
                                                      Consumer<Boolean> completed) {
        Runnable request = () -> {
            boolean pressed = false;
            try {
                if (stillValid.getAsBoolean()) {
                    SyntheticAttackRequestEvent event = new SyntheticAttackRequestEvent(module);
                    if (!event.fire() && stillValid.getAsBoolean()) {
                        if (validAtConsumption != null && ForgeVersion.MC_1_20_6.d()) {
                            // Never queue a swap-owned click without both
                            // committed hooks: an unidentifiable click could
                            // otherwise outlive a restored weapon slot.
                            if (consumptionHookAvailable && attackLoopHookAvailable) {
                                pressed = AttackKeyController.pressTrackedAttackNow(module, validAtConsumption);
                            }
                        } else {
                            AttackKeyController.pressAttackKeyNow();
                            pressed = true;
                        }
                    }
                }
            } finally {
                completed.accept(pressed);
            }
        };
        if (validAtConsumption != null && ForgeVersion.MC_1_20_6.d()) {
            // The pre-tick executor can be owned by an input polling thread.
            // A tracked press reads and writes vanilla's click counter, so it
            // must be serialized with consumption on the actual game thread.
            if (AttackClickContext.isInsideClick() || Minecraft.isOnGameThread()) request.run();
            else Minecraft.v(request);
        } else if (AttackKeyController.shouldRunOnClientTick()) {
            EventTickBase.PRE_TICK_EXECUTOR.execute(request);
        } else {
            request.run();
        }
    }

    private static boolean pressTrackedAttackNow(Mod module, BooleanSupplier validAtConsumption) {
        KeyBinding key = Minecraft.a_w3_0_S().F();
        synchronized (TRACKED_CLICKS) {
            int ahead = Math.max(0, key.V());
            if (ahead == 0 && Minecraft.isOnGameThread()) {
                // The old input may have been discarded (e.g. while using an
                // item), without a startAttack callback. No tracked entry can
                // still be present in an empty vanilla counter.
                TRACKED_CLICKS.clear();
            }
            TrackedClick click = new TrackedClick(module, key.getObject(), key.getBoundInputHandle(), ahead, validAtConsumption);
            TRACKED_CLICKS.add(click);
            try {
                // Remove vanilla's missed-swing input lockout, not weapon recharge.
                Minecraft.r(0);
                KeyBindingHelper.updateKeyBinding(key, true, true);
                int after = key.V();
                if (after != ahead + 1) {
                    // An unbound/reconfigured key may not have received the
                    // synthetic click at all. Do not leave a phantom marker
                    // that could later consume a physical click's identity.
                    TRACKED_CLICKS.remove(click);
                    if (after > ahead) key.onTick(after - 1);
                    KeyBindingHelper.updateKeyBinding(key, false, false);
                    return false;
                }
                return true;
            } catch (RuntimeException | Error failure) {
                TRACKED_CLICKS.remove(click);
                throw failure;
            }
        }
    }

    private static TrackedClick removeConsumedClick(Object key) {
        TrackedClick consumed = null;
        for (Iterator<TrackedClick> it = TRACKED_CLICKS.iterator(); it.hasNext();) {
            TrackedClick click = it.next();
            if (click.key != key) {
                it.remove();
            } else if (click.clicksAhead == 0 && consumed == null) {
                consumed = click;
                it.remove();
            } else if (click.clicksAhead > 0) {
                --click.clicksAhead;
            }
        }
        return consumed;
    }

    /** Called after KeyMapping.consumeClick, including calls which discard input. */
    public static void observeKeyConsumption(Object key, boolean consumed) {
        synchronized (TRACKED_CLICKS) {
            ObservedConsumption previous = OBSERVED_CONSUMPTION.get();
            if (TRACKED_CLICKS.isEmpty() && previous == null) return;
            if (key != Minecraft.a_w3_0_S().F().getObject()) return;
            if (previous != null && previous.click != null) IN_FLIGHT_CLICKS.remove(previous.click);
            OBSERVED_CONSUMPTION.remove();
            if (!consumed) return;
            TrackedClick click = removeConsumedClick(key);
            if (click != null) IN_FLIGHT_CLICKS.add(click);
            // Even an untracked click needs a marker: it must not be mistaken
            // for a tracked click behind it in the same vanilla counter.
            OBSERVED_CONSUMPTION.set(new ObservedConsumption(click));
        }
    }

    /** Called around Minecraft's own invocation of startAttack. */
    public static void beginAttackKeyClick() {
        ATTACK_KEY_INVOCATION.set(Boolean.TRUE);
    }

    public static void endAttackKeyClick() {
        ATTACK_KEY_INVOCATION.remove();
        AttackClickContext.discardPreparedClick();
        synchronized (TRACKED_CLICKS) {
            ObservedConsumption unused = OBSERVED_CONSUMPTION.get();
            if (unused != null && unused.click != null) IN_FLIGHT_CLICKS.remove(unused.click);
            OBSERVED_CONSUMPTION.remove();
        }
    }

    /** Obtain only the dequeue paired with this vanilla key-loop invocation. */
    public static TrackedClick takeConsumedTrackedClick() {
        if (!Boolean.TRUE.equals(ATTACK_KEY_INVOCATION.get())) return null;
        ATTACK_KEY_INVOCATION.remove(); // nested direct calls cannot inherit it
        synchronized (TRACKED_CLICKS) {
            ObservedConsumption observation = OBSERVED_CONSUMPTION.get();
            OBSERVED_CONSUMPTION.remove();
            return observation == null ? null : observation.click;
        }
    }

    public static void finishConsumedTrackedClick(TrackedClick click) {
        if (click == null) return;
        synchronized (TRACKED_CLICKS) {
            IN_FLIGHT_CLICKS.remove(click);
        }
    }

    /** True while this module owns a queued or currently executing tracked click. */
    public static boolean hasPendingTrackedSyntheticAttacks(Mod module) {
        synchronized (TRACKED_CLICKS) {
            for (TrackedClick click : TRACKED_CLICKS) {
                if (click.owner == module) return true;
            }
            for (TrackedClick click : IN_FLIGHT_CLICKS) {
                if (click.owner == module) return true;
            }
            return false;
        }
    }

    /** Cancel only this module's still-queued click, preserving other key presses. */
    public static void cancelTrackedSyntheticAttacks(Mod module) {
        synchronized (TRACKED_CLICKS) {
            for (TrackedClick click : IN_FLIGHT_CLICKS) {
                if (click.owner == module) click.cancelled = true;
            }
            if (TRACKED_CLICKS.isEmpty()) return;
            KeyBinding key = Minecraft.a_w3_0_S().F();
            boolean onGameThread = AttackClickContext.isInsideClick() || Minecraft.isOnGameThread();
            for (int i = 0; i < TRACKED_CLICKS.size();) {
                TrackedClick click = TRACKED_CLICKS.get(i);
                if (click.key != key.getObject()) {
                    TRACKED_CLICKS.remove(i);
                    continue;
                }
                if (click.owner != module) {
                    ++i;
                    continue;
                }
                if (onGameThread) {
                    int queued = key.V();
                    if (queued > click.clicksAhead) {
                        key.onTick(queued - 1);
                        TRACKED_CLICKS.remove(i);
                        for (TrackedClick later : TRACKED_CLICKS) {
                            if (later.key == click.key && later.clicksAhead > click.clicksAhead) --later.clicksAhead;
                        }
                        continue;
                    }
                    if (queued == 0) {
                        TRACKED_CLICKS.remove(i);
                        continue;
                    }
                }
                // Off-thread, do not race vanilla's counter. A global click
                // hook rejects this tombstone even if the module is disabled.
                click.cancelled = true;
                ++i;
            }
        }
    }

    /** Forget presses that vanilla discarded without calling startAttack. */
    public static void pruneDiscardedTrackedClicks() {
        if (!Minecraft.isOnGameThread()) return;
        synchronized (TRACKED_CLICKS) {
            ObservedConsumption observation = OBSERVED_CONSUMPTION.get();
            if (TRACKED_CLICKS.isEmpty() && observation == null) return;
            KeyBinding key = Minecraft.a_w3_0_S().F();
            Object handle = key.getObject();
            boolean empty = key.V() == 0;
            TRACKED_CLICKS.removeIf(click -> click.key != handle || empty);
            if (observation != null && (empty || observation.click != null && observation.click.key != handle)) {
                if (observation.click != null) IN_FLIGHT_CLICKS.remove(observation.click);
                OBSERVED_CONSUMPTION.remove();
            }
        }
    }

    private static boolean requestSyntheticAttackNow(Mod module) {
        SyntheticAttackRequestEvent event = new SyntheticAttackRequestEvent(module);
        if (event.fire()) {
            return false;
        }
        AttackKeyController.pressAttackKeyNow();
        return true;
    }

    public static void pressAttackKey() {
        if (AttackKeyController.shouldRunOnClientTick()) {
            EventTickBase.PRE_TICK_EXECUTOR.execute(AttackKeyController::pressAttackKeyNow);
            return;
        }
        AttackKeyController.pressAttackKeyNow();
    }

    private static void pressAttackKeyNow() {
        Minecraft.r(0);
        KeyBindingHelper.updateKeyBinding(Minecraft.a_w3_0_S().F(), true, true);
    }

    private static boolean shouldRunOnClientTick() {
        // startAttack and its post-attack event are already executing in the
        // game's click loop. Do not defer a follow-up merely because a polling
        // thread happened to claim the generic pre-tick executor first.
        if (AttackClickContext.isInsideClick()) return false;
        if (!ForgeVersion.MC_26_2.d()) {
            return false;
        }
        Thread ownerThread = EventTickBase.PRE_TICK_EXECUTOR.getOwnerThread();
        return ownerThread == null || !Thread.currentThread().equals(ownerThread);
    }
}
