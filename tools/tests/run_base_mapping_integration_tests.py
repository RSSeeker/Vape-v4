#!/usr/bin/env python3
"""Exercise real member mapping and snapshot code against isolated runtime-shaped fixtures.

Fixtures mirror names/owners from the checked-in 1.21.11 SRG maps and the
26.1/26.2 official names. They are not live Minecraft or loader tests.
"""
import argparse
import os
from pathlib import Path
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "src/main/java"
STUBS = {
    "org/jetbrains/annotations/Nullable.java": "package org.jetbrains.annotations; public @interface Nullable {}",
    "gg/vape/Vape.java": """package gg.vape;
        import gg.vape.wrapper.impl.ForgeVersion;
        public class Vape {
          public static final Vape INSTANCE=new Vape();
          public boolean remapped;
          public boolean isForgeRemapInactive(){return ForgeVersion.c()>=100;}
          public boolean isMappingsRemapped(){return remapped;}
          public boolean isForgeAbsent(){return gg.vape.runtime.NativeBridge.isForgeAbsent();}
          public boolean isVanillaMinecraftPresent(){return isForgeAbsent();}
          public final Mappings mappings=new Mappings();
          public Mappings getMappings(){return mappings;}
          public Mappings getMappingsMapperCompat(){return mappings;}
          public static class Mappings {
            public gg.vape.mapping.mappings.MWorld Cy;
            public gg.vape.mapping.mappings.MChunk qD;
            public gg.vape.mapping.mappings.MItemBlock Cw;
            public gg.vape.mapping.mappings.MAtomicReferenceArrayBridge H;
            public gg.vape.mapping.mappings.MTileEntity tileEntity;
            public gg.vape.mapping.mappings.MVec3I vec3i;
            public gg.vape.mapping.mappings.MBlock qg;
            public gg.vape.mapping.mappings.MIBlockState DE;
          }
          public static void logThrowable(Throwable t){throw new AssertionError(t);}
          public static void debugLog(String s){}
        }""",
    "gg/vape/runtime/NativeBridge.java": """package gg.vape.runtime;
        import java.lang.reflect.Method;
        public class NativeBridge {
          public static boolean isForgeAbsent(){return !Boolean.getBoolean("fixture.forge");}
          public static boolean isNeoForge1201Runtime(){return false;}
          public static boolean isNeoForge1211Runtime(){return false;}
          public static void scm(String a,String b){}
          public static int gmv(){return Integer.getInteger("fixture.version", 61);}
          public static Object inv(Method m,Object target,Object... args){throw new AssertionError("native inv is not used");}
        }""",
    "gg/vape/mapping/Mapper.java": """package gg.vape.mapping;
        public class Mapper {public static final java.util.List<Mapping> RF=new java.util.ArrayList<Mapping>();}""",
    "gg/vape/mapping/MappingProfileSnapshotRegistry.java": """package gg.vape.mapping;
        public class MappingProfileSnapshotRegistry {
          public static void j(){} public static void n(MappingField f){}
          public static void O(){} public static void X(MappingMethod m){}
        }""",
    "gg/vape/mapping/access/GeneratedAccessorFactory.java": """package gg.vape.mapping.access;
        import gg.vape.mapping.MappingMethod;
        public class GeneratedAccessorFactory {public static Class<? extends MethodInvoker> A(Class<?> c,MappingMethod m){return null;}}""",
    "gg/vape/wrapper/Wrapper.java": """package gg.vape.wrapper;
        public class Wrapper {
          protected Object I; public static boolean isNativeAvailable=true;
          public static final gg.vape.Vape vapeInstance=gg.vape.Vape.INSTANCE;
          public Wrapper(Object value){I=value;} public Object getObject(){return I;}
          public boolean isNull(){return I==null;} public boolean isNotNull(){return I!=null;}
        }""",
    "gg/vape/wrapper/impl/BlockPos.java": """package gg.vape.wrapper.impl;
        public class BlockPos extends Vec3i {
          public BlockPos(Object o){super(o);}
          public static BlockPos create(int x,int y,int z){
            try {return new BlockPos(gg.vape.mapping.MappedClasses.lf.getConstructor(int.class,int.class,int.class).newInstance(x,y,z));}
            catch(Exception e){throw new AssertionError(e);}
          }
          public static BlockPos D(double x,double y,double z){return create((int)x,(int)y,(int)z);}
        }""",
    "gg/vape/mapping/mappings/MTileEntityMobSpawner.java": """package gg.vape.mapping.mappings;
        public class MTileEntityMobSpawner {public static int[] getMobSpawnerControlFlowState(){return null;}}""",
    "gg/vape/mapping/mappings/MTickingBlockEntity.java": """package gg.vape.mapping.mappings;
        public class MTickingBlockEntity {public static int[] getTickingBlockEntityControlFlowState(){return null;}}""",
    "gg/vape/asm/helper/DescUtils.java": """package gg.vape.asm.helper;
        import gg.vape.reflect.ParameterResolver;
        public class DescUtils {
          public static String getDescriptor(Class<?> c,boolean mapped){return c==null?"":ParameterResolver.descriptorFor(c);}
          public static String getMethodDescriptor(boolean mapped,Class<?> r,Class<?>... args){StringBuilder s=new StringBuilder("("); for(Class<?> c:args)s.append(getDescriptor(c,mapped));return s.append(')').append(getDescriptor(r,mapped)).toString();}
        }""",
    "gg/vape/ui/click/component/GuiComponent.java": """package gg.vape.ui.click.component;
        public class GuiComponent {public static Object[] getLegacyComponentState(){return new Object[0];}}""",
    "com/google/common/base/Predicate.java": "package com.google.common.base; public interface Predicate<T> {boolean apply(T value);}",
    "com/google/common/collect/ImmutableMap.java": "package com.google.common.collect; public class ImmutableMap extends java.util.HashMap<Object,Object> {}",
    "gg/vape/wrapper/impl/Entity.java": """package gg.vape.wrapper.impl;
        public class Entity extends gg.vape.wrapper.Wrapper {public Entity(Object o){super(o);} public void k(){} public int S(){return 0;}}""",
    "gg/vape/wrapper/impl/EntityFishHook.java": """package gg.vape.wrapper.impl;
        public class EntityFishHook extends gg.vape.wrapper.Wrapper {public EntityFishHook(Object o){super(o);} public AxisAlignedBB n(){return new AxisAlignedBB(null);}}""",
    "gg/vape/wrapper/impl/Block.java": """package gg.vape.wrapper.impl;
        public class Block extends gg.vape.wrapper.Wrapper {public Block(Object o){super(o);} public String U(){return gg.vape.mapping.mappings.MBlock.l(vapeInstance.getMappings().qg,I);}}""",
    "gg/vape/wrapper/impl/BlockState.java": """package gg.vape.wrapper.impl;
        public class BlockState extends gg.vape.wrapper.Wrapper {public BlockState(Object o){super(o);} public Block getBlock(){return new Block(vapeInstance.getMappings().DE.v(I));}}""",
    "gg/vape/wrapper/impl/Minecraft.java": "package gg.vape.wrapper.impl; public class Minecraft {public static World theWorld(){return new World(null);}}",
    "gg/vape/wrapper/impl/LevelEntityGetter.java": """package gg.vape.wrapper.impl;
        public class LevelEntityGetter extends gg.vape.wrapper.Wrapper {public LevelEntityGetter(Object o){super(o);} public void forEachEntityInBounds(AxisAlignedBB b,java.util.function.Consumer<Object> c){}}""",
    "gg/vape/wrapper/impl/EntityRemovalReason.java": """package gg.vape.wrapper.impl;
        public class EntityRemovalReason extends gg.vape.wrapper.Wrapper {public EntityRemovalReason(Object o){super(o);} public static EntityRemovalReason P(){return new EntityRemovalReason(null);}}""",
    "gg/vape/wrapper/impl/RayTraceContext$FluidMode.java": """package gg.vape.wrapper.impl;
        public class RayTraceContext$FluidMode {public static RayTraceContext$FluidMode collider(){return null;} public static RayTraceContext$FluidMode visual(){return null;} public static RayTraceContext$FluidMode outline(){return null;}}""",
    "gg/vape/wrapper/impl/RayTraceContext$BlockMode.java": """package gg.vape.wrapper.impl;
        public class RayTraceContext$BlockMode {public static RayTraceContext$BlockMode any(){return null;} public static RayTraceContext$BlockMode none(){return null;}}""",
    "gg/vape/wrapper/impl/RayTraceContext.java": """package gg.vape.wrapper.impl;
        public class RayTraceContext extends gg.vape.wrapper.Wrapper {public RayTraceContext(){super(null);} public static RayTraceContext b(Vec3 a,Vec3 b,RayTraceContext$FluidMode c,RayTraceContext$BlockMode d,Entity e){return new RayTraceContext();}}""",
}

for name in ("ChunkWorldBridge", "RayTraceResult", "Vec3", "AxisAlignedBB", "BlockStateWorldBridge",
             "Biome", "ChunkProvider", "Material", "WorldProvider", "RegistryAccess",
             "ChunkSection", "BlockRayTraceResult", "RayTraceContextFactory"):
    STUBS["gg/vape/wrapper/impl/" + name + ".java"] = (
        "package gg.vape.wrapper.impl; public class %s extends gg.vape.wrapper.Wrapper {public %s(Object o){super(o);}}" % (name, name))


def fixtures(names, fields):
    """Create small classes with the same declaring classes/field names as a runtime."""
    block_base, block, source, cache, storage, access, chunk, vector, pos, tile, level, world, getter, state_base, state = names
    desc, storage_field, chunks_field, map_field, xf, yf, zf, pos_field, method, state_method, block_method = fields
    def simple(name):
        return name.rsplit('.', 1)[-1]
    def src(name, code):
        package = name.rpartition('.')[0]
        return (name.replace('.', '/') + ".java", ("package " + package + "; " if package else "") + code)
    result = dict([
        src(block_base, "public class %s { protected final String %s; public %s(String s){%s=s;} public static class %s {private final %s block; public %s(%s b){block=b;} public %s %s(){return block;}} }" % (simple(block_base), desc, simple(block_base), desc, state_base, block, state_base, block, block, block_method)),
        src(block, "public class %s extends %s { public %s(String s){super(s);} }" % (simple(block), block_base, simple(block))),
        src(state, "public class %s extends %s.%s {public %s(%s block){super(block);}}" % (simple(state), block_base, state_base, simple(state), block)),
        src(source, "public class %s {}" % simple(source)),
        src(cache, "public class %s extends %s { private final %s %s; public %s(%s s){%s=s;} public static class %s {private final java.util.concurrent.atomic.AtomicReferenceArray<?> %s; public %s(java.util.concurrent.atomic.AtomicReferenceArray<?> a){%s=a;}} public static class Derived extends %s {public Derived(%s s){super(s);}} }" % (simple(cache), source, storage, storage_field, simple(cache), storage, storage_field, storage, chunks_field, storage, chunks_field, simple(cache), storage)),
        src(access, "public class %s {protected final java.util.Map<?,?> %s; public %s(java.util.Map<?,?> m){%s=m;}}" % (simple(access), map_field, simple(access), map_field)),
        src(chunk, "public class %s extends %s {public %s(java.util.Map<?,?> m){super(m);}}" % (simple(chunk), access, simple(chunk))),
        src(vector, "public class %s {private final int %s,%s,%s; public %s(int x,int y,int z){this.%s=x;this.%s=y;this.%s=z;}}" % (simple(vector), xf, yf, zf, simple(vector), xf, yf, zf)),
        src(pos, "public class %s extends %s {public %s(int x,int y,int z){super(x,y,z);}}" % (simple(pos), vector, simple(pos))),
        src(tile, "public class %s {protected final %s %s; public %s(%s p){%s=p;}}" % (simple(tile), pos, pos_field, simple(tile), pos, pos_field)),
        src(level, "public interface %s {%s %s();}" % (simple(level), source, method)),
        src(getter, "public interface %s {%s %s(%s pos);}" % (simple(getter), state, state_method, pos)),
        src(world, "public class %s implements %s,%s {private final %s source; private final %s state; public %s(%s source,%s state){this.source=source;this.state=state;} public %s %s(){return source;} public %s %s(%s pos){return state;}}" % (simple(world), level, getter, source, state, simple(world), source, state, source, method, state, state_method, pos)),
    ])
    return result


# Each list is: block behavior, block, chunk source, client chunk cache,
# nested storage, chunk access, level chunk, Vec3i, BlockPos, block entity,
# LevelAccessor, world implementation, BlockGetter, nested BlockStateBase,
# BlockState. Fields include three method names at the end.
VANILLA_NAMES = ["eog", "dzq", "eqj", "hhz", "a", "eqf", "eqq", "jy", "is", "elb", "dwp", "FixtureWorld", "dvt", "a", "eoh"]
VANILLA_FIELDS = ["Q", "d", "b", "j", "a", "b", "c", "o", "ac", "a_", "b"]
FABRIC_NAMES = ["net.minecraft." + name for name in ("class_4970", "class_2248", "class_2802", "class_631")] + ["class_3681"] + ["net.minecraft." + name for name in ("class_2791", "class_2818", "class_2382", "class_2338", "class_2586", "class_1936", "FixtureWorld", "class_1922")] + ["class_4971", "net.minecraft.class_2680"]
FABRIC_FIELDS = ["field_54005", "field_16246", "field_16251", "field_34543", "field_11175", "field_11174", "field_11173", "field_11867", "method_8398", "method_8320", "method_26204"]
NAMED_NAMES = ["net.minecraft.world.level.block.state.BlockBehaviour", "net.minecraft.world.level.block.Block", "net.minecraft.world.level.chunk.ChunkSource", "net.minecraft.client.multiplayer.ClientChunkCache", "Storage", "net.minecraft.world.level.chunk.ChunkAccess", "net.minecraft.world.level.chunk.LevelChunk", "net.minecraft.core.Vec3i", "net.minecraft.core.BlockPos", "net.minecraft.world.level.block.entity.BlockEntity", "net.minecraft.world.level.LevelAccessor", "net.minecraft.client.multiplayer.FixtureWorld", "net.minecraft.world.level.BlockGetter", "BlockStateBase", "net.minecraft.world.level.block.state.BlockState"]
NAMED_FIELDS = ["descriptionId", "storage", "chunks", "blockEntities", "x", "y", "z", "worldPosition", "getChunkSource", "getBlockState", "getBlock"]
SRG_FIELDS = ["f_347288_", "f_104410_", "f_104466_", "f_187610_", "f_123285_", "f_123286_", "f_123289_", "f_58858_", "m_7726_", "m_8055_", "m_60734_"]

FABRIC_ANCHORS = {
    "net/minecraft/class_310.java": "package net.minecraft; public class class_310 {private static class_310 field_1700; public static class_310 method_1551(){return field_1700;}}",
    "net/minecraft/class_1937.java": "package net.minecraft; public class class_1937 {}",
    "net/minecraft/class_638.java": "package net.minecraft; public class class_638 extends class_1937 {}",
    "net/minecraft/class_742.java": "package net.minecraft; public class class_742 {}",
    "net/minecraft/class_746.java": "package net.minecraft; public class class_746 extends class_742 {}",
    "com/mojang/blaze3d/buffers/GpuBuffer.java": "package com.mojang.blaze3d.buffers; public class GpuBuffer {}",
    "com/mojang/blaze3d/systems/CommandEncoder.java": "package com.mojang.blaze3d.systems; public class CommandEncoder {}",
}


def write_sources(root, sources):
    paths = []
    for name, text in sources.items():
        path = root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        paths.append(str(path))
    return paths


def compile_java(javac, output, sources):
    output.mkdir(parents=True)
    subprocess.run([javac, "--release", "8", "-encoding", "UTF-8", "-d", str(output)] + sources,
                   cwd=ROOT, check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    tables = [SRC / "gg/vape/mapping/runtime" / ("MemberNameRemapTable" + suffix + ".java")
              for suffix in ("V61", "V100", "V110")]
    mapping_classes = [SRC / "gg/vape/mapping/mappings" / (name + ".java") for name in (
        "MBlock", "MIBlockState", "MItemBlock", "MAtomicReferenceArrayBridge", "MChunk", "MTileEntity", "MVec3I", "MWorld")]
    mapped_fields = {"za", "I", "zd", "V", "VJ", "Vr", "ZI", "uE", "Vt", "Zk", "lf", "YU", "zJ", "Zl", "Vv"}
    for table in tables + mapping_classes:
        mapped_fields.update(re.findall(r"\bMappedClasses\.([A-Za-z_$][A-Za-z0-9_$]*)", table.read_text(encoding="utf-8")))
    stub = "package gg.vape.mapping; public class MappedClasses {\n" + "\n".join(
        "public static Class<?> %s;" % name for name in sorted(mapped_fields))
    stub += "\npublic static String b(Class<?> c){return c==null?\"\":c.getName();}\n}"
    stubs = dict(STUBS)
    stubs["gg/vape/mapping/MappedClasses.java"] = stub
    # Only the three requested member tables are under test. Older profiles
    # are referenced in the real registry's switch but are not exercised here.
    for suffix in ("V35V36", "V37", "V50", "V51", "V54", "V55", "V56", "V60"):
        stubs["gg/vape/mapping/runtime/MemberNameRemapTable" + suffix + ".java"] = (
            "package gg.vape.mapping.runtime; public class MemberNameRemapTable%s extends MemberNameRemapTable {}" % suffix)
    production = [
        SRC / "gg/vape/mapping/Mapping.java", SRC / "gg/vape/mapping/MappingMemberBuilder.java",
        SRC / "gg/vape/mapping/MappingFieldBuilder.java", SRC / "gg/vape/mapping/MappingMethodBuilder.java",
        SRC / "gg/vape/mapping/MappingMethod.java", SRC / "gg/vape/mapping/MappingField.java",
        SRC / "gg/vape/mapping/NativeMappedMemberInvoker.java", SRC / "gg/vape/mapping/access/MethodInvoker.java",
        SRC / "gg/vape/wrapper/impl/ForgeVersion.java", SRC / "gg/vape/module/MinecraftVersionComparisonOperator.java",
        SRC / "gg/vape/module/MinecraftVersionConstraint.java",
        SRC / "gg/vape/mapping/runtime/MemberLookupSignature.java",
        SRC / "gg/vape/mapping/runtime/MemberNameRemapTable.java",
        SRC / "gg/vape/mapping/runtime/RuntimeNameMappingRegistry.java",
        SRC / "gg/vape/reflect/MappingRegistry.java", SRC / "gg/vape/reflect/Reflections.java",
        SRC / "gg/vape/reflect/ParameterResolver.java", SRC / "gg/vape/reflect/VanillaSrgMappings.java",
        SRC / "gg/vape/wrapper/impl/LoadedBlockEntitySnapshot.java", SRC / "gg/vape/wrapper/impl/World.java",
        SRC / "gg/vape/wrapper/impl/Chunk.java", SRC / "gg/vape/wrapper/impl/GlStateManager$BlendState.java",
        SRC / "gg/vape/wrapper/impl/AtomicReferenceArrayBridge.java", SRC / "gg/vape/wrapper/impl/TileEntity.java",
        SRC / "gg/vape/wrapper/impl/Vec3i.java",
        SRC / "gg/vape/module/render/basefinder/BaseEvidenceScorer.java",
        ROOT / "tools/tests/BaseMappingIntegrationTest.java",
    ] + tables + mapping_classes + list((SRC / "gg/vape/mapping/runtime").glob("ClassNameRemapTable*.java")) \
      + list((SRC / "gg/vape/mapping/runtime").glob("NeoForge*Map.java"))
    production += [SRC / "gg/vape/reflect" / (name + ".java") for name in (
        "NamedLegacyRuntimeDetector", "Vanilla1710Mappings", "Vanilla189Mappings", "Vanilla1122Mappings", "Vanilla1165Mappings",
        "Vanilla1201Mappings", "Vanilla1206Mappings", "Vanilla1211Mappings", "Vanilla12110Mappings",
        "Vanilla12111Mappings", "Fabric12110Mappings", "Fabric12111Mappings")]
    cases = [
        ("vanilla12111", VANILLA_NAMES, VANILLA_FIELDS, 61, False),
        ("fabric12111", FABRIC_NAMES, FABRIC_FIELDS, 61, False),
        ("forge12111", NAMED_NAMES, SRG_FIELDS, 61, True),
        ("named12111", NAMED_NAMES, NAMED_FIELDS, 61, True),
        ("named261", NAMED_NAMES, NAMED_FIELDS, 100, False),
        ("named262", NAMED_NAMES, NAMED_FIELDS, 110, False),
    ]
    with tempfile.TemporaryDirectory(prefix="vape-base-mapping-") as directory:
        base = Path(directory)
        classes = base / "classes"
        compile_java(args.javac, classes, write_sources(base / "stubs", stubs) + [str(p) for p in production])
        for label, names, fields, version, forge in cases:
            sources = fixtures(names, fields)
            if label == "fabric12111": sources.update(FABRIC_ANCHORS)
            fixture_classes = base / (label + "-classes")
            compile_java(args.javac, fixture_classes, write_sources(base / (label + "-src"), sources))
            cp = os.pathsep.join((str(classes), str(fixture_classes), str(ROOT / "src/main/resources")))
            subprocess.run([args.java, "-Dfixture.version=" + str(version), "-Dfixture.forge=" + str(forge).lower(),
                            "-cp", cp, "BaseMappingIntegrationTest", label,
                            ",".join(names), ",".join(fields)], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
