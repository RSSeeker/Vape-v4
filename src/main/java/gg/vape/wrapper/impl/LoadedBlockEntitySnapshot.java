package gg.vape.wrapper.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;

/** Copies block-entity handles from currently present client chunk slots. */
public final class LoadedBlockEntitySnapshot {
    /** Slot counts describe the client's cache, not server view distance. */
    public static final class Snapshot {
        public final boolean available;
        public final int slots, loadedChunks, unreadableChunks;
        public final List<Object> entities;
        private Snapshot(boolean available, int slots, int loadedChunks, int unreadableChunks, List<Object> entities) {
            this.available = available;
            this.slots = slots;
            this.loadedChunks = loadedChunks;
            this.unreadableChunks = unreadableChunks;
            this.entities = entities;
        }
    }

    private LoadedBlockEntitySnapshot() {}

    public static Snapshot unavailable() {
        return new Snapshot(false, -1, -1, 0, new ArrayList<Object>());
    }

    /** Older versions expose a list but not the modern cache slot counts. */
    public static Snapshot fromLegacy(List<?> entities) {
        if (entities == null) return unavailable();
        return new Snapshot(true, -1, -1, 0, new ArrayList<Object>(entities));
    }

    public static Snapshot capture(AtomicReferenceArray<?> chunks, Function<Object, Map<?, ?>> blockEntities) {
        if (chunks == null || blockEntities == null) return unavailable();
        List<Object> result = new ArrayList<Object>();
        int loaded = 0, unreadable = 0;
        for (int i = 0; i < chunks.length(); ++i) {
            Object chunk = chunks.get(i);
            if (chunk == null) continue;
            ++loaded;
            try {
                Map<?, ?> entities = blockEntities.apply(chunk);
                if (entities != null) result.addAll(entities.values());
                else ++unreadable;
            } catch (RuntimeException ignored) {
                // A chunk may unload or change while it is copied. Skip that
                // slot, not every other loaded chunk; retry on the next scan.
                ++unreadable;
            }
        }
        return new Snapshot(true, chunks.length(), loaded, unreadable, result);
    }

    public static List<Object> collect(AtomicReferenceArray<?> chunks, Function<Object, Map<?, ?>> blockEntities) {
        return capture(chunks, blockEntities).entities;
    }
}
