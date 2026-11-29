package gg.vape.utils.render;

/** Pixel coordinates for a framebuffer copy; UI coordinates use half-resolution units. */
public final class BlurCaptureGeometry {
    private BlurCaptureGeometry() {}

    public static int scaledDimension(int dimension, double uiScale) {
        return (int)(dimension * uiScale);
    }
    public static int sourceX(int uiX, double uiScale) {
        return (int)(uiX * uiScale) * 2;
    }
    public static int sourceY(int uiY, double uiScale, int regionHeight, int framebufferHeight) {
        return framebufferHeight - (int)(uiY * uiScale) * 2 - regionHeight;
    }
    public static boolean fits(int x, int y, int width, int height, int framebufferWidth, int framebufferHeight) {
        return width > 0 && height > 0 && x >= 0 && y >= 0
                && (long)x + width <= framebufferWidth && (long)y + height <= framebufferHeight;
    }
}
