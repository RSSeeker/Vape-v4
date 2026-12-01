#!/usr/bin/env python3
"""Compile real KnockbackDelay against a deterministic modeled Netty/session environment."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/Vape.java": "package gg.vape;public class Vape {public static Throwable last;public static void logThrowable(Throwable t){last=t;}}",
    "gg/vape/event/EventPriority.java": "package gg.vape.event;public enum EventPriority {LOWEST,NORMAL}",
    "gg/vape/event/EventHandler.java": "package gg.vape.event;public @interface EventHandler {EventPriority priority() default EventPriority.NORMAL;}",
    "gg/vape/event/impl/EventWorldChange.java": "package gg.vape.event.impl;public class EventWorldChange {}",
    "gg/vape/event/impl/EventPreTick.java": "package gg.vape.event.impl;import gg.vape.wrapper.impl.*;public class EventPreTick {private final WorldClient w;private final EntityPlayerSP p;public EventPreTick(WorldClient w,EntityPlayerSP p){this.w=w;this.p=p;}public WorldClient getWorld(){return w;}public EntityPlayerSP getThePlayer(){return p;}}",
    "gg/vape/event/impl/EventPacketReceive.java": "package gg.vape.event.impl;import gg.vape.wrapper.impl.*;public class EventPacketReceive {private final WorldClient w;private final EntityPlayerSP p;private final NetworkManager n;private final NetHandlerPlayClientImpl h;private Packet packet;private boolean canceled;public EventPacketReceive(WorldClient w,EntityPlayerSP p,NetworkManager n,NetHandlerPlayClientImpl h,Packet x){this.w=w;this.p=p;this.n=n;this.h=h;packet=x;}public WorldClient getWorld(){return w;}public EntityPlayerSP getThePlayer(){return p;}public NetworkManager getNetworkManager(){return n;}public NetHandlerPlayClientImpl getNetHandler(){return h;}public Packet getPacket(){return packet;}public void setPacket(Packet p){packet=p;}public boolean isCanceled(){return canceled;}public void setCancelled(boolean b){canceled=b;}}",
    "gg/vape/module/Category.java": "package gg.vape.module;public enum Category {UTILITY}",
    "gg/vape/module/Mod.java": "package gg.vape.module;public class Mod {public boolean enabled=true;public Mod(String n,int i,Category c,String d){}public boolean isEnabled(){return enabled;}public void addValue(Object...v){}public String getDetailedSuffix(){return null;}public void onDisable(){}}",
    "gg/vape/module/control/SharedModuleControlClaims.java": "package gg.vape.module.control;public class SharedModuleControlClaims {public static final SecondaryActionControlClaim secondaryAction=new SecondaryActionControlClaim();}",
    "gg/vape/value/NumberValue.java": "package gg.vape.value;public class NumberValue {public double value;public Double getValue(){return value;}public void setMaximumFractionDigits(int n){}public static NumberValue createWithDescription(Object m,String n,String f,String u,double a,double b,double c,String d){NumberValue v=new NumberValue();v.value=b;return v;}}",
    "gg/vape/value/RandomValue.java": "package gg.vape.value;public class RandomValue {public double value=1000;public double getRandomValue(){return value;}public String getDisplayValue(){return Long.toString((long)value);}public static RandomValue create(Object m,String n,String f,String u,double a,double b,double c,double d){return new RandomValue();}}",
    "gg/vape/value/BooleanValue.java": "package gg.vape.value;public class BooleanValue {public boolean value;public Boolean getEffectiveValue(){return value;}public static BooleanValue create(Object m,String n,boolean d,String s){BooleanValue v=new BooleanValue();v.value=d;return v;}}",
    "gg/vape/utils/MathUtil.java": "package gg.vape.utils;import java.util.Random;public class MathUtil {public static int randomExclusiveUpper(Random r,int a,int b){return 50;}}",
    "gg/vape/utils/RotationUtil.java": "package gg.vape.utils;import gg.vape.wrapper.impl.*;import java.util.concurrent.CountDownLatch;public class RotationUtil {public static EntityLivingBase target;public static CountDownLatch entered,release;public static EntityLivingBase u(double r,double f){if(entered!=null){entered.countDown();try{release.await();}catch(InterruptedException e){throw new RuntimeException(e);}}return target;}public static boolean o(EntityPlayerSP p,EntityLivingBase t,double r,double f,boolean b){return true;}}",
    "gg/vape/combat/AttackPacketTimingTracker.java": "package gg.vape.combat;import gg.vape.wrapper.impl.*;public class AttackPacketTimingTracker {public static Entity getVelocityPacketEntity(Packet p){return p.affected;}}",
    "gg/vape/wrapper/impl/Entity.java": "package gg.vape.wrapper.impl;public class Entity {public final Object object;public Entity(){object=this;}public Object getObject(){return object;}public boolean isNull(){return object==null;}public boolean isNotNull(){return !isNull();}}",
    "gg/vape/wrapper/impl/EntityLivingBase.java": "package gg.vape.wrapper.impl;public class EntityLivingBase extends Entity {}",
    "gg/vape/wrapper/impl/EntityPlayerSP.java": "package gg.vape.wrapper.impl;public class EntityPlayerSP extends EntityLivingBase {public NetHandlerPlayClientImpl handler;public boolean water,air;public boolean h$src$Z$ftwoya(){return water;}public boolean b$src$Z$fqlxe4(){return air;}public NetHandlerPlayClientImpl sendQueue(){return handler;}}",
    "gg/vape/wrapper/impl/WorldClient.java": "package gg.vape.wrapper.impl;public class WorldClient {public boolean present=true;public Object getObject(){return present?this:null;}public boolean isNull(){return !present;}public boolean isNotNull(){return present;}}",
    "gg/vape/wrapper/impl/NetworkManager.java": "package gg.vape.wrapper.impl;import java.util.*;public class NetworkManager {public boolean present=true;public final Channel channel=new Channel();public Object getObject(){return present?this:null;}public boolean isNotNull(){return present;}public Channel getChannel(){return channel;}public static class Channel {public boolean open=true,inLoop;public final Queue<Runnable> tasks=new ArrayDeque<Runnable>();public boolean isOpen(){return open;}public Channel eventLoop(){return this;}public void execute(Runnable r){tasks.add(r);}public void runAll(){while(!tasks.isEmpty()){inLoop=true;try{tasks.remove().run();}finally{inLoop=false;}}}}}",
    "gg/vape/wrapper/impl/NetHandlerPlayClientImpl.java": "package gg.vape.wrapper.impl;public class NetHandlerPlayClientImpl {public boolean present=true;public NetworkManager network;public NetHandlerPlayClientImpl(NetworkManager n){network=n;}public Object getObject(){return present?this:null;}public boolean isNull(){return !present;}public boolean isNotNull(){return present;}public NetworkManager a(){return network;}}",
    "gg/vape/wrapper/impl/Packet.java": "package gg.vape.wrapper.impl;import java.util.function.Consumer;public class Packet {public final String name;public Entity affected;public Packet(String n){name=n;}public Object getObject(){return this;}public boolean isNull(){return false;}public static void n(Packet p,Consumer<Packet> c){c.accept(p);}public String toString(){return name;}}",
    "gg/vape/wrapper/impl/Minecraft.java": "package gg.vape.wrapper.impl;public class Minecraft {public static WorldClient world;public static EntityPlayerSP player;public static WorldClient theWorld(){return world;}public static EntityPlayerSP thePlayer(){return player;}}",
    "gg/vape/utils/network/PacketDispatchGuard.java": "package gg.vape.utils.network;import gg.vape.wrapper.impl.*;import java.util.*;public class PacketDispatchGuard {public static final PacketDispatchGuard b=new PacketDispatchGuard();public final Set<Object> marked=Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());public final List<Packet> replayed=new ArrayList<Packet>();public Runnable duringReplay;public boolean R(Packet p){return !marked.add(p.getObject());}public void J(Packet p){marked.remove(p.getObject());}public void l(Packet p,NetHandlerPlayClientImpl h){replayed.add(p);J(p);if(duringReplay!=null)duringReplay.run();}public static void b(NetworkManager n,Runnable r){if(n.channel.inLoop)r.run();else n.channel.tasks.add(r);}public void reset(){marked.clear();replayed.clear();duringReplay=null;}}",
}
PRODUCTION = ["src/main/java/gg/vape/module/combat/KnockbackDelay.java",
              "src/main/java/gg/vape/module/control/ModuleControlClaim.java",
              "src/main/java/gg/vape/module/control/SecondaryActionControlClaim.java",
              "tools/tests/KnockbackDelayTest.java"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="knockback-delay-") as temp:
        base = Path(temp)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, text in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
            sources.append(str(path))
        sources.extend(str(ROOT / name) for name in PRODUCTION)
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "KnockbackDelayTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
