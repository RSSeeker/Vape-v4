import gg.vape.utils.render.*;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.GlStateManager;
import gg.vape.wrapper.impl.ItemStack;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RenderItem;
import gg.vape.wrapper.impl.RenderItemTextBridge;
import java.util.Arrays;
import org.lwjgl.opengl.GL11;

/** Fake-GL checks for the real capture cleanup; no Minecraft or pixels are exercised. */
public final class ItemCaptureStateTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static RenderMatrixStack stack;
    private static RenderMatrix4f projection, view;
    private static GlScissorRect scissor;
    private static void setup() {
        stack = new RenderMatrixStack(); stack.depth = 3;
        projection = new RenderMatrix4f(); view = new RenderMatrix4f(); scissor = new GlScissorRect();
        BufferedGuiRenderPrimitives.matrixStack = stack;
        BufferedGuiRenderPrimitives.projectionMatrix = projection;
        BufferedGuiRenderPrimitives.viewMatrix = view;
        BufferedGuiRenderPrimitives.scissorRect = scissor;
        GL11.unit=33987; GL11.bindings.put(33984,7); GL11.bindings.put(33987,19); GlStateManager.cached=7;
        GL11.draw=88; GL11.read=55; GL11.vao=11; GL11.program=12; GL11.array=13; GL11.element=14;
        GL11.viewport=new int[]{2,3,700,400}; GL11.scissor=new int[]{4,5,600,300};
        GL11.mask=new int[]{1,0,1,0}; GL11.clear=new float[]{.1f,.2f,.3f,.4f};
        GL11.enabled.clear(); GL11.enabled.add(3089);
        ForgeVersion.MC_1_20_6.value=true; ForgeVersion.MC_1_21_6.value=true;
        ForgeVersion.MC_1_21_10.value=true; ForgeVersion.MC_26_1.value=false;
        RenderItemTextBridge.state.fog.entries.clear(); Minecraft.buffer.targets.clear();
        ItemStackRenderUtils.fail=false; RenderItem.fail=false;
        RenderBatchManager manager=RenderBatchManager.getInstance(); manager.flushes=0; manager.override=0; manager.resetFirst=false; manager.failIcon=false;
    }
    private static void restored(String label) {
        check(BufferedGuiRenderPrimitives.matrixStack==stack && stack.depth==3, label+": caller stack and depth restored");
        check(BufferedGuiRenderPrimitives.projectionMatrix==projection && BufferedGuiRenderPrimitives.viewMatrix==view
                && BufferedGuiRenderPrimitives.scissorRect==scissor, label+": caller projection/view/scissor restored");
        check(GL11.draw==88 && GL11.read==55 && GL11.unit==33987
                && GL11.bindings.get(33984)==7 && GL11.bindings.get(33987)==19, label+": FBO and texture bindings restored");
        check(GL11.vao==11 && GL11.program==12 && GL11.array==13 && GL11.element==14, label+": shader and buffers restored");
        check(Arrays.equals(GL11.viewport,new int[]{2,3,700,400}) && Arrays.equals(GL11.scissor,new int[]{4,5,600,300})
                && Arrays.equals(GL11.mask,new int[]{1,0,1,0}) && Arrays.equals(GL11.clear,new float[]{.1f,.2f,.3f,.4f})
                && GL11.glIsEnabled(3089), label+": viewport/scissor/color state restored");
        check(RenderBatchManager.getInstance().override==0, label+": framebuffer override released");
    }
    public static void main(String[] args) {
        setup();
        Post117ItemIconFramebufferRenderer missing=new Post117ItemIconFramebufferRenderer();
        missing.capture(new ItemStack(),1);
        check(GlFramebuffer.last.deleted,"missing render target deletes incomplete capture");
        restored("early return");
        missing.dispose();

        setup();
        ItemStackRenderUtils.fail=true;
        Post117ItemIconFramebufferRenderer failed=new Post117ItemIconFramebufferRenderer();
        try { failed.capture(new ItemStack(),1); throw new AssertionError("overlay failure not propagated"); }
        catch (IllegalStateException expected) {check("overlay".equals(expected.getMessage()),"overlay error propagated");}
        check(GlFramebuffer.last.deleted,"failed overlay deletes incomplete capture");
        restored("overlay exception");
        failed.dispose();

        setup();
        RenderItemTextBridge.state.fog.entries.add("target"); Minecraft.buffer.targets.put("model",new Object());
        RenderBatchManager.getInstance().failIcon=true;
        Post117ItemIconFramebufferRenderer flushFailure=new Post117ItemIconFramebufferRenderer();
        try { flushFailure.capture(new ItemStack(),1); throw new AssertionError("flush failure not propagated"); }
        catch (IllegalStateException expected) {check("icon flush".equals(expected.getMessage()),"flush error propagated");}
        check(GlFramebuffer.last.deleted,"failed flush deletes incomplete capture");
        restored("flush exception");
        flushFailure.dispose();

        setup();
        ForgeVersion.MC_1_20_6.value=false; RenderItem.fail=true;
        Post117ItemIconFramebufferRenderer legacyFailure=new Post117ItemIconFramebufferRenderer();
        legacyFailure.capture(new ItemStack(),1);
        check(GlFramebuffer.last.deleted,"legacy render failure deletes incomplete capture");
        restored("legacy renderer exception");
        legacyFailure.dispose();

        setup();
        RenderItemTextBridge.state.fog.entries.add("target"); Minecraft.buffer.targets.put("model",new Object());
        Post117ItemIconFramebufferRenderer complete=new Post117ItemIconFramebufferRenderer();
        complete.capture(new ItemStack(),1);
        check(!GlFramebuffer.last.deleted && RenderBatchManager.getInstance().flushes==2,"successful capture retains its framebuffer");
        restored("successful capture with empty initial flush");
        complete.dispose();
        check(GlFramebuffer.last.deleted,"successful capture can be disposed");
        check(WorldOverlayGlState.restores==5,"raster state restored for all paths");
        System.out.println("Item capture cleanup and matrix-state checks passed (fake GL and game doubles)");
    }
}
