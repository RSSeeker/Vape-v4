package gg.vape.utils.render;

import gg.vape.Vape;
import gg.vape.utils.render.GlImageTexture;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.OpenGlBackendHolder;
import gg.vape.utils.render.RenderBatchBuilder;
import gg.vape.utils.render.RenderBatchManager;
import gg.vape.wrapper.impl.Minecraft;
import java.nio.ByteBuffer;
import java.util.function.Supplier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

public class BlurRegionRenderer {
    private int textureId = -1;
    private int regionWidth;
    private boolean textureInitialized = false;
    private static boolean legacyGlobalFlag;
    private int regionHeight;

    public BlurRegionRenderer(int width, int height) {
        this.regionWidth = width;
        this.regionHeight = height;
    }

    private Void copyPassSource(int texture, int sourceX, int sourceY, int width, int height) {
        // Deferred callbacks may run with a different texture unit active.
        // Copy on unit zero and restore both the raw binding and active unit.
        int previousUnit = GL11.glGetInteger(34016); // GL_ACTIVE_TEXTURE
        GL13.glActiveTexture(33984); // GL_TEXTURE0
        int previousTexture = GL11.glGetInteger(32873); // GL_TEXTURE_BINDING_2D
        int previousReadFramebuffer = GL11.glGetInteger(36010); // GL_READ_FRAMEBUFFER_BINDING
        int drawFramebuffer = GL11.glGetInteger(36006); // GL_DRAW_FRAMEBUFFER_BINDING
        try {
            // Copy what this batch is drawing to, even if another caller left
            // a different framebuffer bound for reading.
            GL30.glBindFramebuffer(36008, drawFramebuffer); // GL_READ_FRAMEBUFFER
            // The same renderer can be resized again before queued passes run.
            // Allocate for this pass's captured size, not the latest request.
            if (!this.textureInitialized || this.allocatedWidth != width || this.allocatedHeight != height) {
                this.initializeTexture(width, height);
            } else {
                GL11.glBindTexture(3553, texture);
            }
            GL11.glCopyTexSubImage2D(3553, 0, 0, 0, sourceX, sourceY, width, height);
        } finally {
            GL30.glBindFramebuffer(36008, previousReadFramebuffer);
            GL11.glBindTexture(3553, previousTexture);
            GL13.glActiveTexture(previousUnit);
        }
        return null;
    }

    public void setDimensions(int width, int height) {
        double uiScale = Vape.INSTANCE.getClientSettings().getGuiScaleFactor();
        this.setFramebufferDimensions(BlurCaptureGeometry.scaledDimension(width, uiScale),
                BlurCaptureGeometry.scaledDimension(height, uiScale));
    }

    /** Full-screen callers already have physical framebuffer pixels, not UI units. */
    public void setFramebufferDimensions(int width, int height) {
        if (this.regionWidth == width && this.regionHeight == height) return;
        this.regionWidth = width;
        this.regionHeight = height;
        this.textureInitialized = false;
    }

    public static boolean getLegacyGlobalFlag() {
        return legacyGlobalFlag;
    }


    public static void setLegacyGlobalFlag(boolean enabled) {
        legacyGlobalFlag = enabled;
    }

    public void renderBlur(int x, int y, float blurRadius, float inset) {
        RenderBatchBuilder blurBatch;
        Supplier<Void> drawSetupCallback;
        if (!Minecraft.gameSettings().Y$src$Z$1rxemad()) {
            return;
        }
        float captureScale = 2.0f;
        double uiScale = Vape.INSTANCE.getClientSettings().getGuiScaleFactor();
        if (!Double.isFinite(uiScale) || uiScale <= 0.0) return;
        int framebufferHeight = Minecraft.h();
        int framebufferWidth = Minecraft.J();
        int sourceX = BlurCaptureGeometry.sourceX(x, uiScale);
        int sourceY = BlurCaptureGeometry.sourceY(y, uiScale, this.regionHeight, framebufferHeight);
        x = (int)(x * uiScale);
        y = (int)(y * uiScale);
        // Never sample uninitialised texture pixels for an out-of-bounds copy.
        if (!BlurCaptureGeometry.fits(sourceX, sourceY, this.regionWidth, this.regionHeight,
                framebufferWidth, framebufferHeight)) return;
        int previousUnit = GL11.glGetInteger(34016); // GL_ACTIVE_TEXTURE
        GL13.glActiveTexture(33984); // GL_TEXTURE0, used by the blur shader
        int previousTexture = GL11.glGetInteger(32873);
        boolean pushed = false;
        try {
            boolean buffered = GuiRenderPrimitives.d();
            // Buffered copies allocate at execution time so an older queued
            // pass cannot observe a newer call's dimensions or GL state.
            if (this.textureId <= 0) this.textureId = GL11.glGenTextures();
            if (!buffered && (!this.textureInitialized || this.allocatedWidth != this.regionWidth || this.allocatedHeight != this.regionHeight)) {
                this.initializeTexture(this.regionWidth, this.regionHeight);
            }
            float renderScale = (float)(0.5 / uiScale);
            OpenGlBackendHolder.backend.pushMatrix();
            pushed = true;
            if (!buffered) {
                OpenGlBackendHolder.backend.scale(renderScale, renderScale, renderScale);
                GL11.glBindTexture(3553, this.textureId);
            }
            final int texture = this.textureId, copyWidth = this.regionWidth, copyHeight = this.regionHeight;
            if (buffered) {
                // Each pass has its own callback so the second copies the first
                // pass's output, rather than the original unblurred framebuffer.
                drawSetupCallback = () -> this.copyPassSource(texture, sourceX, sourceY, copyWidth, copyHeight);
                blurBatch = new RenderBatchBuilder().setDrawSetupCallback(drawSetupCallback).setTexture(new GlImageTexture(texture)).addBlurPass(x, y, copyWidth / 2.0f, copyHeight / 2.0f, blurRadius, inset, 1.0f, 0.0f);
                RenderBatchManager.getInstance().queueGuiBatch(blurBatch);
                drawSetupCallback = () -> this.copyPassSource(texture, sourceX, sourceY, copyWidth, copyHeight);
                blurBatch = new RenderBatchBuilder().setDrawSetupCallback(drawSetupCallback).setTexture(new GlImageTexture(texture)).addBlurPass(x, y, copyWidth / 2.0f, copyHeight / 2.0f, blurRadius, inset, 1.0f, 1.0f);
                RenderBatchManager.getInstance().queueGuiBatch(blurBatch);
            } else {
                GL11.glCopyTexSubImage2D(3553, 0, 0, 0, sourceX, sourceY, copyWidth, copyHeight);
                GuiRenderPrimitives.v(x * captureScale, y * captureScale, copyWidth, copyHeight, blurRadius, inset, 1.0f, 0);
                GL13.glActiveTexture(33984);
                GL11.glBindTexture(3553, texture);
                GL11.glCopyTexSubImage2D(3553, 0, 0, 0, sourceX, sourceY, copyWidth, copyHeight);
                GuiRenderPrimitives.v(x * captureScale, y * captureScale, copyWidth, copyHeight, blurRadius, inset, 1.0f, 1);
            }
        } finally {
            try {
                if (pushed) OpenGlBackendHolder.backend.popMatrix();
            } finally {
                // Our temporary binds are raw GL binds, so restore raw GL too;
                // Minecraft's cached texture state was never changed by us.
                GL13.glActiveTexture(33984);
                GL11.glBindTexture(3553, previousTexture);
                GL13.glActiveTexture(previousUnit);
            }
        }
    }

    public static boolean isBlurAvailable() {
        boolean ignoredLegacyFlag = BlurRegionRenderer.getLegacyGlobalFlag();
        return true;
    }

    private void initializeTexture(int width, int height) {
        if (this.textureId == -1) {
            this.textureId = GL11.glGenTextures();
        }
        GL11.glBindTexture((int)3553, (int)this.textureId);
        GL11.glTexParameteri((int)3553, (int)10241, (int)9729);
        GL11.glTexParameteri((int)3553, (int)10240, (int)9729);
        GL11.glTexParameteri((int)3553, (int)10242, (int)33071);
        GL11.glTexParameteri((int)3553, (int)10243, (int)33071);
        GL11.glTexImage2D((int)3553, (int)0, (int)6407, width, height, (int)0, (int)6407, (int)5121, (ByteBuffer)null);
        // 记录已分配尺寸：区域尺寸变化后必须重新分配，否则后续 glCopyTexSubImage2D
        // 的拷贝区域会超出纹理尺寸（GL_INVALID_VALUE），纹理内容保持未初始化的全黑。
        this.allocatedWidth = width;
        this.allocatedHeight = height;
        this.textureInitialized = true;
    }

    // 已分配的捕获纹理尺寸（见 initializeTexture 注释）。
    private int allocatedWidth;
    private int allocatedHeight;

    static {
        BlurRegionRenderer.setLegacyGlobalFlag(false);
    }
}
