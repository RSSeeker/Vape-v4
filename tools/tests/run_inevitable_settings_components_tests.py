#!/usr/bin/env python3
"""Exercise real payload UI components with only native/GL boundaries doubled."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--classpath", required=True,
                        help="Injection payload JAR, or production classes and their dependency classpath")
    args = parser.parse_args()
    stubs = sorted((ROOT / "tools/tests/inevitable_settings_stubs").rglob("*.java"))
    test = ROOT / "tools/tests/InevitableSettingsComponentsTest.java"
    with tempfile.TemporaryDirectory(prefix="inevitable-settings-components-") as out:
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-cp", args.classpath,
                        "-d", out, *map(str, stubs), str(test)], cwd=ROOT, check=True)
        subprocess.run(["java", "-Djava.awt.headless=true", "-cp", out + os.pathsep + args.classpath,
                        "InevitableSettingsComponentsTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
