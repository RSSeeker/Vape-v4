#!/usr/bin/env python3
"""Run the real Freecam module and modern controller through profiles/ticks.

Minecraft, graphics, networking and the legacy controller are doubles. This
exercises production Mod, Freecam, modern controller, values and profile code,
not an actual game or GPU.
"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

from run_freecam_lifecycle_tests import STUBS as BASE_STUBS, REAL as BASE_REAL
from run_freecam_camera_hook_tests import STUBS as CAMERA_STUBS

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "src/main/java"
STUBS = dict(BASE_STUBS)
STUBS.pop("gg/vape/module/render/freecam/FreecamModernController.java")
for name in ("Vec3", "ActiveRenderInfo", "MovementInput", "GameProfile"):
    path = "gg/vape/wrapper/impl/" + name + ".java"
    STUBS[path] = CAMERA_STUBS[path]
STUBS["gg/vape/event/impl/EventKeyBindingState.java"] = """package gg.vape.event.impl;public class EventKeyBindingState extends StubEvent {
    public boolean isPressed(){return false;}public Object getKeyBinding(){return null;}public void setCancelled(boolean b){}}
"""
for name in ("EventPreLivingTravel", "EventPreLocalPlayerTick"):
    STUBS["gg/vape/event/impl/" + name + ".java"] = "package gg.vape.event.impl;public class " + name + " extends StubEvent {}"
STUBS["gg/vape/config/ClientSettings.java"] = STUBS["gg/vape/config/ClientSettings.java"].replace(
    "public static boolean isReservedEntity", "public static boolean isPhysicalKeyDown(KeyBinding k){return false;}public static boolean isReservedEntity")
STUBS["gg/vape/wrapper/impl/EntityLivingBase.java"] = STUBS["gg/vape/wrapper/impl/EntityLivingBase.java"].replace(
    "public int writes;", "public float renderYaw,renderPitch,prevRenderYaw,prevRenderPitch;public int writes;")
STUBS["gg/vape/wrapper/impl/EntityPlayerSP.java"] = STUBS["gg/vape/wrapper/impl/EntityPlayerSP.java"].replace(
    "public int y$src$I$1ub55de()", """public double z(){return 3;}public double N(){return 4;}public double h(){return 8;}public float X(){return 1.5f;}
    public float j(){return state.previousYaw;}public float D(){return state.previousPitch;}public double f(){return 0;}public double H(){return 0;}public double R(){return 0;}
    public double M(){return 0;}public double W(){return 0;}public double m$src$D$fwnne5(){return 0;}public float s(){return state.yaw;}public float P$src$F$14ztfk8(){return state.yaw;}
    public boolean b$src$Z$fqlxe4(){return true;}public double t(){return 0;}public double q(){return 0;}public double T(){return 0;}
    public float q$src$F$1u6qsjx(){return state.renderYaw;}public float t$src$F$1u8e6c0(){return state.renderPitch;}
    public float x$src$F$1ualcpg(){return state.prevRenderYaw;}public float n$src$F$1u53eru(){return state.prevRenderPitch;}
    public void F(float f){state.renderYaw=f;wrote();}public void d(float f){state.renderPitch=f;wrote();}public void E(float f){state.prevRenderYaw=f;wrote();}public void a(float f){state.prevRenderPitch=f;wrote();}
    public void M(float f){}public void k$src$V$5315b7(float f){}public void R(boolean b){}public MovementInput movementInput(){return new MovementInput();}
    public Bridge getFreecamPlayerBridge(){return new Bridge();}public static class Bridge {public void resetBobbingState(){}}
    public int y$src$I$1ub55de()""")
STUBS["gg/vape/wrapper/impl/EntityOtherPlayerMP.java"] = STUBS["gg/vape/wrapper/impl/EntityOtherPlayerMP.java"].replace(
    "public EntityOtherPlayerMP(){handle=this;}", """public EntityOtherPlayerMP(){handle=this;}
    public static EntityOtherPlayerMP create(World w,GameProfile p){return new EntityOtherPlayerMP();}public boolean M$src$Z$ff28xj(){return false;}
    public void M(EntityPlayerSP p,boolean b){}public void y(java.util.UUID u){}public void t(double x,double y,double z,float a,float b){}
    public void n(double d){}public void w(double d){}public void A(double d){}public void C(double d){}public void L(double d){}public void s(double d){}
    public void l(float f){}public void U(boolean b){}public void E(double x,double y,double z){}""")
STUBS["gg/vape/wrapper/impl/EntityRenderer.java"] = "package gg.vape.wrapper.impl;public class EntityRenderer {public ActiveRenderInfo l(){return Minecraft.camera;}}"
STUBS["gg/vape/wrapper/impl/Minecraft.java"] = STUBS["gg/vape/wrapper/impl/Minecraft.java"].replace(
    "private static Thread gameThread;", "public static int worldReads,playerReads;public static ActiveRenderInfo camera=new ActiveRenderInfo();private static Thread gameThread;").replace(
    "public static WorldClient theWorld(){return", "public static WorldClient theWorld(){worldReads++;return").replace(
    "public static EntityPlayerSP thePlayer(){return", "public static EntityPlayerSP thePlayer(){playerReads++;return")
REAL = [p for p in BASE_REAL if p.name != "FreecamLifecycleTest.java"]
REAL += [SRC / "gg/vape/module/render/freecam/FreecamModernController.java", ROOT / "tools/tests/FreecamRealIntegrationTest.java"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gson", required=True)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    gson = Path(args.gson).resolve()
    if not gson.is_file(): parser.error("Gson JAR does not exist: " + str(gson))
    with tempfile.TemporaryDirectory(prefix="freecam-real-integration-") as directory:
        base = Path(directory); classes = base / "classes"; classes.mkdir(); sources = []
        for name, content in STUBS.items():
            path = base / "stubs" / name; path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8"); sources.append(str(path))
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", str(gson), "-d", str(classes)]
                       + sources + [str(path) for path in REAL], cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", os.pathsep.join([str(classes), str(gson)]), "FreecamRealIntegrationTest"],
                       cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
