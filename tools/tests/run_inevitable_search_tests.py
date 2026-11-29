#!/usr/bin/env python3
"""Exercise the real Inevitable search frame with headless input/layout doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/module/none/ClientSettings.java": """package gg.vape.module.none; public class ClientSettings {public static final ClientSettings INSTANCE=new ClientSettings();public String query=\"\";public int applies,closes;public void setInevitableQuery(String q){query=q;applies++;}public void closeInevitableSearch(){closes++;}}""",
    "gg/vape/ui/click/component/GuiComponent.java": """package gg.vape.ui.click.component; public class GuiComponent {}""",
    "gg/vape/ui/click/component/input/SmallTextInputComponent.java": """package gg.vape.ui.click.component.input; import gg.vape.ui.click.component.GuiComponent; import java.awt.Color;public class SmallTextInputComponent extends GuiComponent {private String text=\"\";public int focuses;public SmallTextInputComponent(String s){}public void setTextColor(Color c){}public void requestFocus(){focuses++;}public void setText(String s){text=s;}public String getText(){return text;}}""",
    "gg/vape/ui/click/frame/Frame.java": """package gg.vape.ui.click.frame;import java.awt.Color;import java.util.*;import gg.vape.ui.click.component.GuiComponent;public class Frame extends GuiComponent {public double K;private final List<GuiComponent> children=new ArrayList<GuiComponent>();public List<GuiComponent> f(){return children;}public void setDisabledOverlayColor(Color c){}public Layout l$src$Lgg_vape_ui_click_layout_ComponentLayout_$di1tij(){return new Layout();}public void Y(GuiComponent c){children.add(c);}public void h(GuiComponent c,Object... a){children.add(c);}public void L(boolean a,boolean b){}public void t(boolean a,boolean b){}public void A$src$V$4ceaf0(){}public String getName(){return \"\";}public void z(boolean b){}public double G$src$D$1b2f02a(){return 0;}public double n(){return 0;}public double A(){return 0;}public double getComponentHeight(){return 0;}public static class Layout {public void M(boolean b){}public void M(String s){}}}""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitablePanelHeader.java": """package gg.vape.ui.click.frame.impl.inevitable;import gg.vape.ui.click.component.GuiComponent;import gg.vape.ui.click.frame.Frame;public class InevitablePanelHeader extends GuiComponent {public InevitablePanelHeader(Frame f,String s){}}""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitableActionRow.java": """package gg.vape.ui.click.frame.impl.inevitable;import gg.vape.ui.click.component.GuiComponent;import java.util.function.*;public class InevitableActionRow extends GuiComponent {private final Runnable action;public InevitableActionRow(Supplier<String> l,BooleanSupplier s,Runnable a,Runnable b){action=a;}public void click(){action.run();}}""",
    "gg/vape/ui/click/frame/impl/inevitable/InevitablePanelStyle.java": """package gg.vape.ui.click.frame.impl.inevitable;import java.awt.Color;public class InevitablePanelStyle {public static final Color BLACK=Color.BLACK,WHITE=Color.WHITE;public static void panel(double x,double y,double w,double h){}}""",
}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="inevitable-search-test-") as directory:
        temp = Path(directory)
        sources = []
        for name, content in STUBS.items():
            path = temp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        classes = temp / "classes"
        classes.mkdir()
        sources += [str(ROOT / "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableSearchFrame.java"),
                    str(ROOT / "tools/tests/InevitableSearchFrameTest.java")]
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources, cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "InevitableSearchFrameTest"], cwd=ROOT, check=True)

if __name__ == "__main__":
    main()
