#!/usr/bin/env python3
"""Exercise real Triggerbot, tracked controller and click event with game-binding doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile

from run_combat_module_tests import STUBS as COMBAT_STUBS
from run_attack_key_controller_tests import STUBS as ATTACK_STUBS

ROOT = Path(__file__).resolve().parents[2]
STUBS = dict(COMBAT_STUBS)
STUBS.pop("gg/vape/input/AttackKeyController.java")
STUBS.pop("gg/vape/event/impl/EventClickMouse.java")
for path in ("gg/vape/wrapper/impl/ForgeVersion.java", "gg/vape/wrapper/impl/KeyBinding.java",
             "gg/vape/input/KeyBindingHelper.java", "gg/vape/event/impl/EventTickBase.java",
             "gg/vape/ui/click/component/GuiComponent.java", "org/jetbrains/annotations/NotNull.java"):
    STUBS[path] = ATTACK_STUBS[path]
STUBS.update({
    "gg/vape/event/Event.java": "package gg.vape.event; public class Event {public static Runnable dispatch;public boolean canceled;public void setCancelled(boolean b){canceled=b;}public boolean isCanceled(){return canceled;}public boolean fire(){if(dispatch!=null)dispatch.run();return canceled;}public EventListeners getListeners(){return null;}}",
    "gg/vape/event/EventListeners.java": "package gg.vape.event; public class EventListeners {}",
    "gg/vape/event/impl/SyntheticAttackRequestEvent.java": "package gg.vape.event.impl; import gg.vape.event.Event;import gg.vape.module.Mod; public class SyntheticAttackRequestEvent extends Event {public static boolean cancel;public static Runnable onFire;private final Mod source;public SyntheticAttackRequestEvent(Mod m){source=m;}public Mod getSource(){return source;}public boolean fire(){if(onFire!=null)onFire.run();return cancel;}}",
    "gg/vape/wrapper/impl/Minecraft.java": "package gg.vape.wrapper.impl; import java.util.*; public class Minecraft {public static int missTime;public static void r(int n){missTime=n;}public static EntityPlayerSP player=new EntityPlayerSP();public static WorldClient world=new WorldClient();public static final Screen screen=new Screen();public static final Settings settings=new Settings();public static KeyBinding KEY=new KeyBinding();public static boolean gameThread=true;public static final Queue<Runnable> tasks=new ArrayDeque<Runnable>();public static EntityPlayerSP thePlayer(){return player;}public static WorldClient theWorld(){return world;}public static Screen currentScreen(){return screen;}public static Settings gameSettings(){return settings;}public static Settings a_w3_0_S(){return settings;}public static boolean isOnGameThread(){return gameThread;}public static void v(Runnable r){tasks.add(r);}public static void runTasks(){while(!tasks.isEmpty())tasks.remove().run();}public static class Screen {public boolean open;public boolean isNotNull(){return open;}public boolean isNull(){return !open;}}public static class Settings {public KeyBinding F(){return KEY;}}}",
    "gg/vape/module/combat/HitSwap.java": "package gg.vape.module.combat;import gg.vape.module.Mod;public class HitSwap extends Mod {public boolean hasAlternateAxe(){return false;}public boolean hasValidWeaponSwap(){return false;}}",
    "gg/vape/Vape.java": "package gg.vape;import java.util.*;public class Vape {public static final Vape INSTANCE=new Vape();public static void debugLog(String s){} public final Manager manager=new Manager();public Manager getModManager(){return manager;}public static class Manager {public final Map<Class<?>,Object> mods=new HashMap<Class<?>,Object>();public <T>T getMod(Class<T> c){return c.cast(mods.get(c));}}}",
})
PRODUCTION = ["src/main/java/gg/vape/module/combat/Triggerbot.java",
              "src/main/java/gg/vape/input/AttackKeyController.java",
              "src/main/java/gg/vape/input/AttackClickContext.java",
              "src/main/java/gg/vape/event/impl/EventClickMouse.java",
              "src/main/java/gg/vape/utils/ThreadBoundExecutor.java",
              "tools/tests/TriggerbotConsumptionTest.java"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="triggerbot-consumption-") as temp:
        base = Path(temp)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, text in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
            sources.append(str(path))
        sources.extend(str(ROOT / name) for name in PRODUCTION)
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "TriggerbotConsumptionTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
