import fixture.AttackProbe;
import fixture.Game;
import fixture.GameMode;
import fixture.Key;
import fixture.KeyState;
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
import gg.vape.mapping.KeyBindingStateEventMappingTask;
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
        Mod trackedOwner, cancelDuringClick, cancelDuringPre;
        Runnable duringPre;
        final java.util.List<Boolean> rootPosts = new java.util.ArrayList<Boolean>();
        final java.util.List<Boolean> ownedPosts = new java.util.ArrayList<Boolean>();
        @EventHandler public void click(EventClickMouse event){
            AttackProbe.trace.add("click");
            if(cancelDuringClick!=null)AttackKeyController.cancelTrackedSyntheticAttacks(cancelDuringClick);
            if(cancelClick)event.setCancelled(true);
        }
        @EventHandler public void pre(EventPreAttack event){
            AttackProbe.trace.add("pre");
            check(event.getTarget().getObject()==AttackProbe.target,"pre hook passes exact target");
            if(cancelDuringPre!=null)AttackKeyController.cancelTrackedSyntheticAttacks(cancelDuringPre);
            if(duringPre!=null)duringPre.run();
            if(cancelAttack)event.setCancelled(true);
        }
        @EventHandler public void post(EventPostAttack event){
            AttackProbe.trace.add("post");
            check(event.getTarget().getObject()==AttackProbe.target,"post hook passes exact target");
            check(AttackClickContext.isInsideClick(),"post is inside accepted startAttack");
            rootPosts.add(AttackClickContext.isClickControllerAttack());
            ownedPosts.add(AttackClickContext.isOwnedClick(trackedOwner));
        }
    }
    private static final class Child extends ClassLoader {
        final Map<String,byte[]> classes=new HashMap<String,byte[]>();
        Child(byte[] game,byte[] mode,byte[] key){super(AttackHookIntegrationTest.class.getClassLoader());classes.put("fixture.Game",game);classes.put("fixture.GameMode",mode);classes.put("fixture.Key",key);}
        @Override protected synchronized Class<?> loadClass(String n,boolean resolve)throws ClassNotFoundException {
            if(!classes.containsKey(n))return super.loadClass(n,resolve);
            Class<?> c=findLoadedClass(n);if(c==null){byte[] b=classes.get(n);c=defineClass(n,b,0,b.length);}if(resolve)resolveClass(c);return c;
        }
    }
    public static void main(String[] args)throws Exception {
        MappedClasses.ld=GameMode.class;MappedClasses.uP=Game.class;MappedClasses.zr=Result.class;MappedClasses.DR=Key.class;
        Vape.INSTANCE.mappings.hJ.s=method(Key.class,"setDown","(Z)V");
        Vape.INSTANCE.mappings.hJ.p=method(Key.class,"consumeClick","()Z");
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
        KeyBindingStateEventMappingTask keyTask=new KeyBindingStateEventMappingTask();
        keyTask.prepare();keyTask.transform();keyTask.serialize();check(keyTask.commit()==0,"key consumption task commits");
        byte[] gameBytes=ClassBytecodeCache.getClassBytecode(Game.class,true), modeBytes=ClassBytecodeCache.getClassBytecode(GameMode.class,true);
        byte[] keyBytes=ClassBytecodeCache.getClassBytecode(Key.class,true);
        Child loader=new Child(gameBytes,modeBytes,keyBytes);
        KeyState key=(KeyState)loader.loadClass("fixture.Key").newInstance();
        Minecraft.KEY=new gg.vape.wrapper.impl.KeyBinding(key);
        Class<?> gameType=loader.loadClass("fixture.Game");
        Object game=gameType.getConstructor(KeyState.class).newInstance(key);
        Method start=gameType.getMethod("startAttack"), handle=gameType.getMethod("handleKeybinds",boolean.class);
        Listener listener=new Listener();EventBus.getInstance().registerListener(listener);
        check((Boolean)start.invoke(game),"successful click returns true");
        check(AttackProbe.trace.equals(Arrays.asList("click","pre","body","body-finished","post")),"post follows completed attack body");
        check(!AttackClickContext.isInsideClick(),"scope ends after a successful click");
        listener.rootPosts.clear();AttackProbe.trace.clear();AttackProbe.nestedDirect=true;
        check((Boolean)start.invoke(game),"outer click completes with a nested direct controller attack");
        check(AttackProbe.trace.equals(Arrays.asList("click","pre","body","pre","body","body-finished","post","body-finished","post")),"nested controller events are ordered within the outer call");
        check(listener.rootPosts.equals(Arrays.asList(false,true)),"only the outer controller post belongs to the click");
        check(!AttackClickContext.isInsideClick(),"nested controller calls do not leak click scope");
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
        Mod source=new Mod("tracked swap",0), other=new Mod("other",0);
        listener.trackedOwner=source;
        listener.ownedPosts.clear();
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        check(Minecraft.KEY.V()==1,"tracked synthetic input enters the fixture key queue");
        start.invoke(game); // a direct call did not dequeue this tracked click
        check(listener.ownedPosts.equals(Arrays.asList(false)) && key.getCount()==1,
                "an unrelated direct attack cannot claim a still-queued tracked click");
        AttackProbe.trace.clear();listener.ownedPosts.clear();
        Thread disable=new Thread(()->AttackKeyController.cancelTrackedSyntheticAttacks(source));
        disable.start();disable.join();
        handle.invoke(game,false);
        check(AttackProbe.trace.isEmpty() && !AttackClickContext.isInsideClick(),"off-thread disabled swap's stale click never reaches listeners or game attack body");
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        handle.invoke(game,false);
        check(AttackProbe.trace.equals(Arrays.asList("click","pre","body","body-finished","post")),"current tracked click retains normal hook order");
        check(listener.ownedPosts.get(listener.ownedPosts.size()-1),"the consumed click's owner reaches the controller post hook");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        key.setCount(1); // a physical click was queued first
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        handle.invoke(game,false);
        check(listener.ownedPosts.equals(Arrays.asList(false,true)),"physical input ahead of a tracked click keeps separate ownership");
        check(key.getCount()==0,"the physical and synthetic clicks are both consumed");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        handle.invoke(game,true); // the using-item branch discards the click
        key.setCount(1);
        handle.invoke(game,false);
        check(listener.ownedPosts.equals(Arrays.asList(false)),"discarded tracked input does not claim a later physical click");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        check(key.consumeClick(),"another caller can dequeue a tracked click without attacking");
        start.invoke(game); // not invoked by the key loop even though a dequeue was observed
        check(listener.ownedPosts.equals(Arrays.asList(false)),"a direct attack cannot inherit a discarded consumption");
        check(!key.consumeClick(),"the next dequeue clears a discarded observation");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        listener.cancelDuringClick=source;
        handle.invoke(game,false);
        listener.cancelDuringClick=null;
        check(AttackProbe.trace.equals(Arrays.asList("click")),"disabling in a listener cancels the in-flight owned click");
        check(!AttackClickContext.isInsideClick(),"listener invalidation leaves no click scope");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        listener.cancelDuringPre=source;handle.invoke(game,false);listener.cancelDuringPre=null;
        check(AttackProbe.trace.equals(Arrays.asList("click","pre")),"disabling during pre-attack cancels before the controller body");
        check(!AttackClickContext.isInsideClick(),"pre-attack invalidation unwinds the owned frame");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        java.util.concurrent.atomic.AtomicBoolean valid=new java.util.concurrent.atomic.AtomicBoolean(true);
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,valid::get,pressed->{});
        listener.duringPre=()->valid.set(false);handle.invoke(game,false);listener.duringPre=null;
        check(AttackProbe.trace.equals(Arrays.asList("click","pre")),"target or world invalidation in a pre-attack listener is rechecked");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        key.rebind();
        handle.invoke(game,false);
        check(AttackProbe.trace.isEmpty(),"rebinding the attack input invalidates the queued tracked click");
        key.setCount(1);handle.invoke(game,false);
        check(listener.ownedPosts.equals(Arrays.asList(false)),"the new binding's next physical click is preserved");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        AttackKeyController.requestTrackedSyntheticAttack(other,()->true,()->true,pressed->{});
        handle.invoke(game,false);
        check(listener.ownedPosts.equals(Arrays.asList(false)),"a different module does not inherit the tracked owner's identity");

        AttackProbe.trace.clear();listener.ownedPosts.clear();
        AttackKeyController.requestTrackedSyntheticAttack(source,()->true,()->true,pressed->{});
        AttackProbe.nestedDirect=true;
        handle.invoke(game,false);
        check(listener.rootPosts.subList(listener.rootPosts.size()-2,listener.rootPosts.size()).equals(Arrays.asList(false,true)),"a tracked click does not treat a nested direct controller call as the root");
        check(listener.ownedPosts.equals(Arrays.asList(true,true)),"nested and outer controller calls retain the click owner without confusing their depth");
        System.out.println("Attack hooks "+(Boolean.getBoolean("fixture.asm")?"ASM":"Javassist")+": "+checks+" transformed-bytecode assertions passed (synthetic fixture)");
    }
}
