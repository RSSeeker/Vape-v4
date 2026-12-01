#!/usr/bin/env python3
"""Exercise real Freecam/Mod/profile state with game and controller doubles.

The separate Freecam camera-hook suite runs the real modern controller. This
suite covers toggle, profile and legacy cleanup decisions in the real module;
it does not launch Minecraft or exercise packets/rendering.
"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

from run_freelook_input_profile_tests import STUBS as BASE_STUBS, REAL as BASE_REAL

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "src/main/java"
STUBS = dict(BASE_STUBS)
STUBS.pop("gg/vape/module/render/Freecam.java")
STUBS["gg/vape/module/Category.java"] = "package gg.vape.module; public class Category {public static final Category NONE=new Category(), COMBAT=new Category(), WORLD=new Category();}"
STUBS["gg/vape/wrapper/impl/ForgeVersion.java"] = STUBS["gg/vape/wrapper/impl/ForgeVersion.java"].replace(
    "public Condition b(){return new Condition();}",
    "public gg.vape.module.MinecraftVersionConstraint b(){return new gg.vape.module.MinecraftVersionConstraint();}")
STUBS["gg/vape/config/ClientSettings.java"] = STUBS["gg/vape/config/ClientSettings.java"].replace(
    "public static final String FORMAT_CODE=", "public static int released, nextId=-701;public static int reserveEntityId(){return nextId--;}public static void releaseReservedEntityId(int id){released=id;}public static final String FORMAT_CODE=")
STUBS["gg/vape/rotation/RotationManager.java"] = """package gg.vape.rotation;public class RotationManager {
    public static final RotationManager INSTANCE=new RotationManager();public boolean adaptive;public boolean hasAdaptiveController(){return adaptive;}
    public float getManagedYaw(){return 0;}public float getManagedPitch(){return 0;}}
"""
STUBS["gg/vape/rotation/RotationControlClaim.java"] = """package gg.vape.rotation;import gg.vape.module.Mod;public class RotationControlClaim {
    public int acquires,releases;public void setPriority(Mod m,int p){}public boolean acquire(Mod m){acquires++;return true;}public boolean release(Mod m){releases++;return true;}}
"""
STUBS["gg/vape/module/control/SharedModuleControlClaims.java"] = """package gg.vape.module.control;public class SharedModuleControlClaims {
    public static final gg.vape.rotation.RotationControlClaim rotation=new gg.vape.rotation.RotationControlClaim();
    public static final Pass renderPass=new Pass();public static class Pass {public boolean blocked;public boolean isRenderBlocked(){return blocked;}}}
"""
STUBS["gg/vape/mapping/MappedClasses.java"] = STUBS["gg/vape/mapping/MappedClasses.java"].replace(
    "public static Class zS,", "public static Class DN,YB,FW,uy,zS,")
STUBS["gg/vape/wrapper/impl/Entity.java"] = """package gg.vape.wrapper.impl;public class Entity {protected Object handle;public Entity(){}public Entity(Object h){handle=h;}
    public boolean isNull(){return handle==null;}public boolean isNotNull(){return handle!=null;}public boolean isInstance(Class c){return c!=null&&c.isInstance(handle);}
    public Object getObject(){return handle;}public String getName(){return \"fixture\";}}
"""
STUBS["gg/vape/wrapper/impl/EntityLivingBase.java"] = """package gg.vape.wrapper.impl;public class EntityLivingBase extends Entity {
    public static class State {public float yaw,pitch,previousYaw,previousPitch,headYaw,bodyYaw;public int writes;public Thread lastWriteThread;public State(float y,float p){yaw=y;pitch=p;}}
    protected final State state;public EntityLivingBase(Object s){super(s);state=(State)s;}public boolean isNull(){return state==null;}
    public float V(){return state.pitch;}public float J(){return state.yaw;}public float w$src$F$15l9epb(){return 20;}
    protected void wrote(){state.writes++;state.lastWriteThread=Thread.currentThread();}public void H(float v){state.yaw=v;wrote();}public void D(float v){state.previousYaw=v;wrote();}
    public void z(float v){state.headYaw=v;wrote();}public void o(float v){state.bodyYaw=v;wrote();}public void C(float v){state.pitch=v;wrote();}public void l(float v){state.previousPitch=v;wrote();}}
"""
STUBS["gg/vape/wrapper/impl/EntityPlayerSP.java"] = """package gg.vape.wrapper.impl;public class EntityPlayerSP extends EntityLivingBase {public EntityPlayerSP(){super(null);}public EntityPlayerSP(State s){super(s);}
    public boolean canEntityBeSeen(Entity e){return true;}public ItemStack getHeldItemHand(){return new ItemStack();}public ItemStack i(EnumHand h){return new ItemStack();}
    public InventoryPlayer V$src$Lgg_vape_wrapper_impl_InventoryPlayer_$erqak6(){return new InventoryPlayer();}
    public int y$src$I$1ub55de(){return 2;}public double o$src$D$1u5n7bh(){return 3;}public double Q$src$D$1tp5din(){return 4;}public double X$src$D$1tszxo6(){return 5;}
    public float g(){return J();}public float a$src$F$1txy325(){return V();}
    public void H(double v){wrote();}public void u(double v){wrote();}public void l(double v){wrote();}public void n(double v){wrote();}public void w(double v){wrote();}
    public void A(double v){wrote();}public void C(double v){wrote();}public void L(double v){wrote();}public void s(double v){wrote();}public void U(boolean v){wrote();}
    public void Y(double v){wrote();}public void I(double v){wrote();}public void z(double v){wrote();}public void Z(float v){wrote();}public void A(float v){wrote();}
    public void B(double x,double y,double z){wrote();}public void E(double x,double y,double z){wrote();}public void E(int v){wrote();}public void z(boolean v){wrote();}}
"""
STUBS["gg/vape/wrapper/impl/EntityOtherPlayerMP.java"] = """package gg.vape.wrapper.impl;public class EntityOtherPlayerMP extends Entity {public int id;
    public EntityOtherPlayerMP(){handle=this;}public void M(float f){}public void k$src$V$5315b7(float f){}public void R(boolean b){}public void H(float f){}
    public void D(float f){}public void z(float f){}public void o(float f){}public void C(float f){}public void Q(int n){id=n;}
    public double z(){return 3;}public double N(){return 4;}public double h(){return 5;}public double f(){return 0;}public double H(){return 0;}public double R(){return 0;}
    public float J(){return 40;}public float V(){return 15;}public float j(){return 39;}public float D(){return 14;}public boolean b$src$Z$fqlxe4(){return true;}
    public double t(){return 0;}public double q(){return 0;}public double T(){return 0;}}
"""
STUBS["gg/vape/wrapper/impl/World.java"] = """package gg.vape.wrapper.impl;import java.util.*;public class World {protected final Object object;
    public static final Map<Object,Map<Integer,Object>> entities=new IdentityHashMap<Object,Map<Integer,Object>>();public static int removals;
    public World(Object o){object=o;}public Object getObject(){return object;}public boolean isNull(){return object==null;}public boolean isNotNull(){return object!=null;}
    private Map<Integer,Object> contents(){Map<Integer,Object> m=entities.get(object);if(m==null){m=new HashMap<Integer,Object>();entities.put(object,m);}return m;}
    public Entity V(int id){return new Entity(contents().get(id));}public void D(int id,EntityOtherPlayerMP fake){contents().put(id,fake.getObject());}
    public void M(EntityOtherPlayerMP fake){removals++;contents().remove(fake.id);}public void replace(int id,Object entity){contents().put(id,entity);}}
"""
STUBS["gg/vape/wrapper/impl/NetworkManager.java"] = "package gg.vape.wrapper.impl;public class NetworkManager {}"
STUBS["gg/vape/wrapper/impl/Packet.java"] = "package gg.vape.wrapper.impl;public class Packet {public boolean isInstance(Class<?> c){return false;}}"
STUBS["gg/vape/wrapper/impl/UseEntityPacketBridge.java"] = "package gg.vape.wrapper.impl;public class UseEntityPacketBridge {public static boolean isUseEntityPacket(Packet p){return false;}}"
STUBS["gg/vape/utils/PlayerSimulationUtil.java"] = "package gg.vape.utils;import gg.vape.wrapper.impl.EntityOtherPlayerMP;public class PlayerSimulationUtil {public static EntityOtherPlayerMP y(){return new EntityOtherPlayerMP();}public static void t(EntityOtherPlayerMP e,boolean b){}}"
STUBS["gg/vape/module/render/freecam/FreecamController.java"] = """package gg.vape.module.render.freecam;import gg.vape.event.EventListener;import gg.vape.module.Mod;
    public abstract class FreecamController<T extends Mod> implements EventListener {protected final T module;public FreecamController(T m){module=m;}public void onEnable(){}public void onDisable(){}}
"""
STUBS["gg/vape/module/render/freecam/FreecamModernController.java"] = """package gg.vape.module.render.freecam;import gg.vape.event.EventHandler;import gg.vape.event.impl.EventPreTick;import gg.vape.module.render.Freecam;
    public class FreecamModernController extends FreecamController<Freecam> {public int starts,stops;public boolean active;public FreecamModernController(Freecam m){super(m);}
    public void onEnable(){starts++;active=false;module.initializationPending=true;}public void onDisable(){stops++;active=false;module.removeFakePlayer();}
    public boolean isCameraActive(){return active&&!module.disableRequested;}public boolean shouldSuppressViewBobbing(){return false;}
    @EventHandler public void onTick(EventPreTick e){if(module.disableRequested){module.completeDisable();return;}if(module.initializationPending){module.initializationPending=false;active=true;}}}
"""
STUBS["gg/vape/module/render/freecam/FreecamLegacyController.java"] = """package gg.vape.module.render.freecam;import gg.vape.event.EventHandler;import gg.vape.event.impl.EventPreTick;import gg.vape.module.render.Freecam;
    public class FreecamLegacyController extends FreecamController<Freecam> {public int starts,stops;public FreecamLegacyController(Freecam m){super(m);}
    public void onEnable(){starts++;}public void onDisable(){stops++;}
    @EventHandler public void onTick(EventPreTick e){if(module.disableRequested){module.completeDisable();return;}if(module.initializationPending){module.spawnLegacyFakePlayer();module.initializationPending=false;}}}
"""
REAL = [p for p in BASE_REAL if p.name != "FreeLookInputProfileTest.java"]
REAL += [SRC / "gg/vape/module/render/Freecam.java", ROOT / "tools/tests/FreecamLifecycleTest.java"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gson", required=True)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    gson = Path(args.gson).resolve()
    if not gson.is_file():
        parser.error("Gson JAR does not exist: " + str(gson))
    with tempfile.TemporaryDirectory(prefix="freecam-lifecycle-") as directory:
        base = Path(directory)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, content in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", str(gson), "-d", str(classes)]
                       + sources + [str(path) for path in REAL], cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", os.pathsep.join([str(classes), str(gson)]), "FreecamLifecycleTest"],
                       cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
