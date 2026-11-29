#!/usr/bin/env python3
"""Exercise the real profiles settings controller with headless UI/service doubles."""
import argparse
import importlib.util
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("inevitable_support", ROOT / "tools/tests/run_inevitable_lifecycle_tests.py")
SUPPORT = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SUPPORT)
STUBS = dict(SUPPORT.STUBS)
STUBS.update({
    "gg/vape/Vape.java": """package gg.vape; import java.util.*; import gg.vape.config.Profile; public class Vape {public static final Vape INSTANCE=new Vape(); public final Settings settings=new Settings(); public final Profiles profiles=new Profiles();
        public Settings getClientSettings(){return settings;} public Profiles getProfilesManager(){return profiles;} public PublicSettings getPublicProfileSettings(){return new PublicSettings();}
        public Object getSyncThread(){return null;} public void saveAndStop(){} public static void debugLog(String s){} public static class Settings {public double getGuiScaleFactor(){return 1;}}
        public static class PublicSettings {public Object autoLoadModuleStates=new Object();} public static class Profiles {public final List<Profile> all=new ArrayList<Profile>(); public Profile selected;
        public List<Profile> getProfiles(){return all;} public void setActiveProfile(Profile p){selected=p;}} }""",
    "gg/vape/config/Profile.java": """package gg.vape.config; public class Profile {public final String name; public boolean visible=true; public Profile(String n){name=n;} public boolean isVisible(){return visible;} }""",
    "gg/vape/module/none/ClientSettings.java": """package gg.vape.module.none; import gg.vape.ui.click.component.GuiComponent; import gg.vape.ui.click.frame.*; import gg.vape.ui.click.frame.impl.inevitable.InevitableFrameStack;
        public class ClientSettings {public static GuiComponent activeComponent; public static FrameStackManager activeStack; public static InevitableFrameStack inevitableStack; public static Object registered;
        public static <T> T getFrame(Class<T> type){return type.cast(registered);} public static void removePopup(PopupFrame p){if(activeStack!=null)activeStack.m(p);p.Q$src$Lgg_vape_ui_click_frame_Frame_$1y8ivjg().s$src$Ljava_util_ArrayList_$1a2240q().remove(p);} }""",
    "gg/vape/ui/click/GuiMouseEvent.java": "package gg.vape.ui.click; public class GuiMouseEvent {}",
    "gg/vape/ui/click/component/GuiClickListener.java": "package gg.vape.ui.click.component; public interface GuiClickListener {void onPrimaryClick();}",
    "gg/vape/ui/click/layout/ComponentLayout.java": "package gg.vape.ui.click.layout; public class ComponentLayout {public void M(String s){} }",
    "gg/vape/ui/font/SmoothFontRenderer.java": "package gg.vape.ui.font; import java.awt.Color; public class SmoothFontRenderer {public double d(String s){return 1;} public double N(String s){return 1;} public void d(String s,double x,double y,Color c){} }",
    "gg/vape/ui/click/component/GuiComponent.java": """package gg.vape.ui.click.component; import java.util.*; import gg.vape.ui.click.*; import gg.vape.ui.click.frame.*; import gg.vape.ui.font.SmoothFontRenderer;
        public class GuiComponent {private final List<GuiComponent> children=new ArrayList<GuiComponent>(); private FrameComponent parent; protected boolean visible=true;
        public static class Theme {public java.awt.Color Z=java.awt.Color.WHITE;} protected static final Theme J=new Theme();
        public List<GuiComponent> f(){return children;} public void add(GuiComponent c){children.add(c); c.parent=this instanceof FrameComponent?(FrameComponent)this:parent;} public void addChildren(GuiComponent... c){for(GuiComponent x:c)add(x);}
        public void removeChild(GuiComponent c){children.remove(c);} public void removeMarkedChildren(){children.clear();} public FrameComponent getParentFrameComponent(){return parent;}
        public Frame L$src$Lgg_vape_ui_click_frame_Frame_$1djx6sa(){if(this instanceof Frame)return (Frame)this;return parent==null?null:parent.L$src$Lgg_vape_ui_click_frame_Frame_$1djx6sa();}
        public void setVisible(boolean v){visible=v;} public boolean V$src$Z$1xhop3l(){return visible;} public boolean w$src$Z$e457mb(){return false;}
        public void J(){} public void u(){} public void c(){} public void dispatchMouseEvent(GuiMouseEvent e){} public SmoothFontRenderer getFontRenderer(double d){return new SmoothFontRenderer();}
        public double G$src$D$1b2f02a(){return 0;} public double n(){return 0;} public double A(){return 110;} public double L(){return 18;} public void setExplicitWidth(double d){} public void setExplicitHeight(double d){}
        public void addClickListener(GuiClickListener c){} public void w(String s){} public void l$src$V$1mibm4x(){} }""",
    "gg/vape/ui/click/frame/FrameComponent.java": """package gg.vape.ui.click.frame; import gg.vape.ui.click.component.*; import gg.vape.ui.click.layout.ComponentLayout; public class FrameComponent extends GuiComponent {
        public void h(GuiComponent c,Object... x){add(c);} public void o(double d){} public void t(double d){} public ComponentLayout l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij(){return new ComponentLayout();} }""",
    "gg/vape/ui/click/frame/Frame.java": """package gg.vape.ui.click.frame; import java.util.*; public class Frame extends FrameComponent {private final ArrayList<PopupFrame> popups=new ArrayList<PopupFrame>(); private double x,y,max=300;
        public ArrayList<PopupFrame> s$src$Ljava_util_ArrayList_$1a2240q(){return popups;} public void W(double d){} public void M(double a,double b){x=a;y=b;} public double G$src$D$1b2f02a(){return x;}
        public double n(){return y;} public double d$src$D$ibccpu(){return max;} public void t(double d){max=d;} public String getName(){return \"frame\";} }""",
    "gg/vape/ui/click/frame/FrameToolbarComponent.java": """package gg.vape.ui.click.frame; import gg.vape.ui.click.component.GuiComponent; public class FrameToolbarComponent {public int restores; public void restoreDefaultNavigation(){restores++;}
        public void setDefaultIconScale(float f){} public void addAction(GuiComponent c){} public void updateLayout(){} public boolean isShowingBackNavigation(){return false;} public double L(){return 18;}}""",
    "gg/vape/ui/click/frame/SettingsSubpageFrame.java": """package gg.vape.ui.click.frame; import gg.vape.ui.click.component.GuiComponent; public class SettingsSubpageFrame extends Frame {private final FrameToolbarComponent toolbar=new FrameToolbarComponent();
        public SettingsSubpageFrame(String a,String b){} public void w(){K$src$V$qg5iru();} public void K$src$V$qg5iru(){} public void N(boolean b){} public void D(boolean b){} public void n(GuiComponent c){}
        public FrameToolbarComponent i$src$Lgg_vape_ui_click_frame_FrameToolbarComponent_$gnpgc6(){return toolbar;} }""",
    "gg/vape/ui/click/component/FlowLayoutComponent.java": """package gg.vape.ui.click.component; import gg.vape.ui.click.frame.FrameComponent; public class FlowLayoutComponent extends FrameComponent {public FlowLayoutComponent(double w){}}""",
    "gg/vape/ui/click/component/PanelComponent.java": """package gg.vape.ui.click.component; import gg.vape.ui.click.frame.FrameComponent; public class PanelComponent extends FrameComponent {public PanelComponent(double w,double h){}}""",
    "gg/vape/ui/click/component/SpacerComponent.java": """package gg.vape.ui.click.component; public class SpacerComponent extends GuiComponent {public SpacerComponent(double w,double h){}}""",
    "gg/vape/ui/click/component/IconButtonComponent.java": """package gg.vape.ui.click.component; public class IconButtonComponent extends GuiComponent {public IconButtonComponent(String s,double d){} public void setIconResource(String s){}}""",
    "gg/vape/ui/click/component/gui/TextLabel.java": """package gg.vape.ui.click.component.gui; import gg.vape.ui.click.component.GuiComponent; public class TextLabel extends GuiComponent {public TextLabel(String s,double d){}}""",
    "gg/vape/ui/click/component/value/BooleanToggleComponent.java": """package gg.vape.ui.click.component.value; import gg.vape.ui.click.component.GuiComponent; public class BooleanToggleComponent extends GuiComponent {public Object getBoundValue(){return new Object();}}""",
    "gg/vape/ui/click/frame/impl/profile/ProfileCreatePanelComponent.java": """package gg.vape.ui.click.frame.impl.profile; import gg.vape.config.Profile; import gg.vape.ui.click.component.GuiComponent; public class ProfileCreatePanelComponent extends GuiComponent {
        private Profile pending; public ProfileCreatePanelComponent(ProfilesSettingsFrame f){} public Profile getPendingProfile(){return pending;} public void setPendingProfile(Profile p){pending=p;} }""",
    "gg/vape/ui/click/frame/impl/profile/ProfileListEntryComponent.java": """package gg.vape.ui.click.frame.impl.profile; import gg.vape.config.Profile; import gg.vape.ui.click.component.GuiComponent; import gg.vape.ui.click.component.input.BindableInputComponent;
        public class ProfileListEntryComponent extends GuiComponent {private final Profile p; private final ProfilesSettingsFrame f; public final BindableInputComponent bind=new BindableInputComponent();
        public ProfileListEntryComponent(ProfilesSettingsFrame f,Profile p){this.f=f;this.p=p;add(bind);} public Profile getProfile(){return p;} @Override public boolean V$src$Z$1xhop3l(){return super.V$src$Z$1xhop3l() && (f.isShowingAllProfiles() || p.isVisible());} }""",
    "gg/vape/ui/click/frame/impl/profile/ProfilesSettingsFrameState.java": """package gg.vape.ui.click.frame.impl.profile; import java.util.*; import gg.vape.ui.click.component.GuiComponent; public class ProfilesSettingsFrameState {public static List<GuiComponent> F(boolean b){return Collections.emptyList();}}""",
})
TEST = r"""
import gg.vape.Vape;
import gg.vape.config.Profile;
import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.input.BindableInputComponent;
import gg.vape.ui.click.frame.*;
import gg.vape.ui.click.frame.impl.inevitable.InevitableFrameStack;
import gg.vape.ui.click.frame.impl.profile.*;
public class ProfileUiLifecycleTest {
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    static ProfileListEntryComponent row(ProfilesSettingsFrame f,int n){return (ProfileListEntryComponent)f.getProfileList().f().get(n);}
    public static void main(String[] args) {
        ClientSettings.inevitableStack=new InevitableFrameStack(); ClientSettings.activeStack=ClientSettings.inevitableStack;
        ProfilesSettingsFrame frame=new ProfilesSettingsFrame(); ClientSettings.registered=frame; ClientSettings.inevitableStack.q(frame);
        Profile a=new Profile("one"), b=new Profile("two"); b.visible=false;
        Vape.INSTANCE.profiles.all.add(a); Vape.INSTANCE.profiles.all.add(b);
        frame.addProfile(a); frame.addProfile(b);
        ProfileListEntryComponent first=row(frame,0), second=row(frame,1);
        check(!second.V$src$Z$1xhop3l(),"hidden profile hidden in normal mode");
        ClientSettings.activeComponent=first.bind;
        frame.showAllProfileRows();
        check(!first.bind.task.capturing && !second.bind.task.capturing && ClientSettings.activeComponent==null,"visibility editing cancels row binds");
        check(frame.isShowingAllProfiles() && second.V$src$Z$1xhop3l(),"visibility editing shows hidden rows");
        first.bind.task.capturing=true; second.bind.task.capturing=true; ClientSettings.activeComponent=second.bind;
        frame.showActiveProfileRows();
        check(!first.bind.task.capturing && !second.bind.task.capturing && ClientSettings.activeComponent==null,"leaving edit mode cancels captures");
        check(!second.V$src$Z$1xhop3l(),"hidden row is hidden again");
        first.bind.task.capturing=true; frame.setForwardedEntry(first); ClientSettings.activeComponent=first.bind;
        frame.removeProfile(a);
        check(!first.bind.task.capturing && ClientSettings.activeComponent==null && frame.getForwardedEntry()==null,"deleting row releases bind and forwarding");
        check(frame.getProfileList().f().size()==1,"matching row removed");
        second.bind.task.capturing=true; ClientSettings.activeComponent=second.bind;
        ProfilesSettingsFrame.refreshProfileList();
        check(!second.bind.task.capturing && ClientSettings.activeComponent==null && frame.getProfileList().f().size()==2,"refresh releases stale rows before rebuilding");
        GuiComponent source=new GuiComponent(); frame.add(source); PopupFrame popup=new PopupFrame(source,frame); ClientSettings.inevitableStack.q(popup);
        BindableInputComponent popupBind=new BindableInputComponent(); popup.add(popupBind); ClientSettings.activeComponent=popupBind;
        frame.setActivePopup(popup); frame.getCreatePanel().setPendingProfile(a);
        ClientSettings.activeStack=new FrameStackManager();
        frame.closePopupAndDiscardDraft();
        check(!popupBind.task.capturing && ClientSettings.activeComponent==null && !ClientSettings.inevitableStack.Y().contains(popup),"inactive profile popup releases bind and owner stack");
        check(frame.getActivePopup()==null && frame.getCreatePanel().getPendingProfile()==null && Vape.INSTANCE.profiles.selected==a,"closing a draft restores the previous profile");
        frame.closePopupAndDiscardDraft();
        System.out.println("Profile settings visibility, bind and draft lifecycle checks passed (headless doubles)");
    }
}
"""


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="profile-ui-test-") as directory:
        tmp = Path(directory)
        sources = []
        for name, content in STUBS.items():
            path = tmp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        test = tmp / "ProfileUiLifecycleTest.java"
        test.write_text(TEST, encoding="utf-8")
        sources.append(str(test))
        sources.extend(str(ROOT / name) for name in (
            "src/main/java/gg/vape/ui/click/frame/FrameStackManager.java",
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableFrameStack.java",
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableLayout.java",
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableCategory.java",
            "src/main/java/gg/vape/ui/click/frame/impl/profile/ProfilesSettingsFrame.java",
            "src/main/java/gg/vape/ui/click/frame/impl/profile/ProfilesShowAllRowsClickHandler.java",
            "src/main/java/gg/vape/ui/click/frame/impl/profile/ProfilesShowActiveRowsClickHandler.java"))
        classes = tmp / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "ProfileUiLifecycleTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
