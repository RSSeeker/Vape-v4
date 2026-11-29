import gg.vape.compat.WalksyLibCompat;
import gg.vape.event.impl.EventPostRenderTick;
import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.event.impl.EventRender2D;
import gg.vape.module.none.ClientSettings;
import gg.vape.render.OffscreenRenderContext;
import gg.vape.wrapper.impl.Minecraft;

/** Real EventRender2D entry points with a headless render and task-queue environment. */
public final class Render2DGameThreadTest {
    private static int checks;
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message); checks++;
    }
    private static void expectDrain(Runnable callback, String label) throws Exception {
        final Thread[] executed = new Thread[1];
        Thread worker = new Thread(() -> Minecraft.v(() -> executed[0] = Thread.currentThread()));
        worker.start(); worker.join();
        check(executed[0] == null && Minecraft.pending() == 1, label + " starts queued");
        callback.run();
        check(executed[0] == Thread.currentThread() && Minecraft.pending() == 0, label + " drains on callback thread");
        check(Minecraft.gameThread == Thread.currentThread(), label + " marks the callback thread");
    }
    public static void main(String[] args) throws Exception {
        Minecraft.playerPresent = false;
        expectDrain(EventRender2D::createHud, "26.2 HUD with no player");
        expectDrain(EventRender2D::createGui, "26.2 GUI with no player");
        expectDrain(EventRender2D::create, "ordinary 2D with no player");
        expectDrain(() -> new EventPreRenderTick(.5f).fire(), "render update without a HUD pass");
        final Thread captured = Minecraft.gameThread;
        final Thread[] executed = new Thread[1];
        Thread worker = new Thread(() -> Minecraft.v(() -> executed[0] = Thread.currentThread()));
        worker.start(); worker.join();
        OffscreenRenderContext.offscreen = true;
        EventRender2D.createHud(); EventRender2D.createGui(); EventRender2D.createAtFramePresent();
        new EventPreRenderTick(.5f).fire();
        check(executed[0] == null && Minecraft.pending() == 1, "offscreen passes defer queued work");
        check(Minecraft.gameThread == captured, "offscreen passes do not replace the captured thread");
        OffscreenRenderContext.offscreen = false;
        new EventPreRenderTick(.5f).fire();
        check(executed[0] == Thread.currentThread() && Minecraft.pending() == 0,
                "queued work runs after the offscreen camera is restored");
        WalksyLibCompat.deferred = true;
        expectDrain(EventRender2D::create, "deferred ordinary draw guard");
        expectDrain(EventRender2D::createHud, "deferred HUD guard");
        expectDrain(EventRender2D::createGui, "deferred GUI guard");
        WalksyLibCompat.deferred = false;
        Minecraft.playerPresent = true;
        int hud = ClientSettings.INSTANCE.hudRenders;
        EventRender2D.createHud();
        check(ClientSettings.INSTANCE.hudRenders == hud + 1, "HUD still draws when a player exists");
        int posts = EventPostRenderTick.fires;
        ClientSettings.INSTANCE.inputEnabled = false;
        EventRender2D.createGui();
        check(EventPostRenderTick.fires == posts + 1, "GUI still dispatches its post-render tick when open");
        System.out.println("Render 2D game-thread queue: " + checks + " headless callback assertions passed");
    }
}
