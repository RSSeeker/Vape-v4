#!/usr/bin/env python3
"""Exercise the real search/layout and extracted ClientSettings UI methods headlessly.

The fixture supplies Minecraft, rendering and input doubles; it is not an
in-game render or native-input test. ClientSettings methods are extracted from
production so the tests cover its actual open, close and navigation wiring.
"""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]


def extract_method(source, signature):
    start = source.index(signature)
    opening = source.index("{", start)
    depth = 0
    for i in range(opening, len(source)):
        if source[i] == "{":
            depth += 1
        elif source[i] == "}":
            depth -= 1
            if depth == 0:
                return source[start:i + 1]
    raise ValueError("unclosed method: " + signature)


STUBS = {
    "org/jetbrains/annotations/UnmodifiableView.java": """package org.jetbrains.annotations; public @interface UnmodifiableView {}""",
    "com/google/common/collect/ImmutableList.java": """package com.google.common.collect;
import java.util.*; public class ImmutableList<E> extends ArrayList<E> {
    public static <E> ImmutableList<E> of(){return new ImmutableList<E>();}
    public static <E> ImmutableList<E> copyOf(Collection<? extends E> c){ImmutableList<E> a=new ImmutableList<E>();a.addAll(c);return a;}
}""",
    "com/google/gson/JsonElement.java": """package com.google.gson; public class JsonElement {
    public boolean isJsonObject(){return this instanceof JsonObject;} public boolean isJsonNull(){return false;}
    public JsonObject getAsJsonObject(){return (JsonObject)this;} public JsonArray getAsJsonArray(){return (JsonArray)this;}
    public String getAsString(){return toString();} public boolean getAsBoolean(){return Boolean.parseBoolean(getAsString());}
}""",
    "com/google/gson/JsonArray.java": """package com.google.gson; import java.util.*; public class JsonArray extends JsonElement {
    private final List<JsonElement> values=new ArrayList<JsonElement>(); public int size(){return values.size();}
    public void add(JsonElement e){values.add(e);} public JsonElement get(int i){return values.get(i);}
}""",
    "com/google/gson/JsonObject.java": """package com.google.gson; import java.util.*; public class JsonObject extends JsonElement {
    private final Map<String,JsonElement> values=new HashMap<String,JsonElement>();
    public void addProperty(String k,String v){values.put(k,new Primitive(v));} public void addProperty(String k,boolean v){values.put(k,new Primitive(String.valueOf(v)));}
    public JsonElement get(String k){return values.get(k);} private static class Primitive extends JsonElement {
        private final String value; Primitive(String v){value=v;} @Override public String getAsString(){return value;}
    }
}""",
    "func/skidline/RectData.java": """package func.skidline; public class RectData {
    private final double x,y,w,h; public RectData(double x,double y,double w,double h){this.x=x;this.y=y;this.w=w;this.h=h;}
    public double o(){return x;} public double W(){return y;} public double e(){return w;} public double R(){return h;}
    public boolean J(double a,double b){return a>=x && a<=x+w && b>=y && b<=y+h;}
}""",
    "gg/vape/Vape.java": """package gg.vape; public class Vape {
    public static final Vape INSTANCE=new Vape(); public final Settings settings=new Settings();
    public Settings getClientSettings(){return settings;} public static void debugLog(String s){} public static void logThrowable(Throwable t){throw new RuntimeException(t);}
    public static class Settings {public double scale=1.0; public double getGuiScaleFactor(){return scale;}}
}""",
    "gg/vape/module/Mod.java": """package gg.vape.module; public class Mod {
    private boolean enabled; public void toggle(){enabled=!enabled;if(!enabled)onDisable();}
    public boolean isEnabled(){return enabled;} public void onDisable(){}
}""",
    "gg/vape/mapping/MappedClasses.java": """package gg.vape.mapping; public class MappedClasses {public static Class<?> u5=String.class;}""",
    "gg/vape/wrapper/impl/KeyBinding.java": """package gg.vape.wrapper.impl; public class KeyBinding {}""",
    "gg/vape/wrapper/impl/ForgeVersion.java": """package gg.vape.wrapper.impl; public class ForgeVersion {
    public static final ForgeVersion MC_1_16_5=new ForgeVersion(); public boolean d(){return false;}
}""",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl; public class Minecraft {
    public static int width=1600,height=900; public static final Screen screen=new Screen(); public static final Settings settings=new Settings();
    public static int J(){return width;} public static int h(){return height;} public static void R(){} public static Screen currentScreen(){return screen;}
    public static Settings gameSettings(){return settings;} public static class Screen {public Object value;public Object getObject(){return value;}public boolean isInstance(Class<?> c){return c.isInstance(value);}}
    public static class Settings {public boolean chat=true; public boolean m$src$Z$1s8ei5l(){return chat;}public void P(boolean b){chat=b;}
        public KeyBinding y$src$Lgg_vape_wrapper_impl_KeyBinding_$1hvjjoh(){return new KeyBinding();}}
}""",
    "gg/vape/module/blatant/invwalk/InvWalkSettingsState.java": """package gg.vape.module.blatant.invwalk; import gg.vape.wrapper.impl.KeyBinding; public class InvWalkSettingsState {public static void setPressed(KeyBinding k,boolean b){}}""",
    "gg/vape/input/KeyboardInput.java": """package gg.vape.input; public class KeyboardInput {public static boolean ctrl;public static boolean isKeyDown(int k){return ctrl && (k==162 || k==163);}}""",
    "gg/vape/event/impl/EventKeyPress.java": """package gg.vape.event.impl; public class EventKeyPress {private final int key;private final boolean down;public EventKeyPress(int k,boolean d){key=k;down=d;}public int getKey(){return key;}public boolean isDown(){return down;}}""",
    "gg/vape/ui/click/MousePosition.java": """package gg.vape.ui.click; public class MousePosition {public final int O,H;public MousePosition(int x,int y){O=x;H=y;}}""",
    "gg/vape/ui/click/MouseClickButton.java": """package gg.vape.ui.click; public enum MouseClickButton {LEFT_CLICK,RIGHT_CLICK,MIDDLE_CLICK}""",
    "gg/vape/ui/click/MouseButton.java": """package gg.vape.ui.click; public enum MouseButton {LEFT_CLICK,RIGHT_CLICK,MIDDLE_CLICK;
    public static MouseButton A(int i){return values()[i];} public MouseClickButton G(){return MouseClickButton.values()[ordinal()];}}
""",
    "gg/vape/ui/click/GuiMouseEvent.java": """package gg.vape.ui.click; public class GuiMouseEvent {private final int x,y;private final MouseButton button;private boolean cancelled;
    public GuiMouseEvent(int x,int y,MouseButton b){this.x=x;this.y=y;button=b;}public int getX(){return x;}public int getY(){return y;}
    public MouseButton getAction(){return button;}public boolean fire(){return false;}public boolean isCancelled(){return cancelled;}public void setCancelled(boolean b){cancelled=b;}}
""",
    "gg/vape/ui/click/GuiMouseListener.java": """package gg.vape.ui.click; import java.awt.Point; public interface GuiMouseListener {boolean Q(Point p);void g(Point p,MouseClickButton b);}""",
    "gg/vape/utils/render/RenderUtils.java": """package gg.vape.utils.render; import gg.vape.ui.click.MousePosition; public class RenderUtils {
    public static MousePosition mouse=new MousePosition(0,0);public static MousePosition h(){return mouse;}}
""",
    "gg/vape/utils/render/GuiRenderPrimitives.java": """package gg.vape.utils.render; import java.awt.Color; public class GuiRenderPrimitives {public static void F(String s,double x,double y,double w,double h,Color c){}}""",
    "gg/vape/ui/click/component/GuiClickListener.java": """package gg.vape.ui.click.component; public interface GuiClickListener {void onPrimaryClick();default void onSecondaryClick(){}}""",
    "gg/vape/ui/click/component/GuiComponent.java": """package gg.vape.ui.click.component;
import func.skidline.RectData; import gg.vape.ui.click.*; import gg.vape.ui.click.frame.*; import gg.vape.utils.render.RenderUtils;
import java.awt.Color; import java.util.*;
public class GuiComponent {
    private double x,y,width,height,explicitWidth=-1,explicitHeight=-1; private boolean useWidth,useHeight,visible=true;
    private GuiMouseEvent last; private final List<GuiComponent> children=new ArrayList<GuiComponent>();
    public double x(){return 0;} public double C(){return 0;} public double A(){return useWidth?width:Math.max(width,x());}
    public double L(){return useHeight?height:Math.max(height,C());} public double t$src$D$1x9zexg(){return L();}
    public double G$src$D$1b2f02a(){return x;} public double n(){return y;} public void K(double v){x=v;} public void S(double v){y=v;}
    public void o(double v){width=v;if(explicitWidth==-1)explicitWidth=v;} public void Y(double v){height=v;if(explicitHeight==-1)explicitHeight=v;}
    public double getExplicitWidth(){return explicitWidth;} public double getExplicitHeight(){return explicitHeight;}
    public void setUseExplicitWidth(boolean b){useWidth=b;} public void setUseExplicitHeight(boolean b){useHeight=b;}
    public void setExplicitWidth(double v){width=explicitWidth=v;} public void setExplicitHeight(double v){height=explicitHeight=v;}
    public boolean V$src$Z$1xhop3l(){return visible;} public void setVisible(boolean b){visible=b;}
    public List<GuiComponent> f(){return children;} public void addChildren(GuiComponent... c){children.addAll(Arrays.asList(c));}
    public void setParentHeader(FrameHeaderComponent h){} public boolean isRemovable(){return true;}
    public void i$src$V$c9opdk(){} public GuiComponent setDisabledOverlayColor(Color c){return this;}
    public GuiComponent w(String s){return this;} public void I(){} public void F(){} public void u(){} public void H(){} public void g(GuiMouseEvent e){}
    public RectData getBounds(){return new RectData(x,y,A(),L());} public boolean w$src$Z$e457mb(){MousePosition p=RenderUtils.h();return getBounds().J(p.O,p.H);}
    public List<GuiMouseListener> getMouseListeners(){return Collections.emptyList();} public List<GuiMouseListener> getGlobalMouseListeners(){return Collections.emptyList();}
    public void e(GuiMouseEvent e){}
    public void dispatchMouseEvent(GuiMouseEvent e){
        if(e==last || e.isCancelled())return; last=e;
        ArrayList<GuiComponent> c=new ArrayList<GuiComponent>(f());Collections.reverse(c);
        for(GuiComponent child:c){
            if(!child.V$src$Z$1xhop3l() || !child.w$src$Z$e457mb())continue;
            if(this instanceof FrameComponent && ((FrameComponent)this).j$src$Lgg_vape_ui_click_frame_FrameHeaderComponent_$175vsfc()!=null
                && ((FrameComponent)this).j$src$Lgg_vape_ui_click_frame_FrameHeaderComponent_$175vsfc().w$src$Z$e457mb()
                && !(child instanceof FrameHeaderComponent))continue;
            child.dispatchMouseEvent(e); if(!(child instanceof FrameHeaderComponent))return;
        }
        g(e);
    }
}""",
    "gg/vape/ui/click/component/GlyphIconComponent.java": """package gg.vape.ui.click.component; import gg.vape.ui.click.*; import java.awt.Color;
public class GlyphIconComponent extends GuiComponent {private final String icon;private GuiClickListener listener;
    public GlyphIconComponent(String s,double iw,double ih,double w,double h,Color c,Color hc,Color outline){icon=s;o(w);Y(h);}
    public String getIconResource(){return icon;}public void setCenterHorizontally(boolean b){}public void setCenterVertically(boolean b){}
    public void setClickListener(GuiClickListener l){listener=l;}public void dispatchPrimaryClick(){if(listener!=null)listener.onPrimaryClick();}
    @Override public void g(GuiMouseEvent e){if(e.getAction()==MouseButton.LEFT_CLICK)dispatchPrimaryClick();}}
""",
    "gg/vape/ui/click/component/TextInputComponentBase.java": """package gg.vape.ui.click.component; import gg.vape.module.none.ClientSettings; import gg.vape.ui.click.*; import java.awt.Color;
public class TextInputComponentBase extends GuiComponent {private String text=\"\"; public int focuses; private final GlyphIconComponent action;
    public TextInputComponentBase(){action=new GlyphIconComponent(\"newadd\",8,8,12,12,null,null,null);action.setVisible(false);addChildren(action);}
    public void requestFocus(){focuses++;ClientSettings.activeComponent=this;}public void setTextColor(Color c){}public void setText(String s){text=s;}public String getText(){return text;}
    @Override public void g(GuiMouseEvent e){if(getBounds().J(e.getX(),e.getY())){if(e.getAction()==MouseButton.RIGHT_CLICK)text=\"\";ClientSettings.activeComponent=this;}
        else if(ClientSettings.activeComponent!=null){if(ClientSettings.activeComponent==this)ClientSettings.activeComponent=null;}else ClientSettings.activeComponent=this;}}
""",
    "gg/vape/ui/click/component/input/SmallTextInputComponent.java": """package gg.vape.ui.click.component.input; import gg.vape.ui.click.component.TextInputComponentBase;
public class SmallTextInputComponent extends TextInputComponentBase {public SmallTextInputComponent(String s){}@Override public double x(){return 110;}@Override public double C(){return 20;}}
""",
    "gg/vape/ui/click/component/input/BindableInputComponent.java": """package gg.vape.ui.click.component.input; import gg.vape.ui.click.component.GuiComponent; public class BindableInputComponent extends GuiComponent {public static void cancelCapturesInTree(GuiComponent c){}}""",
    "gg/vape/ui/click/component/gui/TextButton.java": """package gg.vape.ui.click.component.gui; import gg.vape.ui.click.component.GuiComponent; public class TextButton extends GuiComponent {
    public TextButton(){setVisible(false);}public void dispatchPrimaryClick(){}}
""",
    "gg/vape/ui/click/frame/FrameComponent.java": """package gg.vape.ui.click.frame; import gg.vape.ui.click.component.GuiComponent; public class FrameComponent extends GuiComponent {
    protected FrameHeaderComponent header; public FrameHeaderComponent j$src$Lgg_vape_ui_click_frame_FrameHeaderComponent_$175vsfc(){return header;}public void R(double x,double y){}}
""",
    "gg/vape/ui/click/frame/Frame.java": """package gg.vape.ui.click.frame;
import com.google.gson.JsonObject; import gg.vape.ui.click.*;import gg.vape.ui.click.component.GuiComponent;import gg.vape.ui.click.component.gui.TextButton;import gg.vape.ui.click.layout.ComponentLayout;
import java.util.*; public class Frame extends FrameComponent {
    public double K=300; private final ComponentLayout layout=new ComponentLayout(this); private final List<PopupFrame> popups=new ArrayList<PopupFrame>();
    private final TextButton closeButton=new TextButton();public int clicks,loadCalls;public String name=\"Frame\";
    public ComponentLayout l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij(){return layout;}
    @Override public List<GuiComponent> f(){return layout.c();} @Override public double x(){return layout.C();}@Override public double C(){return layout.y();}
    public void h(GuiComponent c,Object... a){layout.o(c,a);l$src$V$1mibm4x();}public void Y(FrameHeaderComponent h){header=h;h(h,\"wrap\");}
    public void l$src$V$1mibm4x(){layout.L();layout.p();}public void H(boolean b){l$src$V$1mibm4x();}
    public void M(double x,double y){K(Math.floor(x));S(Math.floor(y));l$src$V$1mibm4x();}
    public void t(boolean b,boolean animate){setVisible(b);}public void t(double d){K=d;}public void L(boolean a,boolean b){}public void Y(boolean b){}
    public double getComponentHeight(){return L();}public void A$src$V$4ceaf0(){}public String getName(){return name;}public void z(boolean b){}
    public boolean n$src$Z$1fa61uz(){return false;}public void b$src$V$1f3kin7(){}public void U(){}
    public ArrayList<PopupFrame> s$src$Ljava_util_ArrayList_$1a2240q(){return new ArrayList<PopupFrame>(popups);}
    public TextButton t$src$Lgg_vape_ui_click_component_gui_TextButton_$p5ute3(){return closeButton;}
    public boolean G(double x,double y){return getBounds().J(x,y);} @Override public void g(GuiMouseEvent e){clicks++;}
    public JsonObject Z(){JsonObject o=new JsonObject();o.addProperty(\"title\",getName());return o;}public void t(JsonObject o){loadCalls++;}
}""",
    "gg/vape/ui/click/frame/PopupFrame.java": """package gg.vape.ui.click.frame; public class PopupFrame extends Frame {public Frame Q$src$Lgg_vape_ui_click_frame_Frame_$1y8ivjg(){return this;}}""",
    "gg/vape/ui/click/frame/CollapsibleFrame.java": """package gg.vape.ui.click.frame; public class CollapsibleFrame extends Frame {public void w(){}}""",
    "gg/vape/ui/click/frame/CenteredPopupFrame.java": """package gg.vape.ui.click.frame; public class CenteredPopupFrame extends Frame {}""",
    "gg/vape/ui/click/frame/SettingsSubpageFrame.java": """package gg.vape.ui.click.frame; public class SettingsSubpageFrame extends Frame {
    public void K$src$V$qg5iru(){}public CenteredPopupFrame H$src$Lgg_vape_ui_click_frame_CenteredPopupFrame_$1qmombx(){return null;}public void p(){}}
""",
    "gg/vape/ui/click/frame/impl/ModuleCategoryFrame.java": """package gg.vape.ui.click.frame.impl; import gg.vape.ui.click.frame.Frame; public class ModuleCategoryFrame extends Frame {}""",
    "gg/vape/ui/click/frame/impl/ModuleSearchFrame.java": """package gg.vape.ui.click.frame.impl; import gg.vape.ui.click.frame.Frame;import gg.vape.ui.click.component.input.SmallTextInputComponent;
public class ModuleSearchFrame extends Frame {public Header n$src$Lgg_vape_ui_click_frame_impl_ModuleSearchFrameHe$xia8v2(){return new Header();}
    public static class Header {public void s(){}public SmallTextInputComponent A$src$Lgg_vape_ui_click_component_input_ModuleSearchIn$1efzz7n(){return new SmallTextInputComponent(\"\");}}}
""",
    "gg/vape/ui/click/frame/impl/ClientSettingsSearchFrame.java": """package gg.vape.ui.click.frame.impl; import gg.vape.ui.click.component.input.SmallTextInputComponent;
public class ClientSettingsSearchFrame {public Header getHeader(){return new Header();}public void rebuildContent(){}public static class Header {
    public SmallTextInputComponent getSearchInput(){return new SmallTextInputComponent(\"\");}public void focusSearchInput(){}}}
""",
    "gg/vape/ui/click/frame/impl/ClientSettingsFrame.java": """package gg.vape.ui.click.frame.impl; import gg.vape.ui.click.frame.Frame; public class ClientSettingsFrame extends Frame {}""",
    "gg/vape/ui/click/frame/impl/VisibleModuleListFrame.java": """package gg.vape.ui.click.frame.impl; import gg.vape.ui.click.frame.Frame; public class VisibleModuleListFrame extends Frame {public static void e(){}}""",
    "gg/vape/ui/click/frame/impl/profile/ProfilesSettingsFrame.java": """package gg.vape.ui.click.frame.impl.profile; import gg.vape.ui.click.frame.Frame; public class ProfilesSettingsFrame extends Frame {public void closePopupAndDiscardDraft(){}public static void refreshProfileList(){}}""",
    "gg/vape/friend/ui/OnlineFriendsFrame.java": """package gg.vape.friend.ui; import gg.vape.ui.click.frame.Frame; public class OnlineFriendsFrame extends Frame {public void closeAllPopups(){}public void refreshOnlineData(){}}""",
    "gg/vape/ui/click/frame/impl/main/ClickGuiLayer.java": """package gg.vape.ui.click.frame.impl.main; public enum ClickGuiLayer {OVERLAYS}""",
    "gg/vape/ui/click/frame/impl/main/ClickGuiFrameManager.java": """package gg.vape.ui.click.frame.impl.main;import gg.vape.ui.click.frame.*;
public class ClickGuiFrameManager extends FrameStackManager {public MainFrame getMainFrame(){return null;}public void closeSidecar(){}
    public boolean isMainLayerHudFrame(Frame f){return false;}public void showLayer(ClickGuiLayer l){}
    public static class MainFrame {public boolean clearActiveSearch(){return true;}public void closeActiveOverlay(){}}}
""",
    "gg/vape/ui/click/frame/impl/hud/AnchoredHudModuleConfigFrame.java": """package gg.vape.ui.click.frame.impl.hud; import gg.vape.ui.click.frame.Frame; public class AnchoredHudModuleConfigFrame extends Frame {}""",
    "gg/vape/ui/click/frame/impl/hud/HudModuleFrameBase.java": """package gg.vape.ui.click.frame.impl.hud; import gg.vape.ui.click.frame.Frame; public class HudModuleFrameBase extends Frame {
    public void setHudEditorSelected(boolean b){}public void hideEditorControls(){}public AnchoredHudModuleConfigFrame getAnchoredSettingsFrameInternal(){return new AnchoredHudModuleConfigFrame();}}
""",
    "gg/vape/ui/click/frame/impl/hud/HudModuleConfigFrameBase.java": """package gg.vape.ui.click.frame.impl.hud; import gg.vape.ui.click.frame.Frame; public class HudModuleConfigFrameBase extends Frame {public boolean isHudEditorContext(){return false;}}""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitablePanelStyle.java": """package gg.vape.ui.click.frame.impl.inevitable;import java.awt.Color; public class InevitablePanelStyle {
    public static final Color BLACK=Color.BLACK,WHITE=Color.WHITE,DISABLED_TEXT=Color.GRAY;public static void panel(double x,double y,double w,double h){}
    public static void header(String s,String i,double x,double y,double w,double h){}}
""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitableModuleFrame.java": """package gg.vape.ui.click.frame.impl.inevitable;import gg.vape.ui.click.frame.impl.ModuleCategoryFrame;
public class InevitableModuleFrame extends ModuleCategoryFrame {public String query=\"\";public boolean favorites;public int updates;
    public void setFilter(String q,boolean f){query=q;favorites=f;updates++;}}
""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitableSettingsFrame.java": """package gg.vape.ui.click.frame.impl.inevitable; import gg.vape.ui.click.frame.Frame; public class InevitableSettingsFrame extends Frame {}""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitableToolChromeFrame.java": """package gg.vape.ui.click.frame.impl.inevitable; import gg.vape.ui.click.frame.Frame; public class InevitableToolChromeFrame extends Frame {public InevitableToolChromeFrame(Frame f){}}""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitableFrameStack.java": """package gg.vape.ui.click.frame.impl.inevitable;import gg.vape.ui.click.component.GuiComponent;import gg.vape.ui.click.frame.*;import gg.vape.module.none.ClientSettings;
public class InevitableFrameStack extends FrameStackManager {public static boolean isUnpositionedPanel(Frame f){return false;}
    public void closePanelPopups(Frame f){}public void closeTransients(){}public void closeEditorTree(GuiComponent c){
        if(ClientSettings.activeComponent==c)ClientSettings.activeComponent=null;for(GuiComponent child:c.f())closeEditorTree(child);}}
""",
}

CLIENT_FIXTURE = """package gg.vape.module.none;
import com.google.gson.*;import java.awt.Point;import java.util.*;import java.util.concurrent.CopyOnWriteArrayList;
import gg.vape.Vape;import gg.vape.module.Mod;import gg.vape.input.KeyboardInput;import gg.vape.event.impl.EventKeyPress;
import gg.vape.mapping.MappedClasses;import gg.vape.wrapper.impl.*;import gg.vape.module.blatant.invwalk.InvWalkSettingsState;
import gg.vape.ui.click.*;import gg.vape.ui.click.component.*;import gg.vape.ui.click.component.input.BindableInputComponent;
import gg.vape.ui.click.frame.*;import gg.vape.ui.click.frame.impl.*;import gg.vape.ui.click.frame.impl.profile.ProfilesSettingsFrame;
import gg.vape.friend.ui.OnlineFriendsFrame;import gg.vape.ui.click.frame.impl.hud.*;import gg.vape.ui.click.frame.impl.main.*;
import gg.vape.ui.click.frame.impl.inevitable.*;import gg.vape.utils.render.RenderUtils;
public class ClientSettings extends Mod {
    public static ClientSettings INSTANCE;public static GuiComponent activeComponent;public static Object activeTooltips;
    public static InevitableFrameStack inevitableStack;public static FrameStackManager mainStack;public static ClickGuiFrameManager clickGuiFrameManager;
    public static ModuleSearchFrame moduleSearchFrame=new ModuleSearchFrame();public static ClientSettingsSearchFrame settingsSearchFrame=new ClientSettingsSearchFrame();
    public static boolean moduleSearchActive,suppressStoredCategoryFrameVisibility;private static final List<Frame> allFrames=new ArrayList<Frame>();
    private static final HashMap<Class<?>,Frame> frameCache=new HashMap<Class<?>,Frame>();
    public boolean inputEnabled=true;private boolean savedChatKeyState;private FrameStackManager activeStack,returnMainStack;
    private boolean forcedLegacySearch;private String inevitableQuery=\"\";private boolean inevitableFavoritesOnly,inevitableFavoriteEditor,previousVisibilityEditMode,pendingDefaultInevitableSearch;
    private Frame inevitableTool;private InevitableToolChromeFrame inevitableToolChrome;
    public final Mode noSearchBarMode=new Mode(true),integratedSearchBarMode=new Mode(false);
    public static class Mode {private final boolean selected;public Mode(boolean b){selected=b;}public boolean isSelected(){return selected;}}
    public static ClientSettings fresh(){allFrames.clear();frameCache.clear();inevitableStack=new InevitableFrameStack();mainStack=new FrameStackManager();
        clickGuiFrameManager=new ClickGuiFrameManager();activeComponent=null;activeTooltips=null;INSTANCE=new ClientSettings();return INSTANCE;}
    public ClientSettings(){activeStack=inevitableStack;returnMainStack=inevitableStack;}
    public static List<Frame> getAllFrames(){return allFrames;}public void addFrame(Frame f){allFrames.add(f);frameCache.clear();}
    public FrameStackManager getActiveStack(){return activeStack;}public String query(){return inevitableQuery;}public boolean pending(){return pendingDefaultInevitableSearch;}
    public Frame tool(){return inevitableTool;}public boolean isFloatingSearchActive(){return false;}public void removeClosedPopups(){}
    public static void markFramePositioned(Frame f){}public static void refreshModuleCategoryHeaders(){}public void disableBlurShader(){}
    public void framesReady(){showDefaultInevitableSearchIfReady();}
    public void clickAt(int button,int x,int y){RenderUtils.mouse=new MousePosition(x,y);dispatchMouseButton(button);}
%s
}
"""

METHODS = [
    "    public boolean handleSearchShortcut(EventKeyPress eventKeyPress)",
    "    public void toggle()",
    "    private void dispatchMouseButton(int button)",
    "    public void openGui()",
    "    public JsonArray serializeFrameStates()",
    "    public void loadFrameStates(JsonArray jsonArray)",
    "    public static <T extends Frame> T getFrame(Class<T> frameClass)",
    "    public void onDisable()",
    "    public void setInevitableQuery(String query)",
    "    public boolean isInevitableFavoritesOnly()",
    "    public void toggleInevitableFavorites()",
    "    public void refreshInevitableFilter()",
    "    private void showInevitableSearch(InevitableSearchFrame search)",
    "    private void showDefaultInevitableSearchIfReady()",
    "    public void openInevitableSearch()",
    "    public void closeInevitableSearch()",
    "    public void openInevitableTool(Class<? extends Frame> frameClass)",
    "    public void closeInevitableTool()",
    "    public void returnToMainGui()",
    "    public void switchFrameStack(FrameStackManager frameStackManager)",
    "    public void setInputEnabled(boolean inputEnabled)",
]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    client = (ROOT / "src/main/java/gg/vape/module/none/ClientSettings.java").read_text(encoding="utf-8")
    build_frames = extract_method(client, "    private static void buildFrames()")
    if "INSTANCE.showDefaultInevitableSearchIfReady();" not in build_frames:
        raise AssertionError("pending default search must be retried when frames finish building")
    methods = "\n\n".join(extract_method(client, signature) for signature in METHODS)
    with tempfile.TemporaryDirectory(prefix="inevitable-search-test-") as directory:
        temp = Path(directory)
        sources = []
        for name, content in dict(STUBS, **{"gg/vape/module/none/ClientSettings.java": CLIENT_FIXTURE % methods}).items():
            path = temp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        production = [
            "gg/vape/ui/click/frame/FrameStackManager.java",
            "gg/vape/ui/click/frame/FrameHeaderComponent.java",
            "gg/vape/ui/click/frame/impl/inevitable/InevitableCategory.java",
            "gg/vape/ui/click/frame/impl/inevitable/InevitableLayout.java",
            "gg/vape/ui/click/frame/impl/inevitable/InevitablePanelHeader.java",
            "gg/vape/ui/click/frame/impl/inevitable/InevitableSearchFrame.java",
            "gg/vape/ui/click/layout/ComponentLayout.java",
            "gg/vape/ui/click/layout/LayoutAnchor.java",
            "gg/vape/ui/click/layout/LayoutConstraints.java",
            "gg/vape/ui/click/layout/LayoutDock.java",
            "gg/vape/ui/click/layout/LayoutManager.java",
            "gg/vape/ui/click/layout/LayoutParseException.java",
        ]
        sources += [str(ROOT / "src/main/java" / name) for name in production]
        sources.append(str(ROOT / "tools/tests/InevitableSearchFrameTest.java"))
        classes = temp / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources, cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "InevitableSearchFrameTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
