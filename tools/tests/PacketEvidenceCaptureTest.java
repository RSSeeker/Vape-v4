package gg.vape.module.render.packet;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;

public final class PacketEvidenceCaptureTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        ++checks;
        if (!ok) throw new AssertionError(message);
    }
    private static ClientboundLevelChunkPacketData packet(int x, int y, int z, BlockEntityType type) {
        return new ClientboundLevelChunkPacketData().add(x, y, z, type);
    }
    private static boolean has(List<PacketEvidenceCapture.Entry> entries, int x, int y, int z, PacketEvidenceCapture.Type type) {
        for (PacketEvidenceCapture.Entry e : entries) {
            if (e.x == x && e.y == y && e.z == z && e.type == type) return true;
        }
        return false;
    }
    public static void main(String[] args) throws Exception {
        Object world = new Object(), replacement = new Object();
        PacketEvidenceCapture.setActive(null, false);
        PacketEvidenceCapture.onChunkAt(world, -1, -2, packet(-1, -44, -17, BlockEntityTypes.CHEST), 100L);
        check(PacketEvidenceCapture.snapshotAt(world, 100L).isEmpty(), "disabled capture ignores packets");
        PacketEvidenceCapture.setActive(world, true);
        ClientboundLevelChunkPacketData mixed = packet(-1, -44, -17, BlockEntityTypes.CHEST)
                .add(-2, -60, -18, BlockEntityTypes.MOB_SPAWNER)
                .add(-3, -30, -19, BlockEntityTypes.BARREL)
                .add(-4, -29, -20, BlockEntityTypes.TRAPPED_CHEST)
                .add(-5, -28, -21, BlockEntityTypes.SHULKER_BOX)
                .add(-6, -27, -22, new BlockEntityType())
                .add(200, 10, 200, BlockEntityTypes.CHEST);
        PacketEvidenceCapture.onChunkAt(world, -1, -2, mixed, 100L);
        List<PacketEvidenceCapture.Entry> captured = PacketEvidenceCapture.snapshotAt(world, 101L);
        check(captured.size() == 5, "only known types and positions inside this chunk are captured");
        check(has(captured, -1, -44, -17, PacketEvidenceCapture.Type.CHEST), "negative chunk and Y coordinates");
        check(has(captured, -2, -60, -18, PacketEvidenceCapture.Type.SPAWNER), "mutable visitor positions are copied");
        check(has(captured, -3, -30, -19, PacketEvidenceCapture.Type.BARREL)
                && has(captured, -4, -29, -20, PacketEvidenceCapture.Type.TRAPPED_CHEST)
                && has(captured, -5, -28, -21, PacketEvidenceCapture.Type.SHULKER_BOX), "exact vanilla type identities");
        captured.clear();
        check(PacketEvidenceCapture.snapshotAt(world, 101L).size() == 5, "snapshot cannot mutate the store");
        String aggregate = PacketEvidenceCapture.diagnosticsSummary();
        check(aggregate.contains("packetChunks=1") && aggregate.contains("packetRecognized=5")
                && aggregate.contains("packetLayout=ready"), "aggregate packet telemetry");
        check(!aggregate.contains("-44") && !aggregate.contains("private") && !aggregate.contains("CompoundTag"), "telemetry has no coordinates or tag content");
        PacketEvidenceCapture.onChunkAt(replacement, -1, -2, packet(-7, -6, -17, BlockEntityTypes.CHEST), 105L);
        check(PacketEvidenceCapture.snapshotAt(world, 105L).size() == 5, "foreign world ignored");
        PacketEvidenceCapture.onChunkAt(world, -1, -2, new ClientboundLevelChunkPacketData(), 110L);
        check(PacketEvidenceCapture.snapshotAt(world, 110L).isEmpty(), "a replacement packet clears old chunk entries");
        PacketEvidenceCapture.onChunkAt(world, 0, 0, packet(1, 2, 3, BlockEntityTypes.CHEST), 200L);
        check(PacketEvidenceCapture.snapshotAt(world, 200L + PacketEvidenceCapture.TTL_NANOS - 1).size() == 1,
                "entry lives just below TTL");
        check(PacketEvidenceCapture.snapshotAt(world, 200L + PacketEvidenceCapture.TTL_NANOS).isEmpty(), "entry expires at TTL");
        PacketEvidenceCapture.onChunkAt(world, 0, 0, packet(1, 2, 3, BlockEntityTypes.CHEST), 500L);
        check(PacketEvidenceCapture.snapshotAt(world, 499L).isEmpty(), "clock rollback expires safely");
        PacketEvidenceCapture.onChunkAt(world, 0, 0, packet(1, 2, 3, BlockEntityTypes.CHEST), 600L);
        PacketEvidenceCapture.onChunkAt(world, 0, 0, new Object(), 601L);
        check(PacketEvidenceCapture.snapshotAt(world, 601L).isEmpty()
                && PacketEvidenceCapture.diagnosticsSummary().contains("packetErrors=1"), "unsupported layout clears prior chunk safely");
        ClientboundLevelChunkPacketData duplicate = packet(1, 2, 3, BlockEntityTypes.CHEST)
                .add(1, 2, 3, BlockEntityTypes.CHEST);
        PacketEvidenceCapture.onChunkAt(world, 0, 0, duplicate, 610L);
        check(PacketEvidenceCapture.snapshotAt(world, 610L).size() == 1, "identical positions and types are deduplicated");
        ClientboundLevelChunkPacketData conflict = packet(1, 2, 3, BlockEntityTypes.CHEST)
                .add(1, 2, 3, BlockEntityTypes.MOB_SPAWNER);
        PacketEvidenceCapture.onChunkAt(world, 0, 0, conflict, 611L);
        check(PacketEvidenceCapture.snapshotAt(world, 611L).isEmpty()
                && PacketEvidenceCapture.diagnosticsSummary().contains("packetErrors=2"),
                "conflicting types discard the entire malformed chunk");
        PacketEvidenceCapture.onChunkAt(world, 0, 0, duplicate, 620L);
        PacketEvidenceCapture.discardChunk(replacement, 0, 0);
        check(PacketEvidenceCapture.snapshotAt(world, 620L).size() == 1, "another world cannot invalidate evidence");
        PacketEvidenceCapture.discardChunk(world, 0, 0);
        check(PacketEvidenceCapture.snapshotAt(world, 620L).isEmpty(), "an observed unloaded chunk is discarded");
        ClientboundLevelChunkPacketData oversized = new ClientboundLevelChunkPacketData();
        for (int i = 0; i <= PacketEvidenceCapture.MAX_ENTRIES_PER_CHUNK; ++i) oversized.add(1, i, 1, BlockEntityTypes.CHEST);
        PacketEvidenceCapture.onChunkAt(world, 0, 0, oversized, 700L);
        check(PacketEvidenceCapture.snapshotAt(world, 700L).isEmpty()
                && PacketEvidenceCapture.diagnosticsSummary().contains("packetTruncated=1"), "oversized recognized list discarded");
        ClientboundLevelChunkPacketData manyUnknown = new ClientboundLevelChunkPacketData();
        BlockEntityType unknown = new BlockEntityType();
        for (int i = 0; i <= PacketEvidenceCapture.MAX_VISITS_PER_CHUNK; ++i) manyUnknown.add(1, i, 1, unknown);
        PacketEvidenceCapture.onChunkAt(world, 0, 0, manyUnknown, 800L);
        check(PacketEvidenceCapture.snapshotAt(world, 800L).isEmpty()
                && PacketEvidenceCapture.diagnosticsSummary().contains("packetTruncated=2"), "unknown types also obey visit cap");
        for (int i = 0; i <= PacketEvidenceCapture.MAX_CHUNKS; ++i) {
            PacketEvidenceCapture.onChunkAt(world, i, 0, packet(i * 16, 0, 0, BlockEntityTypes.CHEST), 900L);
        }
        List<PacketEvidenceCapture.Entry> bounded = PacketEvidenceCapture.snapshotAt(world, 901L);
        check(bounded.size() == PacketEvidenceCapture.MAX_CHUNKS, "chunk cache is bounded");
        check(!has(bounded, 0, 0, 0, PacketEvidenceCapture.Type.CHEST)
                && has(bounded, PacketEvidenceCapture.MAX_CHUNKS * 16, 0, 0, PacketEvidenceCapture.Type.CHEST), "oldest chunk evicted first");

        final CountDownLatch entered = new CountDownLatch(1), finish = new CountDownLatch(1);
        ClientboundLevelChunkPacketData delayed = packet(1, -20, 1, BlockEntityTypes.CHEST);
        delayed.beforeVisit = () -> {
            entered.countDown();
            try { if (!finish.await(3, TimeUnit.SECONDS)) throw new AssertionError("wait timed out"); }
            catch (InterruptedException failure) { throw new AssertionError(failure); }
        };
        Thread thread = new Thread(() -> PacketEvidenceCapture.onChunkAt(world, 0, 0, delayed, 1000L));
        thread.start();
        check(entered.await(3, TimeUnit.SECONDS), "capture reached visitor");
        PacketEvidenceCapture.setActive(replacement, true);
        finish.countDown();
        thread.join(3000);
        check(!thread.isAlive() && PacketEvidenceCapture.snapshotAt(replacement, 1001L).isEmpty(), "in-flight old-world packet cannot leak into new world");
        check(PacketEvidenceCapture.diagnosticsSummary().contains("packetLayout=unresolved"),
                "old-world completion cannot overwrite the new world's layout status");
        PacketEvidenceCapture.onChunkAt(replacement, 0, 0, packet(1, -1, 1, BlockEntityTypes.CHEST), 1002L);
        check(PacketEvidenceCapture.snapshotAt(replacement, 1002L).size() == 1, "new world captures normally");
        PacketEvidenceCapture.setActive(null, false);
        check(PacketEvidenceCapture.snapshotAt(replacement, 1003L).isEmpty(), "disable clears world and evidence");
        System.out.println("Packet evidence capture: " + checks + " assertions passed");
    }
}
