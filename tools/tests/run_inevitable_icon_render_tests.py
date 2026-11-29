#!/usr/bin/env python3
"""Run the real icon renderer and ImageRenderer with deterministic fake GL."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/Vape.java": """package gg.vape; import java.nio.file.*; import java.io.*;
        public class Vape {public static byte[] readResource(String name){try {if(!name.equals(\"textures/inevitable-module-icons.png\"))return null; Path p=Paths.get(\"src/main/resources/resources\",name); return Files.exists(p)?Files.readAllBytes(p):null;}catch(IOException e){throw new RuntimeException(e);}}
        public static void logThrowable(Throwable e){throw new RuntimeException(e);}}""",
    "gg/vape/ui/click/component/GuiComponent.java": """package gg.vape.ui.click.component; public class GuiComponent {}""",
    "org/lwjgl/BufferUtils.java": """package org.lwjgl; import java.nio.ByteBuffer; public class BufferUtils {public static ByteBuffer createByteBuffer(int n){return ByteBuffer.allocate(n);}}""",
    "gg/vape/module/utility/inventory/cleaner/InventoryItemMatcher.java": """package gg.vape.module.utility.inventory.cleaner; public class InventoryItemMatcher {public String getIconName(){return null;}}""",
    "gg/vape/module/utility/inventory/cleaner/InventoryItemMatcherGroup.java": """package gg.vape.module.utility.inventory.cleaner; public class InventoryItemMatcherGroup {public static final InventoryItemMatcherGroup[] VALUES=new InventoryItemMatcherGroup[0]; public String getIconName(){return null;}}""",
    "gg/vape/module/utility/inventory/cleaner/InventoryItemMatcherRegistry.java": """package gg.vape.module.utility.inventory.cleaner; import java.util.*; public class InventoryItemMatcherRegistry {public static List<InventoryItemMatcher> getAll(){return Collections.emptyList();}}""",
    "gg/vape/ui/font/SmoothFontRenderer.java": """package gg.vape.ui.font; import java.awt.Color; public class SmoothFontRenderer {
        public double width=-1; public boolean fail; public String lastLabel; public Color lastColor;
        public double N(String s){return width>=0?width:s.length()*5.0;} public double d(String s){return 8;}
        public void d(String s,double x,double y,Color c){if(fail)throw new IllegalStateException(\"font\");lastLabel=s;lastColor=c;}}""",
    "org/lwjgl/opengl/GL11.java": """package org.lwjgl.opengl; import java.util.*; import gg.vape.utils.render.RenderUtils;
        public class GL11 {public static boolean blend,texture2d; public static int matrixDepth,bound; public static float u,v; public static String drawClip;
        public static final List<float[]> vertices=new ArrayList<float[]>(); public static void reset(){blend=false;texture2d=false;matrixDepth=0;bound=0;vertices.clear();drawClip=null;}
        public static boolean glIsEnabled(int c){return c==3042?blend:c==3553?texture2d:false;} public static void glPushMatrix(){matrixDepth++;} public static void glPopMatrix(){matrixDepth--;}
        public static void glScaled(double x,double y,double z){} public static void glShadeModel(int x){} public static void glColor4d(double r,double g,double b,double a){}
        public static void glBegin(int mode){} public static void glEnd(){} public static void glTexCoord2f(float a,float b){u=a;v=b;}
        public static void glVertex2f(float x,float y){vertices.add(new float[]{x,y,u,v});drawClip=RenderUtils.clip;} }""",
    "gg/vape/utils/render/GuiRenderPrimitives.java": """package gg.vape.utils.render; public class GuiRenderPrimitives {public static boolean buffered=true; public static boolean d(){return buffered;}}""",
    "gg/vape/utils/render/OpenGlBackendHolder.java": """package gg.vape.utils.render; import org.lwjgl.opengl.GL11; public class OpenGlBackendHolder {public static final Backend backend=new Backend();
        public static class Backend {public void pushMatrix(){GL11.glPushMatrix();} public void popMatrix(){GL11.glPopMatrix();} public boolean isCapabilityEnabled(int c){return GL11.glIsEnabled(c);}
        public void enableCapability(int c){if(c==3042)GL11.blend=true;if(c==3553)GL11.texture2d=true;} public void disableCapability(int c){if(c==3042)GL11.blend=false;if(c==3553)GL11.texture2d=false;}}}""",
    "gg/vape/utils/render/RenderUtils.java": """package gg.vape.utils.render; import java.awt.Color; public class RenderUtils {public static String clip=\"parent\",saved;public static double lastClipWidth;
        public static void m(double x,double y,double w,double h){saved=clip;clip=\"text\";lastClipWidth=w;} public static void T(){clip=saved;} public static void w(Color c){} }""",
    "gg/vape/utils/render/GlImageTexture.java": """package gg.vape.utils.render; import java.io.*; import java.nio.*; import javax.imageio.ImageIO; import java.awt.image.BufferedImage; import gg.vape.unmap.ImageParser$Format; import org.lwjgl.opengl.GL11;
        public class GlImageTexture {public int width,height,textureId;public float minU,minV,maxU=1,maxV=1;public static int uploads;public static byte[] uploadedPixels;
        public GlImageTexture(int id,int w,int h,float a,float b,float c,float d){textureId=id;width=w;height=h;minU=a;minV=b;maxU=c;maxV=d;}
        public GlImageTexture(InputStream in,int filter,ImageParser$Format format)throws IOException{BufferedImage image=ImageIO.read(in);width=image.getWidth();height=image.getHeight();textureId=77;}
        public static GlImageTexture create(int w,int h,ByteBuffer pixels,int format,int filter,int wrap){uploads++;ByteBuffer copy=pixels.duplicate();uploadedPixels=new byte[copy.remaining()];copy.get(uploadedPixels);return new GlImageTexture(123,w,h,0,0,1,1);}
        public void delete(){} public void bind(){GL11.bound=textureId;}}""",
    "gg/vape/utils/render/TextureAtlasRegistry.java": """package gg.vape.utils.render; public class TextureAtlasRegistry {private static final TextureAtlasRegistry I=new TextureAtlasRegistry();private final TextureAtlas atlas=new TextureAtlas();
        public static TextureAtlasRegistry getInstance(){return I;} public TextureAtlas get(String n){return atlas;} public TextureAtlas getActiveAtlas(){return atlas;}}""",
    "gg/vape/utils/render/BufferedGuiRenderPrimitives.java": """package gg.vape.utils.render; import java.awt.Color; public class BufferedGuiRenderPrimitives {
        public static void drawAtlasTexture(float x,float y,float w,float h,GlImageTexture t,String n,float s,Color a,Color b,boolean shadow){} }""",
    "gg/vape/utils/render/RenderBatchManager.java": """package gg.vape.utils.render; import java.util.*; public class RenderBatchManager {public static final RenderBatchManager instance=new RenderBatchManager();
        public final List<RenderBatchBuilder> batches=new ArrayList<RenderBatchBuilder>(); public static RenderBatchManager getInstance(){return instance;}
        public static void ensureGuiBlendState(){} public void queueGuiBatch(RenderBatchBuilder b){batches.add(b);}}""",
    "gg/vape/utils/render/RenderBatchBuilder.java": """package gg.vape.utils.render; import java.awt.Color; public class RenderBatchBuilder {public float x,y,w,h,u0,v0,u1,v1; public GlImageTexture texture; public Color color;public String clip=RenderUtils.clip;
        public RenderBatchBuilder setTexture(GlImageTexture t){texture=t;return this;}
        public RenderBatchBuilder addTexturedRect(float a,float b,float c,float d,float tw,float th,float u,float v,float uu,float vv,Color color){x=a;y=b;w=c;h=d;u0=u;v0=v;u1=uu;v1=vv;this.color=color;return this;}}""",
}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    row_source = (ROOT / "src/main/java/gg/vape/ui/click/component/module/ModuleComponent.java").read_text(encoding="utf-8")
    if "InevitableModuleIconRenderer.draw(this.module.getName(), this.module.getCategory().getName(), label," not in row_source:
        raise AssertionError("The real module row no longer draws the corresponding module's icon")
    with tempfile.TemporaryDirectory(prefix="inevitable-icon-render-") as directory:
        tmp = Path(directory)
        sources = []
        for name, content in STUBS.items():
            path = tmp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources.extend(str(ROOT / name) for name in (
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIcons.java",
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIconRenderer.java",
            "src/main/java/gg/vape/unmap/ImageParser.java",
            "src/main/java/gg/vape/unmap/ImageParser$Format.java",
            "src/main/java/gg/vape/utils/render/ImageRenderer.java",
            "src/main/java/gg/vape/utils/render/TextureAtlas.java",
            "src/main/java/gg/vape/utils/render/TextureAtlasRegion.java",
            "tools/tests/InevitableModuleIconRenderTest.java"))
        classes = tmp / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "InevitableModuleIconRenderTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
