package gg.vape.module.render;

import gg.vape.Vape;
import gg.vape.event.EventHandler;
import gg.vape.event.impl.EventPreTick;
import gg.vape.event.impl.EventRender3D;
import gg.vape.event.impl.EventWorldChange;
import gg.vape.mapping.MappedClasses;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.render.basefinder.BaseEvidenceScorer;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Evidence;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Kind;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Potential;
import gg.vape.module.render.packet.PacketEvidenceCapture;
import gg.vape.module.render.camera.FreecamTerrainHooks;
import gg.vape.utils.RotationUtil;
import gg.vape.utils.datas.HSBData;
import gg.vape.utils.render.OpenGlBackendHolder;
import gg.vape.utils.render.RenderUtil;
import gg.vape.utils.render.RenderUtils;
import gg.vape.utils.render.WorldOverlayGlState;
import gg.vape.value.BooleanValue;
import gg.vape.value.ColorValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.ActiveRenderInfo;
import gg.vape.wrapper.impl.Block;
import gg.vape.wrapper.impl.BlockPos;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.LoadedBlockEntitySnapshot;
import gg.vape.wrapper.impl.MatrixStack;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RenderManager;
import gg.vape.wrapper.impl.TileEntity;
import gg.vape.wrapper.impl.Vec3;
import gg.vape.wrapper.impl.WorldClient;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.lwjgl.opengl.GL11;

/** Ranks clusters of block entities present in the client's loaded chunks. */
public class BaseFinder extends Mod {
    private static final int MODULE_ID = 0x1e7b0a5e;
    private static final long REFRESH_NANOS = 250000000L, DIAGNOSTIC_NANOS = 5000000000L;
    private static final Color LABEL_BACKGROUND = new Color(20, 20, 20, 160);
    private static final Color SUSPECT_COLOR = new Color(190, 105, 255, 150);
    private final NumberValue range, clusterRadius, minimumScore, maxLabels;
    private final BooleanValue showCoordinates, showDistance, showBoxes, showMismatches, packetHints, diagnostics;
    private final ColorValue markerColor;
    private Object cachedWorld, cachedPlayer;
    private long scannedAt, lastDiagnosticAt;
    private double scanX, scanY, scanZ;
    private int cachedRange, cachedRadius, cachedMinimum, cachedLimit;
    private boolean cachedMismatches, cachedPacketHints, lifecycleEnabled;
    private List<Potential> cached = Collections.emptyList();
    private List<Evidence> suspected = Collections.emptyList();
    private List<Evidence> packetSuspected = Collections.emptyList();
    private ScanStats stats = new ScanStats();

    private static final class ScanStats {
        private boolean available;
        private int slots = -1, loadedChunks = -1, unreadableChunks;
        private int blockEntities, withinRange, badEntities, unknownState, otherState, fallback;
        private int mismatches, indicators, packetWithinRange, packetMismatches;
        private String failure, packetFailure;
    }

    public BaseFinder() {
        super("BaseFinder", MODULE_ID, Category.RENDER,
                "Ranks nearby storage, spawners and utility blocks in loaded chunks. A score is not proof of a base.");
        this.range = NumberValue.create(this, "Range", "#", "", 16.0, 512.0, 1024.0, 1.0,
                "Maximum 3D distance to loaded evidence");
        this.clusterRadius = NumberValue.create(this, "Cluster radius", "#", "", 4.0, 16.0, 32.0, 1.0,
                "3D radius used to group nearby indicators, including across chunk borders");
        this.minimumScore = NumberValue.create(this, "Minimum score", "#", "", 1.0, 8.0, 32.0, 1.0,
                "Higher values hide weaker clusters; scores are not percentages");
        this.maxLabels = NumberValue.create(this, "Max labels", "#", "", 1.0, 12.0, 30.0, 1.0);
        this.showCoordinates = BooleanValue.create(this, "Show coordinates", true);
        this.showDistance = BooleanValue.create(this, "Show distance", true);
        this.showBoxes = BooleanValue.create(this, "Show boxes", true);
        this.showMismatches = BooleanValue.create(this, "Show unverified mismatches", false,
                "Show separate, unverified block-entity/state mismatches; stale data can look identical");
        this.packetHints = BooleanValue.create(this, "Packet hints (26.2)", true,
                "Show unverified packet/state mismatches from newly received chunks. This cannot recover withheld data.");
        this.diagnostics = BooleanValue.create(this, "Diagnostics", false,
                "Log aggregate loaded-chunk, scan and Freecam culling counts; no coordinates or player identifiers");
        this.markerColor = ColorValue.create(this, "Marker color", new Color(255, 195, 65, 130));
        this.showBoxes.addDependentValues(this.markerColor);
        this.addValue(this.range, this.clusterRadius, this.minimumScore, this.maxLabels,
                this.showCoordinates, this.showDistance, this.showBoxes, this.markerColor,
                this.showMismatches, this.packetHints, this.diagnostics);
    }

    private static int value(NumberValue value, int fallback, int minimum, int maximum) {
        double number = value.getValue();
        if (!Double.isFinite(number)) return fallback;
        return (int)Math.max(minimum, Math.min(maximum, number));
    }

    private boolean packetHintsEnabled() {
        // The visitor and listener shapes below are specific to 26.2. Do not
        // start capture on earlier versions or future, unverified versions.
        return ForgeVersion.c() == ForgeVersion.MC_26_2.i() && this.packetHints.getEffectiveValue();
    }

    private synchronized void clear() {
        this.cachedWorld = this.cachedPlayer = null;
        this.scannedAt = this.lastDiagnosticAt = 0L;
        this.cached = Collections.emptyList();
        this.suspected = Collections.emptyList();
        this.packetSuspected = Collections.emptyList();
        this.stats = new ScanStats();
        FreecamTerrainHooks.setDiagnosticsEnabled(false);
        PacketEvidenceCapture.setActive(null, false);
    }

    @Override public synchronized void onEnable() { this.clear(); this.lifecycleEnabled = true; }
    @Override public synchronized void onDisable() { this.lifecycleEnabled = false; this.clear(); }

    @EventHandler public synchronized void onWorldChange(EventWorldChange event) {
        if (!this.lifecycleEnabled) return;
        // Disconnect and dimension changes also clear evidence when no 3D
        // render happens in between. Do not retain the previous world's cache.
        this.clear();
        WorldClient world = event.getNewWorld();
        if (world != null && !world.isNull()) {
            PacketEvidenceCapture.setActive(world.getObject(), this.packetHintsEnabled());
        }
    }

    @EventHandler public synchronized void onTick(EventPreTick event) {
        if (!this.lifecycleEnabled) return;
        // Start as early as a client tick allows, including while a GUI covers
        // the world, and apply a changed toggle without waiting for rendering.
        WorldClient world = event.getWorld();
        PacketEvidenceCapture.setActive(world == null || world.isNull() ? null : world.getObject(),
                this.packetHintsEnabled());
    }

    private static String vanillaKey(String name) {
        if (name == null) return null;
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith("block.minecraft.")) return key.substring("block.minecraft.".length());
        if (key.startsWith("minecraft:")) return key.substring("minecraft:".length());
        return null;
    }

    /** 26.2 uses the CHEST block-entity type for all eight copper chest variants. */
    private static boolean chestKey(String key) {
        return key.equals("chest") || key.equals("copper_chest") || key.equals("exposed_copper_chest")
                || key.equals("weathered_copper_chest") || key.equals("oxidized_copper_chest")
                || key.equals("waxed_copper_chest") || key.equals("waxed_exposed_copper_chest")
                || key.equals("waxed_weathered_copper_chest") || key.equals("waxed_oxidized_copper_chest");
    }

    /** Exact vanilla block description keys, never the localized display name. */
    static Kind classifyName(String name) {
        String key = vanillaKey(name);
        if (key == null) return null;
        if (chestKey(key) || key.equals("trapped_chest") || key.equals("barrel")
                || key.equals("shulker_box") || key.endsWith("_shulker_box")) return Kind.STORAGE;
        if (key.equals("spawner")) return Kind.SPAWNER;
        if (key.equals("hopper") || key.equals("furnace") || key.equals("blast_furnace")
                || key.equals("smoker") || key.equals("dispenser") || key.equals("dropper")
                || key.equals("brewing_stand") || key.equals("enchanting_table")
                || key.equals("beacon") || key.equals("ender_chest")) return Kind.UTILITY;
        return null;
    }

    private static boolean isType(Class<?> type, Object handle) {
        return type != null && type.isInstance(handle);
    }

    /** Fallback only when a block description cannot be read. */
    private static Kind classifyHandle(Object handle) {
        if (isType(MappedClasses.MOB_SPAWNER_TILE_ENTITY, handle)) return Kind.SPAWNER;
        if (isType(MappedClasses.DZ, handle) || isType(MappedClasses.Dh, handle)) return Kind.STORAGE;
        if (isType(MappedClasses.Dx, handle) || isType(MappedClasses.li, handle)
                || isType(MappedClasses.YI, handle) || isType(MappedClasses.lI, handle)
                || isType(MappedClasses.u0, handle)) return Kind.UTILITY;
        return null;
    }

    /** Only compare types we can recognize, and only against vanilla keys. */
    private static boolean compatibleHandle(Object handle, String key) {
        if (isType(MappedClasses.MOB_SPAWNER_TILE_ENTITY, handle)) return key.equals("spawner");
        if (isType(MappedClasses.Dh, handle)) return key.equals("shulker_box") || key.endsWith("_shulker_box");
        if (isType(MappedClasses.DZ, handle)) return chestKey(key) || key.equals("trapped_chest");
        if (isType(MappedClasses.u0, handle)) return key.equals("ender_chest");
        if (isType(MappedClasses.Dx, handle)) return key.equals("hopper");
        if (isType(MappedClasses.li, handle)) return key.equals("furnace") || key.equals("blast_furnace") || key.equals("smoker");
        if (isType(MappedClasses.YI, handle)) return key.equals("dropper");
        if (isType(MappedClasses.lI, handle)) return key.equals("dispenser") || key.equals("dropper");
        return true;
    }

    private static double distanceSquared(Evidence e, double x, double y, double z) {
        double dx = e.x + 0.5 - x, dy = e.y + 0.5 - y, dz = e.z + 0.5 - z;
        return dx * dx + dy * dy + dz * dz;
    }

    /** Keep only the nearest bounded, distinct suspect positions. */
    private static void addSuspect(List<Evidence> suspects, Evidence evidence, int limit,
                                   double x, double y, double z) {
        double distance = distanceSquared(evidence, x, y, z);
        int index = 0;
        for (Evidence prior : suspects) {
            if (prior.x == evidence.x && prior.y == evidence.y && prior.z == evidence.z) return;
            if (distanceSquared(prior, x, y, z) <= distance) ++index;
        }
        if (index >= limit) return;
        suspects.add(index, evidence);
        if (suspects.size() > limit) suspects.remove(suspects.size() - 1);
    }

    private static Kind classify(WorldClient world, Object handle, int x, int y, int z,
                                 Map<Object, String> byBlock, ScanStats stats, List<Evidence> suspects,
                                 boolean showSuspects, int limit, double playerX, double playerY, double playerZ) {
        Kind handleKind = classifyHandle(handle);
        try {
            Block block = world.getBlockByPos(x, y, z);
            if (block == null || !block.isNotNull()) { ++stats.unknownState; return null; }
            Object object = block.getObject();
            String name = byBlock.get(object);
            if (!byBlock.containsKey(object)) {
                name = block.U();
                byBlock.put(object, name);
            }
            if (name != null && !name.trim().isEmpty()) {
                String key = vanillaKey(name);
                // Modded names may legitimately map to a vanilla entity class.
                if (key == null) { ++stats.otherState; return null; }
                if (handleKind != null && !compatibleHandle(handle, key)) {
                    ++stats.mismatches;
                    if (showSuspects && (handleKind == Kind.STORAGE || handleKind == Kind.SPAWNER)) {
                        addSuspect(suspects, new Evidence(x, y, z, handleKind), limit, playerX, playerY, playerZ);
                    }
                    return null; // never fold a mismatch into the normal score
                }
                Kind kind = classifyName(name);
                if (kind == null) ++stats.otherState;
                return kind;
            }
        } catch (Exception ignored) {
            // A missing state mapping is unknown, not evidence of obfuscation.
        }
        ++stats.unknownState;
        if (handleKind != null) ++stats.fallback;
        return handleKind;
    }

    private static List<Evidence> collect(WorldClient world, EntityPlayerSP player, int range,
                                          LoadedBlockEntitySnapshot.Snapshot snapshot, ScanStats stats,
                                          List<Evidence> suspects, boolean showSuspects, int limit) {
        List<Evidence> evidence = new ArrayList<Evidence>();
        Map<Object, String> byBlock = new IdentityHashMap<Object, String>();
        double maxSquared = (double)range * range;
        double playerX = player.z(), playerY = player.N(), playerZ = player.h();
        for (Object handle : snapshot.entities) {
            if (handle == null) { ++stats.badEntities; continue; }
            try {
                TileEntity tile = new TileEntity(handle);
                int x = tile.getX(), y = tile.getY(), z = tile.getZ();
                double dx = x + 0.5 - playerX, dy = y + 0.5 - playerY, dz = z + 0.5 - playerZ;
                if (dx * dx + dy * dy + dz * dz > maxSquared) continue;
                ++stats.withinRange;
                Kind kind = classify(world, handle, x, y, z, byBlock, stats, suspects,
                        showSuspects, limit, playerX, playerY, playerZ);
                if (kind != null) { evidence.add(new Evidence(x, y, z, kind)); ++stats.indicators; }
            } catch (Exception ignored) {
                // A malformed or unmapped block entity must not hide the rest.
                ++stats.badEntities;
            }
        }
        return evidence;
    }

    /** Compare only the known vanilla type with an exact vanilla block key. */
    private static boolean packetTypeMatches(PacketEvidenceCapture.Type type, String key) {
        switch (type) {
            case CHEST: return chestKey(key);
            case TRAPPED_CHEST: return key.equals("trapped_chest");
            case BARREL: return key.equals("barrel");
            case SHULKER_BOX: return key.equals("shulker_box") || key.endsWith("_shulker_box");
            case SPAWNER: return key.equals("spawner");
            default: return true;
        }
    }

    private static List<Evidence> collectPacketHints(WorldClient world, EntityPlayerSP player, int range,
                                                      int limit, ScanStats stats) {
        List<Evidence> result = new ArrayList<Evidence>();
        Map<Object, String> byBlock = new IdentityHashMap<Object, String>();
        double x = player.z(), y = player.N(), z = player.h(), maxSquared = (double)range * range;
        for (PacketEvidenceCapture.Entry entry : PacketEvidenceCapture.snapshot(world.getObject())) {
            double dx = entry.x + 0.5 - x, dy = entry.y + 0.5 - y, dz = entry.z + 0.5 - z;
            if (dx * dx + dy * dy + dz * dz > maxSquared) continue;
            ++stats.packetWithinRange;
            try {
                if (!world.j$src$Z$11aji0a(BlockPos.create(entry.x, entry.y, entry.z))) {
                    PacketEvidenceCapture.discardChunk(world.getObject(), entry.x >> 4, entry.z >> 4);
                    continue;
                }
                Block block = world.getBlockByPos(entry.x, entry.y, entry.z);
                if (block == null || !block.isNotNull()) continue;
                Object object = block.getObject();
                String name = byBlock.get(object);
                if (!byBlock.containsKey(object)) {
                    name = block.U();
                    byBlock.put(object, name);
                }
                String key = vanillaKey(name);
                if (key == null || packetTypeMatches(entry.type, key)) continue;
                ++stats.packetMismatches;
                Kind kind = entry.type == PacketEvidenceCapture.Type.SPAWNER ? Kind.SPAWNER : Kind.STORAGE;
                addSuspect(result, new Evidence(entry.x, entry.y, entry.z, kind), limit, x, y, z);
            } catch (Exception ignored) {
                // Missing state/mapping is unknown, not a mismatch.
            }
        }
        return result;
    }

    private void refresh(WorldClient world, EntityPlayerSP player) {
        int currentRange = value(this.range, 512, 16, 1024);
        int radius = value(this.clusterRadius, 16, 4, 32);
        int minimum = value(this.minimumScore, 8, 1, 32);
        int limit = value(this.maxLabels, 12, 1, 30);
        boolean showSuspects = this.showMismatches.getEffectiveValue();
        boolean showPacketHints = this.packetHintsEnabled();
        long now = System.nanoTime();
        double x = player.z(), y = player.N(), z = player.h();
        double dx = x - this.scanX, dy = y - this.scanY, dz = z - this.scanZ;
        if (this.cachedWorld == world.getObject() && this.cachedPlayer == player.getObject()
                && this.cachedRange == currentRange && this.cachedRadius == radius
                && this.cachedMinimum == minimum && this.cachedLimit == limit && this.cachedMismatches == showSuspects
                && this.cachedPacketHints == showPacketHints
                && now >= this.scannedAt && now - this.scannedAt < REFRESH_NANOS
                && dx * dx + dy * dy + dz * dz < 16.0) return;
        this.cachedWorld = world.getObject();
        this.cachedPlayer = player.getObject();
        this.cachedRange = currentRange; this.cachedRadius = radius;
        this.cachedMinimum = minimum; this.cachedLimit = limit; this.cachedMismatches = showSuspects;
        this.cachedPacketHints = showPacketHints;
        this.scanX = x; this.scanY = y; this.scanZ = z; this.scannedAt = now;
        ScanStats next = new ScanStats();
        List<Evidence> suspects = new ArrayList<Evidence>();
        try {
            LoadedBlockEntitySnapshot.Snapshot snapshot = world.loadedBlockEntitySnapshot();
            next.available = snapshot.available;
            next.slots = snapshot.slots; next.loadedChunks = snapshot.loadedChunks;
            next.unreadableChunks = snapshot.unreadableChunks; next.blockEntities = snapshot.entities.size();
            this.cached = BaseEvidenceScorer.rank(collect(world, player, currentRange, snapshot, next,
                    suspects, showSuspects, limit), radius, minimum, limit);
            this.suspected = suspects;
        } catch (Exception failure) {
            // Never retain an old world's results when the chunk snapshot fails.
            this.cached = Collections.emptyList();
            this.suspected = Collections.emptyList();
            next.failure = failure.getClass().getSimpleName();
        }
        try {
            // Packet hints remain useful even if the loaded-entity snapshot is unavailable.
            this.packetSuspected = showPacketHints
                    ? collectPacketHints(world, player, currentRange, limit, next) : Collections.emptyList();
        } catch (Exception failure) {
            this.packetSuspected = Collections.emptyList();
            next.packetFailure = failure.getClass().getSimpleName();
        }
        this.stats = next;
    }

    private static String count(int value, int cap) {
        return Integer.toString(value) + (value >= cap ? "+" : "");
    }

    /** Relative distance and loaded status only; never write actual coordinates. */
    private static String cameraSummary(WorldClient world, EntityPlayerSP player) {
        try {
            ActiveRenderInfo camera = Minecraft.m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf().l();
            if (camera == null || camera.isNull()) return " cameraData=unavailable";
            Vec3 position = camera.o();
            if (position == null || position.isNull()) return " cameraData=unavailable";
            double x = position.getX(), y = position.getY(), z = position.getZ();
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || x <= Integer.MIN_VALUE || x >= Integer.MAX_VALUE
                    || z <= Integer.MIN_VALUE || z >= Integer.MAX_VALUE) return " cameraData=unavailable";
            double dx = x - player.z(), dy = y - player.N(), dz = z - player.h();
            int distance = (int)Math.min(1000000.0, Math.sqrt(dx * dx + dy * dy + dz * dz));
            int probeY = (int)Math.max(0, Math.min(255, y));
            boolean loaded = world.j$src$Z$11aji0a(BlockPos.create((int)Math.floor(x), probeY, (int)Math.floor(z)));
            return " cameraDistanceBlocks=" + distance + " cameraChunkLoaded=" + loaded;
        } catch (Exception ignored) {
            return " cameraData=unavailable";
        }
    }

    private void logDiagnostics(WorldClient world, EntityPlayerSP player, int visible, int visibleSuspects, int visiblePacketHints) {
        if (!this.diagnostics.getEffectiveValue()) { this.lastDiagnosticAt = 0L; return; }
        long now = System.nanoTime();
        if (this.lastDiagnosticAt != 0L && now >= this.lastDiagnosticAt
                && now - this.lastDiagnosticAt < DIAGNOSTIC_NANOS) return;
        this.lastDiagnosticAt = now;
        ScanStats s = this.stats;
        Vape.debugLog("[BaseFinderDiag] range=" + this.cachedRange
                + " cacheAvailable=" + s.available + " slots=" + s.slots + " loadedChunks=" + s.loadedChunks
                + " unreadableChunks=" + s.unreadableChunks + " blockEntities=" + s.blockEntities
                + " withinRange=" + s.withinRange + " badEntities=" + s.badEntities
                + " unknownState=" + s.unknownState + " otherState=" + s.otherState + " fallback=" + s.fallback
                + " typeMismatches=" + s.mismatches + " indicators=" + s.indicators
                + " candidates=" + this.cached.size() + " visible=" + visible + " unverifiedVisible=" + visibleSuspects
                + " packetWithinRange=" + s.packetWithinRange + " packetMismatches=" + s.packetMismatches
                + " packetVisible=" + visiblePacketHints
                + (s.failure == null ? "" : " scanError=" + s.failure)
                + (s.packetFailure == null ? "" : " packetScanError=" + s.packetFailure)
                + cameraSummary(world, player) + " " + FreecamTerrainHooks.diagnosticsSummary()
                + " " + PacketEvidenceCapture.diagnosticsSummary());
    }

    @EventHandler
    public synchronized void onRender3D(EventRender3D event) {
        if (!this.lifecycleEnabled) return;
        WorldClient world = event.getWorld();
        EntityPlayerSP player = event.getThePlayer();
        if (world == null || world.isNull() || player == null || player.isNull()) { this.clear(); return; }
        FreecamTerrainHooks.setDiagnosticsEnabled(this.diagnostics.getEffectiveValue());
        PacketEvidenceCapture.setActive(world.getObject(), this.packetHintsEnabled());
        this.refresh(world, player);
        List<Potential> visible = new ArrayList<Potential>();
        for (Potential potential : this.cached) {
            try {
                // Avoid drawing even a cached marker after its anchor chunk unloads.
                int probeY = Math.max(0, Math.min(255, potential.y));
                if (!world.j$src$Z$11aji0a(BlockPos.create(potential.x, probeY, potential.z))) continue;
                if (RotationUtil.p(player, potential.x + 0.5, potential.y + 0.5, potential.z + 0.5) > this.cachedRange) continue;
                visible.add(potential);
            } catch (Exception ignored) {
                // An unloaded/unmapped chunk is unknown, not a positive match.
            }
        }
        List<Evidence> visibleSuspects = new ArrayList<Evidence>();
        if (this.showMismatches.getEffectiveValue()) {
            for (Evidence evidence : this.suspected) {
                if (visible.size() + visibleSuspects.size() >= this.cachedLimit) break;
                try {
                    int probeY = Math.max(0, Math.min(255, evidence.y));
                    if (!world.j$src$Z$11aji0a(BlockPos.create(evidence.x, probeY, evidence.z))) continue;
                    if (RotationUtil.p(player, evidence.x + 0.5, evidence.y + 0.5, evidence.z + 0.5) > this.cachedRange) continue;
                    visibleSuspects.add(evidence);
                } catch (Exception ignored) {
                    // A stale or unavailable chunk is not a visible suspect.
                }
            }
        }
        List<Evidence> visiblePacketHints = new ArrayList<Evidence>();
        if (this.packetHintsEnabled()) {
            for (Evidence evidence : this.packetSuspected) {
                if (visible.size() + visibleSuspects.size() + visiblePacketHints.size() >= this.cachedLimit) break;
                boolean duplicate = false;
                for (Potential p : visible) {
                    if (p.x == evidence.x && p.y == evidence.y && p.z == evidence.z) { duplicate = true; break; }
                }
                for (Evidence prior : visibleSuspects) {
                    if (prior.x == evidence.x && prior.y == evidence.y && prior.z == evidence.z) { duplicate = true; break; }
                }
                if (duplicate) continue;
                try {
                    if (!world.j$src$Z$11aji0a(BlockPos.create(evidence.x, evidence.y, evidence.z))) {
                        PacketEvidenceCapture.discardChunk(world.getObject(), evidence.x >> 4, evidence.z >> 4);
                        this.scannedAt = 0L; // refresh even if it reloads before the next frame
                        continue;
                    }
                    if (RotationUtil.p(player, evidence.x + 0.5, evidence.y + 0.5, evidence.z + 0.5) > this.cachedRange) continue;
                    visiblePacketHints.add(evidence);
                } catch (Exception ignored) {
                    // Unloaded or unmapped chunks are not visible hints.
                }
            }
        }
        this.logDiagnostics(world, player, visible.size(), visibleSuspects.size(), visiblePacketHints.size());
        if (visible.isEmpty() && visibleSuspects.isEmpty() && visiblePacketHints.isEmpty()) return;
        WorldOverlayGlState glState = WorldOverlayGlState.capture();
        boolean rendererStarted = false, textureStateSaved = false, labelAttempted = false;
        OpenGlBackendHolder.backend.pushMatrix();
        try {
            if (ForgeVersion.MC_1_16_5.d()) RenderUtil.p();
            Minecraft.m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf().B(1.0);
            rendererStarted = true;
            RenderUtils.g();
            textureStateSaved = true;
            OpenGlBackendHolder.backend.enableCapability(3042);
            GL11.glBlendFunc(770, 771);
            OpenGlBackendHolder.backend.setLineWidth(1.5f);
            OpenGlBackendHolder.backend.disableCapability(3553);
            OpenGlBackendHolder.backend.enableCapability(2848);
            OpenGlBackendHolder.backend.disableCapability(2929);
            OpenGlBackendHolder.backend.setDepthMask(false);
            double rx = RenderManager.getInterpolatedRenderPosX(), ry = RenderManager.getInterpolatedRenderPosY();
            double rz = RenderManager.getInterpolatedRenderPosZ();
            if (this.showBoxes.getEffectiveValue()) {
                Color chosen = this.markerColor.getMutableColor();
                Color color = new Color(chosen.getRGB(), true);
                for (Potential p : visible) RenderUtil.L(rx, ry, rz, new HSBData(p.x, p.y, p.z, -1, color));
                for (Evidence e : visibleSuspects) RenderUtil.L(rx, ry, rz, new HSBData(e.x, e.y, e.z, -1, SUSPECT_COLOR));
                for (Evidence e : visiblePacketHints) RenderUtil.L(rx, ry, rz, new HSBData(e.x, e.y, e.z, -1, SUSPECT_COLOR));
            }
            MatrixStack matrix = ForgeVersion.MC_1_16_5.d() ? MatrixStack.A() : null;
            for (Potential p : visible) {
                OpenGlBackendHolder.backend.enableCapability(3042);
                OpenGlBackendHolder.backend.disableCapability(2929);
                OpenGlBackendHolder.backend.setDepthMask(false);
                double distance = RotationUtil.p(player, p.x + 0.5, p.y + 0.5, p.z + 0.5);
                String label = "Potential " + p.score + " [S" + count(p.storage, 8) + " P"
                        + count(p.spawners, 5) + " U" + count(p.utility, 4) + "]";
                if (this.showCoordinates.getEffectiveValue()) label += " (" + p.x + ", " + p.y + ", " + p.z + ")";
                if (this.showDistance.getEffectiveValue()) label += " " + (int)distance + "m";
                labelAttempted = true;
                RenderUtil.U(label, p.x - rx + 0.5, p.y - ry - 1.0, p.z - rz + 0.5,
                        1.0, distance, -1, LABEL_BACKGROUND, 1.4, matrix);
            }
            for (Evidence e : visibleSuspects) {
                OpenGlBackendHolder.backend.enableCapability(3042);
                OpenGlBackendHolder.backend.disableCapability(2929);
                OpenGlBackendHolder.backend.setDepthMask(false);
                double distance = RotationUtil.p(player, e.x + 0.5, e.y + 0.5, e.z + 0.5);
                String label = "Unverified " + e.kind.name().toLowerCase(Locale.ROOT) + " mismatch";
                if (this.showCoordinates.getEffectiveValue()) label += " (" + e.x + ", " + e.y + ", " + e.z + ")";
                if (this.showDistance.getEffectiveValue()) label += " " + (int)distance + "m";
                labelAttempted = true;
                RenderUtil.U(label, e.x - rx + 0.5, e.y - ry - 1.0, e.z - rz + 0.5,
                        1.0, distance, -1, LABEL_BACKGROUND, 1.4, matrix);
            }
            for (Evidence e : visiblePacketHints) {
                OpenGlBackendHolder.backend.enableCapability(3042);
                OpenGlBackendHolder.backend.disableCapability(2929);
                OpenGlBackendHolder.backend.setDepthMask(false);
                double distance = RotationUtil.p(player, e.x + 0.5, e.y + 0.5, e.z + 0.5);
                String label = "Unverified packet " + e.kind.name().toLowerCase(Locale.ROOT) + " mismatch";
                if (this.showCoordinates.getEffectiveValue()) label += " (" + e.x + ", " + e.y + ", " + e.z + ")";
                if (this.showDistance.getEffectiveValue()) label += " " + (int)distance + "m";
                labelAttempted = true;
                RenderUtil.U(label, e.x - rx + 0.5, e.y - ry - 1.0, e.z - rz + 0.5,
                        1.0, distance, -1, LABEL_BACKGROUND, 1.4, matrix);
            }
        } finally {
            try {
                if (textureStateSaved) RenderUtils.f();
            } finally {
                try {
                    if (rendererStarted) Minecraft.m$src$Lgg_vape_wrapper_impl_EntityRenderer_$13begmf().O(1.0);
                } finally {
                    try { RenderUtil.Y(); } finally { glState.restore(labelAttempted); }
                }
            }
        }
    }
}
