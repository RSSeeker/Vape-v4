import gg.vape.config.ClientSettings;
import gg.vape.event.impl.EventWorldChange;
import gg.vape.event.impl.SyntheticAttackRequestEvent;
import gg.vape.input.InputEventDispatcher;
import gg.vape.module.Mod;
import gg.vape.module.combat.SilentAura;
import gg.vape.module.combat.silentaura.KissRotationEngine;
import gg.vape.module.combat.silentaura.SilentAuraClicker;
import gg.vape.rotation.RotationControlClaim;
import gg.vape.unmap.ModeOption;
import gg.vape.unmap.ModeSelection;
import gg.vape.value.BooleanValue;
import gg.vape.value.ModeValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** The built handler is exercised with wrapper doubles; this is not a live game test. */
public final class SilentAuraLegacyInteractionTest {
    private static int checks;
    private static SilentAura aura;
    private static SilentAuraClicker clicker;
    private static EntityLivingBase target;
    private static void check(boolean ok,String message){++checks;if(!ok)throw new AssertionError(message);}
    private static Field field(String name)throws Exception{Field f=SilentAura.class.getDeclaredField(name);f.setAccessible(true);return f;}
    private static Object allocate(Class<?> type)throws Exception{
        Class<?> c=Class.forName("sun.misc.Unsafe");Field f=c.getDeclaredField("theUnsafe");f.setAccessible(true);
        Method allocate=c.getMethod("allocateInstance",Class.class);return allocate.invoke(f.get(null),type);
    }
    private static void reset()throws Exception{
        aura=(SilentAura)allocate(SilentAura.class);aura.enabled=true;
        clicker=new SilentAuraClicker();field("clicker").set(null,clicker);
        ForgeVersion.MC_1_7_10.legacy=true;
        gg.vape.module.none.ClientSettings.INSTANCE=new gg.vape.module.none.ClientSettings();
        ClientSettings.down=true;ClientSettings.unsupported=false;
        InputEventDispatcher.getInstance().focus.focused=true;
        Minecraft.world=new WorldClient();Minecraft.player=new EntityPlayerSP();
        Minecraft.player.world=Minecraft.world;Minecraft.screen=new GuiScreen();
        Minecraft.controller=new PlayerControllerMP();Minecraft.onControllerLookup=null;
        target=new EntityLivingBase(new Object());target.world=Minecraft.world;target.x=2;
        field("target").set(aura,target);field("readyToAttack").setBoolean(aura,true);
        field("requireMouseDown").set(aura,new BooleanValue(null,"hold",false));
        field("extraSwingDistance").set(aura,new NumberValue(null,"distance",1,0,3,"#.#",""));
        ModeOption center=new ModeOption("Center"),closest=new ModeOption("Closest");
        field("closestMode").set(aura,closest);
        aura.targetArea=new ModeValue(null,"area","area",center,new ModeSelection[]{center,closest});
        field("kissEngine").set(aura,new KissRotationEngine());
        field("rotationClaim").set(aura,new RotationControlClaim());
    }
    private static SyntheticAttackRequestEvent fire(Mod source){
        SyntheticAttackRequestEvent event=new SyntheticAttackRequestEvent(source);aura.onSyntheticAttack(event);return event;
    }
    private static void rejected(String message){
        SyntheticAttackRequestEvent event=fire(clicker);
        check(event.isCanceled() && Minecraft.controller.attacks==0 && Minecraft.player.swings==0,message);
    }
    public static void main(String[] args)throws Exception{
        reset();SyntheticAttackRequestEvent unrelated=fire(new Mod());
        check(!unrelated.isCanceled() && Minecraft.controller.attacks==0,"another module's synthetic click is untouched");
        SyntheticAttackRequestEvent own=fire(clicker);
        check(own.isCanceled() && Minecraft.controller.attacks==1 && Minecraft.controller.target==target
                && Minecraft.player.swings==1,"a valid aura-owned legacy click directly attacks its chosen target once");
        reset();ForgeVersion.MC_1_7_10.legacy=false;
        check(!fire(clicker).isCanceled() && Minecraft.controller.attacks==0,"non-legacy versions do not use the direct path");
        reset();own=new SyntheticAttackRequestEvent(clicker);own.setCancelled(true);aura.onSyntheticAttack(own);
        check(own.isCanceled() && Minecraft.controller.attacks==0,"an earlier cancellation is respected");
        reset();field("readyToAttack").setBoolean(aura,false);rejected("stale readiness is canceled without attacking");
        reset();field("target").set(aura,null);rejected("missing target cannot fall through to a crosshair click");
        reset();aura.enabled=false;rejected("disabled aura rejects its worker's stale request");
        reset();field("toggledOff").setBoolean(aura,true);rejected("pending toggle-off rejects the request");
        reset();field("breakingBlocks").setBoolean(aura,true);rejected("block breaking prevents direct attack");
        reset();gg.vape.module.none.ClientSettings.INSTANCE.enabled=false;rejected("disabled input prevents direct attack");
        reset();gg.vape.module.none.ClientSettings.INSTANCE=null;rejected("missing client settings fail closed");
        reset();InputEventDispatcher.getInstance().focus.focused=false;rejected("focus loss prevents direct attack");
        reset();Minecraft.screen.open=true;rejected("an open screen prevents direct attack");
        reset();target.world=new WorldClient();rejected("a target from a different world is rejected");
        reset();Minecraft.player.world=new WorldClient();rejected("a player from a different world is rejected");
        reset();target.x=10;rejected("an out-of-range target is rejected");
        reset();field("requireMouseDown").set(aura,new BooleanValue(null,"hold",true));ClientSettings.down=false;
        rejected("release of the required physical attack key rejects the request");
        reset();field("requireMouseDown").set(aura,new BooleanValue(null,"hold",true));ClientSettings.unsupported=true;
        rejected("an unsupported physical binding fails closed");
        reset();Minecraft.controller=null;own=fire(clicker);
        check(own.isCanceled() && Minecraft.player.swings==0,"missing controller does not swing or attack");
        reset();
        Minecraft.onControllerLookup=() -> Minecraft.world=new WorldClient();
        rejected("world changes during controller lookup are revalidated");
        reset();
        final SilentAura current=aura;
        Minecraft.onControllerLookup=() -> current.enabled=false;
        rejected("disable during controller lookup is revalidated");
        reset();
        Minecraft.onControllerLookup=() -> InputEventDispatcher.getInstance().focus.focused=false;
        rejected("focus changes during controller lookup are revalidated");
        reset();
        aura.onWorldChange(new EventWorldChange());
        rejected("world-change callback clears readiness and target");
        reset();aura.onDisable();
        rejected("disable callback clears readiness and target before later worker requests");
        System.out.println("SilentAura legacy ownership: "+checks+" assertions passed (built handler and client doubles)");
    }
}
