import gg.vape.event.impl.EventTickBase;
import gg.vape.event.impl.SyntheticAttackRequestEvent;
import gg.vape.input.AttackClickContext;
import gg.vape.input.AttackKeyController;
import gg.vape.input.KeyBindingHelper;
import gg.vape.module.Mod;
import gg.vape.utils.ThreadBoundExecutor;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.Minecraft;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Exercises the production controller with immediate and queued tick executors. */
public final class AttackKeyControllerTest {
    private static int checks;
    private static void check(boolean value, String message) {
        ++checks;
        if (!value) throw new AssertionError(message);
    }
    private static void reset(boolean modern) {
        ForgeVersion.MC_26_2.modern = modern;
        ForgeVersion.MC_1_20_6.modern = true;
        Minecraft.gameThread = true;
        Minecraft.KEY.onTick(0);
        AttackKeyController.pruneCanceledTrackedClicks();
        EventTickBase.PRE_TICK_EXECUTOR = new ThreadBoundExecutor();
        SyntheticAttackRequestEvent.cancel = false;
        SyntheticAttackRequestEvent.onFire = null;
        SyntheticAttackRequestEvent.fired = 0;
        KeyBindingHelper.presses = 0;
        KeyBindingHelper.releases = 0;
    }
    private static boolean consumeClick() {
        if (Minecraft.KEY.V() <= 0) throw new AssertionError("no queued click to consume");
        Minecraft.KEY.onTick(Minecraft.KEY.V() - 1);
        return AttackKeyController.cancelConsumedTrackedClick();
    }

    private static void tracked(Mod source) {
        AttackKeyController.requestTrackedSyntheticAttack(source, () -> true, () -> true, ignored -> {});
    }

    public static void main(String[] args) throws Exception {
        Mod source = new Mod();
        AtomicInteger completion = new AtomicInteger();
        reset(false);
        AttackKeyController.requestValidatedSyntheticAttack(source, () -> true,
                pressed -> completion.set(pressed ? 1 : -1));
        check(completion.get() == 1 && KeyBindingHelper.presses == 1, "immediate request reports press");
        reset(false);
        completion.set(0);
        AttackKeyController.requestValidatedSyntheticAttack(source, () -> false,
                pressed -> completion.set(pressed ? 1 : -1));
        check(completion.get() == -1 && SyntheticAttackRequestEvent.fired == 0 && KeyBindingHelper.presses == 0,
                "invalid immediate request does not fire event or press key");
        reset(false);
        completion.set(0);
        SyntheticAttackRequestEvent.cancel = true;
        AttackKeyController.requestValidatedSyntheticAttack(source, () -> true,
                pressed -> completion.set(pressed ? 1 : -1));
        check(completion.get() == -1 && KeyBindingHelper.presses == 0, "event cancellation is reported");
        reset(true);
        completion.set(0);
        AtomicBoolean valid = new AtomicBoolean(true);
        AttackKeyController.requestValidatedSyntheticAttack(source, valid::get,
                pressed -> completion.set(pressed ? 1 : -1));
        check(completion.get() == 0 && KeyBindingHelper.presses == 0, "26.2 off-owner request is queued");
        valid.set(false);
        EventTickBase.PRE_TICK_EXECUTOR.runPending();
        check(completion.get() == -1 && KeyBindingHelper.presses == 0,
                "queued request revalidates before firing");
        reset(true);
        completion.set(0);
        valid.set(true);
        SyntheticAttackRequestEvent.onFire = () -> valid.set(false);
        AttackKeyController.requestValidatedSyntheticAttack(source, valid::get,
                pressed -> completion.set(pressed ? 1 : -1));
        EventTickBase.PRE_TICK_EXECUTOR.runPending();
        check(SyntheticAttackRequestEvent.fired == 1 && completion.get() == -1 && KeyBindingHelper.presses == 0,
                "state is rechecked after event handlers");
        reset(true);
        completion.set(0);
        AttackKeyController.requestValidatedSyntheticAttack(source, () -> true,
                pressed -> completion.set(pressed ? 1 : -1));
        EventTickBase.PRE_TICK_EXECUTOR.runPending();
        check(completion.get() == 1 && KeyBindingHelper.presses == 1, "valid queued request reports completion");
        AttackKeyController.releaseAttackKey();
        check(KeyBindingHelper.releases == 1, "tick owner releases immediately");
        reset(true);
        EventTickBase.PRE_TICK_EXECUTOR.runPending();
        completion.set(0);
        Thread worker = new Thread(() -> {
            AttackKeyController.releaseAttackKey();
            AttackKeyController.requestValidatedSyntheticAttack(source, () -> true,
                    pressed -> completion.set(pressed ? 1 : -1));
        });
        worker.start();
        worker.join();
        check(KeyBindingHelper.releases == 0 && KeyBindingHelper.presses == 0 && completion.get() == 0,
                "off-owner release and press remain queued on the real executor");
        EventTickBase.PRE_TICK_EXECUTOR.runPending();
        check(KeyBindingHelper.releases == 1 && KeyBindingHelper.presses == 1 && completion.get() == 1,
                "the owner drains the queued release and validated press");
        reset(true);
        Thread pollingOwner = new Thread(() -> EventTickBase.PRE_TICK_EXECUTOR.runPending());
        pollingOwner.start();
        pollingOwner.join();
        completion.set(0);
        AttackClickContext.enter();
        try {
            AttackKeyController.requestValidatedSyntheticAttack(source, () -> true,
                    pressed -> completion.set(pressed ? 1 : -1));
            check(completion.get() == 1 && KeyBindingHelper.presses == 1,
                    "an attack-loop follow-up runs immediately even if a polling thread owns the executor");
        } finally {
            AttackClickContext.exit();
        }
        reset(true);
        check(AttackKeyController.requestSyntheticAttack(source) && KeyBindingHelper.presses == 0,
                "legacy boolean only acknowledges scheduling");
        EventTickBase.PRE_TICK_EXECUTOR.runPending();
        check(KeyBindingHelper.presses == 1, "legacy queued request eventually presses");
        reset(false);
        completion.set(0);
        try {
            AttackKeyController.requestValidatedSyntheticAttack(source, () -> { throw new IllegalStateException(); },
                    pressed -> completion.set(pressed ? 1 : -1));
            throw new AssertionError("validation exception was swallowed");
        } catch (IllegalStateException expected) {
            check(completion.get() == -1, "failed validation still completes as not pressed");
        }
        reset(false);
        tracked(source);
        check(Minecraft.KEY.V() == 1, "tracked attack increments the vanilla click counter");
        AttackKeyController.releaseAttackKey();
        check(Minecraft.KEY.V() == 1, "releasing a key does not itself remove a queued click");
        AttackKeyController.cancelTrackedSyntheticAttacks(source);
        check(Minecraft.KEY.V() == 0, "disabling on the game thread removes its unconsumed click");
        Minecraft.KEY.onTick(1);
        check(!consumeClick(), "canceling a tracked click does not poison a later physical click");

        reset(false);
        Minecraft.KEY.onTick(2); // physical clicks already ahead
        tracked(source);
        Minecraft.KEY.onTick(Minecraft.KEY.V() + 1); // physical click queued behind
        AttackKeyController.cancelTrackedSyntheticAttacks(source);
        check(Minecraft.KEY.V() == 3, "removing our queued click preserves other pending clicks");
        check(!consumeClick() && !consumeClick() && !consumeClick(), "remaining physical clicks pass normally");

        reset(false);
        Minecraft.KEY.onTick(1);
        tracked(source);
        Minecraft.gameThread = false;
        AttackKeyController.cancelTrackedSyntheticAttacks(source);
        check(Minecraft.KEY.V() == 2, "off-thread cancellation does not mutate the vanilla counter");
        Minecraft.gameThread = true;
        check(!consumeClick(), "a physical click ahead of an off-thread cancellation is preserved");
        check(consumeClick(), "the canceled tracked click is rejected by the global consumption hook");
        Minecraft.KEY.onTick(1);
        check(!consumeClick(), "a subsequent physical click is not rejected");

        reset(false);
        tracked(source);
        Minecraft.gameThread = false;
        AttackKeyController.cancelTrackedSyntheticAttacks(source);
        Minecraft.gameThread = true;
        Minecraft.KEY.onTick(0); // vanilla discarded input without startAttack
        AttackKeyController.pruneCanceledTrackedClicks();
        Minecraft.KEY.onTick(1);
        check(!consumeClick(), "discarded canceled clicks are pruned before the next physical click");

        reset(false);
        Mod other = new Mod();
        tracked(source);
        tracked(other);
        AttackKeyController.cancelTrackedSyntheticAttacks(source);
        check(Minecraft.KEY.V() == 1 && !consumeClick(), "canceling one owner preserves a later owner's click");
        AttackKeyController.cancelTrackedSyntheticAttacks(other);
        check(Minecraft.KEY.V() == 0, "an already consumed click cannot remove later input");

        reset(false);
        AtomicBoolean consumptionValid = new AtomicBoolean(true);
        AttackKeyController.requestTrackedSyntheticAttack(source, () -> true, consumptionValid::get, ignored -> {});
        consumptionValid.set(false);
        check(consumeClick(), "a tracked click revalidates target and ownership at consumption");
        Minecraft.KEY.onTick(1);
        check(!consumeClick(), "rejecting an invalid tracked click preserves the next physical click");

        reset(false);
        ForgeVersion.MC_1_20_6.modern = false;
        tracked(source);
        AttackKeyController.cancelTrackedSyntheticAttacks(source);
        check(Minecraft.KEY.V() == 1, "legacy versions without a paired click hook keep their original behavior");
        System.out.println("Attack key controller: " + checks + " headless assertions passed");
    }
}
