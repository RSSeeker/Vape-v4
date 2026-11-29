#!/usr/bin/env python3
"""Exercise the real face framebuffer capture against fake GL and game doubles."""
import argparse
import importlib.util
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("item_capture_support", ROOT / "tools/tests/run_item_capture_tests.py")
SUPPORT = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SUPPORT)
STUBS = dict(SUPPORT.STUBS)
STUBS.update({
    "org/lwjgl/opengl/GL11.java": """package org.lwjgl.opengl; import java.util.*; public class GL11 {public static int unit=33987,read=55,draw=88,vao=11,program=12,array=13,element=14;
        public static int[] viewport={2,3,700,400},scissor={4,5,600,300},mask={1,0,1,0}; public static float[] clear={.1f,.2f,.3f,.4f}; public static final Set<Integer> enabled=new HashSet<Integer>();
        public static final Map<Integer,Integer> bindings=new HashMap<Integer,Integer>(); public static final Map<String,Integer> filters=new HashMap<String,Integer>();
        public static int glGetInteger(int p){switch(p){case 34016:return unit;case 32873:return bindings.getOrDefault(unit,0);case 36010:return read;case 36006:return draw;
        case 34229:return vao;case 35725:return program;case 34964:return array;case 34965:return element;default:return 0;}}
        public static void glBindTexture(int t,int n){bindings.put(unit,n);} public static int glGetTexParameteri(int t,int p){return filters.getOrDefault(glGetInteger(32873)+\":\"+p,9729);}
        public static void glTexParameteri(int t,int p,int v){filters.put(glGetInteger(32873)+\":\"+p,v);} public static boolean glIsEnabled(int n){return enabled.contains(n);}
        public static void glEnable(int n){enabled.add(n);} public static void glDisable(int n){enabled.remove(n);} public static void glViewport(int a,int b,int c,int d){viewport=new int[]{a,b,c,d};}
        public static void glScissor(int a,int b,int c,int d){scissor=new int[]{a,b,c,d};} public static void glColorMask(boolean a,boolean b,boolean c,boolean d){mask=new int[]{a?1:0,b?1:0,c?1:0,d?1:0};}
        public static void glClearColor(float a,float b,float c,float d){clear=new float[]{a,b,c,d};} public static void glClear(int m){} }""",
    "gg/vape/wrapper/impl/GlStateManager.java": """package gg.vape.wrapper.impl; public class GlStateManager {public static int cached=7; public static void bindTexture(int n){if(cached!=n){cached=n;org.lwjgl.opengl.GL11.glBindTexture(3553,n);}}
        public static void enableDepth(){} public static void enableBlend(){} public static void Y(int a,int b){} }""",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl; public class Minecraft {public static final TextureManager textures=new TextureManager();
        public static TextureManager getTextureManager(){return textures;} public static EntityManager D(){return new EntityManager();}
        public static class EntityManager {public Render getEntityRenderObject(EntityLivingBase e){return new Render();}} }""",
    "gg/vape/wrapper/impl/ResourceLocation.java": """package gg.vape.wrapper.impl; public class ResourceLocation {public final String id; public ResourceLocation(String id){this.id=id;} }""",
    "gg/vape/wrapper/impl/TextureObject.java": """package gg.vape.wrapper.impl; public class TextureObject {public final int id; public TextureObject(int id){this.id=id;} public boolean isNull(){return false;} public int getId(){return id;} }""",
    "gg/vape/wrapper/impl/TextureManager.java": """package gg.vape.wrapper.impl; import java.util.*; public class TextureManager {public final Map<String,TextureObject> textures=new HashMap<String,TextureObject>(); public final List<String> requested=new ArrayList<String>();
        public TextureObject getTexture(ResourceLocation r){requested.add(r.id);return textures.get(r.id);} }""",
    "gg/vape/wrapper/impl/EntityLivingBase.java": """package gg.vape.wrapper.impl; public class EntityLivingBase {public boolean isInstance(Object cls){return false;} }""",
    "gg/vape/wrapper/impl/AbstractClientPlayer.java": """package gg.vape.wrapper.impl; public class AbstractClientPlayer {public AbstractClientPlayer(EntityLivingBase e){} public ResourceLocation O(){return new ResourceLocation(\"player\");} }""",
    "gg/vape/wrapper/impl/Render.java": """package gg.vape.wrapper.impl; public class Render {public ResourceLocation getEntityTexture(EntityLivingBase e){return new ResourceLocation(\"entity\");} }""",
    "gg/vape/mapping/MappedClasses.java": "package gg.vape.mapping; public class MappedClasses {public static Object zt;}",
    "gg/vape/utils/render/EntityModelRenderBackend.java": """package gg.vape.utils.render; import java.awt.Color; import gg.vape.wrapper.impl.*; public interface EntityModelRenderBackend {void captureTexture(ResourceLocation r); void captureEntity(EntityLivingBase e);
        void render(float x,float y,int w,int h,Color c,float radius); void dispose();} """,
    "gg/vape/utils/render/EntityModelRenderCache.java": """package gg.vape.utils.render; import gg.vape.wrapper.impl.*; public class EntityModelRenderCache {public static ResourceLocation getDefaultSkinTexture(){return new ResourceLocation(\"default\");}}""",
    "gg/vape/utils/render/GlFramebuffer.java": """package gg.vape.utils.render; import java.util.*; import org.lwjgl.opengl.*; public class GlFramebuffer {public static final List<GlFramebuffer> all=new ArrayList<GlFramebuffer>();
        public boolean deleted; public int framebufferId=77,colorTextureId=42; public GlFramebuffer(int w,int h,boolean d){all.add(this);GL11.vao=91;GL11.program=92;GL11.array=93;GL11.element=94;}
        public void bind(boolean viewport){GL30.glBindFramebuffer(36160,framebufferId);GL11.glViewport(0,0,32,32);} public void delete(){deleted=true;GL30.glBindFramebuffer(36160,0);} }""",
    "gg/vape/utils/render/BufferedGuiRenderPrimitives.java": """package gg.vape.utils.render; import java.awt.Color; public class BufferedGuiRenderPrimitives {public static RenderMatrix4f projectionMatrix=new RenderMatrix4f(),viewMatrix=new RenderMatrix4f();
        public static RenderMatrixStack matrixStack=new RenderMatrixStack(); public static GlScissorRect scissorRect; public static int draws;
        public static void drawRoundedTexturedRect(float x,float y,float w,float h,float r,float b,Color c,GlImageTexture t){draws++;} }""",
    "gg/vape/utils/render/RenderBatch.java": "package gg.vape.utils.render; public class RenderBatch {public RenderBatch(RenderBatchBuilder b){}}",
    "gg/vape/utils/render/RenderBatchBuffer.java": """package gg.vape.utils.render; import org.lwjgl.opengl.*; public class RenderBatchBuffer {public int draws,clears; public boolean fail;
        public void bindResources(){GL11.vao=70;GL11.program=71;GL11.array=72;GL11.element=73;} public void stageBatch(RenderBatch b){}
        public void draw(){if(BufferedGuiRenderPrimitives.matrixStack.depth!=1 || BufferedGuiRenderPrimitives.scissorRect!=null)throw new AssertionError(\"offscreen model/scissor\"); draws++;if(fail)throw new IllegalStateException(\"draw\");}
        public void clearStagingBuffers(){clears++;} }""",
    "gg/vape/utils/render/RenderBatchManager.java": """package gg.vape.utils.render; import java.util.*; public class RenderBatchManager {private static final RenderBatchManager I=new RenderBatchManager(); public final RenderBatchBuffer buffer=new RenderBatchBuffer();
        public final List<RenderMatrixStack> initialStacks=new ArrayList<RenderMatrixStack>(); public static RenderBatchManager getInstance(){return I;} public RenderBatchBuffer getBatchBuffer(){return buffer;}
        public void flushGuiBatches(float f){initialStacks.add(BufferedGuiRenderPrimitives.matrixStack);BufferedGuiRenderPrimitives.matrixStack=new RenderMatrixStack();} }""",
})


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    # Only entity dependencies, rather than every double used by the item test.
    names = (
        "gg/vape/Vape.java", "gg/vape/mapping/MappedClasses.java", "gg/vape/wrapper/impl/Minecraft.java",
        "gg/vape/wrapper/impl/ResourceLocation.java", "gg/vape/wrapper/impl/TextureObject.java", "gg/vape/wrapper/impl/TextureManager.java",
        "gg/vape/wrapper/impl/EntityLivingBase.java", "gg/vape/wrapper/impl/AbstractClientPlayer.java", "gg/vape/wrapper/impl/Render.java",
        "gg/vape/wrapper/impl/GlStateManager.java", "gg/vape/wrapper/impl/GL11.java",
        "org/lwjgl/opengl/GL11.java", "org/lwjgl/opengl/GL13.java", "org/lwjgl/opengl/GL30.java", "org/lwjgl/opengl/GL15.java", "org/lwjgl/opengl/GL20.java",
        "gg/vape/utils/render/EntityModelRenderBackend.java", "gg/vape/utils/render/EntityModelRenderCache.java", "gg/vape/utils/render/GlFramebuffer.java",
        "gg/vape/utils/render/GlImageTexture.java", "gg/vape/utils/render/GlScissorRect.java", "gg/vape/utils/render/RenderMatrix4f.java", "gg/vape/utils/render/RenderMatrixStack.java",
        "gg/vape/utils/render/BufferedGuiRenderPrimitives.java", "gg/vape/utils/render/RenderBatch.java", "gg/vape/utils/render/RenderBatchBuilder.java", "gg/vape/utils/render/VertexCoordinateMode.java",
        "gg/vape/utils/render/RenderBatchBuffer.java", "gg/vape/utils/render/RenderBatchManager.java", "gg/vape/utils/render/WorldOverlayGlState.java")
    with tempfile.TemporaryDirectory(prefix="entity-capture-test-") as directory:
        tmp = Path(directory)
        sources = []
        for name in names:
            path = tmp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(STUBS[name], encoding="utf-8")
            sources.append(str(path))
        sources.extend(str(ROOT / name) for name in (
            "src/main/java/gg/vape/utils/render/Post117EntityModelFramebufferRenderer.java",
            "tools/tests/EntityCaptureStateTest.java"))
        classes = tmp / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "EntityCaptureStateTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
