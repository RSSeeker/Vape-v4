import gg.vape.event.impl.EventPacketReceive;
import gg.vape.module.blatant.Backtrack;
import gg.vape.utils.network.InboundPingQueue;
import gg.vape.utils.network.PacketDispatchGuard;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.NetHandlerPlayClientImpl;
import gg.vape.wrapper.impl.Packet;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/** Runs the built packet listeners with minimal network doubles, not a Minecraft client. */
public final class BacktrackOwnershipTest {
    private static int checks;
    public static final class ClientboundKeepAlive {}
    public static final class Handler {
        public int received;
        public void handle(ClientboundKeepAlive p) {received++;}
    }
    private static void check(boolean ok,String message){++checks;if(!ok)throw new AssertionError(message);}
    private static Field field(Class<?> owner,String name)throws Exception{Field f=owner.getDeclaredField(name);f.setAccessible(true);return f;}
    private static Object allocate(Class<?> type)throws Exception{
        Class<?> unsafe=Class.forName("sun.misc.Unsafe");Field f=unsafe.getDeclaredField("theUnsafe");f.setAccessible(true);
        Method alloc=unsafe.getMethod("allocateInstance",Class.class);return alloc.invoke(f.get(null),type);
    }
    @SuppressWarnings("unchecked")
    public static void main(String[] args)throws Exception {
        Backtrack backtrack=(Backtrack)allocate(Backtrack.class);
        Map<Packet,Long> held=new LinkedHashMap<Packet,Long>();
        field(Backtrack.class,"queuedPackets").set(backtrack,held);
        field(Backtrack.class,"dispatchGuard").set(backtrack,PacketDispatchGuard.b);
        field(Backtrack.class,"activeTargetId").setInt(backtrack,7);
        field(Backtrack.class,"pendingTargetId").setInt(backtrack,9);
        Handler handler=new Handler();Minecraft.handler=new NetHandlerPlayClientImpl(handler);
        Packet due=new Packet(new Object(),false), future=new Packet(new Object(),false);
        held.put(due,0L);held.put(future,Long.MAX_VALUE);
        Packet incoming=new Packet(new ClientboundKeepAlive(),true);
        EventPacketReceive claimed=new EventPacketReceive(incoming,Minecraft.handler,true);
        backtrack.onPacketReceive(claimed);
        check(PacketDispatchGuard.b.replayed.size()==1 && PacketDispatchGuard.b.replayed.get(0)==due,
                "Backtrack drains its own earlier due packet before checking cancellation");
        check(held.size()==1 && held.containsKey(future),"a not-yet-due earlier packet remains queued");
        check(PacketDispatchGuard.b.seen==0 && claimed.packetReads==0 && claimed.worldReads==0,
                "a canceled incoming packet is not inspected or claimed by Backtrack");
        check(field(Backtrack.class,"pendingTargetId").getInt(backtrack)==9
                && field(Backtrack.class,"activeTargetId").getInt(backtrack)==7,
                "a canceled incoming packet cannot promote the pending target");
        check(claimed.isCanceled(),"Backtrack preserves the earlier listener's cancellation");

        InboundPingQueue queue=new InboundPingQueue();
        InboundPingQueue.setEnabled(true);
        queue.onPacketReceive(claimed);
        check(claimed.packetReads==0,"InboundPingQueue does not inspect a packet canceled by another listener");
        InboundPingQueue.flush();
        check(handler.received==0,"the previously canceled heartbeat is not replayed by the ping queue");
        EventPacketReceive fresh=new EventPacketReceive(new Packet(new ClientboundKeepAlive(),true),Minecraft.handler,false);
        queue.onPacketReceive(fresh);
        check(fresh.isCanceled() && fresh.packetReads==1,"an unclaimed heartbeat remains eligible for the ping queue");
        InboundPingQueue.flush();
        check(handler.received==1,"the ping queue replays its own claimed heartbeat exactly once");
        InboundPingQueue.setEnabled(false);
        queue.onPacketReceive(new EventPacketReceive(new Packet(new ClientboundKeepAlive(),true),Minecraft.handler,false));
        InboundPingQueue.flush();
        check(handler.received==1,"the disabled ping queue does not capture another heartbeat");
        System.out.println("Packet ownership: "+checks+" assertions passed (built listeners and network doubles)");
    }
}
