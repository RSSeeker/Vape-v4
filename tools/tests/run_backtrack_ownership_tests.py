#!/usr/bin/env python3
"""Test built Backtrack and InboundPingQueue against canceled-packet/event-loop doubles."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/module/Mod.java": "package gg.vape.module;public class Mod {public boolean enabled=true;public boolean isEnabled(){return enabled;}}",
    "gg/vape/wrapper/Wrapper.java": "package gg.vape.wrapper;public class Wrapper {protected Object I;public Wrapper(Object o){I=o;}public Object getObject(){return I;}public boolean isNull(){return I==null;}public boolean isNotNull(){return !isNull();}public boolean isInstance(Class<?> c){return c!=null&&c.isInstance(I);}}",
    "gg/vape/wrapper/impl/Minecraft.java": "package gg.vape.wrapper.impl;public class Minecraft {public static NetHandlerPlayClientImpl handler;public static NetHandlerPlayClientImpl N(){return handler;}public static boolean isOnGameThread(){return true;}public static void v(Runnable r){r.run();}}",
    "gg/vape/wrapper/impl/NetHandlerPlayClient.java": "package gg.vape.wrapper.impl;import gg.vape.wrapper.Wrapper;public class NetHandlerPlayClient extends Wrapper {public NetHandlerPlayClient(Object o){super(o);}}",
    "gg/vape/wrapper/impl/NetHandlerPlayClientImpl.java": "package gg.vape.wrapper.impl;public class NetHandlerPlayClientImpl extends NetHandlerPlayClient {public NetHandlerPlayClientImpl(Object o){super(o);}}",
    "gg/vape/wrapper/impl/Packet.java": "package gg.vape.wrapper.impl;import gg.vape.wrapper.Wrapper;public class Packet extends Wrapper {public boolean heartbeat;public Packet(Object o,boolean h){super(o);heartbeat=h;}public boolean isInstance(Class<?> c){return heartbeat;}}",
    "gg/vape/wrapper/impl/World.java": "package gg.vape.wrapper.impl;import gg.vape.wrapper.Wrapper;public class World extends Wrapper {public World(Object o){super(o);}}",
    "gg/vape/wrapper/impl/WorldClient.java": "package gg.vape.wrapper.impl;public class WorldClient extends World {public WorldClient(){super(new Object());}}",
    "gg/vape/wrapper/impl/Entity.java": "package gg.vape.wrapper.impl;import gg.vape.wrapper.Wrapper;public class Entity extends Wrapper {public Entity(Object o){super(o);}}",
    "gg/vape/wrapper/impl/EntityLivingBase.java": "package gg.vape.wrapper.impl;public class EntityLivingBase extends Entity {public EntityLivingBase(Object o){super(o);}}",
    "gg/vape/wrapper/impl/EntityPlayer.java": "package gg.vape.wrapper.impl;public class EntityPlayer extends EntityLivingBase {public EntityPlayer(Object o){super(o);}}",
    "gg/vape/wrapper/impl/AbstractClientPlayer.java": "package gg.vape.wrapper.impl;public class AbstractClientPlayer extends EntityPlayer {public AbstractClientPlayer(Object o){super(o);}}",
    "gg/vape/wrapper/impl/EntityPlayerSP.java": "package gg.vape.wrapper.impl;public class EntityPlayerSP extends AbstractClientPlayer {public EntityPlayerSP(){super(new Object());}}",
    "gg/vape/event/impl/EventPacketReceive.java": "package gg.vape.event.impl;import gg.vape.wrapper.impl.*;public class EventPacketReceive {public boolean canceled;public int packetReads,worldReads;public Packet packet;public NetHandlerPlayClientImpl handler;public EventPacketReceive(Packet p,NetHandlerPlayClientImpl h,boolean c){packet=p;handler=h;canceled=c;}public boolean isCanceled(){return canceled;}public void setCancelled(boolean b){canceled=b;}public Packet getPacket(){packetReads++;return packet;}public NetHandlerPlayClientImpl getNetHandler(){return handler;}public WorldClient getWorld(){worldReads++;return new WorldClient();}public EntityPlayerSP getThePlayer(){return new EntityPlayerSP();}}",
    "gg/vape/utils/network/PacketDispatchGuard.java": "package gg.vape.utils.network;import gg.vape.wrapper.impl.*;import java.util.*;public class PacketDispatchGuard {public static final PacketDispatchGuard b=new PacketDispatchGuard();public final List<Packet> replayed=new ArrayList<Packet>();public int seen;public void l(Packet p,NetHandlerPlayClientImpl h){replayed.add(p);}public boolean R(Packet p){seen++;return false;}public void J(Packet p){}}",
    "gg/vape/mapping/MappedClasses.java": "package gg.vape.mapping;public class MappedClasses {public static Class<?> VE=Object.class;}",
    "gg/vape/Vape.java": "package gg.vape;public class Vape {public static void logError(String s){}}",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classpath", required=True, help="built un-obfuscated injection payload or class directory")
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="backtrack-ownership-") as temp:
        base = Path(temp)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, text in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
            sources.append(str(path))
        sources.append(str(ROOT / "tools/tests/BacktrackOwnershipTest.java"))
        cp = os.pathsep.join([str(classes), args.classpath])
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", cp, "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", cp, "BacktrackOwnershipTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
