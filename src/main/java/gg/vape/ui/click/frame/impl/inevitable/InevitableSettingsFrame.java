package gg.vape.ui.click.frame.impl.inevitable;

import gg.vape.Vape;
import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.frame.Frame;
import gg.vape.ui.click.frame.impl.ClientSettingsComponentFactory;
import gg.vape.ui.click.frame.impl.ThemeComponentGroupKey;
import gg.vape.ui.theme.ThemeColors;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The real client settings, presented in the Inevitable panel language. */
public final class InevitableSettingsFrame extends Frame {
    private static final double WIDTH = 200.0;

    public InevitableSettingsFrame() {
        this.setDisabledOverlayColor(InevitablePanelStyle.BLACK);
        this.l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij().M(false);
        this.l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij().M("wrap");
        InevitablePanelHeader header = new InevitablePanelHeader(this, "CLIENT SETTINGS");
        header.setUseExplicitWidth(true);
        header.setExplicitWidth(WIDTH);
        this.Y(header);
        this.L(false, true);
        this.t(false, false);

        for (GuiComponent component : ClientSettingsComponentFactory.M(ThemeColors.J,
                Vape.INSTANCE.getClientSettings(), ClientSettings.INSTANCE, true)) {
            this.addWide(component);
        }
        Map<ThemeComponentGroupKey, GuiComponent[]> groups = ClientSettingsComponentFactory.d(
                ThemeColors.J, Vape.INSTANCE.getClientSettings(), ClientSettings.INSTANCE, true);
        for (Map.Entry<ThemeComponentGroupKey, GuiComponent[]> entry : groups.entrySet()) {
            final List<GuiComponent> rows = new ArrayList<GuiComponent>();
            final boolean[] expanded = new boolean[]{false};
            final String title = entry.getKey().h();
            InevitableActionRow section = new InevitableActionRow(() -> title, () -> expanded[0], () -> {
                expanded[0] = !expanded[0];
                for (GuiComponent row : rows) {
                    if (!expanded[0]) ClientSettings.inevitableStack.closeEditorTree(row);
                    row.setVisible(expanded[0]);
                }
                this.l$src$V$1mibm4x();
            }, null);
            this.addWide(section);
            for (GuiComponent component : entry.getValue()) {
                // The old GUI-style and search-style switches no longer navigate
                // anywhere; keep their saved values but do not expose dead controls.
                if (component.getBoundValue() == Vape.INSTANCE.getPublicProfileSettings().guiStyle
                        || component.getBoundValue() == ClientSettings.INSTANCE.searchBarStyle) continue;
                component.setDisabledOverlayColor(InevitablePanelStyle.VALUE_BACKGROUND);
                component.setVisible(false);
                this.addWide(component);
                rows.add(component);
            }
        }
    }

    private void addWide(GuiComponent component) {
        component.setUseExplicitWidth(true);
        component.setExplicitWidth(WIDTH);
        this.h(component, new Object[0]);
    }

    @Override public String getName() { return "Inevitable.ClientSettings"; }
    @Override public void z(boolean scrolling) {
        InevitablePanelStyle.panel(this.G$src$D$1b2f02a(), this.n(), this.A(), scrolling ? this.K : this.getComponentHeight());
    }
}
