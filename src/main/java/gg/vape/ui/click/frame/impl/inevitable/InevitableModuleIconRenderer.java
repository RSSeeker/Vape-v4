package gg.vape.ui.click.frame.impl.inevitable;

import gg.vape.ui.font.SmoothFontRenderer;
import gg.vape.utils.render.ImageRenderer;
import gg.vape.utils.render.RenderUtils;
import java.awt.Color;

/** Draw a row label and its icon without occupying the row's control hitboxes. */
public final class InevitableModuleIconRenderer {
    private static final double ICON_SIZE = 11.0;
    private static final double ICON_GAP = 3.0;

    private InevitableModuleIconRenderer() {}

    public static void draw(String moduleName, String category, String label, SmoothFontRenderer font,
                            Color textColor, double left, double right, double y, double height) {
        double available = Math.max(0.0, right - left - 1.0);
        double iconSize = Math.min(ICON_SIZE, Math.min(Math.max(0.0, height - 4.0), available));
        double gap = Math.min(ICON_GAP, Math.max(0.0, available - iconSize));
        double labelRoom = Math.max(0.0, available - iconSize - gap);
        double visibleLabelWidth = Math.min(Math.max(0.0, font.N(label)), labelRoom);
        double iconX = left + visibleLabelWidth + gap;

        // Restrict only the text: the icon is drawn after restoring the parent
        // scissor so it stays visible even when a long/localized label is clipped.
        RenderUtils.m(left, y, visibleLabelWidth + Math.min(1.0, gap), height);
        try {
            font.d(label, left, y + height / 2.0 - font.d(label) / 2.0, textColor);
        } finally {
            RenderUtils.T();
        }
        if (iconSize <= 0.0) return;
        int icon = InevitableModuleIcons.forModule(moduleName, category);
        ImageRenderer.drawImageRegion(Color.WHITE, (float)iconX, (float)(y + (height - iconSize) / 2.0),
                InevitableModuleIcons.RESOURCE, (float)iconSize, (float)iconSize,
                InevitableModuleIcons.sourceX(icon), InevitableModuleIcons.sourceY(icon),
                InevitableModuleIcons.SPRITE_SIZE, InevitableModuleIcons.SPRITE_SIZE);
    }
}
