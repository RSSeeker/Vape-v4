package gg.vape.ui.click.frame.impl.inevitable;

import gg.vape.ui.click.GuiMouseEvent;
import gg.vape.ui.click.frame.Frame;
import gg.vape.ui.click.frame.FrameHeaderComponent;
import gg.vape.utils.render.GuiRenderPrimitives;

public final class InevitablePanelHeader extends FrameHeaderComponent {
    private final String title;
    private final boolean searchHandle;
    public InevitablePanelHeader(Frame frame, String title) { this(frame, title, false); }
    public InevitablePanelHeader(Frame frame, String title, boolean searchHandle) {
        super(frame);
        this.title = title;
        this.searchHandle = searchHandle;
    }
    @Override public double C() { return 22.0; }
    @Override public void I() {}
    @Override public void F() {}
    @Override public void u() {}
    @Override public void g(GuiMouseEvent event) {}
    @Override public void H() {
        if (this.searchHandle) {
            GuiRenderPrimitives.F("newsearch", this.G$src$D$1b2f02a() + this.A() / 2.0,
                    this.n() + this.L() / 2.0, 7.0, 7.0, InevitablePanelStyle.DISABLED_TEXT);
            return;
        }
        InevitablePanelStyle.header(this.title, "PROFILES".equals(this.title) ? "newprofiles" : "newsettings",
                this.G$src$D$1b2f02a(), this.n(), this.A(), this.L());
    }
}
