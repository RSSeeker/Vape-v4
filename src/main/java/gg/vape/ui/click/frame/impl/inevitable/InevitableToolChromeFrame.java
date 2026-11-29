package gg.vape.ui.click.frame.impl.inevitable;

import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.frame.Frame;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.Vape;

/** A consistent, explicit way back from each tool without altering its controller. */
public final class InevitableToolChromeFrame extends Frame {
    private final Frame tool;
    private final InevitableActionRow back;

    public InevitableToolChromeFrame(Frame tool) {
        this.tool = tool;
        this.l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij().M(false);
        this.l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij().M("wrap");
        this.L(false, false);
        this.Y(false);
        this.back = new InevitableActionRow(() -> "Back to modules", () -> false,
                () -> ClientSettings.INSTANCE.closeInevitableTool(), null);
        this.h(this.back, new Object[0]);
        this.t(true, false);
    }

    @Override public void A$src$V$4ceaf0() {
        double scale = Vape.INSTANCE.getClientSettings().getGuiScaleFactor();
        double viewportWidth = scale > 0.0 ? Minecraft.J() / (2.0 * scale) : 110.0;
        double width = Math.max(110.0, this.tool.A());
        if (Math.abs(this.back.A() - width) > 0.01) {
            this.back.setUseExplicitWidth(true);
            this.back.setExplicitWidth(width);
            this.l$src$V$1mibm4x();
        }
        this.M(Math.max(0.0, Math.min(this.tool.G$src$D$1b2f02a(), viewportWidth - width)),
                Math.max(0.0, this.tool.n() - 22.0));
    }

    @Override public String getName() { return "Inevitable.ToolNavigation"; }
    @Override public void z(boolean scrolling) {
        InevitablePanelStyle.panel(this.G$src$D$1b2f02a(), this.n(), this.A(), this.getComponentHeight());
    }
}
