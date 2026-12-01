import gg.vape.protocol.ZeusClient;
import gg.vape.friend.UserModel;
import gg.vape.protocol.packet.FriendDeletePacket;
import gg.vape.protocol.packet.FriendDeleteResponsePacket;
import gg.vape.protocol.packet.FriendRequestPacket;
import gg.vape.protocol.packet.FriendRequestResponsePacket;
import gg.vape.protocol.packet.FriendRequestResponseStatus;
import gg.vape.protocol.packet.FriendRequestUpdatePacket;
import gg.vape.protocol.packet.FriendRequestUpdateResponsePacket;
import gg.vape.protocol.packet.FriendRequestUpdateStatus;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Real ZeusClient and Netty channel, with no Minecraft or external service. */
public final class ZeusFriendClientIntegrationTest {
    private static int checks;
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++;
    }
    private static int pending(ZeusClient client) throws Exception {
        Field field = ZeusClient.class.getDeclaredField("d");
        field.setAccessible(true);
        return ((Map<?, ?>)field.get(client)).size();
    }
    public static void main(String[] args) throws Exception {
        ZeusClient client = new ZeusClient();
        AtomicInteger successes = new AtomicInteger(), failures = new AtomicInteger();
        client.Z("Bob", response -> successes.incrementAndGet(), failures::incrementAndGet);
        check(failures.get() == 1 && successes.get() == 0 && pending(client) == 0,
                "disconnected send reports failure immediately without a leaked callback");
        failures.set(0);
        EmbeddedChannel channel = new EmbeddedChannel(client);
        check(client.D() == channel && channel.isActive(), "real handler tracks the active Netty channel");
        client.Z("Bob", response -> successes.incrementAndGet(), failures::incrementAndGet);
        FriendRequestPacket invite = (FriendRequestPacket)channel.readOutbound();
        check(invite != null && pending(client) == 1, "request is written and tracked");
        channel.writeInbound(new FriendRequestResponsePacket(invite, FriendRequestResponseStatus.INVALID_USER));
        check(successes.get() == 1 && failures.get() == 0 && pending(client) == 0,
                "correlated response completes the callback exactly once");
        channel.writeInbound(new FriendRequestResponsePacket(invite, FriendRequestResponseStatus.INVALID_USER));
        check(successes.get() == 1 && channel.isActive(), "late duplicate response does not close the connection");
        client.Y(42, false, response -> successes.incrementAndGet(), failures::incrementAndGet);
        FriendRequestUpdatePacket update = (FriendRequestUpdatePacket)channel.readOutbound();
        check(update != null && pending(client) == 1, "request update is tracked");
        channel.writeInbound(new FriendRequestUpdateResponsePacket(update, 42, FriendRequestUpdateStatus.DECLINED));
        check(successes.get() == 2 && failures.get() == 0 && pending(client) == 0, "decline completes normally");
        AtomicInteger completed = new AtomicInteger();
        client.i(new UserModel(2, "Bob"), response -> successes.incrementAndGet(), completed::incrementAndGet, failures::incrementAndGet);
        FriendDeletePacket deletion = (FriendDeletePacket)channel.readOutbound();
        channel.writeInbound(new FriendDeleteResponsePacket(deletion, true));
        check(successes.get() == 3 && completed.get() == 1 && failures.get() == 0 && pending(client) == 0,
                "friend removal invokes its response and completion callbacks");
        CountDownLatch timedOut = new CountDownLatch(1);
        client.Y(44, false, response -> successes.incrementAndGet(), () -> { failures.incrementAndGet(); timedOut.countDown(); });
        FriendRequestUpdatePacket expired = (FriendRequestUpdatePacket)channel.readOutbound();
        check(timedOut.await(18, TimeUnit.SECONDS) && failures.get() == 1 && pending(client) == 0,
                "unanswered update times out and clears its callback");
        channel.writeInbound(new FriendRequestUpdateResponsePacket(expired, 44, FriendRequestUpdateStatus.DECLINED));
        check(successes.get() == 3 && channel.isActive(), "late reply after timeout is safely ignored");
        failures.set(0);
        client.Y(43, false, response -> successes.incrementAndGet(), failures::incrementAndGet);
        channel.readOutbound();
        check(pending(client) == 1, "new pending update retained until outcome");
        channel.close();
        channel.runPendingTasks();
        check(failures.get() == 1 && successes.get() == 3 && pending(client) == 0,
                "disconnect reports failure once and clears the outstanding callback");
        check(client.D() == null, "inactive handler clears the channel");
        channel.finish();

        ZeusClient failingClient = new ZeusClient();
        EmbeddedChannel failingChannel = new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
                promise.setFailure(new IOException("simulated write failure"));
            }
        }, failingClient);
        AtomicInteger writeFailures = new AtomicInteger(), unexpectedReplies = new AtomicInteger();
        failingClient.Z("Bob", reply -> unexpectedReplies.incrementAndGet(), writeFailures::incrementAndGet);
        failingChannel.runPendingTasks();
        check(writeFailures.get() == 1 && unexpectedReplies.get() == 0 && pending(failingClient) == 0,
                "a failed write reports failure once and removes its pending callback");
        failingChannel.close();
        failingChannel.runPendingTasks();
        check(writeFailures.get() == 1, "closing after a write failure does not report it twice");
        failingChannel.finish();
        System.out.println("Zeus client: " + checks + " real Netty embedded-channel assertions passed");
    }
}
