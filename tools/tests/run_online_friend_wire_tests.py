#!/usr/bin/env python3
"""Two real TCP clients exercise the experimental file-backed Zeus service.

This proves the local protocol/store path, not that a shared public service is
available or that a real Minecraft client can authenticate to one.
"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "org/jetbrains/annotations/Nullable.java": "package org.jetbrains.annotations; public @interface Nullable {}",
    "gg/vape/ui/click/component/GuiComponent.java": "package gg.vape.ui.click.component; public class GuiComponent {}",
    "gg/vape/input/KeyboardCodeUtil.java": "package gg.vape.input; public class KeyboardCodeUtil {public static int convertLegacyKeyCode(int n){return n;}}",
}
REAL = ["src/main/java/gg/vape/config/ConfigJsonUtils.java", "src/main/java/gg/vape/utils/Base64Util.java",
        "tools/tests/OnlineFriendWireIntegrationTest.java"]
REAL += [str(p.relative_to(ROOT)) for p in sorted((ROOT / "src/main/java/gg/vape/service/store").glob("*.java"))]
REAL += [str(p.relative_to(ROOT)) for p in sorted((ROOT / "src/main/java/gg/vape/service/zeus").glob("*.java"))]


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classpath", required=True, help="Classpath containing Gson and Netty")
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args=parser.parse_args()
    cp=os.pathsep.join(str(Path(p).resolve()) for p in args.classpath.split(os.pathsep))
    with tempfile.TemporaryDirectory(prefix="vape-zeus-wire-") as directory:
        root=Path(directory); classes=root/"classes"; classes.mkdir(); sources=[]
        for name,content in STUBS.items():
            path=root/name; path.parent.mkdir(parents=True,exist_ok=True); path.write_text(content,encoding="utf-8"); sources.append(str(path))
        sources += [str(ROOT/name) for name in REAL]
        subprocess.run([args.javac,"--release","8","-encoding","UTF-8","-cp",cp,"-d",str(classes)]+sources,cwd=ROOT,check=True)
        subprocess.run([args.java,"-cp",os.pathsep.join([str(classes),cp]),"OnlineFriendWireIntegrationTest",str(root/"service.json")],cwd=ROOT,check=True,timeout=40)

if __name__ == "__main__": main()
