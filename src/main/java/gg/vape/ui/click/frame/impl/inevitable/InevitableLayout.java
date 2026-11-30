package gg.vape.ui.click.frame.impl.inevitable;

/** Coordinate calculations shared by rendering, input scaling and panel placement. */
public final class InevitableLayout {
    public static final int PANEL_COUNT = InevitableCategory.values().length + 2;
    public static final int PANEL_COLUMNS = 6;
    public static final double PANEL_WIDTH = 110.0;
    public static final double GAP = 8.0;
    public static final double MARGIN = 12.0;
    public static final double SEARCH_WIDTH = 150.0;
    public static final double SEARCH_HEIGHT = 22.0;
    public static final double SEARCH_TOP = 5.0;

    private InevitableLayout() {}

    private static double rowWidth(int count) {
        return count * PANEL_WIDTH + Math.max(0, count - 1) * GAP;
    }
    public static double contentWidth() { return rowWidth(Math.min(PANEL_COLUMNS, PANEL_COUNT)); }

    /** Default position of the compact search bar above the panel grid. */
    public static double searchX(double viewportWidth) {
        return Math.max(0.0, viewportWidth - SEARCH_WIDTH - MARGIN);
    }
    public static double searchY(double viewportHeight) {
        return Math.max(0.0, Math.min(SEARCH_TOP, viewportHeight - SEARCH_HEIGHT));
    }

    /** Minecraft's UI coordinates are half the framebuffer size. */
    public static double fitScale(double configuredScale, int framebufferWidth) {
        if (configuredScale <= 0.0 || framebufferWidth <= 0) return configuredScale;
        return Math.min(configuredScale, framebufferWidth / (2.0 * (contentWidth() + 2.0 * MARGIN)));
    }

    public static int rows() { return (PANEL_COUNT + PANEL_COLUMNS - 1) / PANEL_COLUMNS; }
    public static double panelX(double viewportWidth, int index) {
        if (index < 0 || index >= PANEL_COUNT) throw new IllegalArgumentException("panel index");
        int row = index / PANEL_COLUMNS;
        int count = Math.min(PANEL_COLUMNS, PANEL_COUNT - row * PANEL_COLUMNS);
        return Math.max(0.0, (viewportWidth - rowWidth(count)) / 2.0)
                + (index % PANEL_COLUMNS) * (PANEL_WIDTH + GAP);
    }
    private static double gridTop(double viewportHeight) {
        // Leave room for the wordmark while keeping headers reachable on very short screens.
        return Math.max(0.0, Math.min(40.0, viewportHeight - rows() * 22.0 - (rows() - 1) * GAP - MARGIN));
    }
    public static double rowHeight(double viewportHeight) {
        return Math.max(22.0, (viewportHeight - gridTop(viewportHeight) - MARGIN - (rows() - 1) * GAP) / rows());
    }
    public static double panelY(double viewportHeight, int index) {
        if (index < 0 || index >= PANEL_COUNT) throw new IllegalArgumentException("panel index");
        return clampY(gridTop(viewportHeight) + (index / PANEL_COLUMNS) * (rowHeight(viewportHeight) + GAP), viewportHeight);
    }
    /** Compatibility helper for callers positioning a single panel. */
    public static double panelY(double viewportHeight) { return panelY(viewportHeight, 0); }

    public static double maxPanelHeight(double viewportHeight, double panelY) {
        return Math.max(22.0, Math.min(rowHeight(viewportHeight), viewportHeight - panelY - MARGIN));
    }
    public static double clampX(double x, double viewportWidth) {
        return Math.max(0.0, Math.min(x, Math.max(0.0, viewportWidth - PANEL_WIDTH)));
    }
    public static double clampY(double y, double viewportHeight) {
        return Math.max(0.0, Math.min(y, Math.max(0.0, viewportHeight - 22.0)));
    }

    /** Prefer the right of a panel, flip left at the viewport edge, then clamp. */
    public static double overlayX(double ownerX, double ownerWidth, double overlayWidth, double viewportWidth) {
        double right = ownerX + ownerWidth + 1.0;
        if (right + overlayWidth <= viewportWidth) return Math.max(0.0, right);
        double left = ownerX - overlayWidth - 1.0;
        if (left >= 0.0) return left;
        return Math.max(0.0, Math.min(right, Math.max(0.0, viewportWidth - overlayWidth)));
    }
    public static double overlayY(double preferredY, double overlayHeight, double viewportHeight) {
        return Math.max(0.0, Math.min(preferredY, Math.max(0.0, viewportHeight - overlayHeight)));
    }
}
