package gg.vape.wrapper.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;

/** Copies block-entity handles from currently present client chunk slots. */
public final class LoadedBlockEntitySnapshot {
    private LoadedBlockEntitySnapshot() {}

    public static List<Object> collect(AtomicReferenceArray<?> chunks, Function<Object, Map<?, ?>> blockEntities) {
        List<Object> result = new ArrayList<Object>();
        if (chunks == null) return result;
        for (int i = 0; i < chunks.length(); ++i) {
            Object chunk = chunks.get(i);
            if (chunk == null) continue;
            try {
                Map<?, ?> entities = blockEntities.apply(chunk);
                if (entities != null) result.addAll(entities.values());
            } catch (RuntimeException ignored) {
                // A chunk may unload or change while it is copied. Skip that
                // slot, not every other loaded chunk; retry on the next scan.
            }
        }
        return result;
    }
}
