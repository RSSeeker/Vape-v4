package gg.vape.utils.render;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** Record calls made by real UI classes without opening an OpenGL context. */
public class GuiRenderPrimitives {
    public static final class Shape {
        public final String kind;
        public final double x, y, width, height;
        public final Color color;
        Shape(String kind, double x, double y, double width, double height, Color color) {
            this.kind = kind; this.x = x; this.y = y; this.width = width; this.height = height; this.color = color;
        }
    }
    public static final List<Shape> shapes = new ArrayList<Shape>();
    public static void clear() { shapes.clear(); }
    public static boolean V() { return false; }
    public static boolean d() { return false; }
    private static void add(String kind, double x, double y, double w, double h, Color c) { shapes.add(new Shape(kind, x, y, w, h, c)); }
    public static void B(double x, double y, double w, double h, Color c, float radius) { add("rounded", x, y, w, h, c); }
    public static void C(double x, double y, double w, double h, Color c) { add("rectangle", x, y, w, h, c); }
    public static void P(double x, double y, double w, double h, Color c, float radius, float border, float alpha) { add("border", x, y, w, h, c); }
    public static void p(double x, double y, double w, double h, Color c, boolean header, float radius, float border, float spread, Color shadow, int opacity) { add("shadow", x, y, w, h, c); }
    public static void q(double x, double y, double w, double h, float border, Color c, Color outline) { add("outlined", x, y, w, h, c); }
    public static void d(double x, double y, double w, double h, Color c) { add("fill", x, y, w, h, c); }
    public static void e(double x, double y, double w, double h, Color c, boolean header, float radius, float border) { add("legacy-control", x, y, w, h, c); }
    public static void j(double x, double y, double w, double h, Color c) { add("legacy-track", x, y, w, h, c); }
    public static void V(float x, float y, double size, float border, Color c) { add("legacy-knob", x, y, size, size, c); }
    public static void Y(float x, float y, float size, float border, Color c, double offset, Color background) { add("legacy-handle", x, y, size, size, c); }
    public static void F(String resource, double x, double y, double w, double h, Color c) { add("image:" + resource, x, y, w, h, c); }
    public static void u(double x, double y, double x2, double y2, float width, Color c) { add("line", x, y, x2, y2, c); }
}
