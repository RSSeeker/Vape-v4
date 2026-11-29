package gg.vape.module.render;

import gg.vape.event.EventHandler;
import gg.vape.event.impl.EventRender3D;
import gg.vape.mapping.MappedClasses;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.render.basefinder.BaseEvidenceScorer;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Evidence;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Kind;
import gg.vape.module.render.basefinder.BaseEvidenceScorer.Potential;
import gg.vape.utils.RotationUtil;
import gg.vape.utils.datas.HSBData;
import gg.vape.utils.render.OpenGlBackendHolder;
import gg.vape.utils.render.RenderUtil;
import gg.vape.utils.render.RenderUtils;
import gg.vape.utils.render.WorldOverlayGlState;
import gg.vape.value.BooleanValue;
import gg.vape.value.ColorValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.Block;
import gg.vape.wrapper.impl.BlockPos;
import gg.vape.wrapper.impl.EntityPlayerSP;
import gg.vape.wrapper.impl.ForgeVersion;
import gg.vape.wrapper.impl.MatrixStack;
import gg.vape.wrapper.impl.Minecraft;
import gg.vape.wrapper.impl.RenderManager;
import gg.vape.wrapper.impl.TileEntity;
import gg.vape.wrapper.impl.WorldClient;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.lwjgl.opengl.GL11;

/** Ranks clusters of block entities the client has actually received. */
public class BaseFinder extends Mod {
    private static final int MODULE_ID = 0x1e7b0a5e;
    private static final long REFRESH_NANOS = 250000000L;
    private static final Color LABEL_BACKGROUND = new Color(20, 20, 20, 160);
    private final NumberValue range, clusterRadius, minimumScore, maxLabels;
    private final BooleanValue showCoordinates, showDistance, showBoxes;
    private final ColorValue markerColor;
    private Object cachedWorld, cachedPlayer;
    private long scannedAt;
    private double scanX, scanY, scanZ;
    private int cachedRange, cachedRadius, cachedMinimum, cachedLimit;
    private List<Potential> cached = Collections.emptyList();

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
        this.markerColor = ColorValue.create(this, "Marker color", new Color(255, 195, 65, 130));
        this.showBoxes.addDependentValues(this.markerColor);
        this.addValue(this.range, this.clusterRadius, this.minimumScore, this.maxLabels,
                this.showCoordinates, this.showDistance, this.showBoxes, this.markerColor);
    }

    private static int value(NumberValue value, int fallback, int minimum, int maximum) {
        double number = value.getValue();
        if (!Double.isFinite(number)) return fallback;
        return (int)Math.max(minimum, Math.min(maximum, number));
    }

    private void clear() {
        this.cachedWorld = this.cachedPlayer = null;
        this.scannedAt = 0L;
        this.cached = Collections.emptyList();
    }

    @Override public void onEnable() { this.clear(); }
    @Override public void onDisable() { this.clear(); }

    /** Exact vanilla block description keys, never the localized display name. */
    static Kind classifyName(String name) {
        if (name == null) return null;
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith("block.minecraft.")) key = key.substring("block.minecraft.".length());
        else if (key.startsWith("minecraft:")) key = key.substring("minecraft:".length());
        else return null;
        if (key.equals("chest") || key.equals("trapped_chest") || key.equals("barrel")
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

    private static Kind classify(WorldClient world, Object handle, int x, int y, int z,
                                 Map<Object, Kind> byBlock) {
        try {
            Block block = world.getBlockByPos(x, y, z);
            if (block == null || !block.isNotNull()) return null;
            Object object = block.getObject();
            if (byBlock.containsKey(object)) return byBlock.get(object);
            String name = block.U();
            // A known non-indicator (including air) must not be counted just
            // because a stale block-entity handle is still in a chunk map.
            if (name != null && !name.trim().isEmpty()) {
                Kind kind = classifyName(name);
                byBlock.put(object, kind);
                return kind;
            }
        } catch (Exception ignored) {
            // Some runtimes cannot expose a description key yet. Known mapped
            // block-entity classes remain useful when that lookup fails.
        }
        return classifyHandle(handle);
    }

    private static List<Evidence> collect(WorldClient world, EntityPlayerSP player, int range) {
        List<Evidence> evidence = new ArrayList<Evidence>();
        Map<Object, Kind> byBlock = new IdentityHashMap<Object, Kind>();
        double maxSquared = (double)range * range;
        double playerX = player.z(), playerY = player.N(), playerZ = player.h();
        for (Object handle : world.R$src$Ljava_util_List_$1ycbpra()) {
            if (handle == null) continue;
            try {
                TileEntity tile = new TileEntity(handle);
                int x = tile.getX(), y = tile.getY(), z = tile.getZ();
                double dx = x + 0.5 - playerX, dy = y + 0.5 - playerY, dz = z + 0.5 - playerZ;
                if (dx * dx + dy * dy + dz * dz > maxSquared) continue;
                Kind kind = classify(world, handle, x, y, z, byBlock);
                if (kind != null) evidence.add(new Evidence(x, y, z, kind));
            } catch (Exception ignored) {
                // A malformed or unmapped block entity must not hide the rest.
            }
        }
        return evidence;
    }

    private void refresh(WorldClient world, EntityPlayerSP player) {
        int currentRange = value(this.range, 512, 16, 1024);
        int radius = value(this.clusterRadius, 16, 4, 32);
        int minimum = value(this.minimumScore, 8, 1, 32);
        int limit = value(this.maxLabels, 12, 1, 30);
        long now = System.nanoTime();
        double x = player.z(), y = player.N(), z = player.h();
        double dx = x - this.scanX, dy = y - this.scanY, dz = z - this.scanZ;
        if (this.cachedWorld == world.getObject() && this.cachedPlayer == player.getObject()
                && this.cachedRange == currentRange && this.cachedRadius == radius
                && this.cachedMinimum == minimum && this.cachedLimit == limit
                && now >= this.scannedAt && now - this.scannedAt < REFRESH_NANOS
                && dx * dx + dy * dy + dz * dz < 16.0) return;
        this.cachedWorld = world.getObject();
        this.cachedPlayer = player.getObject();
        this.cachedRange = currentRange; this.cachedRadius = radius;
        this.cachedMinimum = minimum; this.cachedLimit = limit;
        this.scanX = x; this.scanY = y; this.scanZ = z; this.scannedAt = now;
        try {
            this.cached = BaseEvidenceScorer.rank(collect(world, player, currentRange), radius, minimum, limit);
        } catch (Exception ignored) {
            // Never retain an old world's results when the chunk snapshot fails.
            this.cached = Collections.emptyList();
        }
    }

    private static String count(int value, int cap) {
        return Integer.toString(value) + (value >= cap ? "+" : "");
    }

    @EventHandler
    public void onRender3D(EventRender3D event) {
        WorldClient world = event.getWorld();
        EntityPlayerSP player = event.getThePlayer();
        if (world == null || world.isNull() || player == null || player.isNull()) { this.clear(); return; }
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
        if (visible.isEmpty()) return;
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
