package gg.vape.ui.click.frame.impl.inevitable;

import com.google.gson.JsonObject;
import gg.vape.Vape;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.module.ModuleComponent;
import gg.vape.ui.click.frame.FrameHeaderComponent;
import gg.vape.ui.click.frame.impl.ModuleCategoryFrame;
import gg.vape.utils.NameComparator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

/** Presentation-only grouping of the real module objects and their editors. */
public final class InevitableModuleFrame extends ModuleCategoryFrame {
    private boolean layoutAssigned;
    private final InevitableCategory group;
    private String filter = "";
    private boolean favoritesOnly;
    // While a filter is active, temporarily open collapsed panels. A manual
    // header click updates this restore state instead of being discarded.
    private Boolean collapseAfterFilter;

    public InevitableModuleFrame(InevitableCategory group) {
        super(representative(group), false);
        this.group = group;
        this.s$src$V$1a2f6mi();
        this.setDisabledOverlayColor(InevitablePanelStyle.BLACK);
        this.L(false, true);
        this.t(true, false);
    }

    private static Category representative(InevitableCategory group) {
        switch (group) {
            case COMBAT: return Category.COMBAT;
            case MOVEMENT: return Category.WORLD;
            case VISUAL: return Category.RENDER;
            case WORLD: return Category.WORLD;
            case INVENTORY: return Category.INVENTORY;
            case UTILITY: return Category.UTILITY;
            case MINIGAMES: return Category.MINIGAMES;
            case EXTENSIONS: return Category.EXTENSION;
            default: return Category.OTHER;
        }
    }
    public InevitableCategory group() { return this.group; }
    // v2 has a different grid from the old six-panel layout. Existing profile
    // frame state stays intact rather than placing the new panels on top of it.
    @Override public String getName() { return "Inevitable.v2." + this.group().name(); }

    @Override public void s$src$V$1a2f6mi() {
        this.HF = new InevitableModuleHeader(this);
        this.Y(this.HF);
        this.syncModules();
    }

    public void syncModules() {
        ArrayList<ModuleComponent> existing = new ArrayList<ModuleComponent>();
        Map<Mod, Boolean> expanded = new IdentityHashMap<Mod, Boolean>();
        for (GuiComponent child : this.f()) if (child instanceof ModuleComponent) {
            ModuleComponent row = (ModuleComponent)child;
            existing.add(row);
            if (row.isExpanded()) expanded.put(row.getModule(), Boolean.TRUE);
        }
        ArrayList<Mod> all = new ArrayList<Mod>(Vape.INSTANCE.getModManager().collectMods());
        Collections.sort(all, new NameComparator());
        ArrayList<Mod> wanted = new ArrayList<Mod>();
        for (Mod mod : all) {
            if (mod instanceof gg.vape.module.extension.ScriptModule
                    && !gg.vape.manager.ExtensionManager.isScriptPresent((gg.vape.module.extension.ScriptModule)mod)) continue;
            if (InevitableCategory.forModule(mod.getCategory().getName(), mod.getName()) == this.group()) wanted.add(mod);
        }
        boolean same = existing.size() == wanted.size();
        for (int i = 0; same && i < wanted.size(); i++) same = existing.get(i).getModule() == wanted.get(i);
        if (same) {
            // Recompiled scripts can add or remove settings while open.
            for (ModuleComponent row : existing) if (row.isExpanded()) row.buildValueComponents();
            return;
        }
        ClientSettings.inevitableStack.closePanelPopups(this);
        for (ModuleComponent row : existing) {
            // The bind control is a child of the row, not of its value editor.
            // Script reload/removal must not leave that capture alive.
            ClientSettings.inevitableStack.closeEditorTree(row);
            for (GuiComponent editor : row.getValueComponents()) ClientSettings.inevitableStack.closeEditorTree(editor);
        }
        if (ClientSettings.activeComponent != null
                && ClientSettings.activeComponent.L$src$Lgg_vape_ui_click_frame_Frame_$1djx6sa() == this) {
            ClientSettings.activeComponent = null;
        }
        this.removeMarkedChildren();
        for (Mod mod : wanted) {
            ModuleComponent row = new ModuleComponent(this, mod);
            this.h(row, new Object[0]);
            row.setVisible(this.matches(mod));
            if (row.V$src$Z$1xhop3l() && expanded.containsKey(mod) && !ClientSettings.moduleSearchActive) row.expandValueComponents();
        }
        this.l$src$V$1mibm4x();
    }

    private boolean matches(Mod mod) {
        return !this.q() && (ClientSettings.moduleSearchActive || mod.isVisible())
                && (!this.favoritesOnly || mod.isFavorite())
                && InevitableSearch.matches(this.filter, mod.getName(),
                        mod.getCategory().getName() + " " + this.group.title());
    }

    public void setFilter(String query, boolean favoritesOnly) {
        this.filter = query == null ? "" : query;
        this.favoritesOnly = favoritesOnly;
        boolean filtering = !this.filter.trim().isEmpty() || favoritesOnly;
        if (filtering && this.collapseAfterFilter == null) {
            this.collapseAfterFilter = Boolean.valueOf(this.q());
            if (this.q()) super.w();
        } else if (!filtering && this.collapseAfterFilter != null) {
            boolean restoreCollapsed = this.collapseAfterFilter.booleanValue();
            this.collapseAfterFilter = null;
            if (this.q() != restoreCollapsed) super.w();
        }
        this.refreshFilteredRows();
    }

    @Override public void w() {
        super.w();
        if (this.collapseAfterFilter != null) this.collapseAfterFilter = Boolean.valueOf(this.q());
    }

    /** Collapse hidden rows so their nested editors and captures cannot remain active. */
    public void refreshFilteredRows() {
        for (GuiComponent child : new ArrayList<GuiComponent>(this.f())) {
            if (!(child instanceof ModuleComponent)) continue;
            ModuleComponent row = (ModuleComponent)child;
            boolean visible = this.matches(row.getModule());
            if (!visible || ClientSettings.moduleSearchActive) {
                ClientSettings.inevitableStack.closeEditorTree(row);
                row.collapseValueComponents();
            }
            row.setVisible(visible);
        }
        this.l$src$V$1mibm4x();
    }

    @Override public int A$src$I$wwnvku() {
        for (GuiComponent child : new ArrayList<GuiComponent>(this.f())) {
            if (!(child instanceof ModuleComponent)) continue;
            ModuleComponent row = (ModuleComponent)child;
            // This refresh is also used during profile replacement. A capture
            // started under the old profile must not write into the new one.
            ClientSettings.inevitableStack.closeEditorTree(row);
            row.collapseValueComponents();
        }
        int hiddenCount = super.A$src$I$wwnvku();
        this.refreshFilteredRows();
        if (this.q()) for (GuiComponent child : this.f()) {
            if (!(child instanceof FrameHeaderComponent)) child.setVisible(false);
        }
        return hiddenCount;
    }
    @Override public void z(boolean scrolling) {
        InevitablePanelStyle.panel(this.G$src$D$1b2f02a(), this.n(), this.A(), scrolling ? this.K : this.getComponentHeight());
    }
    @Override public void t(JsonObject state) {
        super.t(state);
        this.layoutAssigned = state.has("x") && !state.get("x").isJsonNull()
                && state.has("y") && !state.get("y").isJsonNull();
    }
    public boolean hasLayout() { return this.layoutAssigned; }
    public void markLayoutAssigned() { this.layoutAssigned = true; }
    public void clearLayout() { this.layoutAssigned = false; }
}
