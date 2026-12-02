package net.minecraft.core;

/** Minimal mutable position, mirroring the 26.2 packet visitor's reuse. */
public class BlockPos {
    private int x, y, z;
    public int getX() { return x; }
    public int getY() { return y; }
    public int getZ() { return z; }
    public void set(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
}
