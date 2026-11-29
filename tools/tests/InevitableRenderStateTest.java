import gg.vape.Vape;
import gg.vape.utils.render.*;
import gg.vape.wrapper.impl.Minecraft;
import java.util.Arrays;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Deterministic fake-GL state checks; not a graphics-driver or Minecraft test. */
public final class InevitableRenderStateTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void initialBindings() {
        GL13.glActiveTexture(33984); GL11.glBindTexture(3553, 7);
        GL13.glActiveTexture(33987); GL11.glBindTexture(3553, 19);
        GL11.read = 55; GL11.draw = 88;
    }
    private static void unchangedBindings(String name) {
        check(GL11.unit == 33987 && GL11.bindings.get(33984) == 7 && GL11.bindings.get(33987) == 19,
                name + ": texture unit/bindings restored");
        check(GL11.read == 55 && GL11.draw == 88, name + ": framebuffer bindings restored");
    }
    public static void main(String[] args) {
        initialBindings();
        Vape.INSTANCE.settings.scale = 1.5;
        BlurRegionRenderer blur = new BlurRegionRenderer(0, 0);
        RenderBatchManager manager = RenderBatchManager.getInstance();
        blur.setDimensions(100, 60);
        blur.renderBlur(10, 20, 8, 0);
        blur.setDimensions(200, 100);
        blur.renderBlur(10, 20, 8, 0);
        check(manager.batches.size() == 4 && OpenGlBackendHolder.backend.depth == 0,
                "two ordered blur passes per region, balanced matrices");
        check(manager.batches.get(0).direction == 0 && manager.batches.get(1).direction == 1
                && manager.batches.get(2).direction == 0 && manager.batches.get(3).direction == 1,
                "horizontal then vertical for each request");
        check(manager.batches.get(0).x == 15 && manager.batches.get(0).y == 30
                && manager.batches.get(0).w == 75 && manager.batches.get(0).h == 45,
                "render coordinates and captured dimensions are scaled consistently");
        unchangedBindings("queue");
        for (RenderBatchBuilder pass : manager.batches) {
            pass.callback.get();
            unchangedBindings("deferred copy");
        }
        check(GL11.allocations.equals(Arrays.asList("150x90", "300x150")),
                "each queued region allocates for its own captured size");
        check(GL11.copies.equals(Arrays.asList(
                "30,750,150,90,fbo=88,texture=100", "30,750,150,90,fbo=88,texture=100",
                "30,690,300,150,fbo=88,texture=100", "30,690,300,150,fbo=88,texture=100")),
                "both passes copy the draw framebuffer using each request's bounds");
        GL11.failCopy = true;
        try { manager.batches.get(0).callback.get(); throw new AssertionError("copy exception missing"); }
        catch (IllegalStateException expected) { check("copy".equals(expected.getMessage()), "copy error propagated"); }
        finally { GL11.failCopy = false; }
        unchangedBindings("failed copy");
        int count = manager.batches.size();
        blur.setFramebufferDimensions(2000, 100);
        blur.renderBlur(0, 0, 8, 0);
        check(manager.batches.size() == count, "out-of-bounds capture skipped");
        blur.setFramebufferDimensions(100, 100);
        RenderBatchManager.failQueue = true;
        try { blur.renderBlur(0, 0, 8, 0); throw new AssertionError("queue exception missing"); }
        catch (IllegalStateException expected) { check("queue".equals(expected.getMessage()), "queue error propagated"); }
        finally { RenderBatchManager.failQueue = false; }
        check(OpenGlBackendHolder.backend.depth == 0, "matrix balanced on queue error");
        unchangedBindings("failed queue");

        GuiRenderPrimitives.buffered = false;
        blur.renderBlur(0, 0, 8, 0);
        check(GuiRenderPrimitives.passes == 2 && OpenGlBackendHolder.backend.depth == 0,
                "legacy path renders both passes and balances matrix");
        unchangedBindings("legacy passes");

        // The actual batch buffer must temporarily bind unit zero without
        // changing the caller's active unit or relying on Minecraft's cache.
        RenderBatchBuffer buffer = new RenderBatchBuffer(new RenderBatchShaderProgram(), 4, new VertexAttributeType());
        RenderBatchBuilder builder = new RenderBatchBuilder().setTexture(new GlImageTexture(44));
        buffer.stageBatch(new RenderBatch(builder));
        buffer.draw();
        check(GL11.drawUnit == 33984 && GL11.drawTexture == 44, "batch samples its texture from unit zero");
        check(GlTextureUnitState.saved == 1 && GlTextureUnitState.restored == 1, "sampler restored");
        unchangedBindings("batch draw");
        buffer.stageBatch(new RenderBatch(builder));
        GL11.failDraw = true;
        try { buffer.draw(); throw new AssertionError("draw exception missing"); }
        catch (IllegalStateException expected) { check("draw".equals(expected.getMessage()), "draw error propagated"); }
        finally { GL11.failDraw = false; }
        check(GlTextureUnitState.saved == 2 && GlTextureUnitState.restored == 2, "sampler restored on draw error");
        unchangedBindings("failed batch draw");
        buffer.stageBatch(new RenderBatch(builder));
        buffer.draw();
        unchangedBindings("reused batch after error");
        Minecraft.settings.enabled = false;
        count = manager.batches.size();
        GuiRenderPrimitives.buffered = true;
        blur.renderBlur(0, 0, 8, 0);
        check(manager.batches.size() == count, "disabled shaders skip blur");
        System.out.println("Blur sequencing and render-state checks passed (fake GL; no pixels or Minecraft)");
    }
}
