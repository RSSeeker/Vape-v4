import gg.vape.event.impl.EventPacketReceive;
import gg.vape.event.impl.EventPreTick;
import gg.vape.event.impl.EventWorldChange;
import gg.vape.module.combat.KnockbackDelay;
import gg.vape.module.control.SharedModuleControlClaims;
import gg.vape.utils.RotationUtil;
import gg.vape.utils.network.PacketDispatchGuard;
import gg.vape.value.BooleanValue;
import gg.vape.value.NumberValue;
import gg.vape.value.RandomValue;
import gg.vape.wrapper.impl.*;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Tests real hold/replay/session code with a controlled event-loop double. */
public final class KnockbackDelayTest {
    private static int checks;
    private static NetworkManager network;
    private static NetHandlerPlayClientImpl handler;
    private static KnockbackDelay mod;
    private static void check(boolean ok, String message) { ++checks; if (!ok) throw new AssertionError(message); }
    private static Field field(String name) throws Exception {Field f=KnockbackDelay.class.getDeclaredField(name);f.setAccessible(true);return f;}
    private static void reset() throws Exception {
        PacketDispatchGuard.b.reset();
        SharedModuleControlClaims.secondaryAction.clearClaimed();
        network = new NetworkManager();
        handler = new NetHandlerPlayClientImpl(network);
        Minecraft.world = new WorldClient();
        Minecraft.player = new EntityPlayerSP();
        Minecraft.player.handler = handler;
        RotationUtil.target = new EntityLivingBase();
        RotationUtil.entered = RotationUtil.release = null;
        mod = new KnockbackDelay();
        ((NumberValue)field("chance").get(mod)).value = 100;
        ((RandomValue)field("airDelay").get(mod)).value = 1000;
        ((RandomValue)field("groundDelay").get(mod)).value = 1000;
        tick();
    }
    private static void tick() { mod.onTick(new EventPreTick(Minecraft.world, Minecraft.player)); }
    private static Packet packet(String name, boolean velocity) {
        Packet p=new Packet(name); if(velocity)p.affected=Minecraft.player; return p;
    }
    private static EventPacketReceive event(Packet p) {
        return new EventPacketReceive(Minecraft.world, Minecraft.player, network, handler, p);
    }
    private static boolean receive(Packet p) {
        EventPacketReceive event=event(p);
        mod.onPacketReceive(event);
        // In the real bus PacketDispatchGuard's HIGHEST listener runs after
        // KnockbackDelay even when the receive event was canceled.
        PacketDispatchGuard.b.J(p);
        return event.isCanceled();
    }
    private static void due() throws Exception { field("releaseTime").setLong(mod, 0); }
    private static void disable() { mod.enabled=false;mod.onDisable(); }
    private static void blockScanAndInvalidate(boolean disable) throws Exception {
        final EventPreTick oldTick = new EventPreTick(Minecraft.world, Minecraft.player);
        RotationUtil.entered=new CountDownLatch(1);RotationUtil.release=new CountDownLatch(1);
        AtomicReference<Throwable> failure=new AtomicReference<Throwable>();
        Thread scan=new Thread(() -> {try{mod.onTick(oldTick);}catch(Throwable t){failure.set(t);}});
        scan.start();
        check(RotationUtil.entered.await(3, TimeUnit.SECONDS), "target scan entered controlled block");
        if(disable) disable(); else mod.onWorldChange(new EventWorldChange());
        RotationUtil.release.countDown();scan.join(3000);
        check(!scan.isAlive() && failure.get()==null, "blocked scan completes without failure");
        check(field("target").get(mod)==null, "an invalidated scan cannot restore its stale target");
        RotationUtil.entered=RotationUtil.release=null;
    }
    public static void main(String[] args) throws Exception {
        reset();
        Packet velocity=packet("velocity",true), next=packet("next",false);
        check(receive(velocity), "eligible player velocity starts a hold");
        check(SharedModuleControlClaims.secondaryAction.isClaimed(), "holding marks the action claim");
        check(receive(next), "following packets join the same ordered hold");
        check(PacketDispatchGuard.b.replayed.isEmpty(), "no packets replay before release");
        tick();
        check(network.channel.tasks.isEmpty(), "future release does not schedule a replay");
        due();tick();
        check(network.channel.tasks.size()==1, "due release is scheduled on its owning event loop");
        Packet third=packet("third",false);
        check(receive(third), "packet arriving before scheduled flush joins the batch");
        tick();
        check(network.channel.tasks.size()==1, "only one due flush is scheduled per hold");
        network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.equals(Arrays.asList(velocity,next,third)), "batch replays once in receive order");
        check(!SharedModuleControlClaims.secondaryAction.isClaimed(), "replayed batch clears its claim");
        check(PacketDispatchGuard.b.marked.isEmpty(), "replay leaves no packet markers");
        check(!receive(packet("later",false)), "normal traffic resumes after replay");

        reset();
        Packet original=packet("original velocity",true), replacement=packet("modified velocity",false);
        EventPacketReceive firstEvent=event(original);
        mod.onPacketReceive(firstEvent);
        firstEvent.setPacket(replacement); // later Velocity-like listener at NORMAL
        PacketDispatchGuard.b.J(firstEvent.getPacket()); // HIGHEST cleanup sees the replacement
        due();
        Packet lastOriginal=packet("later original",false), lastReplacement=packet("later replacement",false);
        EventPacketReceive secondEvent=event(lastOriginal);
        network.channel.inLoop=true;
        mod.onPacketReceive(secondEvent);
        check(secondEvent.isCanceled() && PacketDispatchGuard.b.replayed.isEmpty()
                        && network.channel.tasks.size()==1,
                "due replay is deferred even when receive runs on the event loop");
        secondEvent.setPacket(lastReplacement);
        PacketDispatchGuard.b.J(secondEvent.getPacket());
        network.channel.inLoop=false;network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.equals(Arrays.asList(replacement,lastReplacement)),
                "later listeners' packet replacements are replayed in order");
        check(PacketDispatchGuard.b.marked.isEmpty(),
                "replaced events clean up the original packet markers too");

        reset();receive(packet("event-loop disable",true));
        network.channel.inLoop=true;disable();
        check(PacketDispatchGuard.b.replayed.isEmpty() && network.channel.tasks.size()==1,
                "disable on the event loop also defers replay until the current dispatch finishes");
        network.channel.inLoop=false;network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.size()==1, "deferred disable replay completes once");

        reset();
        EventPacketReceive already=event(packet("claimed elsewhere",true));already.setCancelled(true);
        mod.onPacketReceive(already);
        check(already.isCanceled() && !SharedModuleControlClaims.secondaryAction.isClaimed(),
                "already-canceled packets are not independently retained");
        Packet marked=packet("marked",true);PacketDispatchGuard.b.R(marked);
        mod.onPacketReceive(event(marked));
        check(PacketDispatchGuard.b.marked.contains(marked), "existing replay marker is not stolen");
        PacketDispatchGuard.b.J(marked);
        check(receive(packet("real velocity",true)), "a fresh packet can still start a hold");

        reset();((NumberValue)field("chance").get(mod)).value=0;
        check(!receive(packet("chance zero",true)), "zero chance does not hold velocity");
        reset();((BooleanValue)field("waterCheck").get(mod)).value=true;Minecraft.player.water=true;
        check(!receive(packet("water",true)), "water guard prevents a hold");
        reset();((RandomValue)field("airDelay").get(mod)).value=0;
        check(!receive(packet("zero interval",true)), "zero delay does not cancel a packet");
        reset();RotationUtil.target=null;tick();
        check(!receive(packet("no target",true)), "no target prevents a hold");
        reset();
        Packet other=packet("other entity",false);other.affected=new Entity();
        check(!receive(other), "other entities' velocity does not start a hold");
        reset();
        NetHandlerPlayClientImpl wrong=new NetHandlerPlayClientImpl(new NetworkManager());
        EventPacketReceive wrongEvent=new EventPacketReceive(Minecraft.world,Minecraft.player,network,wrong,packet("wrong handler",true));
        mod.onPacketReceive(wrongEvent);
        check(!wrongEvent.isCanceled() && !SharedModuleControlClaims.secondaryAction.isClaimed(),
                "a packet from a different handler is not captured");

        reset();velocity=packet("disabled batch",true);next=packet("disabled next",false);
        receive(velocity);receive(next);disable();
        check(!SharedModuleControlClaims.secondaryAction.isClaimed(), "disable detaches and clears the held claim");
        check(network.channel.tasks.size()==1 && PacketDispatchGuard.b.replayed.isEmpty(),
                "disable schedules replay rather than replaying on the caller thread");
        network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.equals(Arrays.asList(velocity,next)), "disable flushes same-session packets in order");

        reset();receive(packet("old world",true));disable();Minecraft.world=new WorldClient();
        network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.isEmpty(), "disable replay drops the old batch if the world has changed");
        reset();receive(packet("closed channel",true));disable();network.channel.open=false;
        network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.isEmpty(), "a closed channel prevents stale replay");
        reset();receive(packet("old handler",true));disable();Minecraft.player.handler=new NetHandlerPlayClientImpl(new NetworkManager());
        network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.isEmpty(), "a changed player handler prevents stale replay");

        reset();receive(packet("before world event",true));
        mod.onWorldChange(new EventWorldChange());
        check(!SharedModuleControlClaims.secondaryAction.isClaimed() && PacketDispatchGuard.b.replayed.isEmpty(),
                "world-change event discards old-session packets and clears claim");
        check(!receive(packet("after reset without scan",true)), "world-change invalidates target until a fresh scan");
        tick();check(receive(packet("after fresh scan",true)), "fresh target scan permits the next session");

        reset();receive(packet("old world queued",true));
        Minecraft.world=new WorldClient();
        check(!receive(packet("new world packet",false)), "context mismatch does not capture the new packet");
        check(!SharedModuleControlClaims.secondaryAction.isClaimed() && PacketDispatchGuard.b.replayed.isEmpty(),
                "context mismatch discards the old hold and its claim");
        reset();receive(packet("due but stale",true));due();tick();
        check(network.channel.tasks.size()==1, "due flush is waiting on its event loop");
        mod.onWorldChange(new EventWorldChange());network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.isEmpty(), "a previously scheduled flush cannot replay an invalidated batch");

        reset();receive(packet("first",true));receive(packet("second",false));due();tick();
        PacketDispatchGuard.b.duringReplay=() -> Minecraft.world=new WorldClient();
        network.channel.runAll();
        check(PacketDispatchGuard.b.replayed.size()==1, "context is rechecked between replayed packets");
        check(!SharedModuleControlClaims.secondaryAction.isClaimed(), "mid-replay context change leaves no claim");

        reset();blockScanAndInvalidate(false);
        check(!receive(packet("world invalidated scan",true)), "blocked scan cannot authorize an old-world velocity");
        reset();blockScanAndInvalidate(true);
        check(!receive(packet("disabled scan",true)), "disabled module cannot retain a packet after blocked scan");
        System.out.println("KnockbackDelay lifecycle: " + checks + " assertions passed (modeled event loop)");
    }
}
