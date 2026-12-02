package gg.vape.module.render.packet;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Experimental 26.2-only capture of block-entity positions and vanilla types
 * already present in full chunk packets. No NBT, names or packet buffers are
 * retained. Minecraft may discard an entry while applying a mismatching block
 * state, so the normal loaded-block-entity snapshot cannot always see it.
 *
 * This is not a terrain decoder: if the server removes or fabricates the
 * entries, the actual blocks cannot be recovered from this information.
 */
public final class PacketEvidenceCapture {
    public enum Type { CHEST, TRAPPED_CHEST, BARREL, SHULKER_BOX, SPAWNER }

    public static final class Entry {
        public final int x, y, z;
        public final Type type;
        private Entry(int x, int y, int z, Type type) {
            this.x = x; this.y = y; this.z = z; this.type = type;
        }
    }

    private static final class ChunkEntries {
        private final long capturedAt;
        private final List<Entry> entries;
        private ChunkEntries(long capturedAt, List<Entry> entries) {
            this.capturedAt = capturedAt; this.entries = entries;
        }
    }

    // Hard limits make an unexpected or malicious packet unable to grow the
    // cache without bound. A truncated chunk is discarded rather than sampled.
    static final int MAX_CHUNKS = 512, MAX_ENTRIES_PER_CHUNK = 64, MAX_VISITS_PER_CHUNK = 4096;
    static final long TTL_NANOS = 30000000000L;
    private static final Object LOCK = new Object();
    private static final Map<Long, ChunkEntries> CHUNKS = new LinkedHashMap<Long, ChunkEntries>();
    private static Object activeWorld;
    private static long epoch, packetChunks, recognized, failures, truncated;
    private static volatile Adapter adapter;
    private static volatile String mappingStatus = "unavailable", layoutStatus = "unresolved";

    private PacketEvidenceCapture() {}

    /** BaseFinder's enabled lifecycle uses identity, not dimension name, to isolate sessions. */
    public static void setActive(Object world, boolean enabled) {
        synchronized (LOCK) {
            Object next = enabled ? world : null;
            if (activeWorld == next) return;
            activeWorld = next;
            ++epoch;
            CHUNKS.clear();
            packetChunks = recognized = failures = truncated = 0L;
            layoutStatus = "unresolved";
        }
    }

    /** Set by the optional mapping task; installation does not prove a live callback ran. */
    public static void setMappingStatus(String status) {
        if ("registered".equals(status) || "installed".equals(status)
                || "unsupported".equals(status) || "unavailable".equals(status)) {
            mappingStatus = status;
        }
    }

    /** Injected after the client applies a full chunk, on the client thread. */
    public static void onChunk(Object world, int chunkX, int chunkZ, Object data) {
        onChunkAt(world, chunkX, chunkZ, data, System.nanoTime());
    }

    static void onChunkAt(Object world, int chunkX, int chunkZ, Object data, long now) {
        final long token;
        synchronized (LOCK) {
            if (world == null || world != activeWorld) return;
            token = epoch;
        }
        List<Entry> entries = Collections.emptyList();
        boolean failed = false, limited = false;
        try {
            Adapter resolved = adapterFor(data);
            entries = resolved.read(data, chunkX, chunkZ);
        } catch (LimitReached limit) {
            // Do not preserve a misleading partial list from this chunk.
            limited = true;
        } catch (Throwable failure) {
            if (failure instanceof VirtualMachineError) throw (VirtualMachineError)failure;
            if (failure instanceof ThreadDeath) throw (ThreadDeath)failure;
            failed = true;
        }
        synchronized (LOCK) {
            if (token != epoch || world != activeWorld) return;
            // An in-flight packet from the previous world must not overwrite
            // the new world's layout diagnostics.
            layoutStatus = failed ? "unsupported" : "ready";
            ++packetChunks;
            if (failed) ++failures;
            if (limited) ++truncated;
            purge(now);
            long key = chunkKey(chunkX, chunkZ);
            CHUNKS.remove(key); // a new packet replaces, rather than appends to, this chunk
            if (!failed && !limited && !entries.isEmpty()) {
                recognized += entries.size();
                CHUNKS.put(key, new ChunkEntries(now, entries));
                while (CHUNKS.size() > MAX_CHUNKS) {
                    Iterator<Long> oldest = CHUNKS.keySet().iterator();
                    oldest.next(); oldest.remove();
                }
            }
        }
    }

    /** Fail closed if a chunk is observed unloaded between full packets. */
    public static void discardChunk(Object world, int chunkX, int chunkZ) {
        synchronized (LOCK) {
            if (world != null && world == activeWorld) CHUNKS.remove(chunkKey(chunkX, chunkZ));
        }
    }

    public static List<Entry> snapshot(Object world) {
        return snapshotAt(world, System.nanoTime());
    }

    static List<Entry> snapshotAt(Object world, long now) {
        synchronized (LOCK) {
            if (world == null || world != activeWorld) return Collections.emptyList();
            purge(now);
            List<Entry> copy = new ArrayList<Entry>();
            for (ChunkEntries chunk : CHUNKS.values()) copy.addAll(chunk.entries);
            return copy;
        }
    }

    private static void purge(long now) {
        Iterator<ChunkEntries> chunks = CHUNKS.values().iterator();
        while (chunks.hasNext()) {
            long elapsed = now - chunks.next().capturedAt;
            if (elapsed < 0L || elapsed >= TTL_NANOS) chunks.remove();
        }
    }

    private static long chunkKey(int x, int z) {
        return ((long)x << 32) ^ (z & 0xffffffffL);
    }

    /** Aggregate-only values. Neither coordinates nor tag contents are logged. */
    public static String diagnosticsSummary() {
        synchronized (LOCK) {
            int stored = 0;
            for (ChunkEntries chunk : CHUNKS.values()) stored += chunk.entries.size();
            return "packetHook=" + mappingStatus + " packetLayout=" + layoutStatus
                    + " packetChunks=" + packetChunks + " packetRecognized=" + recognized
                    + " packetCachedChunks=" + CHUNKS.size() + " packetCachedEntries=" + stored
                    + " packetErrors=" + failures + " packetTruncated=" + truncated;
        }
    }

    private static Adapter adapterFor(Object data) throws Exception {
        if (data == null) throw new IllegalArgumentException("missing chunk packet data");
        Adapter current = adapter;
        if (current != null && current.dataClass == data.getClass()) return current;
        synchronized (LOCK) {
            current = adapter;
            if (current == null || current.dataClass != data.getClass()) {
                current = new Adapter(data.getClass());
                adapter = current;
            }
            return current;
        }
    }

    private static final class LimitReached extends RuntimeException {
        private static final long serialVersionUID = 1L;
        @Override public synchronized Throwable fillInStackTrace() { return this; }
    }

    /** Reflect only the public 26.2 visitor API; never inspect the NBT argument. */
    private static final class Adapter {
        private final Class<?> dataClass, visitorClass;
        private final Method visitorFactory, accept, getX, getY, getZ;
        private final Map<Object, Type> vanillaTypes = new IdentityHashMap<Object, Type>();

        private Adapter(Class<?> dataClass) throws Exception {
            if (!"net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData".equals(dataClass.getName())) {
                throw new IllegalArgumentException("unknown packet data class");
            }
            this.dataClass = dataClass;
            ClassLoader loader = dataClass.getClassLoader();
            this.visitorClass = Class.forName(dataClass.getName() + "$BlockEntityTagOutput", false, loader);
            if (!visitorClass.isInterface()) throw new IllegalArgumentException("unknown visitor");
            Method found = null;
            for (Method method : visitorClass.getMethods()) {
                Class<?>[] p = method.getParameterTypes();
                if ("accept".equals(method.getName()) && method.getReturnType() == Void.TYPE && p.length == 3
                        && "net.minecraft.core.BlockPos".equals(p[0].getName())
                        && "net.minecraft.world.level.block.entity.BlockEntityType".equals(p[1].getName())
                        && "net.minecraft.nbt.CompoundTag".equals(p[2].getName())) {
                    if (found != null) throw new IllegalArgumentException("ambiguous visitor");
                    found = method;
                }
            }
            if (found == null) throw new IllegalArgumentException("unknown visitor signature");
            this.accept = found;
            Class<?> position = found.getParameterTypes()[0];
            this.getX = integerGetter(position, "getX");
            this.getY = integerGetter(position, "getY");
            this.getZ = integerGetter(position, "getZ");
            this.visitorFactory = dataClass.getMethod("getBlockEntitiesTagsConsumer", Integer.TYPE, Integer.TYPE);
            if (!Consumer.class.isAssignableFrom(visitorFactory.getReturnType())
                    || Modifier.isStatic(visitorFactory.getModifiers())) {
                throw new IllegalArgumentException("unknown visitor factory");
            }
            Class<?> types = Class.forName("net.minecraft.world.level.block.entity.BlockEntityTypes", false, loader);
            addType(types, "CHEST", Type.CHEST);
            addType(types, "TRAPPED_CHEST", Type.TRAPPED_CHEST);
            addType(types, "BARREL", Type.BARREL);
            addType(types, "SHULKER_BOX", Type.SHULKER_BOX);
            addType(types, "MOB_SPAWNER", Type.SPAWNER);
        }

        private static Method integerGetter(Class<?> position, String name) throws Exception {
            Method method = position.getMethod(name);
            if (method.getReturnType() != Integer.TYPE || Modifier.isStatic(method.getModifiers())) {
                throw new IllegalArgumentException("unknown block position");
            }
            return method;
        }

        private void addType(Class<?> types, String fieldName, Type value) throws Exception {
            Field field = types.getField(fieldName);
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != accept.getParameterTypes()[1]) {
                throw new IllegalArgumentException("unknown block-entity registry");
            }
            Object type = field.get(null);
            if (type == null || vanillaTypes.put(type, value) != null) {
                throw new IllegalArgumentException("ambiguous block-entity registry");
            }
        }

        @SuppressWarnings("unchecked")
        private List<Entry> read(Object data, int chunkX, int chunkZ) throws Exception {
            final List<Entry> result = new ArrayList<Entry>();
            final int[] visited = {0};
            Object visitor = Proxy.newProxyInstance(visitorClass.getClassLoader(), new Class<?>[]{visitorClass},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            if ("toString".equals(method.getName())) return "Inevitable packet visitor";
                            if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                            if ("equals".equals(method.getName())) return proxy == args[0];
                        }
                        if (!method.equals(accept) || args == null || args.length != 3) {
                            throw new IllegalArgumentException("unexpected packet visitor call");
                        }
                        if (++visited[0] > MAX_VISITS_PER_CHUNK) throw new LimitReached();
                        Type type = vanillaTypes.get(args[1]);
                        if (type == null || args[0] == null) return null;
                        int x = (Integer)getX.invoke(args[0]);
                        int y = (Integer)getY.invoke(args[0]);
                        int z = (Integer)getZ.invoke(args[0]);
                        if ((x >> 4) != chunkX || (z >> 4) != chunkZ) return null;
                        for (Entry prior : result) {
                            if (prior.x == x && prior.y == y && prior.z == z) {
                                if (prior.type != type) throw new IllegalArgumentException("conflicting packet entries");
                                return null;
                            }
                        }
                        if (result.size() >= MAX_ENTRIES_PER_CHUNK) throw new LimitReached();
                        result.add(new Entry(x, y, z, type));
                        return null;
                    });
            Object output = visitorFactory.invoke(data, chunkX, chunkZ);
            if (!(output instanceof Consumer)) throw new IllegalArgumentException("missing packet visitor");
            ((Consumer<Object>)output).accept(visitor);
            return result;
        }
    }
}
