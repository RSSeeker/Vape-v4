#!/usr/bin/env python3
"""Exercise the real post-1.17 item framebuffer capture with fake GL/runtime doubles."""
import argparse
import importlib.util
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("render_support", ROOT / "tools/tests/run_inevitable_render_tests.py")
SUPPORT = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SUPPORT)
STUBS = dict(SUPPORT.STUBS)
STUBS.update({
    "gg/vape/Vape.java": """package gg.vape; public class Vape {public static final Vape INSTANCE=new Vape(); public static void logThrowable(Throwable t){} public static void debugLog(String s){} }""",
    "gg/vape/wrapper/Wrapper.java": """package gg.vape.wrapper; public class Wrapper {public boolean isNull(){return false;}}""",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl; public class Minecraft {public static Settings settings=new Settings(); public static Window window=new Window(); public static RenderBufferBridge buffer=new RenderBufferBridge();
        public static int J(){return 1600;} public static int h(){return 900;} public static Settings gameSettings(){return settings;} public static Window p(){return window;}
        public static Renderer m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf(){return new Renderer();} public static RenderItem v(){return new RenderItem();}
        public static class Renderer {public RenderBufferBridge V(){return buffer;}} public static class Settings {public int T(){return 0;}}
        public static class Window {public float k(int s,boolean b){return 2;} public int P(){return 2;}} }""",
    "org/lwjgl/opengl/GL11.java": """package org.lwjgl.opengl; import java.util.*; public class GL11 {public static int unit=33987,read=55,draw=88,vao=11,program=12,array=13,element=14;
        public static int[] viewport={2,3,700,400},scissor={4,5,600,300},mask={1,0,1,0}; public static float[] clear={.1f,.2f,.3f,.4f}; public static final Set<Integer> enabled=new HashSet<Integer>();
        public static final Map<Integer,Integer> bindings=new HashMap<Integer,Integer>(); public static int glGetInteger(int p){switch(p){case 34016:return unit;case 32873:return bindings.getOrDefault(unit,0);
        case 36010:return read;case 36006:return draw;case 34229:return vao;case 35725:return program;case 34964:return array;case 34965:return element;default:return 0;}}
        public static void glBindTexture(int t,int n){bindings.put(unit,n);} public static boolean glIsEnabled(int n){return enabled.contains(n);} public static void glEnable(int n){enabled.add(n);} public static void glDisable(int n){enabled.remove(n);}
        public static void glViewport(int a,int b,int c,int d){viewport=new int[]{a,b,c,d};} public static void glScissor(int a,int b,int c,int d){scissor=new int[]{a,b,c,d};}
        public static void glColorMask(boolean a,boolean b,boolean c,boolean d){mask=new int[]{a?1:0,b?1:0,c?1:0,d?1:0};} public static void glClearColor(float a,float b,float c,float d){clear=new float[]{a,b,c,d};} public static void glClear(int m){} }""",
    "org/lwjgl/opengl/GL30.java": """package org.lwjgl.opengl; public class GL30 {public static void glBindFramebuffer(int t,int n){if(t==36008)GL11.read=n;else if(t==36009)GL11.draw=n;else {GL11.read=n;GL11.draw=n;}}
        public static void glBindVertexArray(int n){GL11.vao=n;} }""",
    "org/lwjgl/opengl/GL15.java": """package org.lwjgl.opengl; public class GL15 {public static void glBindBuffer(int t,int n){if(t==34962)GL11.array=n;else GL11.element=n;} }""",
    "org/lwjgl/opengl/GL20.java": """package org.lwjgl.opengl; public class GL20 {public static void glUseProgram(int n){GL11.program=n;} }""",
    "gg/vape/wrapper/impl/GL11.java": """package gg.vape.wrapper.impl; import java.nio.*; public class GL11 {public static void X(int p,IntBuffer b){int[] a=p==2978?org.lwjgl.opengl.GL11.viewport:p==3088?org.lwjgl.opengl.GL11.scissor:org.lwjgl.opengl.GL11.mask;
        for(int i=0;i<4;i++)b.put(i,a[i]);} public static void G(int p,FloatBuffer b){for(int i=0;i<4;i++)b.put(i,org.lwjgl.opengl.GL11.clear[i]);} }""",
    "gg/vape/wrapper/impl/GlStateManager.java": """package gg.vape.wrapper.impl; public class GlStateManager {public static int cached=7; public static void bindTexture(int n){if(cached!=n){cached=n;org.lwjgl.opengl.GL11.glBindTexture(3553,n);}}
        public static void enableDepth(){} public static void enableBlend(){} }""",
    "gg/vape/wrapper/impl/ForgeVersion.java": """package gg.vape.wrapper.impl; public class ForgeVersion {public static final ForgeVersion MC_1_20_6=new ForgeVersion(),MC_1_21_6=new ForgeVersion(),MC_1_21_10=new ForgeVersion(),MC_26_1=new ForgeVersion();
        public boolean value; public boolean d(){return value;} }""",
    "gg/vape/wrapper/impl/ItemStack.java": "package gg.vape.wrapper.impl; public class ItemStack {}",
    "gg/vape/wrapper/impl/MatrixStack.java": """package gg.vape.wrapper.impl; public class MatrixStack {public static MatrixStack A(){return new MatrixStack();} public void H(){} public void S(float x,float y,float z){} }""",
    "gg/vape/wrapper/impl/Matrix4fHandle.java": """package gg.vape.wrapper.impl; public class Matrix4fHandle {public static Matrix4fHandle b(int n){return new Matrix4fHandle();}}""",
    "gg/vape/wrapper/impl/RenderItem.java": """package gg.vape.wrapper.impl; public class RenderItem {public static boolean fail; public void a(ItemStack s,int x,int y,MatrixStack m){if(fail)throw new IllegalStateException(\"legacy renderer\");} }""",
    "gg/vape/wrapper/impl/RenderItemTextBridge.java": """package gg.vape.wrapper.impl; import java.util.*; public class RenderItemTextBridge {public static final State state=new State(); public static RenderItemTextBridge l(Matrix4fHandle m){return new RenderItemTextBridge();}
        public static RenderItemTextBridge t(MatrixStack m){return new RenderItemTextBridge();} public State S(){return state;} public static class State {public final Fog fog=new Fog(); public void reset(){} public Fog getFogMode(){return fog;}}
        public static class Fog {public List<String> entries=new ArrayList<String>(); public List<String> getItemStates(){return entries;}} }""",
    "gg/vape/wrapper/impl/StringTextComponent.java": """package gg.vape.wrapper.impl; public class StringTextComponent {public StringTextComponent(String s){} public State getItemStackRenderState(){return new State();}
        public static class State {public Object getModelIdentity(){return \"model\";}} }""",
    "gg/vape/wrapper/impl/RenderBufferBridge.java": """package gg.vape.wrapper.impl; import java.util.*; public class RenderBufferBridge {public final Map<Object,Object> targets=new HashMap<Object,Object>(); public void j(){}
        public gg.vape.wrapper.Wrapper P(){return new BlockStateContainerBridge();} public Map<Object,Object> p(){return targets;} public Texture F(){return new Texture();} public int L(int n){return 128;}
        public static class Texture {public boolean isNull(){return false;} public int getId(){return 51;}} }""",
    "gg/vape/wrapper/impl/BlockStateContainerBridge.java": """package gg.vape.wrapper.impl; import gg.vape.wrapper.Wrapper; public class BlockStateContainerBridge extends Wrapper {public Object getOrUpdate(StringTextComponent.State s){return new Object();} public int getTextureId(){return 51;} }""",
    "gg/vape/wrapper/impl/MainWindow.java": """package gg.vape.wrapper.impl; public class MainWindow {public MainWindow(Object o){} public float q(){return 0;} public float r(){return 0;} public float i(){return 1;} public float A(){return 1;} }""",
    "gg/vape/utils/render/ItemIconRenderBackend.java": """package gg.vape.utils.render; import gg.vape.wrapper.impl.ItemStack; public interface ItemIconRenderBackend {void capture(ItemStack s,float scale); void renderQueued(float x,float y,int w,int h,float a,boolean world);
        void render(float x,float y,int w,int h,float a); void dispose();} """,
    "gg/vape/utils/render/GlFramebuffer.java": """package gg.vape.utils.render; import org.lwjgl.opengl.*; public class GlFramebuffer {public static GlFramebuffer last; public boolean deleted; public int framebufferId=77,colorTextureId=42;
        public GlFramebuffer(int w,int h,boolean d){last=this;GL11.vao=91; GL11.program=92; GL11.array=93; GL11.element=94;} public void bind(boolean viewport){GL30.glBindFramebuffer(36160,framebufferId);GL11.glViewport(0,0,32,32);}
        public void delete(){deleted=true;GL30.glBindFramebuffer(36160,0);} }""",
    "gg/vape/utils/render/RenderMatrix4f.java": """package gg.vape.utils.render; public class RenderMatrix4f {public RenderMatrix4f setIdentity(){return this;} public RenderMatrix4f setOrthographic(float a,float b,float c,float d,float e,float f){return this;}}""",
    "gg/vape/utils/render/RenderMatrixStack.java": """package gg.vape.utils.render; public class RenderMatrixStack {public int depth=1; public void push(){depth++;} public void pop(){if(depth>1)depth--;} }""",
    "gg/vape/utils/render/GlScissorRect.java": "package gg.vape.utils.render; public class GlScissorRect {}",
    "gg/vape/utils/render/BufferedGuiRenderPrimitives.java": """package gg.vape.utils.render; public class BufferedGuiRenderPrimitives {public static RenderMatrix4f projectionMatrix=new RenderMatrix4f(),viewMatrix=new RenderMatrix4f();
        public static RenderMatrixStack matrixStack=new RenderMatrixStack(); public static GlScissorRect scissorRect; }""",
    "gg/vape/utils/render/WorldOverlayGlState.java": """package gg.vape.utils.render; public class WorldOverlayGlState {public static int restores; public static WorldOverlayGlState capture(){return new WorldOverlayGlState();} public void restore(boolean b){restores++;} }""",
    "gg/vape/utils/render/OpenGlBackendHolder.java": """package gg.vape.utils.render; import org.lwjgl.opengl.GL11; public class OpenGlBackendHolder {public static final Backend backend=new Backend(); public static class Backend {
        public void pushMatrix(){BufferedGuiRenderPrimitives.matrixStack.push();} public void popMatrix(){BufferedGuiRenderPrimitives.matrixStack.pop();} public void disableCapability(int c){GL11.glDisable(c);} } }""",
    "gg/vape/utils/render/RenderBatchBuilder.java": """package gg.vape.utils.render; import java.awt.Color; public class RenderBatchBuilder {public RenderBatchBuilder(){} public RenderBatchBuilder(VertexCoordinateMode v,boolean b){}
        public RenderBatchBuilder setTexture(GlImageTexture t){return this;} public RenderBatchBuilder addTexturedRect(float a,float b,float c,float d,float e,float f,float g,float h,float i,float j,Color color){return this;} }""",
    "gg/vape/utils/render/RenderBatchManager.java": """package gg.vape.utils.render; public class RenderBatchManager {private static final RenderBatchManager I=new RenderBatchManager(); public int flushes,override; public boolean resetFirst,failIcon;
        public static RenderBatchManager getInstance(){return I;} public void queueGuiBatch(RenderBatchBuilder b){} public void queueWorldBatch(RenderBatchBuilder b){} public void setFramebufferOverride(int i){override=i;}
        public void restoreFramebufferOverride(){override=0;} public void flushGuiBatches(float f){flushes++;if(resetFirst)BufferedGuiRenderPrimitives.matrixStack=new RenderMatrixStack();}
        public void flushGuiBatches(float f,boolean b){flushes++;BufferedGuiRenderPrimitives.matrixStack=new RenderMatrixStack();if(failIcon)throw new IllegalStateException(\"icon flush\");} }""",
    "gg/vape/utils/render/VertexCoordinateMode.java": "package gg.vape.utils.render; public enum VertexCoordinateMode {DEFAULT}",
    "gg/vape/utils/render/ItemStackRenderUtils.java": """package gg.vape.utils.render; import gg.vape.wrapper.impl.*; public class ItemStackRenderUtils {public static boolean fail; public static void renderItemOverlay(RenderItemTextBridge r,ItemStack s,int x,int y){
        org.lwjgl.opengl.GL11.glBindTexture(3553,333); if(fail)throw new IllegalStateException(\"overlay\");} }""",
    "gg/vape/utils/render/Post117RenderPhaseCompat.java": "package gg.vape.utils.render; public class Post117RenderPhaseCompat {public static void applyRenderPhaseCompat(){}}",
})


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="item-capture-test-") as directory:
        tmp = Path(directory)
        sources = []
        for name, content in STUBS.items():
            # The other fake-GL tests include stubs not needed by this source.
            if name in ("gg/vape/wrapper/impl/GL20.java", "org/lwjgl/BufferUtils.java",
                        "gg/vape/utils/render/GuiRenderPrimitives.java", "gg/vape/utils/render/GlTextureUnitState.java",
                        "gg/vape/utils/render/PrimitiveTopology.java", "gg/vape/utils/render/RenderBatch.java",
                        "gg/vape/utils/render/FloatBufferObject.java", "gg/vape/utils/render/IntBufferObject.java",
                        "gg/vape/utils/render/VertexArrayObject.java", "gg/vape/utils/render/VertexAttributeType.java",
                        "gg/vape/utils/render/RenderBatchShaderProgram.java"):
                continue
            path = tmp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources.extend(str(ROOT / name) for name in (
            "src/main/java/gg/vape/utils/render/Post117ItemIconFramebufferRenderer.java",
            "tools/tests/ItemCaptureStateTest.java"))
        classes = tmp / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "ItemCaptureStateTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
