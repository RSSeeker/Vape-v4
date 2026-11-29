package gg.vape.utils.render;

import java.awt.Color;

/** Multiplies an overlay's existing alpha without changing its configured color. */
public final class OverlayOpacity {
    private OverlayOpacity() {}

    public static double fraction(double percent) {
        if (Double.isNaN(percent)) return 1.0;
        return Math.max(0.0, Math.min(100.0, percent)) / 100.0;
    }

    public static int alpha(int baseAlpha, double percent) {
        int bounded = Math.max(0, Math.min(255, baseAlpha));
        return (int)Math.round(bounded * fraction(percent));
    }

    public static Color scale(Color color, double percent) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha(color.getAlpha(), percent));
    }

    /** Some Minecraft/font renderers interpret alpha 0..3 as opaque RGB. */
    public static int textColor(Color color, double percent) {
        int alpha = alpha(color.getAlpha(), percent);
        if (alpha == 0) return 0;
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(4, alpha)).getRGB();
    }
}
