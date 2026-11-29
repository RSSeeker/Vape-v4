import gg.vape.utils.render.*;
import gg.vape.wrapper.impl.GlStateManager;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.ResourceLocation;
import gg.vape.wrapper.impl.TextureObject;
import java.awt.Color;
import java.util.Arrays;
import org.lwjgl.opengl.GL11;

/** Tests cleanup and fallback sequencing, not rendered pixels or a real driver. */
public final class EntityCaptureStateTest {
    private static RenderMatrixStack stack;
    private static RenderMatrix4f projection, view;
    private static GlScissorRect scissor;
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static void setup() {
        stack=new RenderMatrixStack(); stack.depth=4;
        projection=new RenderMatrix4f(); view=new RenderMatrix4f(); scissor=new GlScissorRect();
        BufferedGuiRenderPrimitives.matrixStack=stack; BufferedGuiRenderPrimitives.projectionMatrix=projection;
        BufferedGuiRenderPrimitives.viewMatrix=view; BufferedGuiRenderPrimitives.scissorRect=scissor;
        BufferedGuiRenderPrimitives.draws=0;
        GL11.unit=33987; GL11.bindings.clear(); GL11.bindings.put(33984,7); GL11.bindings.put(33987,19); GlStateManager.cached=7;
        GL11.draw=88; GL11.read=55; GL11.vao=11; GL11.program=12; GL11.array=13; GL11.element=14;
        GL11.viewport=new int[]{2,3,700,400}; GL11.scissor=new int[]{4,5,600,300};
        GL11.mask=new int[]{1,0,1,0}; GL11.clear=new float[]{.1f,.2f,.3f,.4f};
        GL11.enabled.clear(); GL11.enabled.add(3089); GL11.filters.clear();
        GL11.filters.put("101:10241",9987); GL11.filters.put("101:10240",9729);
        GL11.filters.put("102:10241",9986); GL11.filters.put("102:10240",9728);
        Minecraft.textures.textures.clear(); Minecraft.textures.requested.clear(); GlFramebuffer.all.clear();
        RenderBatchManager manager=RenderBatchManager.getInstance(); manager.initialStacks.clear();
        manager.buffer.fail=false; manager.buffer.draws=0; manager.buffer.clears=0;
    }
    private static void restored(String label) {
        check(BufferedGuiRenderPrimitives.matrixStack==stack && stack.depth==4, label+": caller model stack");
        check(BufferedGuiRenderPrimitives.projectionMatrix==projection && BufferedGuiRenderPrimitives.viewMatrix==view
                && BufferedGuiRenderPrimitives.scissorRect==scissor, label+": caller matrices and scissor");
        check(GL11.draw==88 && GL11.read==55 && GL11.unit==33987
                && GL11.bindings.get(33984)==7 && GL11.bindings.get(33987)==19, label+": framebuffer and texture units");
        check(GL11.vao==11 && GL11.program==12 && GL11.array==13 && GL11.element==14, label+": shader and buffers");
        check(Arrays.equals(GL11.viewport,new int[]{2,3,700,400}) && Arrays.equals(GL11.scissor,new int[]{4,5,600,300})
                && Arrays.equals(GL11.mask,new int[]{1,0,1,0}) && Arrays.equals(GL11.clear,new float[]{.1f,.2f,.3f,.4f})
                && GL11.glIsEnabled(3089), label+": viewport and raster state");
        check(GL11.filters.get("101:10241")==9987 && GL11.filters.get("101:10240")==9729
                && GL11.filters.get("102:10241")==9986 && GL11.filters.get("102:10240")==9728, label+": skin texture filters");
    }
    private static void expectVisible(Post117EntityModelFramebufferRenderer renderer, boolean expected) {
        int before=BufferedGuiRenderPrimitives.draws;
        renderer.render(0,0,16,16,Color.WHITE,0);
        check(BufferedGuiRenderPrimitives.draws-before==(expected?1:0),"capture visibility");
    }
    public static void main(String[] args) {
        setup();
        Minecraft.textures.textures.put("skin",new TextureObject(101));
        Post117EntityModelFramebufferRenderer renderer=new Post117EntityModelFramebufferRenderer();
        renderer.captureTexture(new ResourceLocation("skin"));
        check(GlFramebuffer.all.size()==1 && !GlFramebuffer.all.get(0).deleted,"success retains framebuffer");
        check(RenderBatchManager.getInstance().buffer.draws==1 && RenderBatchManager.getInstance().buffer.clears==1,"quad drawn and staging cleared");
        check(Minecraft.textures.requested.equals(Arrays.asList("skin")),"no fallback for success");
        restored("success"); expectVisible(renderer,true);
        renderer.dispose(); check(GlFramebuffer.all.get(0).deleted,"success disposed");
        renderer.dispose();

        setup();
        Minecraft.textures.textures.put("default",new TextureObject(102));
        renderer=new Post117EntityModelFramebufferRenderer();
        renderer.captureTexture(new ResourceLocation("missing"));
        check(Minecraft.textures.requested.equals(Arrays.asList("missing","default")),"missing texture triggers default once");
        check(GlFramebuffer.all.size()==2 && GlFramebuffer.all.get(0).deleted && !GlFramebuffer.all.get(1).deleted,"empty framebuffer deleted before fallback");
        check(RenderBatchManager.getInstance().initialStacks.equals(Arrays.asList(stack,stack)),"fallback starts from restored caller stack");
        restored("fallback"); expectVisible(renderer,true); renderer.dispose();

        setup();
        renderer=new Post117EntityModelFramebufferRenderer();
        renderer.captureTexture(new ResourceLocation("missing"));
        check(GlFramebuffer.all.size()==2 && GlFramebuffer.all.get(0).deleted && GlFramebuffer.all.get(1).deleted,"both missing captures discarded");
        restored("missing fallback"); expectVisible(renderer,false); renderer.dispose();

        setup();
        Minecraft.textures.textures.put("skin",new TextureObject(101)); Minecraft.textures.textures.put("default",new TextureObject(102));
        RenderBatchManager.getInstance().buffer.fail=true;
        renderer=new Post117EntityModelFramebufferRenderer();
        renderer.captureTexture(new ResourceLocation("skin"));
        check(GlFramebuffer.all.size()==2 && GlFramebuffer.all.get(0).deleted && GlFramebuffer.all.get(1).deleted,"draw failures discard both captures");
        check(RenderBatchManager.getInstance().buffer.clears==2,"draw failures clear staged buffers");
        restored("draw failure"); expectVisible(renderer,false); renderer.dispose();

        setup();
        Minecraft.textures.textures.put("skin",new TextureObject(101));
        renderer=new Post117EntityModelFramebufferRenderer();
        renderer.captureTexture(new ResourceLocation("skin"));
        renderer.captureTexture(new ResourceLocation("missing"));
        check(!GlFramebuffer.all.get(0).deleted && GlFramebuffer.all.get(1).deleted && GlFramebuffer.all.get(2).deleted,"failed recapture keeps prior texture");
        restored("failed recapture"); expectVisible(renderer,true);
        renderer.captureTexture(new ResourceLocation("skin"));
        check(GlFramebuffer.all.get(0).deleted && !GlFramebuffer.all.get(3).deleted,"successful recapture replaces and disposes prior texture");
        restored("successful recapture"); renderer.dispose();
        System.out.println("Entity capture fallback and GL-state checks passed (fake GL and game doubles)");
    }
}
