#!/usr/bin/env python3
"""Exercise the real local-friend model/manager with headless client doubles."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "org/jetbrains/annotations/Nullable.java": "package org.jetbrains.annotations; public @interface Nullable {}",
    "gg/vape/ui/click/component/GuiComponent.java": "package gg.vape.ui.click.component; public class GuiComponent {}",
    "gg/vape/input/KeyboardCodeUtil.java": "package gg.vape.input; public class KeyboardCodeUtil { public static int convertLegacyKeyCode(int i){return i;} }",
    "gg/vape/Vape.java": """package gg.vape; import gg.vape.manager.client.FriendManager; public class Vape {
        public static final Vape INSTANCE=new Vape(); public FriendManager friends; public int saves;
        public FriendManager getFriendManager(){return friends;} public void saveAndStop(){saves++;}
        public Notifications getNotificationManager(){return new Notifications();} public static class Notifications {public void showInfo(String a,String b,long c){}}
    }""",
    "gg/vape/friend/OnlineFriend.java": """package gg.vape.friend; public class OnlineFriend {private final String name; public OnlineFriend(String n){name=n;} public boolean isVisible(){return true;} public String getMinecraftUsername(){return name;}}""",
    "gg/vape/friend/ui/OnlineFriendUiHelper.java": "package gg.vape.friend.ui; public class OnlineFriendUiHelper {public static void refreshMinecraftFriends(){}}",
    "gg/vape/mapping/MappedClasses.java": "package gg.vape.mapping; public class MappedClasses {public static Object lG=new Object();}",
    "gg/vape/notification/NotificationText.java": "package gg.vape.notification; public class NotificationText {public static String localize(String s){return s;}}",
    "gg/vape/utils/RayTraceUtil.java": "package gg.vape.utils; public class RayTraceUtil {public static gg.vape.wrapper.impl.RayTraceResult o(){return new gg.vape.wrapper.impl.RayTraceResult();}}",
    "gg/vape/value/BooleanValue.java": """package gg.vape.value; import java.util.function.Consumer; public class BooleanValue {private final boolean value; public BooleanValue(boolean b){value=b;} public static BooleanValue create(Object o,String n,boolean b,String... desc){return new BooleanValue(b);} public Boolean getEffectiveValue(){return value;} public void addChangeListener(Consumer<BooleanValue> f){} public void addDependentValues(Object... v){}}""",
    "gg/vape/value/ColorValue.java": "package gg.vape.value; import java.awt.Color; public class ColorValue {public static ColorValue create(Object o,String n,Color c){return new ColorValue();}}",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl; public class Minecraft {public static boolean isOnGameThread(){return true;}public static void v(Runnable r){r.run();}public static World theWorld(){return new World();}public static Screen currentScreen(){return new Screen();}public static class World {public boolean isNull(){return true;}public java.util.List<Object> X(){return java.util.Collections.emptyList();}}public static class Screen {public boolean isNotNull(){return false;}}}""",
    "gg/vape/wrapper/impl/Entity.java": "package gg.vape.wrapper.impl; public class Entity {public boolean isNull(){return true;} public boolean isInstance(Object c){return false;}}",
    "gg/vape/wrapper/impl/EntityLivingBase.java": "package gg.vape.wrapper.impl; public class EntityLivingBase extends Entity {public String getName(){return \"Steve\";}public java.util.UUID X$src$Ljava_util_UUID_$1o5dyg6(){return java.util.UUID.randomUUID();}}",
    "gg/vape/wrapper/impl/EntityPlayer.java": "package gg.vape.wrapper.impl; public class EntityPlayer extends EntityLivingBase {public EntityPlayer(Object o){}public void w$src$V$1iu649y(){}}",
    "gg/vape/wrapper/impl/EntityOtherPlayerMP.java": "package gg.vape.wrapper.impl; public class EntityOtherPlayerMP extends EntityPlayer {public EntityOtherPlayerMP(Entity e){super(e);}}",
    "gg/vape/wrapper/impl/RayTraceResult.java": "package gg.vape.wrapper.impl; public class RayTraceResult {public boolean isNull(){return true;}public Entity getEntity(){return new Entity();}}",
}
REAL = [
    "src/main/java/gg/vape/utils/Base64Util.java", "src/main/java/gg/vape/config/ConfigJsonUtils.java",
    "src/main/java/gg/vape/friend/TargetType.java", "src/main/java/gg/vape/friend/TargetEntry.java",
    "src/main/java/gg/vape/friend/FriendEntry.java", "src/main/java/gg/vape/friend/Friend.java",
    "src/main/java/gg/vape/friend/ExternalFriend.java", "src/main/java/gg/vape/manager/client/FriendManager.java",
    "tools/tests/LocalFriendIntegrationTest.java",
]


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gson", required=True)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args=parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="vape-local-friends-") as directory:
        root=Path(directory); classes=root/"classes"; classes.mkdir(); sources=[]
        for name,content in STUBS.items():
            path=root/name; path.parent.mkdir(parents=True, exist_ok=True); path.write_text(content,encoding="utf-8"); sources.append(str(path))
        sources += [str(ROOT/name) for name in REAL]
        gson=str(Path(args.gson).resolve())
        subprocess.run([args.javac,"--release","8","-encoding","UTF-8","-cp",gson,"-d",str(classes)]+sources,cwd=ROOT,check=True)
        subprocess.run([args.java,"-cp",os.pathsep.join([str(classes),gson]),"LocalFriendIntegrationTest"],cwd=ROOT,check=True,timeout=20)

if __name__ == "__main__": main()
