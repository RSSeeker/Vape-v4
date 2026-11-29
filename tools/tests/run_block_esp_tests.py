#!/usr/bin/env python3
"""Exercise Search/Block ESP rendering and controls using headless game and GL doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/event/EventHandler.java": """package gg.vape.event; import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) public @interface EventHandler {}""",
    "gg/vape/event/impl/EventRender3D.java": """package gg.vape.event.impl; public class EventRender3D {public float getTicks(){return 1;}}""",
    "gg/vape/event/impl/EventRenderTracers3D.java": """package gg.vape.event.impl; import gg.vape.wrapper.impl.*; public class EventRenderTracers3D {public EntityPlayerSP getThePlayer(){return Minecraft.player;}public EntityRenderer getEntityRenderer(){return Minecraft.renderer;}}""",
    "gg/vape/module/Category.java": """package gg.vape.module;public enum Category {RENDER}""",
    "gg/vape/module/Mod.java": """package gg.vape.module;import java.util.*;public class Mod {public final String name;public final List<Object> values=new ArrayList<Object>();public Mod(String n,int id,Category c,String desc){name=n;}public String getName(){return name;}public void addValue(Object... a){values.addAll(Arrays.asList(a));}public void v(long n,boolean b){}public void onEnable(){}public void onDisable(){}public void onScheduledAction(){}}""",
    "gg/vape/unmap/ModeOption.java": """package gg.vape.unmap;public class ModeOption {public final String name;public ModeOption(String n){name=n;}}""",
    "gg/vape/value/ModeValue.java": """package gg.vape.value;import gg.vape.unmap.ModeOption;public class ModeValue {private ModeOption v;public static ModeValue create(Object o,String n,ModeOption def,ModeOption... choices){ModeValue m=new ModeValue();m.v=def;return m;}public ModeOption getValue(){return v;}public void setValue(ModeOption v){this.v=v;}}""",
    "gg/vape/value/NumberValue.java": """package gg.vape.value;public class NumberValue {private double value;private NumberValue(double v){value=v;}public static NumberValue create(Object o,String n,String f,String u,double a,double b,double c,double d){return new NumberValue(b);}public static NumberValue create(Object o,String n,String f,String u,double a,double b,double c,double d,String desc){return new NumberValue(b);}public Double getValue(){return value;}public void setValue(double v){value=v;}}""",
    "gg/vape/value/BooleanValue.java": """package gg.vape.value;import java.util.function.Consumer;public class BooleanValue {private boolean value;private BooleanValue(boolean v){value=v;}public static BooleanValue create(Object o,String n,boolean v,String... d){return new BooleanValue(v);}public Boolean getEffectiveValue(){return value;}public void setValue(boolean v){value=v;}public void addChangeListener(Consumer<BooleanValue> c){}}""",
    "gg/vape/ui/unmap/SearchBlock.java": """package gg.vape.ui.unmap;import java.awt.Color;import java.util.concurrent.atomic.AtomicBoolean;public class SearchBlock {public final int id;public final Color color;public final AtomicBoolean enabled=new AtomicBoolean(true);public boolean tracers;public SearchBlock(int id,Color c){this.id=id;color=c;}public boolean b(int id,int m){return enabled.get()&&this.id==id;}public boolean W(){return tracers;}public Color B(){return color;}public AtomicBoolean I$src$Ljava_util_concurrent_atomic_AtomicBoolean_$10pq3bz(){return enabled;}}""",
    "gg/vape/module/render/search/SearchBlockChunkScanner.java": """package gg.vape.module.render.search;import java.util.*;import gg.vape.ui.unmap.SearchBlock;public class SearchBlockChunkScanner {public static ArrayList<SearchBlockRenderEntry> scanLoadedChunks(List<SearchBlock> b,int r,boolean c){return new ArrayList<SearchBlockRenderEntry>();}public static void recycle(SearchBlockRenderEntry e){}}""",
    "gg/vape/utils/processors/SearchResultIndex.java": """package gg.vape.utils.processors;import java.util.*;import gg.vape.utils.datas.SearchResultData;public class SearchResultIndex {public SearchResultIndex(List<SearchResultData> l){}}""",
    "gg/vape/utils/processors/SearchProcessor.java": """package gg.vape.utils.processors;import java.util.*;import gg.vape.utils.datas.SearchResultData;import gg.vape.ui.unmap.SearchBlock;import gg.vape.value.NumberValue;public class SearchProcessor {private final List<SearchResultData> results;public static int starts,stops;public SearchProcessor(List<SearchResultData> r,List<SearchBlock> b,NumberValue n){results=r;}public SearchProcessor(List<SearchResultData> r,List<SearchBlock> b,NumberValue n,NumberValue m,SearchResultIndex i){results=r;}public void X(boolean b){}public void n(){starts++;}public void w(){stops++;}public void clearResults(){results.clear();}}""",
    "gg/vape/utils/RotationUtil.java": """package gg.vape.utils;import gg.vape.wrapper.impl.EntityPlayerSP;public class RotationUtil {public static double p(EntityPlayerSP p,double x,double y,double z){return 0;}}""",
    "gg/vape/utils/TimerUtil.java": """package gg.vape.utils;public class TimerUtil {public boolean hasTimeElapsed(long n){return false;}public void reset(){}}""",
    "gg/vape/utils/Vec3d.java": """package gg.vape.utils;public class Vec3d {public Vec3d(double x,double y,double z){}public void rotateAroundXAxis(float a){}public void rotateAroundYAxis(float a){}public double getX(){return 0;}public double getY(){return 0;}public double getZ(){return 0;}}""",
    "gg/vape/rotation/LocalPlayerRotationUtil.java": """package gg.vape.rotation;public class LocalPlayerRotationUtil {public static void updateProjectionMatrix(float f){}}""",
    "gg/vape/wrapper/impl/ForgeVersion.java": """package gg.vape.wrapper.impl;public class ForgeVersion {public static int version=110;public static final ForgeVersion MC_1_7_10=new ForgeVersion(1),MC_1_8_9=new ForgeVersion(2),MC_1_12_2=new ForgeVersion(3),MC_1_16_5=new ForgeVersion(4),MC_1_21_10=new ForgeVersion(5),MC_26_1=new ForgeVersion(100);private final int n;private ForgeVersion(int n){this.n=n;}public boolean d(){return version>=n;}public boolean L(){return version==n;}public boolean A(){return version>n;}public boolean Y(){return version==n;}}""",
    "gg/vape/wrapper/impl/EntityPlayerSP.java": """package gg.vape.wrapper.impl;public class EntityPlayerSP {public boolean isNull(){return false;}public float X(){return 1;}public float V(){return 0;}public float J(){return 0;}}""",
    "gg/vape/wrapper/impl/WorldClient.java": """package gg.vape.wrapper.impl;public class WorldClient {public boolean isNull(){return false;}}""",
    "gg/vape/wrapper/impl/Vec3.java": """package gg.vape.wrapper.impl;public class Vec3 {public double getX(){return 0;}public double getY(){return 0;}public double getZ(){return 0;}}""",
    "gg/vape/wrapper/impl/ActiveRenderInfo.java": """package gg.vape.wrapper.impl;public class ActiveRenderInfo {public Vec3 o(){return new Vec3();}}""",
    "gg/vape/wrapper/impl/EntityRenderer.java": """package gg.vape.wrapper.impl;public class EntityRenderer {public void B(double n){}public void O(double n){}public ActiveRenderInfo l(){return new ActiveRenderInfo();}}""",
    "gg/vape/wrapper/impl/RenderManager.java": """package gg.vape.wrapper.impl;public class RenderManager {public static double getInterpolatedRenderPosX(){return 0;}public static double getInterpolatedRenderPosY(){return 0;}public static double getInterpolatedRenderPosZ(){return 0;}public float getPlayerViewX(){return 0;}public float getPlayerViewY(){return 0;}}""",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl;public class Minecraft {public static final EntityPlayerSP player=new EntityPlayerSP();public static final EntityRenderer renderer=new EntityRenderer();public static EntityPlayerSP thePlayer(){return player;}public static WorldClient theWorld(){return new WorldClient();}public static EntityRenderer m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf(){return renderer;}public static RenderManager D(){return new RenderManager();}public static Settings gameSettings(){return new Settings();}public static class Settings {public int x(){return 0;}}}""",
    "gg/vape/utils/render/GuiRenderPrimitives.java": """package gg.vape.utils.render;public class GuiRenderPrimitives {public static boolean buffered=true;public static boolean d(){return buffered;}}""",
    "gg/vape/utils/render/BufferedGuiRenderPrimitives.java": """package gg.vape.utils.render;public class BufferedGuiRenderPrimitives {public static Object projectionMatrix=new Object(),viewMatrix=new Object();public static Stack matrixStack=new Stack();public static class Stack {public Object peek(){return new Object();}}}""",
    "gg/vape/utils/render/BufferedRenderPrimitives.java": """package gg.vape.utils.render;import java.awt.Color;import java.util.*;public class BufferedRenderPrimitives {public static final List<Color> lines=new ArrayList<Color>();public static void drawLine3D(double a,double b,double c,double d,double e,double f,float w,Color color){lines.add(color);}}""",
    "gg/vape/utils/render/RenderBatchState.java": """package gg.vape.utils.render;import java.util.*;public class RenderBatchState {private static final RenderBatchState state=new RenderBatchState();public static final List<Float> alphas=new ArrayList<Float>();public static RenderBatchState getInstance(){return state;}public static void cleanupInstance(){}public void beginBatch(){alphas.clear();}public void addInstance(float x,float y,float z,float r,float g,float b,float a){alphas.add(a);}public void render(Object a,Object b,Object c){}}""",
    "gg/vape/utils/render/RenderUtil.java": """package gg.vape.utils.render;import java.awt.Color;import java.util.*;public class RenderUtil {public static final List<Color> outlines=new ArrayList<Color>(),fills=new ArrayList<Color>();public static void d(){}public static void u(double a,double b,double c,double d,double e,double f,double g,Color o,Color fill,double x,double y,double z){outlines.add(o);fills.add(fill);}public static void reset(){outlines.clear();fills.clear();}}""",
    "gg/vape/utils/render/RenderUtils.java": """package gg.vape.utils.render;import java.awt.Color;import java.util.*;public class RenderUtils {public static final List<Color> used=new ArrayList<Color>();public static int g(){return 0;}public static int f(){return 0;}public static boolean w(Color c){used.add(c);return true;}}""",
    "gg/vape/utils/render/OpenGlBackendHolder.java": """package gg.vape.utils.render;public class OpenGlBackendHolder {public static final Backend backend=new Backend();public static class Backend {public boolean isCapabilityEnabled(int n){return false;}public void enableCapability(int n){}public void disableCapability(int n){}public void setLineWidth(float f){}public void setDepthMask(boolean b){}public void popMatrix(){}public void setColor(double a,double b,double c){}}}""",
    "org/lwjgl/opengl/GL11.java": """package org.lwjgl.opengl;public class GL11 {public static boolean glIsEnabled(int n){return false;}public static void glBlendFunc(int a,int b){}public static void glBegin(int n){}public static void glEnd(){}public static void glVertex3d(double a,double b,double c){}public static void glLineWidth(float f){}}""",
}
PRODUCTION = [
    "src/main/java/gg/vape/utils/render/OverlayOpacity.java",
    "src/main/java/gg/vape/utils/datas/HSBData.java",
    "src/main/java/gg/vape/utils/datas/SearchResultData.java",
    "src/main/java/gg/vape/module/render/search/SearchBlockRenderEntry.java",
    "src/main/java/gg/vape/module/render/Search.java",
    "tools/tests/BlockEspRenderTest.java",
]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java")
    parser.add_argument("--javac", default="javac")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="vape-block-esp-") as temp:
        base = Path(temp)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, text in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
            sources.append(str(path))
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)]
                       + sources + [str(ROOT / name) for name in PRODUCTION], cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "BlockEspRenderTest"], cwd=ROOT, check=True)

if __name__ == "__main__":
    main()
