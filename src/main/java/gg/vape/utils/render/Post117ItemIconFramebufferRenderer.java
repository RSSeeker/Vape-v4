package gg.vape.utils.render;

import gg.vape.Vape;
import gg.vape.utils.render.BufferedGuiRenderPrimitives;
import gg.vape.utils.render.GlFramebuffer;
import gg.vape.utils.render.GlImageTexture;
import gg.vape.utils.render.GlScissorRect;
import gg.vape.utils.render.ItemIconRenderBackend;
import gg.vape.utils.render.ItemStackRenderUtils;
import gg.vape.utils.render.OpenGlBackendHolder;
import gg.vape.utils.render.Post117RenderPhaseCompat;
import gg.vape.utils.render.RenderBatchBuilder;
import gg.vape.utils.render.RenderBatchManager;
import gg.vape.utils.render.RenderMatrix4f;
import gg.vape.utils.render.VertexCoordinateMode;
import gg.vape.wrapper.Wrapper;
import gg.vape.wrapper.impl.BlockStateContainerBridge;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.GlStateManager;
import gg.vape.wrapper.impl.ItemStack;
import gg.vape.wrapper.impl.MainWindow;
import gg.vape.wrapper.impl.Matrix4fHandle;
import gg.vape.wrapper.impl.MatrixStack;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RenderBufferBridge;
import gg.vape.wrapper.impl.RenderItem;
import gg.vape.wrapper.impl.RenderItemTextBridge;
import gg.vape.wrapper.impl.StringTextComponent;
import java.awt.Color;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.List;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

public class Post117ItemIconFramebufferRenderer
implements ItemIconRenderBackend {
    GlFramebuffer framebuffer;

    @Override
    public void capture(ItemStack itemStack, float scale) {
        // A cache miss can flush while a scaled GUI is being drawn. Preserve
        // its matrix stack *before* the flush, which otherwise replaces it.
        RenderMatrixStack previousStack = BufferedGuiRenderPrimitives.matrixStack;
        RenderMatrix4f previousProjection = BufferedGuiRenderPrimitives.projectionMatrix;
        RenderMatrix4f previousView = BufferedGuiRenderPrimitives.viewMatrix;
        GlScissorRect previousScissor = BufferedGuiRenderPrimitives.scissorRect;
        WorldOverlayGlState previousRasterState = WorldOverlayGlState.capture();
        int drawFramebuffer = GL11.glGetInteger(36006);
        int readFramebuffer = GL11.glGetInteger(36010);
        int previousVertexArray = GL11.glGetInteger(34229);
        int previousProgram = GL11.glGetInteger(35725);
        int previousArrayBuffer = GL11.glGetInteger(34964);
        int previousElementBuffer = GL11.glGetInteger(34965);
        int previousUnit = GL11.glGetInteger(34016);
        GL13.glActiveTexture(33984);
        int previousTexture = GL11.glGetInteger(32873);
        GL13.glActiveTexture(previousUnit);
        boolean scissorEnabled = GL11.glIsEnabled(3089);
        IntBuffer viewport = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asIntBuffer();
        IntBuffer scissor = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asIntBuffer();
        IntBuffer colorMask = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asIntBuffer();
        java.nio.FloatBuffer clearColor = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asFloatBuffer();
        gg.vape.wrapper.impl.GL11.X(2978, viewport); // GL_VIEWPORT
        gg.vape.wrapper.impl.GL11.X(3088, scissor); // GL_SCISSOR_BOX
        gg.vape.wrapper.impl.GL11.X(3107, colorMask); // GL_COLOR_WRITEMASK
        gg.vape.wrapper.impl.GL11.G(3106, clearColor); // GL_COLOR_CLEAR_VALUE
        boolean completed = false;
        try {
            // Flush with the caller's original active unit, then isolate our
            // matrix stack even when that flush had no queued batches.
            RenderBatchManager.getInstance().flushGuiBatches(0.0f);
            BufferedGuiRenderPrimitives.matrixStack = new RenderMatrixStack();
            GL13.glActiveTexture(33984);
            completed = this.captureInternal(itemStack);
        } finally {
            try {
                if (!completed && this.framebuffer != null) {
                    try { this.framebuffer.delete(); } catch (Throwable ignored) {}
                    this.framebuffer = null;
                }
                GL30.glBindFramebuffer(36009, drawFramebuffer);
                GL30.glBindFramebuffer(36008, readFramebuffer);
                GL11.glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
                GL11.glScissor(scissor.get(0), scissor.get(1), scissor.get(2), scissor.get(3));
                GL11.glColorMask(colorMask.get(0) != 0, colorMask.get(1) != 0,
                        colorMask.get(2) != 0, colorMask.get(3) != 0);
                GL11.glClearColor(clearColor.get(0), clearColor.get(1), clearColor.get(2), clearColor.get(3));
                GL30.glBindVertexArray(previousVertexArray);
                org.lwjgl.opengl.GL20.glUseProgram(previousProgram);
                org.lwjgl.opengl.GL15.glBindBuffer(34962, previousArrayBuffer);
                org.lwjgl.opengl.GL15.glBindBuffer(34963, previousElementBuffer);
                GL13.glActiveTexture(33984);
                // Update the game's cache when available, then force the raw
                // binding in case a Minecraft renderer made an untracked bind.
                GlStateManager.bindTexture(previousTexture);
                GL11.glBindTexture(3553, previousTexture);
                GL13.glActiveTexture(previousUnit);
                if (scissorEnabled) GL11.glEnable(3089); else GL11.glDisable(3089);
            } finally {
                try {
                    previousRasterState.restore(true);
                } finally {
                    BufferedGuiRenderPrimitives.scissorRect = previousScissor;
                    BufferedGuiRenderPrimitives.projectionMatrix = previousProjection;
                    BufferedGuiRenderPrimitives.viewMatrix = previousView;
                    BufferedGuiRenderPrimitives.matrixStack = previousStack;
                }
            }
        }
    }

    private boolean captureInternal(ItemStack itemStack) {
        int iconWidth = 32;
        int iconHeight = 32;
        if (GL11.glIsEnabled(3089)) OpenGlBackendHolder.backend.disableCapability(3089);
        this.framebuffer = new GlFramebuffer(iconWidth, iconHeight, true);
        this.framebuffer.bind(true);
        GL11.glColorMask(true, true, true, true);
        GL11.glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
        GL11.glClear(16384 | 256);
        GlStateManager.enableDepth();
        GlStateManager.enableBlend();
        MatrixStack renderMatrixStack = MatrixStack.A();
        renderMatrixStack.H();
        float guiScale = Minecraft.p().k(Minecraft.gameSettings().T(), false);
        float inverseGuiScale = 1.0f / guiScale;
        renderMatrixStack.S(inverseGuiScale, inverseGuiScale, inverseGuiScale);
        renderMatrixStack.S((float)Minecraft.J() / 32.0f, (float)Minecraft.h() / 32.0f, 0.0f);
        OpenGlBackendHolder.backend.pushMatrix();
        try {
            if (ForgeVersion.MC_1_20_6.d()) {
                RenderItemTextBridge itemRenderState = ForgeVersion.MC_1_21_6.d()
                        ? RenderItemTextBridge.l(Matrix4fHandle.b(16))
                        : RenderItemTextBridge.t(renderMatrixStack);
                if (ForgeVersion.MC_1_21_6.d()) itemRenderState.S().reset();
                ItemStackRenderUtils.renderItemOverlay(itemRenderState, itemStack, 0, -100);
                if (ForgeVersion.MC_1_21_10.d()) {
                    List<String> fogEntries = itemRenderState.S().getFogMode().getItemStates();
                    if (fogEntries == null || fogEntries.isEmpty()) return false;
                    StringTextComponent renderTargetName = new StringTextComponent(fogEntries.get(fogEntries.size() - 1));
                    RenderBufferBridge renderBuffer = Minecraft.m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf().V();
                    renderBuffer.j();
                    Post117RenderPhaseCompat.applyRenderPhaseCompat();
                    Object renderTarget;
                    int renderTargetTextureId;
                    if (ForgeVersion.MC_26_1.d()) {
                        Wrapper renderTargetHandle = renderBuffer.P();
                        renderTarget = renderTargetHandle.isNull() ? null : ((BlockStateContainerBridge)renderTargetHandle)
                                .getOrUpdate(renderTargetName.getItemStackRenderState());
                        renderTargetTextureId = renderTargetHandle.isNull() ? -1 : ((BlockStateContainerBridge)renderTargetHandle).getTextureId();
                    } else {
                        renderTarget = renderBuffer.p().get(renderTargetName.getItemStackRenderState().getModelIdentity());
                        renderTargetTextureId = renderBuffer.F().isNull() ? -1 : renderBuffer.F().getId();
                    }
                    if (renderTarget == null || renderTargetTextureId == -1) return false;
                    MainWindow renderTargetHandle = new MainWindow(renderTarget);
                    float minU = renderTargetHandle.q();
                    float minV = renderTargetHandle.r();
                    float maxU, maxV;
                    if (ForgeVersion.MC_26_1.d()) {
                        maxU = renderTargetHandle.i();
                        maxV = renderTargetHandle.A();
                    } else {
                        int pixelOffset = 16 * Minecraft.p().P();
                        int renderTargetSize = renderBuffer.L(pixelOffset);
                        maxU = minU + (float)pixelOffset / (float)renderTargetSize;
                        maxV = minV + (float)(-pixelOffset) / (float)renderTargetSize;
                    }
                    this.framebuffer.bind(true);
                    BufferedGuiRenderPrimitives.scissorRect = null;
                    BufferedGuiRenderPrimitives.projectionMatrix = new RenderMatrix4f().setIdentity()
                            .setOrthographic(0.0f, iconWidth, iconHeight, 0.0f, -21000.0f, 21000.0f);
                    BufferedGuiRenderPrimitives.viewMatrix = new RenderMatrix4f().setIdentity();
                    RenderBatchBuilder batchBuilder = new RenderBatchBuilder().setTexture(new GlImageTexture(renderTargetTextureId))
                            .addTexturedRect(0.0f, 0.0f, iconWidth, iconHeight, iconWidth, iconHeight, minU, minV, maxU, maxV, Color.WHITE);
                    RenderBatchManager batchManager = RenderBatchManager.getInstance();
                    batchManager.queueGuiBatch(batchBuilder);
                    batchManager.setFramebufferOverride(this.framebuffer.framebufferId);
                    try {
                        batchManager.flushGuiBatches(0.0f, false);
                    } finally {
                        batchManager.restoreFramebufferOverride();
                    }
                }
            } else {
                // Mappings on older versions can be incomplete. Do not retain
                // a blank framebuffer when Minecraft's item renderer fails.
                try {
                    RenderItem renderItem = Minecraft.v();
                    renderItem.a(itemStack, 0, 0, renderMatrixStack);
                } catch (Throwable throwable) {
                    Vape.logThrowable(throwable);
                    return false;
                }
            }
            return true;
        } finally {
            OpenGlBackendHolder.backend.popMatrix();
        }
    }

    @Override
    public void renderQueued(float x, float y, int width, int height, float opacity, boolean worldSpace) {
        // A capture can legitimately leave framebuffer null/empty (mapping failure, or an
        // early return). Guard so the HUD call site never NPEs on colorTextureId every frame
        // (the per-frame lag source).
        if (this.framebuffer == null || this.framebuffer.colorTextureId <= 0) {
            return;
        }
        RenderBatchBuilder batchBuilder = new RenderBatchBuilder(VertexCoordinateMode.DEFAULT, worldSpace).setTexture(new GlImageTexture(this.framebuffer.colorTextureId)).addTexturedRect(x, y, width, height, 64.0f, 64.0f, 0.0f, 1.0f, 1.0f, 0.0f, new Color(1.0f, 1.0f, 1.0f, opacity));
        if (worldSpace) {
            RenderBatchManager.getInstance().queueWorldBatch(batchBuilder);
        } else {
            RenderBatchManager.getInstance().queueGuiBatch(batchBuilder);
        }
    }

    @Override
    public void render(float x, float y, int width, int height, float opacity) {
        this.renderQueued(x, y, width, height, opacity, false);
    }


    @Override
    public void dispose() {
        if (this.framebuffer != null) this.framebuffer.delete();
        this.framebuffer = null;
    }
}
