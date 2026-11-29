import gg.vape.ui.click.frame.impl.inevitable.InevitableModuleIconRenderer;
import gg.vape.ui.click.frame.impl.inevitable.InevitableModuleIcons;
import gg.vape.ui.font.SmoothFontRenderer;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.GlImageTexture;
import gg.vape.utils.render.ImageRenderer;
import gg.vape.utils.render.RenderBatchBuilder;
import gg.vape.utils.render.RenderBatchManager;
import gg.vape.utils.render.RenderUtils;
import gg.vape.utils.render.TextureAtlas;
import gg.vape.utils.render.TextureAtlasRegion;
import gg.vape.utils.render.TextureAtlasRegistry;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import org.lwjgl.opengl.GL11;

/** Executes the real label/icon and image-rendering code with fake GL and texture objects. */
public final class InevitableModuleIconRenderTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static void near(double actual, double expected, String message) {
        check(Math.abs(actual - expected) < 0.0001, message + ": " + actual + " != " + expected);
    }
    public static void main(String[] args) throws Exception {
        GuiRenderPrimitives.buffered = true;
        ImageRenderer.preloadResources();
        TextureAtlas atlas = TextureAtlasRegistry.getInstance().getActiveAtlas();
        TextureAtlasRegion sheetRegion = atlas.getRegion(InevitableModuleIcons.RESOURCE);
        check(GlImageTexture.uploads == 1 && sheetRegion != null, "sprite sheet preloaded once from bundled PNG");
        BufferedImage sheet = ImageIO.read(new File("src/main/resources/resources/textures/inevitable-module-icons.png"));
        // The real atlas decoder/packer must upload visible source pixels for every tile.
        int atlasWidth = atlas.getTexture().width, atlasHeight = atlas.getTexture().height;
        for (int index = 0; index < InevitableModuleIcons.count(); index++) {
            int sx = InevitableModuleIcons.sourceX(index), sy = InevitableModuleIcons.sourceY(index);
            boolean found = false;
            for (int y = 0; y < 16 && !found; y++) for (int x = 0; x < 16 && !found; x++) {
                int argb = sheet.getRGB(sx + x, sy + y);
                if ((argb >>> 24) != 255) continue;
                int offset = ((sheetRegion.y + sy + y) * atlasWidth + sheetRegion.x + sx + x) * 4;
                byte[] pixels = GlImageTexture.uploadedPixels;
                check((pixels[offset] & 255) == (argb >>> 16 & 255) && (pixels[offset + 1] & 255) == (argb >>> 8 & 255)
                        && (pixels[offset + 2] & 255) == (argb & 255) && (pixels[offset + 3] & 255) == 255,
                        "atlas upload pixel for " + InevitableModuleIcons.iconName(index));
                found = true;
            }
            check(found, "opaque source pixel for " + InevitableModuleIcons.iconName(index));
        }
        SmoothFontRenderer font = new SmoothFontRenderer();
        Color labelColor = new Color(110, 110, 110);
        InevitableModuleIconRenderer.draw("CrystalAura", "Combat", "CrystalAura", font, labelColor, 8, 92, 10, 20);
        check(RenderBatchManager.instance.batches.size() == 1 && GlImageTexture.uploads == 1, "buffered icon queued without another upload");
        RenderBatchBuilder crystal = RenderBatchManager.instance.batches.get(0);
        int crystalIndex = InevitableModuleIcons.forModule("CrystalAura", "Combat");
        near(crystal.x, 8 + "CrystalAura".length() * 5 + 3, "icon follows measured label");
        near(crystal.y, 14.5, "icon vertically centered");
        near(crystal.w, 11, "icon width"); near(crystal.h, 11, "icon height");
        near(crystal.u0, (sheetRegion.x + InevitableModuleIcons.sourceX(crystalIndex)) / (double)atlasWidth, "atlas crystal U start");
        near(crystal.v0, (sheetRegion.y + InevitableModuleIcons.sourceY(crystalIndex)) / (double)atlasHeight, "atlas crystal V start");
        near(crystal.u1 - crystal.u0, 16.0 / atlasWidth, "atlas tile U width");
        near(crystal.v1 - crystal.v0, 16.0 / atlasHeight, "atlas tile V height");
        check(crystal.texture.textureId == 123 && Color.WHITE.equals(crystal.color), "full-color sheet is bound");
        check("parent".equals(crystal.clip) && "parent".equals(RenderUtils.clip), "icon uses restored parent scissor");
        check("CrystalAura".equals(font.lastLabel) && labelColor.equals(font.lastColor), "row label remains intact");
        near(RenderUtils.lastClipWidth, 56, "only label is scissored");

        // Long/localized labels reserve room for a complete icon before row controls.
        font.width = 500;
        InevitableModuleIconRenderer.draw("AutoMace", "Combat", "a very long label", font, Color.WHITE, 8, 65, 30, 20);
        RenderBatchBuilder clipped = RenderBatchManager.instance.batches.get(1);
        check(clipped.x + clipped.w <= 64.001 && clipped.x >= 8, "icon stays clear of the controls");
        check(RenderUtils.lastClipWidth <= clipped.x - 8, "long label cannot overlap icon");
        check("parent".equals(clipped.clip), "long label scissor does not clip the icon");
        int count = RenderBatchManager.instance.batches.size();
        ImageRenderer.drawImageRegion(Color.WHITE, 0, 0, InevitableModuleIcons.RESOURCE, 11, 11, 250, 0, 16, 16);
        ImageRenderer.drawImageRegion(Color.WHITE, 0, 0, InevitableModuleIcons.RESOURCE, 0, 11, 0, 0, 16, 16);
        check(RenderBatchManager.instance.batches.size() == count, "invalid source and destination rectangles are ignored");
        font.fail = true;
        try {
            InevitableModuleIconRenderer.draw("AimAssist", "Combat", "AimAssist", font, Color.WHITE, 8, 90, 0, 20);
            throw new AssertionError("font failure not propagated");
        } catch (IllegalStateException expected) {
            check("font".equals(expected.getMessage()), "font error propagated");
        }
        check("parent".equals(RenderUtils.clip) && RenderBatchManager.instance.batches.size() == count,
                "text scissor restored on font failure");

        // Exercise the immediate-mode path, including actual subtexture UVs.
        GuiRenderPrimitives.buffered = false;
        ImageRenderer.textureCache.clear();
        GL11.reset();
        font.fail = false;
        font.width = -1;
        InevitableModuleIconRenderer.draw("AimAssist", "Combat", "bound to", font, Color.WHITE, 8, 92, 50, 20);
        int swordIndex = InevitableModuleIcons.forModule("AimAssist", "Combat");
        check(GL11.vertices.size() == 4 && GL11.bound == 77, "legacy path binds and draws the supplied sheet");
        float[] topRight = GL11.vertices.get(0), topLeft = GL11.vertices.get(1), bottomLeft = GL11.vertices.get(2);
        near(topLeft[2], InevitableModuleIcons.sourceX(swordIndex) / 256.0, "legacy sword U start");
        near(topLeft[3], InevitableModuleIcons.sourceY(swordIndex) / 128.0, "legacy sword V start");
        near(topRight[2] - topLeft[2], 16.0 / 256.0, "legacy sword U width");
        near(bottomLeft[3] - topLeft[3], 16.0 / 128.0, "legacy sword V height");
        near(topLeft[0], 8 + "bound to".length() * 5 + 3, "status label uses module's sword");
        near(topLeft[1], 54.5, "legacy icon vertically centered");
        check(GL11.matrixDepth == 0 && !GL11.blend && !GL11.texture2d && "parent".equals(GL11.drawClip),
                "legacy matrix, capabilities and parent scissor restored");
        check("bound to".equals(font.lastLabel), "status text remains visible");
        System.out.println("Module icon row placement and buffered/legacy UV checks passed (fake GL; no live pixels)");
    }
}
