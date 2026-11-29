#!/usr/bin/env python3
"""Exercise the production favorites codec with Gson and headless module/UI doubles."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/Vape.java": """package gg.vape; import gg.vape.manager.ModManager;
        public class Vape { public static final Vape INSTANCE = new Vape(); public final ModManager mods = new ModManager(); public int saves;
        public ModManager getModManager(){return mods;} public void saveAndStop(){saves++;} }""",
    "gg/vape/manager/ModManager.java": """package gg.vape.manager; import java.util.*; import gg.vape.module.Mod;
        public class ModManager { private final List<Mod> mods=new ArrayList<Mod>(); public void add(Mod... items){mods.addAll(Arrays.asList(items));}
        public Mod getMod(String name){for(Mod m:mods)if(m.getName().equals(name))return m;return null;}
        public <T extends Mod> T getMod(Class<T> type){for(Mod m:mods)if(type.isInstance(m))return type.cast(m);return null;} }""",
    "gg/vape/module/Mod.java": """package gg.vape.module; public class Mod { private final String name; private boolean favorite; public boolean enabled;
        public Mod(String name){this.name=name;} public String getName(){return name;} public boolean isFavorite(){return favorite;}
        public void setFavorite(boolean value){favorite=value;} public boolean isEnabled(){return enabled;} }""",
    "gg/vape/ui/click/frame/impl/VisibleModuleListFrame.java": """package gg.vape.ui.click.frame.impl;
        public class VisibleModuleListFrame {public static int refreshes; public static void e(){refreshes++;}}""",
}
for name in ("LeftClicker", "AimAssist", "Reach", "Velocity"):
    STUBS["gg/vape/module/combat/" + name + ".java"] = (
        'package gg.vape.module.combat; public class ' + name
        + ' extends gg.vape.module.Mod {public ' + name + '(){super("' + name + '");}}')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--gson", required=True)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    gson = Path(args.gson).resolve()
    if not gson.is_file():
        parser.error("Gson JAR does not exist: " + str(gson))
    with tempfile.TemporaryDirectory(prefix="favorites-test-") as directory:
        tmp = Path(directory)
        sources = []
        for name, content in STUBS.items():
            path = tmp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources.extend(str(ROOT / name) for name in (
            "src/main/java/gg/vape/config/ModuleProfileMetadataCodec.java",
            "tools/tests/ModuleProfileMetadataTest.java"))
        classes = tmp / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", str(gson),
                        "-d", str(classes)] + sources, cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", os.pathsep.join((str(classes), str(gson))),
                        "ModuleProfileMetadataTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
