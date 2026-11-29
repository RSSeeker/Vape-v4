#!/usr/bin/env python3
"""Test real version detection against isolated fake game loaders and optional client JARs."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
FIXTURE = {
    "net/minecraft/client/Minecraft.java": "package net.minecraft.client; public class Minecraft { private static Minecraft instance; public static Minecraft getInstance(){return instance;} }",
    "net/minecraft/world/level/Level.java": "package net.minecraft.world.level; public class Level {}",
    "net/minecraft/client/multiplayer/ClientLevel.java": "package net.minecraft.client.multiplayer; public class ClientLevel extends net.minecraft.world.level.Level {}",
    "net/minecraft/client/player/AbstractClientPlayer.java": "package net.minecraft.client.player; public class AbstractClientPlayer {}",
    "net/minecraft/client/player/LocalPlayer.java": "package net.minecraft.client.player; public class LocalPlayer extends AbstractClientPlayer {}",
    "net/minecraft/SharedConstants.java": """package net.minecraft;
        public class SharedConstants {
            public static Version getCurrentVersion(){return new Version();}
            public static class Version {
                public String id(){return System.getProperty("test.world.id", "26.2");}
                public String name(){return System.getProperty("test.world.name", "26.2");}
                public boolean stable(){return Boolean.parseBoolean(System.getProperty("test.world.stable", "true"));}
            }
        }""",
}
OTHER_FIXTURES = {
    "sdl": {"com/mojang/blaze3d/platform/SDLEventHandler.java": "package com.mojang.blaze3d.platform; public class SDLEventHandler {}"},
    "intermediary": {"net/minecraft/class_310.java": "package net.minecraft; public class class_310 {}"},
    "broken": {"gfj.java": "public class gfj extends MissingParent {}", "MissingParent.java": "public class MissingParent {}"},
    "empty": {},
}


def compile_sources(javac, root, label, sources):
    output = root / (label + "-classes")
    output.mkdir()
    paths = []
    for name, content in sources.items():
        path = root / (label + "-sources") / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        paths.append(str(path))
    if paths:
        subprocess.run([javac, "--release", "8", "-encoding", "UTF-8", "-d", str(output)] + paths,
                       cwd=ROOT, check=True)
    return output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    parser.add_argument("--gson", required=True, help="Gson 2.10.1 jar")
    parser.add_argument("--client-262", help="optional real 26.2 client jar for resource probe")
    parser.add_argument("--client-263", help="optional real 26.3 client jar for resource probe")
    args = parser.parse_args()
    gson = str(Path(args.gson).resolve())
    with tempfile.TemporaryDirectory(prefix="vape-version-guard-") as temporary:
        root = Path(temporary)
        game = compile_sources(args.javac, root, "game", FIXTURE)
        other = {name: compile_sources(args.javac, root, name, sources)
                 for name, sources in OTHER_FIXTURES.items()}
        # A linkage failure for the first legacy name must not hide a named
        # client that is available through the same loader.
        (other["broken"] / "MissingParent.class").unlink()
        output = root / "tests"
        output.mkdir()
        cp = os.pathsep.join([str(output), gson])
        sources = ["src/main/java/gg/vape/reflect/MinecraftRuntimeGuard.java",
                   "src/main/java/gg/vape/reflect/Vanilla262Mappings.java",
                   "tools/tests/ModernVersionGuardTest.java"]
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", gson,
                        "-d", str(output)] + [str(ROOT / name) for name in sources], cwd=ROOT, check=True)
        java_args = [str(root), str(game), str(other["sdl"]), str(other["intermediary"]),
                     str(other["broken"]), str(other["empty"]), args.client_262 or "", args.client_263 or ""]
        subprocess.run([args.java, "-cp", cp, "ModernVersionGuardTest"] + java_args, cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
