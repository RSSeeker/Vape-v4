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
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class AttackKeyController {
    // Minecraft's key press is a counter: releasing the key does not remove
    // an already queued click. Track swap-owned presses until startAttack so
    // an aborted/disabled sequence cannot later attack with a restored slot.
    private static final List<TrackedClick> TRACKED_CLICKS = new ArrayList<TrackedClick>();

    private static final class TrackedClick {
        final Mod owner;
        final Object key;
        int clicksAhead;
        final BooleanSupplier stillValid;
        volatile boolean cancelled;

        TrackedClick(Mod owner, Object key, int clicksAhead, BooleanSupplier stillValid) {
            this.owner = owner;
            this.key = key;
            this.clicksAhead = clicksAhead;
            this.stillValid = stillValid;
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
                            AttackKeyController.pressTrackedAttackNow(module, validAtConsumption);
                        } else {
                            AttackKeyController.pressAttackKeyNow();
                        }
                        pressed = true;
                    }
                }
            } finally {
                completed.accept(pressed);
            }
        };
        if (AttackKeyController.shouldRunOnClientTick()) {
            EventTickBase.PRE_TICK_EXECUTOR.execute(request);
        } else {
            request.run();
        }
    }

    private static void pressTrackedAttackNow(Mod module, BooleanSupplier validAtConsumption) {
        KeyBinding key = Minecraft.a_w3_0_S().F();
        synchronized (TRACKED_CLICKS) {
            int ahead = Math.max(0, key.V());
            if (ahead == 0 && Minecraft.isOnGameThread()) {
                TRACKED_CLICKS.removeIf(click -> click.cancelled || click.key != key.getObject());
            }
            TrackedClick click = new TrackedClick(module, key.getObject(), ahead, validAtConsumption);
            TRACKED_CLICKS.add(click);
            try {
                KeyBindingHelper.updateKeyBinding(key, true, true);
            } catch (RuntimeException | Error failure) {
                TRACKED_CLICKS.remove(click);
                throw failure;
            }
        }
    }

    /** Called at startAttack, immediately after vanilla consumes one queued click. */
    public static boolean cancelConsumedTrackedClick() {
        TrackedClick consumed = null;
        synchronized (TRACKED_CLICKS) {
            if (TRACKED_CLICKS.isEmpty()) return false;
            Object key = Minecraft.a_w3_0_S().F().getObject();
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
        }
        // Do not hold the queue lock while asking the owning module: its
        // lifecycle methods can cancel from a different thread.
        return consumed != null && (consumed.cancelled || !consumed.stillValid.getAsBoolean() || consumed.cancelled);
    }

    /** Cancel only this module's still-queued click, preserving other key presses. */
    public static void cancelTrackedSyntheticAttacks(Mod module) {
        synchronized (TRACKED_CLICKS) {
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

    /** Forget canceled presses that vanilla discarded without calling startAttack. */
    public static void pruneCanceledTrackedClicks() {
        if (!Minecraft.isOnGameThread()) return;
        synchronized (TRACKED_CLICKS) {
            if (TRACKED_CLICKS.isEmpty()) return;
            KeyBinding key = Minecraft.a_w3_0_S().F();
            Object handle = key.getObject();
            boolean empty = key.V() == 0;
            TRACKED_CLICKS.removeIf(click -> click.key != handle || empty && click.cancelled);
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
