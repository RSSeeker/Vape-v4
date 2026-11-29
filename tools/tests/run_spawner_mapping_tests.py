#!/usr/bin/env python3
"""Exercise spawner mapping arity and wrapper forwarding with recording stubs."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/wrapper/impl/ForgeVersion.java": """package gg.vape.wrapper.impl; public class ForgeVersion { public static int version; public static final ForgeVersion MC_1_12_2=new ForgeVersion(23), MC_1_17=new ForgeVersion(37), MC_1_20_6=new ForgeVersion(50); private final int value; ForgeVersion(int n){value=n;} public boolean d(){return version>=value;} }""",
    "gg/vape/mapping/MappedClasses.java": """package gg.vape.mapping; public class MappedClasses { public static Class<?> MOB_SPAWNER_LOGIC=Object.class, YU=Object.class, lf=Object.class, zc=Object.class; }""",
    "gg/vape/mapping/Mapping.java": """package gg.vape.mapping; public class Mapping { public Mapping(Class<?> c){} public MappingMethod Y(String name,boolean remap,Class<?> ret,Class<?>[] types){MappingMethod.registeredName=name;MappingMethod.registeredArity=types.length;return new MappingMethod(name);} }""",
    "gg/vape/mapping/MappingMethod.java": """package gg.vape.mapping; public class MappingMethod { public static String registeredName, invokedName; public static int registeredArity; public static Object instance; public static Object[] args; public static Object result; private final String name; public MappingMethod(String name){this.name=name;} public Object invokeObject(Object receiver,Object... values){invokedName=name;instance=receiver;args=values;return result;} }""",
    "gg/vape/mapping/mappings/MTileEntityMobSpawner.java": "package gg.vape.mapping.mappings; public class MTileEntityMobSpawner { public static int[] getMobSpawnerControlFlowState(){return null;} }",
    "gg/vape/wrapper/Wrapper.java": """package gg.vape.wrapper; import gg.vape.mapping.mappings.MMobSpawnerBaseLogic; public class Wrapper { protected Object I; public static final Vape vapeInstance=new Vape(); public Wrapper(Object o){I=o;} public static class Vape { public final Mappings mappings=new Mappings(); public Mappings getMappings(){return mappings;} } public static class Mappings { public MMobSpawnerBaseLogic mobSpawnerBaseLogic; } }""",
    "gg/vape/wrapper/impl/Entity.java": "package gg.vape.wrapper.impl; public class Entity { private final Object value; public Entity(Object o){value=o;} public boolean isNotNull(){return value!=null;} public String getName(){return (String)value;} }",
    "gg/vape/wrapper/impl/BlockPos.java": "package gg.vape.wrapper.impl; public class BlockPos { private final Object o; public BlockPos(Object o){this.o=o;} public Object getObject(){return o;} }",
    "gg/vape/wrapper/impl/Minecraft.java": "package gg.vape.wrapper.impl; public class Minecraft { public static Object world=new Object(); public static World theWorld(){return new World();} public static class World {public Object getObject(){return world;}} }",
}
SOURCES = ["src/main/java/gg/vape/mapping/mappings/MMobSpawnerBaseLogic.java",
           "src/main/java/gg/vape/wrapper/impl/MobSpawnerBaseLogic.java",
           "tools/tests/SpawnerMappingTest.java"]

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java",default="java"); parser.add_argument("--javac",default="javac")
    args=parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="vape-spawner-mapping-") as tmp:
        root=Path(tmp); classes=root/"classes"; classes.mkdir(); sources=[]
        for name,content in STUBS.items():
            path=root/"stubs"/name; path.parent.mkdir(parents=True,exist_ok=True)
            path.write_text(content,encoding="utf-8"); sources.append(str(path))
        subprocess.run([args.javac,"--release","8","-encoding","UTF-8","-d",str(classes)]
                       +sources+[str(ROOT/name) for name in SOURCES],cwd=ROOT,check=True)
        subprocess.run([args.java,"-cp",str(classes),"SpawnerMappingTest"],cwd=ROOT,check=True)
if __name__=="__main__": main()
