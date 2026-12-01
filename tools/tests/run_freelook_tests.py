#!/usr/bin/env python3
"""Compile the real Freelook HUD module and exercise its camera lifecycle with game doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/event/EventHandler.java": """package gg.vape.event;import java.lang.annotation.*;@Retention(RetentionPolicy.RUNTIME) public @interface EventHandler {EventPriority priority() default EventPriority.NORMAL;}""",
    "gg/vape/event/EventPriority.java": """package gg.vape.event;public enum EventPriority {NORMAL,LOWEST}""",
    "gg/vape/render/OffscreenRenderContext.java": "package gg.vape.render;public class OffscreenRenderContext {public static boolean offscreen;public static boolean isRenderingOffscreen(){return offscreen;}}",
    "gg/vape/module/none/ClientSettings.java": "package gg.vape.module.none;public class ClientSettings {public static ClientSettings INSTANCE=new ClientSettings();public boolean inputEnabled=true;public boolean isInputEnabled(){return inputEnabled;}}",
    "gg/vape/module/render/Freecam.java": "package gg.vape.module.render;public class Freecam {public boolean enabled;public boolean isEnabled(){return enabled;}}", 
    "gg/vape/event/impl/EventPreRenderTick.java": """package gg.vape.event.impl;import gg.vape.wrapper.impl.*;public class EventPreRenderTick {private final EntityPlayerSP player;public EventPreRenderTick(){player=Minecraft.thePlayer();}public EventPreRenderTick(EntityPlayerSP p){player=p;}public EntityPlayerSP getThePlayer(){return player;}}""",
    "gg/vape/module/Mod.java": """package gg.vape.module;import java.util.*;import gg.vape.unmap.*;public class Mod {private final String name;private boolean enabled;public final List<Object> values=new ArrayList<Object>();private final Bendable bind;public Mod(String n,int c){name=n;bind=C$src$Lgg_vape_unmap_Bendable_$1we4j6l();}protected Bendable C$src$Lgg_vape_unmap_Bendable_$1we4j6l(){return new ModBendable(this);}public String getName(){return name;}public void onBindActivated(){}public void onEnable(){}public void onDisable(){}public boolean isEnabled(){return enabled;}public void setEnabled(boolean b){enabled=b;if(b)onEnable();else onDisable();}public void addValue(Object... v){values.addAll(Arrays.asList(v));}public void setSuffix(String s){}public Bendable getBind(){return bind;}}""",
    "gg/vape/unmap/Bendable.java": "package gg.vape.unmap;public class Bendable {public boolean down;public boolean areBoundInputsDown(){return down;}public boolean supportsActivationMode(){return true;}}",
    "gg/vape/unmap/ModBendable.java": "package gg.vape.unmap;import gg.vape.module.Mod;public class ModBendable extends Bendable {private final boolean supports;public ModBendable(Mod m){this(m,true);}public ModBendable(Mod m,boolean b){supports=b;}public boolean supportsActivationMode(){return supports;}}", 
    "gg/vape/ui/click/frame/Frame.java": """package gg.vape.ui.click.frame;public class Frame {}""",
    "gg/vape/unmap/INamed.java": """package gg.vape.unmap;public interface INamed {String getName();}""",
    "gg/vape/unmap/ModeSelection.java": """package gg.vape.unmap;public class ModeSelection {public final String name;public ModeSelection(String n){name=n;}}""",
    "gg/vape/unmap/ModeOption.java": """package gg.vape.unmap;public class ModeOption extends ModeSelection {public ModeOption(String n){super(n);}}""",
    "gg/vape/value/ModeValue.java": """package gg.vape.value;import gg.vape.unmap.*;import java.util.*;import java.util.function.Consumer;public class ModeValue {public final String name;private ModeSelection value;private final List<Consumer<ModeValue>> listeners=new ArrayList<Consumer<ModeValue>>();private ModeValue(String n,ModeSelection v){name=n;value=v;}public static ModeValue create(Object o,String n,ModeSelection d,ModeSelection... a){return new ModeValue(n,d);}public ModeSelection getValue(){return value;}public void setValue(ModeSelection v){if(value==v)return;value=v;for(Consumer<ModeValue> c:listeners)c.accept(this);}public void addChangeListener(Consumer<ModeValue> c){listeners.add(c);}}""",
    "gg/vape/value/BooleanValue.java": """package gg.vape.value;public class BooleanValue {private boolean value;private BooleanValue(boolean v){value=v;}public static BooleanValue create(Object o,String n,boolean v,String... d){return new BooleanValue(v);}public Boolean getEffectiveValue(){return value;}public void setValue(boolean b){value=b;}public void addDependentValues(Object... v){}}""",
    "gg/vape/value/NumberValue.java": """package gg.vape.value;public class NumberValue {private double v;private NumberValue(double d){v=d;}public static NumberValue create(Object o,String n,String f,String u,double a,double d,double b){return new NumberValue(d);}public Double getValue(){return v;}public void setValue(double d){v=d;}}""",
    "gg/vape/Vape.java": """package gg.vape;import gg.vape.value.BooleanValue;import gg.vape.module.render.Freecam;public class Vape {public static final Vape INSTANCE=new Vape();public final Settings settings=new Settings();public final Mods mods=new Mods();public static int failures;public static void logThrowable(Throwable t){failures++;}public Settings getClientSettings(){return settings;}public Mods getModManager(){return mods;}public static class Mods {public final Freecam freecam=new Freecam();public <T> T getMod(Class<T> type){return type.cast(freecam);}}public static class Settings {public final BooleanValue thirdPersonAimView=BooleanValue.create(this,\"aim\",false);}}""",
    "gg/vape/module/control/SharedModuleControlClaims.java": """package gg.vape.module.control;public class SharedModuleControlClaims {public static final Pass renderPass=new Pass();public static class Pass {public boolean blocked;public boolean isRenderBlocked(){return blocked;}}}""",
    "gg/vape/rotation/RotationManager.java": """package gg.vape.rotation;public class RotationManager {public static final RotationManager INSTANCE=new RotationManager();public boolean adaptive;public boolean hasAdaptiveController(){return adaptive;}}""",
    "gg/vape/utils/MathUtil.java": """package gg.vape.utils;public class MathUtil {public static float clamp(float x,float min,float max){return Math.max(min,Math.min(max,x));}}""",
    "gg/vape/wrapper/impl/EntityLivingBase.java": """package gg.vape.wrapper.impl;public class EntityLivingBase {public static class State {public float yaw,pitch,previousYaw,previousPitch,headYaw,bodyYaw;public int writes;public Thread lastWriteThread;public State(float y,float p){yaw=y;pitch=p;}}protected final State state;public EntityLivingBase(State s){state=s;}public Object getObject(){return state;}public boolean isNull(){return state==null;}public float V(){return state.pitch;}public float J(){return state.yaw;}private void wrote(){state.writes++;state.lastWriteThread=Thread.currentThread();}public void H(float v){state.yaw=v;wrote();}public void D(float v){state.previousYaw=v;wrote();}public void z(float v){state.headYaw=v;wrote();}public void o(float v){state.bodyYaw=v;wrote();}public void C(float v){state.pitch=v;wrote();}public void l(float v){state.previousPitch=v;wrote();}}""",
    "gg/vape/wrapper/impl/EntityPlayerSP.java": """package gg.vape.wrapper.impl;public class EntityPlayerSP extends EntityLivingBase {public EntityPlayerSP(State s){super(s);}}""",
    "gg/vape/wrapper/impl/WorldClient.java": """package gg.vape.wrapper.impl;public class WorldClient {private final Object object;public WorldClient(Object o){object=o;}public Object getObject(){return object;}public boolean isNull(){return object==null;}public boolean isNotNull(){return object!=null;}}""",
    "gg/vape/wrapper/impl/GuiScreen.java": """package gg.vape.wrapper.impl;public class GuiScreen {public boolean isNotNull(){return Minecraft.screenOpen;}public boolean isNull(){return !Minecraft.screenOpen;}}""",
    "gg/vape/wrapper/impl/GameSettings.java": """package gg.vape.wrapper.impl;public class GameSettings {public int perspective;public float sensitivity=.5f;public boolean available=true;public Thread lastWriteThread;public boolean isNotNull(){return available;}public int x(){return perspective;}public void I(int p){perspective=p;lastWriteThread=Thread.currentThread();}public float y(){return sensitivity;}}""",
    "gg/vape/wrapper/impl/MouseHandler.java": """package gg.vape.wrapper.impl;public class MouseHandler {public double x,y;public int dx,dy;public double R(){return x;}public double b(){return y;}public int d(){return dx;}public int z(){return dy;}}""",
    "gg/vape/wrapper/impl/ForgeVersion.java": """package gg.vape.wrapper.impl;public class ForgeVersion {public static int version=110;private final int id;private ForgeVersion(int i){id=i;}public static final ForgeVersion MC_1_16_5=new ForgeVersion(35),MC_1_21_11=new ForgeVersion(61),MC_26_2=new ForgeVersion(110);public boolean d(){return version>=id;}}""",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl;import java.util.concurrent.*;public class Minecraft {public static final Thread gameThread=Thread.currentThread();private static final ConcurrentLinkedQueue<Runnable> tasks=new ConcurrentLinkedQueue<Runnable>();public static Object world=new Object();public static EntityLivingBase.State player=new EntityLivingBase.State(40,15);public static boolean screenOpen;public static final GameSettings settings=new GameSettings();public static final MouseHandler mouse=new MouseHandler();public static WorldClient theWorld(){return new WorldClient(world);}public static EntityPlayerSP thePlayer(){return new EntityPlayerSP(player);}public static GuiScreen currentScreen(){return new GuiScreen();}public static GameSettings gameSettings(){return settings;}public static MouseHandler s(){return mouse;}public static Thread getGameThread(){return gameThread;}public static boolean isOnGameThread(){return Thread.currentThread()==gameThread;}public static void v(Runnable task){tasks.add(task);}public static Runnable takeTask(){return tasks.poll();}public static int pendingTasks(){return tasks.size();}public static void runPendingGameThreadTasks(){Runnable r;while((r=tasks.poll())!=null)r.run();}}""",
}

for name in ("EventEntityRendererMouseUpdate", "EventPostEntityRendererMouseUpdate", "EventPostRenderTick", "EventPostRenderWorldPass", "EventPostTick",
             "EventPreEntityRendererMouseUpdate", "EventPreRenderWorldPass", "EventRenderPlayerPost",
             "EventRenderPlayerPre", "EventWorldChange", "ProfileChangeEvent"):
    STUBS["gg/vape/event/impl/" + name + ".java"] = "package gg.vape.event.impl;public class " + name + " {}"

PRODUCTION = [
    "src/main/java/gg/vape/module/render/hud/HudModuleGroup.java",
    "src/main/java/gg/vape/module/render/hud/HudModule.java",
    "src/main/java/gg/vape/module/render/hud/FreeLookHudModule.java",
    "tools/tests/FreeLookHudModuleTest.java",
]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="vape-freelook-test-") as directory:
        temp = Path(directory)
        classes = temp / "classes"
        classes.mkdir()
        sources = []
        for name, content in STUBS.items():
            path = temp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)]
                       + sources + [str(ROOT / name) for name in PRODUCTION], cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "FreeLookHudModuleTest"], cwd=ROOT, check=True)

if __name__ == "__main__":
    main()
