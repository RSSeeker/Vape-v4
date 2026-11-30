import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.vape.event.impl.EventKeyPress;
import gg.vape.input.KeyboardInput;
import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.component.GlyphIconComponent;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.input.SmallTextInputComponent;
import gg.vape.ui.click.frame.Frame;
import gg.vape.ui.click.frame.FrameStackManager;
import gg.vape.ui.click.frame.impl.inevitable.InevitableLayout;
import gg.vape.ui.click.frame.impl.inevitable.InevitableModuleFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitablePanelHeader;
import gg.vape.ui.click.frame.impl.inevitable.InevitableSearchFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitableSettingsFrame;
import gg.vape.wrapper.impl.Minecraft;

/** Production search, layout and ClientSettings lifecycle with headless UI doubles. */
public final class InevitableSearchFrameTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static void near(double expected, double actual, String message) {
        check(Math.abs(expected - actual) < 0.0001, message + ": expected=" + expected + " actual=" + actual);
    }
    private static ClientSettings fresh() {
        Minecraft.width = 1600;
        Minecraft.height = 900;
        Minecraft.screen.value = null;
        gg.vape.Vape.INSTANCE.settings.scale = 1.0;
        KeyboardInput.ctrl = false;
        return ClientSettings.fresh();
    }
    private static SmallTextInputComponent input(InevitableSearchFrame search) {
        for (GuiComponent child : search.f()) if (child instanceof SmallTextInputComponent) return (SmallTextInputComponent)child;
        throw new AssertionError("search input missing");
    }
    private static GlyphIconComponent close(InevitableSearchFrame search) {
        for (GuiComponent child : search.f()) if (child instanceof GlyphIconComponent) return (GlyphIconComponent)child;
        throw new AssertionError("search close control missing");
    }
    private static InevitablePanelHeader handle(InevitableSearchFrame search) {
        for (GuiComponent child : search.f()) if (child instanceof InevitablePanelHeader) return (InevitablePanelHeader)child;
        throw new AssertionError("search drag handle missing");
    }

    private static void defaultOpenAndInteraction() {
        ClientSettings client = fresh();
        InevitableModuleFrame panel = new InevitableModuleFrame();
        panel.name = "test panel";
        InevitableSearchFrame search = new InevitableSearchFrame();
        InevitableSettingsFrame settings = new InevitableSettingsFrame();
        client.addFrame(panel); client.addFrame(search); client.addFrame(settings);
        ClientSettings.inevitableStack.q(panel);
        client.toggleInevitableFavorites();
        int beforeOpen = panel.updates;
        GuiComponent previousFocus = new GuiComponent();
        ClientSettings.activeComponent = previousFocus;
        client.toggle();
        check(!client.inputEnabled && search.V$src$Z$1xhop3l() && ClientSettings.inevitableStack.Y().contains(search),
                "opening the GUI displays the search by default");
        check(client.isInevitableFavoritesOnly() && panel.updates == beforeOpen,
                "default open does not reset favorites or refilter panels");
        check(ClientSettings.activeComponent == previousFocus && input(search).focuses == 0,
                "default open does not take keyboard focus");
        near(150.0, search.A(), "compact search width from production layout");
        near(22.0, search.L(), "compact search height from production layout");
        near(638.0, search.G$src$D$1b2f02a(), "initial right anchor");
        near(5.0, search.n(), "initial top anchor");
        near(16.0, handle(search).A(), "drag handle width");
        near(114.0, input(search).A(), "search input width");
        near(20.0, close(search).A(), "close button width");
        near(handle(search).G$src$D$1b2f02a() + handle(search).A(), input(search).G$src$D$1b2f02a(), "input follows handle");
        near(input(search).G$src$D$1b2f02a() + input(search).A(), close(search).G$src$D$1b2f02a(), "close follows input");
        near(search.n(), input(search).n(), "input shares the bar row");
        near(search.n(), close(search).n(), "close shares the bar row");
        check(close(search).getIconResource().equals("newclose") && !input(search).f().contains(close(search)),
                "close is a separate sibling rather than an input child");
        check(search.n() + search.L() <= InevitableLayout.panelY(450.0, 0), "bar does not overlap the default panel grid");

        input(search).setText("block esp"); search.A$src$V$4ceaf0();
        check(client.query().equals("block esp") && panel.query.equals("block esp") && panel.favorites,
                "typing publishes a query while preserving the favorites filter");
        int beforeRefocus = panel.updates;
        check(!client.handleSearchShortcut(new EventKeyPress(70, true)) && ClientSettings.activeComponent == previousFocus,
                "F without Ctrl does not focus search");
        KeyboardInput.ctrl = true;
        check(!client.handleSearchShortcut(new EventKeyPress(70, false)), "Ctrl-F key release does not trigger search");
        check(client.handleSearchShortcut(new EventKeyPress(70, true)), "Ctrl-F is handled");
        check(ClientSettings.activeComponent == input(search) && input(search).getText().equals("block esp")
                && !client.isInevitableFavoritesOnly() && panel.updates == beforeRefocus + 1,
                "explicit Ctrl-F focuses, preserves query, and keeps its existing favorites behavior");
        client.handleSearchShortcut(new EventKeyPress(70, true)); search.A$src$V$4ceaf0();
        check(input(search).focuses == 2 && panel.updates == beforeRefocus + 1
                && input(search).getText().equals("block esp"), "repeated Ctrl-F preserves an unchanged query");

        Frame behind = new Frame();
        behind.setUseExplicitWidth(true); behind.setExplicitWidth(150.0);
        behind.setUseExplicitHeight(true); behind.setExplicitHeight(22.0);
        behind.M(search.G$src$D$1b2f02a(), search.n());
        ClientSettings.inevitableStack.q(behind);
        client.handleSearchShortcut(new EventKeyPress(70, true)); // put search above the deliberately overlapping frame
        int closeX = (int)(close(search).G$src$D$1b2f02a() + close(search).A() / 2.0);
        int closeY = (int)(close(search).n() + close(search).L() / 2.0);
        client.clickAt(0, closeX, closeY);
        check(!search.V$src$Z$1xhop3l() && !ClientSettings.inevitableStack.Y().contains(search), "close removes and hides search");
        check(input(search).getText().isEmpty() && client.query().isEmpty() && panel.query.isEmpty(), "close clears input and filter");
        check(ClientSettings.activeComponent == null && behind.clicks == 0,
                "closing focused search does not click through to an overlapping frame");
        client.openGui();
        check(!search.V$src$Z$1xhop3l(), "repeated openGui during the same session does not undo an explicit close");
        client.toggle(); // GUI closes and onDisable clears the search
        check(client.inputEnabled && !search.V$src$Z$1xhop3l(), "toggle closes GUI and search");
        ClientSettings.activeComponent = previousFocus;
        client.toggle();
        check(search.V$src$Z$1xhop3l() && ClientSettings.activeComponent == previousFocus && input(search).getText().isEmpty(),
                "next GUI open restores a clean, unfocused search");
        ClientSettings.activeComponent = null;
        client.clickAt(0, (int)(input(search).G$src$D$1b2f02a() + 35), (int)(input(search).n() + 10));
        check(ClientSettings.activeComponent == input(search), "clicking the input focuses it");
        input(search).setText("reach"); search.A$src$V$4ceaf0();
        client.clickAt(1, (int)(input(search).G$src$D$1b2f02a() + 35), (int)(input(search).n() + 10));
        search.A$src$V$4ceaf0();
        check(client.query().isEmpty() && input(search).getText().isEmpty(), "right-click still clears the input");

        search.M(30.0, 60.0);
        search.A$src$V$4ceaf0();
        near(30.0, search.G$src$D$1b2f02a(), "dragged search remains in place while viewport is unchanged");
        client.handleSearchShortcut(new EventKeyPress(70, true));
        near(30.0, search.G$src$D$1b2f02a(), "refocusing an open search preserves its dragged position");
        near(60.0, search.n(), "refocusing an open search preserves its vertical position");
        Minecraft.width = 1200; Minecraft.height = 720;
        search.A$src$V$4ceaf0();
        near(438.0, search.G$src$D$1b2f02a(), "viewport resize returns search to the right anchor");
        near(5.0, search.n(), "viewport resize restores the top anchor");
        gg.vape.Vape.INSTANCE.settings.scale = 0.75;
        search.A$src$V$4ceaf0();
        near(638.0, search.G$src$D$1b2f02a(), "GUI scale change recomputes the right anchor");

        input(search).setText("sprint"); search.A$src$V$4ceaf0();
        JsonObject legacySearch = new JsonObject(); legacySearch.addProperty("title", search.getName());
        legacySearch.addProperty("visible", false); legacySearch.addProperty("pinned", true);
        JsonObject normalPanel = new JsonObject(); normalPanel.addProperty("title", panel.getName());
        JsonArray saved = new JsonArray(); saved.add(legacySearch); saved.add(normalPanel);
        JsonArray wrapped = new JsonArray(); wrapped.add(saved);
        client.loadFrameStates(wrapped);
        check(search.loadCalls == 0 && search.V$src$Z$1xhop3l() && input(search).getText().equals("sprint")
                && client.query().equals("sprint"), "legacy saved search state cannot hide or pin the live search");
        check(panel.loadCalls == 1, "other frame states still load");
        JsonArray serialized = client.serializeFrameStates();
        for (int i = 0; i < serialized.size(); i++) {
            check(!serialized.get(i).getAsJsonObject().get("title").getAsString().equals(search.getName()),
                    "transient search is not serialized as a HUD/frame setting");
        }
        client.openInevitableTool(InevitableSettingsFrame.class);
        check(client.tool() == settings && !search.V$src$Z$1xhop3l() && client.query().isEmpty(),
                "opening an auxiliary tool hides and clears search instead of covering the tool");
        client.closeInevitableTool();
        check(!search.V$src$Z$1xhop3l(), "closing a tool does not override an already-dismissed search");
        client.handleSearchShortcut(new EventKeyPress(70, true));
        check(search.V$src$Z$1xhop3l() && ClientSettings.activeComponent == input(search), "Ctrl-F reopens and focuses search");
    }

    private static void deferredOpening() {
        ClientSettings client = fresh();
        InevitableSearchFrame search = new InevitableSearchFrame(); client.addFrame(search);
        client.toggleInevitableFavorites();
        FrameStackManager auxiliary = new FrameStackManager();
        client.switchFrameStack(auxiliary);
        client.openGui();
        check(client.pending() && client.getActiveStack() == auxiliary && !search.V$src$Z$1xhop3l()
                && !ClientSettings.inevitableStack.Y().contains(search), "opening on an auxiliary stack does not switch or overlay it");
        client.returnToMainGui();
        check(!client.pending() && client.getActiveStack() == ClientSettings.inevitableStack
                && search.V$src$Z$1xhop3l() && client.isInevitableFavoritesOnly() && ClientSettings.activeComponent == null,
                "deferred search appears on returning to main without changing favorites or focus");
        client.closeInevitableSearch();
        client.switchFrameStack(auxiliary); client.returnToMainGui();
        check(!search.V$src$Z$1xhop3l(), "navigation does not reopen a search explicitly closed in this session");

        client = fresh();
        GuiComponent other = new GuiComponent(); ClientSettings.activeComponent = other;
        client.openGui();
        check(client.pending(), "search waits if frame initialization is not complete");
        search = new InevitableSearchFrame(); client.addFrame(search); client.framesReady();
        check(!client.pending() && search.V$src$Z$1xhop3l() && ClientSettings.activeComponent == other,
                "frame initialization completes the deferred default open without taking focus");

        client = fresh(); search = new InevitableSearchFrame();
        InevitableSettingsFrame settings = new InevitableSettingsFrame();
        client.addFrame(search); client.addFrame(settings);
        client.openInevitableTool(InevitableSettingsFrame.class);
        client.openGui();
        check(client.tool() == settings && client.pending() && !search.V$src$Z$1xhop3l(),
                "an already-open tool is not closed or covered by default search");
        client.closeInevitableTool();
        check(client.tool() == null && !client.pending() && search.V$src$Z$1xhop3l() && ClientSettings.activeComponent == null,
                "pending search appears after the tool is closed");

        client = fresh(); search = new InevitableSearchFrame(); client.addFrame(search);
        client.switchFrameStack(new FrameStackManager()); client.openGui(); client.onDisable();
        check(!client.pending() && !search.V$src$Z$1xhop3l(), "closing before returning to main cancels deferred open");

        client = fresh(); search = new InevitableSearchFrame(); client.addFrame(search);
        client.switchFrameStack(new FrameStackManager()); client.openGui(); client.closeInevitableSearch();
        client.returnToMainGui();
        check(!client.pending() && !search.V$src$Z$1xhop3l(),
                "explicit close cancels a deferred default opening");

        client = fresh(); search = new InevitableSearchFrame(); client.addFrame(search);
        Minecraft.screen.value = new Object(); client.toggle();
        check(client.inputEnabled && !search.V$src$Z$1xhop3l(), "a disallowed Minecraft screen does not open the search");
        Minecraft.screen.value = null;
    }

    public static void main(String[] args) {
        defaultOpenAndInteraction();
        deferredOpening();
        System.out.println("Inevitable search lifecycle, layout and mouse/keyboard checks passed (" + checks + " assertions; headless doubles)");
    }
}
