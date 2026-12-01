#!/usr/bin/env python3
"""Test the real ZeusClient with Netty EmbeddedChannel; no Minecraft required."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classpath", required=True, help="Built production classes/JAR and dependencies")
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    cp = os.pathsep.join(str(Path(part).resolve()) for part in args.classpath.split(os.pathsep))
    with tempfile.TemporaryDirectory(prefix="zeus-client-test-") as directory:
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", cp,
                        "-d", directory, str(ROOT / "tools/tests/ZeusFriendClientIntegrationTest.java")], cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", os.pathsep.join([directory, cp]), "ZeusFriendClientIntegrationTest"],
                       cwd=ROOT, check=True, timeout=30)

if __name__ == "__main__":
    main()
