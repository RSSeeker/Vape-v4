package gg.vape.ui.click.frame.impl.inevitable;

import gg.vape.Vape;
import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.component.GlyphIconComponent;
import gg.vape.ui.click.component.input.SmallTextInputComponent;
import gg.vape.ui.click.frame.Frame;
import gg.vape.ui.click.layout.ComponentLayout;
import gg.vape.wrapper.impl.Minecraft;

/** Searches the real panel rows instead of opening another GUI. */
public final class InevitableSearchFrame extends Frame {
    private static final double HANDLE_WIDTH = 16.0;
    private static final double CLOSE_WIDTH = 20.0;
    private final SmallTextInputComponent input = new SmallTextInputComponent("Search modules");
    private String applied = "";
    private int lastWidth = -1, lastHeight = -1;
    private double lastScale = -1.0;

    public InevitableSearchFrame() {
        this.setDisabledOverlayColor(InevitablePanelStyle.BLACK);
        ComponentLayout layout = this.l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij();
        // A single row keeps the default bar above the existing panel grid.
        layout.M(false);
        layout.t(false);
        layout.U(false);
        layout.u(false);
        InevitablePanelHeader handle = new InevitablePanelHeader(this, "SEARCH", true);
        handle.setUseExplicitWidth(true);
        handle.setExplicitWidth(HANDLE_WIDTH);
        this.Y(handle);
        layout.z(handle, ""); // Frame headers normally wrap; this is a drag handle in the row.
        this.input.setUseExplicitWidth(true);
        this.input.setExplicitWidth(InevitableLayout.SEARCH_WIDTH - HANDLE_WIDTH - CLOSE_WIDTH);
        this.input.setUseExplicitHeight(true);
        this.input.setExplicitHeight(InevitableLayout.SEARCH_HEIGHT);
        this.input.setTextColor(InevitablePanelStyle.WHITE);
        this.h(this.input, "");
        // Keep the close button separate from the input. If it were an input
        // child, a click while typing could remove the frame before mouse
        // dispatch takes its stack snapshot and fall through to a panel below.
        GlyphIconComponent close = new GlyphIconComponent("newclose", 7.0, 7.0,
                CLOSE_WIDTH, InevitableLayout.SEARCH_HEIGHT,
                InevitablePanelStyle.DISABLED_TEXT, InevitablePanelStyle.WHITE, null);
        close.setCenterHorizontally(true);
        close.setCenterVertically(true);
        close.setClickListener(() -> ClientSettings.INSTANCE.closeInevitableSearch());
        close.w("Clear and close");
        this.h(close, "wrap");
        this.L(false, false);
        this.t(false, false);
    }

    public void focus() { this.input.requestFocus(); }
    public void reset() {
        this.input.setText("");
        this.applied = "";
    }

    /** Restore the top-right position on opening; keep a dragged position until resize. */
    public void positionOnOpen() { this.updatePosition(true); }
    private void updatePosition(boolean force) {
        int width = Minecraft.J(), height = Minecraft.h();
        double scale = Vape.INSTANCE.getClientSettings().getGuiScaleFactor();
        if (width <= 0 || height <= 0 || scale <= 0.0) return;
        if (!force && width == this.lastWidth && height == this.lastHeight && scale == this.lastScale) return;
        this.M(InevitableLayout.searchX(width / (2.0 * scale)),
                InevitableLayout.searchY(height / (2.0 * scale)));
        this.lastWidth = width;
        this.lastHeight = height;
        this.lastScale = scale;
    }

    @Override public void A$src$V$4ceaf0() {
        this.updatePosition(false);
        String current = this.input.getText();
        if (!current.equals(this.applied)) {
            this.applied = current;
            ClientSettings.INSTANCE.setInevitableQuery(current);
        }
    }
    @Override public String getName() { return "Inevitable.Search"; }
    @Override public void z(boolean scrolling) {
        InevitablePanelStyle.panel(this.G$src$D$1b2f02a(), this.n(), this.A(), scrolling ? this.K : this.getComponentHeight());
    }
}
