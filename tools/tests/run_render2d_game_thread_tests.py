#!/usr/bin/env python3
"""Exercise the real 2D entry points and queued game-thread work with render doubles."""
import argparse
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
    "gg/vape/event/EventListeners.java": "package gg.vape.event; public class EventListeners {}",
    "gg/vape/event/Event.java": "package gg.vape.event; public abstract class Event {public abstract EventListeners getListeners(); public boolean fire(){return false;}}",
    "gg/vape/event/impl/EventPostRenderTick.java": "package gg.vape.event.impl; public class EventPostRenderTick {public static int fires; public boolean fire(){fires++;return false;}}",
    "gg/vape/event/impl/EventRenderTickBase.java": "package gg.vape.event.impl; import gg.vape.wrapper.impl.DeltaTracker; public class EventRenderTickBase {public EventRenderTickBase(float f){}public EventRenderTickBase(DeltaTracker d){}public boolean fire(){return false;}}",
    "gg/vape/wrapper/impl/DeltaTracker.java": "package gg.vape.wrapper.impl;public class DeltaTracker {public DeltaTracker(Object o){}}",
    "gg/vape/utils/render/shader/ShaderProgram.java": "package gg.vape.utils.render.shader;public class ShaderProgram {public static void setCurrentProgramId(int i){}}", 
    "gg/vape/compat/WalksyLibCompat.java": "package gg.vape.compat; public class WalksyLibCompat {public static boolean deferred; public static boolean needsDeferredGui(){return deferred;} public static boolean isDeferredPass(){return false;}}",
    "gg/vape/render/OffscreenRenderContext.java": "package gg.vape.render; public class OffscreenRenderContext {public static boolean offscreen; public static boolean isRenderingOffscreen(){return offscreen;}}",
    "gg/vape/runtime/NativeBridge.java": "package gg.vape.runtime; public class NativeBridge {public static boolean isBadlion189Runtime(){return false;}}",
    "gg/vape/ui/click/GuiScreenNativeCallbackBridge.java": "package gg.vape.ui.click; public class GuiScreenNativeCallbackBridge {public static void drawScreen(Object o,int x,int y,float p){}}",
    "gg/vape/utils/render/RenderBatchManager.java": "package gg.vape.utils.render; public class RenderBatchManager {public static void resetGuiBlendEnsure(){} public static void ensureGuiBlendState(){}}",
    "gg/vape/utils/render/GuiRenderPrimitives.java": "package gg.vape.utils.render; public class GuiRenderPrimitives {public static void o(int x,int y){} public static void L(int x,int y){}}",
    "gg/vape/wrapper/impl/GlStateManager.java": "package gg.vape.wrapper.impl; public class GlStateManager {public static void tryBlendFuncSeparate(int a,int b,int c,int d){}}",
    "gg/vape/wrapper/impl/ForgeVersion.java": "package gg.vape.wrapper.impl; public class ForgeVersion {public static final ForgeVersion MC_1_17=new ForgeVersion(); public boolean d(){return true;}}",
    "gg/vape/wrapper/impl/Minecraft.java": """package gg.vape.wrapper.impl; import java.util.concurrent.*; public class Minecraft {
        public static Thread gameThread; public static boolean playerPresent; private static final ConcurrentLinkedQueue<Runnable> queue=new ConcurrentLinkedQueue<Runnable>();
        public static void markGameThread(){gameThread=Thread.currentThread();} public static void runPendingGameThreadTasks(){Runnable r;while((r=queue.poll())!=null)r.run();}
        public static void v(Runnable r){queue.add(r);} public static int pending(){return queue.size();} public static Player thePlayer(){return new Player();}
        public static int J(){return 100;} public static int h(){return 100;} public static class Player {public boolean isNull(){return !playerPresent;}}
    }""",
    "gg/vape/module/none/ClientSettings.java": """package gg.vape.module.none; public class ClientSettings {public static final ClientSettings INSTANCE=new ClientSettings();
        public int hudRenders;public boolean inputEnabled=true;public void renderHudOverlay(){hudRenders++;}public boolean isInputEnabled(){return inputEnabled;}public void onTick(){}}
    """,
    "gg/vape/notification/NotificationManager.java": "package gg.vape.notification; public class NotificationManager {public void renderNotifications(){}}",
    "gg/vape/Vape.java": """package gg.vape; import gg.vape.module.none.ClientSettings; import gg.vape.notification.NotificationManager;
        public class Vape {public static final Vape INSTANCE=new Vape();public Mods getModManager(){return new Mods();}public NotificationManager getNotificationManager(){return null;}
        public static class Mods {public ClientSettings getMod(Class<?> c){return ClientSettings.INSTANCE;}}}
    """,
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="vape-render2d-test-") as directory:
        temp = Path(directory)
        classes = temp / "classes"
        classes.mkdir()
        sources = []
        for name, content in STUBS.items():
            path = temp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
            sources.append(str(path))
        sources += [str(ROOT / "src/main/java/gg/vape/event/impl/EventRender2D.java"),
                    str(ROOT / "src/main/java/gg/vape/event/impl/EventPreRenderTick.java"),
                    str(ROOT / "tools/tests/Render2DGameThreadTest.java")]
        subprocess.run([args.javac, "--release", "8", "-encoding", "UTF-8", "-d", str(classes)]
                       + sources, cwd=ROOT, check=True)
        subprocess.run([args.java, "-cp", str(classes), "Render2DGameThreadTest"], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
