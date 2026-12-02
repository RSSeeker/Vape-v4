package net.minecraft.network.protocol.game;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Shape of the public vanilla 26.2 visitor, including mutable-position reuse. */
public class ClientboundLevelChunkPacketData {
    public interface BlockEntityTagOutput {
        void accept(BlockPos pos, BlockEntityType type, CompoundTag tag);
    }
    private static final class Info {
        final int x, y, z;
        final BlockEntityType type;
        Info(int x, int y, int z, BlockEntityType type) { this.x=x; this.y=y; this.z=z; this.type=type; }
    }
    private final List<Info> data = new ArrayList<Info>();
    public Runnable beforeVisit;
    public boolean failVisit;
    public ClientboundLevelChunkPacketData add(int x, int y, int z, BlockEntityType type) {
        data.add(new Info(x, y, z, type));
        return this;
    }
    public Consumer<BlockEntityTagOutput> getBlockEntitiesTagsConsumer(int x, int z) {
        return output -> {
            if (beforeVisit != null) beforeVisit.run();
            if (failVisit) throw new IllegalStateException("private packet details");
            BlockPos mutable = new BlockPos();
            for (Info info : data) {
                mutable.set(info.x, info.y, info.z);
                output.accept(mutable, info.type, new CompoundTag());
            }
        };
    }
}
