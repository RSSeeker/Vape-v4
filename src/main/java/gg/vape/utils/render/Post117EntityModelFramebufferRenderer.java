package gg.vape.utils.render;

import gg.vape.Vape;
import gg.vape.mapping.MappedClasses;
import gg.vape.wrapper.impl.AbstractClientPlayer;
import gg.vape.wrapper.impl.EntityLivingBase;
import gg.vape.wrapper.impl.GlStateManager;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.Render;
import gg.vape.wrapper.impl.ResourceLocation;
import gg.vape.wrapper.impl.TextureManager;
import gg.vape.wrapper.impl.TextureObject;
import java.awt.Color;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public class Post117EntityModelFramebufferRenderer implements EntityModelRenderBackend {
    private static final String CAPTURE_ERROR_PREFIX = "[CachedFace] Exception during capture: ";
    GlFramebuffer framebuffer;

    private void captureTextureInternal(ResourceLocation texture) {
        // Try the default only after the first attempt has restored the caller's
        // state and discarded its empty framebuffer. Never recurse on failure.
        if (!this.captureTextureAttempt(texture)) {
            this.captureTextureAttempt(EntityModelRenderCache.getDefaultSkinTexture());
        }
    }

    private boolean captureTextureAttempt(ResourceLocation texture) {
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
        FloatBuffer clearColor = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asFloatBuffer();
        gg.vape.wrapper.impl.GL11.X(2978, viewport);
        gg.vape.wrapper.impl.GL11.X(3088, scissor);
        gg.vape.wrapper.impl.GL11.X(3107, colorMask);
        gg.vape.wrapper.impl.GL11.G(3106, clearColor);
        GlFramebuffer candidate = null;
        try {
            RenderBatchManager batchManager = RenderBatchManager.getInstance();
            batchManager.flushGuiBatches(0.0f);
            // A nonempty flush replaces the shared stack; an empty flush leaves
            // it scaled. The offscreen quad must always capture an identity model.
            BufferedGuiRenderPrimitives.matrixStack = new RenderMatrixStack();
            BufferedGuiRenderPrimitives.scissorRect = null;
            GL13.glActiveTexture(33984);
            GL11.glDisable(3089);
            candidate = new GlFramebuffer(32, 32, true);
            candidate.bind(true);
            GL11.glColorMask(true, true, true, true);
            GlStateManager.enableBlend();
            GlStateManager.Y(770, 771);
            GL11.glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            GL11.glClear(16384 | 256);

            TextureManager textureManager = Minecraft.getTextureManager();
            TextureObject textureObject = textureManager.getTexture(texture);
            if (textureObject == null || textureObject.isNull() || textureObject.getId() <= 0) return false;

            BufferedGuiRenderPrimitives.projectionMatrix = new RenderMatrix4f().setIdentity()
                    .setOrthographic(0.0f, 32.0f, 32.0f, 0.0f, -21000.0f, 21000.0f);
            BufferedGuiRenderPrimitives.viewMatrix = new RenderMatrix4f().setIdentity();
            int textureId = textureObject.getId();
            RenderBatchBuilder builder = new RenderBatchBuilder().setTexture(new GlImageTexture(textureId))
                    .addTexturedRect(0.0f, 0.0f, 32.0f, 32.0f, 32.0f, 32.0f,
                            0.125f, 0.25f, 0.25f, 0.125f, Color.WHITE);
            GL13.glActiveTexture(33984);
            GL11.glBindTexture(3553, textureId);
            int previousMinFilter = GL11.glGetTexParameteri(3553, 10241);
            int previousMagFilter = GL11.glGetTexParameteri(3553, 10240);
            RenderBatchBuffer buffer = batchManager.getBatchBuffer();
            try {
                GL11.glTexParameteri(3553, 10241, 9728);
                GL11.glTexParameteri(3553, 10240, 9728);
                buffer.bindResources();
                buffer.stageBatch(new RenderBatch(builder));
                buffer.draw();
            } finally {
                // Filtering belongs to the source skin texture, not the FBO.
                GL13.glActiveTexture(33984);
                GL11.glBindTexture(3553, textureId);
                GL11.glTexParameteri(3553, 10241, previousMinFilter);
                GL11.glTexParameteri(3553, 10240, previousMagFilter);
                if (buffer != null) buffer.clearStagingBuffers();
            }
            if (this.framebuffer != null) this.framebuffer.delete();
            this.framebuffer = candidate;
            candidate = null;
            return true;
        } catch (Exception exception) {
            Vape.debugLog(CAPTURE_ERROR_PREFIX + exception.getMessage());
            Vape.logThrowable(exception);
            return false;
        } finally {
            try {
                if (candidate != null) {
                    try { candidate.delete(); } catch (Throwable ignored) {}
                }
                GL30.glBindFramebuffer(36009, drawFramebuffer);
                GL30.glBindFramebuffer(36008, readFramebuffer);
                GL11.glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
                GL11.glScissor(scissor.get(0), scissor.get(1), scissor.get(2), scissor.get(3));
                GL11.glColorMask(colorMask.get(0) != 0, colorMask.get(1) != 0,
                        colorMask.get(2) != 0, colorMask.get(3) != 0);
                GL11.glClearColor(clearColor.get(0), clearColor.get(1), clearColor.get(2), clearColor.get(3));
                GL30.glBindVertexArray(previousVertexArray);
                GL20.glUseProgram(previousProgram);
                GL15.glBindBuffer(34962, previousArrayBuffer);
                GL15.glBindBuffer(34963, previousElementBuffer);
                GL13.glActiveTexture(33984);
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

    @Override
    public void render(float x, float y, int width, int height, Color color, float cornerRadius) {
        if (this.framebuffer == null || this.framebuffer.colorTextureId <= 0) return;
        BufferedGuiRenderPrimitives.drawRoundedTexturedRect(x, y, width, height, cornerRadius, 1.0f,
                color, new GlImageTexture(this.framebuffer.colorTextureId));
    }

    @Override
    public void captureTexture(ResourceLocation texture) {
        this.captureTextureInternal(texture);
    }

    @Override
    public void dispose() {
        if (this.framebuffer != null) this.framebuffer.delete();
        this.framebuffer = null;
    }

    @Override
    public void captureEntity(EntityLivingBase entity) {
        ResourceLocation texture = EntityModelRenderCache.getDefaultSkinTexture();
        if (entity != null) {
            if (entity.isInstance(MappedClasses.zt)) {
                AbstractClientPlayer clientPlayer = new AbstractClientPlayer(entity);
                texture = clientPlayer.O();
            } else {
                Render entityRenderer = Minecraft.D().getEntityRenderObject(entity);
                texture = entityRenderer.getEntityTexture(entity);
            }
        }
        this.captureTextureInternal(texture);
    }
}
