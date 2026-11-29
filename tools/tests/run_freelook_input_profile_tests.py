#!/usr/bin/env python3
"""Test Freelook through real input, binds, values, profile loading and EventBus.

Minecraft, UI, the module manager and native services are doubles. This test
uses the actual Mod, Freelook, Profile, ProfilesManager, input state/dispatch,
value serialization and event bus; it does not launch Minecraft.
"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

from run_profile_integration_tests import STUBS as PROFILE_STUBS, REAL as PROFILE_REAL
from run_render_hook_integration_tests import STUBS as RENDER_STUBS

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "src/main/java"
STUBS = dict(PROFILE_STUBS)
for name in (
    "gg/vape/module/Mod.java", "gg/vape/module/render/hud/HudModule.java", "gg/vape/event/EventBus.java",
    "gg/vape/event/impl/ProfileChangeEvent.java", "gg/vape/input/KeyboardInput.java", "gg/vape/input/MouseInput.java",
    "gg/vape/input/BindActivationMode.java",
):
    STUBS.pop(name)
for name in (
    "gg/vape/render/OffscreenRenderContext.java", "gg/vape/rotation/RotationManager.java",
    "gg/vape/module/control/SharedModuleControlClaims.java", "gg/vape/wrapper/impl/World.java",
    "gg/vape/wrapper/impl/WorldClient.java", "gg/vape/wrapper/impl/GameSettings.java", "gg/vape/wrapper/impl/MouseHandler.java",
    "gg/vape/wrapper/impl/GuiScreen.java", "gg/vape/wrapper/impl/DeltaTracker.java", "gg/vape/wrapper/impl/EntityRenderer.java",
    "gg/vape/wrapper/impl/FontRenderer.java", "gg/vape/wrapper/impl/RenderManager.java", "gg/vape/wrapper/impl/KeyBinding.java",
    "gg/vape/wrapper/impl/ForgeVersion.java", "gg/vape/utils/render/shader/ShaderProgram.java", "gg/vape/mapping/MappingMethod.java",
    "gg/vape/event/GeneratedEventHandlerInvoker.java", "gg/vape/event/impl/StubEvent.java", "fixture/DeltaTracker.java",
):
    STUBS[name] = RENDER_STUBS[name]
for name in (
    "EventPostRenderTick", "EventPostRenderWorldPass", "EventPostTick", "EventPreTick", "EventPreRenderWorldPass",
    "EventRenderPlayerPost", "EventRenderPlayerPre", "EventWorldChange",
):
    STUBS["gg/vape/event/impl/" + name + ".java"] = RENDER_STUBS["gg/vape/event/impl/" + name + ".java"]

STUBS.update({
    "org/lwjgl/input/Keyboard.java": "package org.lwjgl.input;public class Keyboard {public static String getKeyName(int k){return Integer.toString(k);}}",
    "gg/vape/unmap/PropertyContainer.java": "package gg.vape.unmap;public class PropertyContainer {public static final int LEGACY_FLAG=1,NEW_BADGE=2,BETA_BADGE=3;public boolean getProperty(int p){return false;}}",
    "gg/vape/module/SubModule.java": "package gg.vape.module;public class SubModule extends Mod {public SubModule(){super(\"sub\");}public Object getParent(){return null;}public boolean isSelectedSubModule(){return false;}public boolean isParentEnabled(){return false;}}",
    "gg/vape/module/UtilityMod.java": "package gg.vape.module;public class UtilityMod extends Mod {public UtilityMod(){super(\"utility\");}}",
    "gg/vape/module/render/Search.java": "package gg.vape.module.render;public class Search extends gg.vape.module.Mod {public Search(){super(\"Search\");}}", 
    "gg/vape/module/ModuleDisplayScope.java": "package gg.vape.module;public enum ModuleDisplayScope {ALL}",
    "gg/vape/module/ModuleDisplayInfo.java": "package gg.vape.module;public class ModuleDisplayInfo {}",
    "gg/vape/module/DelayedModuleToggleTask.java": "package gg.vape.module;public class DelayedModuleToggleTask implements Runnable {public DelayedModuleToggleTask(Mod m,long n,boolean b){}public void setRunning(boolean b){}public void run(){}}",
    "gg/vape/module/MinecraftVersionConstraint.java": "package gg.vape.module;public class MinecraftVersionConstraint {public static java.util.List<MinecraftVersionConstraint> L(MinecraftVersionConstraint... a){return java.util.Collections.emptyList();}}",
    "gg/vape/module/render/Freecam.java": "package gg.vape.module.render;public class Freecam extends gg.vape.module.Mod {public Freecam(){super(\"Freecam\");}}",
    "gg/vape/notification/NotificationType.java": "package gg.vape.notification;public enum NotificationType {INFO,WARNING}",
    "gg/vape/notification/NotificationText.java": "package gg.vape.notification;public class NotificationText {public static String localize(String s){return s;}}",
    "gg/vape/notification/ReusableTextNotification.java": "package gg.vape.notification;public class ReusableTextNotification {public ReusableTextNotification(NotificationType t,String a,String b,long n){}public void setDefaultDuration(long n){}public ReusableTextNotification withTitle(String s){return this;}public ReusableTextNotification withMessage(String s){return this;}public ReusableTextNotification reset(){return this;}}",
    "gg/vape/value/ValueDisplayDescriptor.java": "package gg.vape.value;public class ValueDisplayDescriptor {}",
    "gg/vape/value/ModuleValueDisplayFormatter.java": """package gg.vape.value;import java.util.*;import gg.vape.ui.click.frame.impl.main.ClickGuiModuleCardRenderState;public class ModuleValueDisplayFormatter {
        public static String formatDescriptorSummary(List<ValueDisplayDescriptor> a){return \"\";}public static String formatValueSummary(List<Value<?,?>> a){return \"\";}
        public static List<ClickGuiModuleCardRenderState> buildDescriptorRenderStates(List<ValueDisplayDescriptor> a){return Collections.emptyList();}
        public static List<ClickGuiModuleCardRenderState> buildValueRenderStates(List<Value<?,?>> a){return Collections.emptyList();}}
    """,
    "gg/vape/ui/click/frame/impl/main/ClickGuiModuleCardRenderState.java": "package gg.vape.ui.click.frame.impl.main;public class ClickGuiModuleCardRenderState {}",
    "gg/vape/ui/click/frame/impl/hud/HudModuleFrameBase.java": "package gg.vape.ui.click.frame.impl.hud;public class HudModuleFrameBase extends gg.vape.ui.click.frame.Frame {public void clampToVisibleScreen(){}}",
    "gg/vape/event/impl/EventModStateChange.java": "package gg.vape.event.impl;import gg.vape.module.Mod;public class EventModStateChange extends StubEvent {public EventModStateChange(Mod m,boolean b){}}",
    "gg/vape/input/InputEventDispatcher.java": """package gg.vape.input;public class InputEventDispatcher {private static final InputEventDispatcher I=new InputEventDispatcher();
        private final KeyboardInputState keyboard=new KeyboardInputState();private final MouseInputState mouse=new MouseInputState();
        public static InputEventDispatcher getInstance(){return I;}public KeyboardInputState getKeyboardState(){return keyboard;}public MouseInputState getMouseState(){return mouse;}}
    """,
    "gg/vape/manager/client/OnlineConnectionManager.java": """package gg.vape.manager.client;import gg.vape.event.impl.*;public class OnlineConnectionManager {public static final OnlineConnectionManager INSTANCE=new OnlineConnectionManager();
        public Settings getSettings(){return new Settings();}public static class Settings {public void handleKeyPress(EventKeyPress e){}public void handleMouseButton(EventMouseButton e){}}}
    """,
    "gg/vape/ui/click/GuiScreenNativeCallbackBridge.java": "package gg.vape.ui.click;public class GuiScreenNativeCallbackBridge {public static void mouseClicked(Object o,int x,int y,int b){}public static void handleMouseInput(Object o){}}",
    "gg/vape/wrapper/impl/EntityLivingBase.java": """package gg.vape.wrapper.impl;public class EntityLivingBase extends Entity {
        public static class State {public float yaw,pitch,previousYaw,previousPitch,headYaw,bodyYaw;public int writes;public Thread lastWriteThread;public State(float y,float p){yaw=y;pitch=p;}}
        protected final State state;public EntityLivingBase(Object s){state=(State)s;}public Object getObject(){return state;}public boolean isNull(){return state==null;}
        public float V(){return state.pitch;}public float J(){return state.yaw;}public float w$src$F$15l9epb(){return 1;}
        private void wrote(){state.writes++;state.lastWriteThread=Thread.currentThread();}public void H(float v){state.yaw=v;wrote();}public void D(float v){state.previousYaw=v;wrote();}
        public void z(float v){state.headYaw=v;wrote();}public void o(float v){state.bodyYaw=v;wrote();}public void C(float v){state.pitch=v;wrote();}public void l(float v){state.previousPitch=v;wrote();}}
    """,
    "gg/vape/wrapper/impl/EntityPlayerSP.java": """package gg.vape.wrapper.impl;public class EntityPlayerSP extends EntityLivingBase {public EntityPlayerSP(){super(null);}public EntityPlayerSP(State s){super(s);}
        public boolean canEntityBeSeen(Entity e){return true;}public ItemStack getHeldItemHand(){return new ItemStack();}public ItemStack i(EnumHand h){return new ItemStack();}
        public InventoryPlayer V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6(){return new InventoryPlayer();}}
    """,
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl;import java.util.concurrent.*;public class Minecraft {
        private static Thread gameThread;private static final ConcurrentLinkedQueue<Runnable> tasks=new ConcurrentLinkedQueue<Runnable>();
        public static Object world=new Object();public static EntityLivingBase.State player=new EntityLivingBase.State(40,15);public static boolean screenOpen;
        public static final GameSettings settings=new GameSettings();public static final MouseHandler mouse=new MouseHandler();
        public static WorldClient theWorld(){return new WorldClient(world);}public static EntityPlayerSP thePlayer(){return new EntityPlayerSP(player);}
        public static GuiScreen currentScreen(){return new GuiScreen();}public static GameSettings gameSettings(){return settings;}public static MouseHandler s(){return mouse;}
        public static Thread getGameThread(){return gameThread;}public static void markGameThread(){gameThread=Thread.currentThread();}public static void v(Runnable r){tasks.add(r);}
        public static int pendingTasks(){return tasks.size();}public static void runPendingGameThreadTasks(){Runnable r;while((r=tasks.poll())!=null)r.run();}
        public static EntityRenderer m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf(){return new EntityRenderer();}public static RenderManager D(){return new RenderManager();}
        public static FontRenderer getFontRenderer(){return new FontRenderer();}public static Timer getTimer(){return new Timer();}public static int J(){return 1920;}public static int h(){return 1080;}
        public static class Timer {public float renderPartialTicks(){return .5f;}}}
    """,
})
# The renderer wrapper is never used by this suite.
STUBS["gg/vape/wrapper/impl/World.java"] = "package gg.vape.wrapper.impl;public class World {protected final Object object;public World(Object o){object=o;}public Object getObject(){return object;}public boolean isNull(){return object==null;}public boolean isNotNull(){return object!=null;}}"
STUBS["gg/vape/wrapper/impl/EntityRenderer.java"] = "package gg.vape.wrapper.impl;public class EntityRenderer {}"
STUBS["gg/vape/wrapper/impl/GuiScreen.java"] = "package gg.vape.wrapper.impl;public class GuiScreen {public Object getObject(){return Minecraft.screenOpen?this:null;}public boolean isNotNull(){return Minecraft.screenOpen;}public boolean isNull(){return !Minecraft.screenOpen;}}"
STUBS["gg/vape/wrapper/impl/GameSettings.java"] = STUBS["gg/vape/wrapper/impl/GameSettings.java"].replace(
    "public boolean k()", "public KeyBinding y$src$Lgg_vape_wrapper_impl_KeyBinding_$1hvjjoh(){return new KeyBinding(null);}public boolean k()")
STUBS["gg/vape/ui/click/frame/Frame.java"] = "package gg.vape.ui.click.frame;public class Frame extends FrameComponent {public void setVisible(boolean b){}public void c(boolean b){}}"
STUBS["gg/vape/utils/MathUtil.java"] = STUBS["gg/vape/utils/MathUtil.java"].replace(
    "public static double roundToIncrement", "public static float clamp(float x,float a,float b){return Math.max(a,Math.min(b,x));}public static double roundToIncrement")
STUBS["gg/vape/config/ClientSettings.java"] = STUBS["gg/vape/config/ClientSettings.java"].replace(
    "public static boolean isInputDown(int code){return false;}",
    "public final gg.vape.value.BooleanValue thirdPersonAimView=gg.vape.value.BooleanValue.create(null,\"aim\",false);"
    "public static int getPlatformKeyCode(KeyBinding b){return 999;}"
    "public static boolean isInputDown(int code){return code<0?gg.vape.input.MouseInput.isButtonDown(100+code):gg.vape.input.KeyboardInput.isKeyDown(code);}")
STUBS["gg/vape/module/none/ClientSettings.java"] = STUBS["gg/vape/module/none/ClientSettings.java"].replace(
    "public static ClientSettings INSTANCE=new ClientSettings();", "public static ClientSettings INSTANCE=new ClientSettings();public boolean inputEnabled=true;public boolean isInputEnabled(){return inputEnabled;}public boolean handleSearchShortcut(gg.vape.event.impl.EventKeyPress e){return false;}")

vape = STUBS["gg/vape/Vape.java"]
vape = vape.replace("public class Vape {", "public class Vape {public static void debugLog(String s){}public NotificationManager getNotificationManager(){return null;}public Hooks getPrimaryMappingTaskSet(){return new Hooks();}public static class Hooks {public void f(){}}public static class NotificationManager {public void show(Object... x){}}")
vape = vape.replace("public JsonObject toJson(){return new JsonObject();} public void loadJson(JsonObject o){}", "public JsonObject toJson(){return new JsonObject();} public void loadJson(JsonObject o){}public void addModule(Mod m){}public void removeModule(Mod m){}")
vape = vape.replace("public final List<Mod> top=new ArrayList<Mod>();", "public final List<Mod> top=new ArrayList<Mod>();public final gg.vape.module.render.Freecam freecam=new gg.vape.module.render.Freecam();")
vape = vape.replace("return type.cast(new gg.vape.module.utility.InventoryManager());", "return type.cast(type==gg.vape.module.render.Freecam.class?freecam:new gg.vape.module.utility.InventoryManager());")
vape = vape.replace("m.enabled=false;", "m.setEnabled(false,true);")
vape = vape.replace("m.enabled=Boolean.TRUE.equals(b);", "m.setEnabled(Boolean.TRUE.equals(b),true);")
vape = vape.replace("if(b!=null)m.enabled=b;", "if(b!=null && m.isEnabled()!=b.booleanValue())m.setEnabled(b.booleanValue(),true);")
vape = vape.replace("if(m.enabled &&", "if(m.isEnabled() &&").replace("m.getName(),m.enabled)", "m.getName(),m.isEnabled())")
STUBS["gg/vape/Vape.java"] = vape

REAL = [ROOT / name for name in PROFILE_REAL if name != "tools/tests/ProfileIntegrationTest.java"]
REAL += [SRC / name for name in (
    "gg/vape/module/Mod.java", "gg/vape/unmap/ModBendable.java", "gg/vape/module/render/hud/HudModule.java",
    "gg/vape/module/render/hud/HudModuleGroup.java", "gg/vape/module/render/hud/FreeLookHudModule.java",
    "gg/vape/input/BindActivationMode.java", "gg/vape/input/KeyboardInput.java", "gg/vape/input/MouseInput.java",
    "gg/vape/input/KeyboardInputState.java", "gg/vape/input/MouseInputState.java",
    "gg/vape/event/IEvent.java", "gg/vape/event/ICancelableEvent.java", "gg/vape/event/Event.java", "gg/vape/event/EventListener.java",
    "gg/vape/event/EventListeners.java", "gg/vape/event/EventHandler.java", "gg/vape/event/EventPriority.java", "gg/vape/event/EventHandlerEntry.java",
    "gg/vape/event/EventHandlerInvoker.java", "gg/vape/event/ReflectiveEventHandlerInvoker.java", "gg/vape/event/EventListenerRegistration.java",
    "gg/vape/event/EventBus.java", "gg/vape/event/EventTimingHistory.java", "gg/vape/event/EventDispatchTrace.java", "gg/vape/event/EventListenerTiming.java",
    "gg/vape/event/impl/EventRenderTickBase.java", "gg/vape/event/impl/EventPreRenderTick.java", "gg/vape/event/impl/ProfileChangeEvent.java",
    "gg/vape/event/impl/EventEntityRendererMouseUpdateBase.java", "gg/vape/event/impl/EventEntityRendererMouseUpdate.java",
    "gg/vape/event/impl/EventPreEntityRendererMouseUpdate.java", "gg/vape/event/impl/EventPostEntityRendererMouseUpdate.java",
    "gg/vape/event/impl/EventKeyInputBase.java", "gg/vape/event/impl/EventKeyPress.java", "gg/vape/event/impl/EventMouseButton.java",
)]
REAL.append(ROOT / "tools/tests/FreeLookInputProfileTest.java")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gson", required=True)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    gson = Path(args.gson).resolve()
    if not gson.is_file():
        parser.error("Gson JAR does not exist: " + str(gson))
    with tempfile.TemporaryDirectory(prefix="vape-freelook-input-") as directory:
        base = Path(directory)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, content in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources += [str(path) for path in REAL]
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", str(gson), "-d", str(classes)] + sources, cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", os.pathsep.join([str(classes), str(gson)]), "FreeLookInputProfileTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
