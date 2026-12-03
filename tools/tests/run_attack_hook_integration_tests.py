#!/usr/bin/env python3
"""Run real Minecraft/attack transformers against synthetic Java bytecode.

The fixture is not Minecraft. Both the Javassist and ASM controller hooks are
exercised, including canceled attacks, nested clicks and exception unwinding.
"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
from run_render_hook_integration_tests import STUBS as BASE_STUBS, REAL as BASE_REAL

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / 'src/main/java'
STUBS = dict(BASE_STUBS)
STUBS.pop('gg/vape/event/impl/EventClickMouse.java', None)
STUBS.update({
    'gg/vape/input/KeyBindingHelper.java': 'package gg.vape.input;import gg.vape.wrapper.impl.KeyBinding;public class KeyBindingHelper {public static void updateKeyBinding(KeyBinding k,boolean down,boolean tick){if(tick)k.onTick(k.V()+1);}}',
    'gg/vape/wrapper/impl/KeyBinding.java': 'package gg.vape.wrapper.impl;import fixture.KeyState;public class KeyBinding {public final KeyState state;public KeyBinding(Object o){state=(KeyState)o;}public Object getObject(){return state;}public Object getBoundInputHandle(){return state.getBoundInput();}public int V(){return state.getCount();}public void onTick(int n){state.setCount(n);}}',
    'gg/vape/event/impl/EventTickBase.java': 'package gg.vape.event.impl;public class EventTickBase {public static final Executor PRE_TICK_EXECUTOR=new Executor();public static class Executor {public Thread getOwnerThread(){return Thread.currentThread();}public void execute(Runnable r){r.run();}}}',
    'gg/vape/wrapper/impl/Entity.java': 'package gg.vape.wrapper.impl;public class Entity {private final Object o;public Entity(Object o){this.o=o;}public Object getObject(){return o;}public boolean isNull(){return o==null;}}',
    'gg/vape/mapping/MappedClasses.java': 'package gg.vape.mapping;public class MappedClasses {public static Class<?> FW,uy,ld,uP,zr,DR;public static Object[] x(){return new Object[]{FW,uy,ld,uP,zr,DR};}}',
    'gg/vape/Vape.java': '''package gg.vape;import gg.vape.value.BooleanValue;import gg.vape.module.render.Freecam;import gg.vape.mapping.*;import gg.vape.mapping.mappings.*;
        public class Vape {public static final Vape INSTANCE=new Vape();public final Settings settings=new Settings();public final Mods mods=new Mods();public final Mappings mappings=new Mappings();
        public static void logThrowable(Throwable t){throw new AssertionError(t);}public static void debugLog(String s){}public boolean isForgeAbsent(){return Boolean.getBoolean("fixture.asm");}
        public boolean isVanillaMinecraftPresent(){return false;}public Settings getClientSettings(){return settings;}public Mods getModManager(){return mods;}public Mappings getMappings(){return mappings;}
        public static class Mods {public final Freecam freecam=new Freecam();public <T> T getMod(Class<T> type){return type.cast(freecam);}}
        public static class Settings {public final BooleanValue thirdPersonAimView=BooleanValue.create(this,"aim",false);}
        public static class Mappings {public final MEntityRenderer RY=new MEntityRenderer();public final Extra Ca=new Extra(),hi=new Extra(),Dt=new Extra(),f=new Extra(),hj=new Extra(),U=new Extra(),hJ=new Extra();public final EnumResult enumActionResult=new EnumResult();}
        public static class Extra {public MappingMethod z,A,q,v,a,c,L,I,i,s,p;} public static class EnumResult {public Field passField=new Field();}public static class Field {public String getResolvedName(){return "PASS";}}}
    ''',
    'gg/vape/mapping/EventPreTickCallback.java': 'package gg.vape.mapping;public class EventPreTickCallback {public static void call(){}}',
    'gg/vape/mapping/EventPostTickCallback.java': 'package gg.vape.mapping;public class EventPostTickCallback {public static void call(){}}',
    'gg/vape/mapping/PlayerUseItemCallback.java': 'package gg.vape.mapping;public class PlayerUseItemCallback {public PlayerUseItemCallback(Object a,Object b){}public boolean fire(){return false;}}',
    'fixture/Result.java': 'package fixture;public class Result {public static final Result PASS=new Result();}',
    'fixture/KeyState.java': 'package fixture;public interface KeyState {int getCount();void setCount(int n);Object getBoundInput();void rebind();boolean consumeClick();}',
    'fixture/Key.java': '''package fixture;public class Key implements KeyState {
        private int count;private Object bound=new Object();public int getCount(){return count;}public void setCount(int n){count=n;}
        public Object getBoundInput(){return bound;}public void rebind(){bound=new Object();}
        public void setDown(boolean down){}public boolean consumeClick(){if(count<=0)return false;count--;return true;}
    }''',
    'gg/vape/event/impl/EventKeyBindingState.java': 'package gg.vape.event.impl;public class EventKeyBindingState extends StubEvent {public EventKeyBindingState(Object o,boolean b){}public boolean isPressed(){return false;}public Object getKeyBinding(){return null;}}',
    'fixture/AttackProbe.java': '''package fixture;import java.util.*;public class AttackProbe {public static final List<String> trace=new ArrayList<String>();public static boolean miss,fail,nestedDirect;public static Object target=new Object();}''',
    'fixture/GameMode.java': '''package fixture;public class GameMode {
        public Result use(Object player,Object hand){return Result.PASS;}
        public void destroy(){}public Object window(){return null;}
        public void attack(Object player,Object target){
            AttackProbe.trace.add("body");
            if(AttackProbe.fail)throw new IllegalStateException("fixture");
            if(AttackProbe.nestedDirect){AttackProbe.nestedDirect=false;attack(player,target);}
            AttackProbe.trace.add("body-finished");
        }
    }''',
    'fixture/Game.java': '''package fixture;public class Game {
        public final GameMode mode=new GameMode();public final KeyState key;
        public Game(KeyState key){this.key=key;}
        public void run(){tick();}public void tick(){}
        public boolean startAttack(){
            if(AttackProbe.miss)return false;
            mode.attack(this,AttackProbe.target);
            return true;
        }
        public int handleKeybinds(boolean discard){int calls=0;while(key.consumeClick()){if(!discard){startAttack();calls++;}}return calls;}
    }''',
})
# Give the existing render fixture a counted attack key and real-thread check.
STUBS['gg/vape/wrapper/impl/GameSettings.java'] = STUBS['gg/vape/wrapper/impl/GameSettings.java'].replace(
    'public boolean isNotNull()', 'public KeyBinding F(){return Minecraft.KEY;}public boolean isNotNull()')
STUBS['gg/vape/wrapper/impl/Minecraft.java'] = STUBS['gg/vape/wrapper/impl/Minecraft.java'].replace(
    'public static WorldClient theWorld()',
    'public static int missTime;public static void r(int n){missTime=n;}public static KeyBinding KEY=new KeyBinding(null);public static GameSettings a_w3_0_S(){return settings;}public static boolean isOnGameThread(){return Thread.currentThread()==gameThread;}public static WorldClient theWorld()')
for name, constructor in [('EventBedBreakerUpdate',''), ('EventPlayerUseItem','Object o'), ('EventWindowClick','Object o')]:
    STUBS['gg/vape/event/impl/'+name+'.java'] = 'package gg.vape.event.impl;public class %s extends StubEvent {public %s(%s){}}' % (name,name,constructor)

REAL = list(BASE_REAL) + [
    'gg/vape/input/AttackClickContext.java', 'gg/vape/input/AttackKeyController.java',
    'gg/vape/event/impl/EventClickMouse.java', 'gg/vape/event/impl/SyntheticAttackRequestEvent.java',
    'gg/vape/event/impl/EventAttackBase.java', 'gg/vape/event/impl/EventPreAttack.java', 'gg/vape/event/impl/EventPostAttack.java',
    'gg/vape/mapping/MinecraftTickEventMappingTask.java', 'gg/vape/mapping/MinecraftTickCallbackExprEditor.java',
    'gg/vape/mapping/AttackClickCallExprEditor.java', 'gg/vape/mapping/KeyBindingStateEventMappingTask.java', 'gg/vape/mapping/PlayerControllerMPEventMappingTask.java', 'gg/vape/asm/transform/impl/PlayerControllerMPTransformer.java',
]

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--javac',default='javac'); parser.add_argument('--java',default='java')
    parser.add_argument('--javassist',required=True);parser.add_argument('--asm',required=True);parser.add_argument('--asm-tree')
    args=parser.parse_args(); jars=[Path(args.javassist).resolve(),Path(args.asm).resolve()]
    if args.asm_tree: jars.append(Path(args.asm_tree).resolve())
    if not all(j.is_file() for j in jars): parser.error('dependency JAR missing')
    with tempfile.TemporaryDirectory(prefix='vape-attack-hooks-') as directory:
        base=Path(directory); sources=[]
        for name,text in STUBS.items():
            path=base/'stubs'/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_text(text,encoding='utf-8');sources.append(str(path))
        sources += [str(SRC/name) for name in REAL]
        sources.append(str(ROOT/'tools/tests/AttackHookIntegrationTest.java'))
        cp=os.pathsep.join(str(j) for j in jars)
        for debug in ('-g', '-g:none'):
            classes=base/('classes-debug' if debug == '-g' else 'classes-no-debug');classes.mkdir()
            subprocess.run([args.javac,'--release','8',debug,'-encoding','UTF-8','-cp',cp,'-d',str(classes)]+sources,cwd=ROOT,check=True)
            for mode in ('false','true'):
                subprocess.run([args.java,'-Dfixture.asm='+mode,'-cp',os.pathsep.join([str(classes),cp]),'AttackHookIntegrationTest'],cwd=ROOT,check=True)

if __name__=='__main__': main()
