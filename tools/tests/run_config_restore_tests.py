#!/usr/bin/env python3
"""Cross-process local profile persistence using real sync/profile/disk code.

Vape's two configuration methods are compiled verbatim from Vape.java. Game,
UI and network collaborators are doubles; this is not a live Minecraft test.
"""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

import run_sync_integration_tests as support

ROOT = Path(__file__).resolve().parents[2]
STUBS = dict(support.STUBS)


def method(signature):
    source = (ROOT / "src/main/java/gg/vape/Vape.java").read_text(encoding="utf-8")
    start = source.index(signature)
    opening = source.index("{", start)
    depth = 0
    for index in range(opening, len(source)):
        if source[index] == "{":
            depth += 1
        elif source[index] == "}":
            depth -= 1
            if depth == 0:
                return source[start:index + 1]
    raise ValueError("unclosed method " + signature)


def replace_once(text, before, after):
    if text.count(before) != 1:
        raise ValueError("expected one occurrence of: " + before)
    return text.replace(before, after)


load = method("public void loadConfigData(JsonObject configRoot, boolean useNewOtherDataKey)")
apply = method("public void applyLoadedProfileSelection()")
for old, new in (("this.publicProfileSettings", "this.settings"),
                 ("this.friendManager", "this.friends"),
                 ("this.profilesManager", "this.profiles"),
                 ("this.independentSettingsManager", "this.independent")):
    load = load.replace(old, new)
    apply = apply.replace(old, new)
vape = STUBS["gg/vape/Vape.java"]
vape = replace_once(vape, "public int saves;", "public final Friends friends=new Friends(); public final Registry independent=new Registry(); public int saves;")
vape = replace_once(vape, "public Registry getSettingsManager(){return values;}", "public Registry getSettingsManager(){return independent;}")
vape = replace_once(vape, "public Friends getFriendManager(){return new Friends();}", "public Friends getFriendManager(){return friends;}")
vape = replace_once(vape, "public void loadConfigData(JsonObject d,boolean b){}", load)
vape = replace_once(vape, "public void applyLoadedProfileSelection(){}", apply)
vape = replace_once(vape, "public static void logThrowable(Throwable t){throw new RuntimeException(t);}", "public static void logThrowable(Throwable t){t.printStackTrace();}")
vape = replace_once(vape, "public List<Value<?,?>> getValues(){return all;} public JsonArray toJson(){return new JsonArray();} public void loadJson(JsonArray a){}",
                    "public List<Value<?,?>> getValues(){return all;} public JsonArray contents=new JsonArray(); public JsonArray toJson(){return contents;} public void loadIndependentSettings(JsonArray a){contents=a;} public void loadJson(JsonArray a){}")
vape = replace_once(vape, "public JsonObject toJson(){return new JsonObject();}} public static class Enemies",
                    "public JsonArray contents=new JsonArray(); public JsonArray toJson(){return contents;} public void loadFriends(JsonArray a){contents=a;}} public static class Enemies")
STUBS["gg/vape/Vape.java"] = vape
settings = STUBS["gg/vape/config/PublicProfileSettings.java"]
settings = replace_once(settings, "public static class Flag", "public Profile selected; public Profile getSelectedProfile(){return selected;} public static Profile setSelectedProfile(PublicProfileSettings s,Profile p){return s.selected=p;} public static class Flag")
STUBS["gg/vape/config/PublicProfileSettings.java"] = settings
STUBS["gg/vape/config/ClientSettings.java"] = replace_once(STUBS["gg/vape/config/ClientSettings.java"],
    "public static boolean isReservedEntity", "public void checkFreecamStateOnInject(){} public static boolean isReservedEntity")
STUBS["gg/vape/module/none/ClientSettings.java"] = replace_once(STUBS["gg/vape/module/none/ClientSettings.java"],
    "public boolean isMainGuiStack(){return true;}", "public boolean isMainGuiStack(){return false;}")
REAL = [name for name in support.REAL if name != "tools/tests/SyncIntegrationTest.java"] + ["tools/tests/ConfigRestoreIntegrationTest.java"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gson", required=True)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    gson = Path(args.gson).resolve()
    with tempfile.TemporaryDirectory(prefix="vape-config-restore-") as directory:
        root = Path(directory)
        sources = []
        for name, content in STUBS.items():
            path = root / "stubs" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources += [str(ROOT / name) for name in REAL]
        classes = root / "classes"
        classes.mkdir()
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-cp", str(gson), "-d", str(classes)] + sources, cwd=ROOT, check=True)
        for phase in ("write", "read", "read-again", "corrupt"):
            subprocess.run([args.java, "-Dvape.directory=" + str(root / "data"), "-cp", os.pathsep.join([str(classes), str(gson)]), "gg.vape.sync.ConfigRestoreIntegrationTest", phase], cwd=ROOT, check=True, timeout=20)


if __name__ == "__main__":
    main()
