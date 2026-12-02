import gg.vape.event.impl.EventClickMouse;
import gg.vape.event.impl.EventKeyPress;
import gg.vape.event.impl.EventPostAttack;
import gg.vape.event.impl.EventPreTick;
import gg.vape.event.impl.SyntheticAttackRequestEvent;
import gg.vape.input.AttackClickContext;
import gg.vape.input.AttackKeyController;
import gg.vape.input.InputEventDispatcher;
import gg.vape.module.Mod;
import gg.vape.module.combat.AutoMace;
import gg.vape.module.combat.HitSwap;
import gg.vape.module.combat.automace.AutoMaceRotationController;
import gg.vape.module.none.ClientSettings;
import gg.vape.rotation.RotationManager;
import gg.vape.utils.AttackCooldownUtil;
import gg.vape.utils.RotationUtil;
import gg.vape.utils.TimerUtil;
import gg.vape.wrapper.impl.*;
import java.util.ArrayList;
import java.util.List;

/** Runs production AutoMace handlers with controllable ticks, inputs and attack completions.
 * These stubs do not model Minecraft's mappings, network packets, or server combat rules. */
public final class AutoMaceModuleTest {
    private static int checks;
    private static final List<AutoMace> stunModules = new ArrayList<AutoMace>();

    private static void check(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }

    private static void reset() {
        for (AutoMace module : stunModules) module.onDisable();
        stunModules.clear();
        Minecraft.player = new EntityPlayerSP();
        Minecraft.world = new WorldClient();
        Minecraft.player.inventory.slots[0] = new ItemStack(new Sword());
        Minecraft.player.inventory.slots[1] = new ItemStack(new Axe());
        Minecraft.player.inventory.slots[2] = new ItemStack(new Mace());
        Minecraft.screen.open = false;
        InputEventDispatcher.getInstance().focus.focused = true;
        ClientSettings.INSTANCE.inputEnabled = true;
        RotationUtil.smash = true;
        AttackCooldownUtil.ready = true;
        TimerUtil.now = 0;
        AttackKeyController.reset();
        RotationManager.INSTANCE.setController(null);
        RotationManager.INSTANCE.hit = RayTraceResult.miss();
    }

    private static EntityOtherPlayerMP target(int id, boolean shielded) {
        EntityOtherPlayerMP target = new EntityOtherPlayerMP();
        target.id = id;
        target.blocking = shielded;
        return target;
    }

    private static void hit(Entity target) {
        RotationManager.INSTANCE.hit = new RayTraceResult(RayTraceResult_type.entity(), target);
    }

    private static AutoMace stunModule() {
        AutoMace module = new AutoMace();
        module.stunSlam.value = true;
        stunModules.add(module);
        return module;
    }

    private static EventKeyPress attack(AutoMace module) {
        EventKeyPress event = new EventKeyPress();
        module.onKeyPress(event);
        return event;
    }

    private static void tick(AutoMace module) {
        ++Minecraft.player.ticks;
        module.onTick(new EventPreTick());
    }

    private static void observed(AutoMace module, Entity target) {
        AttackClickContext.prepareNextClick(module);
        AttackClickContext.enter();
        AttackClickContext.enterControllerAttack();
        try {
            module.onPostAttack(new EventPostAttack(target.getObject()));
        } finally {
            AttackClickContext.exitControllerAttack(); AttackClickContext.exit();
        }
    }

    private static void testStunSlamLifecycle() {
        reset();
        AutoMace module = stunModule();
        EntityOtherPlayerMP target = target(7, true);
        hit(target);
        AttackKeyController.defer = true;
        final boolean[] marked = {false};
        AttackKeyController.duringEvent = () -> marked[0] = module.isSyntheticAttackInProgress();
        check(attack(module).canceled && Minecraft.player.inventory.v() == 1,
                "swapping to an axe cancels the original action and selects the axe");
        check(AttackKeyController.requests == 1 && AttackKeyController.presses == 0,
                "the axe action remains queued until the executor runs");
        observed(module, target);
        check(AttackKeyController.requests == 1 && Minecraft.player.inventory.v() == 1,
                "a different click cannot authorize a still-pending axe request");
        tick(module);
        check(AttackKeyController.requests == 1 && Minecraft.player.inventory.v() == 1,
                "a pending axe action cannot schedule a follow-up or restore early");
        AttackKeyController.runDeferred();
        check(marked[0] && AttackKeyController.presses == 1,
                "follow-up marker is visible when the queued axe event is dispatched");
        EventClickMouse axeClick = new EventClickMouse();
        module.onClickMouse(axeClick);
        check(!axeClick.canceled, "the accepted axe click passes input-loop revalidation");
        tick(module);
        check(AttackKeyController.requests == 1, "a synthetic press alone does not authorize the slam");
        EntityOtherPlayerMP replacement = target(7, true);
        observed(module, replacement);
        tick(module);
        check(AttackKeyController.requests == 1, "a different entity with a reused id does not authorize the slam");
        module.onPostAttack(new EventPostAttack(target.getObject()));
        check(AttackKeyController.requests == 1, "an unrelated direct controller attack cannot trigger the slam");
        AttackClickContext.enter(); AttackClickContext.enterControllerAttack();
        try { module.onPostAttack(new EventPostAttack(target.getObject())); }
        finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
        check(AttackKeyController.requests == 1, "an unrelated same-target click cannot stand in for the tracked axe click");
        AttackClickContext.prepareNextClick(module); AttackClickContext.enter();
        AttackClickContext.enterControllerAttack(); AttackClickContext.enterControllerAttack();
        try { module.onPostAttack(new EventPostAttack(target.getObject())); }
        finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
        check(AttackKeyController.requests == 1, "a nested same-target controller attack cannot advance the axe phase");
        observed(module, target);
        check(AttackKeyController.requests == 2 && AttackKeyController.presses == 1
                && Minecraft.player.inventory.v() == 2, "the confirmed axe click queues the mace follow-up immediately");
        marked[0] = false;
        AttackKeyController.runDeferred();
        check(marked[0] && AttackKeyController.presses == 2,
                "the actual follow-up dispatch retains the recursion guard");
        tick(module);
        tick(module);
        tick(module);
        check(Minecraft.player.inventory.v() == 2, "an accepted mace key is not yet a completed slam");
        observed(module, target);
        check(Minecraft.player.inventory.v() == 0, "the local mace attack immediately restores the original slot");
    }

    private static void testHeldAxeSlam() {
        reset();
        AutoMace module = stunModule();
        EntityOtherPlayerMP target = target(6, true);
        hit(target);
        Minecraft.player.inventory.g(1);
        check(!attack(module).canceled && AttackKeyController.requests == 0,
                "the held axe's original click is not replaced");
        AttackKeyController.duringEvent = () -> {
            try {
                java.lang.reflect.Field phase=AutoMace.class.getDeclaredField("stunSlamFollowupPending");
                phase.setAccessible(true);
                check(!phase.getBoolean(module), "mace phase is published before an inline follow-up request");
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        };
        AttackClickContext.enter(); AttackClickContext.enterControllerAttack();
        try { module.onPostAttack(new EventPostAttack(target.getObject())); }
        finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
        check(AttackKeyController.requests == 1 && AttackKeyController.presses == 1
                && Minecraft.player.inventory.v() == 2,
                "a completed held-axe click immediately presses the mace follow-up");
        AttackKeyController.duringEvent = null;
        tick(module);
        tick(module);
        tick(module);
        check(Minecraft.player.inventory.v() == 2, "held-axe mode retains the mace while its click is pending");
        observed(module, target);
        check(Minecraft.player.inventory.v() == 1, "the held-axe slot is restored as soon as the mace call completes");
    }

    private static void testMissingAndRejectedAxe() {
        reset();
        AutoMace module = stunModule();
        EntityOtherPlayerMP target = target(8, true);
        hit(target);
        Minecraft.player.inventory.g(1);
        check(!attack(module).canceled && AttackKeyController.requests == 0,
                "an already-held axe leaves the original click intact");
        for (int i = 0; i < 7; ++i) tick(module);
        check(AttackKeyController.requests == 0 && Minecraft.player.inventory.v() == 1,
                "a missing local axe event times out without a slam");

        reset();
        module = stunModule();
        target = target(9, true);
        hit(target);
        AttackKeyController.defer = true;
        AttackKeyController.accept = false;
        attack(module);
        AttackKeyController.runDeferred();
        tick(module);
        observed(module, target);
        tick(module);
        check(AttackKeyController.requests == 1 && AttackKeyController.presses == 0
                && Minecraft.player.inventory.v() == 0, "a rejected axe action aborts and restores");

        reset();
        module = stunModule();
        target = target(10, true);
        hit(target);
        AttackKeyController.defer = true;
        attack(module);
        Minecraft.player.inventory.slots[1] = new ItemStack(new Sword());
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "replacing the item in the same slot rejects the queued axe action");

        reset();
        module = stunModule();
        target = target(10, true);
        hit(target);
        AttackKeyController.defer = true;
        attack(module);
        module.stunSlam.value = false;
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "disabling stun slam invalidates its queued axe action");

        reset();
        module = stunModule();
        target = target(10, true);
        hit(target);
        AttackKeyController.defer = true;
        attack(module);
        AttackKeyController.runDeferred();
        tick(module);
        RotationUtil.smash = false;
        observed(module, target);
        check(AttackKeyController.requests == 1 && Minecraft.player.inventory.v() == 0,
                "smash-only prevents a follow-up once smash readiness is lost");
    }

    private static void testConsumptionTimeRevalidation() {
        reset();
        AutoMace module = stunModule();
        EntityOtherPlayerMP target = target(17, true);
        hit(target);
        attack(module); // the synthetic axe key has been pressed, but not consumed
        hit(target(18, true));
        EventClickMouse click = new EventClickMouse();
        module.onClickMouse(click);
        check(click.canceled && AttackKeyController.requests == 1 && Minecraft.player.inventory.v() == 0,
                "a changed target cancels an already-pressed axe click before vanilla consumes it");

        reset();
        module = stunModule();
        hit(target);
        attack(module);
        observed(module, target); // the mace key is pressed inline
        hit(target(18, true));
        click = new EventClickMouse();
        module.onClickMouse(click);
        check(click.canceled && AttackKeyController.requests == 2 && Minecraft.player.inventory.v() == 0,
                "a changed target cancels an already-pressed mace follow-up before consumption");
    }

    private static void testImmediateCompletion() {
        reset();
        AutoMace module = stunModule();
        hit(target(19, true));
        check(attack(module).canceled && AttackKeyController.presses == 1,
                "an inline accepted axe action completes without waiting for the executor");
        int releases = AttackKeyController.releases;
        module.onDisable();
        check(AttackKeyController.releases > releases && Minecraft.player.inventory.v() == 0,
                "disable releases an inline press and restores its slot");

        reset();
        module = stunModule();
        hit(target(19, true));
        AttackKeyController.accept = false;
        check(attack(module).canceled && AttackKeyController.presses == 0,
                "a canceled inline synthetic event does not press");
        tick(module);
        check(Minecraft.player.inventory.v() == 0, "a rejected inline action is restored on the next tick");
    }

    private static void testInvalidationAndRestoration() {
        reset();
        AutoMace module = stunModule();
        EntityOtherPlayerMP first = target(11, true);
        hit(first);
        AttackKeyController.defer = true;
        attack(module);
        hit(target(11, true));
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "a different target with the same id rejects the queued action");

        reset();
        module = stunModule();
        hit(first);
        AttackKeyController.defer = true;
        attack(module);
        Minecraft.player.inventory.g(8);
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 8,
                "a manual slot change is not attacked with or overwritten");

        reset();
        module = stunModule();
        hit(first);
        AttackKeyController.defer = true;
        attack(module);
        Minecraft.world = new WorldClient();
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "world replacement invalidates a queued action even if the player remains");

        reset();
        module = stunModule();
        hit(first);
        AttackKeyController.defer = true;
        attack(module);
        EntityPlayerSP replacement = new EntityPlayerSP();
        replacement.inventory.g(1);
        Minecraft.player = replacement;
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && replacement.inventory.v() == 1,
                "a replacement player is never given the old player's original slot");

        reset();
        module = stunModule();
        hit(first);
        AttackKeyController.defer = true;
        attack(module);
        InputEventDispatcher.getInstance().focus.focused = false;
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "focus loss rejects and restores the pending swap");

        reset();
        module = new AutoMace();
        module.attack.value = true;
        Minecraft.player.inventory.g(2);
        hit(first);
        AttackKeyController.defer = true;
        TimerUtil.now = 100;
        tick(module);
        check(AttackKeyController.requests == 1, "automatic held-mace action is queued without a swap");
        InputEventDispatcher.getInstance().focus.focused = false;
        tick(module);
        InputEventDispatcher.getInstance().focus.focused = true;
        AttackKeyController.runDeferred();
        check(AttackKeyController.presses == 0, "observed focus loss invalidates a no-swap queued action");

        reset();
        module = stunModule();
        hit(first);
        AttackKeyController.defer = true;
        attack(module);
        module.enabled = false;
        module.onDisable();
        AttackKeyController.runDeferred();
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "disable invalidates the request and restores its slot");

        reset();
        final AutoMace reentrant = stunModule();
        hit(first);
        AttackKeyController.defer = true;
        attack(reentrant);
        AttackKeyController.duringEvent = () -> { reentrant.enabled = false; reentrant.onDisable(); };
        AttackKeyController.runDeferred();
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "disabling inside a synthetic event is revalidated before pressing");

        reset();
        module = stunModule();
        hit(first);
        AttackKeyController.defer = true;
        attack(module);
        AttackKeyController.duringEvent = () -> hit(target(12, true));
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "a target changed by an event listener is revalidated before pressing");

        reset();
        module = stunModule();
        hit(first);
        AttackKeyController.defer = true;
        attack(module);
        for (int i = 0; i < 5; ++i) tick(module);
        AttackKeyController.runDeferred();
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "a stalled executor times out and its later callback cannot press");
    }

    private static void testSyntheticWorldSelection() {
        reset();
        Minecraft.player.y = 10;
        Minecraft.player.previousY = 11;
        EntityOtherPlayerMP nearer = target(30, false);
        nearer.x = 1;
        nearer.y = 7.1;
        nearer.height = 0.2;
        EntityOtherPlayerMP farther = target(31, false);
        farther.x = 3.1;
        farther.y = 10;
        Minecraft.world.entities.add(nearer);
        Minecraft.world.entities.add(farther);
        AutoMace module = new AutoMace();
        module.aim.value = true;
        tick(module);
        AutoMaceRotationController controller = RotationManager.INSTANCE.getActiveController();
        check(controller != null && controller.target.getObject() == farther && controller.direct,
                "an unreachable nearer synthetic-world entity does not mask a directly reachable one");
        nearer.height = 1.8;
        tick(module);
        controller = RotationManager.INSTANCE.getActiveController();
        check(controller != null && controller.target.getObject() == nearer && controller.direct,
                "the nearer candidate wins once it is directly reachable");
        RotationUtil.smash = false;
        tick(module);
        controller = RotationManager.INSTANCE.getActiveController();
        check(controller != null && controller.target.getObject() == nearer
                && !controller.direct && controller.predictionValid && controller.predictionTick == 1,
                "a valid simulated impact can select a candidate without direct reach");
        Minecraft.screen.open = true;
        tick(module);
        check(RotationManager.INSTANCE.getActiveController() == null,
                "opening a screen releases the AutoMace rotation controller immediately");
    }

    private static void testHitSwapInteroperability() {
        reset();
        EntityOtherPlayerMP target = target(14, true);
        hit(target);
        HitSwap ordinarySwap = new HitSwap();
        SyntheticAttackRequestEvent ordinary = new SyntheticAttackRequestEvent(new Mod());
        ordinarySwap.onSyntheticAttack(ordinary);
        check(ordinary.isCanceled(), "HitSwap would intercept an ordinary synthetic action in this setup");
        ordinarySwap.onDisable();
        AttackKeyController.reset();

        AutoMace module = stunModule();
        HitSwap hitSwap = new HitSwap();
        AttackKeyController.defer = true;
        final int[] passed = {0};
        AttackKeyController.duringEvent = () -> {
            SyntheticAttackRequestEvent event = new SyntheticAttackRequestEvent(module);
            hitSwap.onSyntheticAttack(event);
            if (event.isCanceled()) AttackKeyController.accept = false;
            else ++passed[0];
        };
        attack(module);
        AttackKeyController.runDeferred();
        tick(module);
        observed(module, target);
        tick(module);
        AttackKeyController.runDeferred();
        check(passed[0] == 2 && AttackKeyController.presses == 2,
                "HitSwap leaves both guarded AutoMace synthetic phases alone");

        reset();
        hit(target);
        AutoMace ordinaryAuto = new AutoMace();
        ordinaryAuto.attack.value = true;
        HitSwap otherSwap = new HitSwap();
        AttackKeyController.defer = true;
        AttackKeyController.duringEvent = () -> {
            SyntheticAttackRequestEvent event = new SyntheticAttackRequestEvent(ordinaryAuto);
            otherSwap.onSyntheticAttack(event);
            if (event.isCanceled()) AttackKeyController.accept = false;
        };
        TimerUtil.now = 100;
        tick(ordinaryAuto);
        AttackKeyController.runDeferred();
        check(AttackKeyController.presses == 1 && Minecraft.player.inventory.v() == 2,
                "HitSwap cannot replace an AutoMace-owned automatic mace swap");
        ordinaryAuto.attack.value = false;
        tick(ordinaryAuto);
        tick(ordinaryAuto);
        tick(ordinaryAuto);
        check(Minecraft.player.inventory.v() == 0, "the guarded automatic swap restores its original slot");
    }

    private static void testSharedStunOwnership() {
        reset();
        EntityOtherPlayerMP target = target(61, true);
        hit(target);
        AutoMace auto = stunModule();
        HitSwap swap = new HitSwap();
        swap.stunSlam.value = true;
        AttackKeyController.defer = true;
        EventKeyPress first = attack(auto);
        swap.onKeyPress(first);
        check(first.canceled && AttackKeyController.requests == 1 && Minecraft.player.inventory.v() == 1,
                "AutoMace's owned axe sequence is not replaced by HitSwap");
        SyntheticAttackRequestEvent extra = new SyntheticAttackRequestEvent(new Mod());
        auto.onSyntheticAttack(extra);
        check(extra.isCanceled(), "unrelated synthetic input is suppressed while AutoMace owns the slam");
        AttackKeyController.runDeferred();
        observed(auto, target);
        AttackClickContext.enter();
        AttackClickContext.enterControllerAttack();
        try { swap.onPostAttack(new EventPostAttack(target.getObject())); }
        finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
        check(AttackKeyController.requests == 2 && Minecraft.player.inventory.v() == 2,
                "only AutoMace schedules the follow-up for its owned axe event");
        AttackKeyController.runDeferred();
        auto.onDisable();
        swap.onDisable();

        reset();
        hit(target);
        auto = stunModule();
        auto.attack.value = true;
        swap = new HitSwap();
        swap.stunSlam.value = true;
        Minecraft.player.inventory.g(1);
        AttackKeyController.defer = true;
        EventKeyPress held = new EventKeyPress();
        swap.onKeyPress(held);
        auto.onKeyPress(held);
        check(!held.canceled && AttackKeyController.requests == 0 && Minecraft.player.inventory.v() == 1,
                "HitSwap owns the held-axe click without a competing AutoMace swap");
        AttackClickContext.enter();
        AttackClickContext.enterControllerAttack();
        try {
            swap.onPostAttack(new EventPostAttack(target.getObject()));
            auto.onPostAttack(new EventPostAttack(target.getObject()));
        } finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
        check(AttackKeyController.requests == 1 && Minecraft.player.inventory.v() == 2,
                "HitSwap alone queues the held-axe follow-up");
        tick(auto);
        check(AttackKeyController.requests == 1,
                "AutoMace automatic attack cannot inject while HitSwap owns the sequence");
        AttackKeyController.runDeferred();
        check(AttackKeyController.presses == 1, "the owned follow-up remains valid");
        swap.onDisable();
        auto.onDisable();
    }

    private static void testAutomaticStartupAndPhysicalDedup() throws Exception {
        reset();
        AutoMace module = new AutoMace();
        module.attack.value = true;
        Minecraft.player.inventory.g(2);
        EntityOtherPlayerMP rechargeTarget=target(55, false);
        java.lang.reflect.Method readiness=AutoMace.class.getDeclaredMethod("isAutoAttackReady",EntityPlayerSP.class,EntityLivingBase.class,float.class);
        readiness.setAccessible(true);
        RotationUtil.smash=false;
        AttackCooldownUtil.ready=false;
        check(!((Boolean)readiness.invoke(module,Minecraft.player,rechargeTarget,0f)), "non-smash attacks respect recharge by default");
        module.ignoreRecharge.value=true;
        check((Boolean)readiness.invoke(module,Minecraft.player,rechargeTarget,0f), "AutoMace can explicitly skip recharge waiting");
        module.ignoreRecharge.value=false;
        RotationUtil.smash=true;
        AttackCooldownUtil.ready=true;
        hit(rechargeTarget);
        tick(module);
        check(AttackKeyController.requests == 1, "automatic attack starts on the first eligible tick at time zero");
        module.onDisable();

        reset();
        module = new AutoMace();
        module.attack.value = true;
        Minecraft.player.inventory.g(2);
        hit(target(56, false));
        check(!attack(module).canceled, "a held-mace physical click remains intact");
        tick(module);
        check(AttackKeyController.requests == 0, "physical attack is not duplicated in its input cycle");
        tick(module);
        check(AttackKeyController.requests == 1, "automatic attack resumes without a wall-clock wait");
        module.onDisable();
    }

    private static void testAutomaticStunSlam() {
        reset();
        AutoMace module = stunModule();
        module.attack.value = true;
        EntityOtherPlayerMP target = target(15, true);
        hit(target);
        AttackKeyController.defer = true;
        TimerUtil.now = 100;
        tick(module);
        check(AttackKeyController.requests == 1 && Minecraft.player.inventory.v() == 1,
                "automatic stun starts by queueing the axe action");
        module.attack.value = false;
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "turning automatic attack off rejects its deferred axe action");

        reset();
        module = stunModule();
        module.attack.value = true;
        hit(target);
        AttackKeyController.defer = true;
        TimerUtil.now = 100;
        tick(module);
        Minecraft.player.previousY = Minecraft.player.y;
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "automatic attack is rechecked for falling at execution");

        reset();
        module = stunModule();
        module.attack.value = true;
        hit(target);
        AttackKeyController.defer = true;
        TimerUtil.now = 100;
        tick(module);
        AttackKeyController.runDeferred();
        tick(module);
        module.attack.value = false;
        observed(module, target);
        check(AttackKeyController.requests == 1 && Minecraft.player.inventory.v() == 0,
                "automatic slam aborts when its setting is turned off before the axe completes");

        reset();
        module = stunModule();
        module.attack.value = true;
        hit(target);
        AttackKeyController.defer = true;
        TimerUtil.now = 100;
        tick(module);
        AttackKeyController.runDeferred();
        tick(module);
        observed(module, target);
        tick(module);
        check(AttackKeyController.requests == 2 && Minecraft.player.inventory.v() == 2,
                "automatic slam queues its follow-up after a local axe event");
        module.attack.value = false;
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 1 && Minecraft.player.inventory.v() == 0,
                "a queued automatic follow-up is invalidated if automatic attack is turned off");

        reset();
        module = stunModule();
        module.attack.value = true;
        hit(target);
        AttackKeyController.defer = true;
        TimerUtil.now = 100;
        tick(module);
        AttackKeyController.runDeferred();
        tick(module);
        observed(module, target);
        tick(module);
        RotationUtil.smash = false;
        AttackKeyController.runDeferred();
        tick(module);
        check(AttackKeyController.presses == 1 && Minecraft.player.inventory.v() == 0,
                "a queued smash-only follow-up rechecks smash readiness at execution");
    }

    public static void main(String[] args) throws Exception {
        testStunSlamLifecycle();
        testHeldAxeSlam();
        testMissingAndRejectedAxe();
        testConsumptionTimeRevalidation();
        testImmediateCompletion();
        testInvalidationAndRestoration();
        testSyntheticWorldSelection();
        testHitSwapInteroperability();
        testSharedStunOwnership();
        testAutomaticStartupAndPhysicalDedup();
        testAutomaticStunSlam();
        System.out.println("AutoMace module: " + checks + " headless integration assertions passed");
    }
}
