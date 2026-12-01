#!/usr/bin/env python3
"""Compile real InventoryFill against scripted timing, input and inventory doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/Vape.java": "package gg.vape; public class Vape {public static final Vape INSTANCE=new Vape();public long getAccountTier(){return 1;}}",
    "gg/vape/click/AutoClickerTimingState.java": "package gg.vape.click; public class AutoClickerTimingState {public static int samples,minimum,maximum;public AutoClickerTimingState(long s){}public void configureCpsRange(int a,int b){minimum=a;maximum=b;}public long getNextDelayMillis(){return ++samples==1?100:1;}}",
    "gg/vape/event/EventHandler.java": "package gg.vape.event; public @interface EventHandler {}",
    "gg/vape/event/impl/EventPreRenderTick.java": "package gg.vape.event.impl; public class EventPreRenderTick {}",
    "gg/vape/module/Category.java": "package gg.vape.module; public enum Category {INVENTORY}",
    "gg/vape/module/Mod.java": "package gg.vape.module; public class Mod {public Mod(String n,int id,Category c,String d){}public void addValue(Object... v){}public void onDisable(){}}",
    "gg/vape/value/NumberValue.java": "package gg.vape.value; public class NumberValue {public double value;public static NumberValue create(Object o,String n,String f,String s,double min,double d,double max){NumberValue v=new NumberValue();v.value=d;return v;}public Double getValue(){return value;}}",
    "gg/vape/input/KeyBindingInputState.java": "package gg.vape.input; public class KeyBindingInputState {public static boolean held;public static int downs,ups;public static boolean isLeftButtonDown(){return held;}public static void sendLeftButtonDown(){downs++;}public static void sendLeftButtonUp(){ups++;}}",
    "gg/vape/input/KeyboardInput.java": "package gg.vape.input; public class KeyboardInput {public static boolean shift;public static boolean isKeyDown(int k){return shift;}}",
    "gg/vape/input/MouseInput.java": "package gg.vape.input; public class MouseInput {public static int getMouseX(){return 10;}public static int getInvertedMouseY(){return 89;}}",
    "gg/vape/mapping/MappedClasses.java": "package gg.vape.mapping; public class MappedClasses {public static Class<?> Ft=Object.class;}",
    "gg/vape/utils/TimerUtil.java": "package gg.vape.utils; public class TimerUtil {public static long elapsed;public boolean hasTimeElapsed(long x){return elapsed>=x;}public void reset(){elapsed=0;}}",
    "gg/vape/utils/RotationUtil.java": "package gg.vape.utils; import gg.vape.wrapper.impl.ItemStack; public class RotationUtil {public static ItemStack Z(){return new ItemStack();}}",
    "gg/vape/wrapper/impl/GuiScreen.java": "package gg.vape.wrapper.impl; public class GuiScreen {public static boolean container;public boolean isInstance(Class<?> c){return container;}public boolean isNull(){return !container;}public boolean isNotNull(){return container;}}",
    "gg/vape/wrapper/impl/GuiContainer.java": "package gg.vape.wrapper.impl; public class GuiContainer {public GuiContainer(GuiScreen s){}public int g(){return 100;}public int k(){return 100;}public int p(){return 0;}public int v(){return 0;}public int x(){return 100;}public int b(){return 100;}public Slot getSlotAtPosition(int x,int y){return new Slot();}}",
    "gg/vape/wrapper/impl/ItemStack.java": "package gg.vape.wrapper.impl; public class ItemStack {public boolean isNull(){return true;}}",
    "gg/vape/wrapper/impl/Slot.java": "package gg.vape.wrapper.impl; public class Slot {public static int index;public static boolean valid=true;public boolean isNotNull(){return valid;}public int getSlotNumber(){return index;}}",
    "gg/vape/wrapper/impl/Minecraft.java": "package gg.vape.wrapper.impl; public class Minecraft {public static GuiScreen currentScreen(){return new GuiScreen();}public static int J(){return 100;}public static int h(){return 100;}}",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="inventory-fill-") as temp:
        base = Path(temp)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, text in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
            sources.append(str(path))
        sources.extend([str(ROOT / "src/main/java/gg/vape/module/utility/InventoryFill.java"),
                        str(ROOT / "tools/tests/InventoryFillPacingTest.java")])
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "InventoryFillPacingTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
