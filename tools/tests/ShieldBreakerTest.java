import gg.vape.event.impl.EventClickMouse;
import gg.vape.event.impl.EventKeyPress;
import gg.vape.event.impl.EventPostAttack;
import gg.vape.event.impl.EventPreTick;
import gg.vape.input.AttackClickContext;
import gg.vape.input.AttackKeyController;
import gg.vape.input.InputEventDispatcher;
import gg.vape.module.Mod;
import gg.vape.module.combat.CombatSwapCoordinator;
import gg.vape.module.combat.ShieldBreaker;
import gg.vape.module.none.ClientSettings;
import gg.vape.rotation.RotationManager;
import gg.vape.value.BooleanValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.*;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** Real module, fake game/client execution. Not a server shield-break test. */
public final class ShieldBreakerTest {
    private static int checks;
    private static final List<ShieldBreaker> modules = new ArrayList<ShieldBreaker>();
    private static void check(boolean ok, String message) { ++checks; if (!ok) throw new AssertionError(message); }
    private static Object value(ShieldBreaker module, String name) throws Exception {
        Field field = ShieldBreaker.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(module);
    }
    private static void number(ShieldBreaker module, String name, double n) throws Exception {
        ((NumberValue)value(module, name)).value = n;
    }
    private static void flag(ShieldBreaker module, String name, boolean b) throws Exception {
        ((BooleanValue)value(module, name)).value = b;
    }
    private static void reset() {
        for (ShieldBreaker module : modules) module.onDisable();
        modules.clear();
        Minecraft.player = new EntityPlayerSP();
        Minecraft.world = new WorldClient();
        Minecraft.player.inventory.slots[0] = new ItemStack(new Sword());
        Minecraft.player.inventory.slots[1] = new ItemStack(new Axe());
        Minecraft.screen.open = false;
        InputEventDispatcher.getInstance().focus.focused = true;
        ClientSettings.INSTANCE.inputEnabled = true;
        ForgeVersion.MC_1_20_6.modern = true;
        AttackKeyController.reset();
        RotationManager.INSTANCE.hit = RayTraceResult.miss();
    }
    private static ShieldBreaker module() { ShieldBreaker module = new ShieldBreaker(); modules.add(module); return module; }
    private static EntityOtherPlayerMP target(int id, boolean shielded) {
        EntityOtherPlayerMP target = new EntityOtherPlayerMP(); target.id = id; target.blocking = shielded; return target;
    }
    private static void hit(Entity target) { RotationManager.INSTANCE.hit = new RayTraceResult(RayTraceResult_type.entity(), target); }
    private static EventKeyPress attack(ShieldBreaker module) { EventKeyPress event = new EventKeyPress(); module.onKeyPress(event); return event; }
    private static void tick(ShieldBreaker module) { module.onTick(new EventPreTick()); }
    private static void observed(ShieldBreaker module, Entity target) {
        AttackClickContext.prepareNextClick(module);
        AttackClickContext.enter();
        AttackClickContext.enterControllerAttack();
        try { module.onPostAttack(new EventPostAttack(target.getObject())); }
        finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
    }
    private static void testImmediateAndConfiguredDelays() throws Exception {
        reset(); ShieldBreaker module = module(); EntityOtherPlayerMP target = target(1, true); hit(target);
        check(((NumberValue)value(module,"swapDelay")).value == 0 && ((NumberValue)value(module,"swapBackDelay")).value == 0,
                "new defaults have no configured swap delay");
        check(attack(module).canceled && AttackKeyController.requests == 1 && AttackKeyController.presses == 1
                && Minecraft.player.inventory.v() == 1, "default activation immediately selects and presses the axe");
        tick(module);
        check(Minecraft.player.inventory.v() == 1, "an accepted key press is not a completed axe attack");
        EventClickMouse click = new EventClickMouse(); module.onClickMouse(click);
        check(!click.canceled, "unchanged axe click passes consumption-time validation");
        module.onPostAttack(new EventPostAttack(target.getObject()));
        check(Minecraft.player.inventory.v() == 1, "an unrelated direct controller attack is not the queued click");
        AttackClickContext.enter(); AttackClickContext.enterControllerAttack();
        try { module.onPostAttack(new EventPostAttack(target.getObject())); }
        finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
        check(Minecraft.player.inventory.v() == 1, "an untracked same-target click does not complete the queued axe");
        AttackClickContext.prepareNextClick(module); AttackClickContext.enter();
        AttackClickContext.enterControllerAttack(); AttackClickContext.enterControllerAttack();
        try { module.onPostAttack(new EventPostAttack(target.getObject())); }
        finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
        check(Minecraft.player.inventory.v() == 1, "a nested direct controller attack does not complete the queued axe");
        observed(module, target);
        check(Minecraft.player.inventory.v() == 0, "zero swap-back delay restores after the local axe call");

        reset(); module = module(); hit(target); number(module,"swapDelay",3); number(module,"swapBackDelay",2);
        attack(module); tick(module); tick(module);
        check(AttackKeyController.requests == 0 && Minecraft.player.inventory.v() == 1,
                "an explicitly configured attack delay is respected");
        tick(module);
        check(AttackKeyController.requests == 1 && AttackKeyController.presses == 1,
                "configured attack delay ends on its requested tick");
        observed(module, target);
        tick(module);
        check(Minecraft.player.inventory.v() == 1, "configured swap-back delay is retained");
        tick(module);
        check(Minecraft.player.inventory.v() == 0, "configured swap-back delay restores on its requested tick");

        reset(); module = module(); hit(target); ForgeVersion.MC_1_20_6.modern = false;
        attack(module);
        module.onPostAttack(new EventPostAttack(target.getObject()));
        check(Minecraft.player.inventory.v() == 0,
                "legacy clients without a scoped click hook still restore after the same-target attack");
    }
    private static void testDeferredAndInvalidation() {
        reset(); ShieldBreaker module = module(); EntityOtherPlayerMP target = target(10,true); hit(target);
        AttackKeyController.defer = true;
        attack(module);
        for (int i=0;i<3;i++) tick(module);
        check(AttackKeyController.requests == 1 && AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 1,
                "queued request neither restores early nor duplicates");
        AttackKeyController.runDeferred(); tick(module);
        check(AttackKeyController.presses == 1 && Minecraft.player.inventory.v() == 1,
                "accepted queued press still waits for the local attack");
        observed(module,target);
        check(Minecraft.player.inventory.v() == 0, "observed deferred hit restores safely");

        reset(); module = module(); hit(target); AttackKeyController.defer = true;
        attack(module); hit(target(11,true)); AttackKeyController.runDeferred(); tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "target change rejects the queued hit");

        reset(); module = module(); hit(target); AttackKeyController.defer = true;
        attack(module); Minecraft.player.inventory.g(8); AttackKeyController.runDeferred(); tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 8,
                "manual slot change is not overwritten");

        reset(); module = module(); hit(target); AttackKeyController.defer = true;
        attack(module); Minecraft.world = new WorldClient(); AttackKeyController.runDeferred(); tick(module);
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "world replacement invalidates a queued hit");

        reset(); module = module(); hit(target); AttackKeyController.defer = true;
        attack(module); module.onDisable(); AttackKeyController.runDeferred();
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "disable invalidates the pending ticket");

        reset(); module = module(); hit(target); AttackKeyController.defer = true;
        attack(module); for(int i=0;i<5;i++) tick(module); AttackKeyController.runDeferred();
        check(AttackKeyController.presses == 0 && Minecraft.player.inventory.v() == 0,
                "stalled executor times out and its late request cannot press");

        reset(); module = module(); hit(target); AttackKeyController.accept = false;
        check(attack(module).canceled && AttackKeyController.requests == 1 && AttackKeyController.presses == 0
                && Minecraft.player.inventory.v() == 0, "rejected synthetic request restores immediately");

        reset(); module = module(); hit(target); attack(module); hit(target(12,true));
        EventClickMouse click = new EventClickMouse(); module.onClickMouse(click);
        check(click.canceled && Minecraft.player.inventory.v() == 0,
                "a target change after pressing but before consumption cancels the vanilla click");

        reset(); module = module(); hit(target); attack(module);
        for(int i=0;i<7;i++) tick(module);
        check(Minecraft.player.inventory.v() == 0 && AttackKeyController.requests == 1,
                "a missing/canceled local attack times out rather than restoring early or double-clicking");
    }
    private static void testDoubleClickAndCoordination() throws Exception {
        reset(); ShieldBreaker module = module(); EntityOtherPlayerMP target = target(20,true); hit(target); flag(module,"doubleClick",true);
        attack(module); observed(module,target);
        check(AttackKeyController.requests == 2 && AttackKeyController.presses == 2 && Minecraft.player.inventory.v() == 1,
                "double click queues only after the first local axe call, with no added tick");
        observed(module,target);
        check(Minecraft.player.inventory.v() == 0, "double-click mode holds the axe through the second local attack");

        reset(); module = module(); hit(target); flag(module,"doubleClick",true); Minecraft.player.inventory.g(1);
        check(!attack(module).canceled && AttackKeyController.requests == 0, "held axe leaves the original attack intact");
        AttackClickContext.enter(); AttackClickContext.enterControllerAttack();
        try { module.onPostAttack(new EventPostAttack(target.getObject())); }
        finally { AttackClickContext.exitControllerAttack(); AttackClickContext.exit(); }
        check(AttackKeyController.requests == 1 && AttackKeyController.presses == 1 && Minecraft.player.inventory.v() == 1,
                "held axe immediately follows the observed first attack");
        observed(module,target);
        check(Minecraft.player.inventory.v() == 1, "held-axe double click retains its original slot");

        reset(); module = module(); hit(target); flag(module,"doubleClick",true);
        attack(module); AttackKeyController.defer = true; observed(module,target);
        flag(module,"doubleClick",false); AttackKeyController.runDeferred(); tick(module);
        check(AttackKeyController.presses == 1 && Minecraft.player.inventory.v() == 0,
                "turning off double click invalidates the deferred second action");

        reset(); module = module(); hit(target); Mod owner = new Mod();
        check(CombatSwapCoordinator.tryAcquire(owner), "another swap can hold the coordinator");
        check(!attack(module).canceled && AttackKeyController.requests == 0 && Minecraft.player.inventory.v() == 0,
                "ShieldBreaker does not replace another module's swap");
        CombatSwapCoordinator.release(owner);
        check(attack(module).canceled && AttackKeyController.requests == 1,
                "ShieldBreaker can act as soon as the other swap finishes");
    }
    public static void main(String[] args) throws Exception {
        testImmediateAndConfiguredDelays();
        testDeferredAndInvalidation();
        testDoubleClickAndCoordination();
        System.out.println("ShieldBreaker: " + checks + " headless integration assertions passed");
    }
}
