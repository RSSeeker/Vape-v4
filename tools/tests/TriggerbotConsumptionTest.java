import gg.vape.config.ClientSettings;
import gg.vape.event.Event;
import gg.vape.event.impl.EventClickMouse;
import gg.vape.event.impl.EventKeyPress;
import gg.vape.event.impl.EventPreTick;
import gg.vape.event.impl.EventTickBase;
import gg.vape.event.impl.EventWorldChange;
import gg.vape.event.impl.SyntheticAttackRequestEvent;
import gg.vape.input.AttackClickContext;
import gg.vape.input.AttackKeyController;
import gg.vape.input.InputEventDispatcher;
import gg.vape.input.KeyBindingHelper;
import gg.vape.module.Mod;
import gg.vape.module.combat.Triggerbot;
import gg.vape.rotation.RotationManager;
import gg.vape.utils.AttackCooldownUtil;
import gg.vape.utils.RotationUtil;
import gg.vape.utils.ThreadBoundExecutor;
import gg.vape.utils.TimerUtil;
import gg.vape.wrapper.impl.*;

/** Models vanilla's counter and click hook, with the real Triggerbot/controller/event. */
public final class TriggerbotConsumptionTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }
    private static void reset() {
        Minecraft.gameThread = true;
        Minecraft.KEY.onTick(0);
        AttackKeyController.pruneDiscardedTrackedClicks();
        Minecraft.KEY = new KeyBinding();
        Minecraft.tasks.clear();
        Minecraft.player = new EntityPlayerSP();
        Minecraft.world = new WorldClient();
        Minecraft.screen.open = false;
        Event.dispatch = null;
        SyntheticAttackRequestEvent.onFire = null;
        SyntheticAttackRequestEvent.cancel = false;
        InputEventDispatcher.getInstance().focus.focused = true;
        gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = true;
        ClientSettings.keyDown = true;
        AttackCooldownUtil.ready = true;
        RotationUtil.smash = false;
        TimerUtil.now = 0;
        ForgeVersion.MC_1_20_6.modern = true;
        ForgeVersion.MC_26_2.modern = false;
        AttackKeyController.setConsumptionHookAvailable(true);
        AttackKeyController.setAttackLoopHookAvailable(true);
        KeyBindingHelper.presses = KeyBindingHelper.releases = 0;
        KeyBindingHelper.dropPress = false;
        EventTickBase.PRE_TICK_EXECUTOR = new ThreadBoundExecutor();
        gg.vape.Vape.INSTANCE.manager.mods.clear();
        target(1);
    }
    private static EntityOtherPlayerMP target(int id) {
        EntityOtherPlayerMP target = new EntityOtherPlayerMP();
        target.id = id;
        RotationManager.INSTANCE.hit = new RayTraceResult(RayTraceResult_type.entity(), target);
        return target;
    }
    private static void tick(Triggerbot bot) { bot.onTick(new EventPreTick()); }
    /** Run the real click event around a modeled vanilla consumeClick call. */
    private static boolean consume() {
        if (Minecraft.KEY.V() <= 0) throw new AssertionError("no click to consume");
        Minecraft.KEY.onTick(Minecraft.KEY.V() - 1);
        AttackKeyController.observeKeyConsumption(Minecraft.KEY.getObject(), true);
        AttackKeyController.beginAttackKeyClick();
        try {
            if (new EventClickMouse().fire()) return false;
            AttackClickContext.enter();
            try { return !AttackClickContext.isCurrentClickInvalid(); }
            finally { AttackClickContext.exit(); }
        } finally { AttackKeyController.endAttackKeyClick(); }
    }
    private static Triggerbot queued() {
        Triggerbot bot = new Triggerbot();
        tick(bot);
        if (Minecraft.KEY.V() != 1) throw new AssertionError("setup did not queue a click");
        return bot;
    }
    public static void main(String[] args) {
        reset();
        Triggerbot bot = queued();
        check(AttackKeyController.hasPendingTrackedSyntheticAttacks(bot), "queued click is owned by Triggerbot");
        tick(bot); tick(bot); tick(bot);
        check(Minecraft.KEY.V() == 1 && KeyBindingHelper.presses == 1,
                "key release does not cause unconsumed synthetic clicks to accumulate");
        check(consume(), "an unchanged target accepts the tracked click");
        check(!AttackKeyController.hasPendingTrackedSyntheticAttacks(bot), "ownership ends after click frame");
        tick(bot);
        check(Minecraft.KEY.V() == 1, "a new eligible attack can queue after consumption");
        bot.onDisable();
        check(Minecraft.KEY.V() == 0, "disable removes an unconsumed owned click");

        reset(); bot = queued(); target(2);
        check(!consume(), "changing the crosshair target before consumption rejects the old click");
        check(!AttackKeyController.hasPendingTrackedSyntheticAttacks(bot), "rejection clears ownership");

        reset(); bot = queued();
        InputEventDispatcher.getInstance().focus.focused = false;
        check(!consume(), "focus loss before consumption rejects the click");
        reset(); bot = queued(); Minecraft.screen.open = true;
        check(!consume(), "opening a screen before consumption rejects the click");
        reset(); bot = queued(); gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled = false;
        check(!consume(), "disabled client input rejects the click");
        reset(); bot = queued(); AttackCooldownUtil.ready = false;
        check(!consume(), "cooldown changes are checked again at consumption");
        reset(); bot = queued(); Minecraft.world = new WorldClient();
        check(!consume(), "a different world rejects the click");
        reset(); bot = queued(); Minecraft.player = new EntityPlayerSP();
        check(!consume(), "a different player rejects the click");
        reset(); bot = queued(); Minecraft.KEY.bound = new Object();
        check(!consume(), "rebinding the key rejects the old click");

        reset(); bot = queued();
        Event.dispatch = () -> InputEventDispatcher.getInstance().focus.focused = false;
        check(!consume(), "the real click event rechecks state after its listeners");
        reset(); bot = queued();
        final Triggerbot eventBot = bot;
        Event.dispatch = () -> eventBot.onDisable();
        check(!consume(), "disabling during an in-flight click cancels its ownership");

        reset(); bot = queued();
        Minecraft.KEY.onTick(Minecraft.KEY.V() - 1);
        AttackKeyController.observeKeyConsumption(Minecraft.KEY.getObject(), true);
        AttackKeyController.beginAttackKeyClick();
        check(!new EventClickMouse().fire(), "eligible click reaches the prepared frame");
        AttackClickContext.enter();
        check(AttackKeyController.hasPendingTrackedSyntheticAttacks(bot), "ownership remains during pre-attack frame");
        bot.onDisable();
        check(AttackClickContext.isCurrentClickInvalid(), "disable invalidates an entered frame before controller attack");
        AttackClickContext.exit(); AttackKeyController.endAttackKeyClick();
        check(!AttackKeyController.hasPendingTrackedSyntheticAttacks(bot), "frame exit releases ownership");

        reset(); bot = queued();
        Minecraft.KEY.onTick(2); // one physical click behind Triggerbot
        bot.onWorldChange(new EventWorldChange());
        check(Minecraft.KEY.V() == 1 && consume(), "world change removes only Triggerbot's queued click");
        reset(); bot = queued();
        InputEventDispatcher.getInstance().focus.focused = false;
        tick(bot);
        check(Minecraft.KEY.V() == 0, "focus-loss tick removes the queued click");
        reset(); bot = queued();
        Minecraft.gameThread = false;
        bot.onDisable();
        check(Minecraft.KEY.V() == 1, "off-thread disable does not mutate vanilla's click counter");
        Minecraft.gameThread = true;
        check(!consume(), "off-thread canceled click is rejected at consumption");

        reset();
        bot = new Triggerbot();
        bot.requireMouseDown.value = true;
        bot.onKeyPress(new EventKeyPress()); // physical activation occupies this cycle
        tick(bot); tick(bot);
        check(Minecraft.KEY.V() == 1, "held physical activation can queue after its own input cycle");
        EventKeyPress release = new EventKeyPress(); release.down = false;
        ClientSettings.keyDown = false;
        bot.onKeyPress(release);
        check(Minecraft.KEY.V() == 0, "activation release cancels an unconsumed synthetic click");

        reset();
        bot = new Triggerbot();
        Minecraft.gameThread = false;
        tick(bot);
        check(Minecraft.KEY.V() == 0 && !Minecraft.tasks.isEmpty(), "off-thread request waits for the game thread");
        bot.onWorldChange(new EventWorldChange());
        Minecraft.gameThread = true;
        Minecraft.runTasks();
        check(Minecraft.KEY.V() == 0, "a queued request cannot survive world-change invalidation");

        reset();
        AttackKeyController.setConsumptionHookAvailable(false);
        bot = new Triggerbot(); tick(bot);
        check(Minecraft.KEY.V() == 0, "modern tracked attacks fail closed when the consumption hook is missing");
        reset();
        AttackKeyController.setAttackLoopHookAvailable(false);
        bot = new Triggerbot(); tick(bot);
        check(Minecraft.KEY.V() == 0, "modern tracked attacks fail closed when the attack-loop hook is missing");

        reset();
        Minecraft.KEY.onTick(1); // physical press ahead
        bot = new Triggerbot(); tick(bot);
        check(Minecraft.KEY.V() == 2, "tracked click can follow a preexisting physical press");
        target(2);
        check(consume(), "physical press ahead is not mistaken for the tracked click");
        check(!consume(), "the following stale tracked click is rejected");
        System.out.println("Triggerbot consumption: " + checks + " assertions passed (modeled game input)");
    }
}
