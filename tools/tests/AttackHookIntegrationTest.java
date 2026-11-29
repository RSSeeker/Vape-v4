import fixture.AttackProbe;
import fixture.Game;
import fixture.GameMode;
import fixture.Result;
import gg.vape.Vape;
import gg.vape.asm.transform.impl.PlayerControllerMPTransformer;
import gg.vape.event.EventBus;
import gg.vape.event.EventHandler;
import gg.vape.event.EventListener;
import gg.vape.event.impl.EventClickMouse;
import gg.vape.event.impl.EventPostAttack;
import gg.vape.event.impl.EventPreAttack;
import gg.vape.input.AttackClickContext;
import gg.vape.input.AttackKeyController;
import gg.vape.module.Mod;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.mapping.MappedClasses;
import gg.vape.mapping.MappingMethod;
import gg.vape.mapping.MinecraftTickEventMappingTask;
import gg.vape.mapping.PlayerControllerMPEventMappingTask;
import gg.vape.runtime.ClassBytecodeCache;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Runs transformed fixture bytecode and the real event bus, not a game client. */
public final class AttackHookIntegrationTest {
    private static int checks;
    private static void check(boolean ok,String message){++checks;if(!ok)throw new AssertionError(message+" trace="+AttackProbe.trace);}
    private static MappingMethod method(Class<?> owner,String name,String desc){return new MappingMethod(owner,name,desc);}
    public static final class Listener implements EventListener {
        boolean cancelClick,cancelAttack;
        @EventHandler public void click(EventClickMouse event){AttackProbe.trace.add("click");if(cancelClick)event.setCancelled(true);}
        @EventHandler public void pre(EventPreAttack event){
            AttackProbe.trace.add("pre");
            check(event.getTarget().getObject()==AttackProbe.target,"pre hook passes exact target");
            if(cancelAttack)event.setCancelled(true);
        }
        @EventHandler public void post(EventPostAttack event){
            AttackProbe.trace.add("post");
            check(event.getTarget().getObject()==AttackProbe.target,"post hook passes exact target");
            check(AttackClickContext.isInsideClick(),"post is inside accepted startAttack");
        }
    }
    private static final class Child extends ClassLoader {
        final Map<String,byte[]> classes=new HashMap<String,byte[]>();
        Child(byte[] game,byte[] mode){super(AttackHookIntegrationTest.class.getClassLoader());classes.put("fixture.Game",game);classes.put("fixture.GameMode",mode);}
        @Override protected synchronized Class<?> loadClass(String n,boolean resolve)throws ClassNotFoundException {
            if(!classes.containsKey(n))return super.loadClass(n,resolve);
            Class<?> c=findLoadedClass(n);if(c==null){byte[] b=classes.get(n);c=defineClass(n,b,0,b.length);}if(resolve)resolveClass(c);return c;
        }
    }
    public static void main(String[] args)throws Exception {
        MappedClasses.ld=GameMode.class;MappedClasses.uP=Game.class;MappedClasses.zr=Result.class;
        Vape.INSTANCE.mappings.hj.i=method(GameMode.class,"attack","(Ljava/lang/Object;Ljava/lang/Object;)V");
        Vape.INSTANCE.mappings.hj.c=method(GameMode.class,"use","(Ljava/lang/Object;Ljava/lang/Object;)Lfixture/Result;");
        Vape.INSTANCE.mappings.hj.L=method(GameMode.class,"destroy","()V");
        Vape.INSTANCE.mappings.hj.I=method(GameMode.class,"window","()Ljava/lang/Object;");
        Vape.INSTANCE.mappings.U.a=method(Game.class,"tick","()V");
        Vape.INSTANCE.mappings.U.v=method(Game.class,"run","()V");
        Vape.INSTANCE.mappings.U.q=method(Game.class,"startAttack","()Z");
        Vape.INSTANCE.mappings.U.i=null;
        PlayerControllerMPEventMappingTask javaAttack=new PlayerControllerMPEventMappingTask();
        javaAttack.prepare();javaAttack.transform();javaAttack.serialize();check(javaAttack.commit()==0,"Javassist controller task commits");
        if(Boolean.getBoolean("fixture.asm")){
            PlayerControllerMPTransformer asmAttack=new PlayerControllerMPTransformer();
            asmAttack.prepare();asmAttack.transform();asmAttack.serialize();check(asmAttack.commit()==0,"ASM controller task commits");
        }
        MinecraftTickEventMappingTask gameTask=new MinecraftTickEventMappingTask();
        gameTask.prepare();gameTask.transform();gameTask.serialize();check(gameTask.commit()==0,"Minecraft tick task commits");
        byte[] gameBytes=ClassBytecodeCache.getClassBytecode(Game.class,true), modeBytes=ClassBytecodeCache.getClassBytecode(GameMode.class,true);
        Class<?> gameType=new Child(gameBytes,modeBytes).loadClass("fixture.Game");
        Object game=gameType.newInstance();Method start=gameType.getMethod("startAttack");
        Listener listener=new Listener();EventBus.getInstance().registerListener(listener);
        check((Boolean)start.invoke(game),"successful click returns true");
        check(AttackProbe.trace.equals(Arrays.asList("click","pre","body","body-finished","post")),"post follows completed attack body");
        check(!AttackClickContext.isInsideClick(),"scope ends after a successful click");
        AttackProbe.trace.clear();listener.cancelAttack=true;
        check((Boolean)start.invoke(game),"fixture continues after a canceled controller attack");
        check(AttackProbe.trace.equals(Arrays.asList("click","pre")),"canceled pre-attack has no body or post event");
        check(!AttackClickContext.isInsideClick(),"scope ends after a canceled attack");
        AttackProbe.trace.clear();listener.cancelAttack=false;listener.cancelClick=true;
        check(!(Boolean)start.invoke(game),"canceled click returns false");
        check(AttackProbe.trace.equals(Arrays.asList("click")),"canceled click never enters attack body");
        check(!AttackClickContext.isInsideClick(),"canceled click does not leak scope");
        AttackClickContext.enter();
        start.invoke(game);
        check(AttackClickContext.isInsideClick(),"a canceled nested click cannot close an outer scope");
        AttackClickContext.exit();
        AttackProbe.trace.clear();listener.cancelClick=false;AttackProbe.miss=true;
        check(!(Boolean)start.invoke(game),"miss returns false");
        check(AttackProbe.trace.equals(Arrays.asList("click")) && !AttackClickContext.isInsideClick(),"early return closes click scope");
        AttackProbe.trace.clear();AttackProbe.miss=false;AttackProbe.fail=true;
        try {start.invoke(game);throw new AssertionError("expected fixture exception");}catch(InvocationTargetException expected){check(expected.getCause() instanceof IllegalStateException,"fixture exception propagates");}
        check(AttackProbe.trace.equals(Arrays.asList("click","pre","body")),"failed attack has no post event");
        check(!AttackClickContext.isInsideClick(),"exception unwinds click scope");
        AttackClickContext.enter();AttackClickContext.enter();AttackClickContext.exit();
        check(AttackClickContext.isInsideClick(),"nested scopes preserve the outer click");
        AttackClickContext.exit();check(!AttackClickContext.isInsideClick(),"outer scope exits cleanly");

        // Exercise the real key controller and the injected global click guard
        // together: a module can disappear after vanilla has queued its click.
        Minecraft.markGameThread();AttackProbe.fail=false;AttackProbe.trace.clear();
        Mod source=new Mod("tracked swap",0);
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        check(Minecraft.KEY.V()==1,"tracked synthetic input enters the fixture key queue");
        Thread disable=new Thread(()->AttackKeyController.cancelTrackedSyntheticAttacks(source));
        disable.start();disable.join();
        Minecraft.KEY.onTick(Minecraft.KEY.V()-1); // vanilla consumeClick before startAttack
        check(!(Boolean)start.invoke(game),"off-thread disabled swap's stale click is canceled");
        check(AttackProbe.trace.isEmpty() && !AttackClickContext.isInsideClick(),"stale click cannot reach listeners or game attack body");
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        Minecraft.KEY.onTick(Minecraft.KEY.V()-1);
        check((Boolean)start.invoke(game),"a current tracked click reaches the game");
        check(AttackProbe.trace.equals(Arrays.asList("click","pre","body","body-finished","post")),"current tracked click retains normal hook order");
        System.out.println("Attack hooks "+(Boolean.getBoolean("fixture.asm")?"ASM":"Javassist")+": "+checks+" transformed-bytecode assertions passed (synthetic fixture)");
    }
}
