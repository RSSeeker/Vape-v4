package gg.vape.ui.click.frame.impl.inevitable;

import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.component.input.SmallTextInputComponent;
import gg.vape.ui.click.frame.Frame;

/** Searches the real panel rows instead of opening another GUI. */
public final class InevitableSearchFrame extends Frame {
    private final SmallTextInputComponent input = new SmallTextInputComponent("Search modules");
    private String applied = "";

    public InevitableSearchFrame() {
        this.setDisabledOverlayColor(InevitablePanelStyle.BLACK);
        this.l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij().M(false);
        this.l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij().M("wrap");
        this.Y(new InevitablePanelHeader(this, "SEARCH"));
        this.input.setTextColor(InevitablePanelStyle.WHITE);
        this.h(this.input, new Object[0]);
        this.h(new InevitableActionRow(() -> "Clear and close", () -> false,
                () -> ClientSettings.INSTANCE.closeInevitableSearch(), null), new Object[0]);
        this.L(false, false);
        this.t(false, false);
    }

    public void focus() { this.input.requestFocus(); }
    public void reset() {
        this.input.setText("");
        this.applied = "";
    }
    @Override public void A$src$V$4ceaf0() {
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
