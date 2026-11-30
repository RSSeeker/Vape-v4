package gg.vape.utils.render;

import gg.vape.ui.click.MousePosition;
import java.awt.Color;

/** Records clip nesting; it does not implement or validate actual OpenGL scissoring. */
public class RenderUtils {
    public static int depth, maximumDepth, clipsStarted, clipsEnded;
    public static MousePosition mouse = new MousePosition(-100, -100);
    public static MousePosition h() { return mouse; }
    public static void m(double x, double y, double width, double height) {
        depth++;
        maximumDepth = Math.max(maximumDepth, depth);
        clipsStarted++;
    }
    public static void T() {
        if (depth <= 0) throw new AssertionError("unbalanced clip restoration");
        depth--;
        clipsEnded++;
    }
    public static void w(Color color) {}
}
