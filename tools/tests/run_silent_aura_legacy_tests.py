#!/usr/bin/env python3
"""Exercise the built 1.7.10 SilentAura handler with modeled client wrappers."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

from run_backtrack_ownership_tests import STUBS as BASE_STUBS

ROOT = Path(__file__).resolve().parents[2]
STUBS = dict(BASE_STUBS)
STUBS.update({
    "gg/vape/module/Mod.java": "package gg.vape.module;public class Mod {public boolean enabled=true;public boolean isEnabled(){return enabled;}public void onDisable(){}}",
    "gg/vape/module/combat/silentaura/SilentAuraClicker.java": "package gg.vape.module.combat.silentaura;import gg.vape.module.Mod;public class SilentAuraClicker extends Mod {}",
    "gg/vape/module/none/ClientSettings.java": "package gg.vape.module.none;public class ClientSettings {public static ClientSettings INSTANCE=new ClientSettings();public boolean enabled=true;public boolean isInputEnabled(){return enabled;}}",
    "gg/vape/config/ClientSettings.java": "package gg.vape.config;import gg.vape.wrapper.impl.KeyBinding;public class ClientSettings {public static boolean down=true,unsupported;public static boolean isKeyBindingDown(KeyBinding k){if(unsupported)throw new IllegalArgumentException();return down;}}",
    "gg/vape/input/InputEventDispatcher.java": "package gg.vape.input;public class InputEventDispatcher {public static final InputEventDispatcher INSTANCE=new InputEventDispatcher();public final InputFocusState focus=new InputFocusState();public static InputEventDispatcher getInstance(){return INSTANCE;}public InputFocusState getFocusState(){return focus;}}",
    "gg/vape/input/InputFocusState.java": "package gg.vape.input;public class InputFocusState {public boolean focused=true;public boolean isFocused(){return focused;}}",
    "gg/vape/event/impl/SyntheticAttackRequestEvent.java": "package gg.vape.event.impl;import gg.vape.module.Mod;public class SyntheticAttackRequestEvent {private final Mod source;private boolean canceled;public SyntheticAttackRequestEvent(Mod m){source=m;}public Mod getSource(){return source;}public boolean isCanceled(){return canceled;}public void setCancelled(boolean b){canceled=b;}}",
    "gg/vape/event/impl/EventWorldChange.java": "package gg.vape.event.impl;public class EventWorldChange {}",
    "gg/vape/wrapper/impl/ForgeVersion.java": "package gg.vape.wrapper.impl;public class ForgeVersion {public static ForgeVersion MC_1_7_10=new ForgeVersion();public boolean legacy=true;public boolean L(){return legacy;}}",
    "gg/vape/wrapper/impl/GuiScreen.java": "package gg.vape.wrapper.impl;import gg.vape.wrapper.Wrapper;public class GuiScreen extends Wrapper {public boolean open;public GuiScreen(){super(null);}public boolean isNotNull(){return open;}}",
    "gg/vape/wrapper/impl/KeyBinding.java": "package gg.vape.wrapper.impl;public class KeyBinding {}",
    "gg/vape/wrapper/impl/GameSettings.java": "package gg.vape.wrapper.impl;public class GameSettings {public KeyBinding F(){return new KeyBinding();}}",
    "gg/vape/wrapper/impl/WorldClient.java": "package gg.vape.wrapper.impl;public class WorldClient extends World {public WorldClient(){super(new Object());}}",
    "gg/vape/wrapper/impl/Entity.java": "package gg.vape.wrapper.impl;import gg.vape.wrapper.Wrapper;public class Entity extends Wrapper {public World world;public double x,y,z;public Entity(Object o){super(o);}public World getWorld(){return world;}public double z(){return x;}public double N(){return y;}public double h(){return z;}public double f(){return x;}public double H(){return y;}public double R(){return z;}public double i(double a,double b,double c){return Math.sqrt((x-a)*(x-a)+(y-b)*(y-b)+(z-c)*(z-c));}}",
    "gg/vape/wrapper/impl/EntityLivingBase.java": "package gg.vape.wrapper.impl;public class EntityLivingBase extends Entity {public int swings;public EntityLivingBase(Object o){super(o);}public void swingItem(){swings++;}}",
    "gg/vape/wrapper/impl/EntityPlayerSP.java": "package gg.vape.wrapper.impl;public class EntityPlayerSP extends AbstractClientPlayer {public EntityPlayerSP(){super(new Object());}}",
    "gg/vape/wrapper/impl/PlayerControllerMP.java": "package gg.vape.wrapper.impl;import gg.vape.wrapper.Wrapper;public class PlayerControllerMP extends Wrapper {public int attacks;public Entity target;public PlayerControllerMP(){super(new Object());}public void attackEntity(EntityPlayer p,Entity e){attacks++;target=e;}}",
    "gg/vape/wrapper/impl/Minecraft.java": "package gg.vape.wrapper.impl;public class Minecraft {public static WorldClient world;public static EntityPlayerSP player;public static PlayerControllerMP controller;public static GuiScreen screen=new GuiScreen();public static GameSettings settings=new GameSettings();public static Runnable onControllerLookup;public static WorldClient theWorld(){return world;}public static EntityPlayerSP thePlayer(){return player;}public static PlayerControllerMP playerController(){if(onControllerLookup!=null)onControllerLookup.run();return controller;}public static GuiScreen currentScreen(){return screen;}public static GameSettings gameSettings(){return settings;}}",
})
# Only the legacy attack path and its direct dependencies are stubbed. The
# actual SilentAura class comes from the supplied un-obfuscated payload.


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classpath", required=True, help="built un-obfuscated injection payload or class directory")
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="silent-aura-legacy-") as temp:
        base = Path(temp)
        classes = base / "classes"
        classes.mkdir()
        sources = []
        for name, text in STUBS.items():
            path = base / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
            sources.append(str(path))
        sources.append(str(ROOT / "tools/tests/SilentAuraLegacyInteractionTest.java"))
        cp = os.pathsep.join([str(classes), args.classpath])
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", cp, "-d", str(classes)] + sources,
                       cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", cp, "SilentAuraLegacyInteractionTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
