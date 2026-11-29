#!/usr/bin/env python3
"""Exercise the real 26.2 renderer transformers, event bus and camera handlers.

The renderer, Minecraft wrappers, native bytecode cache and some services are
synthetic. This executes transformed Java bytecode, not Minecraft or OpenGL.
Supply the same Javassist and ASM dependencies used by the production build.
"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

from run_freelook_tests import STUBS as LOOK_STUBS
from run_freecam_camera_hook_tests import STUBS as CAM_STUBS

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "src/main/java"

STUBS = dict(LOOK_STUBS)
# Reuse the small game-world doubles from the individual controller tests.
for path in (
    "gg/vape/config/ClientSettings.java", "gg/vape/input/KeyboardInput.java",
    "gg/vape/wrapper/impl/Vec3.java", "gg/vape/wrapper/impl/ActiveRenderInfo.java",
    "gg/vape/wrapper/impl/KeyBinding.java", "gg/vape/wrapper/impl/MovementInput.java",
    "gg/vape/wrapper/impl/GameProfile.java", "gg/vape/wrapper/impl/EntityOtherPlayerMP.java",
):
    STUBS[path] = CAM_STUBS[path]
for path in ("gg/vape/event/EventHandler.java", "gg/vape/event/EventPriority.java",
             "gg/vape/event/impl/EventPreRenderTick.java", "gg/vape/event/impl/EventEntityRendererMouseUpdate.java",
             "gg/vape/event/impl/EventPreEntityRendererMouseUpdate.java", "gg/vape/event/impl/EventPostEntityRendererMouseUpdate.java",
             "gg/vape/event/impl/ProfileChangeEvent.java"): 
    STUBS.pop(path)

STUBS.update({
    "org/jetbrains/annotations/UnmodifiableView.java": "package org.jetbrains.annotations;public @interface UnmodifiableView {}",
    "org/jetbrains/annotations/Nullable.java": "package org.jetbrains.annotations;public @interface Nullable {}",
    "gg/vape/config/Profile.java": "package gg.vape.config;public class Profile {}", 
    "gg/vape/utils/TimerUtil.java": "package gg.vape.utils;public class TimerUtil {public boolean hasTimeElapsed(long n){return false;}public void reset(){}}",
    "gg/vape/utils/render/shader/ShaderProgram.java": "package gg.vape.utils.render.shader;public class ShaderProgram {public static void setCurrentProgramId(int i){}}",
    "gg/vape/ui/click/component/GuiComponent.java": "package gg.vape.ui.click.component;public class GuiComponent {public static GuiComponent[] getLegacyComponentState(){return null;}public static void setLegacyComponentState(GuiComponent[] a){}}",
    "gg/vape/config/LocalConfigStore.java": "package gg.vape.config;public class LocalConfigStore {public static java.io.File baseDirectory(){return new java.io.File(\".\");}}",
    "gg/vape/runtime/NativeBridge.java": "package gg.vape.runtime;public class NativeBridge {public static boolean isBadlion189Runtime(){return false;}}",
    "gg/vape/runtime/ClassBytecodeCache.java": """package gg.vape.runtime;import java.io.*;import java.util.*;public class ClassBytecodeCache {
        private static final Map<Class<?>,byte[]> DATA=new HashMap<Class<?>,byte[]>();
        public static byte[] getClassBytecode(Class<?> c,boolean b){try{byte[] data=DATA.get(c);if(data!=null)return data;
            InputStream in=c.getClassLoader().getResourceAsStream(c.getName().replace('.','/')+\".class\");
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);in.close();return out.toByteArray();
        }catch(Exception e){throw new RuntimeException(e);}}
        public static int setClassBytecode(Class<?> c,byte[] data){DATA.put(c,data);return 0;}}
    """,
    "gg/vape/asm/helper/DescUtils.java": """package gg.vape.asm.helper;public class DescUtils {public static String getDescriptor(Class<?> c){
        if(c==void.class)return \"V\";if(c==boolean.class)return \"Z\";if(c==float.class)return \"F\";if(c==double.class)return \"D\";if(c==int.class)return \"I\";
        return c.isArray()?c.getName().replace('.','/'):\"L\"+c.getName().replace('.','/')+\";\";}}
    """,
    "gg/vape/wrapper/impl/LaunchClassLoader.java": """package gg.vape.wrapper.impl;import java.util.*;public class LaunchClassLoader {
        public static LaunchClassLoader getLaunchClassLoader(){return new LaunchClassLoader();}public boolean supportsLegacyClassCache(){return false;}
        public Map<String,Class<?>> cachedClasses(){return new HashMap<String,Class<?>>();}public Set<String> getClassLoaderExceptions(){return new HashSet<String>();}}
    """,
    "gg/vape/mapping/MappedClasses.java": "package gg.vape.mapping;public class MappedClasses {public static Class<?> FW,uy;public static Object[] x(){return new Object[]{FW,uy};}}",
    "gg/vape/mapping/MappingMethod.java": """package gg.vape.mapping;import java.lang.reflect.*;public class MappingMethod {
        private final Class<?> owner;private final String name,descriptor;private Method method;private final Class<?>[] params;
        public MappingMethod(Class<?> o,String n,String d){owner=o;name=n;descriptor=d;params=null;}
        public MappingMethod(Object unused,Class<?> o,String n,boolean a,boolean b,boolean c,Class<?> r,Class<?>... p){owner=o;name=n;params=p;descriptor=\"\";}
        public MappingMethod register(){try{method=owner.getMethod(name,params);method.setAccessible(true);return this;}catch(Exception e){throw new RuntimeException(e);}}
        public void invokeVoid(Object o,Object... a){try{method.invoke(o,a);}catch(Exception e){throw new RuntimeException(e);}}
        public String getOriginalName(){return name;}public String getResolvedName(){return name;}public String getDescriptor(){return descriptor;}
        public Class<?> getOwnerClass(){return owner;}public boolean hasResolutionFailed(){return false;}public boolean isStaticMethod(){return false;}}
    """,
    "gg/vape/mapping/mappings/MEntityRenderer.java": "package gg.vape.mapping.mappings;import gg.vape.mapping.MappingMethod;public class MEntityRenderer {public MappingMethod J,C,a,k,B,L;}",
    "gg/vape/mapping/EventRender2DStaticCallback.java": "package gg.vape.mapping;public class EventRender2DStaticCallback {public static void call(){}}",
    "gg/vape/event/GeneratedEventHandlerInvoker.java": """package gg.vape.event;import java.lang.reflect.Method;public class GeneratedEventHandlerInvoker implements EventHandlerInvoker {
        public GeneratedEventHandlerInvoker(EventListener l,Class<? extends IEvent> e,Method m){throw new UnsupportedOperationException();}public <T extends IEvent> void invoke(T e){}}
    """,
    "gg/vape/Vape.java": """package gg.vape;import gg.vape.value.BooleanValue;import gg.vape.module.render.Freecam;import gg.vape.mapping.*;import gg.vape.mapping.mappings.*;
        public class Vape {public static final Vape INSTANCE=new Vape();public final Settings settings=new Settings();public final Mods mods=new Mods();public final Mappings mappings=new Mappings();
        public static void logThrowable(Throwable t){throw new AssertionError(t);}public static void debugLog(String s){}public boolean isForgeAbsent(){return true;}
        public Settings getClientSettings(){return settings;}public Mods getModManager(){return mods;}public Mappings getMappings(){return mappings;}
        public static class Mods {public final Freecam freecam=new Freecam();public <T> T getMod(Class<T> type){return type.cast(freecam);}}
        public static class Settings {public final BooleanValue thirdPersonAimView=BooleanValue.create(this,\"aim\",false);}
        public static class Mappings {public final MEntityRenderer RY=new MEntityRenderer();public final Extra Ca=new Extra(),hi=new Extra(),Dt=new Extra(),f=new Extra();}
        public static class Extra {public MappingMethod z,A,q,v;}}
    """,
    "gg/vape/module/Mod.java": """package gg.vape.module;import java.util.*;import gg.vape.unmap.*;import gg.vape.event.*;
        public class Mod implements gg.vape.event.EventListener {private final String name;private boolean enabled;public final List<Object> values=new ArrayList<Object>();private final Bendable bind;
        public Mod(String n,int c){name=n;bind=C$src$Lgg_vape_unmap_Bendable_$1we4j6l();}protected Bendable C$src$Lgg_vape_unmap_Bendable_$1we4j6l(){return new ModBendable(this);}
        public String getName(){return name;}public void onBindActivated(){}public void onEnable(){}public void onDisable(){}public boolean isEnabled(){return enabled;}
        public void setEnabled(boolean b){if(enabled==b)return;enabled=b;if(b){EventBus.getInstance().registerListener(this);onEnable();}else{onDisable();EventBus.getInstance().unregisterListener(this);}}
        public void setEnabled(boolean a,boolean b){setEnabled(a);}public void addValue(Object... v){values.addAll(Arrays.asList(v));}public void setSuffix(String s){}public Bendable getBind(){return bind;}}
    """,
    "gg/vape/module/render/Freecam.java": """package gg.vape.module.render;import gg.vape.module.Mod;import gg.vape.wrapper.impl.EntityOtherPlayerMP;
        public class Freecam extends Mod {public Freecam(){super(\"Freecam\",0);}public final Bool spawnFakePlayer=new Bool(),moveFakePlayer=new Bool();
        public final Number horizontalSpeed=new Number(),verticalSpeed=new Number();public final Claim rotationClaim=new Claim();
        public boolean initializationPending,disableRequested;public int fakeEntityId;public EntityOtherPlayerMP fakePlayer;
        public void removeFakePlayer(){}public void completeDisable(){}public static class Bool {public Boolean getEffectiveValue(){return false;}}
        public static class Number {public Double getValue(){return 3.0;}}public static class Claim {public void acquire(Freecam m){}}}
    """,
    "gg/vape/wrapper/impl/ForgeVersion.java": """package gg.vape.wrapper.impl;public class ForgeVersion {private final int id;private ForgeVersion(int i){id=i;}public static int version=110;
        public static final ForgeVersion MC_1_7_10=new ForgeVersion(1),MC_1_12_2=new ForgeVersion(12),MC_1_16_5=new ForgeVersion(35),MC_1_17=new ForgeVersion(37),
        MC_1_20_6=new ForgeVersion(54),MC_1_21_4=new ForgeVersion(57),MC_1_21_11=new ForgeVersion(61),MC_26_1=new ForgeVersion(100),MC_26_2=new ForgeVersion(110);
        public boolean d(){return version>=id;}public boolean v(){return version<id;}public boolean L(){return version==id;}public boolean Y(){return version>id;}
        public Condition b(){return new Condition();}public static class Condition {public boolean y(){return false;}}}
    """,
    "gg/vape/wrapper/impl/EntityPlayerSP.java": """package gg.vape.wrapper.impl;public class EntityPlayerSP extends EntityLivingBase {
        public EntityPlayerSP(State s){super(s);}public float j(){return state.previousYaw;}public float D(){return state.previousPitch;}
        public void F(float f){}public void d(float f){}public void E(float f){}public void a(float f){}public float q$src$F$1u6qsjx(){return 0;}
        public float t$src$F$1u8e6c0(){return 0;}public float x$src$F$1ualcpg(){return 0;}public float n$src$F$1u53eru(){return 0;}
        public double z(){return 3;}public double N(){return 4;}public double h(){return 8;}public float X(){return 1.5f;}
        public double f(){return 0;}public double H(){return 0;}public double R(){return 0;}public double M(){return 0;}public double W(){return 0;}public double m$src$D$fwnne5(){return 0;}
        public float s(){return state.yaw;}public float P$src$F$14ztfk8(){return state.yaw;}public boolean b$src$Z$fqlxe4(){return false;}
        public double t(){return 0;}public double q(){return 0;}public double T(){return 0;}public float w$src$F$15l9epb(){return 20;}
        public String getName(){return \"fixture\";}public MovementInput movementInput(){return new MovementInput();}public void M(float f){}public void k$src$V$5315b7(float f){}
        public void R(boolean b){}public Bridge getFreecamPlayerBridge(){return new Bridge();}public static class Bridge {public void resetBobbingState(){}}}
    """,
    "gg/vape/wrapper/impl/World.java": """package gg.vape.wrapper.impl;public class World {protected final Object object;public World(Object o){object=o;}
        public Object getObject(){return object;}public boolean isNull(){return object==null;}public boolean isNotNull(){return object!=null;}
        public EntityOtherPlayerMP V(int i){return new EntityOtherPlayerMP();}public void D(int i,EntityOtherPlayerMP e){}}
    """,
    "gg/vape/wrapper/impl/WorldClient.java": "package gg.vape.wrapper.impl;public class WorldClient extends World {public WorldClient(Object o){super(o);}}",
    "gg/vape/wrapper/impl/GameSettings.java": """package gg.vape.wrapper.impl;public class GameSettings {public int perspective;public float sensitivity=.5f;public boolean available=true;
        public boolean isNotNull(){return available;}public int x(){return perspective;}public void I(int p){perspective=p;}public float y(){return sensitivity;}
        public boolean k(){return true;}public void O(boolean b){}private KeyBinding key(){return new KeyBinding(null);}public KeyBinding Y(){return key();}public KeyBinding s(){return key();}
        public KeyBinding x$src$Lgg_vape_wrapper_impl_KeyBinding_$1cf7isg(){return key();}public KeyBinding g$src$Lgg_vape_wrapper_impl_KeyBinding_$qqn5n3(){return key();}
        public KeyBinding O(){return key();}public KeyBinding d$src$Lgg_vape_wrapper_impl_KeyBinding_$adn2z0(){return key();}public KeyBinding r(){return key();}}
    """,
    "gg/vape/wrapper/impl/DeltaTracker.java": "package gg.vape.wrapper.impl;public class DeltaTracker {private final Object o;public DeltaTracker(Object o){this.o=o;}public float getGameTimeDeltaPartialTick(boolean b){return ((fixture.DeltaTracker)o).partial;}}",
    "gg/vape/wrapper/impl/EntityRenderer.java": "package gg.vape.wrapper.impl;public class EntityRenderer {public ActiveRenderInfo l(){return Minecraft.camera;}}",
    "gg/vape/wrapper/impl/FontRenderer.java": "package gg.vape.wrapper.impl;public class FontRenderer {}",
    "gg/vape/wrapper/impl/RenderManager.java": "package gg.vape.wrapper.impl;public class RenderManager {}",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl;import java.util.concurrent.*;public class Minecraft {
        private static Thread gameThread;private static final ConcurrentLinkedQueue<Runnable> tasks=new ConcurrentLinkedQueue<Runnable>();
        public static Object world=new Object();public static EntityLivingBase.State player=new EntityLivingBase.State(40,15);public static boolean screenOpen;
        public static final GameSettings settings=new GameSettings();public static final MouseHandler mouse=new MouseHandler();public static final ActiveRenderInfo camera=new ActiveRenderInfo();
        public static WorldClient theWorld(){return new WorldClient(world);}public static EntityPlayerSP thePlayer(){return new EntityPlayerSP(player);}
        public static GuiScreen currentScreen(){return new GuiScreen();}public static GameSettings gameSettings(){return settings;}public static MouseHandler s(){return mouse;}
        public static Thread getGameThread(){return gameThread;}public static void markGameThread(){gameThread=Thread.currentThread();}public static void v(Runnable r){tasks.add(r);}
        public static int pendingTasks(){return tasks.size();}public static void runPendingGameThreadTasks(){Runnable r;while((r=tasks.poll())!=null)r.run();}
        public static EntityRenderer m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf(){return new EntityRenderer();}public static RenderManager D(){return new RenderManager();}
        public static FontRenderer getFontRenderer(){return new FontRenderer();}public static Timer getTimer(){return new Timer();}public static class Timer {public float renderPartialTicks(){return .5f;}}}
    """,
    "fixture/DeltaTracker.java": "package fixture;public class DeltaTracker {public float partial=.5f;}",
    "fixture/Probe.java": """package fixture;import java.util.*;public class Probe {public static final List<String> trace=new ArrayList<String>();public static final List<Float> samples=new ArrayList<Float>();
        public static boolean nested;public static float nestedAfter;public static int tasksDuringNested;}
    """,
    "fixture/GameRenderer.java": """package fixture;import gg.vape.wrapper.impl.Minecraft;import gg.vape.render.OffscreenRenderContext;public class GameRenderer {
        public void update(DeltaTracker delta){Probe.trace.add(OffscreenRenderContext.offscreen?\"body-nested\":\"body\");Probe.samples.add(Minecraft.player.yaw);
            if(Probe.nested&&!OffscreenRenderContext.offscreen){Probe.nested=false;float yaw=Minecraft.player.yaw,pitch=Minecraft.player.pitch;
                Minecraft.player.yaw=-80;Minecraft.player.pitch=-20;OffscreenRenderContext.offscreen=true;Minecraft.v(()->Probe.trace.add(\"queued\"));update(delta);
                Probe.nestedAfter=Minecraft.player.yaw;Probe.tasksDuringNested=Minecraft.pendingTasks();OffscreenRenderContext.offscreen=false;
                Minecraft.player.yaw=yaw;Minecraft.player.pitch=pitch;}}
        public void renderLevel(DeltaTracker delta){Probe.trace.add(\"level\");}}
    """,
})

# These less-interesting event types exist solely so the real controllers can
# be registered by the real EventBus; the injected events use production code.
event_stub = """package gg.vape.event.impl;import gg.vape.event.*;public class StubEvent extends Event {
    private static final EventListeners LISTENERS=new EventListeners();public static EventListeners getEventListeners(){return LISTENERS;}
    public EventListeners getListeners(){return LISTENERS;}}
"""
STUBS["gg/vape/event/impl/StubEvent.java"] = event_stub
for name in ("EventPostRenderTick", "EventPostRenderWorldPass", "EventPostTick", "EventPreTick", "EventPreLivingTravel",
             "EventPreLocalPlayerTick", "EventPreRenderWorldPass", "EventRenderPlayerPost", "EventRenderPlayerPre", "EventWorldChange",
             "EventPreRenderHand", "EventPostRenderHand", "EventMouseOverUpdate"): 
    STUBS["gg/vape/event/impl/" + name + ".java"] = ("package gg.vape.event.impl;public class %s extends StubEvent {public %s(){}public %s(Object o){}}" % (name, name, name))
STUBS["gg/vape/event/impl/EventFogDensity.java"] = "package gg.vape.event.impl;public class EventFogDensity extends StubEvent {public EventFogDensity(float f){}}"
STUBS["gg/vape/event/impl/EventRender2D.java"] = "package gg.vape.event.impl;public class EventRender2D extends StubEvent {public static void create(){}}"
STUBS["gg/vape/event/impl/EventKeyBindingState.java"] = "package gg.vape.event.impl;public class EventKeyBindingState extends StubEvent {public boolean isPressed(){return false;}public Object getKeyBinding(){return null;}}"

REAL = [
    "gg/vape/event/IEvent.java", "gg/vape/event/ICancelableEvent.java", "gg/vape/event/Event.java",
    "gg/vape/event/EventListener.java", "gg/vape/event/EventListeners.java", "gg/vape/event/EventHandler.java", "gg/vape/event/EventPriority.java",
    "gg/vape/event/EventHandlerEntry.java", "gg/vape/event/EventHandlerInvoker.java", "gg/vape/event/ReflectiveEventHandlerInvoker.java",
    "gg/vape/event/EventListenerRegistration.java", "gg/vape/event/EventBus.java", "gg/vape/event/EventTimingHistory.java",
    "gg/vape/event/EventDispatchTrace.java", "gg/vape/event/EventListenerTiming.java",
    "gg/vape/event/impl/EventRenderTickBase.java", "gg/vape/event/impl/EventPreRenderTick.java", "gg/vape/event/impl/ProfileChangeEvent.java",
    "gg/vape/event/impl/EventEntityRendererMouseUpdateBase.java", "gg/vape/event/impl/EventEntityRendererMouseUpdate.java",
    "gg/vape/event/impl/EventPreEntityRendererMouseUpdate.java", "gg/vape/event/impl/EventPostEntityRendererMouseUpdate.java",
    "gg/vape/module/render/hud/HudModule.java", "gg/vape/module/render/hud/HudModuleGroup.java", "gg/vape/module/render/hud/FreeLookHudModule.java",
    "gg/vape/module/render/freecam/FreecamController.java", "gg/vape/module/render/freecam/FreecamModernController.java",
    "gg/vape/mapping/MappingTask.java", "gg/vape/mapping/MappingTaskCallable.java", "gg/vape/mapping/MappingClassBytecodeResolver.java",
    "gg/vape/mapping/BytecodeClassPool.java", "gg/vape/mapping/InjectionParameterSpec.java", "gg/vape/mapping/InsertedCallbackEventMarker.java",
    "gg/vape/mapping/EventInjectionSpec.java", "gg/vape/mapping/JavassistMappingTask.java", "gg/vape/mapping/EntityRendererEventMappingTask.java",
    "gg/vape/mapping/RenderTickEventMappingTask.java", "gg/vape/asm/ITramsformNode.java", "gg/vape/asm/helper/EventBuilder.java",
    "gg/vape/asm/helper/MethodInfo.java", "gg/vape/asm/helper/Local.java", "gg/vape/asm/helper/IndexedLocal.java", "gg/vape/asm/helper/TypedIndexedLocal.java",
    "gg/vape/asm/transform/ClassTransformer.java", "gg/vape/asm/transform/TransformClassWriter.java",
]
REAL += ["gg/vape/mapping/expr/" + name + ".java" for name in (
    "EventFogDensityInjectionExprEditor", "EventRender2DInjectionExprEditor", "EventRender2DStaticCallbackExprEditor",
    "MethodCallInjectionExprEditor", "MethodCallLineCaptureExprEditor", "MethodCallReplacementExprEditor")]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    parser.add_argument("--javassist", required=True)
    parser.add_argument("--asm", required=True)
    parser.add_argument("--asm-tree", help="ASM tree JAR, if not already included in --asm")
    args = parser.parse_args()
    jars = [Path(args.javassist).resolve(), Path(args.asm).resolve()]
    if args.asm_tree:
        jars.append(Path(args.asm_tree).resolve())
    for jar in jars:
        if not jar.is_file():
            parser.error("dependency not found: " + str(jar))
    with tempfile.TemporaryDirectory(prefix="vape-render-hooks-") as directory:
        base = Path(directory)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, content in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources += [str(SRC / name) for name in REAL]
        sources.append(str(ROOT / "tools/tests/RenderHookIntegrationTest.java"))
        cp = os.pathsep.join(str(jar) for jar in jars)
        subprocess.run([args.javac, "--release", "8", "-g", "-encoding", "UTF-8", "-cp", cp, "-d", str(classes)] + sources, cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", os.pathsep.join([str(classes), cp]), "RenderHookIntegrationTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
