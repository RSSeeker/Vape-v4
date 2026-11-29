#!/usr/bin/env python3
"""Exercise icon assignments, the supplied sheet and both fake-GL render paths."""
import argparse
from pathlib import Path
import re
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[2]


def registered_module_names():
    """Require deliberate icons for all top-level modules in ModManager.init()."""
    manager = (ROOT / "src/main/java/gg/vape/manager/ModManager.java").read_text(encoding="utf-8")
    init = manager[manager.index("public void init()"):manager.index("public boolean getState(")]
    classes = list(dict.fromkeys(re.findall(r"\bnew\s+(\w+)\s*\(", init)))
    names = []
    for class_name in classes:
        if class_name in {"ClientSettings", "SilentAuraClicker"}:
            continue  # Internal GUI settings and a Category.NONE submodule are not rows.
        paths = list((ROOT / "src/main/java/gg/vape/module").rglob(class_name + ".java"))
        if not paths:
            continue
        source = paths[0].read_text(encoding="utf-8")
        constructor = re.search(r"public\s+" + re.escape(class_name)
                                + r"\s*\([^)]*\)\s*\{\s*super\(\s*\"([^\"]+)\"", source, re.S)
        if constructor is None:
            raise AssertionError("Cannot find registered module name for " + class_name)
        names.append(constructor.group(1))
    names.append("Reload Scripts")
    return list(dict.fromkeys(names))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="inevitable-icons-") as directory:
        tmp = Path(directory)
        classes = tmp / "classes"
        classes.mkdir()
        sources = [
            "src/main/java/gg/vape/ui/click/frame/impl/inevitable/InevitableModuleIcons.java",
            "src/main/java/gg/vape/unmap/ImageParser.java",
            "src/main/java/gg/vape/unmap/ImageParser$Format.java",
            "tools/BuildInevitableModuleIcons.java",
            "tools/tests/InevitableModuleIconsTest.java",
        ]
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)]
                       + [str(ROOT / source) for source in sources], cwd=ROOT, check=True)
        generated = tmp / "regenerated.png"
        subprocess.run([args.java, "-cp", str(classes), "BuildInevitableModuleIcons",
                        str(ROOT / "assets/inevitable-module-icons"), str(generated)], cwd=ROOT, check=True)
        subprocess.run([args.java, "-Dicon.regenerated=" + str(generated), "-cp", str(classes),
                        "InevitableModuleIconsTest"] + registered_module_names(), cwd=ROOT, check=True)
    subprocess.run([sys.executable, str(ROOT / "tools/tests/run_inevitable_icon_render_tests.py"),
                    "--javac", args.javac, "--java", args.java], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
