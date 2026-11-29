#!/usr/bin/env python3
"""Test real blur/batch state handling against deterministic fake GL calls.

This validates state and deferred-pass sequencing, not pixels or Minecraft/OpenGL compatibility.
"""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/Vape.java": """package gg.vape; public class Vape { public static final Vape INSTANCE=new Vape(); public final Settings settings=new Settings();
        public Settings getClientSettings(){return settings;} public static void debugLog(String s){} public static class Settings {public double scale=1; public double getGuiScaleFactor(){return scale;}} }""",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl; public class Minecraft { public static int width=1600,height=900; public static final Settings settings=new Settings();
        public static int J(){return width;} public static int h(){return height;} public static Settings gameSettings(){return settings;}
        public static class Settings {public boolean enabled=true; public boolean Y$src$Z$1rxemad(){return enabled;}} }""",
    "org/lwjgl/BufferUtils.java": """package org.lwjgl; import java.nio.*; public class BufferUtils {public static FloatBuffer createFloatBuffer(int n){return FloatBuffer.allocate(n);} public static IntBuffer createIntBuffer(int n){return IntBuffer.allocate(n);} }""",
    "org/lwjgl/opengl/GL11.java": """package org.lwjgl.opengl; import java.nio.*; import java.util.*; public class GL11 {
        public static int unit=33984, read=55, draw=88, next=100, drawTexture, drawUnit; public static boolean failCopy,failDraw;
        public static final Map<Integer,Integer> bindings=new HashMap<Integer,Integer>(); public static final List<String> copies=new ArrayList<String>(), allocations=new ArrayList<String>();
        public static int glGetInteger(int p){if(p==34016)return unit;if(p==32873)return bindings.getOrDefault(unit,0);if(p==36010)return read;if(p==36006)return draw;return 0;}
        public static void glBindTexture(int target,int texture){bindings.put(unit,texture);} public static int glGenTextures(){return next++;}
        public static void glTexParameteri(int a,int b,int c){} public static void glTexImage2D(int a,int b,int c,int w,int h,int d,int e,int f,ByteBuffer p){allocations.add(w+\"x\"+h);}
        public static void glCopyTexSubImage2D(int a,int b,int c,int d,int x,int y,int w,int h){if(failCopy)throw new IllegalStateException(\"copy\");copies.add(x+\",\"+y+\",\"+w+\",\"+h+\",fbo=\"+read+\",texture=\"+glGetInteger(32873));}
        public static void glDrawElements(int mode,int count,int type,long offset){drawUnit=unit;drawTexture=glGetInteger(32873);if(failDraw)throw new IllegalStateException(\"draw\");} public static int glGetError(){return 0;}
    }""",
    "org/lwjgl/opengl/GL13.java": """package org.lwjgl.opengl; public class GL13 {public static void glActiveTexture(int u){GL11.unit=u;}}""",
    "org/lwjgl/opengl/GL30.java": """package org.lwjgl.opengl; public class GL30 {public static void glBindFramebuffer(int t,int id){if(t==36008)GL11.read=id;else if(t==36009)GL11.draw=id;}}""",
    "org/lwjgl/opengl/GL15.java": """package org.lwjgl.opengl; public class GL15 {public static void glBufferData(int t,long s,int usage){}}""",
    "org/lwjgl/opengl/GL20.java": """package org.lwjgl.opengl; public class GL20 {public static void glVertexAttribPointer(int a,int b,int c,boolean d,int e,long f){} public static void glEnableVertexAttribArray(int a){}
        public static void glUseProgram(int p){} public static int glGetUniformLocation(int p,CharSequence n){return 1;} public static void glUniform1i(int p,int v){} }""",
    "gg/vape/wrapper/impl/GL20.java": """package gg.vape.wrapper.impl; import java.nio.FloatBuffer; public class GL20 {public static void w(int p,boolean t,FloatBuffer b){}}""",
    "gg/vape/utils/render/GuiRenderPrimitives.java": """package gg.vape.utils.render; public class GuiRenderPrimitives {public static boolean buffered=true; public static int passes;
        public static boolean d(){return buffered;} public static void v(double x,double y,double w,double h,float r,float i,float f,int direction){passes++;org.lwjgl.opengl.GL11.glBindTexture(3553,999);} }""",
    "gg/vape/utils/render/OpenGlBackendHolder.java": """package gg.vape.utils.render; public class OpenGlBackendHolder {public static final Backend backend=new Backend(); public static class Backend {public int depth;
        public void pushMatrix(){depth++;} public void popMatrix(){depth--;} public void scale(float a,float b,float c){} public void enableCapability(int c){} public void disableCapability(int c){} } }""",
    "gg/vape/utils/render/GlImageTexture.java": """package gg.vape.utils.render; public class GlImageTexture {public int textureId; public GlImageTexture(int t){textureId=t;} }""",
    "gg/vape/utils/render/GlTextureUnitState.java": """package gg.vape.utils.render; public class GlTextureUnitState {public static int saved,restored; public static void saveAndClearTextureUnitZero(){saved++;} public static void restoreTextureUnitZero(){restored++;} }""",
    "gg/vape/utils/render/RenderMatrix4f.java": """package gg.vape.utils.render; import java.nio.*; public class RenderMatrix4f {public FloatBuffer toFloatBuffer(){return FloatBuffer.allocate(16);}}""",
    "gg/vape/utils/render/BufferedGuiRenderPrimitives.java": """package gg.vape.utils.render; public class BufferedGuiRenderPrimitives {public static RenderMatrix4f projectionMatrix=new RenderMatrix4f(),viewMatrix=new RenderMatrix4f();} """,
    "gg/vape/utils/render/PrimitiveTopology.java": """package gg.vape.utils.render; public enum PrimitiveTopology {QUADS,LINES,LINES_LOOP; public int getOpenGlMode(){return 4;}}""",
    "gg/vape/utils/render/RenderBatchBuilder.java": """package gg.vape.utils.render; import java.util.function.Supplier; public class RenderBatchBuilder {public Supplier<Void> callback; public GlImageTexture texture;
        public float x,y,w,h,direction; public RenderBatchBuilder setDrawSetupCallback(Supplier<Void> c){callback=c;return this;} public RenderBatchBuilder setTexture(GlImageTexture t){texture=t;return this;}
        public RenderBatchBuilder addBlurPass(float a,float b,float c,float d,float r,float i,float f,float dir){x=a;y=b;w=c;h=d;direction=dir;return this;}
        public float[] getVertexData(){return new float[]{1,2,3};} public int[] getIndices(){return new int[]{0,1,2};} }""",
    "gg/vape/utils/render/RenderBatch.java": """package gg.vape.utils.render; import java.util.*; public class RenderBatch {private final RenderBatchBuilder b; public RenderBatch(RenderBatchBuilder b){this.b=b;}
        public GlImageTexture getTexture(){return b.texture;} public List<RenderBatchBuilder> getBuilders(){return Collections.singletonList(b);} public PrimitiveTopology getTopology(){return PrimitiveTopology.QUADS;}
        public RenderMatrix4f getModelMatrix(){return new RenderMatrix4f();} public float getLineWidth(){return 1;} }""",
    "gg/vape/utils/render/RenderBatchManager.java": """package gg.vape.utils.render; import java.util.*; public class RenderBatchManager {private static final RenderBatchManager I=new RenderBatchManager(); public static boolean failQueue;
        public final List<RenderBatchBuilder> batches=new ArrayList<RenderBatchBuilder>(); public static RenderBatchManager getInstance(){return I;} public void queueGuiBatch(RenderBatchBuilder b){if(failQueue)throw new IllegalStateException(\"queue\");batches.add(b);}
        public static IllegalStateException initializationFailure(String s,Throwable e){return new IllegalStateException(s,e);} }""",
    "gg/vape/utils/render/FloatBufferObject.java": """package gg.vape.utils.render; import java.nio.*; public class FloatBufferObject {public void bind(){} public void upload(FloatBuffer b){} public void delete(){} }""",
    "gg/vape/utils/render/IntBufferObject.java": """package gg.vape.utils.render; import java.nio.*; public class IntBufferObject {public void bind(){} public void upload(IntBuffer b){} public void delete(){} }""",
    "gg/vape/utils/render/VertexArrayObject.java": """package gg.vape.utils.render; public class VertexArrayObject {public void bindAndRememberPrevious(){} public void restorePreviousBinding(){} public void delete(){} }""",
    "gg/vape/utils/render/VertexAttributeType.java": """package gg.vape.utils.render; public class VertexAttributeType {public int count=1,type=0; public boolean normalized;}""",
    "gg/vape/utils/render/RenderBatchShaderProgram.java": """package gg.vape.utils.render; public class RenderBatchShaderProgram {public int modelUniformLocation,projectionUniformLocation,viewUniformLocation,programId=1; public void bind(){} }""",
}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="inevitable-render-test-") as directory:
        tmp = Path(directory)
        sources = []
        for name, content in STUBS.items():
            path = tmp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources.extend(str(ROOT / name) for name in (
            "src/main/java/gg/vape/utils/render/BlurCaptureGeometry.java",
            "src/main/java/gg/vape/utils/render/BlurRegionRenderer.java",
            "src/main/java/gg/vape/utils/render/RenderBatchBuffer.java",
            "tools/tests/InevitableRenderStateTest.java"))
        classes = tmp / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "InevitableRenderStateTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
