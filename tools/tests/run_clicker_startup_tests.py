#!/usr/bin/env python3
"""Exercise real clicker activation timing using game/input doubles, not Minecraft."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    'gg/vape/event/EventHandler.java': 'package gg.vape.event; import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) public @interface EventHandler {}',
    'gg/vape/event/impl/EventPreRenderTick.java': 'package gg.vape.event.impl; public class EventPreRenderTick {}',
    'gg/vape/event/impl/EventPreTick.java': 'package gg.vape.event.impl; public class EventPreTick {}',
    'gg/vape/module/Category.java': 'package gg.vape.module; public enum Category { COMBAT }',
    'gg/vape/module/Mod.java': 'package gg.vape.module; public class Mod { public Mod(String n,int i,Category c,String d){} public void onEnable(){} public void onDisable(){} }',
    'gg/vape/click/ClickButton.java': 'package gg.vape.click; public enum ClickButton { LEFT, RIGHT }',
    'gg/vape/click/ClickEngine.java': '''package gg.vape.click; import gg.vape.event.impl.*; import gg.vape.ui.click.component.GuiComponent; import gg.vape.wrapper.impl.EntityPlayerSP; public class ClickEngine {
        public boolean held=true, canClick=true; public int presses,releases; public ClickButton button=ClickButton.RIGHT;
        public static GuiComponent[] marker; public static GuiComponent[] getClickStateMarker(){return marker;} public static void setClickStateMarker(GuiComponent[] m){marker=m;}
        public void updateJitter(EventPreTick e){} public void applyJitterRotation(EventPreRenderTick e){} public boolean isActivationHeld(){return held;}
        public boolean canClick(EntityPlayerSP p){return canClick;} public ClickButton getButton(){return button;} public Range getCpsRange(){return new Range();}
        public static class Range {public int getMinimumInt(){return 10;}} public long calculateNextClickDelay(){return 100;} public void pressClickButton(){presses++;}
        public void releaseClickButton(){releases++;} public void pressUseItem(){} public void releaseUseItem(){} }''',
    'gg/vape/Vape.java': 'package gg.vape; public class Vape {public static void logThrowable(Throwable t){throw new RuntimeException(t);}}',
    'gg/vape/input/BadlionKeyBindingEventQueue.java': 'package gg.vape.input; public class BadlionKeyBindingEventQueue {public static void enterClickerWorker(){} public static void leaveClickerWorker(){}}',
    'gg/vape/input/InputEventDispatcher.java': 'package gg.vape.input; public class InputEventDispatcher {public static final InputEventDispatcher I=new InputEventDispatcher(); public final Focus focus=new Focus(); public static InputEventDispatcher getInstance(){return I;} public Focus getFocusState(){return focus;} public static class Focus {public boolean focused=true; public boolean isFocused(){return focused;}}}',
    'gg/vape/rotation/RotationManager.java': 'package gg.vape.rotation; import gg.vape.wrapper.impl.*; public class RotationManager {public static final RotationManager INSTANCE=new RotationManager(); public RayTraceResult getExtendedReachRayTrace(){return new RayTraceResult();}}',
    'gg/vape/ui/click/component/GuiComponent.java': 'package gg.vape.ui.click.component; public class GuiComponent {public static GuiComponent[] state=new GuiComponent[0]; public static GuiComponent[] getLegacyComponentState(){return state;} public static void setLegacyComponentState(GuiComponent[] s){state=s;}}',
    'gg/vape/utils/SleepUtil.java': 'package gg.vape.utils; public class SleepUtil {public static long total; public static int calls; public static void sleep(long n){total+=n;calls++;}}',
    'gg/vape/utils/TimerUtil.java': 'package gg.vape.utils; public class TimerUtil {public long getLastMS(){return 0;} public void reset(){}}',
    'gg/vape/wrapper/impl/Entity.java': 'package gg.vape.wrapper.impl; public class Entity {public boolean isNotNull(){return false;} public int V$src$I$fk0dv5(){return 0;}}',
    'gg/vape/wrapper/impl/EntityPlayerSP.java': 'package gg.vape.wrapper.impl; public class EntityPlayerSP {public boolean b$src$Z$fqlxe4(){return false;} public float getCooledAttackStrength(float f){return 1;}}',
    'gg/vape/wrapper/impl/ForgeVersion.java': 'package gg.vape.wrapper.impl; public class ForgeVersion {public static final ForgeVersion MC_1_12_2=new ForgeVersion(); public boolean d(){return true;}}',
    'gg/vape/wrapper/impl/GuiScreen.java': 'package gg.vape.wrapper.impl; public class GuiScreen {public boolean open; public boolean isNull(){return !open;} public boolean isNotNull(){return open;}}',
    'gg/vape/wrapper/impl/Minecraft.java': 'package gg.vape.wrapper.impl; public class Minecraft {public static final EntityPlayerSP p=new EntityPlayerSP();public static final GuiScreen s=new GuiScreen(); public static EntityPlayerSP thePlayer(){return p;} public static GuiScreen currentScreen(){return s;} public static boolean a(){return true;}}',
    'gg/vape/wrapper/impl/RayTraceResult.java': 'package gg.vape.wrapper.impl; public class RayTraceResult {public boolean isNotNull(){return false;} public RayTraceResult_type getTypeOfHit(){return new RayTraceResult_type();} public Entity getEntity(){return new Entity();}}',
    'gg/vape/wrapper/impl/RayTraceResult_type.java': 'package gg.vape.wrapper.impl; public class RayTraceResult_type {public static RayTraceResult_type entity(){return new RayTraceResult_type();}}',
}
SOURCES = ['src/main/java/gg/vape/click/ClickerWorker.java', 'src/main/java/gg/vape/module/combat/ClickerMod.java', 'tools/tests/ClickerStartupTest.java']

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--java',default='java'); parser.add_argument('--javac',default='javac')
    args=parser.parse_args()
    with tempfile.TemporaryDirectory(prefix='vape-clicker-start-') as directory:
        base=Path(directory); classes=base/'classes'; classes.mkdir(); sources=[]
        for name,text in STUBS.items():
            path=base/'stubs'/name; path.parent.mkdir(parents=True,exist_ok=True); path.write_text(text,encoding='utf-8'); sources.append(str(path))
        subprocess.run([args.javac,'--release','8','-encoding','UTF-8','-d',str(classes)]+sources+[str(ROOT/name) for name in SOURCES],cwd=ROOT,check=True)
        subprocess.run([args.java,'-cp',str(classes),'ClickerStartupTest'],cwd=ROOT,check=True)

if __name__=='__main__': main()
