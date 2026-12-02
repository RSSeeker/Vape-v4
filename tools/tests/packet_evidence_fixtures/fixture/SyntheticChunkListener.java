package fixture;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;

/** 26.2-shaped listener; the original method must run exactly once. */
public class SyntheticChunkListener {
    private final Object level;
    public int calls;
    public boolean fail;
    public SyntheticChunkListener(Object level) { this.level = level; }
    public Object getLevel() { return level; }
    private void updateLevelChunk(int x, int z, ClientboundLevelChunkPacketData data) {
        calls++;
        if (fail) throw new IllegalStateException("original failure");
    }
    public void apply(int x, int z, ClientboundLevelChunkPacketData data) {
        updateLevelChunk(x, z, data);
    }
}
