#!/usr/bin/env python3
"""Exercise the real modern Freecam camera hooks with headless game doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/event/EventHandler.java": "package gg.vape.event; import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) public @interface EventHandler {}",
    "gg/vape/module/render/freecam/FreecamController.java": "package gg.vape.module.render.freecam; public abstract class FreecamController<T> {protected final T module; public FreecamController(T m){module=m;}public abstract void onEnable();public abstract void onDisable();}",
    "gg/vape/module/render/Freecam.java": """package gg.vape.module.render; import gg.vape.wrapper.impl.EntityOtherPlayerMP;
        public class Freecam {public final Bool spawnFakePlayer=new Bool(),moveFakePlayer=new Bool(); public final Number horizontalSpeed=new Number(),verticalSpeed=new Number();
        public final Claim rotationClaim=new Claim(); public boolean initializationPending,disableRequested;public int fakeEntityId,removals;public EntityOtherPlayerMP fakePlayer;
        public void setEnabled(boolean a,boolean b){if(!a)disableRequested=true;} public void removeFakePlayer(){removals++;fakeEntityId=0;fakePlayer=null;} public void completeDisable(){}
        public static class Bool {public boolean value;public Boolean getEffectiveValue(){return value;}} public static class Number {public Double getValue(){return 3.0;}} public static class Claim {public void acquire(Freecam m){}}}
    """,
    "gg/vape/config/ClientSettings.java": "package gg.vape.config; import gg.vape.wrapper.impl.KeyBinding; public class ClientSettings {public static int released;public static boolean isPhysicalKeyDown(KeyBinding k){return false;}public static void releaseReservedEntityId(int i){released=i;}public static int reserveEntityId(){return 1;}}",
    "gg/vape/input/KeyboardInput.java": "package gg.vape.input; public class KeyboardInput {public static boolean isKeyDown(int k){return false;}}",
    "gg/vape/module/control/SharedModuleControlClaims.java": "package gg.vape.module.control; public class SharedModuleControlClaims {public static final Pass renderPass=new Pass();public static class Pass {public boolean blocked;public boolean isRenderBlocked(){return blocked;}}}",
    "gg/vape/render/OffscreenRenderContext.java": "package gg.vape.render;public class OffscreenRenderContext {public static boolean offscreen;public static boolean isRenderingOffscreen(){return offscreen;}}",
    "gg/vape/utils/MathUtil.java": "package gg.vape.utils; public class MathUtil {public static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}}",
    "gg/vape/wrapper/impl/ForgeVersion.java": "package gg.vape.wrapper.impl; public class ForgeVersion {public static int version;private final int id;private ForgeVersion(int n){id=n;}public static final ForgeVersion MC_1_21_11=new ForgeVersion(61),MC_26_2=new ForgeVersion(110);public boolean d(){return version>=id;}}",
    "gg/vape/wrapper/impl/Vec3.java": "package gg.vape.wrapper.impl; public class Vec3 {public final double x,y,z;private Vec3(double a,double b,double c){x=a;y=b;z=c;}public static Vec3 create(double a,double b,double c){return new Vec3(a,b,c);}}",
    "gg/vape/wrapper/impl/ActiveRenderInfo.java": "package gg.vape.wrapper.impl; public class ActiveRenderInfo {public int writes,frustumWrites;public Vec3 position,frustum;public boolean isNull(){return false;}public void g(Vec3 p){position=p;writes++;}public boolean repositionCullFrustum(double x,double y,double z){frustum=Vec3.create(x,y,z);frustumWrites++;return true;}}",
    "gg/vape/wrapper/impl/KeyBinding.java": "package gg.vape.wrapper.impl; public class KeyBinding {public KeyBinding(Object o){}}",
    "gg/vape/wrapper/impl/MovementInput.java": "package gg.vape.wrapper.impl; public class MovementInput {public void B(float f){}public void M(float f){}public void V(boolean b){}public void setCancelled(boolean b){}public Input getFreecamInput(){return new Input();}public static class Input {public void setSprinting(boolean b){}}}",
    "gg/vape/wrapper/impl/GameProfile.java": "package gg.vape.wrapper.impl; import java.util.UUID; public class GameProfile {public static GameProfile create(UUID id,String s){return new GameProfile();}}",
    "gg/vape/wrapper/impl/EntityOtherPlayerMP.java": """package gg.vape.wrapper.impl; import java.util.UUID;public class EntityOtherPlayerMP {
        public static EntityOtherPlayerMP create(World w,GameProfile p){return new EntityOtherPlayerMP();}public Object getObject(){return this;}public boolean isNull(){return false;}public boolean M$src$Z$ff28xj(){return false;}
        public void M(EntityPlayerSP p,boolean b){}public void Q(int i){}public void y(UUID u){}public void t(double x,double y,double z,float a,float b){}
        public void n(double d){}public void w(double d){}public void A(double d){}public void C(double d){}public void L(double d){}public void s(double d){}
        public void H(float f){}public void D(float f){}public void z(float f){}public void o(float f){}public void C(float f){}public void l(float f){}public void U(boolean b){}public void E(double a,double b,double c){} }
    """,
    "gg/vape/wrapper/impl/EntityPlayerSP.java": """package gg.vape.wrapper.impl; public class EntityPlayerSP {
        public float yaw=40,pitch=15,prevYaw=40,prevPitch=15,renderYaw,renderPitch,prevRenderYaw,prevRenderPitch;public int writes;
        public boolean isNull(){return false;}public Object getObject(){return this;}public float J(){return yaw;}public float V(){return pitch;}public float j(){return prevYaw;}public float D(){return prevPitch;}
        public void H(float v){yaw=v;writes++;}public void D(float v){prevYaw=v;writes++;}public void C(float v){pitch=v;writes++;}public void l(float v){prevPitch=v;writes++;}
        public void z(float v){writes++;}public void o(float v){writes++;}public void F(float v){renderYaw=v;writes++;}public void d(float v){renderPitch=v;writes++;}public void E(float v){prevRenderYaw=v;writes++;}public void a(float v){prevRenderPitch=v;writes++;}
        public float q$src$F$1u6qsjx(){return renderYaw;}public float t$src$F$1u8e6c0(){return renderPitch;}public float x$src$F$1ualcpg(){return prevRenderYaw;}public float n$src$F$1u53eru(){return prevRenderPitch;}
        public double z(){return 3;}public double N(){return 4;}public double h(){return 8;}public float X(){return 1.5f;}public double f(){return 0;}public double H(){return 0;}public double R(){return 0;}public double M(){return 0;}public double W(){return 0;}public double m$src$D$fwnne5(){return 0;}
        public float s(){return yaw;}public float P$src$F$14ztfk8(){return yaw;}public boolean b$src$Z$fqlxe4(){return false;}public double t(){return 0;}public double q(){return 0;}public double T(){return 0;}public float w$src$F$15l9epb(){return 20;}
        public String getName(){return "fixture";}public MovementInput movementInput(){return new MovementInput();}public void M(float f){}public void k$src$V$5315b7(float f){}public void R(boolean b){}
        public Bridge getFreecamPlayerBridge(){return new Bridge();}public static class Bridge {public void resetBobbingState(){}}}
    """,
    "gg/vape/wrapper/impl/World.java": "package gg.vape.wrapper.impl; public class World {private final Object handle;public World(Object o){handle=o;}public Object getObject(){return handle;}public boolean isNull(){return handle==null;}public EntityOtherPlayerMP V(int i){return new EntityOtherPlayerMP();}public void D(int i,EntityOtherPlayerMP e){}}",
    "gg/vape/wrapper/impl/MouseHandler.java": "package gg.vape.wrapper.impl; public class MouseHandler {public double x,y;public double R(){return x;}public double b(){return y;}}",
    "gg/vape/wrapper/impl/GameSettings.java": """package gg.vape.wrapper.impl;public class GameSettings {public boolean bobbing=true;public int writes;public boolean k(){return bobbing;}public void O(boolean b){bobbing=b;writes++;}public float y(){return .5f;}
        private KeyBinding key(){return new KeyBinding(null);}public KeyBinding Y(){return key();}public KeyBinding s(){return key();}
        public KeyBinding x$src$Lgg_vape_wrapper_impl_KeyBinding_$1cf7isg(){return key();}public KeyBinding g$src$Lgg_vape_wrapper_impl_KeyBinding_$qqn5n3(){return key();}
        public KeyBinding O(){return key();}public KeyBinding d$src$Lgg_vape_wrapper_impl_KeyBinding_$adn2z0(){return key();}public KeyBinding r(){return key();}}
    """,
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl;public class Minecraft {public static EntityPlayerSP player;public static MouseHandler mouse;public static ActiveRenderInfo camera;public static GameSettings settings;public static Object world;public static int playerReads,worldReads;
        public static void reset(){player=new EntityPlayerSP();mouse=new MouseHandler();camera=new ActiveRenderInfo();settings=new GameSettings();world=new Object();playerReads=worldReads=0;}public static EntityPlayerSP thePlayer(){playerReads++;return player;}public static World theWorld(){worldReads++;return new World(world);}
        public static Screen currentScreen(){return new Screen();}public static MouseHandler s(){return mouse;}public static GameSettings gameSettings(){return settings;}
        public static Renderer m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf(){return new Renderer();}public static class Screen {public boolean isNotNull(){return false;}public boolean isNull(){return true;}}
        public static class Renderer {public ActiveRenderInfo l(){return camera;}}}
    """,
    "gg/vape/event/impl/EventEntityRendererMouseUpdate.java": "package gg.vape.event.impl; public class EventEntityRendererMouseUpdate {private final float p;public EventEntityRendererMouseUpdate(float p){this.p=p;}public float getPartialTicks(){return p;}}",
    "gg/vape/event/impl/EventKeyBindingState.java": "package gg.vape.event.impl; public class EventKeyBindingState {public boolean isPressed(){return false;}public Object getKeyBinding(){return null;}public void setCancelled(boolean b){}}",
}
for name in ("EventPostEntityRendererMouseUpdate", "EventPostRenderTick", "EventPostTick", "EventPreEntityRendererMouseUpdate",
             "EventPreLivingTravel", "EventPreLocalPlayerTick", "EventPreRenderTick", "EventPreTick"):
    STUBS["gg/vape/event/impl/" + name + ".java"] = "package gg.vape.event.impl; public class " + name + " {}"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="vape-freecam-test-") as directory:
        temp = Path(directory)
        classes = temp / "classes"
        classes.mkdir()
        sources = []
        for name, content in STUBS.items():
            path = temp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources += [str(ROOT / "src/main/java/gg/vape/module/render/freecam/FreecamModernController.java"),
                    str(ROOT / "tools/tests/FreecamCameraHookTest.java")]
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources, cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "FreecamCameraHookTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
