package gg.vape.module.none;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import func.skidline.RectData;
import gg.vape.Vape;
import gg.vape.config.PublicProfileSettings;
import gg.vape.event.EventHandler;
import gg.vape.event.impl.EventKeyPress;
import gg.vape.event.impl.EventMouseButton;
import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.friend.ui.EnemySettingsFrame;
import gg.vape.friend.ui.OnlineActivitySettingsFrame;
import gg.vape.friend.ui.OnlineCombatStatsSettingsFrame;
import gg.vape.friend.ui.OnlineFriendsFrame;
import gg.vape.friend.ui.OnlinePlayerPreviewSettingsFrame;
import gg.vape.friend.ui.OnlineRadarSettingsFrame;
import gg.vape.input.KeyboardInput;
import gg.vape.input.MouseInput;
import gg.vape.mapping.MappedClasses;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.blatant.invwalk.InvWalkSettingsState;
import gg.vape.module.utility.inventory.HotbarSlotRuleItemPickerFrame;
import gg.vape.module.utility.inventory.cleaner.ui.InventoryCleanerPopupFrame;
import gg.vape.module.utility.inventory.cleaner.ui.InventoryFilterRuleEditorFrame;
import gg.vape.notification.NotificationManager;
import gg.vape.render.ShaderGroupRenderStateManager;
import gg.vape.tutorial.TutorialFrame;
import gg.vape.ui.click.GuiMouseEvent;
import gg.vape.ui.click.GuiMouseListener;
import gg.vape.ui.click.MouseButton;
import gg.vape.ui.click.MousePosition;
import gg.vape.ui.click.component.DropdownSelectComponent;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.PopupMenuButtonComponent;
import gg.vape.ui.click.component.TextInputComponentBase;
import gg.vape.ui.click.component.ToolTips;
import gg.vape.ui.click.component.value.ListValueDropdownLayer;
import gg.vape.ui.click.frame.Frame;
import gg.vape.ui.click.frame.FrameStackManager;
import gg.vape.ui.click.frame.PopupFrame;
import gg.vape.ui.click.frame.impl.ClientSettingsFrame;
import gg.vape.ui.click.frame.impl.ClientSettingsSearchFrame;
import gg.vape.ui.click.frame.impl.ClientSettingsSectionFrame;
import gg.vape.ui.click.frame.impl.FrameMacros;
import gg.vape.ui.click.frame.impl.ModuleCategoryFrame;
import gg.vape.ui.click.frame.impl.ModuleCategoryFrameHeader;
import gg.vape.ui.click.frame.impl.ModuleSearchFrame;
import gg.vape.ui.click.frame.impl.SessionSpoofFrame;
import gg.vape.ui.click.frame.impl.VisibleModuleListFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitableCategory;
import gg.vape.ui.click.frame.impl.inevitable.InevitableFrameStack;
import gg.vape.ui.click.frame.impl.inevitable.InevitableSearchFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitableSettingsFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitableToolChromeFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitableModuleFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitablePanelFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitablePanelStyle;
import gg.vape.ui.click.frame.impl.inevitable.InevitableRenderScope;
import gg.vape.ui.click.frame.impl.inevitable.InevitableReturnFrame;
import gg.vape.ui.click.frame.impl.hud.ActiveModuleStackFrame;
import gg.vape.ui.click.frame.impl.hud.AnchoredHudModuleConfigFrame;
import gg.vape.ui.click.frame.impl.hud.ArmorStatusHudFrame;
import gg.vape.ui.click.frame.impl.hud.ClockHudFrame;
import gg.vape.ui.click.frame.impl.hud.CompassHudFrame;
import gg.vape.ui.click.frame.impl.hud.CoordinatesHudFrame;
import gg.vape.ui.click.frame.impl.hud.FpsDisplayHudFrame;
import gg.vape.ui.click.frame.impl.hud.HudEditorReturnToMainLayerFrame;
import gg.vape.ui.click.frame.impl.hud.HudModuleConfigFrame;
import gg.vape.ui.click.frame.impl.hud.HudModuleConfigFrameBase;
import gg.vape.ui.click.frame.impl.hud.HudModuleFrameBase;
import gg.vape.ui.click.frame.impl.hud.HudModuleOverviewFrame;
import gg.vape.ui.click.frame.impl.hud.HudModuleSelectorFrame;
import gg.vape.ui.click.frame.impl.hud.HudSettingsFrameBase;
import gg.vape.ui.click.frame.impl.hud.InventoryOverlaySettingsFrame;
import gg.vape.ui.click.frame.impl.hud.KeystrokesHudFrame;
import gg.vape.ui.click.frame.impl.hud.PotionEffectsHudFrame;
import gg.vape.ui.click.frame.impl.hud.ReachDisplayHudFrame;
import gg.vape.ui.click.frame.impl.hud.ScoreboardHudFrame;
import gg.vape.ui.click.frame.impl.main.ClickGuiFrameManager;
import gg.vape.ui.click.frame.impl.main.ClickGuiLayer;
import gg.vape.ui.click.component.input.BindableInputComponent;
import gg.vape.ui.click.frame.impl.profile.ProfileSnapshotFrame;
import gg.vape.ui.click.frame.impl.profile.ProfilesSettingsFrame;
import gg.vape.ui.click.frame.impl.profile.PublicProfilesFrame;
import gg.vape.ui.click.frame.impl.quickactions.QuickActionsFrame;
import gg.vape.ui.click.frame.impl.target.TargetInfoSettingsFrame;
import gg.vape.ui.font.FontManager;
import gg.vape.ui.font.FontSelector;
import gg.vape.ui.font.SmoothFontRenderer;
import gg.vape.unmap.Bendable;
import gg.vape.unmap.ColorUtil;
import gg.vape.unmap.ModeOption;
import gg.vape.unmap.ModeSelection;
import gg.vape.utils.ThreadBoundExecutor;
import gg.vape.utils.MutableColor;
import gg.vape.utils.render.BlurRegionRenderer;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.OpenGlBackendHolder;
import gg.vape.utils.render.RenderBatchManager;
import gg.vape.utils.render.RenderUtils;
import gg.vape.value.BooleanValue;
import gg.vape.value.ModeValue;
import gg.vape.value.NumberValue;
import gg.vape.value.Value;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.KeyBinding;
import gg.vape.wrapper.impl.Minecraft;
import java.awt.Color;
import java.awt.Point;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

public class ClientSettings
extends Mod {
    public final BooleanValue showLegitMode;
    private boolean initialized = false;
    public static ClientSettingsSearchFrame settingsSearchFrame;
    public static ClickGuiFrameManager clickGuiFrameManager;
    public final BooleanValue showEnabledCount;
    public final ModeOption floatingSearchBarMode;
    public static GuiComponent activeComponent;
    private float rainbowHue = 0.0f;
    public final BooleanValue showTooltips;
    private double lastGuiScale = -1.0;
    public static boolean moduleSearchActive;
    public final BooleanValue guiBindIndicator;
    public boolean inputEnabled = true;
    public final BooleanValue blurBackground = BooleanValue.create((Object)((Object)this), (String)"Blur background", (boolean)true, (String)"Blur the background of the GUI");
    public static ModuleCategoryFrame legitModuleCategoryFrame;
    private final Set<Frame> framesToUpdate;
    private static RectData lastScreenRect;
    public static FrameStackManager hotbarRuleEditorStack;
    public static ClientSettings INSTANCE;
    public final BooleanValue multiKeybinding = BooleanValue.create((Object)((Object)this), (String)"Enable Multi-Keybinding", (boolean)false, (String)"Allows you to set multiple keys to be held together to toggle modules");
    private FrameStackManager activeStack;
    public final NumberValue rainbowSpeed;
    public final ModeValue language;
    public static ModuleSearchFrame moduleSearchFrame;
    public final ModeOption integratedSearchBarMode;
    private static final List<FrameStackManager> allStacks;
    private static HashSet<Frame> positionedFrames;
    public static FrameStackManager sessionSpoofStack;
    public static boolean framesInitialized;
    public static final ThreadBoundExecutor UI_EXECUTOR;
    public static FrameStackManager inventoryCleanerStack;
    public final ModeOption noSearchBarMode;
    private static ImmutableList<Frame> frameSnapshot;
    public final ModeValue searchBarStyle;
    public static FrameStackManager mainStack;
    public static InevitableFrameStack inevitableStack;
    private FrameStackManager returnMainStack;
    private boolean forcedLegacySearch;
    private String inevitableQuery = "";
    private boolean inevitableFavoritesOnly;
    private boolean inevitableFavoriteEditor;
    private boolean pendingDefaultInevitableSearch;
    private boolean previousVisibilityEditMode;
    private Frame inevitableTool;
    private InevitableToolChromeFrame inevitableToolChrome;
    public final BooleanValue smoothFont;
    private final BlurRegionRenderer blurRenderer;
    private static final HashMap<Class<?>, Frame> frameCache;
    public static ToolTips activeTooltips;
    private boolean savedChatKeyState;
    public static FrameStackManager publicProfilesStack;
    private Frame pendingFrame;
    public static FrameStackManager hudEditorStack;
    public static FrameStackManager profileSnapshotStack;
    private boolean layoutRefreshPending;
    private static final List<Frame> allFrames;

    private void renderFrames() {
        for (Frame frame : allFrames) {
            if (!frame.V$src$Z$1xhop3l() || !frame.y$src$Z$1f55jvh()) continue;
            frame.q$src$V$1x8c1kv();
        }
    }

    public static Frame findFrameByName(String name) {
        for (Frame frame : allFrames) {
            if (frame.getName() == null || !frame.getName().equalsIgnoreCase(name)) continue;
            return frame;
        }
        return null;
    }

    private void applyStandaloneMode(PublicProfileSettings publicProfileSettings) {
        // Retain the saved compatibility setting, but never expose the retired GUIs.
        if (this.activeStack == mainStack || this.activeStack == clickGuiFrameManager) {
            this.switchFrameStack(inevitableStack);
        }
    }

    public static void positionFrameIfNeeded(Frame frame) {
        boolean overlapsExistingFrame;
        if (frameSnapshot == null) {
            return;
        }
        if (!frameSnapshot.contains((Object)frame)) {
            return;
        }
        if (positionedFrames.contains(frame) || InevitableFrameStack.isPanel(frame)) {
            return;
        }
        if (!frame.J$src$Z$1eqdghz() || !frame.l$src$Z$193vdc5()) {
            return;
        }
        double candidateX = 32.0;
        double candidateY = 32.0;
        do {
            overlapsExistingFrame = false;
            for (Frame otherFrame : frameSnapshot) {
                RectData bounds;
                if (!ClientSettings.INSTANCE.activeStack.Y().contains(otherFrame) || otherFrame.equals(frame) || !otherFrame.V$src$Z$1xhop3l() || !(bounds = otherFrame.getBounds().y(2.0, 4.0)).J(candidateX, candidateY)) continue;
                overlapsExistingFrame = true;
            }
            if (!((candidateX += 2.0) + frame.A() > (double)Minecraft.G().getScaledWidth())) continue;
            candidateX = 32.0;
            candidateY += 2.0;
        } while (overlapsExistingFrame);
        frame.K(candidateX);
        frame.S(candidateY);
        frame.l$src$V$1mibm4x();
        positionedFrames.add(frame);
    }

    @Deprecated
    public static void setFrameVisibility(Class<? extends Frame> frameClass, boolean animate) {
        Frame frame = ClientSettings.getFrame(frameClass);
        if (frame != null) {
            frame.t(!frame.V$src$Z$1xhop3l(), animate);
            frame.U();
        }
    }

    public static void refreshCategoryHeader(Category category) {
        for (Frame frame : allFrames) {
            if (!((ModeSelection)ClientSettings.INSTANCE.searchBarStyle.getValue()).equals(ClientSettings.INSTANCE.integratedSearchBarMode) && frame instanceof ClientSettingsSearchFrame || !(frame instanceof ModuleCategoryFrame) || !((ModuleCategoryFrame)frame).G$src$Lgg_vape_module_Category_$qyt4o7().equals(category)) continue;
            int enabledModuleCount = ((ModuleCategoryFrame)frame).A$src$I$wwnvku();
            if (!(frame.j$src$Lgg_vape_ui_click_frame_FrameHeaderComponent_$175vsfc() instanceof ModuleCategoryFrameHeader)) continue;
            ((ModuleCategoryFrameHeader)frame.j$src$Lgg_vape_ui_click_frame_FrameHeaderComponent_$175vsfc()).y(enabledModuleCount);
        }
    }

    public boolean handleSearchShortcut(EventKeyPress eventKeyPress) {
        int keyCode = eventKeyPress.getKey();
        boolean keyDown = eventKeyPress.isDown();
        if ((KeyboardInput.isKeyDown((int)163) || KeyboardInput.isKeyDown((int)162)) && keyCode == 70 && keyDown) {
            if (this.activeStack == inevitableStack) {
                this.openInevitableSearch();
                return true;
            }
            ClickGuiFrameManager clickGuiFrameManager;
            if (this.activeStack instanceof ClickGuiFrameManager && (clickGuiFrameManager = (ClickGuiFrameManager)this.activeStack).getMainFrame() != null) {
                return clickGuiFrameManager.getMainFrame().clearActiveSearch();
            }
            if (this.forcedLegacySearch || !this.noSearchBarMode.isSelected()) {
                if (this.isFloatingSearchActive()) {
                    moduleSearchFrame.n$src$Lgg_vape_ui_click_frame_impl_ModuleSearchFrameHe$xia8v2().s();
                    moduleSearchFrame.n$src$Lgg_vape_ui_click_frame_impl_ModuleSearchFrameHe$xia8v2().A$src$Lgg_vape_ui_click_component_input_ModuleSearchIn$1efzz7n().requestFocus();
                } else if (this.integratedSearchBarMode.isSelected()) {
                    settingsSearchFrame.getHeader().getSearchInput().setText("");
                    settingsSearchFrame.rebuildContent();
                    settingsSearchFrame.getHeader().focusSearchInput();
                }
            }
            return true;
        }
        return false;
    }

    public static boolean canReceiveInput(GuiComponent guiComponent) {
        return activeComponent == null || activeComponent instanceof TextInputComponentBase || activeComponent instanceof DropdownSelectComponent || activeComponent instanceof PopupMenuButtonComponent || activeComponent.equals(guiComponent) || activeComponent.f().contains(guiComponent);
    }

    public boolean k() {
        return false;
    }

    public void toggle() {
        super.toggle();
        if (Minecraft.currentScreen().getObject() != null && !Minecraft.currentScreen().isInstance(MappedClasses.u5)) {
            return;
        }
        if (this.isEnabled()) {
            Minecraft.R();
            this.savedChatKeyState = Minecraft.gameSettings().m$src$Z$1s8ei5l();
            Minecraft.gameSettings().P(false);
            this.setInputEnabled(false);
        } else {
            Minecraft.gameSettings().P(this.savedChatKeyState);
            Vape.debugLog((String)"Gui Closed 2");
            this.setInputEnabled(true);
        }
    }

    private static void onSearchBarStyleChanged(ModeValue ignoredValue) {
        settingsSearchFrame.resetSearchAsync();
    }

    public void renderFramesAndNotifications() {
        this.updateFrames();
        NotificationManager notificationManager = Vape.INSTANCE.getNotificationManager();
        notificationManager.renderNotifications();
    }

    public void handleMouseButton(int button) {
        RenderUtils.C();
        this.dispatchMouseButton(button);
    }

    public void handleMouseButton(int button, int mouseX, int mouseY) {
        RenderUtils.C(mouseX, mouseY);
        try {
            this.dispatchMouseButton(button);
        }
        finally {
            RenderUtils.C();
        }
    }

    private void dispatchMouseButton(int button) {
        MousePosition mousePosition = RenderUtils.h();
        GuiMouseEvent guiMouseEvent = new GuiMouseEvent(mousePosition.O, mousePosition.H, MouseButton.A((int)button));
        if (guiMouseEvent.fire()) {
            return;
        }
        if (activeComponent != null) {
            boolean capturesMouseInput = !(activeComponent instanceof TextInputComponentBase);
            activeComponent.dispatchMouseEvent(guiMouseEvent);
            if (capturesMouseInput) {
                return;
            }
        }
        CopyOnWriteArrayList<Frame> framesInInputOrder = new CopyOnWriteArrayList<Frame>(this.activeStack.Y());
        Collections.reverse(framesInInputOrder);
        if (!(this.activeStack instanceof ClickGuiFrameManager)) {
            for (Frame frame : framesInInputOrder) {
                if (!frame.V$src$Z$1xhop3l() || !frame.t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3().V$src$Z$1xhop3l() || !frame.t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3().w$src$Z$e457mb()) continue;
                frame.t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3().dispatchPrimaryClick();
                return;
            }
        }
        boolean listenerConsumedEvent = false;
        block1: for (Frame frame : framesInInputOrder) {
            if (!frame.V$src$Z$1xhop3l() || this.activeStack instanceof ClickGuiFrameManager && ((ClickGuiFrameManager)this.activeStack).isMainLayerHudFrame(frame)) continue;
            for (GuiMouseListener guiMouseListener : frame.getGlobalMouseListeners()) {
                if (guiMouseListener.Q(new Point(guiMouseEvent.getX(), guiMouseEvent.getY()))) {
                    listenerConsumedEvent = true;
                    break;
                }
                guiMouseListener.g(new Point(guiMouseEvent.getX(), guiMouseEvent.getY()), guiMouseEvent.getAction().G());
            }
            for (GuiMouseListener guiMouseListener : frame.getMouseListeners()) {
                if (!guiMouseListener.Q(new Point(guiMouseEvent.getX(), guiMouseEvent.getY()))) continue;
                listenerConsumedEvent = true;
                continue block1;
            }
        }
        if (!listenerConsumedEvent) {
            for (Frame frame : framesInInputOrder) {
                boolean managedByClickGui;
                if (!frame.V$src$Z$1xhop3l()) continue;
                boolean bl = managedByClickGui = this.activeStack instanceof ClickGuiFrameManager && ((ClickGuiFrameManager)this.activeStack).isMainLayerHudFrame(frame);
                if (!managedByClickGui) {
                    frame.e(guiMouseEvent);
                }
                if (frame.G((double)guiMouseEvent.getX(), (double)guiMouseEvent.getY())) {
                    if (managedByClickGui) {
                        if (guiMouseEvent.getAction() != MouseButton.LEFT_CLICK) break;
                        clickGuiFrameManager.showLayer(ClickGuiLayer.OVERLAYS);
                        frame.U();
                        frame.dispatchMouseEvent(guiMouseEvent);
                        break;
                    }
                    if (frame instanceof HudModuleConfigFrameBase) {
                        HudModuleConfigFrameBase hudModuleConfigFrameBase = (HudModuleConfigFrameBase)frame;
                        if (!hudModuleConfigFrameBase.isHudEditorContext()) continue;
                    }
                    frame.U();
                    frame.dispatchMouseEvent(guiMouseEvent);
                    break;
                }
                if (!(frame instanceof HudModuleFrameBase)) continue;
                HudModuleFrameBase hudModuleFrameBase = (HudModuleFrameBase)frame;
                hudModuleFrameBase.setHudEditorSelected(false);
            }
        }
    }
    public void openGui() {
        this.setInputEnabled(false);
    }

    @EventHandler
    public void onMouseButton(EventMouseButton eventMouseButton) {
        if (!this.inputEnabled) {
            eventMouseButton.setCancelled(true);
        }
    }

    public JsonArray serializeFrameStates() {
        JsonArray jsonArray = new JsonArray();
        for (Frame frame : ClientSettings.getAllFrames()) {
            // Search is a transient control, not a saved HUD/frame setting.
            if (frame instanceof InevitableSearchFrame || frame.getName().startsWith("sidecar_")
                    || InevitableFrameStack.isUnpositionedPanel(frame)) continue;
            jsonArray.add((JsonElement)frame.Z());
        }
        return jsonArray;
    }

    public static void queueFrameOpen(Frame frame) {
        if (!frame.d$src$Z$1lx9d06()) {
            return;
        }
        ClientSettings.INSTANCE.pendingFrame = frame;
    }

    public void requestFrameLayoutRefresh() {
        this.layoutRefreshPending = true;
    }

    public boolean isInputEnabled() {
        return this.inputEnabled;
    }

    public void updateGuiScale() {
        Vape.INSTANCE.getClientSettings().guiColor.applyConfiguredColorTransform();
        double currentGuiScale = Vape.INSTANCE.getClientSettings().getGuiScaleFactor();
        if (this.lastGuiScale != currentGuiScale && this.lastGuiScale != -1.0) {
            FontManager fontManager = Vape.INSTANCE.getFontManager();
            for (Map<Integer, SmoothFontRenderer> map : fontManager.n().values()) {
                for (SmoothFontRenderer smoothFontRenderer : map.values()) {
                    smoothFontRenderer.f();
                }
            }
            this.refreshFrameLayouts();
        }
        this.lastGuiScale = currentGuiScale;
    }

    public static void refreshModuleCategoryHeaders() {
        for (Frame frame : allFrames) {
            if (!(frame instanceof ModuleCategoryFrame) || frame instanceof ClientSettingsSearchFrame) continue;
            int enabledModuleCount = ((ModuleCategoryFrame)frame).A$src$I$wwnvku();
            if (!(frame.j$src$Lgg_vape_ui_click_frame_FrameHeaderComponent_$175vsfc() instanceof ModuleCategoryFrameHeader)) continue;
            ((ModuleCategoryFrameHeader)frame.j$src$Lgg_vape_ui_click_frame_FrameHeaderComponent_$175vsfc()).y(enabledModuleCount);
        }
    }

    public static void removePopup(PopupFrame popupFrame) {
        if (popupFrame == null) return;
        // The owning stack may have become inactive before an asynchronous
        // callback closes the popup. Resolve all stacks on the UI thread.
        UI_EXECUTOR.execute(() -> FrameStackManager.removePopupTree(popupFrame, ClientSettings.popupStacks()));
    }

    private static List<FrameStackManager> popupStacks() {
        List<FrameStackManager> stacks = new ArrayList<FrameStackManager>(allStacks);
        if (clickGuiFrameManager != null && !stacks.contains(clickGuiFrameManager)) stacks.add(clickGuiFrameManager);
        if (INSTANCE != null && INSTANCE.activeStack != null && !stacks.contains(INSTANCE.activeStack)) stacks.add(INSTANCE.activeStack);
        return stacks;
    }

    public void syncRainbowHue() {
        MutableColor mutableColor = Vape.INSTANCE.getClientSettings().guiColor.getMutableColor();
        float[] fArray = new float[3];
        Color.RGBtoHSB(mutableColor.getRed(), mutableColor.getGreen(), mutableColor.getBlue(), fArray);
        this.rainbowHue = fArray[0];
    }

    /**
     * 关闭所有模块分类面板。全新安装时用于让第一次注入的各分类面板保持默认（关闭）状态。
     */
    public static void closeAllCategoryFrames() {
        for (Frame frame : ClientSettings.getAllFrames()) {
            if (!(frame instanceof ModuleCategoryFrame) || frame instanceof InevitableModuleFrame) {
                continue;
            }
            frame.setVisible(false);
        }
    }

    /**
     * 全新注入（本地没有配置文件、只读到别处目录的配置）时置为 true：
     * 恢复界面帧状态时，强制把模块分类面板关掉，不沿用档案里保存的 "visible": true。
     */
    public static boolean suppressStoredCategoryFrameVisibility;

    public void loadFrameStates(JsonArray jsonArray) {
        if (jsonArray.size() == 0) {
            return;
        }
        jsonArray = jsonArray.get(0).getAsJsonArray();
        for (int i = 0; i < jsonArray.size(); ++i) {
            try {
                JsonObject jsonObject;
                JsonElement jsonElement = jsonArray.get(i);
                if (!jsonElement.isJsonObject() || jsonElement.isJsonNull() || (jsonObject = jsonElement.getAsJsonObject()).get("title") == null || jsonObject.get("title").isJsonNull()) continue;
                for (Frame frame : ClientSettings.getAllFrames()) {
                    // Older profiles may contain a search-frame entry. Loading it
                    // must not hide an open search or restore it as a pinned HUD.
                    if (frame instanceof InevitableSearchFrame
                            || !frame.getName().equals(jsonObject.get("title").getAsString())) continue;
                    frame.t(jsonObject);
                    // 1.16.5+ 的后视镜覆盖层由 OnlinePlayerPreviewComponent 渲染，这里保存的帧状态
                    // 在该版本段会显示成一块黑底占位图，直接隐藏。
                    if (ForgeVersion.MC_1_16_5.d() && "Rearview".equals(frame.getName())) {
                        frame.setVisible(false);
                    }
                    // 全新注入：不要因为别处目录配置里的 "visible": true 就把分类面板打开
                    if (ClientSettings.suppressStoredCategoryFrameVisibility && frame instanceof ModuleCategoryFrame && !(frame instanceof InevitableModuleFrame)) {
                        frame.setVisible(false);
                    }
                }
                continue;
            }
            catch (Exception exception) {
                // empty catch block
            }
        }
    }

    public static void removeFramePopups(Frame frame) {
        if (frame == null) return;
        // Read and unlink the popup tree in the same UI task. Clearing the
        // owner's list before a queued removal loses its descendants.
        UI_EXECUTOR.execute(() -> FrameStackManager.removeOwnedPopups(frame, ClientSettings.popupStacks()));
    }

    public static ArrayList<PopupFrame> getCurrentPopups() {
        ArrayList<PopupFrame> popups = new ArrayList<PopupFrame>();
        for (Frame frame : ClientSettings.INSTANCE.activeStack.Y()) {
            popups.addAll(frame.s$src$Ljava_util_ArrayList_$1a2240q());
        }
        return popups;
    }

    public void renderHudFrames() {
        int previousAlphaFunction = OpenGlBackendHolder.backend.getIntegerState(3009);
        float previousAlphaReference = OpenGlBackendHolder.backend.getFloat(3010);
        OpenGlBackendHolder.backend.setAlphaFunction(516, 0.0f);
        if (INSTANCE.isInputEnabled()) {
            OpenGlBackendHolder.backend.pushMatrix();
            try {
                double guiScale = Vape.INSTANCE.getClientSettings().getGuiScaleFactor();
                OpenGlBackendHolder.backend.scale(guiScale, guiScale, guiScale);
                if (INSTANCE.isInputEnabled()) {
                    this.renderFrames();
                    if (!ForgeVersion.MC_26_2.d()) {
                        // 26.2 draws notifications in the post-GUI pass
                        // (EventRender2D.createGui) where the font is ready; all
                        // other versions render them here with the HUD.
                        NotificationManager notificationManager = Vape.INSTANCE.getNotificationManager();
                        notificationManager.renderNotifications();
                    }
                }
            }
            finally {
                // A HUD component (e.g. the item/potion-icon framebuffer capture on
                // 1.20.1) can throw mid-render. Pop the matrix we pushed above so the
                // uncaught error cannot leave the shared matrix stack unbalanced and
                // corrupt the rest of the frame's render.
                OpenGlBackendHolder.backend.popMatrix();
            }
        }
        OpenGlBackendHolder.backend.setAlphaFunction(previousAlphaFunction, previousAlphaReference);
    }

    public static void toggleCategoryFrame(String categoryName) {
        Frame frame = null;
        for (Frame frame2 : allFrames) {
            if (!(frame2 instanceof ModuleCategoryFrame) || !((ModuleCategoryFrame)frame2).L$src$Ljava_lang_String_$ahld16().equalsIgnoreCase(categoryName)) continue;
            frame2.setVisible(!frame2.V$src$Z$1xhop3l());
            frame = frame2;
        }
        if (frame != null) {
            frame.U();
        }
    }

    public void onFinishModuleInitialization() {
    }

    private static void registerFrame(Frame frame, FrameStackManager ... stacks) {
        allFrames.add(frame);
        for (FrameStackManager stack : stacks) {
            stack.q(frame);
            if (allStacks.contains(stack)) continue;
            allStacks.add(stack);
        }
    }

    private static void registerInevitablePanel(Frame frame) {
        ClientSettings.registerFrame(frame, inevitableStack);
        inevitableStack.addPanel(frame);
    }

    private void onStandaloneModeChanged(ModeValue modeValue) {
        this.updateStandaloneState();
    }

    private void removeClosedPopups() {
        ArrayList<PopupFrame> closedPopups = new ArrayList<PopupFrame>();
        for (Frame frame : this.activeStack.Y()) {
            for (PopupFrame popupFrame : frame.s$src$Ljava_util_ArrayList_$1a2240q()) {
                if (!popupFrame.c$src$Z$1kex42k()) continue;
                closedPopups.add(popupFrame);
            }
        }
        for (PopupFrame popupFrame : closedPopups) {
            popupFrame.Q$src$Lgg_vape_ui_click_frame_Frame_$1y8ivjg().s$src$Ljava_util_ArrayList_$1a2240q().remove(popupFrame);
            this.activeStack.m((Frame)popupFrame);
        }
        if (activeComponent instanceof DropdownSelectComponent) {
            ((DropdownSelectComponent)activeComponent).closePopup();
        }
    }

    private void updateFrames() {
        this.activeStack.A();
        if (this.layoutRefreshPending) {
            for (Frame frame : this.activeStack.Y()) {
                frame.l$src$V$1mibm4x();
            }
            this.layoutRefreshPending = false;
        }
        ArrayList<Frame> activeFrames = new ArrayList<Frame>(this.activeStack.Y());
        for (Frame frame : activeFrames) {
            frame.A$src$V$4ceaf0();
        }
        this.syncRainbowHue();
        CopyOnWriteArrayList<Frame> reverseRenderOrder = new CopyOnWriteArrayList<Frame>(activeFrames);
        CopyOnWriteArrayList<Frame> forwardRenderOrder = new CopyOnWriteArrayList<Frame>(activeFrames);
        Collections.reverse(reverseRenderOrder);
        MouseInput.getState().prepareFrame();
        if (this.activeStack == inevitableStack) InevitablePanelStyle.wordmark(12.0, 5.0);
        for (Frame frame : forwardRenderOrder) {
            if (frame instanceof TutorialFrame) continue;
            this.renderFrame(frame, reverseRenderOrder);
        }
        MouseInput.getState().resetScrollDelta();
        if (activeComponent instanceof DropdownSelectComponent || activeComponent instanceof PopupMenuButtonComponent) {
            GuiComponent current = activeComponent;
            boolean previousClipState = current.isShowDisabledOverlay();
            boolean previousScope = InevitableRenderScope.setActive(!this.inputEnabled
                    && !(current.L$src$Lgg_vape_ui_click_frame_Frame_$1djx6sa() instanceof HudModuleFrameBase));
            current.setShowDisabledOverlay(false);
            try {
                current.c();
                if (current.getParentFrameComponent() != null && current.getParentFrameComponent().k$src$Z$if6xeb()) {
                    current.getParentFrameComponent().M();
                }
            } finally {
                current.setShowDisabledOverlay(previousClipState);
                InevitableRenderScope.setActive(previousScope);
            }
        }
        for (Frame frame : forwardRenderOrder) {
            if (frame.V$src$Z$1xhop3l() && frame.a$src$Z$1f30q5a() && !(this.activeStack instanceof ClickGuiFrameManager)) {
                frame.t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3().setVisible(true);
                frame.t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3().c();
                if (!frame.t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3().t()) continue;
                frame.t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3().J();
                continue;
            }
            frame.t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3().setVisible(false);
        }
        if (activeTooltips != null) {
            activeTooltips.c();
        }
    }

    private static void registerHudFrames() {
        ClientSettings.registerFrame(new CompassHudFrame().Y((double)(Minecraft.J() / 4 - 154), 38.0), hudEditorStack, mainStack);
        ClientSettings.registerFrame(new KeystrokesHudFrame().Y(40.0, 40.0), hudEditorStack, mainStack);
        ClientSettings.registerFrame(new ArmorStatusHudFrame().Y(40.0, 150.0), hudEditorStack, mainStack);
        ClientSettings.registerFrame(new ClockHudFrame().Y((double)(Minecraft.J() / 2 - 90) / (2.0 * Vape.INSTANCE.getClientSettings().getGuiScaleFactor()), 10.0), hudEditorStack, mainStack);
        ClientSettings.registerFrame(new PotionEffectsHudFrame().Y(100.0, 150.0), hudEditorStack, mainStack);
        ClientSettings.registerFrame(new FpsDisplayHudFrame().Y(140.0, 40.0), hudEditorStack, mainStack);
        ClientSettings.registerFrame(new CoordinatesHudFrame().Y(140.0, 70.0), hudEditorStack, mainStack);
        ClientSettings.registerFrame(new ReachDisplayHudFrame().Y(140.0, 110.0), hudEditorStack, mainStack);
        if (ForgeVersion.MC_1_20_6.v()) {
            ClientSettings.registerFrame((Frame)new ScoreboardHudFrame(), hudEditorStack, mainStack);
        }
    }

    public boolean isMainGuiStack() {
        FrameStackManager frameStackManager = this.getActiveStack();
        return frameStackManager.equals(mainStack) || frameStackManager == inevitableStack || frameStackManager instanceof ClickGuiFrameManager;
    }

    public Color getAccentColor() {
        if (Vape.INSTANCE.getClientSettings().guiColor.isRainbowEnabled()) {
            this.rainbowHue = (float)((double)this.rainbowHue - 0.03);
            if (this.rainbowHue <= 0.0f) {
                this.rainbowHue = 1.0f - -this.rainbowHue;
            }
            return ColorUtil.createReadableHsbColor((float)this.rainbowHue, (float)0.9f, (float)1.0f);
        }
        return Vape.INSTANCE.getClientSettings().guiColor.getMutableColor();
    }

    public static void initializeFrames() {
        try {
            ClientSettings.buildFrames();
        }
        finally {
            // initPrimaryMappingTasks() 会死等这个标志（Vape.java 中
            // while (!framesInitialized) 的循环）。任何异常都不能让它保持 false，
            // 否则注入流程会永久停在阶段 23。
            framesInitialized = true;
        }
    }

    private static void buildFrames() {
        for (FrameStackManager frameStackManager : allStacks) {
            frameStackManager.Y().clear();
        }
        inevitableStack.clearPanels();
        if (INSTANCE != null) {
            INSTANCE.inevitableTool = null;
            INSTANCE.inevitableToolChrome = null;
            INSTANCE.inevitableQuery = "";
            INSTANCE.inevitableFavoritesOnly = false;
            INSTANCE.inevitableFavoriteEditor = false;
        }
        allFrames.clear();
        frameCache.clear();
        positionedFrames.clear();
        Vape.INSTANCE.initializeRender();
        ClientSettings.registerHudFrames();
        ClientSettings.registerFrame((Frame)new ActiveModuleStackFrame(), hudEditorStack, mainStack);
        moduleSearchFrame = new ModuleSearchFrame();
        ClientSettings.registerFrame((Frame)moduleSearchFrame, mainStack);
        settingsSearchFrame = new ClientSettingsSearchFrame();
        ClientSettings.registerFrame((Frame)settingsSearchFrame, mainStack);
        ClientSettings.registerFrame((Frame)new ClientSettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new ClientSettingsSectionFrame(), mainStack);
        legitModuleCategoryFrame = new ModuleCategoryFrame(Category.COMBAT);
        ClientSettings.registerFrame((Frame)legitModuleCategoryFrame, mainStack);
        ClientSettings.registerFrame((Frame)new ModuleCategoryFrame(Category.OTHER), mainStack);
        ClientSettings.registerFrame((Frame)new ModuleCategoryFrame(Category.EXTENSION), mainStack);
        ClientSettings.registerFrame((Frame)new ModuleCategoryFrame(Category.RENDER), mainStack);
        ClientSettings.registerFrame((Frame)new ModuleCategoryFrame(Category.UTILITY), mainStack);
        ClientSettings.registerFrame((Frame)new ModuleCategoryFrame(Category.WORLD), mainStack);
        ClientSettings.registerFrame((Frame)new ModuleCategoryFrame(Category.INVENTORY), mainStack);
        ClientSettings.registerFrame((Frame)new ModuleCategoryFrame(Category.MINIGAMES), mainStack);
        ClientSettings.registerFrame((Frame)new VisibleModuleListFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new ProfilesSettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new FrameMacros(), mainStack);
        ClientSettings.registerFrame((Frame)new OnlineFriendsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new QuickActionsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new OnlinePlayerPreviewSettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new TextGuiSettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new OnlineCombatStatsSettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new OnlineRadarSettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new InventoryOverlaySettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new TargetInfoSettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new OnlineActivitySettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new EnemySettingsFrame(), mainStack);
        ClientSettings.registerFrame((Frame)new HotbarSlotRuleItemPickerFrame(), hotbarRuleEditorStack);
        ClientSettings.registerFrame((Frame)ClientSettings.getFrame(HotbarSlotRuleItemPickerFrame.class).getItemListFrame(), hotbarRuleEditorStack);
        ClientSettings.registerFrame((Frame)new PublicProfilesFrame(), publicProfilesStack);
        ClientSettings.registerFrame((Frame)new HudModuleSelectorFrame(), hudEditorStack);
        ClientSettings.registerFrame((Frame)ClientSettings.getFrame(HudModuleSelectorFrame.class).getModuleListPanel(), hudEditorStack);
        ClientSettings.registerFrame((Frame)new HudModuleOverviewFrame(), hudEditorStack);
        ClientSettings.registerFrame((Frame)ClientSettings.getFrame(HudModuleOverviewFrame.class).getModuleList(), hudEditorStack);
        ClientSettings.registerFrame((Frame)new HudEditorReturnToMainLayerFrame(), hudEditorStack);
        ClientSettings.registerFrame((Frame)new HudModuleConfigFrame(), hudEditorStack);
        ClientSettings.registerFrame((Frame)new SessionSpoofFrame(), sessionSpoofStack);
        ClientSettings.registerFrame((Frame)new ProfileSnapshotFrame(), profileSnapshotStack);
        ClientSettings.registerFrame((Frame)new InventoryCleanerPopupFrame(), inventoryCleanerStack);
        ClientSettings.registerFrame((Frame)new InventoryFilterRuleEditorFrame(), inventoryCleanerStack);
        ClientSettings.registerFrame(new InevitableSettingsFrame());
        ClientSettings.registerFrame(new InevitableSearchFrame());
        for (InevitableCategory group : InevitableCategory.values()) {
            if (group.isPrimary()) ClientSettings.registerInevitablePanel(new InevitableModuleFrame(group));
        }
        ClientSettings.registerInevitablePanel(new InevitablePanelFrame(InevitablePanelFrame.Kind.PROFILES));
        ClientSettings.registerInevitablePanel(new InevitablePanelFrame(InevitablePanelFrame.Kind.SETTINGS));
        for (InevitableCategory group : InevitableCategory.values()) {
            if (!group.isPrimary()) ClientSettings.registerInevitablePanel(new InevitableModuleFrame(group));
        }
        frameSnapshot = ImmutableList.copyOf(allFrames);
        ClientSettings.refreshModuleCategoryHeaders();
        VisibleModuleListFrame.e();
        // Pre-arrange the draggable module-category lists (Combat, Movement, VAPE/Favorites, ...)
        // so the very FIRST GUI open already draws them non-overlapping. Every ModuleCategoryFrame
        // is constructed at the SAME hardcoded x/y (ModuleCategoryFrame.java:121-122) and its frame
        // A()/L() (bounding box) comes from the component layout, which FrameComponent.H() defers
        // until the first GL-context render (FrameComponent.java:101-129). Until that layout runs,
        // A()/L() are ~0, so positionFrameIfNeeded() sees zero-size bounds and stacks every list at
        // one spot -> Combat overlaps VAPE. Force the layout pass, then assign a non-overlapping
        // grid, mirroring the state the lists reach after being reduced/cascaded once.
        double gridX = 32.0;
        double gridY = 32.0;
        double rowHeight = 0.0;
        for (Frame frame : allFrames) {
            if (!(frame instanceof ModuleCategoryFrame) || frame instanceof InevitableModuleFrame || !frame.J$src$Z$1eqdghz() || !frame.l$src$Z$193vdc5()) continue;
            frame.l$src$V$1mibm4x();
            if (gridX + frame.A() > (double)Minecraft.G().getScaledWidth()) {
                gridX = 24.0;
                gridY += rowHeight + 8.0;
                rowHeight = 0.0;
            }
            if (frame.L() > rowHeight) {
                rowHeight = frame.L();
            }
            frame.K(gridX);
            frame.S(gridY);
            frame.l$src$V$1mibm4x();
            gridX += frame.A() + 2.0;
        }
        framesInitialized = true;
        if (INSTANCE != null) INSTANCE.showDefaultInevitableSearchIfReady();
    }

    @EventHandler
    public void processPendingFrame(EventPreRenderTick ignoredEvent) {
        if (this.pendingFrame != null) {
            this.activeStack.v(this.pendingFrame);
            this.pendingFrame.s$src$Ljava_util_ArrayList_$1a2240q().forEach(PopupFrame::A$src$V$4ceaf0);
            this.pendingFrame = null;
        }
    }

    public void refreshFrameLayouts() {
        for (FrameStackManager object : allStacks) {
            for (Frame frame : object.Y()) {
                if (!frame.n$src$Z$1fa61uz()) continue;
                frame.j(true);
                frame.H(true);
            }
        }
        if (clickGuiFrameManager != null) {
            for (Frame frame : clickGuiFrameManager.Y()) {
                if (!frame.n$src$Z$1fa61uz()) continue;
                frame.j(true);
                frame.H(true);
            }
        }
        ClientSettings.getFrame(ModuleSearchFrame.class).p();
        ClientSettings.getFrame(HudEditorReturnToMainLayerFrame.class).centerAtTop();
    }

    @Deprecated
    public static void showFrame(Class<? extends Frame> frameClass) {
        ClientSettings.setFrameVisibility(frameClass, true);
    }

    public static <T extends PopupFrame> T createPopup(GuiComponent owner, GuiComponent content, Class<T> popupClass) {
        try {
            Constructor<T> constructor = popupClass.getConstructor(GuiComponent.class, GuiComponent.class);
            PopupFrame popupFrame = (PopupFrame)constructor.newInstance(owner, content);
            ClientSettings.INSTANCE.activeStack.Y().add(popupFrame);
            owner.L$src$Lgg_vape_ui_click_frame_Frame_$1djx6sa().s$src$Ljava_util_ArrayList_$1a2240q().add(popupFrame);
            return (T)popupFrame;
        }
        catch (Exception exception) {
            Vape.logThrowable((Throwable)exception);
            return null;
        }
    }

    public static void closeListDropdowns() {
        for (Frame frame : ClientSettings.INSTANCE.activeStack.Y()) {
            if (!(frame instanceof ListValueDropdownLayer)) continue;
            ((ListValueDropdownLayer)frame).refreshContents();
        }
    }

    public void renderGui() {
        try {
            GuiRenderPrimitives.Y();
            // 其它模组（如 Jade）在 HUD 阶段可能残留 scissor / 深度测试状态，
            // 打开 GUI 时会把我们的面板裁成一小条；这里强制复位再画。
            org.lwjgl.opengl.GL11.glDisable(3089);
            org.lwjgl.opengl.GL11.glDisable(2929);
            gg.vape.utils.render.BufferedGuiRenderPrimitives.scissorRect = null;
            RenderUtils.g();
            RenderUtils.C();
            if (!GuiRenderPrimitives.d()) {
                if (this.blurBackground.getEffectiveValue().booleanValue()) {
                    ShaderGroupRenderStateManager.getInstance().enable();
                } else {
                    ShaderGroupRenderStateManager.getInstance().disable();
                }
            } else {
                ShaderGroupRenderStateManager.getInstance().disable();
                if (this.blurBackground.getEffectiveValue().booleanValue()) {
                    // These are already framebuffer pixels. Applying GUI scale a
                    // second time made the capture too small or out of bounds.
                    this.blurRenderer.setFramebufferDimensions(Minecraft.J(), Minecraft.h());
                    this.blurRenderer.renderBlur(0, 0, 16.0f, 0.0f);
                }
            }
            RectData screenBounds = new RectData(0.0, 0.0, (double)Minecraft.J(), (double)Minecraft.h());
            if (lastScreenRect != null && (screenBounds.e() != lastScreenRect.e() || screenBounds.R() != lastScreenRect.R())) {
                this.refreshFrameLayouts();
            }
            lastScreenRect = screenBounds;
            OpenGlBackendHolder.backend.pushMatrix();
            double guiScale = Vape.INSTANCE.getClientSettings().getGuiScaleFactor();
            OpenGlBackendHolder.backend.scale(guiScale, guiScale, guiScale);
            try {
                UI_EXECUTOR.runPending();
            }
            catch (Throwable throwable) {
                // empty catch block
            }
            this.renderFramesAndNotifications();
            OpenGlBackendHolder.backend.popMatrix();
            RenderUtils.f();
            GuiRenderPrimitives.D();
        }
        catch (Exception exception) {
            Vape.logThrowable((Throwable)exception);
        }
        OpenGlBackendHolder.backend.setColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    public static <T extends Frame> T getFrame(Class<T> frameClass) {
        Frame frame = frameCache.get(frameClass);
        if (frame != null) {
            return (T)frame;
        }
        for (Frame candidate : allFrames) {
            if (!candidate.getClass().getCanonicalName().equals(frameClass.getCanonicalName())) continue;
            frameCache.put(frameClass, candidate);
            return (T)candidate;
        }
        return null;
    }

    private void renderFrame(Frame frame, List<Frame> reverseRenderOrder) {
        if (!frame.V$src$Z$1xhop3l()) return;
        if (frame instanceof HudModuleConfigFrameBase && !HudModuleConfigFrameBase.isHudEditorContext()) return;
        // Auxiliary controls share the GUI palette, but actual HUD widgets
        // retain their configured colors even while being positioned.
        boolean previousScope = InevitableRenderScope.setActive(!this.inputEnabled
                && !(frame instanceof HudModuleFrameBase));
        try {
            frame.c();
            if (this.activeStack instanceof ClickGuiFrameManager && ((ClickGuiFrameManager)this.activeStack).isMainLayerHudFrame(frame)) {
                if (frame instanceof HudModuleFrameBase) {
                    HudModuleFrameBase hud = (HudModuleFrameBase)frame;
                    boolean frontmost = frame.t();
                    if (frontmost) {
                        for (Frame other : reverseRenderOrder) {
                            if (other.equals(frame)) break;
                            if (other.V$src$Z$1xhop3l() && other.t()) frontmost = false;
                        }
                    }
                    hud.setFrontmostOverlay(frontmost);
                }
                return;
            }
            if (frame.t()) {
                boolean frontmost = true;
                for (Frame other : reverseRenderOrder) {
                    if (other.equals(frame)) break;
                    if (other.V$src$Z$1xhop3l() && other.t()) frontmost = false;
                }
                if (frontmost) frame.J();
            }
        } finally {
            InevitableRenderScope.setActive(previousScope);
        }
    }

    public static void markFramePositioned(Frame frame) {
        positionedFrames.add(frame);
    }

    public void onDisable() {
        this.pendingDefaultInevitableSearch = false;
        if (this.activeStack != null) {
            for (Frame frame : new ArrayList<Frame>(this.activeStack.Y())) BindableInputComponent.cancelCapturesInTree(frame);
        }
        if (this.activeStack != inevitableStack) this.switchFrameStack(inevitableStack);
        this.closeInevitableTool();
        this.closeInevitableSearch();
        inevitableStack.closeTransients();
        super.onDisable();
        this.disableBlurShader();
        InvWalkSettingsState.setPressed((KeyBinding)Minecraft.gameSettings().y$src$Lgg_vape_wrapper_impl_KeyBinding_$1hvjjoh(), (boolean)false);
    }

    public void renderHudOverlay() {
        if (this.inputEnabled) {
            try {
                this.renderHudFrames();
            }
            catch (Throwable throwable) {
                // A HUD component error in renderHudFrames must NOT abort the 2D pass:
                // on 1.20.1 this whole pass runs inside GameRenderer.render
                // (EventRender2D.create -> GameRenderer), so an uncaught throw kills the
                // frame's render/composite -> the screen goes black; and it would re-fire
                // every frame (the lag). Log and keep the frame alive.
                Vape.logThrowable(throwable);
            }
            if (GuiRenderPrimitives.d()) {
                try {
                    RenderBatchManager.getInstance().flushGuiBatches(0.0f);
                }
                catch (Throwable throwable) {
                    Vape.logThrowable(throwable);
                }
            }
        }
    }

    private void updateStandaloneState() {
        PublicProfileSettings publicProfileSettings = Vape.INSTANCE.getPublicProfileSettings();
        if (publicProfileSettings.guiStyle.isPersistenceSuppressed()) {
            return;
        }
        UI_EXECUTOR.execute(() -> this.applyStandaloneMode(publicProfileSettings));
    }

    public void arrangeFrameGrid() {
        double x = 32.0;
        double y = 32.0;
        double rowHeight = 0.0;
        for (Frame frame : frameSnapshot) {
            if (InevitableFrameStack.isPanel(frame) || !frame.J$src$Z$1eqdghz() || !frame.l$src$Z$193vdc5()) continue;
            if (x + frame.A() > (double)Minecraft.G().getScaledWidth()) {
                x = 24.0;
                y += rowHeight + 8.0;
                rowHeight = 0.0;
            }
            if (frame.L() > rowHeight) {
                rowHeight = frame.L();
            }
            frame.K(x);
            frame.S(y);
            frame.l$src$V$1mibm4x();
            x += frame.A() + 2.0;
        }
    }

    public static void clearPositionedFrames() {
        positionedFrames.clear();
    }

    public void replaceFrame(Frame frame, Frame replacement) {
        this.activeStack.R(frame, replacement);
    }

    protected Bendable C$src$Lgg_vape_unmap_Bendable_$1we4j6l() {
        return new ClientSettingsGuiBindBendable((Mod)this);
    }

    public static List<Frame> getAllFrames() {
        return allFrames;
    }

    public ClientSettings() {
        super("GUI", 161, 0, Category.NONE, "Shift click any module button to bind it to a key.\n(You can shift click this to bind the GUI)\nHold TAB to view modules binds.");
        this.guiBindIndicator = BooleanValue.create((Object)((Object)this), (String)"GUI bind indicator", (boolean)true, (String)"Displays a message indicating your GUI keybind upon injecting.\nI.E. \"Press RSHIFT to open GUI\"");
        this.smoothFont = new ClientSettingsBooleanValue((Object)this, "Smooth Font", true);
        this.showTooltips = BooleanValue.create((Object)((Object)this), (String)"Show tooltips", (boolean)true, (String)"Toggles visibility of these");
        this.rainbowSpeed = NumberValue.create((Object)((Object)this), (String)"Rainbow speed", (String)"#.#", (String)"", (double)0.1, (double)1.0, (double)10.0, (double)0.1, (String)"Adjusts the speed of rainbow values");
        this.language = (ModeValue)ModeValue.create((Object)((Object)this), (String)"Language", (ModeSelection)FontSelector.j, (ModeSelection[])new ModeSelection[]{FontSelector.j, FontSelector.c}).setResettable(false);
        this.showLegitMode = BooleanValue.create((Object)((Object)this), (String)"Show legit mode", (boolean)true, (String)"Shows the button to switch to the legit mod menu");
        this.showEnabledCount = BooleanValue.create((Object)((Object)this), (String)"Show enabled count", (boolean)true, (String)"Shows the number of enabled modules in the standalone gui");
        this.blurRenderer = new BlurRegionRenderer(0, 0);
        this.activeStack = inevitableStack;
        this.returnMainStack = inevitableStack;
        this.framesToUpdate = new HashSet<Frame>(allFrames);
        INSTANCE = this;
        this.floatingSearchBarMode = new ModeOption("Floating", 0.8);
        this.integratedSearchBarMode = new ModeOption("Integrated", 0.8);
        this.noSearchBarMode = new ModeOption("None", 0.8);
        this.searchBarStyle = ModeValue.create((Object)((Object)this), (String)"Search bar style", (String)"Switch between search bar styles", (ModeSelection)this.floatingSearchBarMode, (ModeSelection[])new ModeSelection[]{this.integratedSearchBarMode, this.noSearchBarMode, this.floatingSearchBarMode});
        PublicProfileSettings publicProfileSettings = Vape.INSTANCE.getPublicProfileSettings();
        publicProfileSettings.notifications.addDependentValues(new Value[]{publicProfileSettings.toggleAlerts});
        publicProfileSettings.notifications.addDependentValues(new Value[]{publicProfileSettings.profileSwitchNotifications});
        publicProfileSettings.notifications.addDependentValues(new Value[]{publicProfileSettings.friendNotifications});
        this.searchBarStyle.addChangeListener(ClientSettings::onSearchBarStyleChanged);
        this.addValue(new Value[]{this.blurBackground, this.multiKeybinding, this.guiBindIndicator, this.showTooltips, this.rainbowSpeed, this.searchBarStyle});
    }

    public void disableBlurShader() {
        ShaderGroupRenderStateManager.getInstance().disable();
    }

    /** A temporary floating search does not overwrite the user's saved style. */
    public boolean isFloatingSearchActive() {
        return this.forcedLegacySearch || this.floatingSearchBarMode.isSelected();
    }

    /** Compatibility entry points now stay inside the Inevitable experience. */
    public void openClassicSearch() { this.openInevitableSearch(); }
    public void openClassicTools(Class<? extends Frame> frameClass) {
        if (frameClass == null) this.switchFrameStack(inevitableStack);
        else this.openInevitableTool(frameClass);
    }
    public void openClassicModule(Mod module) { this.openInevitableModule(module); }

    public void setInevitableQuery(String query) {
        this.inevitableQuery = query == null ? "" : query;
        this.refreshInevitableFilter();
    }

    public boolean isInevitableFavoritesOnly() { return this.inevitableFavoritesOnly; }
    public boolean isInevitableFavoriteEditor() { return this.inevitableFavoriteEditor; }

    public void toggleInevitableFavorites() {
        this.inevitableFavoritesOnly = !this.inevitableFavoritesOnly;
        this.refreshInevitableFilter();
    }

    public void refreshInevitableFilter() {
        for (Frame frame : allFrames) {
            if (frame instanceof InevitableModuleFrame) {
                ((InevitableModuleFrame)frame).setFilter(this.inevitableQuery, this.inevitableFavoritesOnly);
            }
        }
    }

    private void showInevitableSearch(InevitableSearchFrame search) {
        // Refocusing an already-open search should not undo a user's drag.
        if (!search.V$src$Z$1xhop3l() || !inevitableStack.Y().contains(search)) {
            search.positionOnOpen();
        }
        search.t(true, false);
        inevitableStack.q(search);
        inevitableStack.v(search);
    }

    /** Wait for the main stack and its frames without interrupting another view or input. */
    private void showDefaultInevitableSearchIfReady() {
        if (!this.pendingDefaultInevitableSearch || this.inputEnabled
                || this.activeStack != inevitableStack || this.inevitableTool != null) return;
        InevitableSearchFrame search = ClientSettings.getFrame(InevitableSearchFrame.class);
        if (search == null) return;
        this.showInevitableSearch(search);
        this.pendingDefaultInevitableSearch = false;
    }

    public void openInevitableSearch() {
        if (this.activeStack != inevitableStack) this.switchFrameStack(inevitableStack);
        this.closeInevitableTool();
        InevitableSearchFrame search = ClientSettings.getFrame(InevitableSearchFrame.class);
        if (search == null) return;
        if (this.inevitableFavoritesOnly) {
            this.inevitableFavoritesOnly = false;
            this.refreshInevitableFilter();
        }
        // Repeated Ctrl-F refocuses the existing query. Closing the search
        // explicitly is what clears it.
        this.pendingDefaultInevitableSearch = false;
        this.showInevitableSearch(search);
        search.focus();
    }

    public void closeInevitableSearch() {
        this.pendingDefaultInevitableSearch = false;
        InevitableSearchFrame search = ClientSettings.getFrame(InevitableSearchFrame.class);
        if (search != null) {
            inevitableStack.closePanelPopups(search);
            inevitableStack.closeEditorTree(search);
            search.reset();
            search.t(false, false);
            inevitableStack.m(search);
        }
        this.setInevitableQuery("");
    }

    /** Show a real controller inside the new stack, with its own consistent back control. */
    public void openInevitableTool(Class<? extends Frame> frameClass) {
        if (frameClass == null) return;
        if (this.activeStack != inevitableStack) this.switchFrameStack(inevitableStack);
        Frame frame = frameClass == ClientSettingsFrame.class
                ? ClientSettings.getFrame(InevitableSettingsFrame.class) : ClientSettings.getFrame(frameClass);
        if (frame == null) return;
        if (this.inevitableTool == frame) { this.closeInevitableTool(); return; }
        this.closeInevitableTool();
        this.closeInevitableSearch();
        if (frame instanceof ProfilesSettingsFrame) ProfilesSettingsFrame.refreshProfileList();
        if (frame instanceof OnlineFriendsFrame) ((OnlineFriendsFrame)frame).refreshOnlineData();
        if (frame instanceof VisibleModuleListFrame) {
            this.previousVisibilityEditMode = moduleSearchActive;
            this.inevitableFavoriteEditor = true;
            moduleSearchActive = true;
            ClientSettings.refreshModuleCategoryHeaders();
            VisibleModuleListFrame.e();
        }
        this.inevitableTool = frame;
        frame.t(true, false);
        frame.H(true);
        double scale = Vape.INSTANCE.getClientSettings().getGuiScaleFactor();
        double width = scale > 0.0 ? Minecraft.J() / (2.0 * scale) : 400.0;
        double height = scale > 0.0 ? Minecraft.h() / (2.0 * scale) : 300.0;
        frame.t(Math.max(40.0, height - 60.0));
        frame.M(Math.max(0.0, (width - frame.A()) / 2.0), Math.max(30.0, (height - Math.min(frame.L(), height - 60.0)) / 2.0));
        frame.l$src$V$1mibm4x();
        inevitableStack.q(frame);
        inevitableStack.v(frame);
        this.inevitableToolChrome = new InevitableToolChromeFrame(frame);
        inevitableStack.q(this.inevitableToolChrome);
    }

    public void closeInevitableTool() {
        Frame frame = this.inevitableTool;
        if (frame == null) return;
        if (frame instanceof ProfilesSettingsFrame) ((ProfilesSettingsFrame)frame).closePopupAndDiscardDraft();
        if (frame instanceof OnlineFriendsFrame) {
            // The legacy helper clears the owner's popup list. Close nested
            // editors first while their ownership links are still available.
            inevitableStack.closePanelPopups(frame);
            ((OnlineFriendsFrame)frame).closeAllPopups();
        }
        if (frame instanceof gg.vape.ui.click.frame.SettingsSubpageFrame) {
            gg.vape.ui.click.frame.SettingsSubpageFrame subpage = (gg.vape.ui.click.frame.SettingsSubpageFrame)frame;
            subpage.K$src$V$qg5iru();
            if (subpage.H$src$Lgg_vape_ui_click_frame_CenteredPopupFrame_$1qmombx() != null) subpage.p();
        }
        BindableInputComponent.cancelCapturesInTree(frame);
        inevitableStack.closePanelPopups(frame);
        inevitableStack.closeEditorTree(frame);
        frame.t(false, false);
        inevitableStack.m(frame);
        if (this.inevitableToolChrome != null) inevitableStack.m(this.inevitableToolChrome);
        this.inevitableToolChrome = null;
        this.inevitableTool = null;
        if (this.inevitableFavoriteEditor) {
            this.inevitableFavoriteEditor = false;
            moduleSearchActive = this.previousVisibilityEditMode;
            ClientSettings.refreshModuleCategoryHeaders();
            this.refreshInevitableFilter();
        }
        activeComponent = null;
        this.showDefaultInevitableSearchIfReady();
    }

    public void openInevitableModule(Mod module) {
        if (module == null) return;
        if (this.activeStack != inevitableStack) this.switchFrameStack(inevitableStack);
        this.closeInevitableTool();
        this.closeInevitableSearch();
        this.inevitableFavoritesOnly = false;
        this.refreshInevitableFilter();
        inevitableStack.syncModules();
        InevitableCategory group = InevitableCategory.forModule(module.getCategory().getName(), module.getName());
        for (Frame frame : allFrames) {
            if (!(frame instanceof InevitableModuleFrame) || ((InevitableModuleFrame)frame).group() != group) continue;
            InevitableModuleFrame panel = (InevitableModuleFrame)frame;
            if (panel.q()) panel.w();
            gg.vape.ui.click.component.module.ModuleComponent row = panel.W(module);
            if (row == null) return;
            panel.t(true, false);
            row.setVisible(true);
            if (!row.isExpanded()) row.expandValueComponents();
            panel.l$src$V$1mibm4x();
            inevitableStack.v(panel);
            return;
        }
    }

    public void openHudEditor() {
        HudModuleSelectorFrame selector = ClientSettings.getFrame(HudModuleSelectorFrame.class);
        HudModuleOverviewFrame overview = ClientSettings.getFrame(HudModuleOverviewFrame.class);
        if (HudModuleSelectorFrame.overviewVisible) {
            if (overview != null) overview.getModuleList().refreshFavorites();
        } else if (selector != null) {
            selector.getModuleListPanel().refreshModules();
        }
        this.switchFrameStack(hudEditorStack);
    }

    public void returnToMainGui() {
        FrameStackManager destination = this.returnMainStack;
        this.switchFrameStack(destination == null ? inevitableStack : destination);
    }

    public void switchFrameStack(FrameStackManager frameStackManager) {
        if (frameStackManager == null) return;
        if (frameStackManager == mainStack || frameStackManager == clickGuiFrameManager) frameStackManager = inevitableStack;
        FrameStackManager previous = this.activeStack;
        if ((previous == inevitableStack || previous == mainStack || previous instanceof ClickGuiFrameManager)
                && frameStackManager != inevitableStack && frameStackManager != mainStack
                && !(frameStackManager instanceof ClickGuiFrameManager)) {
            this.returnMainStack = previous;
        }
        if (frameStackManager == inevitableStack) this.forcedLegacySearch = false;
        if (previous != null && previous != frameStackManager) {
            for (Frame frame : new ArrayList<Frame>(previous.Y())) BindableInputComponent.cancelCapturesInTree(frame);
        }
        if (previous == inevitableStack && frameStackManager != previous) inevitableStack.closeTransients();
        this.removeClosedPopups();
        activeComponent = null;
        activeTooltips = null;
        FrameStackManager frameStackManager2 = this.activeStack;
        if (frameStackManager2 instanceof ClickGuiFrameManager) {
            ClickGuiFrameManager clickGuiFrameManager = (ClickGuiFrameManager)frameStackManager2;
            if (clickGuiFrameManager.getMainFrame() != null) {
                clickGuiFrameManager.getMainFrame().closeActiveOverlay();
            }
            clickGuiFrameManager.closeSidecar();
        }
        for (Frame frame : allFrames) {
            if (!(frame instanceof HudModuleFrameBase)) continue;
            HudModuleFrameBase hudModuleFrameBase = (HudModuleFrameBase)frame;
            hudModuleFrameBase.setHudEditorSelected(false);
            hudModuleFrameBase.hideEditorControls();
            AnchoredHudModuleConfigFrame anchoredHudModuleConfigFrame = hudModuleFrameBase.getAnchoredSettingsFrameInternal();
            if (frameStackManager2 != null) {
                frameStackManager2.m((Frame)anchoredHudModuleConfigFrame);
            }
            frameStackManager.m((Frame)anchoredHudModuleConfigFrame);
        }
        this.activeStack = frameStackManager;
        for (Frame frame : frameStackManager.Y()) {
            if (!frame.n$src$Z$1fa61uz()) continue;
            frame.b$src$V$1f3kin7();
        }
        this.showDefaultInevitableSearchIfReady();
    }

    public void setInputEnabled(boolean inputEnabled) {
        boolean opening = this.inputEnabled && !inputEnabled;
        this.inputEnabled = inputEnabled;
        if (inputEnabled) this.pendingDefaultInevitableSearch = false;
        else if (opening) {
            this.pendingDefaultInevitableSearch = true;
            this.showDefaultInevitableSearchIfReady();
        }
    }

    public FrameStackManager getActiveStack() {
        return this.activeStack;
    }

    public void onTick() {
        if (!this.initialized) {
            this.initialized = true;
            Vape.INSTANCE.getPublicProfileSettings().guiStyle.addChangeListener(this::onStandaloneModeChanged);
            this.updateStandaloneState();
        }
        try {
            if (Minecraft.currentScreen().getObject() != null) {
                if (Minecraft.currentScreen().isInstance(MappedClasses.u5) && this.getBind().areBoundInputsDown() && this.inputEnabled) {
                    this.toggle();
                    this.switchFrameStack(sessionSpoofStack);
                } else if (this.inputEnabled || !this.getBind().areBoundInputsDown()) {
                    // empty if block
                }
                if (this.activeStack.equals(sessionSpoofStack) && !Minecraft.currentScreen().isInstance(MappedClasses.u5)) {
                    this.returnToMainGui();
                }
            } else if (!this.inputEnabled) {
                if (ForgeVersion.MC_1_16_5.d()) {
                    if (Minecraft.s().Z()) {
                        this.toggle();
                        return;
                    }
                } else if (Minecraft.a()) {
                    this.toggle();
                    return;
                }
            }
            if (activeComponent != null && !activeComponent.V$src$Z$1xhop3l()) {
                activeComponent = null;
            }
            this.framesToUpdate.clear();
            this.framesToUpdate.addAll(allFrames);
            this.framesToUpdate.addAll(this.activeStack.Y());
            if (ClientSettings.INSTANCE.inputEnabled) {
                for (Frame frame : allFrames) {
                    if (!(frame instanceof HudSettingsFrameBase)) continue;
                    this.framesToUpdate.add(frame);
                }
            }
            for (Frame frame : this.framesToUpdate) {
                try {
                    frame.T$src$V$1wse0de();
                }
                catch (Exception exception) {
                    Vape.debugLog((String)("" + frame.getName()));
                    Vape.logThrowable((Throwable)exception);
                }
            }
        }
        catch (Exception exception) {
            Vape.logThrowable((Throwable)exception);
        }
    }

    public void u(EventKeyPress eventKeyPress) {
        super.u(eventKeyPress);
        if (!this.inputEnabled) {
            if (eventKeyPress.getKey() == 27 && eventKeyPress.isDown()) {
                ClickGuiFrameManager clickGuiFrameManager;
                this.inputEnabled = true;
                this.setEnabled(false);
                if (this.activeStack instanceof ClickGuiFrameManager && (clickGuiFrameManager = (ClickGuiFrameManager)this.activeStack).getOverlaySelector() != null && clickGuiFrameManager.getOverlaySelector().V$src$Z$1xhop3l()) {
                    clickGuiFrameManager.showLayer(ClickGuiLayer.MAIN);
                }
                if (!this.getActiveStack().equals(sessionSpoofStack)) {
                    Minecraft.F$src$V$aoypvc();
                }
            }
            eventKeyPress.setCancelled(true);
        }
    }

    public static boolean isHudEditorStack() {
        return INSTANCE.getActiveStack().equals(hudEditorStack);
    }

    static {
        allFrames = new ArrayList<Frame>();
        allStacks = new ArrayList<FrameStackManager>();
        mainStack = new FrameStackManager();
        inevitableStack = new InevitableFrameStack();
        hudEditorStack = new FrameStackManager();
        publicProfilesStack = new FrameStackManager();
        clickGuiFrameManager = new ClickGuiFrameManager();
        hotbarRuleEditorStack = new FrameStackManager();
        sessionSpoofStack = new FrameStackManager();
        profileSnapshotStack = new FrameStackManager();
        inventoryCleanerStack = new FrameStackManager();
        UI_EXECUTOR = new ThreadBoundExecutor();
        positionedFrames = new HashSet();
        frameCache = new HashMap();
    }
}
