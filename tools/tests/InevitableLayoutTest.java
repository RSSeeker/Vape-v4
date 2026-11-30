import gg.vape.ui.click.frame.impl.inevitable.InevitableCategory;
import gg.vape.ui.click.frame.impl.inevitable.InevitableLayout;
import gg.vape.ui.click.frame.impl.inevitable.InevitableRenderScope;
import gg.vape.ui.click.frame.impl.inevitable.InevitableSearch;
import gg.vape.utils.render.BlurCaptureGeometry;

/** Pure layout, filtering and capture geometry; not a Minecraft render test. */
public final class InevitableLayoutTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void near(double expected, double actual, String message) {
        if (Math.abs(expected - actual) > 0.0001) {
            throw new AssertionError(message + ": expected=" + expected + " actual=" + actual);
        }
    }

    public static void main(String[] args) throws Exception {
        check(InevitableCategory.values().length == 9, "nine presentation categories");
        check(InevitableLayout.PANEL_COUNT == 11 && InevitableLayout.PANEL_COLUMNS == 6
                && InevitableLayout.rows() == 2, "six-plus-five panel grid");
        int primary = 0;
        for (InevitableCategory category : InevitableCategory.values()) if (category.isPrimary()) primary++;
        check(primary == 4 && InevitableCategory.UTILITY.isPrimary() && !InevitableCategory.INVENTORY.isPrimary(),
                "the first row has four main categories plus profiles and settings");

        for (int width : new int[]{640, 800, 1280, 1920, 3840}) {
            int height = width * 9 / 16;
            for (double configured : new double[]{0.5, 0.8, 1.0, 1.2, 1.5}) {
                double fitted = InevitableLayout.fitScale(configured, width);
                check(fitted > 0 && fitted <= configured, "fit only reduces the scale");
                double viewportWidth = width / (2.0 * fitted);
                double viewportHeight = height / (2.0 * fitted);
                double searchX = InevitableLayout.searchX(viewportWidth);
                double searchY = InevitableLayout.searchY(viewportHeight);
                check(searchX >= 0.0 && searchX + InevitableLayout.SEARCH_WIDTH <= viewportWidth,
                        "search bar fits horizontally");
                check(searchY >= 0.0 && searchY + InevitableLayout.SEARCH_HEIGHT <= viewportHeight,
                        "search bar fits vertically");
                check(searchY + InevitableLayout.SEARCH_HEIGHT <= InevitableLayout.panelY(viewportHeight, 0),
                        "default search does not cover the first row of panels");
                check(searchX >= 12.0 + 79.74, "search does not cover the wordmark");
                for (int i = 0; i < InevitableLayout.PANEL_COUNT; i++) {
                    double x = InevitableLayout.panelX(viewportWidth, i);
                    double y = InevitableLayout.panelY(viewportHeight, i);
                    check(x >= 0 && x + InevitableLayout.PANEL_WIDTH <= viewportWidth + 0.0001,
                            "all default panels fit horizontally");
                    check(y >= 0 && y + 22.0 <= viewportHeight + 0.0001,
                            "each header is reachable");
                    check(y + InevitableLayout.maxPanelHeight(viewportHeight, y) <= viewportHeight + 0.0001,
                            "panel viewport fits vertically");
                    if (i % InevitableLayout.PANEL_COLUMNS > 0) {
                        near(InevitableLayout.PANEL_WIDTH + InevitableLayout.GAP,
                                x - InevitableLayout.panelX(viewportWidth, i - 1), "same-row panel separation");
                    }
                }
                double firstY = InevitableLayout.panelY(viewportHeight, 0);
                double nextY = InevitableLayout.panelY(viewportHeight, InevitableLayout.PANEL_COLUMNS);
                check(firstY + InevitableLayout.maxPanelHeight(viewportHeight, firstY)
                        + InevitableLayout.GAP <= nextY + 0.0001, "grid rows do not overlap");
                check(InevitableLayout.panelX(viewportWidth, 6) > InevitableLayout.panelX(viewportWidth, 0),
                        "shorter second row is centered");
            }
        }
        near(638.0, InevitableLayout.searchX(800), "search anchors to the right margin");
        near(0.0, InevitableLayout.searchX(100), "narrow search x is clamped");
        near(5.0, InevitableLayout.searchY(300), "search top margin");
        near(3.0, InevitableLayout.searchY(25), "short viewport clamps the search vertically");
        near(0.0, InevitableLayout.searchY(10), "very short viewport cannot produce a negative position");
        near(0.0, InevitableLayout.clampX(-10, 800), "left clamp");
        near(690.0, InevitableLayout.clampX(999, 800), "right clamp");
        near(0.0, InevitableLayout.clampY(-10, 300), "top clamp");
        near(278.0, InevitableLayout.clampY(500, 300), "header remains visible");
        near(111.0, InevitableLayout.overlayX(0, 110, 100, 800), "overlay prefers right");
        near(599.0, InevitableLayout.overlayX(700, 100, 100, 800), "overlay flips left");
        near(0.0, InevitableLayout.overlayX(0, 110, 900, 800), "oversize overlay clamps");
        near(230.0, InevitableLayout.overlayY(250, 70, 300), "overlay bottom clamp");
        near(0.0, InevitableLayout.overlayY(-10, 70, 300), "overlay top clamp");
        boolean badIndex = false;
        try { InevitableLayout.panelX(800, 11); } catch (IllegalArgumentException expected) { badIndex = true; }
        check(badIndex, "invalid panel index rejected");

        check(InevitableCategory.forModule("Combat", "Reach") == InevitableCategory.COMBAT, "combat");
        check(InevitableCategory.forModule("World", "Safe Walk") == InevitableCategory.MOVEMENT, "movement override");
        check(InevitableCategory.forModule("World", "X-ray") == InevitableCategory.VISUAL, "visual override");
        check(InevitableCategory.forModule("Inventory", "AutoHotbar") == InevitableCategory.INVENTORY, "inventory retained");
        check(InevitableCategory.forModule("Utility", "A") == InevitableCategory.UTILITY, "utility retained");
        check(InevitableCategory.forModule("World", "A") == InevitableCategory.WORLD, "world retained");
        check(InevitableCategory.forModule("Minigames", "A") == InevitableCategory.MINIGAMES, "minigames retained");
        check(InevitableCategory.forModule("Extension", "Fly") == InevitableCategory.EXTENSIONS, "scripts remain extensions");
        check(InevitableCategory.forModule("Future", "A") == InevitableCategory.OTHER, "unknown category accessible");
        check(InevitableCategory.forModule("None", "GUI") == null, "internal module hidden");
        check(InevitableCategory.forModule("None", "Freelook") == InevitableCategory.VISUAL, "existing Freelook HUD module exposed in Visual");
        check(InevitableCategory.forModule("Extension", "Freelook") == InevitableCategory.EXTENSIONS, "a script named Freelook remains an extension");
        check(InevitableSearch.matches("  SAFE   movement ", "Safe Walk", "World MOVEMENT"), "multi-term search across name and group");
        check(InevitableSearch.matches(null, null, null), "empty query matches");
        check(!InevitableSearch.matches("combat reach", "Safe Walk", "World MOVEMENT"), "all search terms required");
        check(InevitableSearch.displayName("Search", "Render").equals("Block ESP"), "block scanner has an explicit display name");
        check(InevitableSearch.matches("block esp", "Search", "Render VISUAL"), "block ESP finds the existing Search module");
        check(InevitableSearch.matches("blockesp", "Search", "Render VISUAL"), "spaces can be omitted in a module name");
        check(InevitableSearch.matches("BLOCK-ESP", "Search", "Render VISUAL"), "punctuation and case do not prevent a match");
        check(!InevitableSearch.matches("???", "Search", "Render VISUAL"), "punctuation-only query does not match everything");
        check(InevitableSearch.matches("search", "Search", "Render VISUAL"), "old Search name remains searchable");
        check(InevitableSearch.displayName("Search", "Extension").equals("Search"), "unrelated script identity is not relabeled");

        check(BlurCaptureGeometry.scaledDimension(200, 0.75) == 150, "scaled region width");
        check(BlurCaptureGeometry.sourceX(10, 0.75) == 14, "capture uses framebuffer x pixels");
        check(BlurCaptureGeometry.sourceY(20, 0.75, 150, 900) == 720, "capture flips framebuffer y");
        check(BlurCaptureGeometry.fits(0, 0, 1600, 900, 1600, 900), "whole framebuffer fits");
        check(!BlurCaptureGeometry.fits(-1, 0, 1, 1, 1600, 900), "negative source rejected");
        check(!BlurCaptureGeometry.fits(Integer.MAX_VALUE, 0, 99, 1, Integer.MAX_VALUE, 900), "overflowing source rejected");
        check(!BlurCaptureGeometry.fits(0, 0, 0, 1, 1600, 900), "empty capture rejected");

        check(!InevitableRenderScope.isActive(), "scope initially disabled");
        boolean previous = InevitableRenderScope.setActive(true);
        check(!previous && InevitableRenderScope.isActive(), "scope activation");
        boolean nested = InevitableRenderScope.setActive(false);
        check(nested && !InevitableRenderScope.isActive(), "nested scope");
        InevitableRenderScope.setActive(nested);
        final boolean[] other = new boolean[1];
        Thread thread = new Thread(() -> other[0] = InevitableRenderScope.isActive());
        thread.start();
        thread.join();
        check(!other[0] && InevitableRenderScope.isActive(), "scope is thread-local");
        InevitableRenderScope.setActive(previous);
        System.out.println("Inevitable layout, filtering, scope and blur-geometry checks passed");
    }
}
