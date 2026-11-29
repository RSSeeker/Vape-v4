#!/usr/bin/env python3
"""Exercise the real Inevitable module-panel controller with headless UI doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "com/google/gson/JsonElement.java": """package com.google.gson; public class JsonElement {public boolean isJsonNull(){return false;}}""",
    "com/google/gson/JsonObject.java": """package com.google.gson; public class JsonObject {public boolean assigned; public boolean has(String name){return assigned;} public JsonElement get(String name){return new JsonElement();}}""",
    "gg/vape/Vape.java": """package gg.vape; import gg.vape.module.Mod; import java.util.*; public class Vape {public static final Vape INSTANCE=new Vape(); public final Manager manager=new Manager();
        public Manager getModManager(){return manager;} public static class Manager {public final List<Mod> mods=new ArrayList<Mod>(); public List<Mod> collectMods(){return mods;}} }""",
    "gg/vape/module/Category.java": """package gg.vape.module; public class Category {public static final Category COMBAT=new Category(\"Combat\"),WORLD=new Category(\"World\"),RENDER=new Category(\"Render\"),
        INVENTORY=new Category(\"Inventory\"),UTILITY=new Category(\"Utility\"),MINIGAMES=new Category(\"Minigames\"),OTHER=new Category(\"Other\"),EXTENSION=new Category(\"Extension\");
        private final String name; public Category(String n){name=n;} public String getName(){return name;} }""",
    "gg/vape/module/Mod.java": """package gg.vape.module; public class Mod {private final Category category; private final String name; public boolean visible=true,favorite;
        public Mod(Category c,String n){category=c;name=n;} public Category getCategory(){return category;} public String getName(){return name;} public boolean isVisible(){return visible;} public boolean isFavorite(){return favorite;} }""",
    "gg/vape/module/extension/ScriptModule.java": """package gg.vape.module.extension; import gg.vape.module.*; public class ScriptModule extends Mod {public boolean present=true; public ScriptModule(String n){super(Category.EXTENSION,n);} }""",
    "gg/vape/manager/ExtensionManager.java": """package gg.vape.manager; import gg.vape.module.extension.ScriptModule; public class ExtensionManager {public static boolean isScriptPresent(ScriptModule m){return m.present;} }""",
    "gg/vape/utils/NameComparator.java": """package gg.vape.utils; import gg.vape.module.Mod; import java.util.*; public class NameComparator implements Comparator<Mod> {public int compare(Mod a,Mod b){return a.getName().compareTo(b.getName());}}""",
    "gg/vape/module/none/ClientSettings.java": """package gg.vape.module.none; import gg.vape.ui.click.component.GuiComponent; import gg.vape.ui.click.frame.impl.inevitable.InevitableFrameStack; public class ClientSettings {public static boolean moduleSearchActive;
        public static GuiComponent activeComponent; public static InevitableFrameStack inevitableStack=new InevitableFrameStack();} """,
    "gg/vape/ui/click/component/GuiComponent.java": """package gg.vape.ui.click.component; import java.util.*; import gg.vape.ui.click.frame.Frame; public class GuiComponent {private boolean visible=true; public Frame owner; public final List<GuiComponent> children=new ArrayList<GuiComponent>();
        public List<GuiComponent> f(){return children;} public void setVisible(boolean v){visible=v;} public boolean V$src$Z$1xhop3l(){return visible;} public Frame L$src$Lgg_vape_ui_click_frame_Frame_$1djx6sa(){return owner;} }""",
    "gg/vape/ui/click/component/module/ModuleComponent.java": """package gg.vape.ui.click.component.module; import java.util.*; import gg.vape.module.Mod; import gg.vape.ui.click.component.GuiComponent; import gg.vape.ui.click.frame.impl.ModuleCategoryFrame;
        public class ModuleComponent extends GuiComponent {private final Mod mod; private boolean expanded; public int builds,collapses; private final List<GuiComponent> values=new ArrayList<GuiComponent>();
        public ModuleComponent(ModuleCategoryFrame f,Mod m){mod=m;owner=f; GuiComponent value=new GuiComponent();value.owner=f;values.add(value);} public Mod getModule(){return mod;} public boolean isExpanded(){return expanded;}
        public void setExpanded(boolean b){expanded=b;} public void expandValueComponents(){expanded=true;buildValueComponents();} public void buildValueComponents(){builds++;} public void collapseValueComponents(){expanded=false;collapses++;} public List<GuiComponent> getValueComponents(){return values;} }""",
    "gg/vape/ui/click/frame/Frame.java": """package gg.vape.ui.click.frame; import com.google.gson.JsonObject; import gg.vape.ui.click.component.GuiComponent; public class Frame extends GuiComponent {public double K; public Frame(){owner=this;}
        public void setDisabledOverlayColor(java.awt.Color c){} public void L(boolean a,boolean b){} public void t(boolean a,boolean b){setVisible(a);} public void t(JsonObject state){} public void z(boolean b){}
        public double G$src$D$1b2f02a(){return 0;} public double n(){return 0;} public double A(){return 110;} public double getComponentHeight(){return 20;} public String getName(){return \"frame\";} }""",
    "gg/vape/ui/click/frame/FrameHeaderComponent.java": """package gg.vape.ui.click.frame; import gg.vape.ui.click.component.GuiComponent; public class FrameHeaderComponent extends GuiComponent {}""",
    "gg/vape/ui/click/frame/impl/ModuleCategoryFrameHeader.java": """package gg.vape.ui.click.frame.impl; import gg.vape.ui.click.frame.FrameHeaderComponent; public class ModuleCategoryFrameHeader extends FrameHeaderComponent {public void h(){} }""",
    "gg/vape/ui/click/frame/impl/ModuleCategoryFrame.java": """package gg.vape.ui.click.frame.impl; import java.util.*; import gg.vape.module.*; import gg.vape.module.none.ClientSettings; import gg.vape.ui.click.component.*;
        import gg.vape.ui.click.component.module.ModuleComponent; import gg.vape.ui.click.frame.*; public class ModuleCategoryFrame extends Frame {protected ModuleCategoryFrameHeader HF;private boolean collapsed;
        public ModuleCategoryFrame(Category c,boolean build){} public void s$src$V$1a2f6mi(){} public void Y(ModuleCategoryFrameHeader h){h.owner=this;children.add(h);} public void h(GuiComponent c,Object...args){c.owner=this;children.add(c);}
        public void removeMarkedChildren(){children.removeIf(c->!(c instanceof FrameHeaderComponent));} public void l$src$V$1mibm4x(){} public void w(){collapsed=!collapsed;if(HF!=null)HF.h();} public boolean q(){return collapsed;}
        public ModuleComponent W(Mod m){for(GuiComponent c:children)if(c instanceof ModuleComponent && ((ModuleComponent)c).getModule()==m)return (ModuleComponent)c;return null;}
        public int A$src$I$wwnvku(){int hidden=0;for(GuiComponent c:children){if(c instanceof ModuleComponent){ModuleComponent r=(ModuleComponent)c;r.setExpanded(false);if(!r.getModule().isVisible())hidden++;r.setVisible(ClientSettings.moduleSearchActive||r.getModule().isVisible());}
        else if(!(c instanceof FrameHeaderComponent))c.setVisible(false);}return hidden;} }""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitableFrameStack.java": """package gg.vape.ui.click.frame.impl.inevitable; import java.util.*; import gg.vape.ui.click.component.GuiComponent; import gg.vape.ui.click.frame.Frame;
        public class InevitableFrameStack {public final List<GuiComponent> closed=new ArrayList<GuiComponent>();public int popupCloses; public void closePanelPopups(Frame f){popupCloses++;} public void closeEditorTree(GuiComponent c){closed.add(c);} }""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitableModuleHeader.java": """package gg.vape.ui.click.frame.impl.inevitable; import gg.vape.ui.click.frame.impl.ModuleCategoryFrameHeader;
        public class InevitableModuleHeader extends ModuleCategoryFrameHeader {private final InevitableModuleFrame panel;public InevitableModuleHeader(InevitableModuleFrame p){panel=p;} public void h(){panel.refreshFilteredRows();} }""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitablePanelStyle.java": """package gg.vape.ui.click.frame.impl.inevitable; import java.awt.Color; public class InevitablePanelStyle {public static final Color BLACK=Color.BLACK;public static void panel(double x,double y,double w,double h){} }""",
}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="inevitable-module-test-") as directory:
        tmp = Path(directory)
        sources = []
        for name, content in STUBS.items():
            path = tmp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources.extend(str(ROOT / name) for name in (
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableCategory.java",
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableSearch.java",
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableModuleFrame.java",
            "tools/tests/InevitableModuleControllerTest.java"))
        classes = tmp / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "InevitableModuleControllerTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
