package net.minecraft.nbt;
/** Access would be a test failure: packet capture must ignore NBT. */
public class CompoundTag {
    @Override public String toString() { throw new AssertionError("NBT was inspected"); }
}
