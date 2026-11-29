#!/usr/bin/env python3
"""Test real camera mapping registrations against small synthetic renderer classes.

The version-specific fixtures have only the expected overload. This checks
mapping arity, lookup and wrapper invocation, not client injection or gameplay.
"""
import argparse
import os
from pathlib import Path
import re
import subprocess
import tempfile
from run_base_mapping_integration_tests import STUBS as BASE_STUBS, write_sources, compile_java

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "src/main/java"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    tables = [SRC / "gg/vape/mapping/runtime" / ("MemberNameRemapTable" + suffix + ".java")
              for suffix in ("V61", "V100", "V110")]
    renderer = SRC / "gg/vape/mapping/mappings/MEntityRenderer.java"
    camera = SRC / "gg/vape/mapping/mappings/MActiveRenderInfo.java"
    mapped_fields = set()
    for source in tables + [renderer, camera]:
        mapped_fields.update(re.findall(r"\bMappedClasses\.([A-Za-z_$][A-Za-z0-9_$]*)", source.read_text(encoding="utf-8")))
    mapped_fields.discard("b")
    mapped = "package gg.vape.mapping; public class MappedClasses {\n" + "\n".join(
        "public static Class<?> %s;" % name for name in sorted(mapped_fields))
    mapped += "\npublic static String b(Class<?> c){return c==null?\"\":c.getName();}\n}"
    keep = ("org/jetbrains/annotations/Nullable.java", "gg/vape/runtime/NativeBridge.java",
            "gg/vape/mapping/Mapper.java", "gg/vape/mapping/MappingProfileSnapshotRegistry.java",
            "gg/vape/mapping/access/GeneratedAccessorFactory.java", "gg/vape/wrapper/Wrapper.java",
            "gg/vape/asm/helper/DescUtils.java", "gg/vape/ui/click/component/GuiComponent.java")
    stubs = {name: BASE_STUBS[name] for name in keep}
    stubs["gg/vape/mapping/MappedClasses.java"] = mapped
    stubs["gg/vape/Vape.java"] = """package gg.vape; import gg.vape.wrapper.impl.ForgeVersion; public class Vape {
        public static final Vape INSTANCE=new Vape(); public boolean isForgeRemapInactive(){return ForgeVersion.c()>=100;}
        public boolean isMappingsRemapped(){return false;} public boolean isForgeAbsent(){return gg.vape.runtime.NativeBridge.isForgeAbsent();}
        public boolean isVanillaMinecraftPresent(){return isForgeAbsent();} public static void debugLog(String s){}
        public static void logThrowable(Throwable t){throw new AssertionError(t);}}
    """
    stubs["gg/vape/asm/helper/DescUtils.java"] = stubs["gg/vape/asm/helper/DescUtils.java"].replace(
        "public static String getDescriptor", "public static Class<?> getArrayType(Class<?> c){return java.lang.reflect.Array.newInstance(c,0).getClass();} public static String getDescriptor")
    for suffix in ("V35V36", "V37", "V50", "V51", "V54", "V55", "V56", "V60"):
        stubs["gg/vape/mapping/runtime/MemberNameRemapTable" + suffix + ".java"] = (
            "package gg.vape.mapping.runtime; public class MemberNameRemapTable%s extends MemberNameRemapTable {}" % suffix)
    production = [SRC / "gg/vape/mapping" / (name + ".java") for name in (
        "Mapping", "MappingMemberBuilder", "MappingFieldBuilder", "MappingMethodBuilder", "MappingMethod",
        "MappingField", "NativeMappedMemberInvoker")]
    production += [SRC / "gg/vape/mapping/access/MethodInvoker.java", SRC / "gg/vape/wrapper/impl/ForgeVersion.java",
                   SRC / "gg/vape/module/MinecraftVersionComparisonOperator.java", SRC / "gg/vape/module/MinecraftVersionConstraint.java"]
    production += [SRC / "gg/vape/mapping/runtime" / (name + ".java") for name in (
        "MemberLookupSignature", "MemberNameRemapTable", "RuntimeNameMappingRegistry")]
    production += [SRC / "gg/vape/reflect" / (name + ".java") for name in (
        "MappingRegistry", "Reflections", "ParameterResolver", "VanillaSrgMappings", "NamedLegacyRuntimeDetector",
        "Vanilla1710Mappings", "Vanilla189Mappings", "Vanilla1122Mappings", "Vanilla1165Mappings",
        "Vanilla1201Mappings", "Vanilla1206Mappings", "Vanilla1211Mappings", "Vanilla12110Mappings",
        "Vanilla12111Mappings", "Fabric12110Mappings", "Fabric12111Mappings")]
    production += tables + [renderer, camera, ROOT / "tools/tests/RenderCameraMappingTest.java"]
    production += list((SRC / "gg/vape/mapping/runtime").glob("ClassNameRemapTable*.java"))
    production += list((SRC / "gg/vape/mapping/runtime").glob("NeoForge*Map.java"))
    with tempfile.TemporaryDirectory(prefix="vape-camera-mapping-") as directory:
        base = Path(directory)
        classes = base / "classes"
        compile_java(args.javac, classes, write_sources(base / "stubs", stubs) + [str(p) for p in production])
        for version in (61, 100, 110):
            camera_method = {61: "updateCamera(DeltaTracker d)", 100: "update(DeltaTracker d,boolean running)",
                             110: "update(DeltaTracker d)"}[version]
            fixtures = {
                "fixture/DeltaTracker.java": "package fixture; public class DeltaTracker {}",
                "fixture/Vec3.java": "package fixture; public class Vec3 {}",
                "fixture/Frustum.java": "package fixture; public class Frustum {public int calls;public double x,y,z;public void prepare(double a,double b,double c){calls++;x=a;y=b;z=c;}}",
                "fixture/Camera.java": """package fixture; public class Camera {public final Frustum frustum=new Frustum();public Frustum captured;
                    public Frustum getCullFrustum(){return frustum;}public Frustum getCapturedFrustum(){return captured;}public void setPosition(Vec3 p){} }""",
                "fixture/GameRenderer.java": """package fixture; public class GameRenderer {
                    public int cameraCalls; public void %s {cameraCalls++;}
                    public void renderLevel(DeltaTracker d){} public void render(DeltaTracker d,boolean b){}
                }""" % camera_method,
            }
            fixture_classes = base / ("fixture-%s" % version)
            compile_java(args.javac, fixture_classes, write_sources(base / ("src-%s" % version), fixtures))
            cp = os.pathsep.join((str(classes), str(fixture_classes), str(ROOT / "src/main/resources")))
            subprocess.run([args.java, "-Dfixture.version=" + str(version), "-Dfixture.forge=true",
                            "-cp", cp, "RenderCameraMappingTest", str(version)], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
