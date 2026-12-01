#!/usr/bin/env python3
"""Exercise real Freecam terrain callbacks and Javassist rewrites on small fixtures."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/module/render/Freecam.java": "package gg.vape.module.render; public class Freecam {public boolean ready,bob;public boolean isModernCameraActive(){return ready;}public boolean shouldSuppressModernViewBobbing(){return bob;}}",
    "gg/vape/Vape.java": "package gg.vape; import gg.vape.module.render.Freecam; public class Vape {public static final Vape INSTANCE=new Vape();public static int failures;public static void logThrowable(Throwable t){failures++;}public static void debugLog(String s){}public final Mods mods=new Mods();public Mods getModManager(){return mods;}public static class Mods {public final Freecam freecam=new Freecam();public <T> T getMod(Class<T> c){return c.cast(freecam);}}}",
    "gg/vape/render/OffscreenRenderContext.java": "package gg.vape.render;public class OffscreenRenderContext {public static boolean offscreen;public static boolean isRenderingOffscreen(){return offscreen;}}",
    "gg/vape/mapping/MappingTask.java": "package gg.vape.mapping;public interface MappingTask {}",
    "gg/vape/mapping/JavassistMappingTask.java": "package gg.vape.mapping;import javassist.CtClass;public abstract class JavassistMappingTask implements MappingTask {public JavassistMappingTask(Class<?> c){}public CtClass x(){return null;}public abstract void transform();}",
    "gg/vape/mapping/MappedClasses.java": "package gg.vape.mapping;public class MappedClasses {public static Class<?> SECTION_OCCLUSION_GRAPH,lt,qh;}",
    "gg/vape/asm/helper/DescUtils.java": "package gg.vape.asm.helper;public class DescUtils {public static String getMethodDescriptor(boolean b,Class<?> r,Class<?>...p){return null;}}",
    "gg/vape/reflect/MappingRegistry.java": "package gg.vape.reflect;import java.lang.reflect.Method;public class MappingRegistry {public static boolean matches(Method m,String n){return m.getName().equals(n)||m.getName().equals(\"a\")||m.getName().equals(\"method_52817\");}}",
    "it/unimi/dsi/fastutil/longs/LongOpenHashSet.java": "package it.unimi.dsi.fastutil.longs;public class LongOpenHashSet {}",
    "fixture/CameraState.java": "package fixture;public class CameraState {public boolean smartCull;}",
    "fixture/Camera.java": "package fixture;public class Camera {public void extractRenderState(CameraState s,float p){s.smartCull=true;}}",
    "fixture/Frustum.java": "package fixture;public class Frustum {}",
    "net/caffeinemc/mods/sodium/client/render/viewport/Viewport.java": "package net.caffeinemc.mods.sodium.client.render.viewport;public class Viewport {}",
    "net/caffeinemc/mods/sodium/client/util/FogParameters.java": "package net.caffeinemc.mods.sodium.client.util;public class FogParameters {}",
    "org/joml/Matrix4f.java": "package org.joml;public class Matrix4f {}",
    "fixture/SodiumRenderer.java": """package fixture;import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;import net.caffeinemc.mods.sodium.client.util.FogParameters;import org.joml.Matrix4f;public class SodiumRenderer {public boolean lastCull,dirty=true,running,jobCull,graphCull=true;public int invalidations;public void scheduleTerrainUpdate(){dirty=true;invalidations++;}public void setupTerrain(Camera c,Viewport v,FogParameters f,boolean cull,boolean immediate,Matrix4f m){lastCull=cull;if(dirty&&!running){dirty=false;running=true;jobCull=cull;}}public void complete(){graphCull=jobCull;running=false;}}""",
    "fixture/SodiumLegacyRenderer.java": """package fixture;import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;import net.caffeinemc.mods.sodium.client.util.FogParameters;import org.joml.Matrix4f;public class SodiumLegacyRenderer {public boolean spectator;public int invalidations;public void scheduleTerrainUpdate(){invalidations++;}public void setupTerrain(Camera c,Viewport v,FogParameters f,boolean spectator,boolean immediate,Matrix4f m){this.spectator=spectator;}}""",
    "fixture/SodiumModernManager.java": """package fixture;import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;import net.caffeinemc.mods.sodium.client.util.FogParameters;public class SodiumModernManager {public void prepareRenderTrees(Viewport v,FogParameters f,boolean cull){}}""",
    "fixture/SodiumLegacyManager.java": """package fixture;import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;import net.caffeinemc.mods.sodium.client.util.FogParameters;public class SodiumLegacyManager {public void prepareRenderTrees(Camera c,Viewport v,FogParameters f,boolean spectator){}private boolean shouldUseOcclusionCulling(Camera c,boolean spectator){return !spectator;}public boolean decision(Camera c,boolean spectator){return shouldUseOcclusionCulling(c,spectator);}}""",
    "fixture/SodiumAmbiguousManager.java": """package fixture;import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;import net.caffeinemc.mods.sodium.client.util.FogParameters;public class SodiumAmbiguousManager {public void prepareRenderTrees(Viewport v,FogParameters f,boolean cull){}public void prepareRenderTrees(Camera c,Viewport v,FogParameters f,boolean spectator){}private boolean shouldUseOcclusionCulling(Camera c,boolean spectator){return true;}}""",
    "fixture/Graph.java": "package fixture;public class Graph {public boolean lastCull;public int invalidations;public void invalidate(){invalidations++;}public void update(boolean b){lastCull=b;}}",
    "fixture/AsyncGraph.java": "package fixture;public class AsyncGraph {public boolean scheduled=true,running,jobCull,graphCull=true;public int invalidations;public void invalidate(){scheduled=true;invalidations++;}public void update(boolean b){if(scheduled&&!running){scheduled=false;running=true;jobCull=b;}}public void complete(){graphCull=jobCull;running=false;}}",
    "fixture/LayoutGraph.java": "package fixture;import java.util.List;import it.unimi.dsi.fastutil.longs.LongOpenHashSet;public class LayoutGraph {public void update(boolean b,Camera c,Frustum f,List l,LongOpenHashSet s){}public void invalidate(){}}",
    "fixture/FabricGraph.java": "package fixture;import java.util.List;import it.unimi.dsi.fastutil.longs.LongOpenHashSet;public class FabricGraph {public void method_52834(boolean b,Camera c,Frustum f,List l,LongOpenHashSet s){}public void method_52817(){}}",
    "fixture/VanillaGraph.java": "package fixture;import java.util.List;import it.unimi.dsi.fastutil.longs.LongOpenHashSet;public class VanillaGraph {public void a(boolean b,Camera c,Frustum f,List l,LongOpenHashSet s){}public void a(){}}",
    "fixture/AmbiguousGraph.java": "package fixture;import java.util.List;import it.unimi.dsi.fastutil.longs.LongOpenHashSet;public class AmbiguousGraph {public void a(boolean b,Camera c,Frustum f,List l,LongOpenHashSet s){}public void b(boolean b,Camera c,Frustum f,List l,LongOpenHashSet s){}}",
    "fixture/Options.java": "package fixture;public class Options {public boolean bobView,unrelated;}",
    "fixture/GameRenderer.java": "package fixture;public class GameRenderer {public boolean userBob=true;public final Options state=new Options();private void extractOptions(){state.bobView=userBob;state.unrelated=true;}public void frame(){extractOptions();}}",
}
REAL = [
    "src/main/java/gg/vape/module/render/camera/FreecamTerrainHooks.java",
    "src/main/java/gg/vape/mapping/FreecamTerrainInjection.java",
    "src/main/java/gg/vape/mapping/FreecamTerrainGraphMappingTask.java",
    "src/main/java/gg/vape/mapping/FreecamSodiumMappingTask.java",
    "tools/tests/FreecamTerrainInjectionTest.java",
]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classpath", required=True, help="Classpath containing Javassist (e.g. the built injection JAR)")
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    parser.add_argument("--reference-26", help="Optional local 26.2 class JAR for an offline rewrite check (not a launch)")
    args = parser.parse_args()
    cp = os.pathsep.join(str(Path(part).resolve()) for part in args.classpath.split(os.pathsep))
    # Confirm the published 1.21.11 vanilla and Fabric maps relate the
    # invalidation members to the same stable mapping name used by the task.
    vanilla = (ROOT / "src/main/resources/mappings/vanilla12111/joined.srg").read_text(encoding="utf-8")
    fabric = (ROOT / "src/main/resources/mappings/fabric12111/joined.srg").read_text(encoding="utf-8")
    names = (ROOT / "src/main/resources/mappings/forge12111/methods.csv").read_text(encoding="utf-8")
    assert "SectionOcclusionGraph/m_295966_ ()V" in vanilla
    assert "class_8679/method_52817 ()V net/minecraft/client/renderer/SectionOcclusionGraph/m_295966_" in fabric
    assert "m_295966_,invalidate," in names
    with tempfile.TemporaryDirectory(prefix="freecam-terrain-test-") as directory:
        root = Path(directory); classes = root / "classes"; classes.mkdir(); sources = []
        for name, content in STUBS.items():
            path = root / name; path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8"); sources.append(str(path))
        sources += [str(ROOT / name) for name in REAL]
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", cp,
                        "-d", str(classes)] + sources, cwd=ROOT, check=True)
        command = [args.java, "-cp", os.pathsep.join([str(classes), cp]),
                   "gg.vape.mapping.FreecamTerrainInjectionTest"]
        if args.reference_26:
            command.append(str(Path(args.reference_26).resolve()))
        subprocess.run(command, cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
